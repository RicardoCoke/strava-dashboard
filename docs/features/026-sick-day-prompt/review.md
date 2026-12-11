# Review: 026-sick-day-prompt
**Base:** 5f6a7bc → **Head:** 5f6a7bc (+ uncommitted working tree)
**Verdict:** APPROVE WITH CHANGES

## Checks
- Backend: ktlint pass · detekt pass (0 issues) · tests 773 passed, 0 failed. Gradle reported every task UP-TO-DATE, so the counts come from `build/test-results` XML. Those results include the new 026 suites (`SickDaysTest`, `ExposedSickDayRepositoryTest`, the new `RingsRoutesTest` R4 tests, `026 R8` and `026 R2`).
- Frontend: lint pass · tests 518 passed, 0 failed · build pass. The build gives one budget warning on `build-calendar.scss`, which is older and not in this diff.

## Spec coverage
| Req | Implemented | Tested | Notes |
|---|---|---|---|
| R1 | ✅ | ✅ | AC1.1, 1.2, 1.4, 1.5 and 1.6 are tested. The AC1.3 rounding (39.5 → 40) is correct in code at `RingsCalculator.kt:73` but has no test. It can't be reached through the calculator, because Recovery is at most about 35 % when both HR conditions hold. AC1.4 tests both baselines short at once, not the resting HR baseline alone. |
| R2 | ✅ | ⚠ | AC2.2, 2.3 and 2.4 are tested. AC2.1 ("table added without changing existing rows") has no test. See the Major finding. |
| R3 | ✅ | ⚠ | AC3.1, 3.2, 3.5 and 3.6 are tested. AC3.3 (same prompt for 7, 30 and 90 days) and AC3.4 (no key gives null `sick` and null prompt) have no test. See the Major finding. |
| R4 | ✅ | ✅ | AC4.1–4.5, 4.7, 4.8, 4.9 and 4.10 are covered. AC4.6 is tested for a missing header only. See the Minor finding. |
| R5 | ✅ | ✅ | AC5.4 is a manual check and was not verified here. |
| R6 | ✅ | ✅ | |
| R7 | ✅ | ✅ | AC7.9 is a manual check and was not verified here. |
| R8 | ✅ | ⚠ | AC8.1 and 8.2 are tested in `PersonIsolationTest`. AC8.3 relies on the existing `R10 - flip` test, which asserts nothing about the banner or the POST's `X-Person`. |
| R9 | ✅ | ❌ | AC9.3 and AC9.4 pass on the diff: the 020 functions and constants are unchanged and no wellness files changed. AC9.1 and AC9.2 have no test. See the Major finding. |

## Findings
### [Major] Four acceptance criteria named in the test plan have no test (AC9.1/AC9.2, AC3.3, AC3.4, AC2.1)
- **Where:**
  - `backend/src/test/kotlin/app/stravadashboard/api/RingsRoutesTest.kt`: there is no `R9 - rings and history numbers unchanged by answers` test and no `R3 - history adds sick and sickPromptDate for every range` test. `sickMarks()` at line 212–213 only ever requests `days=7`.
  - `RingsRoutesTest.kt:155-164`: `R5 - no garmin key gives all nulls`. Its regex stops at `"strain":null`, so it never checks `sick` or `sickPromptDate`. There is no `R3 - no garmin key gives no flags and no prompt` test.
  - `backend/src/test/kotlin/app/stravadashboard/persistence/ExposedSickDayRepositoryTest.kt`: there is no `R2 - sick_days table added without changing existing rows` test. The repo's own pattern for this kind of test is `ExposedWellnessRepositoryTest.kt:51`.
- **Problem:** R9 is a Must requirement with no automated test at all. AC3.3, AC3.4 and AC2.1 each have a test named in the spec's test plan that doesn't exist.
- **Failure scenario:** Each of these regressions would pass CI:
  - A change that touches `sleepPercent`, `recoveryPercent`, `recoveryZone` or `strain` on days with stored answers, or that changes `GET /api/rings`.
  - A change that computes `sickPromptDate` from the requested range, so `days=30` or `days=90` disagrees with `days=7`.
  - A change that emits `"possible"` or a prompt date for an unconfigured person who has cached wellness rows.
  - A schema change that disturbs existing tables.
- **Suggested fix:** Add four tests:
  - Seed with `seedSick`, read `/api/rings` and `/api/rings/history?days=90`, post an answer, read again, and compare the four numeric fields and the `/api/rings` body.
  - Assert that `sickPromptDate` is equal for `days=7`, `30` and `90` on the `seedSick` data.
  - Seed sick-looking data with `key = null` and assert that every `sick` and the prompt are `null`.
  - Add a migration test that creates a DB with rows, then reconnects via `DatabaseFactory.connect` and checks the rows are kept.

### [Minor] The XSRF tests miss a mismatched token and the check order (AC4.6)
- **Where:** `backend/src/test/kotlin/app/stravadashboard/api/RingsRoutesTest.kt:313-318`
- **Problem:** Only a missing header is tested. AC4.6 also requires 403 for a header that doesn't match the cookie, and requires that XSRF is checked before input validation.
- **Failure scenario:** If someone moved `parseSickAnswer` above the `hasValidXsrfToken()` check (`RingsRoutes.kt:33-37`), a request with no token and a bad body would get 400 instead of 403. No test would catch it.
- **Suggested fix:** Add two cases: a header with a wrong token value gives 403, and no token with the body `"not json"` gives 403.

### [Nit] `answerSick` returns `Boolean` instead of the spec's `SickAnswerResult`
- **Where:** `backend/src/main/kotlin/app/stravadashboard/domain/rings/RingsService.kt:44-47`, `backend/src/main/kotlin/app/stravadashboard/api/RingsRoutes.kt:40`
- **Problem:** The spec defines `enum class SickAnswerResult { SAVED, NOT_ASKED }`, but the code returns a `Boolean`. The write then happens inside a `when` branch condition (`service.answerSick(...) -> NoContent`), which hides a side effect in a predicate. Behaviour is the same.
- **Suggested fix:** Return the enum and branch on it in the route.

### [Nit] A failed save's error line comes back after a range change
- **Where:** `frontend/src/app/features/recovery/recovery-page.ts:94`, `recovery-page.ts:140-143`
- **Problem:** `answerFailed` is not reset by `load()`. After a 500, if you switch range, the banner comes back with "Couldn't save your answer." still showing. Its `role="alert"` is announced again even though you haven't retried.
- **Suggested fix:** Call `this.answerFailed.set(false)` in `load()`.

### [Nit] The cross is first in reading order, and `looksSick` repeats recovery's lookups
- **Where:** `frontend/src/app/features/recovery/recovery-page.html:36-44`; `backend/src/main/kotlin/app/stravadashboard/domain/rings/RingsCalculator.kt:74-77` vs `53-57`
- **Problem:**
  - Screen readers reach "Dismiss without answering" before "Are you sick?", because the absolutely positioned cross comes first in the DOM.
  - The resting HR and HRV value lambdas and their baselines are written twice in `RingsCalculator`.
- **Suggested fix:** Move the cross button to after `.sick-actions`; the CSS already positions it. Extract private `restingHrOf(day)` and `hrvOf(day)` helpers.

## Privacy checklist
1. ✅ No secrets in the diff, and fixtures are invented. `.env.example` has only deletions (0 added, 5 removed). Its content could not be read because of an access rule.
2. ✅ The Garmin key is untouched and never reaches the browser.
3. n/a
4. n/a
5. ✅ No Strava scopes.
6. ✅ `sick_days` stores only the date and the answer (`Tables.kt` `SickDaysTable`). The response adds only `sick` and `sickPromptDate`.
7. n/a
8. ✅ No new log lines. Date and answer travel in the POST body, and default `CallLogging` doesn't log bodies. No `console` output.
9. ✅ No client logging change.
10. ✅ Fixed 400 and 409 bodies. Parse errors are caught in `parseSickAnswer` (`RingsRoutes.kt:47-51`).
11. ⚠ This gap already existed: there has been no login since 021. The new endpoint is XSRF-protected and can only answer the day being asked about.
12. n/a
13. ✅ The tooltip and banner use fixed words, dates and numbers. No `[innerHTML]`.
14. ✅ The POST checks `hasValidXsrfToken()` first (`RingsRoutes.kt:33`). Angular's XSRF config adds the header.
15. ✅ Only the fields the UI needs. Same origin.
16. ✅
17. ✅
18. ❌ This gap already existed and the spec accepts it: there is no in-app delete. Answers are pruned at 92 days (`RingsSync.kt:53-57`).
19. n/a
20. ✅ DB backups already count as personal data.
21. ✅ All test data is marked invented.

## Summary
The feature matches the spec closely. I found no wrong results, contract mismatches or privacy leaks:
- **Rule and prompt:** the inclusive rule, the 30-day baselines, the prompt and run logic, and the `INSERT OR IGNORE` first-answer-wins behaviour are correct.
- **Contract:** the Angular types match the Kotlin DTOs.
- **Checks:** all backend and frontend checks pass.

The most important fix is the missing tests for R9 (AC9.1/AC9.2) and for AC3.3, AC3.4 and AC2.1, which the spec's test plan names explicitly. I did not check the manual items (AC5.4 band width, AC7.9 banner look at 360 px), and I could not read the 5-line deletion in `.env.example`. That file isn't in the spec's list of files to change, so check it is meant to be part of this change set.

---

## Fixes (2026-12-11)
- **[Major] Missing tests: fixed.**
  - Added `R3 - history adds sick and sickPromptDate for every range` (AC3.3), `R3 - no garmin key gives no flags and no prompt` (AC3.4) and `R9 - rings and history numbers unchanged by answers` (AC9.1, AC9.2) in `RingsRoutesTest`.
  - Added `R2 - sick_days table added without changing existing rows` (AC2.1) in `ExposedSickDayRepositoryTest`.
- **[Minor] XSRF cases: fixed.** The test is now `R4 - missing or wrong xsrf token gives 403 before the body is read`. It covers a wrong token, and no token with a body that isn't JSON.
- **[Nit] `Boolean` instead of `SickAnswerResult`: not changed.** Two outcomes don't need an enum. The side effect in the `when` condition is fixed instead: the route now stores the answer in its own step (`val saved = service.answerSick(...)`), then responds.
- **[Nit] Save error after a range change: fixed.** `load()` resets `answerFailed`.
- **[Nit] Cross first in reading order: fixed.** The button now comes after Yes / No in the DOM; the CSS still puts it at the top-right.
- **[Nit] `looksSick` repeats recovery's lookups: not changed.** Extracting the helpers means editing `recovery()`, which AC9.3 keeps unchanged. The repeat is two one-line lambdas.
- **Not a finding, noted:** `.env.example` has a local edit that existed before this feature. It is not part of this change and won't be committed with it.
- **Re-run:** backend ktlint, detekt and tests pass. Frontend lint, 518 tests and the build pass. `StartupSyncTest > R3` failed once in a full run and passed on 3 isolated reruns and the next full run. It is timing-based (`waitUntil` and `delay(200)`), and this feature doesn't touch it.
- **Manual checks done against a local mock API (invented data):**
  - AC5.4: one-day bands fill the day column on all three graphs at 30 and 90 days.
  - AC7.9: at 360 px there's no sideways scroll, and the buttons are 44 px.
  - Before an answer the tooltip says "Sick?", after Yes it says "Sick", and the banner hides with a quiet reload.
