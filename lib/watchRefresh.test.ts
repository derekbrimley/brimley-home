import { describe, expect, it } from "vitest";
import { cooldownLeft, REFRESH_COOLDOWN_MS } from "./watchRefresh";

const now = Date.parse("2026-12-14T12:00:00Z");

describe("cooldownLeft", () => {
  it("lets the first refresh run", () => {
    expect(cooldownLeft(null, now)).toBe(0);
    expect(cooldownLeft(undefined, now)).toBe(0);
    expect(cooldownLeft("not a date", now)).toBe(0);
  });
  it("turns away a tap inside the cooldown", () => {
    expect(cooldownLeft(new Date(now - 1000).toISOString(), now)).toBe(REFRESH_COOLDOWN_MS / 1000 - 1);
    expect(cooldownLeft(new Date(now - REFRESH_COOLDOWN_MS + 500).toISOString(), now)).toBe(1);
  });
  it("lets one run once the cooldown has passed", () => {
    expect(cooldownLeft(new Date(now - REFRESH_COOLDOWN_MS).toISOString(), now)).toBe(0);
    expect(cooldownLeft(new Date(now - 10 * REFRESH_COOLDOWN_MS).toISOString(), now)).toBe(0);
  });
  it("ignores a start time in the future (clock skew)", () => {
    expect(cooldownLeft(new Date(now + 60_000).toISOString(), now)).toBe(0);
  });
});
