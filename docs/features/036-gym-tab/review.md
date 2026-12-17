# Review: 036-gym-tab
**Base:** main → **Head:** 1fdf7ee plus uncommitted working tree. HEAD is the same commit as main, so I reviewed `git diff main` and the untracked files.
**Verdict:** APPROVE

## Checks
- Backend: ktlint pass · detekt pass (0 issues reported) · tests 998 passed, 0 failed. Gradle said every task was up to date; the result XMLs, the gym suites included, were written at 09:22, after the last source change at 09:21.
- Frontend: lint pass (prettier and ng lint) · tests 725 passed, 0 failed (101 files) · build pass (`gym-page` lazy chunk 8.69 kB)

## Spec coverage
| Req | Implemented | Tested | Notes |
|---|---|---|---|
| R1 | ✅ | ✅ | `AppConfigTest`, `MarinaSettingsTest`; `.env.example` keys and comment checked |
| R2 | ✅ | ✅ | An error while walking the folder listing is not caught (see Minor 1) |
| R3 | ✅ | ✅ | Every AC3.x has a test; the sample fixture is identical to `sample-workout-a.csv` |
| R4 | ✅ | ✅ | |
| R5 | ✅ | ✅ | |
| R6 | ✅ | ⚠️ | No test proves the case-insensitive ordering in AC6.1 or the At home warm-up rule in AC6.2 (Minor 3, 4) |
| R7 | ✅ | ✅ | Exact-JSON test, 503, 422, X-Person isolation, no Garmin calls, GET only |
| R8 | ✅ | ✅ | Route, menu order, gap and active link, header markup, person flip |
| R9 | ✅ | ✅ | |
| R10 | ✅ | ✅ | |
| R11 | ✅ | ✅ | |
| R12 | ✅ | ✅ | No `SyncStore` is injected (`SyncStore` is not provided in root) |
| R13 | ⚠️ | manual | Column widths come out wider than the spec says (Minor 2) |

## Findings
### [Minor] An error while reading the folder listing escapes as a 500 and logs the path
- **Where:** `backend/src/main/kotlin/app/stravadashboard/persistence/GymWorkoutFileSource.kt:35`, with the catches at `:26-30`
- **Problem:** `Files.list(folder).use { paths -> paths.filter(::isCsvFile).toList() }` reads the directory lazily. Per the `Files.list` docs, an I/O error after the stream is opened is thrown as `UncheckedIOException`, which is not an `IOException`, so neither catch handles it.
- **Failure scenario:** the folder is on a USB stick or network share that drops out during the listing. Instead of `Unreadable` (503 `gym_unavailable`) the exception reaches StatusPages (`Application.kt:143`). That returns 500 and logs the stack trace at ERROR, and the exception message usually contains the folder path. This breaks AC2.6 ("a listing … fails → Unreadable", one WARN line, no path) and R1 ("paths are never logged"). It is rare on the Pi's local disk.
- **Suggested fix:** add `catch (e: UncheckedIOException) { unreadable(e) }` beside the other two catches.

### [Minor] The sheet's fixed columns are 1.5rem wider than specified, which squeezes the Exercise column on a phone
- **Where:** `frontend/src/app/features/gym/gym-page.scss:119` (cell padding `0.375rem 0.75rem`), `:131-137` (`.sets` 6.5rem, `.rest` 4rem)
- **Problem:** `styles.scss` has no `box-sizing` rule, so the cells are content-box. Each fixed column then becomes its width plus 1.5rem of padding: about 8rem and 5.5rem instead of the "about 6.5rem / about 4rem" in AC13.1.
- **Failure scenario:** at 360 px the table is 326 px wide (1rem host padding from `app.scss:5`, plus the card border). The two fixed columns take about 216 px, which leaves a 110 px Exercise column with only about 70 px for text after its 1.75rem + 0.75rem padding. The spec intended about 158 px. Names like "Standing calf iso (knee straight)" wrap over many lines. There is still no sideways scroll.
- **Suggested fix:** set `box-sizing: border-box` on `.sheet th, .sheet td`, or subtract the padding from the two widths (5rem / 2.5rem). Then check by hand at 360 px.

### [Minor] No test proves the case-insensitive workout order (AC6.1)
- **Where:** `backend/src/test/kotlin/app/stravadashboard/domain/gym/GymServiceTest.kt:46-48`; the code is at `GymService.kt:25`
- **Problem:** the ordering test uses `"b workout.csv"` and `"A workout.csv"`. `'A'` (0x41) sorts before `'b'` (0x62) case-sensitively too, so the test would still pass if `.lowercase()` were removed. The AC6.8 test (`c`, `a`, `b`) is all lowercase.
- **Failure scenario:** someone changes the code to `sortedBy { it.name }`. Then `"a workout.csv"` and `"B workout.csv"` show B first, and no test fails.
- **Suggested fix:** use `"a workout.csv"` and `"B workout.csv"` in that test.

### [Minor] No test for warm-up rows in the At home file (AC6.2, spec edge case)
- **Where:** `backend/src/test/kotlin/app/stravadashboard/domain/gym/GymWorkoutsTest.kt:69-80`; the fixture `backend/src/test/resources/gym/at-home.csv` has no warm-up rows
- **Problem:** the spec says each At home row still uses its own Block cell for the warm-up rule, and the edge-case table lists "Warm-up rows inside the At home file … not counted". The code is correct (`GymWorkouts.kt:15` → `:49` checks `row.block`), but nothing pins it.
- **Failure scenario:** a refactor that classifies At home rows by the block name `"At home"` would count At home warm-up sets in the bar and the totals, and no test would fail.
- **Suggested fix:** in `GymWorkoutsTest`, build an At home `GymSheet` with one `Warm-up` row and one working row, then assert the warm-up exercise has `group == null` and the block's `sets` leaves it out.

### [Nit] `FakeGymSource` has an unused default and an unneeded `var`
- **Where:** `backend/src/test/kotlin/app/stravadashboard/testsupport/GymFixtures.kt:19`
- **Problem:** the only caller (`GymServiceTest.kt:16`) always passes `files`, and nothing reassigns it. The default Workout A content and the `var` are dead.
- **Suggested fix:** `class FakeGymSource(private val files: GymFiles)`.

### [Nit] Warm-up dots are 2 px larger than the coloured dots
- **Where:** `frontend/src/app/features/gym/gym-page.scss:100-103` with `.dot` at `:76-82`
- **Problem:** in content-box sizing the 1px border sits outside the 0.625rem box, so a warm-up dot is 12 px and the others are 10 px. Warm-up row names start 2 px further right.
- **Suggested fix:** add `box-sizing: border-box` to `.dot`.

### [Nit] When several files are too large, which one is reported depends on folder order
- **Where:** `backend/src/main/kotlin/app/stravadashboard/persistence/GymWorkoutFileSource.kt:36`
- **Problem:** `firstOrNull` runs over `Files.list` output, which is in an unspecified order. Parse errors are reported for the first file in name order (AC6.8), so the two rules don't match.
- **Suggested fix:** `csvFiles.sortedBy { it.fileName.toString().lowercase() }` before the size check.

### [Nit] A file that is not part of the feature is in the change set
- **Where:** `.claude/launch.json` (untracked)
- **Problem:** it is a dev launch config for `npm start` and has nothing to do with feature 036. It holds no secrets.
- **Suggested fix:** leave it out of the feature commit, or commit it separately on purpose.

## Privacy checklist
1. ✅ No secrets. `.env.example` adds `GYM_WORKOUTS_DIR=` and `MARINA_GYM_WORKOUTS_DIR=` with no values. The `STRAVA_*` keys removed from it are ignored by config (`AppConfigTest.kt:171`).
2. n/a: no API keys involved
3. n/a
4. n/a
5. ✅ No external calls (`R7 - no external calls`, with the Garmin key configured in `testConfig`)
6. ✅ Nothing is persisted
7. n/a
8. ✅ The file source logs the exception class only, and the service logs reasons with a file name and row number, never a cell value. In the rare case in Minor 1 the folder path can reach the ERROR log. That is a config path, not a key, token, GPS point or HR series.
9. n/a: no HTTP client
10. ✅ Errors are fixed texts or parser reasons
11. ✅ Unchanged (`refuseForeignHosts`); one read endpoint added
12. ✅ The folder is chosen per person in `PersonStack.kt:173`; `036 R7 - gym follows X-Person` and the not-configured route list both cover `/api/gym`
13. ✅ Interpolation only, no `[innerHTML]`, no ECharts; `R11 - file text is not rendered as HTML`
14. ✅ GET only; POST, PUT and DELETE don't reach a handler (`R7 - only GET exists`)
15. ✅ The DTOs carry only the fields the page shows; same origin
16. ✅ No new dependencies, fonts or CDNs
17. n/a
18. n/a: the app stores nothing about gym workouts
19. n/a
20. n/a
21. ✅ The frontend fixtures and the Workout B and At home backend fixtures are invented. `workout-a.csv` is the user's real export, byte-identical to `sample-workout-a.csv`. It has no names, HR, location or IDs, and the spec allows it (Risks: "Real sample as a test fixture").

## Summary
The implementation follows the spec closely. The parser, set counting, muscle groups, workout assembly, the JSON contract (the TS interfaces match the Kotlin DTOs field for field) and all page states are correct, and almost every acceptance criterion has a test that would fail if the behaviour broke. The two things most worth fixing are catching `UncheckedIOException` in `GymWorkoutFileSource`, so a failed folder listing gives 503 and never logs the path, and the content-box column widths that narrow the Exercise column on a phone. I did not do the manual AC13 checks at 360 px and 1280 px; the column-width finding comes from reading the CSS, not from looking at the page in a browser.

---

## Follow-up (step 6)
No Blocker or Major findings, so the reviewer was not re-run. After the fixes all checks pass: backend ktlint, detekt and 999 tests; frontend lint, 725 tests and the build.

- **[Minor] Listing error escapes as a 500:** fixed as suggested. `GymWorkoutFileSource` now also catches `UncheckedIOException` and returns `Unreadable`. No test: a folder that fails halfway through a listing can't be made with a real temp folder, and the project uses no mocking library.
- **[Minor] Fixed columns too wide:** fixed with `box-sizing: border-box` on `.sheet th, .sheet td`. Measured at 360 px: Exercise 158 px, Sets × reps 104 px, Rest 64 px, no sideways scroll.
- **[Minor] Case-insensitive order untested:** fixed. The test now uses `"a workout.csv"` and `"B workout.csv"`.
- **[Minor] At home warm-up untested:** fixed. New test `R6 - at home warm-up rows not counted`.
- **[Nit] `FakeGymSource`:** fixed, now `private val files: GymFiles` with no default.
- **[Nit] Warm-up dots 2 px larger:** fixed with `box-sizing: border-box` on `.dot`. All dots measure 10×10 px.
- **[Nit] Too-large file depends on folder order:** fixed. The folder listing is sorted by lowercased name before the size check.
- **[Nit] `.claude/launch.json`:** not part of this feature, so it stays out of the commit. The same goes for the user's own earlier edits to `.env.example`; only the two gym keys belong to 036.

AC13.1 and AC13.2, manual check on 2026-12-17 against a throwaway backend (scratch database, the three test CSVs, no Garmin key): 360 px and 375 px have no sideways scroll and the rows wrap cleanly. At 1280 px the content stops at 48rem. Workout A plus At home shows Legs 11, Calf 11, Plyo 8, 30 in total. Picking Workout B switches without a request. Flipping to Marina (not configured) shows "Couldn't load the gym workouts." with Retry.

Still open: the real Workout B and At home exports. The tests use invented versions of both.

## After the review (2026-12-17)
The real Workout B and At home tabs arrived (as an .xlsx; its Workout A tab is identical to the sample). Checked against the keyword list:
- At home is three planks (9 sets), which would all have counted as "Other". A **Core** group was added: keywords `plank`, `core`, `dead bug`, `bird dog`, `pallof`, `crunch`, `sit-up`, colour `--color-zone-1`. specs.md R5, AC13.3 and the contract were updated.
- Every Workout B name classifies as expected (now in `MuscleGroupsTest`). Only Tibialis raises (2 sets) is "Other": a shin exercise with no group of its own.
- With the real files: Workout A shows Legs 9, Calf 8, Plyo 8, Core 9 (34). Workout B shows Legs 9, Calf 8, Plyo 10, Core 9, Other 2 (38). Checked in the browser at 375 px against the built backend, with no sideways scroll.

The change is small (one enum value, one keyword list, one colour), so the reviewer was not re-run. Backend 999 tests and frontend 725 tests pass, and lint, detekt and the build pass too.
