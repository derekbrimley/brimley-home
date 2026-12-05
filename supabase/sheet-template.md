# The master sheet

Create a Google Sheet, share it (Editor) with the service account's `client_email`,
and put its id in `GOOGLE_SHEET_ID`. Six tabs, header row on each. Columns the app
fills are marked *(app)*.

| Tab | Columns |
|---|---|
| Watch | Title · Shelf (Shows / Movies / Videos / Listen) · Found on *(app)* · Link *(app)* |
| Listen | Podcast · Feed URL (optional) |
| Chores | Who · Chore · How often · Day · Months · If missed · Area · Notes |
| Jobs | *(legacy; read only while Chores is empty)* Kid · Job · Days |
| Bounties | Job · Amount · Status (blank = open; the tablet writes `waiting`, a parent's code `approved`; you write `paid`) · Kid (optional) |
| Makes | Title · Who · Link · Picture URL |
| Services | Service (one per row, in order of preference: Disney+, Max, Netflix, Prime…) |

For Videos, put the YouTube link in the Title column; the app swaps in the real title.

Makes show on the Fridge (tap the Note card), in sheet order. A Picture can be a
Google Drive share link if the file is shared "anyone with the link". For a Scratch
game, use the project's embed link (`https://scratch.mit.edu/projects/<id>/embed`): it
fills the screen, and the tablet only lets a make's page move around its own site.

**Chores.** Who is a kid (`HOME_KIDS`), a grown-up (`HOME_PARENTS`) or `Both`. How often:
`daily`, `2-3x week`, `weekly`, `every 2 weeks`, `monthly`, `every N months`, `yearly`,
`every 2 years`. Grown-ups' daily and 2-3x-a-week rows are a reference list, never
tracked. Day (`Sat`) pins a weekly chore to a day. Months (`Apr–Oct`, `Apr–May, Nov`) limits
a chore to its season; blank is all year. If missed: `roll over` (stays due, marked
overdue) or `skip` (waits for its next turn); blank rolls over everything weekly and
longer. A chore's history follows its Who and Chore text, so renaming one starts it fresh.
