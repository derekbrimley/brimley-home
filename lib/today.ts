import { activeCards } from "./cards";
import { toMakes } from "./makes";
import { fetchEvents, normalizeEvents, parseFamily } from "./calendar";
import { listenSourceKey, resolveListen, resolveWatch, toCatalogItems, watchSourceKey, type CatalogRow } from "./catalog";
import { showEpisodes } from "./episodes";
import { fetchKitchenPlaying } from "./crate";
import { fetchHomeMovies } from "./homeMovies";
import { buildJobsBlocks } from "./jobs";
import { choreRenames, overview } from "./chores";
import { choreRows, household, loadChoresWeek } from "./choresLoad";
import { getCardRows, getCatalogRows, getCompletions, getSheetCache, getShowsWithEpisodes, renameChoreTicks, setSheetCache, upsertCatalogRow } from "./queries";
import { fetchSheet, serviceLabelFor, writeWatchResult, type SheetData } from "./sheet";
import { addDays, localDateString, localWeekday, weekStart } from "./time";
import type { Playing, Today, TodayEvent } from "./types";
import { fetchWeather } from "./weather";
import { fetchYotoPlaying } from "./yoto";

const SHEET_STALE_MS = 10 * 60 * 1000;
const RESOLVE_STALE_MS = 24 * 60 * 60 * 1000;
// A hidden title (no paid service found) is retried sooner, so adding a row to
// the Services tab shows it within the hour instead of the next day.
const HIDDEN_STALE_MS = 60 * 60 * 1000;
const MAX_RESOLVES_PER_REQUEST = 4;

async function settle<T>(label: string, p: Promise<T>, warnings: string[]): Promise<T | null> {
  try {
    return await p;
  } catch (e) {
    warnings.push(`${label}: ${(e as Error).message}`);
    return null;
  }
}

export async function freshSheet(force = false): Promise<SheetData> {
  const cached = await getSheetCache();
  if (!force && cached && Date.now() - Date.parse(cached.fetchedAt) < SHEET_STALE_MS) return cached;
  try {
    const live = await fetchSheet();
    // Carry ticks over to chores renamed since the last read, before the cache
    // forgets the old names. If that fails, keep the old cache and try next time.
    if (cached?.chores?.length && live.chores?.length) {
      for (const r of choreRenames(cached.chores, live.chores)) await renameChoreTicks(r.from, r.to);
    }
    await setSheetCache(live);
    return live;
  } catch (e) {
    if (cached) return cached;
    throw e;
  }
}

export function isDue(have: CatalogRow | undefined, now: number): boolean {
  if (!have || !have.resolved_at) return true;
  const age = now - Date.parse(have.resolved_at);
  return age > (have.service ? RESOLVE_STALE_MS : HIDDEN_STALE_MS);
}

// Resolve rows that are new or older than a day, a few at a time so a request
// never waits on a dozen TMDB calls. The daily cron calls this with no limit.
// A newly resolved show also gets its episodes looked up, so the tablet knows the
// same day whether it can offer them; the cron does that itself, so it says no.
// The Watch page's Refresh passes concurrency and a deadline so a tap re-checks as
// many rows as fit in under a minute, the ones not on the shelf first.
export interface SyncOptions { limit?: number; force?: boolean; errors?: string[]; warmEpisodes?: boolean; concurrency?: number; deadline?: number }

// Rows not on the shelf yet (new, then hidden) come first, then the stalest.
export function resolveOrder(have: CatalogRow | undefined): [number, number] {
  if (!have || !have.resolved_at) return [0, 0];
  return [have.service ? 2 : 1, Date.parse(have.resolved_at) || 0];
}

export async function syncCatalog(sheet: SheetData, opts: SyncOptions = {}): Promise<CatalogRow[]> {
  const { limit = MAX_RESOLVES_PER_REQUEST, force = false, errors, warmEpisodes = true, concurrency = 1, deadline } = opts;
  const existing = new Map((await getCatalogRows()).map((r) => [r.source_key, r]));
  const wanted: { key: string; run: () => Promise<CatalogRow> }[] = [];

  for (const row of sheet.watch) {
    if (!row.shelf) continue;
    const key = watchSourceKey(row);
    wanted.push({
      key,
      run: async () => {
        const r = await resolveWatch(row, sheet.services);
        const out: CatalogRow = {
          source_key: key, shelf: row.shelf!, title: r.title, service: r.service, link: r.link, poster_url: r.posterUrl,
          year: r.year, runtime_minutes: r.runtimeMinutes, resolved_at: new Date().toISOString(), sheet_row: row.row,
        };
        const foundOn = r.service ? serviceLabelFor(r.service) : "";
        if (row.foundOn !== foundOn || (r.link ?? "") !== row.link) {
          try { await writeWatchResult(row.row, foundOn, r.link ?? ""); } catch { /* sheet write is cosmetic */ }
        }
        return out;
      },
    });
  }
  for (const row of sheet.listen) {
    const key = listenSourceKey(row);
    wanted.push({
      key,
      run: async () => {
        const r = await resolveListen(row);
        return {
          source_key: key, shelf: "listen", title: r.title, service: r.feedUrl ? "podcast" : null, link: r.feedUrl, poster_url: r.posterUrl,
          year: null, runtime_minutes: null, resolved_at: new Date().toISOString(), sheet_row: row.row,
        };
      },
    });
  }

  const due = wanted.filter((w) => {
    const have = existing.get(w.key);
    return force || isDue(have, Date.now());
  });
  due.sort((a, b) => {
    const [ga, ta] = resolveOrder(existing.get(a.key));
    const [gb, tb] = resolveOrder(existing.get(b.key));
    return ga - gb || ta - tb;
  });
  const queue = due.slice(0, limit);
  const worker = async () => {
    for (let w = queue.shift(); w; w = queue.shift()) {
      if (deadline && Date.now() > deadline) return;   // the rest wait for the next pass
      const before = existing.get(w.key);
      try {
        const row = await w.run();
        await upsertCatalogRow(row);
        existing.set(w.key, row);
        // Warm a resolved show's episodes. A forced pass only warms shows that just
        // landed on a service; the cron re-checks the rest.
        const warm = row.service && (!force || !before?.service);
        if (warmEpisodes && row.shelf === "shows" && warm) {
          try { await showEpisodes(row); } catch { /* the cron tries again */ }
        }
      } catch (e) {
        // leave it unresolved; next request tries again
        errors?.push(`${w.key}: ${(e as Error).message}`);
      }
    }
  };
  await Promise.all(Array.from({ length: Math.max(1, concurrency) }, worker));
  // Only rows still in the sheet count.
  const keys = new Set(wanted.map((w) => w.key));
  return [...existing.values()].filter((r) => keys.has(r.source_key));
}

// What the server can see playing: the kitchen (Spotify, through Crate) and the
// Yoto. /api/today includes it; /api/playing serves it alone, for the tablet's
// quick refresh while something is playing.
export async function fetchPlaying(warnings: string[]): Promise<Playing[]> {
  const [kitchen, yoto] = await Promise.all([
    settle("crate", fetchKitchenPlaying(), warnings),
    settle("yoto", fetchYotoPlaying(), warnings),
  ]);
  return [kitchen, yoto].filter((p) => p !== null);
}

export async function buildToday(now = new Date()): Promise<Today> {
  const tz = process.env.HOME_TZ ?? "America/Denver";
  const date = localDateString(now, tz);
  const weekday = localWeekday(now, tz);
  const warnings: string[] = [];
  const family = parseFamily(process.env.FAMILY_MEMBERS);

  const sheet = await settle("sheet", freshSheet(), warnings);
  if (sheet && sheet.watch.some((r) => r.shelf && r.shelf !== "videos") && sheet.services.length === 0) {
    warnings.push("sheet: the Services tab is empty, so no shows or movies can be shown");
  }

  const dayStart = new Date(`${date}T00:00:00`);
  const [weather, eventsRaw, completions, cardRows, catalogRows, playing, withEpisodes, homeMovies, choresWeek] = await Promise.all([
    settle("weather", process.env.HOME_LATLON ? fetchWeather(process.env.HOME_LATLON, tz) : Promise.resolve(null), warnings),
    settle("calendar", fetchEvents(isoAtLocal(date, "00:00", tz), isoAtLocal(addDays(date, 2), "00:00", tz)), warnings),
    settle("jobs", getCompletions(weekStart(date, weekday), date), warnings),
    settle("cards", getCardRows(), warnings),
    sheet ? settle("catalog", syncCatalog(sheet), warnings) : Promise.resolve(null),
    fetchPlaying(warnings),
    settle("episodes", getShowsWithEpisodes(), warnings),
    settle("home movies", fetchHomeMovies(), warnings),
    sheet ? settle("chores", loadChoresWeek(sheet, now), warnings) : Promise.resolve(null),
  ]);
  void dayStart;

  const all = eventsRaw ? normalizeEvents(eventsRaw, family) : [];
  const tomorrow = addDays(date, 1);
  const events = all.filter((e) => e.start.slice(0, 10) === date || (e.allDay && e.start <= date && (e.end ?? date) > date));
  const tomorrowFirst: TodayEvent | null = all.find((e) => e.start.slice(0, 10) === tomorrow) ?? null;

  return {
    generatedAt: now.toISOString(),
    date,
    tz,
    weather,
    events,
    tomorrowFirst,
    jobs: sheet ? buildJobsBlocks(legacyJobs(sheet), sheet.bounties, completions ?? new Set(), date, tz, now) : [],
    chores: choresWeek ? overview(choresWeek) : null,
    cards: cardRows ? activeCards(cardRows, now.toISOString()) : [],
    playing,
    catalog: catalogRows && sheet ? toCatalogItems(catalogRows, sheet.services, withEpisodes ?? undefined) : [],
    homeMovies: homeMovies ?? [],
    makes: sheet ? toMakes(sheet.makes) : [],
    warnings,
  };
}

// The old tablet app reads `jobs`: the kids' daily chores, and weekly ones on their day.
function legacyJobs(sheet: SheetData) {
  const kids = new Set(household().kids.map((k) => k.toLowerCase()));
  return choreRows(sheet)
    .filter((c) => kids.has(c.who.toLowerCase()) && (c.freq.kind === "daily" || c.days.length > 0))
    .map((c) => ({ row: c.row, kid: c.who, title: c.title, days: c.freq.kind === "daily" ? [1, 2, 3, 4, 5, 6, 7] : c.days }));
}

// Google Calendar wants RFC3339 with an offset. Build "YYYY-MM-DDTHH:MM:00" in
// the household zone by asking Intl for that zone's offset on that date.
export function isoAtLocal(ymd: string, hhmm: string, tz: string): string {
  const guess = new Date(`${ymd}T${hhmm}:00Z`);
  const parts = new Intl.DateTimeFormat("en-US", { timeZone: tz, timeZoneName: "longOffset" }).formatToParts(guess);
  const off = parts.find((p) => p.type === "timeZoneName")?.value ?? "GMT";
  const m = off.match(/GMT([+-])(\d{2}):?(\d{2})?/);
  const sign = m?.[1] ?? "+";
  const hh = m?.[2] ?? "00";
  const mm = m?.[3] ?? "00";
  return `${ymd}T${hhmm}:00${sign}${hh}:${mm}`;
}
