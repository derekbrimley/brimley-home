// Chores: the sheet's Chores tab, turned into each person's week.
//
// Kids tick daily chores each day and weekly ones once; their week passes with
// KID_DAYS_NEEDED full days of daily chores plus every weekly chore, and then waits
// for a parent's code. Grown-ups' daily and 2-3x-a-week chores are a reference list
// only; everything weekly and longer is tracked. A weekly chore is due every week; a
// longer one comes due its interval after it was last done (staggered from
// CHORES_EPOCH when it never has been) and, if it rolls over, stays due until done.
import type { BountyRow } from "./sheet";
import type { ChorePerson, ChoreItem, ChoresWeek, ChoresOverview, TodayBounty } from "./types";
import { addDays } from "./time";

export const KID_DAYS_NEEDED = 5;
// The Monday the chore list started. A chore never done is spread out from here,
// so the first month doesn't land every monthly chore in week one.
export const CHORES_EPOCH = "2026-11-30";

export type Freq =
  | { kind: "daily" }
  | { kind: "few" }            // 2-3x a week
  | { kind: "weekly" }
  | { kind: "interval"; days: number };

export interface ChoreRow {
  row: number;
  who: string;
  title: string;
  freq: Freq;
  freqLabel: string;
  days: number[];      // the Day column, 1=Mon..7=Sun; empty = any day
  months: number[];    // 1..12; empty = all year
  rollOver: boolean;
  area: string;
  notes: string;
}

const slug = (s: string) => s.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
export function choreId(who: string, title: string): string {
  return `${slug(who)}|${slug(title)}`;
}

export function parseFreq(s: string): Freq | null {
  const v = s.toLowerCase().replace(/\s+/g, " ").trim();
  if (!v) return null;
  if (/^(daily|every day|everyday)$/.test(v)) return { kind: "daily" };
  if (/few|2-3|2–3|2x|3x|twice a week|several/.test(v)) return { kind: "few" };
  if (/^(weekly|every week|1x week|once a week)$/.test(v)) return { kind: "weekly" };
  if (/^(biweekly|fortnightly)$/.test(v)) return { kind: "interval", days: 14 };
  if (/^(monthly|every month)$/.test(v)) return { kind: "interval", days: 30 };
  if (/^quarterly$/.test(v)) return { kind: "interval", days: 91 };
  if (/^(yearly|annually|annual|every year|once a year)$/.test(v)) return { kind: "interval", days: 365 };
  const m = v.match(/^every (\d+)(?:\s*[-–]\s*(\d+))? (day|week|month|year)s?$/);
  if (m) {
    const n = Number(m[1]);
    const unit = { day: 1, week: 7, month: 30.44, year: 365 }[m[3] as "day" | "week" | "month" | "year"];
    const days = Math.round(n * unit);
    if (days <= 1) return { kind: "daily" };
    if (days === 7) return { kind: "weekly" };
    return { kind: "interval", days };
  }
  return null;
}

const MONTHS = ["jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"];
// "Apr–Oct" | "Apr-May, Nov" | "Oct" | "Nov–Feb" (wraps) | "" (all year)
export function parseMonths(s: string): number[] {
  const out = new Set<number>();
  for (const part of s.toLowerCase().split(/[,;]/)) {
    const ends = part.split(/[–—-]|\bto\b/).map((x) => MONTHS.indexOf(x.trim().slice(0, 3))).filter((i) => i >= 0);
    if (ends.length === 0) continue;
    const [a, b] = [ends[0], ends[ends.length - 1]];
    for (let i = a; ; i = (i + 1) % 12) {
      out.add(i + 1);
      if (i === b) break;
    }
  }
  return [...out].sort((x, y) => x - y);
}

type Grid = string[][];
const cell = (r: string[] | undefined, i: number) => (r?.[i] ?? "").toString().trim();

// Chores tab: Who · Chore · How often · Day · Months · If missed · Area · Notes
export function parseChores(grid: Grid, parseDays: (s: string) => number[]): ChoreRow[] {
  return grid.slice(1).flatMap((r, i) => {
    const who = cell(r, 0);
    const title = cell(r, 1);
    const freq = parseFreq(cell(r, 2));
    if (!who || !title || !freq) return [];
    const dayCell = cell(r, 3);
    const missed = cell(r, 5).toLowerCase();
    return [{
      row: i + 2,
      who,
      title,
      freq,
      freqLabel: cell(r, 2).toLowerCase(),
      days: dayCell ? parseDays(dayCell) : [],
      months: parseMonths(cell(r, 4)),
      rollOver: missed ? !missed.startsWith("skip") : freq.kind !== "daily" && freq.kind !== "few",
      area: cell(r, 6),
      notes: cell(r, 7),
    }];
  });
}

// ── renames ──────────────────────────────────────────────────────────────────

// A chore's ticks are keyed by its title, so renaming it in the sheet would orphan
// them (and empty the days they filled). When the sheet changes, a chore that
// vanished and one that appeared for the same person are the same chore if they sit
// on the same row, or if they are that person's only change of that frequency.
export function choreRenames(before: ChoreRow[], after: ChoreRow[]): { from: string; to: string }[] {
  const id = (c: ChoreRow) => choreId(c.who, c.title);
  const kind = (c: ChoreRow) => (c.freq.kind === "few" ? "daily" : c.freq.kind);
  const beforeIds = new Set(before.map(id));
  const afterIds = new Set(after.map(id));
  const gone = before.filter((c) => !afterIds.has(id(c)));
  const added = after.filter((c) => !beforeIds.has(id(c)));
  const out: { from: string; to: string }[] = [];
  const used = new Set<string>();
  const take = (o: ChoreRow, n: ChoreRow) => {
    out.push({ from: id(o), to: id(n) });
    used.add(id(o));
    used.add(id(n));
  };
  for (const o of gone) {
    const n = added.find((a) => a.row === o.row && slug(a.who) === slug(o.who) && !used.has(id(a)));
    if (n) take(o, n);
  }
  for (const o of gone) {
    if (used.has(id(o))) continue;
    const same = (c: ChoreRow) => slug(c.who) === slug(o.who) && kind(c) === kind(o) && !used.has(id(c));
    const olds = gone.filter(same);
    const news = added.filter(same);
    if (olds.length === 1 && news.length === 1) take(o, news[0]);
  }
  return out;
}

// ── dates ────────────────────────────────────────────────────────────────────


function inSeason(months: number[], from: string, to: string): boolean {
  if (months.length === 0) return true;
  let y = +from.slice(0, 4), m = +from.slice(5, 7);
  const endY = +to.slice(0, 4), endM = +to.slice(5, 7);
  for (;;) {
    if (months.includes(m)) return true;
    if (y > endY || (y === endY && m >= endM)) return false;
    m++;
    if (m > 12) { m = 1; y++; }
  }
}

function hash(s: string): number {
  let h = 0;
  for (const c of s) h = (h * 31 + c.charCodeAt(0)) >>> 0;
  return h;
}

// When an interval chore is next due. Never done: staggered across the first
// interval (seasonal ones are due at once, and wait for their months).
export function nextDue(c: ChoreRow, id: string, lastDone: string | null, weekStart: string): string {
  const days = c.freq.kind === "interval" ? c.freq.days : 7;
  // Seasonal chores recur each season even when last year's was done a bit late.
  const gap = c.months.length > 0 && days >= 60 ? Math.round(days * 0.8) : days;
  let due = lastDone ? addDays(lastDone, gap) : c.months.length > 0 ? CHORES_EPOCH : addDays(CHORES_EPOCH, hash(id) % days);
  if (!c.rollOver && c.months.length === 0) {
    while (due < weekStart) due = addDays(due, days);
  }
  return due;
}

// ── the week ─────────────────────────────────────────────────────────────────

export interface ChoreHistory {
  dates: Map<string, string[]>; // choreId -> dates done (any order)
}

export function historyFrom(rows: { date: string; job_id: string }[]): ChoreHistory {
  const dates = new Map<string, string[]>();
  for (const r of rows) {
    const list = dates.get(r.job_id) ?? [];
    list.push(r.date);
    dates.set(r.job_id, list);
  }
  return { dates };
}

export interface KidWeekRow { kid: string; ready_at: string | null; approved_at: string | null; approved_by: string | null; }

export interface ChoresInput {
  rows: ChoreRow[];
  bounties: BountyRow[];
  history: ChoreHistory;
  kidWeeks: KidWeekRow[];
  kids: string[];
  parents: string[];
  today: string;      // YYYY-MM-DD
  weekday: number;    // 1..7
}

const DAY_NAMES = ["", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

export function buildChoresWeek(input: ChoresInput): ChoresWeek {
  const { rows, history, today, weekday } = input;
  const weekStart = addDays(today, -(weekday - 1));
  const weekEnd = addDays(weekStart, 6);
  const lastWeekStart = addDays(weekStart, -7);
  const datesFor = (id: string) => history.dates.get(id) ?? [];
  const doneIn = (id: string, from: string, to: string) => datesFor(id).filter((d) => d >= from && d <= to);
  const lastDone = (id: string, before = "9999") => datesFor(id).filter((d) => d < before).sort().pop() ?? null;
  const dayLabel = (c: ChoreRow) => (c.days.length ? c.days.map((d) => DAY_NAMES[d]).join(", ") : null);

  const people: ChorePerson[] = [];
  const named = (n: string) => n.toLowerCase();
  const isKid = (n: string) => input.kids.some((k) => named(k) === named(n));

  // kids
  for (const kid of input.kids) {
    const mine = rows.filter((c) => named(c.who) === named(kid) && inSeason(c.months, weekStart, weekEnd));
    const daily = mine.filter((c) => c.freq.kind === "daily" || c.freq.kind === "few");
    const weekly = mine.filter((c) => c.freq.kind !== "daily" && c.freq.kind !== "few");
    const dueOn = (c: ChoreRow, wd: number) => c.days.length === 0 || c.days.includes(wd);
    const grid = [1, 2, 3, 4, 5, 6, 7].map((wd) => {
      const date = addDays(weekStart, wd - 1);
      const due = daily.filter((c) => dueOn(c, wd));
      const done = due.filter((c) => datesFor(choreId(kid, c.title)).includes(date)).length;
      return { date, due: due.length, done, full: due.length > 0 && done === due.length, future: date > today };
    });
    const daysComplete = grid.filter((d) => d.full).length;
    const daysNeeded = Math.min(KID_DAYS_NEEDED, grid.filter((d) => d.due > 0).length);
    const items: ChoreItem[] = [
      ...daily.filter((c) => dueOn(c, weekday)).map((c): ChoreItem => {
        const id = choreId(kid, c.title);
        return { id, title: c.title, kind: "daily", done: datesFor(id).includes(today), doneOn: datesFor(id).includes(today) ? today : null, due: today, overdue: false, day: null, area: c.area, notes: c.notes || null, freq: c.freqLabel };
      }),
      ...weekly.map((c): ChoreItem => {
        const id = choreId(kid, c.title);
        const d = doneIn(id, weekStart, weekEnd).sort().pop() ?? null;
        return { id, title: c.title, kind: "weekly", done: d !== null, doneOn: d, due: weekEnd, overdue: false, day: dayLabel(c), area: c.area, notes: c.notes || null, freq: c.freqLabel };
      }),
    ];
    const weeklyDone = items.filter((i) => i.kind === "weekly" && i.done).length;
    const weeklyTotal = items.filter((i) => i.kind === "weekly").length;
    const met = daysComplete >= daysNeeded && weeklyDone === weeklyTotal && (daysNeeded > 0 || weeklyTotal > 0);
    const kw = input.kidWeeks.find((w) => named(w.kid) === named(kid));
    const status = kw?.approved_at ? "approved" : met ? "ready" : "working";
    const bounties = input.bounties
      .filter((b) => b.status !== "paid" && (!b.kid || named(b.kid) === named(kid)))
      .map((b): TodayBounty => ({ row: b.row, title: b.title, amountCents: b.amountCents, status: b.status, kid: b.kid }));
    people.push({
      name: kid, kind: "kid", items, reference: [], status, place: null,
      days: grid.map(({ date, due, done, full }) => ({ date, due, done, full })),
      daysComplete, daysNeeded, weeklyDone, weeklyTotal,
      done: items.filter((i) => i.done).length, total: items.length,
      readyAt: met ? kw?.ready_at ?? null : null,
      bounties,
    });
  }

  // 1st, 2nd... among approved kids, by when they finished
  const finished = people.filter((p) => p.kind === "kid" && p.status === "approved")
    .sort((a, b) => (a.readyAt ?? "9").localeCompare(b.readyAt ?? "9"));
  finished.forEach((p, i) => { p.place = i + 1; });

  // grown-ups
  for (const parent of input.parents) {
    const mine = rows.filter((c) => named(c.who) === named(parent) && !isKid(c.who));
    const shared = rows.filter((c) => ["both", "either", "everyone", "anyone"].includes(named(c.who)));
    const reference = [...mine, ...shared]
      .filter((c) => (c.freq.kind === "daily" || c.freq.kind === "few") && inSeason(c.months, today, today))
      .map((c) => ({ title: c.title, freq: c.freqLabel, area: c.area, shared: shared.includes(c) }));
    const items: ChoreItem[] = [];
    for (const c of mine) {
      const id = choreId(parent, c.title);
      if (c.freq.kind === "daily" || c.freq.kind === "few") continue;
      if (c.freq.kind === "weekly") {
        if (!inSeason(c.months, weekStart, weekEnd)) continue;
        const d = doneIn(id, weekStart, weekEnd).sort().pop() ?? null;
        const missedLast = c.rollOver && lastWeekStart >= CHORES_EPOCH && inSeason(c.months, lastWeekStart, addDays(weekStart, -1))
          && doneIn(id, lastWeekStart, addDays(weekStart, -1)).length === 0;
        const due = c.days.length ? addDays(weekStart, c.days[0] - 1) : weekEnd;
        items.push({ id, title: c.title, kind: "weekly", done: d !== null, doneOn: d, due, overdue: missedLast && d === null, day: dayLabel(c), area: c.area, notes: c.notes || null, freq: c.freqLabel });
        continue;
      }
      const doneThisWeek = doneIn(id, weekStart, weekEnd).sort().pop() ?? null;
      const due = nextDue(c, id, lastDone(id, doneThisWeek ? weekStart : "9999"), weekStart);
      if (due > weekEnd) continue;
      const visible = c.rollOver ? inSeason(c.months, due < weekStart ? due : weekStart, weekEnd) : inSeason(c.months, weekStart, weekEnd);
      if (!visible) continue;
      items.push({ id, title: c.title, kind: "interval", done: doneThisWeek !== null, doneOn: doneThisWeek, due, overdue: !doneThisWeek && due < weekStart, day: dayLabel(c), area: c.area, notes: c.notes || null, freq: c.freqLabel });
    }
    items.sort((a, b) => Number(a.done) - Number(b.done) || Number(b.overdue) - Number(a.overdue) || a.due.localeCompare(b.due));
    people.push({
      name: parent, kind: "parent", items, reference, status: items.length > 0 && items.every((i) => i.done) ? "done" : "working", place: null,
      days: [], daysComplete: 0, daysNeeded: 0, weeklyDone: 0, weeklyTotal: 0,
      done: items.filter((i) => i.done).length, total: items.length, readyAt: null, bounties: [],
    });
  }

  return { weekStart, weekEnd, today, kidDaysNeeded: KID_DAYS_NEEDED, people };
}

export function overview(week: ChoresWeek): ChoresOverview {
  return {
    weekStart: week.weekStart,
    people: week.people.map((p) => ({
      name: p.name, kind: p.kind, done: p.done, total: p.total, status: p.status, place: p.place,
      daysComplete: p.daysComplete, daysNeeded: p.daysNeeded,
      overdue: p.items.filter((i) => i.overdue && !i.done).length,
      waitingBounties: p.bounties.filter((b) => b.status === "waiting").length,
    })),
  };
}

// For a kid's tick: has the week just become complete (or stopped being)?
export function kidMet(week: ChoresWeek, kid: string): boolean {
  const p = week.people.find((x) => x.kind === "kid" && x.name.toLowerCase() === kid.toLowerCase());
  return !!p && p.status !== "working";
}

export function listNames(env: string | undefined, fallback: string[]): string[] {
  const names = (env ?? "").split(",").map((s) => s.trim()).filter(Boolean);
  return names.length ? names : fallback;
}
