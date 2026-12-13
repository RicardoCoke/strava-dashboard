# Review: 031-calendar
**Base:** origin/main (ddb4737) → **Head:** ddb4737 + uncommitted working tree (staged and unstaged)
**Verdict:** APPROVE WITH CHANGES

## Checks
- Backend: ktlint pass · detekt pass (0 issues) · tests 847 passed, 0 failed
- Frontend: lint pass · tests 642 passed, 0 failed · build pass (one budget warning on `build-calendar.scss`, 4.46 kB against a 4 kB budget; that file is not in this diff, so the warning was already there)

## Spec coverage
| Req | Implemented | Tested | Notes |
|---|---|---|---|
| R1 | ✅ | ✅ | nav-menu spec, app route spec, page header spec |
| R2 | ✅ | ⚠️ | AC2.8 isolation is not really tested (see Major). AC2.3 never tests a run whose UTC date differs from its local date |
| R3 | ✅ | ✅ | 12 → 24 → 36, pending state, nothing stored |
| R4 | ✅ | ✅ | |
| R5 | ✅ | ⚠️ | AC5.1 boundary (10 049 / 10 050 m) and the AC5.2/AC5.3 null branches are untested |
| R6 | ✅ | ✅ | |
| R7 | ✅ | ✅ | Load, fitness/fatigue/form and ramp are checked against `/api/training-load`. AC7.5 "previous week had no load" is not checked |
| R8 | ✅ | ✅ | all 9 AC8.1 rows |
| R9 | ✅ | ✅ | |
| R10 | ✅ | ✅ | query params, daily pairing, mismatched lengths, missing `daily`, compass edges, Valencia |
| R11 | ✅ | ✅ | |
| R12 | ⚠️ | ✅ | AC12.3 component test passes. AC12.4: Retry is under 44 px |
| R13 | ✅ | ✅ | shell test checks the cancelled request, the X-Person header and the reset to 12 weeks |
| R14 | ✅ | ✅ | |

## Findings
### [Major] AC2.8 person isolation for `/api/calendar` has no real test
- **Where:** `backend/src/test/kotlin/app/stravadashboard/api/PersonIsolationTest.kt:97`, `backend/src/test/kotlin/app/stravadashboard/api/PersonRoutesTest.kt:75-92`
- **Problem:** The only isolation coverage is the new entry in `routes`. Two tests use that list:
  - `R10 - other cards still load without her goal pace` only checks the status is not 401 or 500.
  - `R18 - header makes no difference for ricardo on any route` only checks Ricardo's side.

  No test puts a run in Marina's DB and checks it shows up only under `X-Person: marina`. The spec's test plan names this test `R2 - calendar follows X-Person`, and it doesn't exist. Also, `/api/calendar` is not in `PersonRoutesTest.perPersonRoutes`, so nothing checks the 404 `person_not_configured` for an unconfigured Marina.
- **Failure scenario:** Say `calendarRoutes` gets wired to a fixed repository, for example registered outside `personStack` or passed Ricardo's `runs`. Then Marina's calendar shows Ricardo's HR, zone and load data, and every current test still passes.
- **Suggested fix:** Add `031 R2 - calendar follows X-Person` to `PersonIsolationTest`: put one run in each DB and assert the run ids per header. Also add `/api/calendar?weeks=12` to `PersonRoutesTest.perPersonRoutes`.

### [Minor] Calendar Retry button is under the 44 px touch target (AC12.4)
- **Where:** `frontend/src/app/features/calendar/calendar-page.html:22`, `frontend/src/app/features/calendar/calendar-page.scss:42-45`
- **Problem:** Only `.load-older` gets `min-height: 2.75rem`. Retry falls back to the global `.retry` (`frontend/src/styles.scss:138`): 0.5rem padding, a 1 px border, and an inherited 16 px font with `line-height: normal`. That works out to about 37–39 px tall.
- **Failure scenario:** In the error state on a phone, Retry is under 44 px, which fails AC12.4 ("The load-older button and Retry are at least 44 × 44 px").
- **Suggested fix:** Add `.retry { min-height: 2.75rem; }` to `calendar-page.scss`, as Recovery already does for `.sick-actions .retry`.

### [Minor] Several AC details are only tested on the normal path
- **Where:** `backend/src/test/kotlin/app/stravadashboard/domain/calendar/CalendarBuilderTest.kt:82,118,133`, `backend/src/main/kotlin/app/stravadashboard/api/CalendarDtos.kt:108,110`, `backend/src/test/kotlin/app/stravadashboard/testsupport/TestData.kt:61`
- **Problem:**
  - The spec's test plan has `R5 - km, moving time, pace and HR per run`, but the test that exists is `R5 - pace per run`, and it only covers pace. Nothing tests the AC5.1 rounding boundary. Nothing tests that `movingTimeSeconds` and `averageHeartRateBpm` become null when the value is 0 or missing, so the `takeIf { it > 0 }` checks at `CalendarDtos.kt:108` and `:110` can be deleted without any test failing.
  - The `run()` helper sets `startUtc = startLocal` at UTC (`TestData.kt:61`), so the AC2.3 case (startUtc 2026-12-06T23:30Z, startLocal 2026-12-07T00:30) never runs. Bucketing by the UTC date would still pass.
  - The empty-store test at `:118` never asserts `rampPercent == null` or `rampWarning == false` (AC7.5, AC2.10).
- **Failure scenario:** A regression that shows `0:00` / `0 bpm` for a run whose detail is still pending, or that buckets runs by UTC date, would go unnoticed.
- **Suggested fix:** Add a route or mapper case with moving time 0 and HR null, a builder case with a different explicit `startUtc` (built directly, not through `run()`), and the two ramp assertions on the empty store.

### [Nit] A quiet reload drops a pending "Load older weeks" click without telling the user
- **Where:** `frontend/src/app/features/calendar/calendar-page.ts:80,92,118`
- **Problem:** Say the user clicks "Load older weeks" (weeks=24) and a background sync finishes before the reply arrives. `switchMap` cancels the 24-week request and replaces it with a quiet `weeks=12` reload, and `apply()` turns the button back on. The user's click is lost with no message. The comment at line 117 says this is intended, and it's rare.
- **Suggested fix:** Optional: while `loadingMore()` is true, have the quiet reload use the pending week count.

### [Nit] `CalendarBuilder.totals` is 37 lines
- **Where:** `backend/src/main/kotlin/app/stravadashboard/domain/calendar/CalendarBuilder.kt:102-138`
- **Problem:** The spec says to keep functions at 30 lines or fewer, and code-standards A2 says the same. The two `rollingAverage` calls alone take 16 wrapped lines.
- **Suggested fix:** Compute `fitness` and `fatigue` as one-line locals first, for example `val fitness = loads?.let { rollingAverage(it, end, FITNESS_DAYS) }`.

## Privacy checklist
1. ✅ No secrets, keys or `.env` in the diff. Fixtures are invented (coordinates 10.5/20.5, names "Run 0", "Tempo", ids 100+).
2. ✅ No tokens or API keys involved. The responses hold only numbers and run names.
3. n/a
4. n/a
5. n/a: no scopes, no Garmin call (route test counts 0 Garmin list calls and 0 weather calls).
6. ✅ Nothing new is stored. The endpoint only reads through `runs.findAll()`.
7. ✅ No GPS is read. Splits are used only for elevation difference and grade-adjusted speed.
8. ✅ No new log lines with data. The Open-Meteo warning is fixed text ("arrays of different lengths").
9. ✅ No `Logging` plugin was added to the Open-Meteo client.
10. ✅ The 400 `invalid_weeks` message is fixed text. StatusPages is unchanged.
11. ⚠ Already the case before this feature: no auth since 021, home network only. This feature adds one read-only GET.
12. n/a
13. ✅ Run names are shown by interpolation only (test checks `<b>x</b>` renders as text). No `innerHTML`, no `bypassSecurityTrust*`. The wind arrow is a numeric style binding.
14. n/a (GET only)
15. ✅ The API DTOs are separate from domain models and hold only fields the UI uses. Same origin.
16. ✅ No new third party. Open-Meteo is called by the backend only. The browser only gets the credit links (`noopener noreferrer`).
17. ✅
18. ❌ Already missing before this feature (019/021): there is no in-app delete. Unchanged.
19. n/a
20. ✅ Unchanged
21. ✅ Invented data only

## Summary
The implementation matches the spec closely. Week load, fitness/fatigue/form and ramp come from the 005 functions, and a route test checks them against `/api/training-load`. The TypeScript interfaces match the Kotlin DTOs field for field, and all checks pass. The most important fix is the missing calendar-specific person-isolation test (AC2.8), since that is what keeps the two people's health data apart. After that, fix the Retry touch-target size and fill the small test gaps.

Note: four frontend files changed while this review was running (`plan-view.ts`, `calendar.view.ts`, `calendar.view.spec.ts`, `shared/weather-icon/weather-icon.ts`; the shared `weatherCell` now serves both calendars). I re-ran the frontend checks on that newer state, and the results above are from it. I did not check AC12.1/AC12.2 (360 px and 1280 px layout) or the summary column width in a real browser. Paths are relative to the worktree root `C:\Users\itsri\strava-dashboard\.claude\worktrees\031-calendar`.

## Fixes after review
- **[Major] AC2.8 isolation:** added `031 R2 - calendar follows X-Person` to `PersonIsolationTest`. It puts run 101 in Ricardo's DB and run 202 in Marina's, then checks that each header shows only its own run. `/api/calendar?weeks=12` is now in `PersonRoutesTest.perPersonRoutes`.
- **[Minor] Retry touch target:** `.retry` gets the same 2.75rem minimum as `.load-older` in `calendar-page.scss`.
- **[Minor] Test gaps:**
  - New `CalendarDtosTest` `031 R5 - km, moving time and HR per run` covers the 10 049 / 10 050 m boundary and the null moving time and HR.
  - The bucketing test now gives run 1 a UTC start on the previous day.
  - The empty-week test now asserts `rampPercent == null` and `rampWarning == false`.
- **[Nit] Lost "load older" click:** a sync that finishes while older weeks are loading now re-sends the pending request instead of a 12-week quiet reload. New test: `R3 - a sync while older weeks load keeps the 24-week request`.
- **[Nit] `totals` length:** fitness and fatigue now come from one local `average(days)`. The function is now under 30 lines.
- Also fixed (from ponytail-review): both calendars now share `weatherCell` in `shared/weather-icon/weather-icon.ts`, instead of each building the icon, label and rain text.
