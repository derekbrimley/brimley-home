// Reads what the chore week needs (completions, kid weeks) and builds it.
import { buildChoresWeek, historyFrom, listNames } from "./chores";
import type { ChoreRow } from "./chores";
import { getChoreRows, getKidWeeks } from "./queries";
import type { SheetData } from "./sheet";
import { addDays, localDateString, localWeekday } from "./time";
import type { ChoresWeek } from "./types";

export function household() {
  return {
    kids: listNames(process.env.HOME_KIDS, ["Sylvie", "Holland"]),
    parents: listNames(process.env.HOME_PARENTS, ["Derek", "Ali"]),
  };
}

// The sheet's Chores tab, or (before it existed) the Jobs tab as kids' chores.
export function choreRows(sheet: SheetData): ChoreRow[] {
  if (sheet.chores?.length) return sheet.chores;
  return sheet.jobs.map((j) => ({
    row: j.row, who: j.kid, title: j.title,
    freq: j.days.length === 7 ? { kind: "daily" as const } : { kind: "weekly" as const },
    freqLabel: j.days.length === 7 ? "daily" : "weekly",
    days: j.days.length === 7 ? [] : j.days, months: [], rollOver: false, area: "", notes: "",
  }));
}

export async function loadChoresWeek(sheet: SheetData, now = new Date()): Promise<ChoresWeek> {
  const tz = process.env.HOME_TZ ?? "America/Denver";
  const today = localDateString(now, tz);
  const weekday = localWeekday(now, tz);
  const weekStart = addDays(today, -(weekday - 1));
  const [rows, kidWeeks] = await Promise.all([getChoreRows(addDays(today, -800)), getKidWeeks(weekStart)]);
  const { kids, parents } = household();
  return buildChoresWeek({
    rows: choreRows(sheet), bounties: sheet.bounties, history: historyFrom(rows), kidWeeks,
    kids, parents, today, weekday,
  });
}
