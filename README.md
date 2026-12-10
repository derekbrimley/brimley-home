# brimley-home

Family dashboard for the kitchen, built for a Daylight DC-1. A native Android app
(Kotlin + Compose) on the tablet, a small Vercel + Supabase backend, a Google Sheet
that parents edit, and Crate for music.

## Layout

```
android/      the tablet app (Gradle project; open in Android Studio)
api/          Vercel serverless functions (TypeScript)
lib/          backend logic, with unit tests (`npm test`)
supabase/     schema.sql and the master-sheet template
docs/         design rounds (open the .html files) and PROPOSAL.md
```

## Backend

```bash
cp .env.example .env.local   # fill in Supabase, Google service account, sheet id, TMDB key
npm install
npm test                      # vitest, pure logic only
npm run typecheck
npm run dev                   # vercel dev
```

Run `supabase/schema.sql` in the Supabase SQL editor, create the master sheet from
`supabase/sheet-template.md`, and share both the sheet and the family calendar with the
service account's email.

Routes (all take `Authorization: Bearer <token>` from `HOME_API_TOKENS`):

| Route | What |
|---|---|
| `GET /api/today` | Everything the home screen shows, assembled server-side |
| `GET /api/playing` | Just what is playing (kitchen and Yoto); the tablet polls it every 15 s while something plays |
| `POST /api/jobs/done` | `{ jobId, done }` tick or untick a job for today |
| `POST /api/jobs/bounty/claim` | `{ row }` "I did it" on a bounty; writes `waiting` into the sheet |
| `GET/POST /api/cards`, `DELETE /api/cards/:id` | Day cards |
| `POST /api/cards/lunch` | `{ week_of, days }` the week's school lunch menu, from Zo |
| `GET /api/notes?limit=12` | The Fridge's notes, newest first (drawings with their PNGs) |
| `POST /api/notes` | `{ png }` or `{ text }` from the stylus note screen |
| `GET /api/chores` | The week's chores for everyone (kids' days, grown-ups' due list, bounties) |
| `GET /api/chores/approved` | Kids' approved weeks (last 4) with place; Zo emails a coloring page for each |
| `POST /api/chores/done` | `{ choreId, done, date? }` tick or untick a chore |
| `POST /api/chores/approve` | `{ kid, code? }` a parent okays a kid's finished week |
| `POST /api/chores/claim`, `/bounty-approve` | `{ row, code? }` a kid claims a bounty; a parent okays it |
| `GET /api/music` | Crate's crates with their current picks, as shelves |
| `POST /api/music/play` | `{ uri }` start an album on the kitchen speaker through Crate |
| `POST /api/music/control` | `{ action }` resume, pause, next, previous |
| `GET /api/yoto` | The family's Yoto cards, and the player (`players` lists them all) |
| `GET /api/yoto/tracks?cardId=` | Signed track URLs, to play a card on the tablet |
| `POST /api/yoto/play` | `{ cardId }` start a card on the Yoto player |
| `POST /api/yoto/control` | `{ action }` pause, resume, stop |
| `GET /api/episodes?id=` | A show's seasons and episodes, each with its own link on the show's service |
| `GET /api/cron/sync` | Daily: re-read the sheet, re-resolve every title, refresh every show's episodes, re-read the Yoto library |

The lunch menu on Zo: the automation that reads the district's menu writes `lunch.json`,
and a background script posts it on Monday morning. The card shows only on that Monday
(midnight to midnight in `HOME_TZ`); a resend for the same week replaces it, and a bad
payload is a 400 with the reason, and nothing on the tablet.

```sh
curl -fsS -X POST "$HOME_URL/api/cards/lunch" \
  -H "Authorization: Bearer $ZO_TOKEN" -H "Content-Type: application/json" \
  --data @lunch.json
```

```json
{ "week_of": "2026-10-12",
  "days": [ { "date": "2026-10-12", "menu": "Breakfast for Lunch", "photo": "https://…/breakfast.jpg" },
            { "date": "2026-10-13", "menu": "Soft Tacos (chicken, taco meat, or pork)" } ] }
```

`week_of` is the Monday; each `date` is a weekday in that week (1 to 5 of them, so
holiday weeks are fine); `menu` is the text shown on that day's tile. Each day can also
carry `photo`, an https link to the dish's picture. Days without one get the picture of
the closest dish on the district's menu page (`LUNCH_MENU_URL`, Granite's elementary
lunch calendar by default), matched by name when the menu is posted. Tapping a day's
tile on the tablet opens it big (a tray drawing when there is no photo).

## Tablet app

Open `android/` in Android Studio (or run `./gradlew assembleDebug` with the Android
SDK installed). Put the backend address and the tablet token in
`android/local.properties`:

```
home.apiBase=https://home.yourdomain.com
home.apiToken=<the "tablet" secret from HOME_API_TOKENS>
home.spotifyClientId=<the Spotify developer app's client ID>   (optional)
```

Without those the app runs on sample data (the Monday from the mockups), which is
handy for looking at the layout on the device.

On the DC-1: install the APK, open it once, and when Android asks, make it the Home
app so it comes back after a reboot. For a true kiosk (Home and Back do nothing),
set it as device owner over adb before adding any Google account to the tablet:

```
adb shell dpm set-device-owner home.brimley/.DeviceAdmin
```

### Tablet updates

Every merge to `main` that touches `android/` builds a signed release APK in GitHub
Actions (`.github/workflows/tablet.yml`) and puts it in a private Supabase Storage
bucket (`tablet-app`). The tablet asks `GET /api/app` about an hour apart; when there's
a newer build, an **Update the dashboard** button shows in the black band. Tapping it
downloads and installs it. As device owner that's silent; otherwise Android shows its
"Update this app?" screen once, and the first time asks to allow installs from Brimley
Home. The APK has the tablet token in it, so it is never public: the bucket is private
and `/api/app` hands the tablet a link that lasts 15 minutes.

Set up once, in GitHub → the repo → Settings → Secrets and variables → Actions:

| Secret | Value |
| --- | --- |
| `TABLET_KEYSTORE_BASE64` | `base64 -i <keystore>` of the key the tablet's copy is signed with (laptop debug builds: `~/.android/debug.keystore`) |
| `TABLET_KEYSTORE_PASSWORD` | its password (`android` for the debug keystore) |
| `TABLET_KEY_ALIAS` | its alias (`androiddebugkey` for the debug keystore) |
| `TABLET_KEY_PASSWORD` | the key's password (`android` for the debug keystore) |
| `TABLET_API_BASE`, `TABLET_API_TOKEN` | the same as `home.apiBase` and `home.apiToken` |
| `TABLET_SPOTIFY_CLIENT_ID` | optional, as `home.spotifyClientId` |
| `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY` | the same as in Vercel |

It has to be the same key: Android only updates an app signed with the key it was
installed with, and Spotify knows the app by that key's SHA1. CI builds are numbered
from 101 up; a laptop build is 1, so installing one by hand over a CI build needs an
uninstall first (or `home.versionCode` in `local.properties`). Release builds hide the
debug-only bits (the TV test screen's episode notes).

### The TV

The tablet talks to the Chromecast with Google TV directly over Wi-Fi (the
Android TV remote protocol, the same one the Google TV phone app uses). First
time: tap a poster on Watch → Play, or "TV not set up" on the Playing card. A
six-character code appears on the TV; tap it in. That's the only pairing; it
repeats only if the TV is reset. Debug builds have a "TV test" button on the
Watch tab that sends each title's link to the TV.

Links open the app on the title's page (or its "who's watching" first). The
Playing card's TV entry has a big OK, the remote's centre button, to press Play
from there, then play/pause and ⏮ / ⏭ (the media keys: back to the start, next
episode, where the app honours them). There are no arrows or Back, so the kids
can only press what the app has already picked. The tablet never presses
anything on its own; volume and power stay on the TV's remote.

HBO Max ignores every link it is sent (title pages, `/movie/`, even its own
`/video/watch/` player links): the app opens on its home page. Leave Max out of
the sheet's Services tab to keep its titles off the shelves.

Shows whose episodes each have their own link (`hasEpisodes` in `/api/today`)
open their own page instead: "Next up" (the episode after the last one
started from the tablet), season tabs and a tile per episode. Each tile is a
link straight to that episode, so the TV starts playing it rather than stopping
on the show's page (after OK, if the app asks who's watching). A show
whose service has no per-episode links (JustWatch gives every Disney+ episode
the show's page) goes straight to the usual Play sheet. In debug builds the TV test
screen's "Episodes" button says how many episodes a show has, or why none.

### Music and podcasts on the tablet

Albums play through Spotify on the DC-1 (`KITCHEN_DEVICE_NAME=DC-1` in Vercel),
so they come out of the tablet or the Bluetooth speaker it's paired with. The
Spotify app drops off Spotify's device list when idle; with
`home.spotifyClientId` set (a Spotify developer app with package `home.brimley`
and the APK's signing SHA1, redirect `brimley-home://spotify-callback`), the
dashboard wakes it first. Podcasts on the Listen shelf play on the tablet too.

### Stories (Yoto)

The backend talks to Yoto's cloud: the family's card library over REST, and
the player over MQTT. The tablet holds no Yoto login. Set up once:

1. At yoto.dev, sign in, then My apps → create an app with the callback
   `http://localhost:8765/callback` and the scopes `family:library:view`,
   `family:devices:view` and `family:devices:control`.
2. From the repo root on a laptop: `node scripts/yoto-login.mjs <client id>`, then
   sign in with the family Yoto account.
3. Put the printed `YOTO_CLIENT_ID` and `YOTO_REFRESH_TOKEN` in Vercel and redeploy.
   With more than one player, set `YOTO_DEVICE_ID` to an `id` from `players` in
   `GET /api/yoto`; otherwise the first online player is used.

Yoto replaces the refresh token on every use. The backend keeps the current one
in the `kv` table, so the env var is only the starting point. Running the login
again (and updating the env var) starts over. On the tablet: Stories → a cover →
**On the Yoto** or **Here in the kitchen**. A card pushed into the Yoto by hand
shows on the Playing card within a few minutes.

Build status: the backend typechecks and its tests pass; `./gradlew testDebugUnitTest
assembleDebug` (JDK 17) runs the tablet's unit tests and builds a debug APK.

## Where things stand

See `docs/PROPOSAL.md` for the plan and the milestones. Done: the app shell with the
Woodcut look, the home screen, the stylus note, the Watch picker, the backend for
calendar, weather, jobs, bounties, cards and the sheet-driven catalog, music
through Crate (shelves, play on the tablet, transport), the Monday lunch menu from
Zo, titles on the TV, podcasts on the tablet, Yoto stories (on the Yoto or the
tablet), and the Fridge behind the Note card (older notes and Our makes). That
finishes milestone 6.

Music setup: in Crate, open the profile menu, Household Tokens, create one named
"Kitchen tablet", and put it in `CRATE_TOKEN`. Set `CRATE_API_URL` to Crate's address
and `KITCHEN_DEVICE_NAME` to part of the tablet's name in Spotify (`DC-1`).
