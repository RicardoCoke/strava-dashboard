# Spec: Gym tab

**Feature ID:** 036 · **Status:** Approved · **Intent:** [intent.md](./intent.md) · **Date:** 2026-12-17

## Summary
Each person can have a folder of CSV files exported from their Google Sheet, one file per tab. The folder path comes from `.env`: `GYM_WORKOUTS_DIR` for Ricardo and `MARINA_GYM_WORKOUTS_DIR` for Marina. A new read-only endpoint, `GET /api/gym`, reads the folder on every call and returns ready-to-show workouts:
- the title and subtitle of each workout
- its blocks and exercises
- the muscle group of each exercise, worked out from its name
- working sets per block and per muscle group

The "At home" file is added as a final block to every workout.

A new "Gym" page (`/gym`, in the side menu) shows the "C - Compact sheet" layout:
- a workout picker, shown only when there is more than one workout
- the title and subtitle
- a "Sets per muscle" card with a stacked bar, a legend and the total
- one table of exercises grouped by block

Nothing on the page can be ticked or edited.

## Requirements
| ID | Requirement | Priority |
|---|---|---|
| R1 | Config: optional per-person folder paths `GYM_WORKOUTS_DIR` and `MARINA_GYM_WORKOUTS_DIR`. The app starts without them, and the paths are never logged or printed | Must |
| R2 | A file source reads every `*.csv` in the person's folder on each call. It decodes UTF-8 (with or without a BOM) and falls back to Windows-1252. The limit is 1 MB per file. Any failure becomes a result value, and the logs carry no path or content | Must |
| R3 | A parser reads one exported tab: a title row (title and subtitle), a header row found by column names, and one exercise per row. Dashes and blanks become null. A broken file gives a reason without cell values | Must |
| R4 | Working sets: the whole number before the first `×` (or `x`) of the "Sets × reps" cell. "3 × 8/leg" counts as 3 sets. A prescription without that number counts 0 sets | Must |
| R5 | The muscle group comes from the exercise name: Plyo, Calf, Legs or Core by keyword, otherwise Other. Rows in a Warm-up block are warm-up rows: they are never counted and they have no muscle group | Must |
| R6 | Workouts are put together in file-name order, with blocks in file order. The At home file is added as one final block to every workout and counts in its totals. Each block gets its group label and set count, and each workout its per-group sets and total | Must |
| R7 | `GET /api/gym` returns the exact JSON contract below for the person in `X-Person`. It reads the person's folder only: no SQLite, no Garmin, nothing written | Must |
| R8 | A "Gym" tab at `/gym`, linked from the side menu. It has the usual page header (menu button, "Gym", person switch, weekly-summary bell) and follows the person switch | Must |
| R9 | The page opens on the first workout and shows its title and subtitle. A workout picker appears only when there are two or more workouts. The choice isn't stored | Must |
| R10 | The "Sets per muscle" card shows one stacked bar, a legend (dot, group, count), the total and the footnote "Warm-up not counted · a per-leg set counts once" | Must |
| R11 | One read-only table lists every exercise grouped by block. Each block header shows its group and set count. Each row shows a group dot, the name with the cue under it, sets × reps with the load under it, and the rest | Must |
| R12 | The page has loading, empty, error and normal states | Must |
| R13 | The page works on a phone first: no sideways scrolling at 360 px, and it reads well on desktop. Group colours come from existing tokens | Must |

## Acceptance criteria

**Conventions.** "The sample" is `docs/features/036-gym-tab/sample-workout-a.csv`, the user's real export of Workout A: a title row, a header row and 11 exercise rows, comma-separated, in UTF-8. Group keys in JSON are `legs`, `calf`, `plyo`, `core`, `other` and `warmup`. The group order is always Legs, Calf, Plyo, Core, Other.

### R1: Config
- **AC1.1** Given `GYM_WORKOUTS_DIR` is unset or blank, when the app starts, then it starts normally and `AppConfig.ricardo.gymWorkoutsDir` is null. Given `GYM_WORKOUTS_DIR= /home/pi/gym ` (with spaces), then the value is `/home/pi/gym`.
- **AC1.2** Given `MARINA_DB_PATH` and `MARINA_GYM_WORKOUTS_DIR=/home/pi/gym-marina` are set, then `config.marina.gymWorkoutsDir` is that path. Unset or blank gives null. Setting it doesn't require `MARINA_TRAINING_PLAN_START_DATE`.
- **AC1.3** `AppConfig.toString()` contains `gym=<set>` or `gym=<unset>`, and never the path.
- **AC1.4** `.env.example` lists `GYM_WORKOUTS_DIR=` and `MARINA_GYM_WORKOUTS_DIR=` with no values. A one-line comment says each is an optional folder of CSV files exported from the gym sheet. (Review check.)

### R2: File source (`persistence/GymWorkoutFileSource`)
- **AC2.1** Given the folder path is null, when `read()` runs, then it returns `GymFiles.NotConfigured` without touching the file system.
- **AC2.2** Given a folder holding `Leg workouts for running - Workout B.csv`, `Leg workouts for running - Workout A.CSV`, `notes.txt`, `.hidden.csv` and a subfolder named `old.csv`, then `read()` returns `Content` with exactly the two workout files (name and text). The extension check ignores case. Non-CSV files, names starting with `.` and folders are ignored.
- **AC2.3** Given an empty folder, or one with no CSV files, then `read()` returns `Content(emptyList())`.
- **AC2.4** Given a file that starts with a UTF-8 BOM, then its text has no BOM. Given a file that isn't valid UTF-8 and holds byte `0xD7`, then its text contains `×` (Windows-1252). The decoding is the plan source's decoding, moved to a shared function. `TrainingPlanFileSourceTest` passes unchanged.
- **AC2.5** Given a CSV file larger than 1,048,576 bytes (`MAX_PLAN_FILE_BYTES`), then `read()` returns `TooLarge(<file name>)`.
- **AC2.6** Given the path doesn't exist, is a file rather than a folder, or a listing or file read fails, then `read()` returns `Unreadable`. Exactly one WARN line is logged: `Gym workout files could not be read: <ExceptionClass>`. It has no path, no file name, no content and no stack trace.
- **AC2.7** Given a file is added or changed after a first `read()`, when `read()` runs again, then the new content is returned. Nothing is cached and no restart is needed.

### R3: Parsing one tab (`domain/gym/GymCsvParser`)
- **AC3.1** Given the rows of the sample (parsed with `SemicolonCsv.parse(text, separator = ',')`), when `GymCsvParser.parse("Workout A.csv", rows)` runs, then it returns `Valid` with these values:
  - title `Workout A`
  - subtitle `Heavy + vertical · ~45 min`
  - 11 exercises in file order, with the blocks Warm-up ×3, Plyos ×3, Strength ×3 and Calves ×2
  - the quoted cell `"Easy, open up range of motion"` kept as one cue
- **AC3.2** Title and subtitle come from the first non-blank cell of the first non-blank row above the header row. That cell is split at its first whitespace + dash (`—`, `–` or `-`) + whitespace:
  - `Workout B - Light + horizontal` gives `Workout B` / `Light + horizontal`
  - `At home` gives `At home` / null
  - `Warm-up drills` isn't split, because the dash has no spaces around it

  Given there is no row above the header, the title is the file name without `.csv` and the subtitle is null.
- **AC3.3** The header row is the first row that has the cells "Block", "Exercise" and "Sets × reps". Cells are matched after lowercasing, changing `×` to `x` and removing whitespace, so "sets x reps" and "Sets×reps" also match. Columns are found by name, so a sheet with its columns in another order parses the same. "Rest", "Load" and "Notes" are optional. A missing optional column gives null in every row.
- **AC3.4** Cells are trimmed. A blank cell, or a cell that is only `-`, `–` or `—`, becomes null for prescription, rest, load and cue. In the sample:
  - row "Leg swings + walking lunges" has rest null and load null
  - row "Back squat (or goblet)" has load null (blank)
  - any other text is kept exactly as written: "Walk back", "Bodyweight", "90% 1RM", "RPE 7–8"
- **AC3.5** Rows with a blank Exercise cell are skipped, including blank lines and the empty cells of the title row. A blank Block cell takes the block of the exercise row above it, which handles merged cells in the sheet. Given the first exercise row has a blank Block, then the parser returns `Invalid("<file name>: row <n> has no Block")`, where n is the 1-based row number.
- **AC3.6** Given no header row is found, then the result is `Invalid("<file name>: no header row with Block, Exercise and Sets × reps")`. This also covers a semicolon-separated file. Given a header but no exercise rows, then the result is `Invalid("<file name>: no exercises")`. No reason ever contains a cell value.
- **AC3.7** `SemicolonCsv.parse(text, separator: Char = ';')` splits on the given separator. With `','`, the input `a,"b, c",d` gives `["a", "b, c", "d"]`. The existing semicolon callers and `SemicolonCsvTest` don't change.

### R4: Working sets (`domain/gym/WorkingSets.count`)
- **AC4.1** Given a prescription that starts with a whole number followed by `×`, `x` or `X` (spaces allowed), then that number is the set count:
  - `3 × 5` → 3
  - `3 × 8/leg` → 3 (a per-leg set counts once)
  - `2 × 8/leg` → 2
  - `5 × 4 reps × 4 s hold` → 5
  - `2 × 20 m` → 2
  - `3x12` → 3
  - `3 X 12` → 3
- **AC4.2** Given `10/leg each`, `AMRAP` or null, then the count is null and the row adds 0 sets to every total.

### R5: Muscle groups (`domain/gym/MuscleGroups.classify`)
- **AC5.1** The exercise name is matched without regard to case. A keyword must start a word (`\b` before it). The first group that matches wins, checked in this order:
  1. **Plyo:** `pogo`, `hop`, `jump`, `bound`, `plyo`
  2. **Calf:** `calf`, `calves`, `soleus`, `heel raise`
  3. **Legs:** `squat`, `lunge`, `leg press`, `deadlift`, `rdl`, `step-up`, `step up`, `hip thrust`, `glute`, `bridge`, `hamstring`, `nordic`, `leg curl`, `leg extension`
  4. **Core:** `plank`, `core`, `dead bug`, `bird dog`, `pallof`, `crunch`, `sit-up` (added 2026-12-17: the real At home tab is all planks)

  When nothing matches, the group is **Other**.
- **AC5.2** These names classify as follows:
  - Pogo hops, Box jump and Single-leg hop in place → Plyo
  - Back squat (or goblet), Romanian deadlift and Bulgarian split squat → Legs
  - Standing calf iso (knee straight) and Seated calf raise (soleus) → Calf
  - Jump squat → Plyo
  - Single-leg calf raise → Calf
  - Glute bridge → Legs
  - Hurdle walkover → Other ("rdl" inside a word doesn't match)
  - Front plank, Side plank, Copenhagen plank and Pallof press → Core
  - Tibialis raises → Other (a shin exercise with no group of its own)
- **AC5.3** A row is a warm-up row when its own Block cell, lowercased with only its letters kept, starts with `warmup` ("Warm-up", "Warm up", "WARMUP drills"). A warm-up row has the group key `warmup` and the label "Warm-up", whatever its name says, and its sets never count.

### R6: Putting workouts together (`domain/gym/GymWorkouts`, `GymService`)
- **AC6.1** A file is the **At home** file when its name without `.csv`, lowercased with only its letters kept, ends with `athome`. Examples: `Leg workouts for running - At home.csv`, `At home.csv` and `at-home.csv`. Every other CSV is a workout. Workouts are ordered by file name (case-insensitive), so "… Workout A" comes before "… Workout B".
- **AC6.2** A workout's blocks follow file order. Consecutive rows with the same Block form one block, and a Block name that comes back later starts a new block. When an At home file exists, one final block named `At home` follows. It holds all the At home exercises in file order. The At home file's title row and Block column create no blocks, but each of its rows still uses its own Block cell for the warm-up rule (AC5.3).
- **AC6.3** Per block:
  - `sets` = the sum of the set counts of its non-warm-up rows, or null when every row is a warm-up row
  - `groupLabel` = the labels of the distinct groups of its non-warm-up rows, in group order, joined by ` + ` (for example "Legs + Calf"); null when every row is a warm-up row
- **AC6.4** Per workout:
  - `muscles` holds one entry per group with more than 0 sets, in group order. Each entry's sets are summed over all blocks, the At home block included.
  - `totalSets` is the sum of `muscles`.
- **AC6.5** Given only the sample, then Workout A has `muscles` Legs 9, Calf 8 and Plyo 8, and `totalSets` 25. Its blocks are:
  - Warm-up: `groupLabel` null, `sets` null
  - Plyos: "Plyo", 8
  - Strength: "Legs", 9
  - Calves: "Calf", 8
- **AC6.6** Given the sample, an invented Workout B file and an invented At home file with "Single-leg calf raise" `3 × 15/leg` and "Glute bridge" `2 × 12`, then both workouts end with the same block: `At home`, `groupLabel` "Legs + Calf", `sets` 5. Workout A then has Legs 11, Calf 11, Plyo 8 and `totalSets` 30.
- **AC6.7** Given only an At home file and no workout file, then the result is `Ready(emptyList())`. Given two At home files, then the result is `Invalid("More than one At home file.")`.
- **AC6.8** `GymService.get()` maps the source result as follows:
  - `NotConfigured` gives `Ready(emptyList())`
  - `Unreadable` gives `Unavailable`
  - `TooLarge(name)` gives `Invalid("<name> is larger than 1 MB.")`
  - any file that fails to parse gives `Invalid` with the reason of the first failing file in name order

  Each `Invalid` logs one WARN line, `Gym workout file is invalid: <reason>`, with no cell values.

### R7: `GET /api/gym`
- **AC7.1** Given the person's folder holds the sample, when `GET /api/gym` is called, then it answers 200 with exactly the JSON in the contract below: those field names, types and values.
- **AC7.2** Given no folder is configured, or the folder has no workout file, then it answers 200 `{"workouts":[]}`.
- **AC7.3** Given the folder is unreadable, then it answers 503 `{"error":"gym_unavailable","message":"The gym workout files could not be read."}`.
- **AC7.4** Given an invalid or too-large file, then it answers 422 `{"error":"gym_invalid","message":"<reason>"}`, with the reason from AC3.5, AC3.6, AC6.7 or AC6.8.
- **AC7.5** Given `X-Person: marina`, then only Marina's folder is read. Given `ricardo` or no header, only Ricardo's. This is tested with a different workout title in each folder. Given Marina isn't configured, it answers the existing 404 `person_not_configured`.
- **AC7.6** The call makes no Garmin or Open-Meteo request (the fake engines get zero requests) and writes nothing.
- **AC7.7** Only `GET /api/gym` exists. `POST`, `PUT` and `DELETE` on `/api/gym` don't reach a gym handler.

### R8: Gym tab
- **AC8.1** `app.routes.ts` lazy-loads `GymPage` at `gym` (`loadComponent`). Opening or refreshing `/gym` shows the page with `<h1>Gym</h1>`. Production goes through Ktor's existing SPA fallback, with no backend change.
- **AC8.2** The side menu lists "Gym" (`href="/gym"`) as the last link, after "Weight", with `gap: true` and a dumbbell icon (`M6 8v8M18 8v8M3 10v4M21 10v4M6 12h12`). On `/gym` the link has `aria-current="page"` and the class `active`.
- **AC8.3** The header uses the Weight page markup:
  - `.page-header`
  - in `.header-start`: `<app-nav-menu />` and `<h1>Gym</h1>`
  - in `.header-actions`: `<app-person-switch />` and `<app-weekly-summary-bell />`
- **AC8.4** Given the person switch is flipped on `/gym`, then the page is recreated (by `app.html`, no code in the page). `GET /api/gym` is sent with the new `X-Person`, the loading state shows in between, no workout of the other person stays on screen, and the picker is back on the first workout.

### R9: Title and workout picker
- **AC9.1** Given 2 or more workouts, a `role="group"` with `aria-label="Workout"` shows below the header. It has one `<button type="button">` per workout, labelled with its `title`, in response order. It uses the global `.range` styles and wraps onto a second row if needed. On open, only the first button has `aria-pressed="true"`.
- **AC9.2** Given "Workout B" is clicked, then only that button is pressed, and the title, the card and the table show Workout B. No new request is sent. After a reload the page is on the first workout again, and nothing is written to `localStorage`, `sessionStorage` or the URL.
- **AC9.3** Given exactly 1 workout, then no picker is rendered.
- **AC9.4** The shown workout's title is rendered as `<h2 class="workout-title">Workout A</h2>`, followed by `<p class="subtitle">Heavy + vertical · ~45 min</p>`. Given `subtitle` is null, then there's no `.subtitle` element.

### R10: "Sets per muscle" card
- **AC10.1** Below the title, a `.card` holds `<h2>Sets per muscle</h2>` and the total text "Total 25 sets" ("Total 1 set" for one).
- **AC10.2** A `.sets-bar` (`aria-hidden="true"`, because the legend carries the same numbers as text) holds one segment per `muscles` entry, in order. Each segment has `[attr.data-group]` set to the group key and `[style.flex-grow]` set to its sets (the CSS bar pattern of the calendar zone bar).
- **AC10.3** A `<ul class="legend">` holds one `<li>` per `muscles` entry: a dot (`data-group`, `aria-hidden`), the label and the count. For the sample the items read "Legs 9", "Calf 8" and "Plyo 8".
- **AC10.4** Under the legend, a muted `.note` reads exactly: "Warm-up not counted · a per-leg set counts once".
- **AC10.5** Given `muscles` is empty (`totalSets` 0), then the bar and the legend aren't rendered. The card shows "Total 0 sets" and the footnote.

### R11: The sheet
- **AC11.1** A `.card` holds one `<table class="sheet">`. Its `<thead>` has the columns "Exercise", "Sets × reps" and "Rest", then there's one `<tbody>` per block, in order. The sample renders 4 `<tbody>` and 11 exercise rows.
- **AC11.2** Each `<tbody>` starts with a block header row: `<th colspan="3" scope="rowgroup">` with the block name and a summary.
  - The summary is `<groupLabel> · <n> sets`, for example "Plyo · 8 sets", "Legs · 9 sets", "Calf · 8 sets" or "Legs + Calf · 5 sets". One set reads "1 set".
  - When `sets` is null, the summary is "not counted" (the Warm-up block).
- **AC11.3** Each exercise row has three cells:
  1. A dot with `[attr.data-group]` set to the exercise group and `aria-hidden="true"`, then a `.visually-hidden` group label, then the name. The cue is on a second muted line (`.cue`) when it isn't null.
  2. The prescription exactly as written. The load is on a second muted line (`.load`) when it isn't null.
  3. The rest, or nothing when it is null.

  Example: the row "Single-leg hop in place" shows dot `plyo`, cue "Quiet landings, knee tracking over toes", "2 × 8/leg", load "Bodyweight" and rest "45 s".
- **AC11.4** All text from the files goes through normal interpolation. Given an exercise named `<b>x</b>`, then it shows literally and no `<b>` element is created. There's no `[innerHTML]`.
- **AC11.5** The page is read-only. It has no `input`, `select`, `textarea` or `[contenteditable]`, and the rows have no click handlers. The only buttons are the menu, the person switch, the bell, the picker and Retry.

### R12: Page states
- **AC12.1** Loading: the header stays usable. `<app-ring-spinner>` and "Loading workouts…" show in a `role="status"` region.
- **AC12.2** Empty: given `{"workouts":[]}`, then one `.card.status-card` shows "No gym workouts yet." There's no picker, no title, no card and no table.
- **AC12.3** Error: a `role="alert"` card shows a text and a Retry button that sends `GET /api/gym` again. The text depends on the answer:

  | Answer | Text |
  |---|---|
  | 503 `gym_unavailable` | "Couldn't read the gym workout files." |
  | 422 `gym_invalid` with a message | "A workout file has a problem: <message>" |
  | any other error (404 `person_not_configured` included), or a 200 body that fails `isGymResponse` | "Couldn't load the gym workouts." |
- **AC12.4** Normal: the picker (when there are 2 or more workouts), the title and subtitle, the "Sets per muscle" card and the sheet, in that order.
- **AC12.5** On open, the page sends exactly one request of its own: `GET /api/gym`. It doesn't provide or start a `SyncStore`, because nothing here comes from Garmin.

### R13: Layout and look
- **AC13.1** At 360 px wide there's no horizontal scroll. The table is `width: 100%` with `table-layout: fixed`. The Sets × reps column is about 6.5rem and the Rest column about 4rem, and the Exercise column takes the rest. Long names and cues wrap (`overflow-wrap: anywhere`). The rows are compact: small vertical padding, and muted second lines in a smaller font. (Manual check at 360 px.)
- **AC13.2** On desktop the content has a `max-width` of about 48rem, so the sheet doesn't stretch across a wide screen. (Manual check at 1280 px.)
- **AC13.3** The group colours use existing tokens only, through `[data-group]` selectors shared by the bar, the legend dots and the row dots:

  | Group | Colour |
  |---|---|
  | `legs` | `--color-strain` |
  | `calf` | `--color-caution` |
  | `plyo` | `--color-treadmill` |
  | `core` | `--color-zone-1` |
  | `other` | `--color-secondary` |
  | `warmup` | a hollow dot: transparent fill, 1px `--color-text-muted` border |

  No new tokens or palette entries are added, and no ECharts is used.

## Traceability
| Success criterion / decision (intent) | Covered by |
|---|---|
| S1 "Gym" tab with the usual header | R8 (AC8.1–AC8.3) |
| S2 workout title and subtitle | R3 (AC3.2), R9 (AC9.4) |
| S3 stacked bar, legend, total (Legs 9, Calf 8, Plyo 8, 25) | R4, R5, R6 (AC6.4, AC6.5), R10 (AC10.1–AC10.3) |
| S4 muted footnote | R10 (AC10.4) |
| S5 one table grouped by block, header with group and set count | R6 (AC6.2, AC6.3), R11 (AC11.1, AC11.2) |
| S6 dot, name + cue, sets × reps + load, rest | R3 (AC3.4), R11 (AC11.3) |
| S7 "3 × 8/leg" counts as 3 sets | R4 (AC4.1) |
| S8 phone without sideways scroll, fine on desktop | R13 (AC13.1, AC13.2) |
| S9 At home at the bottom of Workout A and B | R6 (AC6.1, AC6.2, AC6.6) |
| Constraint: Style C compact sheet, phone-first | R11, R13 |
| Constraint: warm-up sets not counted | R5 (AC5.3), R6 (AC6.3), R10 (AC10.4) |
| Decision: CSV files per person on the Pi, supplied like the plan CSV | R1, R2, R7 (AC7.5) |
| Decision: Plyo is its own group; RDL counts as Legs | R5 (AC5.1, AC5.2) |
| Decision: several workouts, opens on A, picker only when more than one | R6 (AC6.1), R9 |
| Decision: At home sets count in the workout's bar | R6 (AC6.4, AC6.6) |
| Decision: Marina sees her own workouts, empty state if none | R1 (AC1.2), R7 (AC7.2, AC7.5), R12 (AC12.2) |
| Decision: group from the name; behaviour for an unplaceable exercise | R5 (AC5.1, "Other") |
| Decision and non-goal: read-only | R7 (AC7.7), R11 (AC11.5) |

## Design

### Data from Garmin (or Withings, Open-Meteo)
- **Endpoints:** none. This feature makes no Garmin, Withings, Strava or Open-Meteo call and reads no stored activity data.
- **Fields used:** none from any API.
- **Sync & storage:** nothing is synced or stored. The CSV files are read from the person's folder on every `GET /api/gym`.
- **Errors:** a rejected key or a 429 can't happen, because no external call is made. A file-system failure gives 503 `gym_unavailable` (AC7.3). A bad file gives 422 `gym_invalid` (AC7.4).

### Domain model & logic
New package `domain/gym/`. It's pure: no Ktor or Exposed imports.
- `GymModels.kt`:
  - `enum class MuscleGroup(val key: String, val label: String)`: `LEGS("legs", "Legs")`, `CALF("calf", "Calf")`, `PLYO("plyo", "Plyo")`, `CORE("core", "Core")`, `OTHER("other", "Other")`. The declaration order is the display order.
  - `data class GymRow(val block: String, val name: String, val prescription: String?, val load: String?, val rest: String?, val cue: String?)` is one parsed exercise row.
  - `data class GymSheet(val title: String, val subtitle: String?, val rows: List<GymRow>)` is one parsed file.
  - `data class GymExercise(val row: GymRow, val group: MuscleGroup?, val sets: Int?)`, where `group == null` means a warm-up row.
  - `data class GymBlock(val name: String, val groupLabel: String?, val sets: Int?, val exercises: List<GymExercise>)`
  - `data class GymWorkout(val title: String, val subtitle: String?, val muscles: List<Pair<MuscleGroup, Int>>, val totalSets: Int, val blocks: List<GymBlock>)`
  - `sealed interface GymParseResult { Valid(sheet); Invalid(reason) }`
  - `sealed interface GymResult { Unavailable; Invalid(reason); Ready(workouts) }`
- `GymCsvParser.parse(fileName: String, rows: List<List<String>>): GymParseResult` covers AC3.1–AC3.6.
- `WorkingSets.count(prescription: String?): Int?` is the regex `^\s*(\d+)\s*[×xX]` (AC4).
- `MuscleGroups.classify(name: String): MuscleGroup` uses three `Regex`es with `IGNORE_CASE`, checked in order, and `isWarmUp(block: String): Boolean` (AC5).
- `GymWorkouts.build(workouts: List<GymSheet>, atHome: GymSheet?): List<GymWorkout>` builds the blocks and totals (AC6.2–AC6.6). `isAtHomeFile(fileName: String): Boolean` implements AC6.1.
- `GymService(source: GymWorkoutSource)` has `suspend fun get(): GymResult`. It sorts the files by lowercased name, splits off the At home file, decodes each with `SemicolonCsv.parse(text, separator = ',')`, parses each, and builds the workouts (AC6.7, AC6.8).
- Port `domain/ports/GymWorkoutSource.kt`:
  - `sealed interface GymFiles { NotConfigured; Unreadable; TooLarge(fileName); Content(files: List<GymFile>) }`
  - `data class GymFile(val name: String, val text: String)`
  - `interface GymWorkoutSource { suspend fun read(): GymFiles }`
- `domain/trainingplan/SemicolonCsv.kt`: `parse` gains `separator: Char = ';'`. The object isn't renamed, so its four callers don't change.
- **Units and time:** none. Rest ("90 s", "2 min"), load ("90% 1RM") and prescriptions are shown exactly as written, with no unit conversion. There are no dates, so no time zones or day bucketing.

### Persistence
- No table or column changes, and nothing in SQLite.
- `persistence/GymWorkoutFileSource(dir: String?) : GymWorkoutSource` (AC2):
  - lists the folder with `Files.list` inside `withContext(Dispatchers.IO)`
  - keeps regular files whose name ends with `.csv` (any case) and doesn't start with `.`
  - checks each file against `MAX_PLAN_FILE_BYTES`, then decodes it
  - turns `IOException` and `InvalidPathException` into `Unreadable`, and logs the class name only
- `persistence/TextFileDecoding.kt` (new) has `internal fun decodeText(bytes: ByteArray): String`. It is `TrainingPlanFileSource.decode` moved out unchanged (strict UTF-8, BOM stripped, Windows-1252 fallback). `TrainingPlanFileSource` calls it.

### Backend API
`GET /api/gym`. There's no query string and no request body. `X-Person` picks the person (019).

Response 200, exactly this for a folder holding only the sample (field order as shown):
```json
{
  "workouts": [
    {
      "title": "Workout A",
      "subtitle": "Heavy + vertical · ~45 min",
      "totalSets": 25,
      "muscles": [
        { "group": "legs", "label": "Legs", "sets": 9 },
        { "group": "calf", "label": "Calf", "sets": 8 },
        { "group": "plyo", "label": "Plyo", "sets": 8 }
      ],
      "blocks": [
        {
          "name": "Warm-up",
          "groupLabel": null,
          "sets": null,
          "exercises": [
            { "name": "Leg swings + walking lunges", "group": "warmup", "groupLabel": "Warm-up", "prescription": "10/leg each", "load": null, "rest": null, "cue": "Easy, open up range of motion" },
            { "name": "A-skips", "group": "warmup", "groupLabel": "Warm-up", "prescription": "2 × 20 m", "load": null, "rest": "Walk back", "cue": "Light and quick" },
            { "name": "Easy pogos", "group": "warmup", "groupLabel": "Warm-up", "prescription": "2 × 20 s", "load": null, "rest": "30 s", "cue": "Primer for the plyos" }
          ]
        },
        {
          "name": "Plyos",
          "groupLabel": "Plyo",
          "sets": 8,
          "exercises": [
            { "name": "Pogo hops", "group": "plyo", "groupLabel": "Plyo", "prescription": "3 × 20 s", "load": "Bodyweight", "rest": "45 s", "cue": "Stiff ankles, minimal ground contact" },
            { "name": "Box jump", "group": "plyo", "groupLabel": "Plyo", "prescription": "3 × 4", "load": "Bodyweight", "rest": "60 s", "cue": "Step down, reset before each rep" },
            { "name": "Single-leg hop in place", "group": "plyo", "groupLabel": "Plyo", "prescription": "2 × 8/leg", "load": "Bodyweight", "rest": "45 s", "cue": "Quiet landings, knee tracking over toes" }
          ]
        },
        {
          "name": "Strength",
          "groupLabel": "Legs",
          "sets": 9,
          "exercises": [
            { "name": "Back squat (or goblet)", "group": "legs", "groupLabel": "Legs", "prescription": "3 × 5", "load": null, "rest": "2 min", "cue": "RPE 7–8" },
            { "name": "Romanian deadlift", "group": "legs", "groupLabel": "Legs", "prescription": "3 × 6", "load": null, "rest": "2 min", "cue": "Hips back, neutral spine" },
            { "name": "Bulgarian split squat", "group": "legs", "groupLabel": "Legs", "prescription": "3 × 8/leg", "load": null, "rest": "90 s", "cue": "Dumbbells in hands" }
          ]
        },
        {
          "name": "Calves",
          "groupLabel": "Calf",
          "sets": 8,
          "exercises": [
            { "name": "Standing calf iso (knee straight)", "group": "calf", "groupLabel": "Calf", "prescription": "5 × 4 reps × 4 s hold", "load": "90% 1RM", "rest": "90 s", "cue": "Smith or calf machine. Rise to mid-range (heel ~2 cm up), hold 4 s, lower, repeat" },
            { "name": "Seated calf raise (soleus)", "group": "calf", "groupLabel": "Calf", "prescription": "3 × 12", "load": null, "rest": "60 s", "cue": "Full range: 2 s up, 1 s pause at the top, 2 s down" }
          ]
        }
      ]
    }
  ]
}
```
Types:
- `workouts`: an array, in file-name order, possibly empty. It never contains the At home file as a workout of its own.
- `title`: a string, never empty. `subtitle`: a string or null.
- `totalSets`: an integer ≥ 0, equal to the sum of `muscles[].sets`.
- `muscles[]`: `group` is `"legs" | "calf" | "plyo" | "other"`, `label` is `"Legs" | "Calf" | "Plyo" | "Other"`, and `sets` is an integer > 0. Groups come in that order, and groups with 0 sets are left out.
- `blocks[]`: `name` is a string. `groupLabel` is a string or null, and `sets` an integer ≥ 0 or null. Both are null exactly when every row in the block is a warm-up row. When an At home file exists, the last block is `"At home"`.
- `exercises[]`:
  - `name`: a string
  - `group`: one of the four keys above, or `"warmup"`
  - `groupLabel`: the matching label, or `"Warm-up"`
  - `prescription`, `load`, `rest`, `cue`: the text as written, or null (AC3.4)

Errors (`{"error","message"}`):
- 422 `gym_invalid`: the message is the parser or service reason (new `ErrorResponse.gymInvalid(reason)`). It names a file and a row number, never a cell value.
- 503 `gym_unavailable`: "The gym workout files could not be read." (new `ErrorResponse.GYM_UNAVAILABLE`)
- 404 `person_not_configured` (existing)
- 500 `internal_error` (existing StatusPages)

Files:
- `api/GymDtos.kt`: `GymResponse`, `GymWorkoutDto`, `GymMuscleDto`, `GymBlockDto`, `GymExerciseDto`.
- `api/GymMappers.kt`: `List<GymWorkout>.toDto()`. A warm-up exercise (`group == null`) maps to `"warmup"` / `"Warm-up"`.
- `api/GymRoutes.kt`: `fun Route.gymRoutes(service: GymService)` with `get("/api/gym")`, which maps `GymResult` to 200, 422 or 503.
- `PersonStack.kt`: `gymRoutes(GymService(GymWorkoutFileSource(settings.gymWorkoutsDir)))`. The test seam is a temporary folder through config, so `module()` gets no new parameter.
- `config/PersonSettings.kt`: `val gymWorkoutsDir: String? = null` (last parameter). `marinaSettings` reads `MARINA_GYM_WORKOUTS_DIR`.
- `config/AppConfig.kt`: `val gymWorkoutsDir: String? = null`, read from `GYM_WORKOUTS_DIR` (trimmed, blank gives null). It is passed by name into `ricardo`, and `toString` adds `gym=<set|unset>`.

### Frontend (Angular)
- **Route:** `app.routes.ts` adds `{ path: 'gym', loadComponent: () => import('./features/gym/gym-page').then((m) => m.GymPage) }` before `**`.
- **Menu:** `shared/nav-menu/nav-menu.ts` adds `{ path: '/gym', label: 'Gym', gap: true, icon: 'M6 8v8M18 8v8M3 10v4M21 10v4M6 12h12' }` as the last entry, and the doc comment names 036.
- **`features/gym/gym-page.ts|.html|.scss`** (new, OnPush, standalone):
  - imports `NavMenu`, `PersonSwitch`, `WeeklySummaryBell` and `RingSpinner`, and provides no `SyncStore`
  - `state = signal<GymState>({ kind: 'loading' })`, where `GymState = { kind: 'loading' } | { kind: 'error'; text?: string } | { kind: 'loaded'; data: GymResponse }`
  - `selected = signal(0)`, and `workout = computed(() => loaded ? data.workouts[selected()] ?? null : null)`
  - `loadGym = sectionLoader<GymState>(state, { fetch: () => service.getGym(), loaded: (b) => isGymResponse(b) ? { kind: 'loaded', data: b } : null, failed: gymStateFromError })`, called in `ngOnInit` and by Retry
  - the picker, the card and the table are inline in the page template, as on the Weight page; there are no child components
- **`features/gym/gym.view.ts`** (new, pure):
  - `gymStateFromError(error: unknown): GymState` returns the texts of AC12.3, following `plan-view.ts`
  - `setsText(n: number): string` gives "1 set" or "n sets"
  - `blockSummary(block: GymBlock): string` gives "Plyo · 8 sets" or "not counted"

  The template uses `'Total ' + setsText(total)` via a `computed`, or a `view` field.
- **Service and TS interfaces:** `core/api/gym.models.ts` (new) mirrors the JSON above:
  ```ts
  // The JSON contract of GET /api/gym (feature 036). Mirrors backend api/GymDtos.kt.
  export type MuscleGroupKey = 'legs' | 'calf' | 'plyo' | 'core' | 'other';
  export type ExerciseGroupKey = MuscleGroupKey | 'warmup';
  export interface GymMuscle { group: MuscleGroupKey; label: string; sets: number; }
  export interface GymExercise {
    name: string;
    group: ExerciseGroupKey;
    groupLabel: string;
    prescription: string | null;
    load: string | null;
    rest: string | null;
    cue: string | null;
  }
  export interface GymBlock { name: string; groupLabel: string | null; sets: number | null; exercises: GymExercise[]; }
  export interface GymWorkout {
    title: string;
    subtitle: string | null;
    totalSets: number;
    muscles: GymMuscle[];
    blocks: GymBlock[];
  }
  export interface GymResponse { workouts: GymWorkout[]; }
  /** Light check: workouts is an array; each has a string title, a number totalSets and arrays muscles and blocks. */
  export function isGymResponse(value: unknown): value is GymResponse;
  ```
  `core/api/gym.service.ts` (new, `providedIn: 'root'`): `getGym(): Observable<unknown>` sends `GET /api/gym`.
- **States:**
  - Loading: spinner and "Loading workouts…" (AC12.1).
  - Empty: "No gym workouts yet." (AC12.2).
  - Error: one of three texts, with Retry (AC12.3).
  - Normal: picker when there are 2 or more workouts, then the title and subtitle, the "Sets per muscle" card and the sheet (AC12.4).
- **Chart:** no ECharts. The stacked bar is a CSS flex bar, as the calendar's `.zone-bar` is: segment widths come from `flex-grow`, there are no axes, and the legend carries the numbers (AC10.2, AC10.3).

### Files expected to change
**Backend (new)**
- `backend/src/main/kotlin/app/stravadashboard/domain/ports/GymWorkoutSource.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/gym/GymModels.kt`, `GymCsvParser.kt`, `WorkingSets.kt`, `MuscleGroups.kt`, `GymWorkouts.kt`, `GymService.kt`
- `backend/src/main/kotlin/app/stravadashboard/persistence/GymWorkoutFileSource.kt`, `TextFileDecoding.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/GymDtos.kt`, `GymMappers.kt`, `GymRoutes.kt`
- Tests:
  - `backend/src/test/kotlin/app/stravadashboard/domain/gym/GymCsvParserTest.kt`, `WorkingSetsTest.kt`, `MuscleGroupsTest.kt`, `GymWorkoutsTest.kt`, `GymServiceTest.kt`
  - `backend/src/test/kotlin/app/stravadashboard/persistence/GymWorkoutFileSourceTest.kt`
  - `backend/src/test/kotlin/app/stravadashboard/api/GymRoutesTest.kt`
- Fixtures:
  - `backend/src/test/resources/gym/workout-a.csv`: a copy of the sample (see Risks)
  - `workout-b.csv` and `at-home.csv`: invented

**Backend (edited)**
- `backend/src/main/kotlin/app/stravadashboard/config/AppConfig.kt`, `config/PersonSettings.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/trainingplan/SemicolonCsv.kt` (+ `separator` param)
- `backend/src/main/kotlin/app/stravadashboard/persistence/TrainingPlanFileSource.kt` (uses `decodeText`)
- `backend/src/main/kotlin/app/stravadashboard/api/ErrorResponse.kt` (+ `GYM_UNAVAILABLE`, `gymInvalid`)
- `backend/src/main/kotlin/app/stravadashboard/PersonStack.kt` (+ `gymRoutes`)
- Tests:
  - `backend/src/test/kotlin/app/stravadashboard/AppConfigTest.kt` and `config/MarinaSettingsTest.kt` (+ the env vars)
  - `domain/trainingplan/SemicolonCsvTest.kt` (+ comma case)
  - `api/PersonIsolationTest.kt` (+ `/api/gym` in the route list, + a per-person gym test)

**Repo root:** `.env.example` (+ 2 keys). It already has uncommitted edits on this branch, so merge the new keys in rather than overwrite.

**Frontend (new)**
- `frontend/src/app/core/api/gym.models.ts`, `gym.service.ts`
- `frontend/src/app/features/gym/gym-page.ts`, `gym-page.html`, `gym-page.scss`, `gym-page.spec.ts`
- `frontend/src/app/features/gym/gym.view.ts`, `gym.view.spec.ts`
- `frontend/src/app/testing/gym-fixtures.ts`

**Frontend (edited)**
- `frontend/src/app/app.routes.ts`, `frontend/src/app/app.spec.ts` (+ `/gym` route test)
- `frontend/src/app/shared/nav-menu/nav-menu.ts`, `nav-menu.spec.ts` (seventh link, routes list, active test)

## Edge cases
| Case | Expected behaviour |
|---|---|
| No activities in range | Not relevant: no activity data is read. The matching case here, no workouts (folder unset, empty or only an At home file), gives 200 `{"workouts":[]}` and "No gym workouts yet." |
| Manual activity (no GPS) | Not relevant: no GPS or activity data |
| Activity without heart rate | Not relevant: no HR data |
| Week spans DST change / time zones | Not relevant: there are no dates. Nothing is bucketed by day |
| Unit conversion (metres → km, m/s → pace) | None. Rest, load and prescriptions are shown as written ("90 s", "2 min", "90% 1RM", "2 × 20 m") |
| Per-leg prescription "3 × 8/leg" | 3 sets (AC4.1) |
| Prescription without a leading "N ×" outside the warm-up ("AMRAP", "10/leg each") | Shown as written. It counts 0 sets, but the row's group still appears in the block's `groupLabel` (see Risks) |
| Exercise name matches no keyword | Group "Other", with a slate dot. Its sets count and show as "Other N" in the bar and legend, so the gap is visible |
| Warm-up block | Hollow dots, summary "not counted", and never in the bar or the total |
| Warm-up rows inside the At home file | Shown in the At home block with hollow dots and not counted (AC5.3, AC6.2) |
| Only an At home file | Empty state: there's no workout to add it to (AC6.7) |
| Two At home files | 422 "More than one At home file." |
| One bad file among good ones | 422 for the whole page, naming the file (AC6.8). The other workouts aren't shown until it's fixed (see Risks) |
| File saved with semicolons (Excel, Dutch locale) | No header row is found, so 422 "<file>: no header row with Block, Exercise and Sets × reps" |
| Merged Block cells in the sheet (blank Block below) | The row takes the block above it (AC3.5) |
| Column order changed in the sheet | Parses the same: columns are found by header name (AC3.3) |
| Rest, Load or Notes column deleted | Those values are null and the cells stay empty |
| File with a BOM, or saved as Windows-1252 | Decoded correctly (AC2.4) |
| Non-CSV, hidden or `._` files and subfolders in the folder | Ignored (AC2.2) |
| Folder path wrong or not readable | 503, then "Couldn't read the gym workout files." with Retry |
| File bigger than 1 MB | 422 "<file> is larger than 1 MB." |
| Files changed on the Pi while the app runs | Picked up by the next page load (AC2.7). There's no live reload |
| Same title in two files | Two picker buttons with the same label, told apart by position |
| Three or more workouts | The picker wraps onto a second row (AC9.1) |
| Very long name or cue | Wraps inside its cell. No sideways scroll at 360 px (AC13.1) |
| HTML-like text in a cell | Shown literally (AC11.4) |
| Marina not configured, switch on Marina | 404 `person_not_configured`, then "Couldn't load the gym workouts." with Retry |
| Marina configured without a gym folder | Empty state (AC7.2) |
| Person flip on `/gym` | The page is recreated and the picker resets to the first workout (AC8.4) |

## Privacy
- **Data fields & sensitivity:** workout titles, block names, exercise names, sets × reps, loads, rests, cues and file names. This is a personal training plan. There are no health metrics (no HR, HRV or weight), no location and no credentials. The intent rates it as not sensitive.
- **Storage & retention:** the app stores nothing. The CSV files live in each person's folder on the Pi, outside git. Their paths come from `.env`, and they're read on each request with no cache. The browser keeps the parsed JSON in memory only (page signals, dropped with the page). Nothing goes to `localStorage`, `sessionStorage` or the URL.
- **Applicable privacy-check items:**
  - 1 ✅ No secrets. `.env.example` lists the two keys with no values. The real files stay on the Pi. The one real file used as a fixture is the sample, which holds no personal identifiers (see Risks).
  - 2 n/a: no API keys are involved, and the Garmin key handling is unchanged.
  - 3 n/a: no tokens.
  - 4 n/a: no OAuth.
  - 5 ✅ No external calls at all.
  - 6 ✅ Nothing is persisted. Only the fields the page shows are parsed.
  - 7 n/a: no GPS.
  - 8 ✅ Logs carry exception class names and parse reasons only. A reason names a file and a row, never a path or a cell value (AC2.6, AC6.8). There's no `console` output.
  - 9 n/a: no HTTP client is used.
  - 10 ✅ The errors are fixed texts or parser reasons. No stack traces, and no paths.
  - 11 ⚠ Existing: there's no login, and the app runs on the home network only. This feature adds one read endpoint.
  - 12 ✅ Each person's routes are built with their own folder in `PersonStack`. `PersonIsolationTest` covers `/api/gym` (AC7.5).
  - 13 ✅ Names and cues are user-written and rendered with interpolation only. There's no `[innerHTML]` and no ECharts formatter (AC11.4).
  - 14 n/a: GET only (AC7.7).
  - 15 ✅ The response has only the fields the page shows. Same origin.
  - 16 ✅ No new dependency, font or CDN.
  - 17 n/a.
  - 18 n/a: the app stores nothing about gym workouts. As with the plan CSV, the files are the user's own and are removed by deleting the folder.
  - 19 n/a: nothing is stored.
  - 20 n/a.
  - 21 ✅ The frontend fixtures and the Workout B and At home backend fixtures are invented. Workout A uses the user's sample (see Risks).

## Test plan
| AC | Test type | Test name |
|---|---|---|
| AC1.1, AC1.3 | backend unit (`AppConfigTest`) | `036 R1 - gym folder optional, trimmed, redacted in toString` |
| AC1.2 | backend unit (`MarinaSettingsTest`) | `036 R1 - marina gym folder needs no plan start date` |
| AC1.4 | review check | `.env.example` keys |
| AC2.1, AC2.3 | backend persistence (`GymWorkoutFileSourceTest`, temp folder) | `R2 - no folder is not configured`, `R2 - empty folder gives no files` |
| AC2.2 | backend persistence | `R2 - reads csv files only, any case, skips hidden files and folders` |
| AC2.4 | backend persistence | `R2 - strips BOM and falls back to windows-1252` |
| AC2.5 | backend persistence | `R2 - file over 1 MB is too large` |
| AC2.6 | backend persistence (log capture) | `R2 - unreadable folder logs class only` |
| AC2.7 | backend persistence | `R2 - folder is re-read on every call` |
| AC3.1 | backend unit (`GymCsvParserTest`, sample fixture) | `R3 - parses the Workout A export` |
| AC3.2 | backend unit | `R3 - title and subtitle split at a spaced dash`, `R3 - no title row uses the file name` |
| AC3.3 | backend unit | `R3 - header found by name in any column order`, `R3 - missing optional columns give null` |
| AC3.4 | backend unit | `R3 - dashes and blanks become null, other text kept` |
| AC3.5 | backend unit | `R3 - blank rows skipped, blank block inherits`, `R3 - first row without block is invalid` |
| AC3.6 | backend unit | `R3 - no header or no exercises is invalid without cell values` |
| AC3.7 | backend unit (`SemicolonCsvTest`) | `036 R3 - comma separator keeps quoted commas` |
| AC4.1, AC4.2 | backend unit (`WorkingSetsTest`) | `R4 - leading number before times sign is the set count`, `R4 - no leading count gives null` |
| AC5.1, AC5.2 | backend unit (`MuscleGroupsTest`) | `R5 - keywords at word start in plyo, calf, legs order`, `R5 - unknown names are other` |
| AC5.3 | backend unit | `R5 - warm-up block names` |
| AC6.1 | backend unit (`GymWorkoutsTest`) | `R6 - at home file recognised by name` |
| AC6.2–AC6.5 | backend unit | `R6 - Workout A totals legs 9 calf 8 plyo 8 total 25`, `R6 - block summaries and warm-up not counted`, `R6 - repeated block name starts a new block` |
| AC6.6 | backend unit | `R6 - at home appended to every workout and counted` |
| AC6.7, AC6.8 | backend unit (`GymServiceTest`, fake source) | `R6 - only at home gives no workouts`, `R6 - two at home files invalid`, `R6 - source results map to gym results`, `R6 - invalid log has no cell values` |
| AC7.1–AC7.4 | backend route (`GymRoutesTest`, temp folder via config) | `R7 - sample gives exact JSON`, `R7 - unset or empty folder gives empty list`, `R7 - unreadable gives 503`, `R7 - invalid gives 422 with reason` |
| AC7.5 | backend route (`PersonIsolationTest`) | `036 R7 - gym follows X-Person` (+ `/api/gym` in the not-configured route list) |
| AC7.6, AC7.7 | backend route | `R7 - no external calls`, `R7 - only GET exists` |
| AC8.1 | frontend (`app.spec.ts`) | `036 R8 - /gym shows the Gym page` |
| AC8.2 | frontend component (`nav-menu.spec.ts`) | `036 R8 - menu lists Gym last` (+ the active-link test covers `/gym`) |
| AC8.3 | frontend component (`gym-page.spec.ts`) | `R8 - header has menu, title, switch and bell` |
| AC8.4 | frontend component (`app.spec.ts` or page spec with `PersonStore`) | `R8 - flip reloads gym for the new person` |
| AC9.1–AC9.3 | frontend component | `R9 - picker only with two or more workouts`, `R9 - picking Workout B shows it without a request` |
| AC9.4 | frontend component | `R9 - title and optional subtitle` |
| AC10.1–AC10.5 | frontend component + `gym.view.spec.ts` | `R10 - bar segments, legend and total`, `R10 - footnote text`, `R10 - no working sets hides bar and legend`, `R10 - sets text singular and plural` |
| AC11.1–AC11.3 | frontend component + view unit | `R11 - one tbody per block with summary`, `R11 - row shows dot, cue, load and rest`, `R11 - block summary text` |
| AC11.4 | frontend component | `R11 - file text is not rendered as HTML` |
| AC11.5 | frontend component | `R11 - page has no inputs` |
| AC12.1–AC12.4 | frontend component + view unit | `R12 - shows loading`, `R12 - empty list shows no workouts`, `R12 - error texts for 503, 422 and others with retry`, `R12 - renders picker, title, card and sheet` |
| AC12.5 | frontend component | `R12 - only GET /api/gym is requested` |
| AC13.1, AC13.2 | manual at 360 px and 1280 px + SCSS review | `R13 - no sideways scroll on phone, capped width on desktop` |
| AC13.3 | SCSS review + component (`data-group` attributes) | `R13 - group colours from existing tokens` |

## Out of scope
- Ticking off sets, logging weights or reps, any history (intent non-goals; read-only decided).
- Editing workouts in the app.
- Automatic sync from Google Sheets; uploading CSVs through the app.
- Muscle groups beyond Legs, Calf, Plyo, Core and Other (for example Hamstrings or Shin). Core was added on 2026-12-17, once the real At home tab turned out to be all planks.
- Showing At home as a workout of its own.
- Remembering the picked workout across reloads or person switches.
- Semicolon-separated CSV files.

## Suggested follow-ups
- Done 2026-12-17: the real Workout B and At home names were checked against the keyword list. Core was added for the planks. Only Tibialis raises (2 sets in Workout B) lands in "Other".
- Fall back to the block name ("Plyos", "Calves") when an exercise name matches no keyword.
- Mark rows whose prescription couldn't be counted, so a silent 0 is visible.
- Keep the phone screen awake on the Gym page (Screen Wake Lock API).
- Skip a broken file and show the rest, with a notice, instead of failing the whole page.

## Risks & decisions to confirm
- **One folder per person (decision, please confirm).** The intent says "CSV files per person, supplied the same way as the training plan CSV". This spec uses one folder path per person rather than one env var per file. You drop the exported tabs in the folder and a new workout needs no `.env` change. Workouts are ordered by file name, and Google's default export names ("Leg workouts for running - Workout A.csv") sort A before B. The Pi's `.env` needs `GYM_WORKOUTS_DIR` (and Marina's key if she gets workouts), and the CSVs need copying there.
- **At home is recognised by its file name (decision, please confirm).** The name must end with "At home" (spaces, dashes and case ignored). Google's default export name does. A renamed file, such as "home.csv", would show as a third workout.
- **Keyword list (please confirm).** Plyo: pogo, hop, jump, bound, plyo. Calf: calf, calves, soleus, heel raise. Legs: squat, lunge, leg press, deadlift, rdl, step-up, hip thrust, glute, bridge, hamstring, nordic, leg curl, leg extension. Plyo is checked first, so "jump squat" is Plyo, and Calf before Legs. Workout B and At home are unknown, so some of their exercises may land in "Other".
- **Unplaceable exercises count as "Other" in the bar (decision, please confirm).** The alternative is leaving them out of the bar. Counting them keeps the total honest and shows that the list needs a keyword.
- **Warm-up rows get a hollow grey dot (decision).** They don't get their muscle colour. This matches "Warm-up not counted", and the block header says "not counted".
- **At home is one block (decision).** All its rows go into one "At home" block, as the intent says. The At home tab's own block names aren't shown, but its warm-up rows still don't count.
- **One bad file fails the whole page (decision).** The page shows a 422 error naming the file, like the training plan does. The problem shows up when you deploy rather than hiding a workout. The downside is that a bad export blocks the page until it's fixed.
- **A prescription without "N ×" counts 0 sets silently (risk).** This applies to "AMRAP", or "10/leg each" outside the warm-up. Every working row in Workout A has a leading count.
- **Colours match the Style C mockup (decision).** Legs blue (`--color-strain`), Calf yellow (`--color-caution`), Plyo purple (`--color-treadmill`), Other slate (`--color-secondary`). The accent green stays reserved for selection and "better" states, as elsewhere in the app.
- **Menu position (please confirm):** "Gym" is the last entry, in its own group after "Weight".
- **Real sample as a test fixture (please confirm).** `sample-workout-a.csv` would be copied to `backend/src/test/resources/gym/workout-a.csv`. It holds no names, HR or location, and it's the best proof that the real export parses and gives 9 / 8 / 8 / 25. If you'd rather keep it out of git, the builder uses an invented copy with the same structure and counts. The same choice applies to committing `docs/features/036-gym-tab/sample-workout-a.csv` itself.
- **Comma CSV only (decision).** Google Sheets exports always use commas. A file re-saved from Excel with a Dutch locale would fail with a clear 422.
