import { describe, expect, it } from "vitest";
import { buildChoresWeek, choreId, choreRenames, nextDue, parseChores, parseFreq, parseMonths, type ChoreRow } from "./chores";
import { parseDays } from "./sheet";

const grid = [
  ["Who", "Chore", "How often", "Day", "Months", "If missed", "Area", "Notes"],
  ["Sylvie", "Tidy room", "daily"],
  ["Sylvie", "Clean the breakfast nook", "weekly", "Sat"],
  ["Derek", "Garbage to the curb", "weekly", "Wed", "", "skip"],
  ["Derek", "Mow the lawn", "weekly", "", "Apr–Oct", "skip"],
  ["Derek", "Vacuum the stairs", "every 2 weeks"],
  ["Derek", "Furnace tune-up", "yearly", "", "Sep–Nov", "roll over"],
  ["Derek", "AC tune-up", "yearly", "", "Apr–May", "roll over"],
  ["Derek", "Dryer vent", "yearly", "", "Dec–Feb"],
  ["Ali", "Wash bedding", "every 2 weeks"],
  ["Ali", "Start a load of laundry", "daily"],
  ["Both", "Make beds", "daily"],
  ["", "no owner", "daily"],
];
const rows = parseChores(grid, parseDays);

const base = (over: Partial<Parameters<typeof buildChoresWeek>[0]> = {}) => buildChoresWeek({
  rows, bounties: [], history: { dates: new Map() }, kidWeeks: [], kids: ["Sylvie"], parents: ["Derek", "Ali"],
  today: "2026-12-09", weekday: 3, ...over,  // Wednesday
});
const hist = (pairs: [string, string][]) => {
  const m = new Map<string, string[]>();
  for (const [id, d] of pairs) m.set(id, [...(m.get(id) ?? []), d]);
  return { dates: m };
};

describe("parsing", () => {
  it("reads frequencies", () => {
    expect(parseFreq("daily")).toEqual({ kind: "daily" });
    expect(parseFreq("2-3x week")).toEqual({ kind: "few" });
    expect(parseFreq("weekly")).toEqual({ kind: "weekly" });
    expect(parseFreq("every 2 weeks")).toEqual({ kind: "interval", days: 14 });
    expect(parseFreq("monthly")).toEqual({ kind: "interval", days: 30 });
    expect(parseFreq("every 3 months")).toEqual({ kind: "interval", days: 91 });
    expect(parseFreq("yearly")).toEqual({ kind: "interval", days: 365 });
    expect(parseFreq("every 2 years")).toEqual({ kind: "interval", days: 730 });
    expect(parseFreq("sometimes")).toBeNull();
  });
  it("reads months, wrapping the new year", () => {
    expect(parseMonths("Apr–Oct")).toEqual([4, 5, 6, 7, 8, 9, 10]);
    expect(parseMonths("Apr-May, Nov")).toEqual([4, 5, 11]);
    expect(parseMonths("Dec–Feb")).toEqual([1, 2, 12]);
    expect(parseMonths("")).toEqual([]);
  });
  it("skips rows without an owner and defaults roll-over by frequency", () => {
    expect(rows).toHaveLength(11);
    expect(rows.find((r) => r.title === "Tidy room")!.rollOver).toBe(false);
    expect(rows.find((r) => r.title === "Vacuum the stairs")!.rollOver).toBe(true);
    expect(rows.find((r) => r.title === "Garbage to the curb")!.days).toEqual([3]);
  });
});

describe("grown-ups", () => {
  it("tracks weekly and due interval chores; daily ones are reference", () => {
    const derek = base().people.find((p) => p.name === "Derek")!;
    const titles = derek.items.map((i) => i.title);
    expect(titles).toContain("Garbage to the curb");
    expect(titles).not.toContain("Mow the lawn");           // December
    expect(titles).toContain("Furnace tune-up");             // came due Nov 30, in season, rolls over
    expect(titles).not.toContain("AC tune-up");              // spring
    expect(titles).toContain("Dryer vent");                  // in season now
    const ali = base().people.find((p) => p.name === "Ali")!;
    expect(ali.reference.map((r) => r.title)).toEqual(["Start a load of laundry", "Make beds"]);
  });
  it("brings an interval chore back its interval after it was done", () => {
    const id = choreId("Ali", "Wash bedding");
    const doneLastWeek = base({ history: hist([[id, "2026-12-01"]]) }).people.find((p) => p.name === "Ali")!;
    expect(doneLastWeek.items.find((i) => i.id === id)).toBeUndefined();
    const twoWeeksAgo = base({ history: hist([[id, "2026-11-24"]]) }).people.find((p) => p.name === "Ali")!;
    expect(twoWeeksAgo.items.find((i) => i.id === id)).toMatchObject({ done: false, due: "2026-12-08", overdue: false });
    const doneToday = base({ history: hist([[id, "2026-11-24"], [id, "2026-12-09"]]) }).people.find((p) => p.name === "Ali")!;
    expect(doneToday.items.find((i) => i.id === id)).toMatchObject({ done: true, doneOn: "2026-12-09" });
  });
  it("rolls an undone interval chore over; a skip chore waits for its next turn", () => {
    const c = rows.find((r) => r.title === "Vacuum the stairs")!;
    expect(nextDue(c, "x", "2026-11-10", "2026-12-07")).toBe("2026-11-24");
    const skip: ChoreRow = { ...c, rollOver: false };
    expect(nextDue(skip, "x", "2026-11-10", "2026-12-07")).toBe("2026-12-08");
  });
  it("flags a roll-over weekly chore missed last week", () => {
    const r = parseChores([grid[0], ["Derek", "Vacuum all carpets", "weekly"]], parseDays);
    const w = buildChoresWeek({ rows: r, bounties: [], history: { dates: new Map() }, kidWeeks: [], kids: [], parents: ["Derek"], today: "2026-12-09", weekday: 3 });
    expect(w.people[0].items[0].overdue).toBe(true);
  });
});

describe("kids", () => {
  const tidy = choreId("Sylvie", "Tidy room");
  const nook = choreId("Sylvie", "Clean the breakfast nook");
  const sat = (today: string, weekday: number, pairs: [string, string][], kidWeeks = []) =>
    base({ today, weekday, history: hist(pairs), kidWeeks }).people.find((p) => p.name === "Sylvie")!;

  it("needs 5 full days and every weekly chore", () => {
    const five = ["2026-12-07", "2026-12-08", "2026-12-09", "2026-12-10", "2026-12-11"].map((d) => [tidy, d] as [string, string]);
    expect(sat("2026-12-12", 6, five).status).toBe("working");              // nook not done
    const s = sat("2026-12-12", 6, [...five, [nook, "2026-12-12"]]);
    expect(s.status).toBe("ready");
    expect(s.daysComplete).toBe(5);
    expect(sat("2026-12-12", 6, [...five.slice(1), [nook, "2026-12-12"]]).status).toBe("working");
  });
  it("shows today's daily chores and the week's weekly ones", () => {
    const s = sat("2026-12-09", 3, [[tidy, "2026-12-09"]]);
    expect(s.items.map((i) => [i.title, i.kind, i.done, i.day])).toEqual([
      ["Tidy room", "daily", true, null],
      ["Clean the breakfast nook", "weekly", false, "Sat"],
    ]);
  });
  it("places approved kids by when they finished", () => {
    const w = buildChoresWeek({
      rows: parseChores([grid[0], ["Sylvie", "Tidy", "weekly"], ["Holland", "Tidy", "weekly"]], parseDays),
      bounties: [{ row: 2, title: "Rake", amountCents: 500, status: "waiting", kid: "Holland" }],
      history: hist([[choreId("Sylvie", "Tidy"), "2026-12-09"], [choreId("Holland", "Tidy"), "2026-12-08"]]),
      kidWeeks: [
        { kid: "Sylvie", ready_at: "2026-12-09T20:00:00Z", approved_at: "2026-12-09T21:00:00Z", approved_by: "derek" },
        { kid: "Holland", ready_at: "2026-12-08T20:00:00Z", approved_at: "2026-12-09T21:00:00Z", approved_by: "code" },
      ],
      kids: ["Sylvie", "Holland"], parents: [], today: "2026-12-09", weekday: 3,
    });
    expect(w.people.map((p) => [p.name, p.status, p.place])).toEqual([["Sylvie", "approved", 2], ["Holland", "approved", 1]]);
    expect(w.people[1].bounties[0].title).toBe("Rake");
  });
});

describe("renames", () => {
  const sheet = (rowsIn: string[][]) => parseChores([grid[0], ...rowsIn], parseDays);
  const before = sheet([
    ["Sylvie", "Tidy room", "daily"],
    ["Sylvie", "Clear dinner", "daily"],
    ["Holland", "Tidy room", "daily"],
    ["Holland", "Clear dinner", "daily"],
  ]);

  it("carries ticks to a chore renamed on the same row", () => {
    const after = sheet([
      ["Sylvie", "Tidy room - books and make bed", "daily"],
      ["Sylvie", "Clear dinner", "daily"],
      ["Holland", "Tidy room - dirty clothes and make bed", "daily"],
      ["Holland", "Clear dinner", "daily"],
    ]);
    expect(choreRenames(before, after)).toEqual([
      { from: "sylvie|tidy-room", to: "sylvie|tidy-room-books-and-make-bed" },
      { from: "holland|tidy-room", to: "holland|tidy-room-dirty-clothes-and-make-bed" },
    ]);
  });

  it("matches a renamed chore that moved rows when it is the person's only change", () => {
    const after = sheet([
      ["Holland", "Tidy room", "daily"],
      ["Holland", "Clear dinner", "daily"],
      ["Sylvie", "Clear dinner", "daily"],
      ["Sylvie", "Tidy room - books and make bed", "daily"],
    ]);
    expect(choreRenames(before, after)).toEqual([{ from: "sylvie|tidy-room", to: "sylvie|tidy-room-books-and-make-bed" }]);
  });

  it("leaves unchanged, added and ambiguous chores alone", () => {
    expect(choreRenames(before, before)).toEqual([]);
    expect(choreRenames(before, sheet([...before.map((c) => [c.who, c.title, "daily"]), ["Sylvie", "Feed the cat", "daily"]]))).toEqual([]);
    // two of Sylvie's daily chores renamed and moved: no guess
    const after = sheet([
      ["Holland", "Tidy room", "daily"],
      ["Holland", "Clear dinner", "daily"],
      ["Sylvie", "Make bed", "daily"],
      ["Sylvie", "Dishes", "daily"],
    ]);
    expect(choreRenames(before, after)).toEqual([]);
  });

  it("keeps a renamed kid's Monday full once the ticks move", () => {
    const after = sheet([["Sylvie", "Tidy room - books and make bed", "daily"]]);
    const moved = choreRenames(sheet([["Sylvie", "Tidy room", "daily"]]), after);
    const pairs: [string, string][] = [["sylvie|tidy-room", "2026-12-07"]].map(([id, d]) => [moved.find((m) => m.from === id)?.to ?? id, d]);
    const week = buildChoresWeek({ rows: after, bounties: [], history: hist(pairs), kidWeeks: [], kids: ["Sylvie"], parents: [], today: "2026-12-08", weekday: 2 });
    expect(week.people[0].days[0]).toMatchObject({ date: "2026-12-07", full: true });
  });
});
