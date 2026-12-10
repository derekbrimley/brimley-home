import { supabaseAdmin } from "./supabaseAdmin";
import type { CardRow } from "./cards";
import type { CatalogRow } from "./catalog";
import { NOTE_KINDS, type NoteRow } from "./notes";
import type { SheetData } from "./sheet";

// ── kv (sheet cache) ─────────────────────────────────────────────────────────

export async function getSheetCache(): Promise<SheetData | null> {
  const { data } = await supabaseAdmin().from("kv").select("value").eq("key", "sheet").maybeSingle();
  return (data?.value as SheetData | undefined) ?? null;
}

export async function setSheetCache(sheet: SheetData): Promise<void> {
  await supabaseAdmin().from("kv").upsert({ key: "sheet", value: sheet, updated_at: new Date().toISOString() }, { onConflict: "key" });
}

// Small JSON values (Yoto's tokens, library and last command).
export async function getKv<T>(key: string): Promise<T | null> {
  const { data } = await supabaseAdmin().from("kv").select("value").eq("key", key).maybeSingle();
  return (data?.value as T | undefined) ?? null;
}

export async function setKv(key: string, value: unknown): Promise<void> {
  await supabaseAdmin().from("kv").upsert({ key, value, updated_at: new Date().toISOString() }, { onConflict: "key" });
}


// Source keys of shows whose cached episodes (kv episodes:<key>) have at least one
// season. Reads only the first season's number, not the episode lists.
export async function getShowsWithEpisodes(): Promise<Set<string>> {
  const { data } = await supabaseAdmin().from("kv").select("key, first:value->seasons->0->number").like("key", "episodes:%");
  const rows = (data ?? []) as unknown as { key: string; first: unknown }[];
  return new Set(rows.filter((r) => r.first != null).map((r) => r.key.slice("episodes:".length)));
}

// ── catalog ──────────────────────────────────────────────────────────────────

export async function getCatalogRows(): Promise<CatalogRow[]> {
  const { data } = await supabaseAdmin().from("catalog_items").select("*");
  return (data as CatalogRow[] | null) ?? [];
}

export async function upsertCatalogRow(row: CatalogRow): Promise<void> {
  await supabaseAdmin().from("catalog_items").upsert(row, { onConflict: "source_key" });
}

export async function deleteCatalogRowsExcept(keys: string[]): Promise<void> {
  if (keys.length === 0) {
    await supabaseAdmin().from("catalog_items").delete().neq("source_key", "");
    return;
  }
  await supabaseAdmin().from("catalog_items").delete().not("source_key", "in", `(${keys.map((k) => `"${k}"`).join(",")})`);
}

// ── jobs ─────────────────────────────────────────────────────────────────────

export async function getCompletions(fromDate: string, toDate: string): Promise<Set<string>> {
  const { data } = await supabaseAdmin().from("job_completions").select("date, job_id").gte("date", fromDate).lte("date", toDate);
  return new Set((data ?? []).map((r) => `${r.date}|${r.job_id}`));
}

export async function setCompletion(date: string, jobId: string, done: boolean): Promise<void> {
  const db = supabaseAdmin();
  if (done) await db.from("job_completions").upsert({ date, job_id: jobId }, { onConflict: "date,job_id" });
  else await db.from("job_completions").delete().eq("date", date).eq("job_id", jobId);
}

// ── chores (share job_completions: a kid's daily chore is ticked per date) ────

export async function getChoreRows(fromDate: string): Promise<{ date: string; job_id: string }[]> {
  const { data } = await supabaseAdmin().from("job_completions").select("date, job_id").gte("date", fromDate);
  return (data ?? []) as { date: string; job_id: string }[];
}

// Both throw on a failed write, so the tablet shows an error instead of a week
// without the tick.
export async function markChore(date: string, choreId: string, by: string | null): Promise<void> {
  const { error } = await supabaseAdmin().from("job_completions").upsert({ date, job_id: choreId, by }, { onConflict: "date,job_id" });
  if (error) throw new Error(`couldn't save the tick: ${error.message}`);
}

// Undo: a kid's daily chore for one date; anything else, every tick this week.
export async function unmarkChore(choreId: string, from: string, to: string): Promise<void> {
  const { error } = await supabaseAdmin().from("job_completions").delete().eq("job_id", choreId).gte("date", from).lte("date", to);
  if (error) throw new Error(`couldn't undo the tick: ${error.message}`);
}

// A chore renamed in the sheet: move its ticks to the new id (keeping any the new
// id already has).
export async function renameChoreTicks(from: string, to: string): Promise<void> {
  const db = supabaseAdmin();
  const { data, error } = await db.from("job_completions").select("date, completed_at, by").eq("job_id", from);
  if (error) throw new Error(error.message);
  if (!data?.length) return;
  const { error: upErr } = await db.from("job_completions")
    .upsert(data.map((r) => ({ ...r, job_id: to })), { onConflict: "date,job_id", ignoreDuplicates: true });
  if (upErr) throw new Error(upErr.message);
  await db.from("job_completions").delete().eq("job_id", from);
}

export interface KidWeek { week: string; kid: string; ready_at: string | null; approved_at: string | null; approved_by: string | null; }

export async function getKidWeeks(week: string): Promise<KidWeek[]> {
  const { data } = await supabaseAdmin().from("kid_weeks").select("*").eq("week", week);
  return (data ?? []) as KidWeek[];
}

export async function getApprovedKidWeeks(sinceWeek: string): Promise<KidWeek[]> {
  const { data } = await supabaseAdmin().from("kid_weeks").select("*").gte("week", sinceWeek).order("week");
  return (data ?? []) as KidWeek[];
}

export async function setKidReady(week: string, kid: string, readyAt: string | null): Promise<void> {
  await supabaseAdmin().from("kid_weeks").upsert({ week, kid, ready_at: readyAt }, { onConflict: "week,kid" });
}

export async function approveKidWeek(week: string, kid: string, by: string): Promise<void> {
  await supabaseAdmin().from("kid_weeks").upsert({ week, kid, approved_at: new Date().toISOString(), approved_by: by }, { onConflict: "week,kid" });
}

export async function recordBountyClaim(row: number, title: string, kid: string | null, amountCents: number): Promise<void> {
  await supabaseAdmin().from("bounty_claims").insert({ sheet_row: row, title, kid, amount_cents: amountCents });
}

// ── cards ────────────────────────────────────────────────────────────────────

// Notes never expire, so they are read apart from the other kinds: only the
// newest is a day card, and they can't push a birthday out of the 100.
export async function getCardRows(): Promise<CardRow[]> {
  const db = supabaseAdmin();
  const [others, note] = await Promise.all([
    db.from("cards").select("*").not("kind", "in", `(${NOTE_KINDS.join(",")})`).order("id", { ascending: false }).limit(100),
    db.from("cards").select("*").in("kind", [...NOTE_KINDS]).order("id", { ascending: false }).limit(1),
  ]);
  if (others.error) throw new Error(others.error.message);
  if (note.error) throw new Error(note.error.message);
  return [...((note.data as CardRow[] | null) ?? []), ...((others.data as CardRow[] | null) ?? [])];
}

export async function getNoteRows(limit: number): Promise<NoteRow[]> {
  const { data, error } = await supabaseAdmin()
    .from("cards").select("id, kind, body, data, created_at").in("kind", [...NOTE_KINDS])
    .order("id", { ascending: false }).limit(limit);
  if (error) throw new Error(error.message);
  return (data as NoteRow[] | null) ?? [];
}

export async function insertCard(card: Omit<CardRow, "id">): Promise<CardRow> {
  const { data, error } = await supabaseAdmin().from("cards").insert(card).select().single();
  if (error) throw new Error(error.message);
  return data as CardRow;
}

export async function deleteCard(id: number): Promise<void> {
  await supabaseAdmin().from("cards").delete().eq("id", id);
}

// Drop earlier lunch menus for the same week, so a resend replaces rather than stacks.
export async function deleteLunchCards(weekOf: string): Promise<void> {
  const { error } = await supabaseAdmin().from("cards").delete().eq("kind", "lunch_menu").eq("data->>week_of", weekOf);
  if (error) throw new Error(error.message);
}
