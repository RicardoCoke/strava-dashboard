# Review: 028-graph-range-picker
**Base:** HEAD (17c37e4) → **Head:** 17c37e4 + uncommitted working tree
**Verdict:** APPROVE WITH CHANGES

## Checks
- Backend: ktlint pass · detekt pass (0 issues) · tests 811 passed, 0 failed (Gradle reported all tasks UP-TO-DATE, so these are cached results for the same inputs. The four new `028 …` tests are in the result XML.)
- Frontend: lint pass · tests 573 passed, 0 failed (90 files) · build pass (one budget warning on `build-calendar.scss`, which this diff doesn't touch)

## Spec coverage
| Req | Implemented | Tested | Notes |
|---|---|---|---|
| R1 | ✅ | ✅ | `running-dashboard-page.range.spec.ts:74-103` |
| R2 | ✅ | ❌ | AC2.1–AC2.3 are covered. AC2.4 (picking Default after a range restores every chart) has no test |
| R3 | ✅ | ✅ | AC3.5: no test checks that `app-vo2max-section` passes `range` on to `app-normalized-vo2max-panel` (the section is stubbed) |
| R4 | ✅ | ✅ | Backend AC4.1 and AC4.4, frontend AC4.2 and AC4.3 |
| R5 | ✅ | ✅ | AC5.3: only the "accept 90" half is tested. No test rejects an 84-day body. AC5.2 test doesn't assert `readiness.note`, though it follows from `latest` being null |
| R6 | ✅ | ❌ | AC6.1 is tested only for HR by type and workout pace (2 of 8 cards). AC6.2 ✅ |
| R7 | ✅ | ❌ | AC7.1: no range-empty test for efficiency factor or normalized VO2max. AC7.2: tested only on drift, while the test plan names drift, HR and wellness |
| R8 | ✅ | ❌ | AC8.2 (no `dataZoom` with a span) has no test. AC8.1 checks only the HR picker. AC8.3 ✅ |
| R9 | ✅ | ✅ | All six AC9.1 labels are asserted. The AC9.2 size and focus come from the shared CSS (manual check) |

## Findings
### [Major] Several acceptance criteria have no test that would fail if the behaviour broke
- **Where:** `frontend/src/app/features/running-dashboard/running-dashboard-page.range.spec.ts` (no AC2.4 test), `frontend/src/app/features/running-dashboard/graph-range-cards.spec.ts:52-72` (AC8.2: no `dataZoom` assertion anywhere), `graph-range-cards.spec.ts:125-149` (AC6.1 only for HR and pace), `frontend/src/app/core/api/wellness.service.spec.ts:27-31` (AC5.3: no 84-day rejection)
- **Problem:** The test plan lists `R2 - back to Default restores every chart`, `R8 - range options leave room for touch zoom`, `R6 - summaries unchanged on a picked range` for each of the 8 cards, `R7 - shows no-data text…` for every card except training load, and `R7 - card empty states win over the range` for drift, HR and wellness. None of these exist except where noted in the table above.
- **Failure scenario:** Two examples:
  - A future change makes a span builder add its own `dataZoom`. `withTouchZoom` (`shared/chart/touch-zoom.ts:20`) then skips pinch zoom on iPhone, and nothing fails.
  - The HR empty-state branch order is swapped so the range-empty text replaces "Not enough data for a comparison yet". No test fails.
- **Suggested fix:** Add the missing tests from the spec's test plan:
  - AC2.4 at page level: pick 30d, then Default, and read the chart labels and data again.
  - AC8.2: `expect(buildXxxOptions(..., span)).not.toHaveProperty('dataZoom')` for the four time-axis builders.
  - `isWellnessResponse` returns false for an 84-day body.
  - Range-empty and empty-state-wins tests for EF, normalized VO2max, HR and wellness.
  - AC6.1 summary checks for the remaining six cards.

### [Minor] Wellness readings only 85–90 days old are never shown, which contradicts the spec's edge-case table
- **Where:** `frontend/src/app/features/wellness/wellness-section.html:21`, `frontend/src/app/features/wellness/wellness-section.ts:50`
- **Problem:** `empty()` is `daysWithData === 0`, and the backend counts that over the last 84 days only (`WellnessModels.kt:72-73`). So on 90d the card still shows the empty line and never renders the chart. The spec's edge-case row says "Wellness readings only 85–90 days old → Shown in the 90d chart". AC7.2 and the States list say the card's own empty state wins. The spec contradicts itself, and the code follows AC7.2.
- **Failure scenario:** Stored readings exist only on T−86. The user picks 90d and still sees the empty line, not the reading.
- **Suggested fix:** Decide which rule wins in `specs.md`. If the edge-case row wins, compute the card-level empty state from the shown days when a span is set.

### [Nit] `chartLabel` parses the label text instead of taking prefix and period
- **Where:** `frontend/src/app/shared/chart/graph-range.ts:48-51`
- **Problem:** The spec's signature is `chartLabel(prefix, defaultPeriod, span)`. The code instead cuts the default label at `lastIndexOf(', last ')`. A label without that substring gets `-1`, so `slice(0, -1)` silently drops its last character.
- **Failure scenario:** `chartLabel(EFFICIENCY_FACTOR_CHART_LABEL, span)` would give "…with a 4-week averag, last 30 days". No current caller does this.
- **Suggested fix:** Use the spec's `(prefix, defaultPeriod, span)` form, or return `defaultLabel` unchanged when the substring is missing.

### [Nit] Unrelated working-tree edits are mixed into this change set
- **Where:** `frontend/src/app/features/marathon-pace/marathon-pace-section/marathon-pace-section.scss:3`, `frontend/src/app/features/running-dashboard/running-dashboard-page.scss:10-13`, `.env.example` (5 lines deleted)
- **Problem:** None of these are needed for 028. The spec itself notes the two `.scss` files had earlier uncommitted edits. I could not see the `.env.example` content because a permission deny rule blocks it. It is deletions only, so it cannot add a secret. But I could not confirm it still lists every key `AppConfig` reads (code-standards A7).
- **Failure scenario:** The 028 commit carries layout and env-template changes that reviewers and `git blame` will wrongly attribute to the range picker.
- **Suggested fix:** Commit them separately, and check `.env.example` against `AppConfig` by hand.

## Privacy checklist
1. ✅ No secrets in the diff or fixtures. The `.env.example` change is 5 deletions only (content not inspected, see Nit).
2. n/a: no tokens. Garmin keys are untouched.
3. n/a
4. n/a
5. n/a
6. ✅ No new persisted fields or tables.
7. ✅ No GPS involved.
8. ✅ No new logging or `console` output (grepped the diff and the new files).
9. ✅ No client logging change.
10. ✅ Error responses unchanged.
11. ✅ Unchanged (home network, `X-Person`, no login by design).
12. n/a
13. ✅ New texts use plain interpolation. No `[innerHTML]`. Tooltip formatters are unchanged and only join dates and numbers.
14. ✅ No new endpoints. Toggling sends no request (tested).
15. ✅ The extra 5 weeks and 6 days are used by the 90d view. No raw objects passed through.
16. ✅ No new dependency or CDN.
17. n/a
18. n/a: retention unchanged (wellness 120 days).
19. n/a
20. n/a
21. ✅ Fixtures are invented (`wellness-fixtures.ts` "All data here is invented"; synthetic weeks in the new specs).

## Summary
The implementation matches the spec closely:
- The backend widens weekly distance to 14 weeks and wellness to 90 days, while `latest`, flags and `daysWithData` stay on 84 days.
- The frontend filters in the browser using each response's `windowEnd`, and the TypeScript interfaces match the DTOs.
- Each card's state order follows the spec.

All checks pass. The main thing to fix is test coverage: AC2.4 and AC8.2 have no test, and AC6.1, AC7.1 and AC7.2 are only partly covered. Resolve the wellness 85–90-day contradiction in the spec.

Not checked: the `.env.example` content (deny rule), and how ECharts actually renders the time-axis `min`/`max` strings and the clipped trend line on a device. The y axis on the HR chart may also include the off-screen trend start bpm, so it may not fit the shown points exactly.

Files reviewed: `C:\Users\itsri\strava-dashboard\docs\features\028-graph-range-picker\specs.md`, `C:\Users\itsri\strava-dashboard\frontend\src\app\shared\chart\graph-range.ts`, `C:\Users\itsri\strava-dashboard\frontend\src\app\features\wellness\wellness-section.html`, `C:\Users\itsri\strava-dashboard\frontend\src\app\features\running-dashboard\graph-range-cards.spec.ts`, `C:\Users\itsri\strava-dashboard\frontend\src\app\features\running-dashboard\running-dashboard-page.range.spec.ts`, `C:\Users\itsri\strava-dashboard\frontend\src\app\core\api\wellness.service.spec.ts`, `C:\Users\itsri\strava-dashboard\backend\src\main\kotlin\app\stravadashboard\domain\wellness\WellnessSeries.kt`, `C:\Users\itsri\strava-dashboard\backend\src\main\kotlin\app\stravadashboard\domain\wellness\WellnessModels.kt`

---

## Resolution (2026-12-12)
- **[Major] Missing acceptance tests: fixed.** Added:
  - AC2.4 `R2 - back to Default restores every chart` (page).
  - AC8.2 `R8 - range options leave room for touch zoom` (all four time-axis builders: no `dataZoom` with a span, and `withTouchZoom` still adds one).
  - AC5.3: the shape guard rejects an 84-day body.
  - AC7.1: range-empty tests for efficiency factor and normalized VO2max.
  - AC7.2: empty state wins over the range for HR by type and wellness (drift already had one).
  - AC6.1: `summaries unchanged on a picked range` for drift, efficiency factor, training load, resting HR & HRV, VO2max and normalized VO2max. The VO2max test also covers AC3.5: the section passes the range on to the normalized panel.
  - AC8.1: the workout-pace picker is now checked as well as the HR picker.
- **[Minor] Wellness 85–90-day contradiction: fixed in `specs.md`.** The edge-case row now follows AC7.2: the card's own empty state wins on every range. The code already did this. Readings older than 84 days only show in the 90d chart once the last 84 days have any reading. This only happens after 12 weeks with no Garmin readings at all.
- **[Nit] `chartLabel` with a label that has no period: fixed.** It now returns the label unchanged, and a test covers it. The two-argument form is kept so the existing exported label constants stay the single source of each label.
- **[Nit] Unrelated working-tree edits: not changed here.**
  - The two `.scss` edits are the gap fix asked for in the same request (missing space between Marathon pace and Progress, and between Workout pace by type and Training load). They go in their own commit.
  - `.env.example` and the other staged files belong to feature 027 (plan builder), which was already in progress in this working tree before 028 started.
- **Not checked by the reviewer, now partly checked:** ECharts was run in Node, not on a device. It parses the ISO `min`/`max` the same way as the data dates (the first and last points sit exactly on the axis ends), and line series `clip` defaults to true. Known limit, not fixed: on the HR chart the y axis may still stretch to include the 5-month trend line's start bpm when that point is left of the picked period. The spec keeps the trend's start and end bpm (AC6.1).

Checks after the fixes: frontend lint pass, tests 583/583, build pass. Backend unchanged since the last green run (ktlint, detekt, 811 tests).
