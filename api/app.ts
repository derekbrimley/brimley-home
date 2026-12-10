import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authenticate } from "../lib/auth";
import { fetchLatestApp } from "../lib/appUpdate";

// GET /api/app — the newest tablet build: { latest: { versionCode, versionName,
// url, sha256, publishedAt } | null }. The url is a signed link good for 15 minutes.
// Only the tablet's token may ask, since the APK has that token inside it.
export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "GET") return res.status(405).end();
  if (authenticate(req.headers.authorization) !== "tablet") return res.status(401).json({ error: "Unauthorized" });
  res.setHeader("Cache-Control", "no-store");
  try {
    return res.status(200).json({ latest: await fetchLatestApp() });
  } catch (e) {
    return res.status(502).json({ error: e instanceof Error ? e.message : "Couldn't read the latest build" });
  }
}
