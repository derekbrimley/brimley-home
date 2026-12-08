// Shared shapes. The Android app mirrors `Today` in model/Today.kt; keep them in step.

export type Shelf = "shows" | "movies" | "videos" | "listen";

export interface TodayEvent {
  start: string;          // ISO datetime, or YYYY-MM-DD for all-day
  end: string | null;
  title: string;
  who: string | null;     // family member short name, or null for everyone
  allDay: boolean;
}

export interface TodayJob {
  id: string;             // stable: "<kid>|<title>" slug
  kid: string;
  title: string;
  done: boolean;
}

export interface TodayBounty {
  row: number;            // row index in the Bounties tab (1-based, header excluded)
  title: string;
  amountCents: number;
  status: "open" | "waiting" | "approved" | "paid";
  kid: string | null;
}

export interface JobsBlock {
  kid: string;
  jobs: TodayJob[];
  doneCount: number;
  allDone: boolean;
  starsThisWeek: number;  // days this week (Mon..today) with all jobs done
  bounty: TodayBounty | null;
}

// ── chores (GET /api/chores; the overview rides on /api/today) ───────────────

export interface ChoreItem {
  id: string;             // "<who>|<title>" slug, same scheme as TodayJob.id
  title: string;
  kind: "daily" | "weekly" | "interval";
  done: boolean;
  doneOn: string | null;  // YYYY-MM-DD it was ticked this week (today, for a kid's daily)
  due: string;            // YYYY-MM-DD
  overdue: boolean;       // rolled over from an earlier week
  day: string | null;     // "Sat", from the sheet's Day column
  area: string;
  notes: string | null;
  freq: string;           // the sheet's "How often", as written
}

export interface ChoreDay { date: string; due: number; done: number; full: boolean; }

export interface ChorePerson {
  name: string;
  kind: "kid" | "parent";
  items: ChoreItem[];     // a kid: today's daily chores + the week's weekly ones; a grown-up: the week's tracked chores
  reference: { title: string; freq: string; area: string; shared: boolean }[]; // grown-ups' daily list, not tracked
  status: "working" | "ready" | "approved" | "done"; // ready = a kid's week is complete and waits for a parent
  place: number | null;   // 1st, 2nd... among kids approved this week, by when they finished
  days: ChoreDay[];       // a kid's Mon..Sun daily chores
  daysComplete: number;
  daysNeeded: number;
  weeklyDone: number;
  weeklyTotal: number;
  done: number;
  total: number;
  readyAt: string | null;
  bounties: TodayBounty[];
}

export interface ChoresWeek {
  weekStart: string;
  weekEnd: string;
  today: string;
  kidDaysNeeded: number;
  people: ChorePerson[];
}

export interface ChoresOverviewPerson {
  name: string;
  kind: "kid" | "parent";
  done: number;
  total: number;
  status: ChorePerson["status"];
  place: number | null;
  daysComplete: number;
  daysNeeded: number;
  overdue: number;
  waitingBounties: number;
}

export interface ChoresOverview {
  weekStart: string;
  people: ChoresOverviewPerson[];
}

export interface CatalogItem {
  id: string;             // sheet-derived slug
  shelf: Shelf;
  title: string;
  service: string;        // "disneyplus" | "max" | "netflix" | "prime" | "youtube" | "podcast"
  serviceLabel: string;   // "Disney+"
  posterUrl: string | null;
  link: string | null;    // deep link for the TV, YouTube URL, or RSS feed URL
  hasEpisodes: boolean;   // a show whose episodes each have their own link (GET /api/episodes)
  runtimeMinutes: number | null;
  year: number | null;
}

// A show's episodes, from GET /api/episodes?id=<catalog id>. Only episodes with
// their own link on the show's service; the tablet opens that link on the TV.
export interface ShowEpisode {
  number: number;
  title: string;
  link: string;
  stillUrl: string | null;
}

export interface ShowSeason {
  number: number;
  episodes: ShowEpisode[];
}

// The /api/episodes body. `note` says why there are no seasons, for the TV test screen.
export interface ShowEpisodes {
  seasons: ShowSeason[];
  note: string | null;
}

export interface Card {
  id: number;
  kind: string;           // lunch_menu | note | drawing | countdown | birthday
  title: string;
  body: string | null;
  data: Record<string, unknown> | null;
  showFrom: string | null;
  showUntil: string | null;
  priority: number;
  source: string;
}

export interface Playing {
  target: "kitchen" | "tv" | "yoto";
  title: string;
  subtitle: string | null;
  imageUrl: string | null;
  isPlaying: boolean;
  positionMs: number | null;
  durationMs: number | null;
  // Spotify only: the Connect device it's playing on, and whether that's the
  // tablet itself (KITCHEN_DEVICE_NAME). Absent for the TV and Yoto.
  device?: string | null;
  here?: boolean;
}

// A Spotify Connect device the music can move to (GET /api/music/devices).
export interface MusicDevice {
  id: string;
  name: string;
  type: string;
  isActive: boolean;
  here: boolean;          // the tablet's own Spotify app
}

export interface Weather {
  tempF: number;
  highF: number | null;
  summary: string;        // "cloudy, clearing by noon"
  kidLine: string;        // "jacket weather"
  icon: "sun" | "cloud" | "rain" | "snow" | "storm" | "fog";
}

// Home movies from the personal site: a shelf per kid, then "More videos".
// videoUrl is a plain MP4 (behind a redirect) that the tablet casts to the TV.
export interface HomeMovie {
  id: string;
  title: string;
  videoUrl: string;
  posterUrl: string | null;
}

export interface HomeMovieShelf {
  name: string;
  movies: HomeMovie[];
}

export interface Make {
  title: string;
  who: string | null;
  link: string | null;
  imageUrl: string | null;
}

// An older note on the Fridge, from GET /api/notes. Drawings carry their PNG.
export interface FridgeNote {
  id: number;
  kind: "note" | "drawing";
  body: string | null;
  png: string | null;     // base64 PNG for a drawing
  createdAt: string;
}

export interface Today {
  generatedAt: string;
  date: string;           // YYYY-MM-DD in HOME_TZ
  tz: string;
  weather: Weather | null;
  events: TodayEvent[];
  tomorrowFirst: TodayEvent | null;
  jobs: JobsBlock[];       // legacy: the kids' chores for today, for tablets on the old app
  chores: ChoresOverview | null;
  cards: Card[];          // at most one note or drawing: the newest
  playing: Playing[];
  catalog: CatalogItem[];
  homeMovies: HomeMovieShelf[];
  makes: Make[];
  warnings: string[];     // sources that failed; the tablet shows nothing for them
}
