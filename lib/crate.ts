// Music comes from Crate, through a household token (read + play). Shapes here
// mirror Crate's api/spotify/[[...path]].ts and api/crates/index.ts (?shelves=n).
import type { MusicDevice, Playing } from "./types";

export interface CrateShelf {
  id: string;
  name: string;
  items: CrateAlbum[];
}

export interface CrateAlbum {
  id: number;
  title: string;
  creator: string;
  imageUrl: string | null;
  uri: string;           // spotify:album:… or spotify:playlist:…
  mediaType: string;
}

interface CrateState {
  playing: {
    uri: string; name: string; artist: string; image_url: string | null;
    duration: number; position: number; paused: boolean;
    album: { id: string; name: string; artist: string; image_url: string | null; uri: string } | null;
  } | null;
  device: { id: string; name: string; type: string; volume_percent: number | null } | null;
}

interface CrateDevice { id: string; name: string; type: string; is_active: boolean }

interface CrateItem { id: number; title: string; creator: string; image_url: string | null; external_uri: string | null; media_type: string }
interface CrateShelvesResponse { shelves?: { id: string; name: string; items: CrateItem[] }[] }

function configured(): { base: string; token: string } | null {
  const base = process.env.CRATE_API_URL;
  const token = process.env.CRATE_TOKEN;
  if (!base || !token) return null;
  return { base: base.replace(/\/$/, ""), token };
}

async function crate<T>(path: string, init: RequestInit = {}, timeoutMs = 9000): Promise<T> {
  const c = configured();
  if (!c) throw new Error("CRATE_API_URL / CRATE_TOKEN not set");
  const ctrl = new AbortController();
  const t = setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    const res = await fetch(`${c.base}/api${path}`, {
      ...init,
      headers: { Authorization: `Bearer ${c.token}`, "Content-Type": "application/json", ...(init.headers ?? {}) },
      signal: ctrl.signal,
    });
    if (!res.ok) {
      let msg = `Crate ${res.status}`;
      try { msg = ((await res.json()) as { error?: string }).error ?? msg; } catch { /* keep */ }
      throw new Error(msg);
    }
    if (res.status === 204) return undefined as T;
    return (await res.json()) as T;
  } finally {
    clearTimeout(t);
  }
}

// Whether a device is the tablet: its name holds KITCHEN_DEVICE_NAME.
export function isKitchenDevice(name: string | null | undefined, wantedName = process.env.KITCHEN_DEVICE_NAME): boolean {
  return !!name && !!wantedName && name.toLowerCase().includes(wantedName.toLowerCase());
}

export function toPlaying(state: CrateState, wantedName = process.env.KITCHEN_DEVICE_NAME): Playing | null {
  const p = state.playing;
  if (!p) return null;
  const device = state.device?.name ?? null;
  return {
    target: "kitchen",
    title: p.album?.name ?? p.name,
    subtitle: [p.album ? p.album.artist : p.artist, p.name].filter(Boolean).join(" · ") || null,
    imageUrl: p.album?.image_url ?? p.image_url,
    isPlaying: !p.paused,
    positionMs: p.position,
    durationMs: p.duration,
    device,
    here: isKitchenDevice(device, wantedName),
  };
}

export async function fetchKitchenPlaying(): Promise<Playing | null> {
  if (!configured()) return null;
  const state = await crate<CrateState>("/spotify/state", {}, 6000);
  return toPlaying(state);
}

// Shelves come ranked from Crate (`?shelves=n`): each crate's pool in the same
// weighted-random order its own page shows, cut to n. Items without a Spotify
// uri can't be started from here and are dropped.
export const SHELF_SIZE = 8;

export function toShelves(resp: CrateShelvesResponse): CrateShelf[] {
  return (resp.shelves ?? []).map((s) => ({
    id: s.id,
    name: s.name,
    items: s.items
      .filter((i) => i.external_uri)
      .map((i) => ({ id: i.id, title: i.title, creator: i.creator, imageUrl: i.image_url, uri: i.external_uri!, mediaType: i.media_type })),
  }));
}

export async function fetchShelves(): Promise<CrateShelf[]> {
  return toShelves(await crate<CrateShelvesResponse>(`/crates?shelves=${SHELF_SIZE}`));
}

// The home screen's Music card shows one crate, scrolled in place: the one the
// tablet picked (?crate=, its id or name, case-insensitive), else HOME_CRATE,
// else the first crate with anything in it. A picked crate that has since gone
// falls back the same way.
export const HOME_CRATE_SIZE = 60;

function findCrate(shelves: CrateShelf[], wanted: string | undefined): CrateShelf | undefined {
  const w = wanted?.trim().toLowerCase();
  return w ? shelves.find((s) => s.id.toLowerCase() === w || s.name.toLowerCase() === w) : undefined;
}

export function pickCrate(shelves: CrateShelf[], wanted: string | undefined): CrateShelf | null {
  return findCrate(shelves, wanted) ?? shelves.find((s) => s.items.length > 0) ?? shelves[0] ?? null;
}

export async function fetchHomeCrate(chosen?: string): Promise<CrateShelf | null> {
  const shelves = toShelves(await crate<CrateShelvesResponse>(`/crates?shelves=${HOME_CRATE_SIZE}`));
  return pickHomeCrate(shelves, chosen, process.env.HOME_CRATE);
}

export function pickHomeCrate(shelves: CrateShelf[], chosen: string | undefined, homeCrate: string | undefined): CrateShelf | null {
  return findCrate(shelves, chosen) ?? pickCrate(shelves, homeCrate);
}

// The kitchen speaker is found by name (KITCHEN_DEVICE_NAME, substring match,
// case-insensitive). With a name set and the tablet asleep, nothing is picked,
// so the tablet wakes its Spotify app and retries rather than the album
// landing on a laptop or Chromecast that happens to be active. Without a name,
// whatever device is active (or the only one) is used.
export function pickDevice(devices: CrateDevice[], wantedName: string | undefined): CrateDevice | null {
  const real = devices.filter((d) => !/web player/i.test(d.name));
  if (wantedName) return real.find((d) => isKitchenDevice(d.name, wantedName)) ?? null;
  return real.find((d) => d.is_active) ?? (real.length === 1 ? real[0] : null);
}

// Names what Spotify can see, so "isn't on" explains itself (an idle phone
// app drops off the list; a different account never shows up).
export function noDeviceMessage(devices: CrateDevice[]): string {
  const names = devices.filter((d) => !/web player/i.test(d.name)).map((d) => d.name);
  return `The kitchen speaker isn't on (${names.length ? `Spotify sees: ${names.join(", ")}` : "Spotify sees no devices"})`;
}

export async function playOnKitchen(uri: string, source = "kitchen"): Promise<{ device: string }> {
  const { devices } = await crate<{ devices: CrateDevice[] }>("/spotify/devices");
  const device = pickDevice(devices, process.env.KITCHEN_DEVICE_NAME);
  if (!device) throw new Error(noDeviceMessage(devices));
  await crate<void>("/spotify/play", { method: "PUT", body: JSON.stringify({ spotify_uri: uri, device_id: device.id, source }) }, 12000);
  return { device: device.name };
}

export type ControlAction = "resume" | "pause" | "next" | "previous";

export async function controlKitchen(action: ControlAction): Promise<void> {
  await crate<void>("/spotify/control", { method: "PUT", body: JSON.stringify({ action }) }, 8000);
}

// Every device Spotify can see right now, for the "playing on" picker. Browser
// web players are left out, as everywhere else. The tablet comes first.
export function toMusicDevices(devices: CrateDevice[], wantedName = process.env.KITCHEN_DEVICE_NAME): MusicDevice[] {
  return devices
    .filter((d) => !/web player/i.test(d.name))
    .map((d) => ({ id: d.id, name: d.name, type: d.type, isActive: d.is_active, here: isKitchenDevice(d.name, wantedName) }))
    .sort((a, b) => Number(b.here) - Number(a.here));
}

export async function fetchMusicDevices(): Promise<MusicDevice[]> {
  const { devices } = await crate<{ devices: CrateDevice[] }>("/spotify/devices", {}, 6000);
  return toMusicDevices(devices);
}

// Moves what's playing to another device, same track and position.
export async function moveMusic(deviceId: string): Promise<void> {
  await crate<void>("/spotify/transfer", { method: "PUT", body: JSON.stringify({ device_id: deviceId }) }, 8000);
}
