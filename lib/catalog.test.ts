import { describe, expect, it } from "vitest";
import { bestTmdbResult, splitTitleYear, pickOffer, pickService, tagForTv, toCatalogItems, youtubeId, type CatalogRow } from "./catalog";

describe("youtubeId", () => {
  it("reads ids from the usual link shapes", () => {
    expect(youtubeId("https://www.youtube.com/watch?v=hFZFjoX2cGg&t=10")).toBe("hFZFjoX2cGg");
    expect(youtubeId("https://youtu.be/hFZFjoX2cGg")).toBe("hFZFjoX2cGg");
    expect(youtubeId("https://www.youtube.com/shorts/hFZFjoX2cGg")).toBe("hFZFjoX2cGg");
    expect(youtubeId("hFZFjoX2cGg")).toBe("hFZFjoX2cGg");
    expect(youtubeId("Backyard squirrel maze")).toBeNull();
  });
});

describe("pickService", () => {
  it("prefers the sheet's order among services that carry the title", () => {
    expect(pickService(["Netflix", "Disney Plus"], ["disneyplus", "max", "netflix"])).toBe("disneyplus");
    expect(pickService(["Hulu"], ["disneyplus", "max"])).toBeNull();
  });
});

describe("pickOffer", () => {
  it("returns the subscription offer's page for the chosen service", () => {
    const offers = [
      { monetizationType: "BUY", standardWebURL: "https://buy", package: { technicalName: "amazon" } },
      { monetizationType: "FLATRATE", standardWebURL: "https://play.max.com/movie/abc", package: { technicalName: "max" } },
      { monetizationType: "FLATRATE", standardWebURL: "https://www.netflix.com/title/1", package: { technicalName: "netflix" } },
    ];
    expect(pickOffer(offers, "max")).toBe("https://play.max.com/movie/abc?utm_source=universal_search");
    expect(pickOffer(offers, "disneyplus")).toBeNull();
  });
});

describe("tagForTv", () => {
  it("adds Google TV's tag to HBO Max links that lack it, and leaves the rest alone", () => {
    const id = "d28771bd-73ed-49a7-9259-bdb33a115cbc";
    expect(tagForTv(`https://play.hbomax.com/show/${id}`)).toBe(`https://play.hbomax.com/show/${id}?utm_source=universal_search`);
    expect(tagForTv(`https://play.hbomax.com/show/${id}?utm_source=universal_search`)).toBe(`https://play.hbomax.com/show/${id}?utm_source=universal_search`);
    expect(tagForTv("https://www.disneyplus.com/browse/entity-abc")).toBe("https://www.disneyplus.com/browse/entity-abc");
    expect(tagForTv("not a link")).toBe("not a link");
  });
});

describe("bestTmdbResult", () => {
  it("prefers an exact title on the wanted shelf", () => {
    const results = [
      { id: 1, media_type: "tv" as const, name: "Bluey", popularity: 50 },
      { id: 2, media_type: "movie" as const, title: "Bluey: The Movie", popularity: 90 },
      { id: 3, media_type: "person" as const, name: "Bluey Someone" },
    ];
    expect(bestTmdbResult(results, "shows", "Bluey")?.id).toBe(1);
    expect(bestTmdbResult(results, "movies", "Bluey")?.id).toBe(2);
  });
});

describe("toCatalogItems", () => {
  it("hides titles that resolved to nothing or to an unpaid service", () => {
    const rows: CatalogRow[] = [
      { source_key: "a", shelf: "shows", title: "Bluey", service: "disneyplus", link: "l", poster_url: null, year: null, runtime_minutes: null, resolved_at: "x", sheet_row: 3 },
      { source_key: "b", shelf: "shows", title: "Puffin Rock", service: null, link: null, poster_url: null, year: null, runtime_minutes: null, resolved_at: "x", sheet_row: 2 },
      { source_key: "c", shelf: "shows", title: "Hulu thing", service: "hulu", link: null, poster_url: null, year: null, runtime_minutes: null, resolved_at: "x", sheet_row: 4 },
      { source_key: "d", shelf: "videos", title: "Squirrels", service: "youtube", link: "y", poster_url: null, year: null, runtime_minutes: null, resolved_at: "x", sheet_row: 5 },
    ];
    const items = toCatalogItems(rows, ["disneyplus"]);
    expect(items.map((i) => [i.title, i.serviceLabel])).toEqual([["Bluey", "Disney+"], ["Squirrels", "YouTube"]]);
  });

  it("marks only the shows whose episodes can be picked", () => {
    const row = (source_key: string, shelf: CatalogRow["shelf"]): CatalogRow =>
      ({ source_key, shelf, title: source_key, service: "max", link: "l", poster_url: null, year: null, runtime_minutes: null, resolved_at: "x", sheet_row: 1 });
    const items = toCatalogItems([row("sesame", "shows"), row("simpsons", "shows"), row("kiki", "movies")], ["max"], new Set(["sesame", "kiki"]));
    expect(Object.fromEntries(items.map((i) => [i.id, i.hasEpisodes]))).toEqual({ sesame: true, simpsons: false, kiki: false });
  });
});

describe("splitTitleYear", () => {
  it("takes a trailing year off the title", () => {
    expect(splitTitleYear("How the Grinch Stole Christmas! (1966)")).toEqual({ title: "How the Grinch Stole Christmas!", year: 1966 });
    expect(splitTitleYear("Doctor Who [2005]")).toEqual({ title: "Doctor Who", year: 2005 });
  });
  it("leaves other titles alone", () => {
    expect(splitTitleYear("Bluey")).toEqual({ title: "Bluey", year: null });
    expect(splitTitleYear("2001: A Space Odyssey")).toEqual({ title: "2001: A Space Odyssey", year: null });
    expect(splitTitleYear("1917")).toEqual({ title: "1917", year: null });
  });
});

describe("bestTmdbResult with a year", () => {
  const grinches = [
    { id: 8871, media_type: "movie" as const, title: "How the Grinch Stole Christmas", release_date: "2000-11-17" },
    { id: 360920, media_type: "movie" as const, title: "The Grinch", release_date: "2018-11-08" },
    { id: 13377, media_type: "movie" as const, title: "How the Grinch Stole Christmas!", release_date: "1966-12-18" },
  ];
  it("picks the one from the asked year over a same-named remake", () => {
    expect(bestTmdbResult(grinches, "movies", "How the Grinch Stole Christmas!", 1966)?.id).toBe(13377);
  });
  it("without a year keeps the old order", () => {
    expect(bestTmdbResult(grinches, "movies", "How the Grinch Stole Christmas!")?.id).toBe(8871);
  });
});
