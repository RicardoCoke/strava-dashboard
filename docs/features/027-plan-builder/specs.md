# Spec: Plan builder

**Feature ID:** 027 · **Status:** Approved · **Intent:** [intent.md](./intent.md) · **Date:** 2026-12-11

## Summary
A new "Plan builder" page (`/plan-builder`, fourth entry in the nav menu) lets the selected person enter a race date, a number of weeks (1 to 30) and an AM/PM session grid for each Monday-to-Sunday week. The pace table starts with that person's current plan paces and can be edited. On each change, the page sends the draft to a new stateless endpoint, `POST /api/plan-builder/preview`. The backend works out the start date, the km of every session (minutes are converted at the Easy or HM pace), the day and week totals, a list of problems, and, when there are no problems, the plan CSV in the 004 format. The page shows the numbers and problems, and a Download button saves that exact CSV. Nothing is stored on the server. The CSV writer sits next to the existing parser, so tests can show that the file loads in the calendar.

## Requirements
| ID | Requirement | Priority |
|---|---|---|
| R1 | A "Plan builder" link, fourth in the nav menu after Compare, opens the lazy-loaded `/plan-builder` page. The page is keyed on the selected person | Must |
| R2 | Race date and number of weeks (1–30) inputs. The start date (Monday of race week minus weeks − 1) is shown with the person's `.env` variable name | Must |
| R3 | One card per week, Monday to Sunday, each day with an optional note, an AM slot and a PM slot. Changing the number of weeks adds or removes weeks on the week-1 side, so the race week keeps its content | Must |
| R4 | "Copy previous week" copies week N−1's sessions and notes into week N, and asks first if week N already has entries | Must |
| R5 | Session types and their inputs: Rest (empty), Easy and Long (km or minutes), SubT (WU/CD minutes + reps × minutes), Race (km), Bike, Swim and Gym (minutes) | Must |
| R6 | The backend checks every session, pace and the plan as a whole, and returns problems ("issues"). Any issue blocks the download, including an Easy or Long session with neither km nor minutes, or both | Must |
| R7 | Each session's km is worked out: minutes at the Easy pace (Easy, Long, WU/CD) or the HM pace (SubT reps), km as entered, race distance as entered, and 0 for Bike, Swim and Gym. It is shown under the slot | Must |
| R8 | Each day's EASY minutes, SUBT minutes and km, and each week's km, easy % and subT %, are computed from the entries, not typed | Must |
| R9 | The pace table starts with the selected person's current plan paces and is editable. Easy and HM rows are always present | Must |
| R10 | The CSV follows the 004 format exactly as specified below (pace header, `WEEK 1…N` with the last block `RACE WEEK`, decimal comma, `AM … \| PM …`, `RACE 42,2K`), and it loads in the existing calendar unchanged | Must |
| R11 | Download saves the CSV from the latest preview. It is enabled only when that preview matches the current draft and has no issues | Must |
| R12 | `POST /api/plan-builder/preview`: exact JSON contract, XSRF-protected, strict input checks (400), no storage, no logging of content, and the same answer for either person | Must |
| R13 | Everything follows the selected person: paces come from that person's plan, the `.env` variable name is theirs, and a person flip starts a fresh builder | Must |
| R14 | Loading, empty, error and normal states for every part of the page. Usable at 375 px and desktop widths, with 002 dark theme tokens only | Must |
| R15 | No regression: the plan parser, calendar, `GET /api/training-plan`, race-day form (011) and the other pages are unchanged | Must |

## Acceptance criteria

**Conventions.** Examples use invented paces: Easy `6:00` (360 s/km) and HM `4:10`–`4:20` with target `4:15` (255 s/km). The **example draft E1** is used in several ACs:
- Race date `2027-04-25` (a Sunday), 2 weeks.
- Paces: Easy `6:00`, then HM `4:10`–`4:20`, target `4:15`.
- Week 1:
  - Mon: empty.
  - Tue: note `hilly route`, AM SubT with WU/CD 25 and 3 × 10.
  - Wed: AM Easy 50 min.
  - Thu: AM Easy 10 km.
  - Fri: AM Easy 50 min, PM Gym 40 min.
  - Sat: PM Bike 60 min.
  - Sun: note `long run`, AM Long 100 min.
- Week 2 (race week): Wed AM Easy 30 min, Sun AM Race 42.2 km. Every other day is empty.

"Issue" means an entry in the response's `issues` list. Week numbers in issues are 1-based.

### R1 — Nav entry and route
- **AC1.1** Given the nav menu is open, then it lists `Performance` (`/`), `Recovery` (`/recovery`), `Compare` (`/compare`) and `Plan builder` (`/plan-builder`), in that order. The two existing 023/025 nav tests that list three links are updated to four.
- **AC1.2** Given the current URL is `/plan-builder`, then only the `Plan builder` link has `aria-current="page"` and the class `active`.
- **AC1.3** Given navigation to `/plan-builder`, then `PlanBuilderShell` is lazy-loaded (`loadComponent`). It renders `PlanBuilderPage`, whose header has the same layout as Recovery: nav menu, `h1` "Plan builder", person switch and bell.
- **AC1.4** Given the production build, when `/plan-builder` is opened directly, then the existing `singlePageApplication` serves `index.html`. No backend change is needed.

### R2 — Race date, weeks and start date
- **AC2.1** `PlanBuilder.startDate(raceDate, weekCount)` = `raceDate.with(previousOrSame(MONDAY)).minusWeeks(weekCount − 1)`:
  - `2027-04-25` (Sun), 2 → `2027-04-12`
  - `2027-04-25`, 16 → `2027-01-04`
  - `2027-06-26` (Sat), 20 → `2027-02-08`
  - `2027-04-21` (Wed), 1 → `2027-04-19`
  - `2027-04-25`, 30 → `2026-09-28`
- **AC2.2** Given `raceDate` is `""`, then the response's `startDate` is `null` and the issue `Enter the race date.` is returned.
- **AC2.3** Given the page, then the "Race" card has a `Race date` input (`type="date"`, empty at start) and a `Weeks` input (`type="number"`, `min=1`, `max=30`, `step=1`, value `16` at start). Given a response with `startDate: "2027-01-04"` and Ricardo selected, then the card shows `Week 1 starts Mon 4 Jan.` (`formatShortDate`) and `Set TRAINING_PLAN_START_DATE=2027-01-04 in .env.` (the variable and value inside `<code>`). Given `startDate: null`, then it shows `Enter the race date to see the start date.`
- **AC2.4** The week count is applied on the input's `change` event (blur, Enter or the spinner), not on each keystroke, so typing `18` over `16` never passes through 1 week. Given a value that isn't a whole number from 1 to 30, then `Enter 1 to 30 weeks.` shows under the input and the grid keeps its current size.

### R3 — Week grid
- **AC3.1** Given N weeks, then N week cards render in order. Their `h2` headings are `Week 1` … `Week N−1`, and the last is `Race week`. With N = 1 the only card is `Race week`. Each card has 7 day rows, `Mon` to `Sun`. Each row has a note input (`maxlength=60`), an AM slot and a PM slot.
- **AC3.2** A new week has every slot set to Rest (`null`) and every note set to `""`.
- **AC3.3** The grid is anchored at the race week:
  - Changing 16 → 18 adds 2 empty weeks before the old week 1, so the old week k becomes week k+2.
  - Changing 18 → 16 removes the first 2 weeks.
  - The race week and the weeks just before it never move relative to the race.
- **AC3.4** Given a decrease that would remove weeks with at least one session or non-empty note, then `window.confirm('Remove the first 2 weeks and everything in them?')` is asked, with the count filled in. Cancel keeps the grid and puts the previous count back in the input. Given the removed weeks are empty, then nothing is asked.

### R4 — Copy previous week
- **AC4.1** Given weeks 2…N, then each card has a `Copy previous week` button with `aria-label="Copy Week 4 into Week 5"`, using the R3 headings, so the last card's label ends in `into Race week`. Week 1 has no such button.
- **AC4.2** When it is clicked on week 5, then week 5's 7 days (both slots and the note) become a deep copy of week 4's. A later edit to either week doesn't change the other.
- **AC4.3** Given week 5 has any session or non-empty note, then `window.confirm('Replace Week 5 with a copy of Week 4?')` is asked first, and Cancel changes nothing. Given week 5 is empty, then nothing is asked.

### R5 — Session types and inputs
- **AC5.1** Each slot has a `<select>` with the options, in order: `Rest`, `Easy`, `Long`, `SubT`, `Race`, `Bike`, `Swim`, `Gym`. `Rest` is the default and means the slot is `null` (an empty slot). Its accessible name is like `Week 3 Tuesday AM session`.
- **AC5.2** The inputs shown depend on the type. All are `type="number"` with the given `min`, `max` and `step`:

  | Type | Inputs |
  |---|---|
  | Rest | none |
  | Easy, Long | `km` (0.01–300, step 0.01) and `min` (1–720, step 1) |
  | SubT | `WU/CD min` (0–180, step 1), `reps` (1–50, step 1), `×`, `min` per rep (1–60, step 1) |
  | Race | `km` (0.01–300, step 0.01) |
  | Bike, Swim, Gym | `min` (1–720, step 1) |

  Every input has an accessible name with the week, day, slot and field, e.g. `Week 3 Tuesday AM km`. An empty input is sent as `null`.
- **AC5.3** Changing the type between non-Rest types keeps the values already entered. Fields the new type doesn't use are hidden, and the backend ignores them (AC6.7). Choosing `Rest` sets the slot to `null`.

### R6 — Issues and validation
All checks run in the backend (`PlanBuilder`). A slot with an issue has km `null` (R7) and counts as 0 in the totals (AC8.4).
- **AC6.1 (km or minutes)** Given an Easy or Long slot with both `km` and `minutes` null, then the slot issue is `Enter km or minutes.` Given both set, then it is `Enter km or minutes, not both.`
- **AC6.2 (slot values)** Slot issues, with exact messages:

  | Condition | Message |
  |---|---|
  | `km` (Easy, Long, Race) after rounding half-up to 2 decimals is < 0.01 or > 300 | `Enter km from 0.01 to 300.` |
  | `minutes` (Easy, Long, Bike, Swim, Gym) not a whole number from 1 to 720 | `Enter whole minutes from 1 to 720.` |
  | Bike, Swim or Gym with `minutes` null | `Enter the minutes.` |
  | SubT with `reps` or `repMinutes` null | `Enter the reps, like 3 × 10 min.` |
  | SubT `reps` not whole 1–50, or `repMinutes` not whole 1–60 | `Enter 1 to 50 reps of 1 to 60 whole minutes.` |
  | SubT `wuCdMinutes` not null and not whole 0–180 (null counts as 0) | `Enter whole WU/CD minutes from 0 to 180.` |
  | Race with `km` null | `Enter the race distance in km.` |
  | Race slot on a day whose other slot isn't empty (reported on the race slot) | `A race must be the only session of its day.` |
- **AC6.3 (paces)** A pace row is *blank* when every field it uses is `""` (`target` for a single pace, `min`/`max`/`target` for a range). Blank rows give no issue and are left out of the CSV. Pace issues (`pace` = the row's label):

  | Condition | Message |
  |---|---|
  | A filled field that `PlanHeaderParser.parsePaceSeconds` rejects, or that is outside 120–900 s/km (2:00–15:00) | `Enter paces as m:ss, from 2:00 to 15:00 per km.` |
  | A non-blank range row with `min` or `max` empty | `Enter both ends of the range.` |
  | A range with `min` > `max` (in seconds) | `Put the faster pace first.` |
  | The Easy row is blank, and there is any Easy or Long slot, or some SubT slot has WU/CD > 0 | `Enter the Easy pace: it turns minutes into km.` |
  | The HM row is blank, and there is any SubT slot | `Enter the HM pace: it turns SubT reps into km.` |

  The Easy row is the row whose label is `Easy`, and the HM row is the row whose label is `HM` (both case-insensitive). If one is missing from the request, it counts as blank.
- **AC6.4 (plan)** Plan issues (`week`, `day`, `slot` and `pace` all null):
  - `raceDate` is `""` → `Enter the race date.`
  - `raceDate` is set, and the last week has no Race slot on the race date's weekday → `Add a Race session on Sunday of the race week (the race date).` (weekday in English, capitalised).
  - `raceDate` is set, and the last week has a Race slot on a later weekday → `Remove the Race session after the race date in the race week.`
  - Race slots in earlier weeks (tune-up races) are allowed.
- **AC6.5 (order and CSV)** Issues are ordered: plan issues first, then pace issues in row order, then slot issues by week, day and AM before PM. `csv` and `fileName` are non-null exactly when `issues` is empty.
- **AC6.6 (UI)** In the UI:
  - Each slot issue shows as text under its slot, and that slot's `<select>` has `aria-invalid="true"`.
  - Each pace issue shows under its pace row.
  - The Download card lists every issue under `Fix these before downloading:`. Each item has a location prefix: `Week 3 · Tue AM: `, `Race week · Sun AM: `, or `HM pace: `. Plan issues have no prefix.
  - All messages are rendered by interpolation.
- **AC6.7 (ignored fields)** Given an Easy slot that also carries `wuCdMinutes: 25`, or a Bike slot that carries `km: 10`, then those fields are ignored: no issue, and they have no effect on km, minutes or text.

### R7 — Session km
`km = minutes × 60 / paceSecondsPerKm`. The *conversion pace* of a pace row is its `target`, or `(min + max) / 2` when the target is blank. A session's km is the sum of its unrounded parts, then rounded half-up to 2 decimals.
- **AC7.1** Easy 50 min at 6:00 → `8.33`. Long 100 min → `16.67`. Easy 30 min → `5.00`.
- **AC7.2** SubT with WU/CD 25 and 3 × 10, HM target 4:15 → 25 × 60 / 360 + 30 × 60 / 255 = 11.2255… → `11.23`. With no HM target and the range 4:10–4:22 (conversion pace 256) → `11.20`. With WU/CD 0 → reps only (`7.06` with target 4:15). Recovery jogs have no input and add nothing.
- **AC7.3** Easy or Long given in km: the value as entered, rounded to 2 decimals: `10` → `10.00`, `8.555` → `8.56`. Its minutes are worked out the other way at the Easy pace, `km × pace / 60` rounded half-up to whole minutes: `10` km at 6:00 → `60`, `8.5` km at 5:38 → `48` (47.88…). These minutes count as EASY minutes (AC8.1, AC8.3).
- **AC7.4** Race: `km` as entered (`42.2` → `42.20`). Bike, Swim and Gym: `0.00`. Empty slot: no km (`null`).
- **AC7.5 (UI)** Given a filled slot whose km in the latest response is non-null, then `8.33 km` (`formatTwoDecimals` + ` km`) shows under it. Bike, Swim and Gym show `0.00 km`.

### R8 — Day and week numbers
- **AC8.1 (day minutes)** The day's EASY minutes are the sum of its slots' Easy/Long minutes (as entered, or worked out from km by AC7.3), SubT `wuCdMinutes`, and Bike/Swim/Gym `minutes`. The day's SUBT minutes are the sum of `reps × repMinutes`. Race adds 0 minutes. In E1 week 1, EASY Mon…Sun is `0, 25, 50, 60, 90, 60, 100` and SUBT is `0, 30, 0, 0, 0, 0, 0`.
- **AC8.2 (km)** A day's km is the sum of its slot km. A week's km is the sum of its day km. Sums use the already-rounded values and come to exact 2-decimal results. E1 week 1: days `0.00, 11.23, 8.33, 10.00, 8.33, 0.00, 16.67`, week `54.56`. E1 race week: `47.20`.
- **AC8.3 (split)** The split uses running minutes only. Running easy = Easy/Long minutes (entered or from km) + SubT WU/CD, and running subT = reps minutes. Bike, Swim and Gym are left out. `subtPercent = round2(subT / (easy + subT) × 100)` and `easyPercent = 100 − subtPercent`. When the running minutes total 0, both are `0.00`.
  - E1 week 1: easy 285, subT 30 → `90.48` / `9.52`.
  - E1 race week: `100.00` / `0.00`.
  - A week of km-only easy runs and gym: `100.00` / `0.00`.
  - A week of only gym: `0.00` / `0.00`.
- **AC8.4** A slot with an issue, or whose pace is missing, counts as 0 km and 0 minutes in the day and week numbers.
- **AC8.5 (UI)** Each week card shows `54.56 km · 90.48% easy · 9.52% subT`, or just `54.56 km` when both percents are 0 (the 019 rule). Each day row shows its km (`11.23 km`).

### R9 — Pace table
- **AC9.1** Given `GET /api/training-plan` returns 200 and passes `isTrainingPlanResponse`, then the table has one row per `targetPaces` entry, in order:
  - Single pace (`min`/`max` null): one input, filled with `formatPace(target)`, or `""` when the target is null.
  - Range: `min`, `max` and `target` inputs, filled the same way.
  - Labels are shown as given (`Easy`, `15K`, `30K`) and can't be edited.
- **AC9.2** If no row has key `easy`, then a blank single `Easy` row is appended. If no row has key `hm`, then a blank range `HM` row is appended (after Easy if both are added). With the shared fixture `trainingPlan()` (Easy, 15K, 30K), the rows are `Easy 5:38`, `15K 4:00 / 4:10 / 4:05`, `30K 4:15 / 4:22 / ""`, `HM "" / "" / ""`.
- **AC9.3** Given the request fails (404, 422, 503, 500, network) or the body fails the shape check, then the rows are a blank `Easy` (single) and a blank `HM` (range), and a `.notice` above the table reads `Your current plan's paces aren't available, so the table starts empty.` Given 200 with `targetPaces: []`, then the same two blank rows show without the notice.
- **AC9.4** Editing any pace field changes the draft and triggers a preview (AC12.7). Under the table, the hint reads `Easy turns Easy, Long and WU/CD minutes into km (and km into minutes). HM turns SubT reps into km (its target, or the middle of the range).`
- **AC9.5** Rows other than Easy and HM (e.g. 15K, 30K) are only written to the CSV header. They are never used for conversion.

### R10 — The CSV
- **AC10.1 (exact text)** Given E1, then `csv` is exactly the following. Lines end in `\n`, including the last one. Week rows have 16 cells, so 15 semicolons.
  ```
  EASY PACE;HM PACE (min-max);
  0:06:00;0:04:10;0:04:20
  ;0:04:15;
  ;;;;;;;;;;;;;;;
  WEEK 1;;MONDAY;;TUESDAY (hilly route);;WEDNESDAY;;THURSDAY;;FRIDAY;;SATURDAY;;SUNDAY (long run);
  ;;;;;;;;;;;;;;;
  ;;;;;25' WU/CD + 3x10' subT;;50' easy;;10 km easy;;AM 50' easy | PM Gym 40';;AM | PM Bike 60';;100' easy
  EASY;90,48;0;;25;;50;;60;;90;;60;;100;
  SUBT;9,52;0;;30;;0;;0;;0;;0;;0;
  VOLUME [km];54,56;0,00;;11,23;;8,33;;10,00;;8,33;;0,00;;16,67;
  ;;;;;;;;;;;;;;;
  RACE WEEK;;MONDAY;;TUESDAY;;WEDNESDAY;;THURSDAY;;FRIDAY;;SATURDAY;;SUNDAY;
  ;;;;;;;;;;;;;;RACE 42,2K;
  ;;;;;;;30' easy;;;;;;;;
  EASY;100,00;0;;0;;30;;0;;0;;0;;0;
  SUBT;0,00;0;;0;;0;;0;;0;;0;;0;
  VOLUME [km];47,20;0,00;;0,00;;5,00;;0,00;;0,00;;0,00;;42,20;
  ;;;;;;;;;;;;;;;
  ```
  `fileName` is `training-plan-2027-04-25.csv`.
- **AC10.2 (pace header)** Non-blank pace rows are written left to right from column 0, in request order. A single pace takes 1 column, and a range takes 2 (min, then max). The header has 3 rows:
  - Row 1: the title `"<LABEL in upper case> PACE"`, plus ` (min-max)` for a range, in each pace's first column.
  - Row 2: the single target, or the range min and max.
  - Row 3: the range target, or empty.

  Each header row has exactly as many cells as the paces use. Values are `h:mm:ss` (`360` → `0:06:00`). A separator row (15 semicolons) follows. With no non-blank pace, there are no header rows and the file starts with `WEEK 1` (or `RACE WEEK`).
- **AC10.3 (blocks)** Week *i* of N is written as 7 rows:
  - Header row: column 0 is `WEEK i` (`RACE WEEK` for i = N). Day *d* (0 = Monday) writes `MONDAY`…`SUNDAY` in column `p = 2 + 2d`, plus ` (<note>)` when the trimmed note isn't empty.
  - Type row: empty except a race day's `p` cell.
  - Session row: column `p` is always empty, and the day text goes in column `s = 3 + 2d`.
  - `EASY` row: easy %, then each day's EASY minutes as a whole number in column `p`.
  - `SUBT` row: subT %, then each day's SUBT minutes.
  - `VOLUME [km]` row: week km, then each day's km.
  - Separator row.

  Percents and km have 2 decimals with a decimal comma. Every other cell is empty.
- **AC10.4 (day text)** Session texts use a decimal comma and drop trailing zeros (`formatPlainNumber` with `.` → `,`):

  | Session | Text |
  |---|---|
  | Easy/Long, minutes m | `m' easy` (Long is written as Easy) |
  | Easy/Long, km k | `k km easy` (`8,5 km easy`) |
  | SubT, WU/CD w > 0, r × m | `w' WU/CD + rxm' subT` |
  | SubT, WU/CD 0 or null | `rxm' subT` |
  | Bike, Swim, Gym, minutes m | `Bike m'`, `Swim m'`, `Gym m'` |
  | Race k | type-row cell `p` = `RACE kK` (`RACE 42,2K`, `RACE 5K`, `RACE 226K`). Session cell empty |

  | Day | Session cell `s` |
  |---|---|
  | Empty | empty (the parser shows `Rest`) |
  | Only AM | the AM text |
  | PM filled | `AM <am text> \| PM <pm text>`, or `AM \| PM <pm text>` when AM is empty |
  | Race day | empty (the race cell is in the type row) |
- **AC10.5 (quoting)** A cell containing `;` or `"` is wrapped in `"…"`, with inner `"` doubled. Given the note `5x6' "fast"; hills`, then the header cell is `"TUESDAY (5x6' ""fast""; hills)"`. The file is UTF-8 without a BOM.
- **AC10.6 (round trip: S9)** Given E1's `csv`, when it goes through `SemicolonCsv.parse` → `TrainingPlanParser.parse` → `BuildCalendarBuilder.build(plan, 2027-04-12, today = 2027-04-01)`, then:
  - The result is `Valid` with 2 weeks labelled `WEEK 1` and `RACE WEEK`.
  - Paces: `easy` 360, and `hm` min 250, max 260, target 255.
  - Week 1 has `distance 54.56`, `easyPercent 90.48` and `subtPercent 9.52`.
  - Week 1 days (session / note / easy min / subT min / km):
    - Mon `Rest`, `isRest`
    - Tue `25' WU/CD + 3x10' subT` / `hilly route` / 25 / 30 / 11.23
    - Wed `50' easy` / 50 / 0 / 8.33
    - Thu `10 km easy` / 60 / 0 / 10.0
    - Fri `AM 50' easy | PM Gym 40'` / 90 / 0 / 8.33
    - Sat `AM | PM Bike 60'` / 60 / 0 / 0.0 (**not rest**)
    - Sun `100' easy` / `long run` / 100 / 0 / 16.67
  - The race week's Sunday has session `RACE 42,2K`, `race.isMarathon = true` and km 42.2. Its Wednesday is `30' easy` with 5.0 km. Every other day is Rest.
  - `startDate = 2027-04-12`, `endDate = raceDate = 2027-04-25`.
- **AC10.7 (Saturday race)** Given race date `2027-06-26` (a Saturday), 2 weeks and the race week's Saturday AM Race 226 km, then the type cell is `RACE 226K`. After the round trip with start `2027-06-14`, `raceDate = 2027-06-26` and `race.label = "226K race"`, and the empty Sunday is Rest.
- **AC10.8 (labels)** 1 week gives only `RACE WEEK`. 30 weeks give `WEEK 1` … `WEEK 29`, then `RACE WEEK`.
- **AC10.9 (text round trip)** Given AC10.5's note, and another note `Ribeira à noite`, then after parsing, `note` equals each original exactly.
- **AC10.10 (calendar halves)** Given the existing `weekRows` (frontend `plan-view.ts`, unchanged), then `AM 50' easy | PM Gym 40'` gives `[["50' E"], ["Gym 40'"]]`, and `AM | PM Bike 60'` gives `[[""], ["", "Bike", " 60'"]]`. This is a new test only, with no code change.

### R11 — Download
- **AC11.1** The `Download plan CSV` button is enabled only when all of these hold: the latest successful preview was for the current draft (the same request object as AC12.7), its `issues` is empty, and `csv` is non-null. Otherwise it is `disabled`.
- **AC11.2** When it is clicked, then a `Blob([csv], { type: 'text/csv;charset=utf-8' })` is saved through an `<a download="<fileName>">` click, and the object URL is revoked. The file content is byte-for-byte the response's `csv`. No other request is sent, and nothing is written to `localStorage` or `sessionStorage`.
- **AC11.3** Next to the disabled button, the Download card shows why, one of: `Updating…` (`role="status"`), the issue list (AC6.6), or the preview error (AC14.4).

### R12 — `POST /api/plan-builder/preview`
- **AC12.1** Given a valid request, then the response is 200 with exactly the JSON in *Backend API*. `weeks` has the same length as the request's, and each week has 7 `days`. Every key is always present (`null`, not missing).
- **AC12.2** Given no `X-XSRF-TOKEN` header, or one that doesn't match the `XSRF-TOKEN` cookie, then the response is 403 `xsrf_invalid` (existing). Checks run in order: XSRF (403), then input (400), then 200.
- **AC12.3** The response is 400 `{"error":"invalid_plan_draft","message":"The plan could not be read."}` for any of these:
  - a body over 256 KB (`MAX_DRAFT_BYTES = 262_144`) or not JSON
  - a missing key, a wrong JSON type or an unknown key
  - `weeks` size outside 1–30, or any `days` size other than 7
  - a `type` outside `easy|long|subt|race|bike|swim|gym`
  - `raceDate` neither `""` nor `YYYY-MM-DD`
  - a note over 60 characters or containing `\n` or `\r`
  - more than 10 pace rows, a label that is blank, over 20 characters or contains a line break, or two labels equal ignoring case

  Decoding errors are caught in the route, so they never reach `StatusPages` (which would give 500).
- **AC12.4** Given the same body with `X-Person: ricardo`, `X-Person: marina` or no header, then the responses are identical. With Marina not configured, `X-Person: marina` still gets 200. The route is mounted outside `forPerson`, like `/api/health`.
- **AC12.5** The endpoint makes no outbound call and writes nothing to the database or disk. It adds no log line. `CallLogging` records only the method and path, never the body or the CSV.
- **AC12.6 (frontend service)** `PlanBuilderService.preview(request)` sends `POST /api/plan-builder/preview` with the request as the JSON body. Angular's existing `withXsrfConfiguration` adds the header.
- **AC12.7 (frontend pipeline)** In the page:
  - No preview is sent until the paces request has settled (that also makes sure the XSRF cookie exists). Then one POST is sent with the initial draft.
  - After each change to the draft (race date, week count, paces, notes, slots, copy), exactly one POST is sent `PREVIEW_DEBOUNCE_MS = 300` ms after the last change. A newer request cancels an older pending one (`switchMap`).
  - The `request` is a `computed` from the draft signals, so a new object exists for every change. The preview state remembers which object it answered (AC11.1).

### R13 — Per person
- **AC13.1** Given Ricardo is selected, then `GET /api/training-plan` is sent with `X-Person: ricardo` and the table shows his fixture paces. Given Marina is selected and her plan returns `targetPaces: []`, then the table shows only the blank `Easy` and `HM` rows. None of Ricardo's values appear in any input.
- **AC13.2** Given entries on the page, when the person switch is flipped, then `PlanBuilderShell` (`@for (person of [store.person()]; track person)`) destroys the page and creates a new one. The new page has a blank draft (16 empty weeks, no race date), sends a new `GET /api/training-plan` with the new `X-Person`, and cancels any pending request of the old page.
- **AC13.3** Given Marina is selected and `startDate: "2027-01-04"`, then the line reads `Set MARINA_TRAINING_PLAN_START_DATE=2027-01-04 in .env.`

### R14 — States and look
- **AC14.1 (loading)** While the paces request is pending, the page shows the header and `<app-ring-spinner>` with `Loading your current paces…` in a `role="status"` element. No form is rendered.
- **AC14.2 (normal)** After the paces request settles, the page shows, in order: the "Race" card, the "Paces" card, the week cards, then the "Download" card. All are `section.card` with an `h2`.
- **AC14.3 (updating)** While a change has no answer yet (including the 300 ms wait), the Download card shows `Updating…` and the button is disabled. The numbers on screen are the last successful response's. They are hidden while that response's `weeks` length differs from the draft's (after a resize).
- **AC14.4 (error)** Given the preview fails (403, 400, 500, network, or a body that fails `isPlanPreviewResponse`), then the Download card shows `Couldn't work out the plan.` in `role="alert"` and a `Retry` button, which sends the current request at once. The entries are kept, and the button stays disabled.
- **AC14.5 (empty)** Given a fresh draft, then every slot shows `Rest`, every week shows `0.00 km`, and the Download card lists `Enter the race date.`
- **AC14.6 (look, manual + style review)**
  - Colours use only `var(--color-*)` tokens (002). Cards, `.notice` and `Retry` reuse the existing styles.
  - At 720 px and wider, a day row is a grid: day · note · AM · PM · km.
  - At 375 px, a day row stacks: day and km, then the note, AM and PM, each full width.
  - Inputs are at least 44 px high and have the global focus ring. There is no horizontal page scroll at 375 px.
- **AC14.7 (text safety)** Notes and labels appear only as input values and interpolated text. There is no `[innerHTML]`.

### R15 — No regression
- **AC15.1** The diff doesn't touch these:
  - `TrainingPlanParser.kt`, `PlanDayParser.kt`, `PlanHeaderParser.kt`, `PlanCells.kt`, `SemicolonCsv.kt`, `BuildCalendarBuilder.kt`, `TrainingPlanService.kt`
  - `TrainingPlanRoutes.kt`, `TrainingPlanDtos.kt`
  - the `racedayform/` package
  - `plan-view.ts`, `build-calendar/*`, `training-plan.models.ts`, `training-plan.service.ts`
- **AC15.2** The backend and frontend check commands pass. The only existing tests changed are the nav-menu link lists (AC1.1). New tests are added to `app.spec.ts` and `plan-view.spec.ts`.
- **AC15.3** No new env variable, dependency, DB table or Garmin call. `.env.example` is unchanged.

## Traceability
| Success criterion (intent) | Covered by |
|---|---|
| S1 nav entry next to Performance, Recovery, Compare | R1 |
| S2 race date + weeks → start date for `.env` | R2, R13 (AC13.3) |
| S3 Mon–Sun AM/PM grid per week, copy previous week | R3, R4 |
| S4 km or minutes, never neither/both; can't download otherwise | R5, R6 (AC6.1, AC6.5, AC6.6), R11 (AC11.1) |
| S5 minutes → km shown, using the type's pace | R7, R9 (AC9.5) |
| S6 SubT = WU/CD at Easy + reps at SubT (HM) pace, no recovery jogs | R5 (AC5.2), R7 (AC7.2) |
| S7 Easy/Long Easy pace, SubT HM pace, Race distance, Rest empty, Bike/Swim/Gym minutes and 0 km | R5, R7 (AC7.1–AC7.4), R8 (AC8.1, AC8.3) |
| S8 pace table starts with current plan paces, editable | R9 |
| S9 CSV loads in the calendar: weeks, days, AM/PM, per-day numbers, totals, race day | R8, R10 (AC10.6–AC10.10), R11, R12 |
| S10 works for the selected person with their paces | R13, R9 (AC9.1–AC9.3) |
| Constraint: 004 format, decimal comma, pace header, `RACE WEEK`, `RACE 42,2K` | R10 (AC10.1–AC10.5, AC10.8) |
| Constraint: start = Monday of race week − (weeks − 1) weeks, no dates in the CSV | R2 (AC2.1), R10 (AC10.3) |
| Constraint: two-a-days as `AM … \| PM …` | R10 (AC10.4, AC10.10) |
| Constraint: no login, person from the selector | R12 (AC12.4), R13 |
| Assumption: race day in the final week, any weekday | R6 (AC6.4), R10 (AC10.7) |
| Assumption: day/week numbers computed, not typed | R8 |
| Assumption: optional day note | R3 (AC3.1), R10 (AC10.3, AC10.9) |
| Assumption: km sessions used as-is (their minutes from the Easy pace, confirmed change) | R7 (AC7.3), R8 (AC8.1) |
| Resolved Q3: HM target or middle of range | R7 (AC7.2), R9 (AC9.5) |
| Resolved Q4: 1–30 weeks | R2 (AC2.4), R12 (AC12.3) |
| Non-goals (download only, no import, no calendar change, no generation, no drafts) | R11 (AC11.2), R12 (AC12.5), R15, Out of scope |

## Design

### Data from Strava / Garmin
None. No Strava endpoint, scope or token is used (Strava was removed in 021), and no Garmin call is made. 401/429/network behaviour of those clients doesn't apply. The only existing data read is `GET /api/training-plan` (004, unchanged), which reads the person's plan CSV from disk, for the default paces.

### Domain model & logic
New package `domain/planbuilder/` (pure, no Ktor, no I/O):

```kotlin
enum class SessionType { EASY, LONG, SUBT, RACE, BIKE, SWIM, GYM }
enum class Slot { AM, PM }
data class DraftSession(val type: SessionType, val km: Double?, val minutes: Double?,
    val wuCdMinutes: Double?, val reps: Double?, val repMinutes: Double?)
data class DraftDay(val note: String?, val am: DraftSession?, val pm: DraftSession?)   // note: trimmed, "" → null
data class DraftWeek(val days: List<DraftDay>)                                         // 7, Monday first
data class DraftPace(val label: String, val isRange: Boolean, val target: String, val min: String, val max: String)
data class PlanDraft(val raceDate: LocalDate?, val paces: List<DraftPace>, val weeks: List<DraftWeek>)

data class PlanIssue(val week: Int?, val day: DayOfWeek?, val slot: Slot?, val pace: String?, val message: String)
data class DayPreview(val distance: Kilometres, val amKm: Kilometres?, val pmKm: Kilometres?)
data class WeekPreview(val distance: Kilometres, val easyPercent: Double, val subtPercent: Double, val days: List<DayPreview>)
data class PlanPreview(val startDate: LocalDate?, val weeks: List<WeekPreview>, val issues: List<PlanIssue>,
    val csv: String?, val fileName: String?)
```
- `PlanBuilder.preview(draft): PlanPreview` resolves the paces (AC6.3), computes each slot (issues, km, minutes, text: R6, R7, AC10.4), the days and weeks (R8), the plan issues (AC6.4) and the start date (AC2.1). Only when there are no issues does it call the writer.
- `PlanBuilder.startDate(raceDate, weekCount): LocalDate` (AC2.1).
- `PlanCsvWriter.write(paces, weeks): String`: pure text from already-computed values (AC10.1–AC10.5). Named constants: `COLUMNS = 16`, `PRIMARY_COL_OFFSET = 2`, `COLS_PER_DAY = 2`, `RACE_WEEK_LABEL = "RACE WEEK"`.
- Reused, unchanged: `PlanHeaderParser.parsePaceSeconds` (`internal`, same module) for `m:ss` / `h:mm:ss`, `formatPlainNumber`, `roundTwoDecimals`, `Kilometres`, `SecondsPerKm`, `roundHalfUpToInt`.
- Limits are named constants in `PlanBuilder`: `MAX_SESSION_KM = 300.0`, `MAX_SESSION_MINUTES = 720`, `MAX_WU_CD_MINUTES = 180`, `MAX_REPS = 50`, `MAX_REP_MINUTES = 60`, `MIN_PACE_SECONDS = 120`, `MAX_PACE_SECONDS = 900`.
- If detekt's size rules require it, split `PlanBuilder` (e.g. `PlanDraftChecks.kt` for the issue rules).

Units and rounding:
- Paces are seconds per km. km is `minutes × 60 / pace`, summed per session, then rounded half-up to 2 decimals (`BigDecimal`). Day and week totals are sums of the rounded values.
- Percents are rounded half-up to 2 decimals, and `easy = 100 − subT`. Minutes are whole numbers.
- Dates are `LocalDate` only. The race date comes from `<input type="date">` as plain `YYYY-MM-DD`, so neither the browser nor the server time zone (or DST) can shift it. `start_date_local` doesn't apply, because no activities are read.

### Persistence
None. No table, column, file or cache. The draft lives only in the page's signals, and the CSV exists only in the response and the downloaded file.

### Backend API

#### `POST /api/plan-builder/preview`
- Mounted at the root of `routing` in `Application.kt` (`planBuilderRoutes()` next to `healthRoutes()`), not per person (AC12.4). There's no other auth (home network, as every route since 021). `X-XSRF-TOKEN` must match the `XSRF-TOKEN` cookie (`hasValidXsrfToken()`).
- Route order: XSRF → `receiveText()` → size check → `Json.decodeFromString<PlanPreviewRequest>` and `toDomain()` inside `runCatching` (null → 400) → `PlanBuilder.preview` → `respond(toDto())`.
- Request body (exact; `days` always has 7 entries, 2 shown here):
```json
{
  "raceDate": "2027-04-25",
  "paces": [
    { "label": "Easy", "isRange": false, "target": "6:00", "min": "", "max": "" },
    { "label": "HM", "isRange": true, "target": "4:15", "min": "4:10", "max": "4:20" }
  ],
  "weeks": [
    {
      "days": [
        { "note": "", "am": null, "pm": null },
        {
          "note": "hilly route",
          "am": { "type": "subt", "km": null, "minutes": null, "wuCdMinutes": 25, "reps": 3, "repMinutes": 10 },
          "pm": null
        }
      ]
    }
  ]
}
```
  Field types:
  - `raceDate`: `""` or `YYYY-MM-DD`.
  - `paces[]`: `label` string (1–20 chars), `isRange` boolean, and `target`, `min`, `max` strings (`""` = blank; `min`/`max` are ignored when `isRange` is false).
  - `weeks[]`: 1–30, in order (week 1 first, race week last), each with `days[]` (exactly 7, Monday first).
  - `note`: string, at most 60 characters.
  - `am` and `pm`: a session object or `null` (Rest).
  - Session: `type` ∈ `"easy" | "long" | "subt" | "race" | "bike" | "swim" | "gym"`. `km` is a number or `null`, in km. `minutes`, `wuCdMinutes`, `reps` and `repMinutes` are numbers or `null`, with minutes in minutes. Every key is required.
- Response 200 (exact; E1 shown with week 1 and 2 of its days):
```json
{
  "startDate": "2027-04-12",
  "weeks": [
    {
      "distanceKm": 54.56,
      "easyPercent": 90.48,
      "subtPercent": 9.52,
      "days": [
        { "distanceKm": 0.0, "amKm": null, "pmKm": null },
        { "distanceKm": 11.23, "amKm": 11.23, "pmKm": null }
      ]
    }
  ],
  "issues": [],
  "csv": "EASY PACE;HM PACE (min-max);\n0:06:00;0:04:10;0:04:20\n;0:04:15;\n…",
  "fileName": "training-plan-2027-04-25.csv"
}
```
  With issues (e.g. no race date, a reversed HM range, a double-filled Easy slot):
```json
{
  "startDate": null,
  "weeks": [ … ],
  "issues": [
    { "week": null, "day": null, "slot": null, "pace": null, "message": "Enter the race date." },
    { "week": null, "day": null, "slot": null, "pace": "HM", "message": "Put the faster pace first." },
    { "week": 3, "day": "TUESDAY", "slot": "am", "pace": null, "message": "Enter km or minutes, not both." }
  ],
  "csv": null,
  "fileName": null
}
```
  Field types:
  - `startDate`: `YYYY-MM-DD` or `null`.
  - `distanceKm`, `amKm`, `pmKm`: km, 2 decimals. `amKm` and `pmKm` are `null` for an empty slot or a slot that can't be computed.
  - `easyPercent`, `subtPercent`: percent, 2 decimals.
  - `issues[]`: `week` (1-based) / `day` (`MONDAY`…`SUNDAY`) / `slot` (`"am" | "pm"`) are all set for a slot issue, otherwise all `null`. `pace` is the row label for a pace issue, otherwise `null`. `message` is fixed English text.
  - `csv` is the full file text (string) or `null`. `fileName` is `training-plan-<raceDate>.csv` or `null`.
- Errors (`{"error","message"}`):

| Status | `error` | `message` |
|---|---|---|
| 403 | `xsrf_invalid` | existing |
| 400 | `invalid_plan_draft` | `The plan could not be read.` (new `ErrorResponse.INVALID_PLAN_DRAFT`) |
| 500 | `internal_error` | existing `StatusPages` |

DTOs go in `api/PlanBuilderDtos.kt` (`@Serializable`, camelCase, nullable fields without defaults so every key is required). Mappers go in `api/PlanBuilderMappers.kt` (`PlanPreviewRequest.toDomain(): PlanDraft?` does the AC12.3 checks, and `PlanPreview.toDto()`). The route goes in `api/PlanBuilderRoutes.kt` (`fun Route.planBuilderRoutes()`).

### Frontend (Angular)
- **Route:** `app.routes.ts` adds `{ path: 'plan-builder', loadComponent: () => import('./features/plan-builder/plan-builder-shell').then((m) => m.PlanBuilderShell) }` before `**`.
- **Nav:** `shared/nav-menu/nav-menu.html` adds a fourth `<a routerLink="/plan-builder" routerLinkActive="active" ariaCurrentWhenActive="page" (click)="close()">Plan builder</a>`. The doc comment in `nav-menu.ts` is updated.
- **`core/api/plan-builder.models.ts`:**
  - Request types: `SessionType`, `DraftSession`, `DraftDay`, `DraftWeek`, `DraftPace`, `PlanPreviewRequest`.
  - Response types: `PlanSlot = 'am' | 'pm'`, `PlanIssue`, `DayPreview`, `WeekPreview`, `PlanPreviewResponse`.
  - Every type matches the JSON above field for field, with `| null` where nullable. `DayOfWeek` is imported from `training-plan.models.ts`.
  - `isPlanPreviewResponse(body: unknown)` is a light check: `weeks` and `issues` are arrays, and `csv` is a string or null.
- **`core/api/plan-builder.service.ts`:** `preview(request: PlanPreviewRequest): Observable<PlanPreviewResponse>`.
- **`features/plan-builder/plan-draft.ts`** (pure, unit-tested; state shaping and formatting only, no unit conversion):
  - `DEFAULT_WEEKS = 16`, `MAX_WEEKS = 30`
  - `emptyWeek()`, `resizeWeeks(weeks, count)` (AC3.3), `removedHaveEntries(weeks, count)` (AC3.4), `copyPreviousWeek(weeks, index)` (AC4.2), `weekHasEntries(week)`
  - `initialPaces(targetPaces: TargetPace[] | null): DraftPace[]` (AC9.1–AC9.3, using `formatPace`)
  - `weekHeading(index, count)` (`Week i` / `Race week`), `issueLocation(issue, count)` (AC6.6)
  - `startDateVariable(person)` (`TRAINING_PLAN_START_DATE` / `MARINA_TRAINING_PLAN_START_DATE`)
- **Components** (standalone, `OnPush`, `inject()`, control-flow blocks):
  - `plan-builder-shell.ts` (`app-plan-builder-shell`): the `@for` person key, as `RecoveryShell`.
  - `plan-builder-page.ts|.html|.scss` (`app-plan-builder-page`, container):
    - On init, calls `TrainingPlanService.getTrainingPlan()` and uses `isTrainingPlanResponse` from `calendar-like-build/plan-view.ts` (reused as is).
    - Signals: `pacesState` (`loading | ready`), `raceDate`, `weeks`, `paces`, `request = computed(...)`, and `preview` (`{ kind: 'pending' } | { kind: 'error' } | { kind: 'ready'; for: PlanPreviewRequest; data: PlanPreviewResponse }`), plus `lastData` for the numbers on screen.
    - The preview pipeline is `toObservable(request)` merged with a retry `Subject` → `debounceTime(PREVIEW_DEBOUNCE_MS)` → `switchMap(service.preview … catchError)` → `takeUntilDestroyed()`.
    - `download()` builds the Blob and anchor as in AC11.2.
    - Confirms use `window.confirm`.
  - `pace-table/pace-table.ts` (presentational): inputs `paces`, `issues`. Output `pacesChange: DraftPace[]`.
  - `week-card/week-card.ts|.html|.scss` (presentational): inputs `week: DraftWeek`, `index`, `count`, `preview: WeekPreview | null`, `issues: PlanIssue[]`. Outputs `weekChange: DraftWeek` and `copyPrevious: void`. It renders the 7 day rows.
  - `session-slot/session-slot.ts|.html` (presentational): inputs `session: DraftSession | null`, `km: number | null`, `issues: string[]`, `name` (for example `Week 3 Tuesday AM`). Output `sessionChange: DraftSession | null`. Empty number inputs (`valueAsNumber` NaN) become `null`.
- **Formatting:** existing `formatTwoDecimals`, `formatPace` and `formatShortDate` only. No km, pace or percent is computed in the frontend.
- **States:**

| View | Loading | Empty | Error | Normal |
|---|---|---|---|---|
| Page | Spinner + `Loading your current paces…` (`role="status"`), no form | n/a (form always shows after loading) | Paces unavailable: form + notice (AC9.3), not a page error | Race, Paces, weeks, Download |
| Race card | not rendered | `Enter the race date to see the start date.` | `Enter 1 to 30 weeks.` under the input | `Week 1 starts Mon 4 Jan.` + `.env` line |
| Pace table | not rendered | Blank Easy and HM rows | Issues under rows | Prefilled, editable rows + hint |
| Week cards | not rendered | All slots Rest, `0.00 km` | Issues under slots, `aria-invalid` | Slot km, day km, week totals line |
| Download card | `Updating…` | Lists `Enter the race date.` | `Couldn't work out the plan.` + Retry | Enabled `Download plan CSV` |

- **Chart:** none.

### Files expected to change
Backend (new):
- `backend/src/main/kotlin/app/stravadashboard/domain/planbuilder/PlanDraft.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/planbuilder/PlanBuilder.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/planbuilder/PlanCsvWriter.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/PlanBuilderDtos.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/PlanBuilderMappers.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/PlanBuilderRoutes.kt`
- `backend/src/test/kotlin/app/stravadashboard/domain/planbuilder/PlanBuilderTest.kt`
- `backend/src/test/kotlin/app/stravadashboard/domain/planbuilder/PlanCsvWriterTest.kt` (includes the round trips)
- `backend/src/test/kotlin/app/stravadashboard/api/PlanBuilderRoutesTest.kt`

Backend (edited):
- `backend/src/main/kotlin/app/stravadashboard/api/ErrorResponse.kt` (`INVALID_PLAN_DRAFT`)
- `backend/src/main/kotlin/app/stravadashboard/Application.kt` (mount `planBuilderRoutes()`)

Frontend (new):
- `frontend/src/app/core/api/plan-builder.models.ts`, `plan-builder.service.ts`, `plan-builder.service.spec.ts`
- `frontend/src/app/features/plan-builder/plan-builder-shell.ts`, `plan-builder-shell.spec.ts`
- `frontend/src/app/features/plan-builder/plan-builder-page.ts`, `.html`, `.scss`, `plan-builder-page.spec.ts`
- `frontend/src/app/features/plan-builder/plan-draft.ts`, `plan-draft.spec.ts`
- `frontend/src/app/features/plan-builder/pace-table/pace-table.ts`
- `frontend/src/app/features/plan-builder/week-card/week-card.ts`, `.html`, `.scss`
- `frontend/src/app/features/plan-builder/session-slot/session-slot.ts`, `.html`
- `frontend/src/app/testing/plan-builder-fixtures.ts` (E1 as request and response, invented values)

Frontend (edited):
- `frontend/src/app/app.routes.ts`, `frontend/src/app/app.spec.ts`
- `frontend/src/app/shared/nav-menu/nav-menu.html`, `nav-menu.ts` (comment), `nav-menu.spec.ts`
- `frontend/src/app/features/calendar-like-build/plan-view.spec.ts` (one new test, AC10.10)

## Edge cases
| Case | Expected behaviour |
|---|---|
| No activities in range / manual activity (no GPS) / activity without HR | Not applicable: no activity, GPS or HR data is read |
| Time zones / DST | Dates are `LocalDate` text end to end. The start date is plain date arithmetic, and neither the browser nor the server zone is involved |
| Unit conversion | Minutes × 60 / (s/km) → km, rounded half-up to 2 decimals per session. Paces are typed `m:ss` and parsed by the backend. Shown as `8.33 km` |
| No current plan (404), unreadable (503), invalid (422), network error, Marina not configured | Blank Easy and HM rows + notice. The builder still works |
| Current plan has no paces (`[]`, Marina's style) | Blank Easy and HM rows, no notice |
| Current plan has no HM row (e.g. Easy, 15K, 30K) | Blank HM range row appended |
| Plan written entirely in km | The Easy pace is still needed: it turns km into EASY minutes (AC7.3), so the calendar shows minutes and split |
| Day with only Bike/Swim/Gym | 0 km. Its minutes go in the EASY row, so the calendar shows the session, not Rest (AC10.6) |
| Easy given in km on the same day as a minutes session | Both add minutes (the km session's from AC7.3) and km |
| Race on Saturday (Ironman) | Race cell on Saturday. Sunday stays editable. The calendar counts down to Saturday (AC10.7) |
| Tune-up race in an earlier week | Allowed, written `RACE 10K`, and the calendar shows a race badge |
| Race on the wrong day, missing, after the race date, or sharing a day | Plan or slot issue, download blocked (AC6.2, AC6.4) |
| 1 week / 30 weeks | Only `RACE WEEK` / `WEEK 1`…`WEEK 29` + `RACE WEEK` |
| Typing a new week count | Applied on `change` only. Removing weeks with entries asks first |
| Copy onto a week with entries | Asks first |
| HM range with no target | Middle of the range (may be x.5 s, not rounded before converting) |
| Pace typed as `5.40`, `540` or `0:00` | Pace issue, no division by zero |
| Note with `;`, `"`, accents | Quoted, UTF-8, round-trips exactly |
| Fast typing / slow network | Debounced, older requests cancelled. Download only for the current draft |
| Backend down | Error + Retry. Entries kept, download blocked |
| Page reload, leaving the page, person flip | Draft lost (no drafts, by intent). A flip starts fresh with the new person's paces |

## Privacy
- **Data fields & sensitivity:**
  - Pace settings: personal, derived from HR/threshold settings, but not health data themselves.
  - The person's training plan: sessions, notes, race date.
  - No GPS, no HR values, no Garmin key, no tokens.
- **Storage & retention:**
  - Server: nothing stored or cached. The draft is processed in memory per request.
  - Browser: in-memory signals only. Nothing in `localStorage` or `sessionStorage`.
  - The downloaded CSV is on the user's device until they copy it to the Pi. It holds personal data, like the existing plan files (git-ignored `/*.csv`, `/backend/*.csv`).
- **Scopes:** none (no Strava, no new Garmin use).
- **Applicable privacy-check items:**
  - 1 ✅ No secrets. Fixtures use invented paces and plans, and no real person's settings.
  - 2 ✅ No key or token is involved or sent to the browser.
  - 3, 4 n/a.
  - 5 ✅ No scopes.
  - 6 ✅ Nothing persisted.
  - 7 ✅ No GPS.
  - 8 ✅ No new log line. The body (paces, notes, CSV) is never logged. `CallLogging` logs the method and path only. No `console` output.
  - 9 ✅ No client logging change.
  - 10 ✅ Fixed 400 text. Decoding errors are caught in the route, so there's no stack trace.
  - 11 ⚠ Existing: no login since 021, home network only. The new endpoint reads and writes no stored data.
  - 12 n/a No session cookie.
  - 13 ✅ Notes and labels are rendered by interpolation and input values only. No `[innerHTML]`.
  - 14 ✅ POST with double-submit XSRF (`hasValidXsrfToken`). It changes no state.
  - 15 ✅ The response has only what the page needs. Same origin, no CORS.
  - 16 ✅ No third party, no CDN. The download is a local Blob.
  - 17 n/a No Strava data.
  - 18 n/a Nothing stored by this feature.
  - 19 n/a.
  - 20 ✅ The downloaded CSV counts as personal data (see above).
  - 21 ✅ Invented fixtures only.

## Test plan
| AC | Test type | Test name |
|---|---|---|
| AC1.1, AC1.2 | frontend component (`NavMenu`) | `027 R1 - menu lists Plan builder after Compare`, `027 R1 - plan builder link is marked active` (+ updated 023/025 lists) |
| AC1.3 | frontend routing (`app.spec.ts`) | `027 R1 - /plan-builder shows the Plan builder page` |
| AC2.1, AC2.2 | backend unit | `R2 - start date is monday of race week minus weeks`, `R2 - no race date gives no start date` |
| AC2.3, AC2.4 | frontend component (page) | `R2 - shows start date and the env line`, `R2 - week count applies on change and rejects bad values` |
| AC3.1–AC3.4 | frontend unit (`plan-draft`) + component | `R3 - week headings and day rows`, `R3 - resizing keeps the race week`, `R3 - removing weeks with entries asks first` |
| AC4.1–AC4.3 | frontend unit + component | `R4 - copy previous week is a deep copy`, `R4 - copy onto a week with entries asks first` |
| AC5.1–AC5.3 | frontend component (`SessionSlot` via page) | `R5 - inputs follow the session type`, `R5 - rest clears the slot and type change keeps values` |
| AC6.1, AC6.2, AC6.7 | backend unit | `R6 - easy needs km or minutes not both`, `R6 - slot values out of range are issues`, `R6 - race must be alone on its day`, `R6 - fields a type does not use are ignored` |
| AC6.3 | backend unit | `R6 - pace rows must be valid`, `R6 - easy and hm paces needed only when used` |
| AC6.4, AC6.5 | backend unit | `R6 - race must be on the race date and not after it`, `R6 - issues ordered and csv only without issues` |
| AC6.6 | frontend component | `R6 - issues show at their slot, pace and in the download card` |
| AC7.1–AC7.4 | backend unit | `R7 - minutes convert at the easy pace`, `R7 - subt km uses hm target or middle of range`, `R7 - km sessions used as written`, `R7 - race km and cross training zero` |
| AC7.5 | frontend component | `R7 - slot shows its km` |
| AC8.1–AC8.4 | backend unit | `R8 - day minutes include cross training`, `R8 - day and week km`, `R8 - week split from running minutes`, `R8 - slots with issues count zero` |
| AC8.5 | frontend component | `R8 - week totals line hides a zero split` |
| AC9.1–AC9.3 | frontend unit (`initialPaces`) + component | `R9 - paces prefilled from the current plan`, `R9 - missing easy and hm rows added blank`, `R9 - unavailable plan gives blank rows and a notice` |
| AC9.4, AC9.5 | frontend component + backend unit | `R9 - pace edit sends a preview`, `R9 - other paces only go to the header` |
| AC10.1–AC10.5, AC10.8 | backend unit (`PlanCsvWriter` / `PlanBuilder`) | `R10 - example draft gives the exact csv`, `R10 - pace header layout`, `R10 - no paces starts with week 1`, `R10 - day text and two-a-days`, `R10 - quotes cells with semicolons or quotes`, `R10 - week labels for 1 and 30 weeks` |
| AC10.6, AC10.7, AC10.9 | backend unit (round trip through the real parser) | `R10 - written plan loads in the calendar`, `R10 - saturday race is race day`, `R10 - notes round trip` |
| AC10.10 | frontend unit (`plan-view.spec.ts`) | `027 R10 - builder two-a-day texts split into halves` |
| AC11.1–AC11.3 | frontend component | `R11 - download enabled only for a current clean preview`, `R11 - download saves the csv as given` |
| AC12.1 | backend route | `R12 - preview returns the exact shape` |
| AC12.2 | backend route | `R12 - missing xsrf header gives 403` |
| AC12.3 | backend route | `R12 - malformed drafts give 400` (one case per bullet) |
| AC12.4 | backend route | `R12 - same answer for either person and for unconfigured marina` |
| AC12.5 | backend route | `R12 - preview stores and logs nothing` (no outbound engine calls, log appender sees no body text) |
| AC12.6 | frontend service | `R12 - preview posts the draft` |
| AC12.7 | frontend component (fake timers) | `R12 - first preview after paces settle`, `R12 - edits debounce into one request`, `R12 - newer request cancels older` |
| AC13.1–AC13.3 | frontend component (shell + page) | `R13 - paces come from the selected person`, `R13 - flip starts a fresh builder`, `R13 - env line names marina's variable` |
| AC14.1–AC14.5, AC14.7 | frontend component | `R14 - loading paces`, `R14 - sections in order`, `R14 - updating keeps numbers and disables download`, `R14 - preview error shows retry`, `R14 - fresh draft is all rest` |
| AC14.6 | manual at 375 px and 1280 px + style review | `R14 - layout and tokens` |
| AC15.1–AC15.3 | diff review + existing suites | — |

## Out of scope
- Replacing or overwriting the live plan on the server. The user copies the file and updates `.env` (intent non-goal).
- Editing or importing an existing plan (non-goal).
- Changing how the calendar reads or shows plans (non-goal; R15).
- Suggesting or generating workouts, periodization or taper (non-goal).
- Counting bike, swim or gym as running km (non-goal).
- Saving drafts between visits (non-goal), including warnings before leaving the page.
- The old sheet's extra header items (`5K RACE TIME`, `SECONDS EQUIVALENT`, `NOTES`), adding, removing or renaming pace rows, distance reps (e.g. `6x1000m`), and fractional rep minutes.

## Suggested follow-ups
- Warn before leaving the page or flipping the person when the draft has entries (`beforeunload`).
- Show each week's dates in the grid (week 1 starts on the start date).
- Distance reps and `2'30"`-style rep times for SubT.
- Add, remove or rename pace rows.
- Also show the plan path variable (`TRAINING_PLAN_CSV` / `MARINA_TRAINING_PLAN_CSV`) next to the start-date line.
- Let race-day form (011) tell cross-training minutes apart from running minutes.

## Risks & decisions to confirm
- **Bike, swim and gym minutes go in the EASY minutes row (please confirm).** The 004 parser shows a day with 0 km and 0 minutes as `Rest`, and this feature can't change the calendar. So a gym-only day needs its minutes there to show up. They count as 0 km, and they are left out of easy %/subT %. Side effect: race-day form (011) counts them as easy running load.
- **km sessions get minutes at the Easy pace (confirmed by the user).** So the calendar's split and race-day form (011) see them. The km stay as entered.
- **SubT is entered only as WU/CD + reps,** with no km option. The km-or-minutes choice (S4) applies to Easy and Long. Race takes km only, and Bike, Swim and Gym take minutes only. "Save" in S4: there is no save step (drafts are a non-goal). An invalid session is flagged at its slot and blocks the download.
- **The week-1 side moves (please confirm).** Changing the week count adds or removes weeks at the start, so the race week and the weeks before it keep their content. Removing weeks that have entries asks first.
- **Day text format (please confirm):**
  - An AM-only day is written as a single session (full tile), not as an AM half.
  - A PM-only day is written `AM | PM <text>`, so it shows in the PM half with an empty AM half.
  - Long is written exactly like Easy (`100' easy`). The `(long run)` note appears only if typed.
  - The new header holds only the pace rows: no `5K RACE TIME`, `SECONDS EQUIVALENT` or `NOTES`, and titles are upper case (`EASY PACE`).
- **Race rules (please confirm):** the race week must have a Race on the race date's weekday, none after it, and a Race must be the only session of its day. Races in earlier weeks are allowed.
- **The backend does the calculation (design decision).** The page sends the draft on each change (300 ms debounce), so km and issues show after a short delay, and the page needs the backend running. This keeps conversion and validation out of Angular (code standards A5/A6/B2), and it lets the CSV be tested against the real parser that reads it (S9).
- **Starts at 16 weeks.** Marina's builds have been 18, so she would change it.
- **Other current paces (e.g. 15K, 30K)** are carried into the new header and stay editable, but they are never used for conversion.
- **Whole minutes only** for every minutes input, including reps.
- **Draft lost on reload or person flip,** as the intent's "no drafts" non-goal implies. A flip is easy to do by mistake mid-plan (see follow-ups).
