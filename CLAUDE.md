# CLAUDE.md

Guidance for Claude Code when working in this repository.

## What this is

A kitchen family dashboard for a Daylight DC-1 (10.5" grayscale reflective screen,
Android 13). Three parts in one repo:

- `android/` — the tablet app. Kotlin, Jetpack Compose, single activity, kiosk-style.
- `api/` + `lib/` — Vercel serverless functions and shared TypeScript logic, same shape
  as the Crate project (`derekbrimley/crate`): each file in `api/` exports a default
  `handler(req, res)`; related routes share one catch-all file (`[[...path]].ts`) to
  stay under the Hobby plan's 12-function limit.
- `supabase/` — Postgres schema. Only the service role touches it (RLS on, no policies).

## Commands

```bash
npm test             # vitest over lib/**/*.test.ts (pure logic; no network, no env)
npm run typecheck    # tsc over api/ and lib/
npm run dev          # vercel dev
cd android && ./gradlew assembleDebug   # needs the Android SDK
```

## Design rules (do not drift)

- **Two colors only.** Ink `#141413` on paper `#E8E7E2`. State is shown by fill, weight
  and outline, never by hue. No gradients, no shadows, no gray text for "secondary".
- **Fredoka** for everything you read or tap, **Caveat** only for the handwritten note.
  Thick rules (6 dp card borders, 3 dp inner rules), rounded corners (28 dp cards).
- Illustrations are solid black silhouettes with white cut-outs, drawn in
  `ui/Illustrations.kt`. New features get a drawing, not just a label.
- Nothing on the tablet asks for typing. Parents edit the Google Sheet or post cards.
- The home screen is three columns: Today and Chores (a row per person; tap opens the Chores screen) stacked on the left, Music (one
  crate's covers, scrolling, with what's playing in the kitchen on top) filling the
  middle, Watch and Yoto stacked on the right; a black band on top, a day-card footer.
  Watch and Yoto open their pickers and come back home to the controls. The note card
  and the fridge are off the home screen (code kept). Resist adding another card.
- Tap targets ≥ 64 dp; body text ≥ 20 sp. The screen is read from across a counter.
- The app ignores the tablet's Display size and Font size settings: `BrimleyTheme` sets the
  density from the screen's pixels so the home screen is always 1333 × 1000 dp, at font scale 1.

## Data flow

`GET /api/today` is the only read the tablet makes. `lib/today.ts` assembles it from the
sheet cache (`kv` table, refreshed when older than 10 minutes), Google Calendar, Open-Meteo,
`job_completions`, `cards`, `catalog_items`, Crate, Yoto, and the home movies list
(`HOME_MOVIES_URL`, the personal site's `/movies.json`; a row per kid on the Watch page). The Music card's crate
comes separately from `GET /api/music/crate` (`?crate=` the tablet's pick, else `HOME_CRATE`, else the
first crate), fetched hourly so the covers don't reshuffle under a finger. Tapping the card's title
opens a list of every crate; the pick is kept on the tablet (`data/CrateChoice.kt`) until changed. Every source is wrapped so one
failure only adds a line to `warnings`. Albums tapped on the tablet start only on the
tablet's own Spotify (`KITCHEN_DEVICE_NAME`), which the tablet wakes on resume, every
minute and before each play. The Music card says where Spotify is playing (`Playing.device`,
`here`); tapping that opens a picker (`GET /api/music/devices`, `POST /api/music/move`,
Crate's `/spotify/transfer`) that moves it, same song and spot. Yoto commands go out over MQTT from `api/yoto`, one
short session each; Yoto's rotating refresh token lives in `kv.yoto_auth`.
Zo's Monday lunch menu (`POST /api/cards/lunch`) gets each day's photo from the district's
menu page (`lib/lunchPhotos.ts`, matched by dish name; no match, no photo).
Home movies are plain MP4s, so the tablet casts them (`tv/Cast.kt`, Cast on port 8009,
Default Media Receiver) instead of opening an app link over the remote protocol.

The Google Sheet is the master list (`supabase/sheet-template.md`). `lib/catalog.ts`
resolves Watch rows with TMDB (availability) and JustWatch's GraphQL endpoint (title
link), a few per request and all of them in the daily cron. A title that is not on a
paid service is simply not returned; nothing is ever flagged for a human.
The Watch page's round Refresh button (`POST /api/today`, `lib/watchRefresh.ts`) re-reads
the sheet and re-checks every title now, new and hidden ones first, for up to ~45 s; it
runs at most once every 2 minutes (`kv.watch_refresh`), so a kid tapping it does no harm.

Shows also have episodes: `GET /api/episodes?id=` (`lib/episodes.ts`) takes each
episode's link on the show's service from JustWatch and a still from TMDB, cached a
day in `kv` (`episodes:<source_key>`) and warmed by the cron. A link several episodes
share is the show's page, so it is dropped; a show left with none falls back to its
title link, and `note` says why (shown on the TV test screen, and per show in the cron
summary). `/api/today` marks shows that have episodes (`hasEpisodes`); only those
open the show page. A show is looked up when it is first resolved, and again by
the cron. The tablet remembers the last episode it started per show for "Next up".

Chores (`lib/chores.ts`, the sheet's Chores tab) tick into `job_completions` (id
`<who>|<title>` slugged, the old job id scheme). Because the id is the title, a chore renamed in the
sheet has its ticks moved to the new id when the sheet cache refreshes (`choreRenames`:
same person on the same row, or that person's only change of that frequency). `GET /api/chores` is the full week for
everyone; `/api/today` carries only `chores` (an overview) and the legacy `jobs` block
built from the kids' Chores rows, for tablets still on the old app. A kid's week passes
with 5 full days of daily chores plus every weekly one, then waits for a parent
(`HOME_PARENT_CODE` on the tablet, or a grown-up's own token from `HOME_PERSON_TOKENS`);
`kid_weeks` records when it was complete (1st/2nd place) and who approved it. Grown-ups'
interval chores come due their interval after the last tick, staggered from
`CHORES_EPOCH` when never done. The same API serves `public/chores.html`, the phone page
at `/chores#<token>`.

The tablet updates itself: CI (`.github/workflows/tablet.yml`) builds the signed APK on
`main` and uploads it to the private `tablet-app` Supabase bucket; `GET /api/app`
(`lib/appUpdate.ts`, tablet token only) returns the version and a 15-minute link, and
`data/AppUpdater.kt` shows the Update button in the band. The APK holds the tablet
token, so it never goes anywhere public.

`lib/types.ts` and `android/.../model/Today.kt` are mirrors. Change both together.

## Environment

See `.env.example`. Google access is a service account (JWT signed in `lib/google.ts`,
no googleapis dependency); share the calendar and the sheet with its `client_email`.
