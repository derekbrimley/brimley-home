import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authenticate } from "../lib/auth";
import { buildToday } from "../lib/today";
import { refreshWatch } from "../lib/watchRefresh";

// GET /api/today — everything the home screen shows, assembled server-side.
// POST /api/today — the Watch page's Refresh: re-read the family sheet and re-check
// its titles now (at most once every 2 minutes; a tap sooner does no work), then
// answer { refreshed, retryInSeconds, checked, today } with the updated payload.
export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "GET" && req.method !== "POST") return res.status(405).end();
  const who = authenticate(req.headers.authorization);
  if (!who) return res.status(401).json({ error: "Unauthorized" });
  res.setHeader("Cache-Control", "no-store");
  if (req.method === "GET") return res.status(200).json(await buildToday());

  let refresh;
  try {
    refresh = await refreshWatch();
  } catch (e) {
    return res.status(502).json({ error: `Couldn't read the family sheet: ${(e as Error).message}` });
  }
  if (refresh.refreshed) console.log(JSON.stringify({ watchRefresh: who, checked: refresh.checked, errors: refresh.errors }));
  const { refreshed, retryInSeconds, checked } = refresh;
  return res.status(200).json({ refreshed, retryInSeconds, checked, today: await buildToday() });
}
