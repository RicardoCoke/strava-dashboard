# Review: 027-plan-builder
**Base:** main → **Head:** bd53799 + uncommitted working tree (`main..HEAD` also contains bd53799, which is feature 026. That commit is outside this feature's scope and I did not review it. This review covers the 027 working-tree changes only.)
**Verdict:** APPROVE

## Checks
- Backend: ktlint pass · detekt pass (0 issues) · tests 808 passed, 0 failed. Gradle marked every task UP-TO-DATE against the current inputs. The planbuilder suites: PlanBuilderTest 17, PlanCsvWriterTest 8, PlanBuilderRoutesTest 6.
- Frontend: lint pass · tests 544 passed, 0 failed (86 files) · build pass. The one budget warning is on `build-calendar.scss`, which this diff doesn't touch.

## Spec coverage
| Req | Implemented | Tested | Notes |
|---|---|---|---|
| R1 | ✅ | ✅ | nav-menu.spec (4 links, active state), app.spec route test |
| R2 | ✅ | ✅ | All 5 AC2.1 cases; the start/env line and the week-count change event are tested in the page spec |
| R3 | ✅ | ✅ | `resizeWeeks`/`removedHaveEntries` unit tests, plus the confirm/cancel flow in the page spec |
| R4 | ✅ | ✅ | Deep copy (`structuredClone`), aria-labels, confirm |
| R5 | ✅ | ✅ | |
| R6 | ✅ | ✅ | Slot, pace and plan issues; order; ignored fields; UI prefixes |
| R7 | ✅ | ✅ | |
| R8 | ✅ | ✅ | |
| R9 | ✅ | ✅ | |
| R10 | ✅ | ⚠ | Exact E1 CSV, round trips, quoting and labels are all tested. Some AC10.4 texts have no test (see Minor 4) |
| R11 | ✅ | ✅ | |
| R12 | ✅ | ⚠ | AC12.5: no test for logs or storage. AC12.7: no test for cancelling an older request (see Minor 4) |
| R13 | ✅ | ✅ | |
| R14 | ⚠ | ⚠ | AC14.6: inputs don't get the global focus ring. AC14.3: the start-date line isn't hidden after a resize (Minors 1 and 2) |
| R15 | ⚠ | n/a | AC15.1 holds (none of the listed files is touched). AC15.3 fails: `.env.example` is modified (Minor 3) |

## Findings
### [Minor] New inputs don't get the global focus ring, and the same input styles are copied into 4 files
- **Where:** `frontend/src/styles.scss:67-71` (the focus ring covers only `a`, `button` and `select`). The new inputs are at `frontend/src/app/features/plan-builder/plan-builder-page.html:24,28`, `week-card/week-card.html:22`, `session-slot/session-slot.ts:75` and `pace-table/pace-table.ts:15,21,28`. The same 7-line input style is repeated at `plan-builder-page.scss:38-46`, `week-card.scss:53-62`, `session-slot.ts:103-112` and `pace-table.ts:59-68`.
- **Problem:** AC14.6 asks for inputs that "have the global focus ring". No global rule and no new rule targets `input:focus-visible`, so the race date, weeks, note, pace and km/min inputs get the browser's default outline instead of the accent ring.
- **Failure scenario:** Tab from the `Weeks` input to a select on the page. The select shows the green 2 px accent ring and the input does not, so the style review in AC14.6 fails.
- **Suggested fix:** Add `input` to the global `select` style block and the `:focus-visible` rule in `styles.scss`, then delete the 4 copies.

### [Minor] Start date and `.env` line stay stale after a week-count change, even while the week numbers are hidden
- **Where:** `frontend/src/app/features/plan-builder/plan-builder-page.ts:96-99` (reads `lastData()` with no check), compared with `:104-112` (`weekViews` hides the numbers when the week counts differ).
- **Problem:** AC14.3 hides the last answer's numbers when its `weeks` length differs from the draft's. The start date depends directly on the week count, but it is not hidden.
- **Failure scenario:** Race date `2027-04-25` with 16 weeks is answered, and the page shows `Set TRAINING_PLAN_START_DATE=2027-01-04`. The user changes Weeks to 18 and the preview fails (backend restarting). The card keeps showing `2027-01-04` next to "Couldn't work out the plan." For 18 weeks it should be `2026-12-21`, so someone who copies it into `.env` shifts the calendar by 2 weeks.
- **Suggested fix:** Show the start date only when `lastData().weeks.length === weeks().length`, the same rule `weekViews` uses. Better still, show it only when the preview answers the current request.

### [Minor] `.env.example` is modified, but AC15.3 says it stays unchanged
- **Where:** `.env.example` (`git diff HEAD --stat` shows 5 deleted lines, none added).
- **Problem:** AC15.3 says "`.env.example` is unchanged", and this change set edits it. My permission settings blocked reading the working-tree file, so I couldn't see which 5 lines were removed. Since nothing was added, no secret was introduced.
- **Failure scenario:** If the removed lines document settings that are still used, a fresh setup from the template misses them. Either way, the deletion ships under a feature whose spec says it leaves the template alone.
- **Suggested fix:** Revert it from this change. If it's an intended cleanup (for example the Strava keys removed in 021), commit it separately. If the removed lines are live settings, treat this as Major.

### [Minor] Some acceptance-criterion cases from the test plan have no test
- **Where:** `backend/src/test/kotlin/app/stravadashboard/api/PlanBuilderRoutesTest.kt:163-168`, `backend/src/test/kotlin/app/stravadashboard/domain/planbuilder/PlanCsvWriterTest.kt`, `frontend/src/app/features/plan-builder/plan-builder-page.spec.ts`
- **Problem:**
  - AC12.5: the test plan's `R12 - preview stores and logs nothing` needs a log appender check. The test only asserts `garmin.requests.isEmpty()`. It checks nothing about logs, the DB, or the weather engine.
  - AC12.7: there is no `R12 - newer request cancels older` test. No test leaves a POST in flight, edits again, and checks that the first request is cancelled.
  - AC14.3: no test checks that the week numbers are hidden while the answer's week count differs from the draft's. The R3 resize test at lines 377-404 never asserts on `.week-totals`.
  - AC10.4: there is no `R10 - day text and two-a-days` test. Nothing asserts `8,5 km easy` (decimal comma), the WU/CD-0 SubT text `3x10' subT`, or `Swim m'`.
- **Failure scenario:** Any of these could regress and every check would still pass. Examples: `debounceTime` reintroduced, the `weeks.length` guard removed, or `plain()` changed to keep the `.` in km text. The last one would write `8.5 km easy`, which breaks the 004 decimal-comma format.
- **Suggested fix:** Add the four tests named in the spec's test plan.

### [Nit] Quoted numbers get through the "wrong JSON type" check
- **Where:** `backend/src/main/kotlin/app/stravadashboard/api/PlanBuilderRoutes.kt:36` (default `Json`), with the `Double?` fields at `PlanBuilderDtos.kt:38-42`
- **Problem:** kotlinx.serialization reads a quoted string like `"10"` as a number for `Double` fields, even in strict mode.
- **Failure scenario:** A body with `"km":"10"` gets 200 instead of the 400 that AC12.3 ("a wrong JSON type") requires. The value is still range-checked, so the only effect is a looser contract.
- **Suggested fix:** Accept this and note it, or decode to `JsonElement` and require `JsonPrimitive.isString == false` for the number fields.

### [Nit] Small spec and duplication gaps
- **Where:** `backend/src/main/kotlin/app/stravadashboard/domain/planbuilder/PlanCsvWriter.kt:9` redefines `SECONDS_PER_MINUTE`, which `PlanSessions.kt:3` already imports from `domain.model`. Two spec'd files are also missing: `frontend/src/app/features/plan-builder/plan-builder-shell.spec.ts` and `frontend/src/app/testing/plan-builder-fixtures.ts`. The shell is only exercised through `create(true)` in the page spec.
- **Problem:** A duplicated constant, and files the spec lists that weren't added.
- **Failure scenario:** None at runtime.
- **Suggested fix:** Import the shared constant. Add the two files, or note in `review.md` why they're unnecessary.

## Privacy checklist
1. ✅ No secrets. The `.env.example` diff is deletions only. Fixtures use invented paces and sessions.
2. ✅ No key or token involved. Nothing is sent to the browser.
3. n/a
4. n/a
5. n/a (no scopes)
6. ✅ Nothing persisted. The route and domain are pure.
7. ✅ No GPS.
8. ✅ No logger in `domain/planbuilder` or `PlanBuilderRoutes.kt`. The body is never logged, and there's no `console` output. This rests on reading the code, not a test (see Minor 4).
9. ✅ No client logging change.
10. ✅ Fixed 400 body. Decoding sits inside `runCatching` (`PlanBuilderRoutes.kt:35-36`), and `StatusPages` logs the path only.
11. ✅ (existing) No login, home network only. The endpoint reads and writes no stored data.
12. n/a
13. ✅ Notes and labels only appear through interpolation and `[value]`. No `[innerHTML]` or `bypassSecurityTrust*`.
14. ✅ POST with `hasValidXsrfToken()` checked first (`PlanBuilderRoutes.kt:19`).
15. ✅ The response carries only what the page needs. Same origin.
16. ✅ The download is a local Blob. No third parties.
17. n/a
18. n/a
19. n/a
20. ✅ The downloaded CSV is treated as personal data (spec), and no copy is kept in the app.
21. ✅ Invented fixtures (E1, `invented-garmin-key`).

## Summary
The backend is solid: pure domain functions, strict input mapping, an exact CSV that round-trips through the real 004 parser and calendar, and good tests for nearly every AC. The frontend follows the spec closely, with correct debounce, request identity, cancellation and person keying. The most important thing to fix is the stale start-date/`.env` line after a week-count change, because it can put a wrong date into `.env`. After that: the input focus ring, the `.env.example` edit, and the missing test-plan cases.

Not checked: I couldn't see the `.env.example` contents (permission settings blocked it), and I didn't do the manual 375 px / 1280 px layout check from AC14.6.

## Resolution
Checks after the fixes: backend `ktlintCheck detekt test` pass; frontend `lint`, `test` (545 tests) and `build` pass (the only budget warning is on `build-calendar.scss`, outside this feature). No Blockers, so no re-review.

| Finding | Outcome |
|---|---|
| [Minor] New inputs lack the global focus ring; input styles copied 4× | Fixed: `styles.scss` now gives `input` the shared font, the box style (checkboxes excluded, so the Compare page's list is unchanged) and the `:focus-visible` accent ring. The 4 copies are cut down to their own sizes (`min-height`, `width`). |
| [Minor] Start date / `.env` line stale after a week-count change | Fixed: the page keeps the draft its last good answer was for, and shows the start date only while the race date and week count still match it. With a race date entered and no matching answer, the line is hidden rather than saying "Enter the race date". The page spec covers the review's scenario (16 → 18 weeks, preview fails: no totals, no start date; retry: `2026-12-21`) and a race-date change. |
| [Minor] `.env.example` modified | Not part of this feature: the edit was in the working tree before 027 started. It will be left out of the 027 commit and handled on its own. |
| [Minor] Test-plan cases missing | Fixed: `R12 - preview stores and logs nothing` (root log appender; the note and CSV never reach the logs; no Garmin calls), `R10 - day text and two-a-days` (`8,5 km easy`, `3x10' subT`, `Swim 45'`, `AM 90' easy \| PM Gym 30'` through the real parser), `R12 - a newer draft cancels the request in flight`, and AC14.3 in the R3 resize test. |
| [Nit] Quoted numbers pass the type check | Kept: every number is still range-checked in `PlanBuilderMappers`, and the only client is this page, which sends real numbers. Rejecting them would need a hand-written decoder for 5 fields. |
| [Nit] Duplicated `SECONDS_PER_MINUTE`; shell spec and fixtures file missing | Constant fixed: `PlanCsvWriter` imports it from `domain.model`. No separate shell spec: the shell is one `@for`, and the page spec's `R13 - flip starts a fresh builder` renders it and checks the person flip. No fixtures file: the page spec's single `previewResponse()` builder is enough. |
