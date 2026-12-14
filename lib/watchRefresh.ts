// The Watch page's Refresh: re-read the family sheet now and re-check its titles,
// instead of waiting for the 10-minute sheet cache and the nightly cron. Kids can
// reach the button, so a tap inside the cooldown does no work and just answers with
// the current shelf; the cron's secret never leaves the server.
import { getKv, setKv } from "./queries";
import { freshSheet, syncCatalog } from "./today";

export const REFRESH_COOLDOWN_MS = 2 * 60 * 1000;
// Under the tablet's 90 s wait, with room left to build /api/today afterwards.
const REFRESH_BUDGET_MS = 45 * 1000;
const REFRESH_CONCURRENCY = 4;
const KV_KEY = "watch_refresh";

// Seconds until another refresh may run, or 0 when one may run now.
export function cooldownLeft(lastStartedAt: string | null | undefined, now: number, cooldownMs = REFRESH_COOLDOWN_MS): number {
  const last = lastStartedAt ? Date.parse(lastStartedAt) : NaN;
  if (!Number.isFinite(last) || last > now) return 0;
  return Math.max(0, Math.ceil((last + cooldownMs - now) / 1000));
}

export interface WatchRefresh { refreshed: boolean; retryInSeconds: number; checked: number; errors: string[] }

export async function refreshWatch(now = Date.now()): Promise<WatchRefresh> {
  const last = await getKv<{ startedAt: string }>(KV_KEY);
  const wait = cooldownLeft(last?.startedAt, now);
  if (wait > 0) return { refreshed: false, retryInSeconds: wait, checked: 0, errors: [] };
  // Claim the slot before the slow part, so a second tap meanwhile is turned away.
  await setKv(KV_KEY, { startedAt: new Date(now).toISOString() });
  const errors: string[] = [];
  const sheet = await freshSheet(true);
  const rows = await syncCatalog(sheet, {
    limit: Number.MAX_SAFE_INTEGER,
    force: true,
    errors,
    concurrency: REFRESH_CONCURRENCY,
    deadline: now + REFRESH_BUDGET_MS,
  });
  const checked = rows.filter((r) => r.resolved_at && Date.parse(r.resolved_at) >= now).length;
  return { refreshed: true, retryInSeconds: Math.ceil(REFRESH_COOLDOWN_MS / 1000), checked, errors };
}
