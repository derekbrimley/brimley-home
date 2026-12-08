import { describe, expect, it } from "vitest";
import { noDeviceMessage, pickCrate, pickHomeCrate, pickDevice, toMusicDevices, toPlaying, toShelves } from "./crate";

describe("toPlaying", () => {
  it("prefers the album over the track for the title", () => {
    const p = toPlaying({
      playing: { uri: "spotify:track:1", name: "California", artist: "Joni Mitchell", image_url: "t.jpg", duration: 228000, position: 134000, paused: false,
        album: { id: "a", name: "Blue", artist: "Joni Mitchell", image_url: "a.jpg", uri: "spotify:album:a" } },
      device: { id: "d", name: "Kitchen", type: "Speaker", volume_percent: 40 },
    }, "kitchen");
    expect(p).toEqual({ target: "kitchen", title: "Blue", subtitle: "Joni Mitchell · California", imageUrl: "a.jpg", isPlaying: true, positionMs: 134000, durationMs: 228000, device: "Kitchen", here: true });
  });
  it("names a device that isn't the tablet", () => {
    const p = toPlaying({
      playing: { uri: "spotify:track:1", name: "California", artist: "Joni Mitchell", image_url: null, duration: 1, position: 0, paused: true, album: null },
      device: { id: "d", name: "Living Room TV", type: "CastVideo", volume_percent: null },
    }, "DC-1");
    expect(p).toMatchObject({ device: "Living Room TV", here: false });
  });
  it("returns null when nothing is playing", () => {
    expect(toPlaying({ playing: null, device: null })).toBeNull();
  });
});

describe("toShelves", () => {
  it("keeps Crate's order and drops items with no uri", () => {
    const shelves = toShelves({
      shelves: [
        { id: "fav", name: "Favorites", items: [
          { id: 1, title: "Blue", creator: "Joni Mitchell", image_url: "b.jpg", external_uri: "spotify:album:b", media_type: "album" },
          { id: 3, title: "Broken", creator: "?", image_url: null, external_uri: null, media_type: "album" },
        ] },
        { id: "new", name: "Something new", items: [{ id: 2, title: "Pink Moon", creator: "Nick Drake", image_url: null, external_uri: "spotify:album:p", media_type: "album" }] },
      ],
    });
    expect(shelves.map((s) => [s.name, s.items.map((i) => i.title)])).toEqual([["Favorites", ["Blue"]], ["Something new", ["Pink Moon"]]]);
  });
});

describe("pickCrate", () => {
  const item = { id: 1, title: "Blue", creator: "Joni Mitchell", imageUrl: null, uri: "spotify:album:b", mediaType: "album" };
  const shelves = [
    { id: "empty", name: "Empty", items: [] },
    { id: "fav", name: "Favorites", items: [item] },
    { id: "kids", name: "Kids' Kitchen", items: [item] },
  ];
  it("finds HOME_CRATE by name or id, ignoring case", () => {
    expect(pickCrate(shelves, "kids' kitchen")?.id).toBe("kids");
    expect(pickCrate(shelves, "KIDS")?.id).toBe("kids");
  });
  it("falls back to the first crate with albums in it", () => {
    expect(pickCrate(shelves, undefined)?.id).toBe("fav");
    expect(pickCrate(shelves, "nope")?.id).toBe("fav");
    expect(pickCrate([], undefined)).toBeNull();
  });
  it("prefers the tablet's pick over HOME_CRATE, and falls back when it's gone", () => {
    expect(pickHomeCrate(shelves, "empty", "kids")?.id).toBe("empty");
    expect(pickHomeCrate(shelves, "gone", "kids")?.id).toBe("kids");
    expect(pickHomeCrate(shelves, undefined, "kids")?.id).toBe("kids");
    expect(pickHomeCrate(shelves, "", undefined)?.id).toBe("fav");
  });
});

describe("pickDevice", () => {
  const devices = [
    { id: "w", name: "Web Player (Chrome)", type: "Computer", is_active: true },
    { id: "k", name: "Kitchen Speaker", type: "Speaker", is_active: false },
    { id: "p", name: "Derek's Phone", type: "Smartphone", is_active: false },
  ];
  it("finds the kitchen by name and never picks a web player", () => {
    expect(pickDevice(devices, "kitchen")?.id).toBe("k");
    expect(pickDevice(devices, undefined)).toBeNull();
  });
  it("doesn't fall back to another device when the named one is asleep", () => {
    expect(pickDevice([devices[2], { ...devices[2], id: "l", is_active: true }], "kitchen")).toBeNull();
  });
  it("uses the active real device when no name is set", () => {
    expect(pickDevice([devices[1], { ...devices[2], is_active: true }], undefined)?.id).toBe("p");
  });
});

describe("noDeviceMessage", () => {
  it("lists the devices Spotify can see, minus web players", () => {
    expect(noDeviceMessage([
      { id: "1", name: "Derek's iPhone", type: "Smartphone", is_active: false },
      { id: "2", name: "Web Player (Chrome)", type: "Computer", is_active: false },
      { id: "3", name: "Living Room", type: "Speaker", is_active: false },
    ])).toBe("The kitchen speaker isn't on (Spotify sees: Derek's iPhone, Living Room)");
  });
  it("says so when Spotify sees nothing", () => {
    expect(noDeviceMessage([])).toBe("The kitchen speaker isn't on (Spotify sees no devices)");
  });
});

describe("toMusicDevices", () => {
  it("drops web players, marks the tablet and lists it first", () => {
    const list = toMusicDevices([
      { id: "m", name: "Derek's MacBook", type: "Computer", is_active: true },
      { id: "w", name: "Web Player (Chrome)", type: "Computer", is_active: false },
      { id: "t", name: "DC-1", type: "Tablet", is_active: false },
    ], "dc-1");
    expect(list.map((d) => [d.id, d.here, d.isActive])).toEqual([["t", true, false], ["m", false, true]]);
  });
});
