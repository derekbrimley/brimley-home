import { describe, expect, it } from "vitest";
import { parseLatest } from "./appUpdate";

describe("parseLatest", () => {
  it("reads what CI writes", () => {
    expect(
      parseLatest({ versionCode: 42, versionName: "1.42", path: "brimley-home.apk", publishedAt: "2026-12-10T16:00:00Z", sha256: "AB".repeat(32) })
    ).toEqual({ versionCode: 42, versionName: "1.42", path: "brimley-home.apk", publishedAt: "2026-12-10T16:00:00Z", sha256: "ab".repeat(32) });
  });

  it("accepts a numeric string and fills the name", () => {
    expect(parseLatest({ versionCode: "7", path: "a.apk" })).toMatchObject({ versionCode: 7, versionName: "7", sha256: null });
  });

  it("rejects anything it can't trust", () => {
    expect(parseLatest(null)).toBeNull();
    expect(parseLatest({ versionCode: 0, path: "a.apk" })).toBeNull();
    expect(parseLatest({ versionCode: 1.5, path: "a.apk" })).toBeNull();
    expect(parseLatest({ versionCode: 3 })).toBeNull();
    expect(parseLatest({ versionCode: 3, path: "../x.apk" })).toBeNull();
  });
});
