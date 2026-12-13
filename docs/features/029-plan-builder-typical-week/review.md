# Review: 029-plan-builder-typical-week
**Base:** main → **Head:** 31cac03 (plus uncommitted working tree)
**Verdict:** APPROVE

## Checks
- Backend: ktlint pass · detekt pass (0 issues) · tests 811 passed, 0 failed. No backend file changed, so the Gradle tasks were up to date and the counts come from the cached test results.
- Frontend: lint pass · tests 598 passed, 0 failed · build pass. The build gives one budget warning, for `build-calendar.scss`. That file isn't in this diff.

## Spec coverage
| Req | Implemented | Tested | Notes |
|---|---|---|---|
| R1 | ✅ | ✅ | `029 R1 - pace table…`. Rows line up because the heading row and every row share one grid template, and `.target { grid-column: 3 }` puts the target in the Target column |
| R2 | ✅ | ✅ | AC2.1–AC2.6 covered, including the N=1 round trip that keeps the typical week |
| R3 | ✅ | ✅ | |
| R4 | ✅ | ✅ | Weak tests for AC4.3 (which week's numbers) and AC4.4 (Changed weeks while the list is closed). See Minor |
| R5 | ✅ | ✅ | |
| R6 | ✅ | ✅ | Unit test and component test |
| R7 | ✅ | ✅ | `typicalIssues` and `issueLocation` unit tests, plus the 15-week component test |
| R8 | ✅ | ✅ | AC8.3 checked by reading the styles: the 720 px media query switches between `.day-head` and `.slot-label` |
| R9 | ✅ | ✅ | |
| R10 | ✅ | ✅ | AC10.1, AC10.2 (E2) and AC10.4 have tests. AC10.3 is covered only indirectly (see Minor). AC10.5 confirmed from the diff: nothing changed under `backend/` or `frontend/src/app/core/` |
| R11 | ✅ | ✅ | AC11.5 checked by reading the styles: only `var(--color-*)` tokens. `.changed-tag` uses `--color-secondary` / `--color-text`. The new buttons use `.retry` with `min-height: 2.75rem` |

## Findings
### [Minor] AC10.3 (the first request on a fresh page) is never checked directly
- **Where:** `frontend/src/app/features/plan-builder/plan-builder-page.spec.ts:293-321` (the two R12 tests) and `:208`
- **Problem:** The spec's test plan gives AC10.3 to the updated R12 tests ("first request = 16 empty weeks"). Neither R12 test looks at the first request's body. The only check of that body is `body(first).paces[0]` in the R9 test.
- **Failure scenario:** Say the fresh page starts sending different paces, or a non-empty typical or race week. The display could still read `Rest` / `0.00 km` and every test would pass. The weeks count and race date are only caught indirectly (`029 R2 - typical week fills…` checks length 16 after an edit, and R14 checks the "Enter the race date" text).
- **Suggested fix:** In one R12 test, add `expect(body(first)).toEqual({ raceDate: '', paces: initialPaces(trainingPlan().targetPaces), weeks: Array.from({ length: 16 }, emptyWeek) })`.

### [Minor] The AC4.3 and AC4.4 tests can't fail on what they're named for
- **Where:** `frontend/src/app/features/plan-builder/plan-builder-page.spec.ts:548` and `:549-555`
- **Problem:** Line 548 checks Week 5's totals against an answer where every week is `0`. Lines 549-555 check that no request goes out on open and close, but never close the list with a Changed week and reopen it.
- **Failure scenario:** Suppose `singleWeekViews` used `shown.weeks[0]` for every week, or the overrides were reset when the list closes. The R4 test would still pass. Only Week 1 vs `weeks[0]` is told apart, in the `first unchanged week` test.
- **Suggested fix:** Give `weeks[4]` its own `distanceKm` and expect it on `Week 5`. Edit a week, close and reopen the list, and expect its `Changed` tag.

### [Nit] Editing the typical week still sends a preview when every week before race week is Changed
- **Where:** `frontend/src/app/features/plan-builder/plan-builder-page.ts:80-88`
- **Problem:** `request` reads `this.typical()` every time, so any typical-week edit builds a new request object, even when no week uses the typical week.
- **Failure scenario:** N = 2 and Week 1 is Changed. Typing in `Typical week Monday note` sends a POST with the same content 300 ms later. Meanwhile Download shows `Updating…` and the button is disabled. The spec's edge-case table says these edits "have no effect".
- **Suggested fix:** Put `fillWeeks(...)` in its own `computed` with `equal: (a, b) => a.length === b.length && a.every((w, i) => w === b[i])`, and have `request` read that.

### [Nit] The template writes signals directly and hard-codes `Race week`
- **Where:** `frontend/src/app/features/plan-builder/plan-builder-page.html:65,71,93,97`
- **Problem:** The spec's Design section names `setTypical`, `setRaceWeek` and `toggleSingleWeeks`. The template calls `typical.set` / `raceWeek.set` / `singleWeeksOpen.set(!…)` instead. Also, `heading="Race week"` repeats the string in `weekHeading` (`plan-draft.ts:117`), while the typical week's heading uses the `TYPICAL_WEEK` constant.
- **Failure scenario:** It works the same today. If the race-week wording ever changes in `weekHeading`, the race card's heading and accessible names would no longer match the `Race week · …` prefix in the Download list.
- **Suggested fix:** Bind `[heading]="weekHeading(weekCount() - 1, weekCount())"` or a shared constant. The method names are optional.

### [Nit] An unrelated `.env.example` change is in the working tree
- **Where:** `.env.example` (5 lines deleted, 0 added)
- **Problem:** It's in `git diff main`. The spec says it isn't part of 029 and should stay out of the commit. A deny rule stopped me reading the file, so I couldn't check what was removed.
- **Failure scenario:** If it's committed with 029, keys documented in `.env.example` could disappear without anyone reviewing it.
- **Suggested fix:** Leave it out of the 029 commit, or review it on its own.

## Privacy checklist
1. ✅ No secrets in the diff or fixtures. The `.env.example` change only deletes lines.
2. ✅ No key or token involved. The request contract is unchanged.
3. n/a
4. n/a
5. n/a
6. ✅ Nothing is stored. State lives in signals only.
7. ✅ No GPS.
8. ✅ No `console` or log output added. I searched the added lines.
9. n/a (no backend change)
10. n/a (no backend change)
11. n/a. Existing setup, unchanged: no login, home network only, by design.
12. n/a
13. ✅ Notes, labels and headings are shown by interpolation and input values only. No `[innerHTML]` or `bypassSecurityTrust*`.
14. ✅ Same XSRF-protected `POST /api/plan-builder/preview` as 027.
15. ✅ Contract unchanged. No change under `core/api`.
16. ✅ No third-party calls.
17. n/a
18. n/a (nothing new stored)
19. n/a
20. ✅ The downloaded CSV is personal data, as in 027.
21. ✅ Test data is invented (E2, the `trainingPlan()` fixture).

## Summary
The feature is small and correct, and the code matches the spec. The typical week, the per-week changes and the race week are three parts, joined only by `fillWeeks` when the request is built. Changed state is set only by edit events. Problems in unchanged weeks are listed once, using the exact answer for the current request. All checks pass. The most useful fix is a direct test that the fresh request is 027's (AC10.3), plus making the AC4.3 / AC4.4 tests able to fail. I didn't do the manual 375 px / 1280 px layout check (AC8.3, AC11.5): I only read the CSS.

## Resolution
| Finding | Resolution |
|---|---|
| [Minor] AC10.3 not checked directly | Fixed. The R12 debounce test now expects the first request to equal `{ raceDate: '', paces: initialPaces(...), weeks: 16 × emptyWeek() }`. |
| [Minor] AC4.3 / AC4.4 tests can't fail | Fixed. The `029 R4` test gives `weeks[4]` 7.50 km and expects it on Week 5 (Week 4 stays 0.00 km). It also changes Week 2, closes and reopens the list, and expects Week 2 to still be Changed, with no request sent. |
| [Nit] Typical-week edit sends a preview when no week follows it | Fixed. The filled weeks are their own `computed` with an `equal` that compares the week objects, so `request` doesn't change. The `029 R2 - typical week shows the first unchanged week's numbers` test now edits the typical week with every week Changed and expects no request and an enabled Download button. |
| [Nit] Template writes signals directly; `Race week` hard-coded | `Race week` fixed: a `RACE_WEEK` constant is used by `weekHeading` and the race card. The direct `typical.set` / `raceWeek.set` / `singleWeeksOpen.set` calls are kept: they follow the page's existing `(pacesChange)="paces.set($event)"`, and a one-line wrapper method each would add nothing. |
| [Nit] Unrelated `.env.example` change | Not part of 029: left out of the commit (the user's own local change). |
| Not checked by the reviewer: manual layout at 375 px / 1280 px | Done in the browser before the review. At 375 px the pace inputs overflowed their columns (`width: 100%` without `box-sizing: border-box` added the padding on top, and the rows' min-content width overflowed the card). Fixed with `box-sizing: border-box` and `min-width: 0`. Measured after the fix: at 375 px every pace input sits exactly under its Min / Target / Max heading inside the card, with no horizontal page scroll. At 1280 px the Day / Note / AM / PM / km headings match the day-row columns to the pixel, and the AM / PM slot labels are hidden. |
