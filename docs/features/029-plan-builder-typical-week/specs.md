# Spec: Plan builder, typical week

**Feature ID:** 029 · **Status:** Approved · **Intent:** [intent.md](./intent.md) · **Date:** 2026-12-13

## Summary
The plan builder page (027) gets a "Typical week" card that every week from Week 1 to the week before race week follows. A "Change single weeks" button opens a Week 1 to Week N−1 list. Editing a week there tags it "Changed" until "Back to typical week" is pressed. Race week is its own card. The pace table gets Min / Target / Max headings, and the week cards get Day / Note / AM / PM / km headings (on phones, an AM or PM label on each slot). The page still fills in all N weeks before each preview, so `POST /api/plan-builder/preview`, the backend and the CSV stay unchanged. Only frontend files change.

## Requirements
| ID | Requirement | Priority |
|---|---|---|
| R1 | Pace table: a Min / Target / Max heading row, inputs in that order, and the fastest/slowest explanation line | Must |
| R2 | A "Typical week" card that weeks 1 to N−1 follow. It is hidden when there is only 1 week | Must |
| R3 | Race week is its own card. It is always shown, starts empty and isn't affected by the typical week | Must |
| R4 | A "Change single weeks" button opens and closes a list of Week 1 … Week N−1. Unchanged weeks show the typical week | Must |
| R5 | Editing a week in the list tags it "Changed" until "Back to typical week" is pressed. Later typical-week edits skip Changed weeks | Must |
| R6 | "Copy previous week" exists only inside the single-weeks list | Must |
| R7 | Problems in unchanged weeks are shown once, on the typical week (card and Download list), not once per week | Must |
| R8 | Week cards: a Day / Note / AM / PM / km heading row on desktop, and an AM or PM label on each slot on phones | Must |
| R9 | Changing the number of weeks: new weeks follow the typical week, Changed weeks keep their entries, and the page asks only before removing a Changed week | Must |
| R10 | The preview request still holds all N filled weeks, so the CSV is the same as 027's. No backend, API or storage change | Must |
| R11 | Loading, empty, error and normal states, with the 027 layout rules (375 px, desktop, 002 tokens) | Must |

## Acceptance criteria

**Conventions.**
- N is the number of weeks (the Weeks input). Week numbers are 1-based. "Week k" is week k of the plan, and the race week is week N.
- An **unchanged** week follows the typical week. A **Changed** week has its own entries.
- Example draft **E2** (invented values), used in several ACs:
  - Race date `2027-04-25`, 3 weeks, paces from the `trainingPlan()` fixture.
  - Typical week: Tue note `hilly route` and Tue AM SubT with WU/CD 25 and 3 × 10. Wed AM Easy 50 min. Every other day is empty.
  - Week 2: made Changed by one edit, Thu AM Easy 10 km.
  - Race week: Sun AM Race 42.2 km. Every other day is empty.

### R1 — Pace table labels
- **AC1.1** Given the Paces card, then above the pace rows there is a heading row (`.pace-head`, `aria-hidden="true"`). Its cells read, left to right: empty (over the labels), `Min`, `Target`, `Max`.
- **AC1.2** Given a range row (for example `HM`), then its inputs are in DOM order `HM pace min`, `HM pace target`, `HM pace max` (aria-labels unchanged from 027), each in the column under its heading. Given a single-pace row (for example `Easy`), then its only input, `Easy pace target`, is in the Target column, and its Min and Max cells are empty. The heading row and the rows use one column template, so the columns line up.
- **AC1.3** Given the Paces card, then directly under the card's `Paces` heading (and its notice, if shown), and above the heading row, a line reads exactly `Min is the fastest end of the range, Max the slowest. Easy has only a target.`
- **AC1.4** Editing a field changes the same `DraftPace` field as in 027. For example, typing `4:20` into `HM pace max` sets `max: "4:20"` in the next request. The 027 hint under the table is unchanged, and pace issues still show under their row, across the full width.

### R2 — Typical week card
- **AC2.1** Given N ≥ 2, then right after the Paces card there is a `section.card` with the `h2` `Typical week`. It has 7 day rows, Mon to Sun, each with a note, an AM slot and a PM slot, with the same inputs and limits as 027 (AC3.1, R5). Accessible names start with `Typical week`, e.g. `Typical week Monday note` and `Typical week Tuesday AM session`.
- **AC2.2** Given a fresh page, then every typical-week slot is `Rest` and every note is `""`.
- **AC2.3** Given N = 16 and no Changed weeks, when the typical week's Wed AM is set to Easy 50 min, then the next preview request's `weeks[0]` … `weeks[14]` all have Wed AM `{ "type": "easy", "km": null, "minutes": 50, "wuCdMinutes": null, "reps": null, "repMinutes": null }`, and `weeks[15]` (race week) is unchanged.
- **AC2.4** The typical-week card has no `Copy previous week` button, no `Changed` tag and no `Back to typical week` button.
- **AC2.5 (numbers)** The typical-week card shows the totals line, day km and slot km (027 AC7.5, AC8.5) from the shown preview's week at the index of the first unchanged week. Given every week from 1 to N−1 is Changed, then the card shows no totals line, no day km and no slot km.
- **AC2.6 (1 week)** Given N = 1, then the Typical week card and the `Change single weeks` button aren't rendered, and the request's `weeks` holds only the race week. When N then goes back to 16, the card returns with the entries it had before, and weeks 1–15 follow it.

### R3 — Race week card
- **AC3.1** Given any N, then a `section.card` with the `h2` `Race week` is rendered after the single-weeks area and before the Download card, whether the list is open or closed. Accessible names start with `Race week` (e.g. `Race week Sunday AM session`).
- **AC3.2** Given a fresh page, then the race week is all `Rest` with empty notes. Given any edit to the typical week, then the request's last week is unchanged.
- **AC3.3** The race-week card has no `Copy previous week` button, no `Changed` tag and no `Back to typical week` button. No element on the page has an aria-label ending in `into Race week`.
- **AC3.4** When the week count changes, the race week keeps its entries (027 AC3.3).

### R4 — Change single weeks list
- **AC4.1** Given N ≥ 2 and a fresh page, then between the Typical week card and the Race week card there is a `button` with the text `Change single weeks` and `aria-expanded="false"`, and no `Week k` card is rendered.
- **AC4.2** When it is clicked, then it has `aria-expanded="true"` and the text `Hide single weeks`, and N−1 week cards render in order between the button and the Race week card, with the `h2`s `Week 1` … `Week N−1` (027 headings). Clicking again hides them.
- **AC4.3** Given week k is unchanged, then its card shows the typical week's current notes and sessions (the same input values as the typical-week card), and its numbers come from the shown preview's `weeks[k−1]`.
- **AC4.4** Opening or closing the list doesn't change the request and sends no preview. Changed weeks stay Changed while the list is closed.

### R5 — Changed weeks
- **AC5.1** Given week 3 is unchanged and the list is open, when any field in its card is edited (a note, a session type or a number), then week 3 becomes Changed:
  - Its card header shows a `Changed` tag and a `Back to typical week` button with `aria-label="Put Week 3 back to the typical week"`.
  - The request's `weeks[2]` is the typical week with that one edit applied.
  - The typical week and every other week are unchanged.
- **AC5.2** Given week 3 is Changed, when its entries are edited back so they equal the typical week's, then it stays Changed: the tag and button stay, and later typical-week edits don't reach it (intent decision 1).
- **AC5.3 (S7)** Given E2, when the typical week's Wed AM minutes are changed from 50 to 60, then the next request's `weeks[0]` has Wed AM minutes `60`, and `weeks[1]` (Changed) still has `50` and its Thu AM Easy 10 km.
- **AC5.4** Given week 3 is Changed, when `Back to typical week` is clicked, then `window.confirm('Put Week 3 back to the typical week?')` is asked first, and Cancel changes nothing. On OK, the tag and the button disappear, week 3's card shows the typical week, and the request's `weeks[2]` equals the typical week. Later typical-week edits reach week 3 again.

### R6 — Copy previous week only in the list
- **AC6.1** Given the list is open and N ≥ 3, then each card from `Week 2` to `Week N−1` has a `Copy previous week` button with `aria-label="Copy Week k−1 into Week k"` (e.g. `Copy Week 1 into Week 2`). `Week 1`, the Typical week card and the Race week card have none.
- **AC6.2** When it is clicked on week k, then week k becomes Changed and holds a deep copy of week k−1's shown entries: week k−1's own entries if it is Changed, otherwise the typical week's. A later edit to either week, or to the typical week, doesn't change the copy.
- **AC6.3** Given week k is Changed, then `window.confirm('Replace Week k with a copy of Week k−1?')` is asked first (e.g. `Replace Week 3 with a copy of Week 2?`), and Cancel changes nothing. Given week k is unchanged, then nothing is asked.

### R7 — Problems listed once
- **AC7.1** Given N = 16, no Changed weeks, and an answer with the issue `Enter km or minutes.` on Tue AM of each of weeks 1–15, then:
  - The Typical week card shows `Enter km or minutes.` once under its Tue AM slot, and `Typical week Tuesday AM session` has `aria-invalid="true"`.
  - The Download card lists `Typical week · Tue AM: Enter km or minutes.` exactly once.
- **AC7.2** Given the same answer and the list open, then no unchanged week card shows a slot issue or has `aria-invalid` on a select.
- **AC7.3** Given week 3 is Changed and the answer has an issue on its Wed PM, then week 3's card shows it under that slot, and the Download card lists `Week 3 · Wed PM: <message>`. Race-week issues keep the `Race week · Sun AM: ` prefix. Pace and plan issues are shown as in 027 (AC6.6).
- **AC7.4 (order)** The Download list follows the answer's issue order. Each issue becomes its prefix + message, where a slot issue in an unchanged week gets the prefix `Typical week · <Day> <AM|PM>: `. An item whose full text is already listed is dropped.
- **AC7.5** On the Typical week card, issues from unchanged weeks that share day, slot and message are shown once. Given every week from 1 to N−1 is Changed, then the typical week shows no issues.

### R8 — Column labels
- **AC8.1** Each week card (typical, single weeks and race week) has a heading row (`.day-head`, `aria-hidden="true"`) above its day rows. Its cells read, in order, `Day`, `Note`, `AM`, `PM`, `km`, on the same grid columns as the day rows (027 AC14.6), so at 720 px and wider each label sits over its column.
- **AC8.2** In every day row, the AM slot and the PM slot are each preceded by a `span.slot-label` (`aria-hidden="true"`) reading `AM` or `PM`. Accessible names are unchanged (`… AM session`, `… PM km`).
- **AC8.3 (manual + style review)** Below 720 px, `.day-head` is `display: none` and the slot labels are shown (small, `--color-text-muted`). At 720 px and wider, the slot labels are `display: none` and `.day-head` is shown.

### R9 — Changing the number of weeks
- **AC9.1** When N grows by k, then k unchanged weeks are added at the Week 1 end. Changed weeks keep their entries and tag and move up by k (old week j becomes week j + k). The race week doesn't change.
- **AC9.2** When N shrinks by k, then the first k weeks are removed. If any of them is Changed, then `window.confirm` asks `Remove the first 2 weeks and everything in them?`, or `Remove the first week and everything in it?` when k = 1 (027 texts). Cancel keeps every week and puts the previous count back in the input. If none of them is Changed, then nothing is asked.
- **AC9.3** The count still applies on `change`, and `Enter 1 to 30 weeks.` still rejects values outside 1–30 (027 AC2.4).
- **AC9.4** Shrinking to 1 removes every week before race week, asking first only if one of them is Changed. The typical week is kept but hidden (AC2.6).

### R10 — Full weeks in the preview, same CSV
- **AC10.1** The request is the 027 `PlanPreviewRequest` (`{ raceDate, paces, weeks }`, unchanged). `weeks` has N entries: for i = 0 … N−2, week i+1's own entries if it is Changed, otherwise the typical week; `weeks[N−1]` is the race week.
- **AC10.2** Given E2, then the request's `weeks` deep-equals the three weeks in *Backend API* below.
- **AC10.3** Given a fresh page, then the first request equals 027's fresh request: no race date, the same paces and 16 empty weeks.
- **AC10.4** The debounce, cancellation, `Updating…`, Retry and Download behaviour are unchanged (027 AC12.7, R11). One edit to the typical week sends exactly one request `PREVIEW_DEBOUNCE_MS` after the last change.
- **AC10.5** Nothing under `backend/` or `frontend/src/app/core/api/` changes. There is no new endpoint, env variable, dependency or stored data, and nothing is written to `localStorage` or `sessionStorage`. The 027 backend tests, including the CSV round trip through the calendar (027 AC10.6), pass unchanged.

### R11 — States and look
- **AC11.1 (loading)** As in 027 AC14.1: spinner and `Loading your current paces…`, with no cards.
- **AC11.2 (normal order)** Given N ≥ 2, then the `section.card`s are, in order: `Race`, `Paces`, `Typical week`, (`Week 1` … `Week N−1` when the list is open), `Race week`, `Download`. The `Change single weeks` button sits between `Typical week` and the first week card (or `Race week`). Given N = 1: `Race`, `Paces`, `Race week`, `Download`.
- **AC11.3 (empty)** Given a fresh page and an answer for the fresh draft, then the typical and race weeks are all `Rest` with `0.00 km`, and the Download card lists `Enter the race date.`
- **AC11.4 (updating / error)** As in 027 AC14.3 and AC14.4. Numbers stay from the last good answer, and are hidden while its week count differs from N.
- **AC11.5 (look, manual + style review)**:
  - Only `var(--color-*)` tokens. The `Changed` tag is a small neutral pill (`--color-secondary` border, `--color-text`), not `--color-worse`.
  - `Change single weeks`, `Back to typical week` and `Copy previous week` reuse the `.retry` style and are at least 44 px high.
  - No horizontal page scroll at 375 px, including the pace table's four columns.
  - Text appears only by interpolation and input values, with no `[innerHTML]`.

## Traceability
| Success criterion (intent) | Covered by |
|---|---|
| S1 Min / Target / Max heading row, inputs in that order | R1 (AC1.1, AC1.2) |
| S2 "Min is the fastest end…" line | R1 (AC1.3) |
| S3 Typical week card applies to Week 1 … week before race week | R2 (AC2.1, AC2.3), R10 (AC10.1) |
| S4 Race week its own card, always visible, starts empty | R3 |
| S5 "Change single weeks" list Week 1 … N−1, starts showing the typical week | R4 |
| S6 "Changed" tag and "Back to typical week" | R5 (AC5.1, AC5.2, AC5.4) |
| S7 Typical edits update unchanged weeks; Changed keep theirs | R2 (AC2.3), R5 (AC5.3) |
| S8 "Copy previous week" only in the list | R6, R2 (AC2.4), R3 (AC3.3) |
| S9 Problems in unchanged weeks listed once, on the typical week | R7 |
| S10 Day / Note / AM / PM / km heading on desktop, AM/PM labels on phones | R8 |
| S11 CSV loads exactly as 027's, every week filled in | R10 |
| Constraint: full weeks filled before the preview | R10 (AC10.1) |
| Constraint: nothing new stored | R10 (AC10.5), Privacy |
| Constraint: no login, person from the selector | Unchanged 027 R13 (the shell's person key also resets the typical week and list) |
| Assumption: Week 1 is an ordinary week following the typical week | R4 (AC4.2, AC4.3), R10 (AC10.1) |
| Assumption + decision 2: week-count changes | R9 |
| Assumption + decision 1: Changed until "Back to typical week" | R5 (AC5.2) |
| Assumption + decision 3: 1 week hides the typical card and the button | R2 (AC2.6), R9 (AC9.4) |
| Non-goals (no backend/CSV change, no drafts, no progression, no typical race week) | R10 (AC10.5), R3, Out of scope |

## Design

### Data from Strava / Garmin
None. No Strava endpoint, scope or token is used (Strava was removed in 021), and no Garmin call is made, so 401 / 429 / token expiry don't apply. The page keeps its two existing calls, both unchanged: `GET /api/training-plan` (default paces, 004) and `POST /api/plan-builder/preview` (027).

### Domain model & logic
No backend change. In the frontend, the draft's weeks are now held as three parts instead of one `weeks` array. Every function below is pure and lives in `features/plan-builder/plan-draft.ts`. They only shape state, with no unit conversion.

```ts
/** Week 1 … Week N−1: null follows the typical week; a DraftWeek is a "Changed" week with its own entries. */
export type WeekOverrides = readonly (DraftWeek | null)[];

export const TYPICAL_WEEK = 'Typical week';

/** The N weeks sent for preview (R10): each override, or the typical week, then the race week. */
export function fillWeeks(typical: DraftWeek, overrides: WeekOverrides, race: DraftWeek): DraftWeek[];
/** Anchored at the race week; `count` is N. Grows with nulls at the Week 1 end, shrinks from it (R9). Replaces resizeWeeks. */
export function resizeOverrides(overrides: WeekOverrides, count: number): (DraftWeek | null)[];
/** Whether shrinking to `count` would drop a Changed week (decision 2). Replaces removedHaveEntries. */
export function removedHaveChanges(overrides: WeekOverrides, count: number): boolean;
/** Override `index` (0-based, ≥ 1) becomes structuredClone(overrides[index − 1] ?? typical) (AC6.2). */
export function copyPreviousWeek(overrides: WeekOverrides, typical: DraftWeek, index: number): (DraftWeek | null)[];
/** Slot issues of unchanged weeks (not the race week), one per day + slot + message (AC7.5). */
export function typicalIssues(issues: PlanIssue[], overrides: WeekOverrides): PlanIssue[];
/** "Typical week · Tue AM: " for an unchanged week, "Week 3 · Tue AM: ", "Race week · Sun AM: ", "HM pace: " or "" (AC7.3, AC7.4). */
export function issueLocation(issue: PlanIssue, overrides: WeekOverrides): string;
```
- `weekHasEntries` is no longer used and is deleted. `emptyWeek`, `weekHeading`, `initialPaces`, `startDateVariable`, `DAYS` and the constants stay.
- Draft objects are never changed in place. Every edit makes new objects (as in 027), so a Changed week can safely share untouched day objects with the typical week.
- "Changed" is set by an edit event, not by comparing entries (decision 1).

### Persistence
None. The typical week, the overrides, the race week and whether the list is open live only in the page's signals, and are lost on reload or person switch (as in 027).

### Backend API
No change. The page calls `POST /api/plan-builder/preview` exactly as specified in [027 specs](../027-plan-builder/specs.md#backend-api): the same request and response JSON, XSRF header, 400 / 403 / 500 errors and no storage. The only difference is where `weeks` comes from (AC10.1). For E2 the request is as follows, with the `paces` array as in 027 and 3 weeks of 7 days, Monday first:

```json
{
  "raceDate": "2027-04-25",
  "paces": [ { "label": "Easy", "isRange": false, "target": "5:38", "min": "", "max": "" }, "…" ],
  "weeks": [
    { "days": [
      { "note": "", "am": null, "pm": null },
      { "note": "hilly route", "am": { "type": "subt", "km": null, "minutes": null, "wuCdMinutes": 25, "reps": 3, "repMinutes": 10 }, "pm": null },
      { "note": "", "am": { "type": "easy", "km": null, "minutes": 50, "wuCdMinutes": null, "reps": null, "repMinutes": null }, "pm": null },
      { "note": "", "am": null, "pm": null },
      { "note": "", "am": null, "pm": null },
      { "note": "", "am": null, "pm": null },
      { "note": "", "am": null, "pm": null }
    ] },
    { "days": [
      { "note": "", "am": null, "pm": null },
      { "note": "hilly route", "am": { "type": "subt", "km": null, "minutes": null, "wuCdMinutes": 25, "reps": 3, "repMinutes": 10 }, "pm": null },
      { "note": "", "am": { "type": "easy", "km": null, "minutes": 50, "wuCdMinutes": null, "reps": null, "repMinutes": null }, "pm": null },
      { "note": "", "am": { "type": "easy", "km": 10, "minutes": null, "wuCdMinutes": null, "reps": null, "repMinutes": null }, "pm": null },
      { "note": "", "am": null, "pm": null },
      { "note": "", "am": null, "pm": null },
      { "note": "", "am": null, "pm": null }
    ] },
    { "days": [
      { "note": "", "am": null, "pm": null },
      { "note": "", "am": null, "pm": null },
      { "note": "", "am": null, "pm": null },
      { "note": "", "am": null, "pm": null },
      { "note": "", "am": null, "pm": null },
      { "note": "", "am": null, "pm": null },
      { "note": "", "am": { "type": "race", "km": 42.2, "minutes": null, "wuCdMinutes": null, "reps": null, "repMinutes": null }, "pm": null }
    ] }
  ]
}
```
The response is the 027 `PlanPreviewResponse` (`startDate`, `weeks[]` with `distanceKm` / `easyPercent` / `subtPercent` / `days[]`, `issues[]`, `csv`, `fileName`), unchanged. Issue `week` numbers refer to the N filled weeks.

### Frontend (Angular)
- **Route / page:** unchanged (`/plan-builder`, `PlanBuilderShell` keyed on the person → `PlanBuilderPage`).
- **`plan-builder-page.ts`** (container):
  - Replaces `weeks` with `typical = signal(emptyWeek())`, `overrides = signal(Array.from({ length: DEFAULT_WEEKS − 1 }, () => null))`, `raceWeek = signal(emptyWeek())` and `singleWeeksOpen = signal(false)`.
  - `weekCount = computed(() => overrides().length + 1)` feeds the Weeks input. `weeks = computed(() => fillWeeks(...))` feeds `request`. Everything else in the preview pipeline (start date, `status`, `current`, `lastGood`) is unchanged.
  - Views, from the last good answer only when its `weeks.length === weekCount()` (027 AC14.3):
    - `typicalView`: `preview = shown?.weeks[overrides().indexOf(null)] ?? null`, `issues = typicalIssues(...)`.
    - `singleWeekViews`: one per override, `{ week: o ?? typical, changed: o !== null, preview: shown?.weeks[i], issues: o === null ? [] : issues of week i + 1 }`.
    - `raceView`: issues of week N.
  - `issueItems`: `[...new Set(issues.map((i) => issueLocation(i, overrides()) + i.message))]` (AC7.4).
  - Methods: `setTypical(week)`, `setSingleWeek(i, week)` (sets `overrides[i] = week`, which makes it Changed), `backToTypical(i)` (confirm, then sets null), `copyPrevious(i)` (confirm only if `overrides[i] !== null`), `setRaceWeek(week)`, `toggleSingleWeeks()`. `setWeekCount` uses `removedHaveChanges` and `resizeOverrides`, with the 027 confirm texts.
- **`plan-builder-page.html`**: Race card → Paces card → `<app-week-card heading="Typical week">` (`@if (weekCount() > 1)`) → the `Change single weeks` button (`.retry`, `aria-expanded`, same `@if`) → `@if (singleWeeksOpen())` the list of `<app-week-card>`s → `<app-week-card heading="Race week">` → Download card (unchanged).
- **`week-card/week-card.ts|.html|.scss`** (presentational):
  - Inputs: `week`, `heading: string` (replaces `index`/`count`), `copyFrom: string | null = null` (the previous week's heading; non-null shows `Copy previous week` with `aria-label="Copy {copyFrom} into {heading}"`), `changed = false`, `preview`, `issues`.
  - Outputs: `weekChange`, `copyPrevious`, and a new `backToTypical`.
  - When `changed`: a `span.changed-tag` `Changed` next to the `h2`, and a `Back to typical week` button (`aria-label="Put {heading} back to the typical week"`).
  - Adds the `.day-head` row and the `span.slot-label`s (R8). Each slot is wrapped in `div.am` / `div.pm` holding the label and `app-session-slot`. The media-query rules toggle which one shows.
- **`pace-table/pace-table.ts`**: the explanation line, the `.pace-head` row, and range inputs reordered to min, target, max. It becomes a grid with one column template (label · Min · Target · Max). Single rows put the target in the Target column, and issue lines span all columns. Inputs and outputs are unchanged.
- **Unchanged:** `session-slot.ts`, `plan-builder-shell.ts`, `core/api/plan-builder.models.ts`, `plan-builder.service.ts`.
- **States:**

| View | Loading | Empty | Error | Normal |
|---|---|---|---|---|
| Page | Spinner + `Loading your current paces…` (027) | n/a | Paces-unavailable notice (027) | Cards in AC11.2 order |
| Paces card | not rendered | Blank Easy / HM rows under the Min / Target / Max headings and the explanation line | Issue under its row | Prefilled rows, aligned under the headings |
| Typical week | not rendered (hidden at N = 1) | All `Rest`, `0.00 km` | Unchanged-week issues, once each, `aria-invalid` on the slot | Entries + numbers of the first unchanged week |
| Single weeks | not rendered (hidden at N = 1) | Closed: only the button | A Changed week's own issues | Open: Week 1 … N−1, unchanged ones showing the typical week, Changed ones tagged |
| Race week | not rendered | All `Rest`, `0.00 km` | Its issues (incl. plan issues in the Download list) | Entries + numbers |
| Download | `Updating…` | Lists `Enter the race date.` | `Couldn't work out the plan.` + Retry | Enabled `Download plan CSV` |

- **Chart:** none.

### Files expected to change
Frontend (edited):
- `frontend/src/app/features/plan-builder/plan-draft.ts`, `plan-draft.spec.ts`
- `frontend/src/app/features/plan-builder/plan-builder-page.ts`, `.html`, `.scss`, `plan-builder-page.spec.ts`
- `frontend/src/app/features/plan-builder/week-card/week-card.ts`, `.html`, `.scss`
- `frontend/src/app/features/plan-builder/pace-table/pace-table.ts`

Backend: none.

## Edge cases
| Case | Expected behaviour |
|---|---|
| No activities / manual activity / no HR | Not applicable: no activity, GPS or HR data is read |
| Time zones / DST | Not applicable: unchanged 027 date handling (plain `YYYY-MM-DD`) |
| Unit conversion | Unchanged: all km, minutes and percentages come from the backend |
| N = 1 | Only race week. The typical card and button are hidden, and the typical week is kept in memory for when N grows (AC2.6) |
| N = 2 | The list has only Week 1, so there's no `Copy previous week` button anywhere |
| Every week before race week Changed | The typical week is not in the request, and shows no numbers or issues (AC2.5, AC7.5). Its edits have no effect until a week goes back to it |
| Week edited back to match the typical week | Stays Changed (decision 1) |
| Copy onto an unchanged week | Becomes Changed with a copy, without asking. Copying from an unchanged week gives the typical entries, but frozen |
| Copy onto a Changed week | Asks first (AC6.3) |
| Shrinking removes only unchanged weeks | Nothing asked: their entries are the typical week's, which stays (decision 2) |
| Shrinking removes a Changed week | Asks first. Cancel restores the count (AC9.2) |
| Growing | New weeks follow the typical week, and Changed weeks keep their place relative to race week (AC9.1) |
| Race session in the typical week | Allowed (tune-up races, 027 AC6.4). Every unchanged week then has it |
| Invalid slot in the typical week | Shown once on the typical week and once in the Download list, not 15 times (R7) |
| Answer older than the latest overrides (300 ms window) | Numbers on screen are from the last good answer, as in 027. The Download list and the button use only the answer for the current request, so they always match |
| List closed with Changed weeks that have issues | Download lists `Week k · …`. The user opens the list to fix them |
| Person switch / reload | Typical week, overrides, race week and list state are reset (shell key, no drafts) |

## Privacy
- **Data fields & sensitivity:** the same as 027: pace settings and the plan (sessions, notes, race date), which are personal but not health data. No GPS, HR, Garmin key or token. Nothing new is collected.
- **Storage & retention:** none. In-memory signals only, with nothing in `localStorage`, `sessionStorage` or on the server. The downloaded CSV is personal data on the user's device, as in 027.
- **Scopes:** none.
- **Applicable privacy-check items:**
  - 1 ✅ No secrets. Test values are invented (E2 and the existing fixtures).
  - 2 ✅ No key or token is involved.
  - 3, 4, 5 n/a.
  - 6 ✅ Nothing is persisted.
  - 7 ✅ No GPS.
  - 8 ✅ No new log or `console` output.
  - 9, 10 n/a (no backend change).
  - 11 ⚠ Existing: no login, home network only. Unchanged.
  - 12 n/a.
  - 13 ✅ Notes, labels and headings are rendered by interpolation and input values only.
  - 14 ✅ Same XSRF-protected POST as 027.
  - 15 ✅ Unchanged contract.
  - 16 ✅ No third parties.
  - 17–19 n/a.
  - 20 ✅ The downloaded CSV is personal data (unchanged).
  - 21 ✅ Invented fixtures.

## Test plan
| AC | Test type | Test name |
|---|---|---|
| AC1.1–AC1.4 | frontend component (page) | `029 R1 - pace table has min target max headings, order and the explanation` |
| AC2.1, AC2.2, AC2.4 | frontend component | `029 R2 - typical week card is all rest and has no copy or back button` |
| AC2.3 | frontend component | `029 R2 - typical week fills every week before race week` |
| AC2.5 | frontend component | `029 R2 - typical week shows the first unchanged week's numbers` |
| AC2.6, AC9.4 | frontend component | `029 R2 - one week hides the typical week and the single weeks button` |
| AC3.1–AC3.4 | frontend component | `029 R3 - race week is its own card and starts empty` |
| AC4.1–AC4.4 | frontend component | `029 R4 - change single weeks opens week 1 to week n-1 showing the typical week` |
| AC5.1, AC5.2, AC5.4 | frontend component | `029 R5 - editing a week marks it changed until back to typical week` |
| AC5.3, AC10.2 | frontend component (E2) | `029 R5 - typical week edits skip changed weeks` |
| AC6.1–AC6.3 | frontend unit (`copyPreviousWeek`) + component | `029 R6 - copy previous week copies the shown week deeply`, `029 R6 - copy previous week only in the list and asks only for changed weeks` |
| AC7.1–AC7.5 | frontend unit (`typicalIssues`, `issueLocation`) + component | `029 R7 - typical issues are the unchanged weeks' slot issues once`, `029 R7 - issue locations name the typical week`, `029 R7 - problems in unchanged weeks show once on the typical week` |
| AC8.1, AC8.2 | frontend component | `029 R8 - day column headings and slot labels` |
| AC8.3, AC11.5 | manual at 375 px and 1280 px + style review | `029 R8/R11 - layout and tokens` |
| AC9.1–AC9.3 | frontend unit (`resizeOverrides`, `removedHaveChanges`) + component | `029 R9 - resizing adds unchanged weeks and removes from week 1`, `029 R9 - only removing a changed week asks` |
| AC10.1 | frontend unit (`fillWeeks`) | `029 R10 - fill weeks uses changed weeks, else the typical week, then race week` |
| AC10.3, AC10.4 | frontend component | updated 027 `R12 - …` tests (first request = 16 empty weeks; one debounced request per typical edit) |
| AC10.5 | diff review + both check commands (027 backend suites unchanged) | — |
| AC11.1–AC11.4 | frontend component | `029 R11 - sections in order` (N ≥ 2 and N = 1), updated 027 `R14 - …` tests |

**Existing 027 tests to update** (same names, so the history is kept):
- `plan-builder-page.spec.ts`:
  - `R14 - sections in order and a fresh draft is all rest`: 5 headings, and `Typical week Monday AM session`.
  - `R12 - …` (both tests), `R5 - …` and `R13 - flip starts a fresh builder`: `Week 1 …` labels become `Typical week …`.
  - `R6 - issues show…`: the week-1 issue is now listed as `Typical week · Mon AM: `.
  - `R3 - week count…`: the confirm is triggered by a Changed week (open the list and edit Week 1).
  - `R4 - copy previous week…`: open the list. There is no `into Race week` label. The confirm happens only for a Changed target.
- `plan-draft.spec.ts`: replace the `resizeWeeks`, `removedHaveEntries`, `weekHasEntries`, `copyPreviousWeek` and `issueLocation` tests with the 029 ones above.

## Out of scope
- Any backend, API or CSV-format change (non-goal).
- Saving drafts or the typical week between visits (non-goal), including warning before leaving.
- Automatic progression or build-up between weeks (non-goal).
- A "typical" version of race week (non-goal).
- Showing which weeks are Changed while the list is closed.

## Suggested follow-ups
- Show `2 weeks changed` next to `Change single weeks` while the list is closed.
- A way to copy the typical week (or Week N−1) into race week: S8 removes 027's `Copy Week N−1 into Race week`.
- Use the same Min / Target / Max labels and order in the 010 workout pace picker, if it shows a range.
- Show each week's dates in the list (027 follow-up).

## Risks & decisions to confirm
- **Where the explanation line goes:** under the card's `Paces` heading, above the Min / Target / Max row, not between the column headings and the inputs, where it would split the labels from their columns.
- **Race week loses `Copy previous week`.** S8 limits copying to the single-weeks list, so the 027 option to copy the last training week into race week is gone. Race week always starts empty (S4).
- **`Back to typical week` asks first** (`Put Week 3 back to the typical week?`), like copying onto a Changed week and removing Changed weeks (confirmed by the user 2026-12-13).
- **Copy rules changed from 027:** a copy always makes the target Changed, even when the source is an unchanged (typical) week. It asks only when the target is already Changed. In 027 it asked whenever the target had entries, and every unchanged week now shows the typical week's entries.
- **Typical-week numbers come from the first unchanged week.** If every week before race week is Changed, the typical week isn't sent, and shows no km or problems.
- **Unchanged weeks in the open list show no problem markers** (S9 taken literally), even when they show the typical week's invalid slot. The problem shows on the typical week.
- **The confirm texts are unchanged from 027** (`Remove the first 2 weeks and everything in them?`, `Replace Week 3 with a copy of Week 2?`). Now they only appear when a Changed week would be lost.
- **The typical week survives N = 1:** it is hidden, not cleared, and comes back when N grows.
- **Several 027 page tests change** because the default visible grid moved from `Week 1` to `Typical week` (listed in the Test plan).
- **Unrelated:** `.env.example` shows as modified in the working tree, as it did during 027. It's not part of this feature, so leave it out of the 029 commit.
