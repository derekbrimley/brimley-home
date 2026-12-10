// The tablet app's newest build. CI (.github/workflows/tablet.yml) uploads the signed
// APK and a small latest.json to a private Supabase Storage bucket; the tablet asks
// GET /api/app and gets the version plus a short-lived link to download it. The APK
// carries the tablet's API token, so it is never public.
import { supabaseAdmin } from "./supabaseAdmin";

export const APP_BUCKET = "tablet-app";
export const LATEST_PATH = "latest.json";
const LINK_SECONDS = 15 * 60;

export interface LatestApp {
  versionCode: number;
  versionName: string;
  path: string;
  publishedAt: string | null;
  sha256: string | null;
}

// latest.json as CI writes it; anything malformed is "no update known".
export function parseLatest(raw: unknown): LatestApp | null {
  if (!raw || typeof raw !== "object") return null;
  const o = raw as Record<string, unknown>;
  const versionCode = Number(o.versionCode);
  const path = typeof o.path === "string" ? o.path.trim() : "";
  if (!Number.isInteger(versionCode) || versionCode <= 0 || !path || path.includes("..")) return null;
  return {
    versionCode,
    versionName: typeof o.versionName === "string" && o.versionName ? o.versionName : String(versionCode),
    path,
    publishedAt: typeof o.publishedAt === "string" ? o.publishedAt : null,
    sha256: typeof o.sha256 === "string" && /^[0-9a-f]{64}$/i.test(o.sha256) ? o.sha256.toLowerCase() : null,
  };
}

export async function fetchLatestApp(): Promise<(LatestApp & { url: string }) | null> {
  const bucket = supabaseAdmin().storage.from(APP_BUCKET);
  const { data, error } = await bucket.download(LATEST_PATH);
  if (error || !data) return null; // nothing published yet
  const latest = parseLatest(JSON.parse(await data.text()));
  if (!latest) return null;
  const signed = await bucket.createSignedUrl(latest.path, LINK_SECONDS);
  if (signed.error || !signed.data) throw new Error(`Couldn't sign ${latest.path}: ${signed.error?.message}`);
  return { ...latest, url: signed.data.signedUrl };
}
