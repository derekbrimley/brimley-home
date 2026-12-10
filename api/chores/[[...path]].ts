import type { VercelRequest, VercelResponse } from "@vercel/node";
import { timingSafeEqual } from "crypto";
import { authenticate } from "../../lib/auth";
import { choreId } from "../../lib/chores";
import { choreRows, household, loadChoresWeek } from "../../lib/choresLoad";
import { approveKidWeek, getApprovedKidWeeks, markChore, recordBountyClaim, setKidReady, setSheetCache, unmarkChore } from "../../lib/queries";
import { subPath } from "../../lib/route";
import { writeBountyStatus } from "../../lib/sheet";
import { freshSheet } from "../../lib/today";
import { addDays, localDateString, localWeekday } from "../../lib/time";

// GET  /api/chores                  the week: everyone's chores, kids' days, bounties
// GET  /api/chores/approved         kids' approved weeks from the last 4 weeks, with place (Zo's reward job)
// POST /api/chores/done             { choreId, done, date? }  tick or untick
// POST /api/chores/approve          { kid, code? }            a parent okays a kid's week
// POST /api/chores/claim            { row }                   a kid's "I did it" on a bounty
// POST /api/chores/bounty-approve   { row, code? }            a parent okays a bounty (paid by hand)
// A parent's own token (HOME_PARENTS names, e.g. "derek") needs no code; the tablet
// sends HOME_PARENT_CODE.
export default async function handler(req: VercelRequest, res: VercelResponse) {
  const who = authenticate(req.headers.authorization);
  if (!who) return res.status(401).json({ error: "Unauthorized" });
  res.setHeader("Cache-Control", "no-store");
  const tz = process.env.HOME_TZ ?? "America/Denver";
  const { kids, parents } = household();
  const me = parents.find((p) => p.toLowerCase() === who.toLowerCase()) ?? null;
  const path = subPath(req.url, "/api/chores").join("/");
  const body = (req.body ?? {}) as Record<string, unknown>;

  if (req.method === "GET" && path === "approved") {
    const since = addDays(localDateString(new Date(), tz), -28);
    const rows = await getApprovedKidWeeks(since);
    const approved = rows.filter((r) => r.approved_at).map((r) => {
      const ahead = rows.filter((o) => o.week === r.week && o.approved_at && o.ready_at && r.ready_at && o.ready_at < r.ready_at).length;
      return { week: r.week, kid: r.kid, place: r.ready_at ? ahead + 1 : null, approvedAt: r.approved_at, approvedBy: r.approved_by };
    });
    return res.status(200).json({ approved });
  }

  const sheet = await freshSheet();
  const send = async () => res.status(200).json({ ...(await loadChoresWeek(sheet)), me, isParent: me !== null });

  if (req.method === "GET" && path === "") return send();
  if (req.method !== "POST") return res.status(405).end();

  const parentOk = () => me !== null || codeMatches(body.code);
  const today = localDateString(new Date(), tz);
  const weekStart = addDays(today, -(localWeekday(new Date(), tz) - 1));

  if (path === "done") {
    const id = typeof body.choreId === "string" ? body.choreId : "";
    const chore = choreRows(sheet).find((c) => choreId(c.who, c.title) === id);
    if (!chore) return res.status(404).json({ error: "no such chore" });
    const isKid = kids.some((k) => k.toLowerCase() === chore.who.toLowerCase());
    const kidDaily = isKid && (chore.freq.kind === "daily" || chore.freq.kind === "few");
    const date = kidDaily && typeof body.date === "string" && /^\d{4}-\d{2}-\d{2}$/.test(body.date) && body.date >= weekStart && body.date <= today ? body.date : today;
    try {
      if (body.done !== false) await markChore(date, id, who);
      else await unmarkChore(id, kidDaily ? date : weekStart, kidDaily ? date : addDays(weekStart, 6));
    } catch (e) {
      return res.status(502).json({ error: (e as Error).message });
    }
    if (isKid) {
      const week = await loadChoresWeek(sheet);
      const p = week.people.find((x) => x.name.toLowerCase() === chore.who.toLowerCase());
      if (p && p.status === "ready" && !p.readyAt) await setKidReady(weekStart, p.name, new Date().toISOString());
      if (p && p.status === "working") await setKidReady(weekStart, p.name, null);
    }
    return send();
  }

  if (path === "approve") {
    if (!parentOk()) return res.status(403).json({ error: "wrong code" });
    const kid = kids.find((k) => k.toLowerCase() === String(body.kid ?? "").toLowerCase());
    if (!kid) return res.status(404).json({ error: "no such kid" });
    const week = await loadChoresWeek(sheet);
    const p = week.people.find((x) => x.name === kid)!;
    if (p.status === "working" && body.force !== true) return res.status(409).json({ error: `${kid}'s week isn't finished` });
    if (!p.readyAt) await setKidReady(weekStart, kid, new Date().toISOString());
    await approveKidWeek(weekStart, kid, me ?? "code");
    return send();
  }

  if (path === "claim" || path === "bounty-approve") {
    const row = Number(body.row);
    const bounty = sheet.bounties.find((b) => b.row === row);
    if (!bounty) return res.status(404).json({ error: "no such bounty" });
    if (path === "claim") {
      if (bounty.status !== "open") return res.status(409).json({ error: `bounty is ${bounty.status}` });
      await recordBountyClaim(row, bounty.title, bounty.kid, bounty.amountCents);
      await writeBountyStatus(row, "waiting");
      bounty.status = "waiting";
    } else {
      if (!parentOk()) return res.status(403).json({ error: "wrong code" });
      if (bounty.status !== "waiting") return res.status(409).json({ error: `bounty is ${bounty.status}` });
      await writeBountyStatus(row, "approved");
      bounty.status = "approved";
    }
    await setSheetCache(sheet);
    return send();
  }

  return res.status(404).json({ error: "Not found" });
}

function codeMatches(code: unknown): boolean {
  const want = process.env.HOME_PARENT_CODE ?? "";
  if (!want || typeof code !== "string") return false;
  const a = Buffer.from(code), b = Buffer.from(want);
  return a.length === b.length && timingSafeEqual(a, b);
}
