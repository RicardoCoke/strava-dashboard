# Review: 030-weekly-distance-hr-zones
**Base:** main → **Head:** 31cac03 (plus uncommitted working-tree changes in C:\Users\itsri\strava-dashboard\.claude\worktrees\030-weekly-distance-hr-zones)
**Verdict:** APPROVE

## Checks
- Backend: ktlint pass · detekt pass (0 issues) · tests 825 passed, 0 failed. Gradle reported every task UP-TO-DATE because an earlier run had identical inputs, so I took the counts from `backend/build/test-results/test`. Those results include `WeeklyZoneSplitTest` and `WeeklyZonesRoutesTest`, both written today.
- Frontend: lint pass · tests 596 passed, 0 failed (91 files) · build pass. The build prints one budget warning, for `build-calendar.scss`. That file is not in this diff, so the warning was already there.

## Spec coverage
| Req | Implemented | Tested | Notes |
|---|---|---|---|
| R1 | ✅ | ✅ | AC1.1–AC1.4 in `WeeklyZoneSplitTest` |
| R2 | ✅ | ✅ | AC2.1–AC2.3. Reuses `TrainingLoadCalculator.countedHistogram`. Empty histogram is guarded. |
| R3 | ✅ | ✅ | Largest remainder for tenths and percents. The AC3.3 test uses uneven distances and checks against `compute` without zones. |
| R4 | ✅ | ✅ | AC4.1 compares with the `/api/training-load` zones. AC4.2 is only partly tested, see Minor finding. No 005 tests were edited. |
| R5 | ✅ | ✅ | Key sets tested in `RoutesTest` and `WeeklyZonesRoutesTest`. The contract test covers explicit nulls. |
| R6 | ✅ | ✅ | Backend tests NotConfigured and Invalid through the real app. Frontend tests grey bars, no legend, the outline and the hint. |
| R7 | ✅ | ✅ | Order, colours, values, sums and the rounded top segment, including the 0 km week |
| R8 | ✅ | ✅ | Silent outline series with `barGap: '-100%'`. Item colours have no accent. |
| R9 | ✅ | ✅ | `weekTooltipLines` and the formatter join |
| R10 | ✅ | ✅ | Legend object, note text, no note when the empty text shows |
| R11 | ✅ | ✅ | 30d gives 5 values per series with the outline last. 028 test bodies unchanged and passing. |

## Findings
### [Minor] AC4.2 test checks only the `lthrBpm` text, not person 2's bounds or split
- **Where:** `backend/src/test/kotlin/app/stravadashboard/api/PersonIsolationTest.kt:353-359`
- **Problem:** `030 R4 - weekly zones follow each person's LTHR` only looks for the substrings `"lthrBpm":163` and `"lthrBpm":175`. AC4.2 also requires:
  - `easyBelowBpm` 142 and `hardAboveBpm` 163 for person 2;
  - a person-2 run with `{150: 3000}` to count as subT, while the same histogram is easy for person 1.

  The test seeds no run and asserts no `zoneSplit`.
- **Failure scenario:** Suppose the split were computed with the wrong person's zones, or with a shared value, while `weeklyDistance.zones` still came from the right setting. Marina's `{150: 3000}` run would then show as easy, and this test would still pass.
- **Suggested fix:** Seed a `{150: 3000}` run in each person's database. Assert Marina's current-week `subtKm` equals the run's km, Ricardo's `easyKm` equals it, and Marina's `easyBelowBpm` is 142.

### [Nit] The zero-seconds check does not skip the per-bpm loop
- **Where:** `backend/src/main/kotlin/app/stravadashboard/domain/WeeklyZoneSplit.kt:40-43`
- **Problem:** When `totalSeconds == 0`, the run's km correctly go to no HR. The `forEach` below still runs, though, and divides by 0.
  - A histogram whose entries are all 0 s (for example `{140: 0}`) adds `0.0 / 0` = NaN to a zone.
  - In `apportion`, `floor(NaN).toInt()` is 0, and Kotlin's `Double` ordering sorts NaN as the largest remainder, so that zone takes the leftover tenth.
- **Failure scenario:** One week holds two runs:
  - a 10 km run stored as COMPUTED `140:0`;
  - a 0.55 km run at 160 bpm.

  The total is 106 tenths, the floors add up to 105, and the leftover tenth goes to the NaN easy slot. The result is easy 0.1 km / subT 0.5 km (1% easy) instead of 0.0 / 0.6. This can't happen today: `HrHistogramBuilder.build` only adds intervals with `dt` of at least 1 s.
- **Suggested fix:** `if (totalSeconds == 0) { meters[NO_HR] += run.distance.value; continue }`, or put the loop in an `else`.

## Privacy checklist
1. ✅ No secrets, keys or `.env` in the diff. Fixtures use invented runs and histograms.
2. ✅ Garmin keys are untouched. The response gains only weekly aggregates.
3. n/a
4. n/a
5. n/a
6. ✅ Nothing new is stored. The split is computed on each request.
7. ✅ GPS is not read or stored.
8. ✅ No new logging. The only new message is the `require` text in `apportion`, which holds km tenths and no HR.
9. n/a (no HTTP client config change)
10. ✅ No new error responses.
11. n/a. Unchanged: no-auth design on the home network, `X-Person` routing is unchanged, and `PersonStack.kt:122` passes each person's own `settings.lthr`.
12. n/a
13. ✅ The tooltip HTML uses only fixed labels, the backend's "d MMM" week labels and numbers. The zones note uses normal interpolation. No `innerHTML`.
14. n/a (GET only)
15. ✅ Only per-week km and %, plus zone bounds that `/api/training-load` already sends. No per-run or raw data.
16. ✅ No new dependencies or CDNs.
17. n/a
18. n/a
19. n/a
20. n/a
21. ✅ Invented data. The 175 and 163 values are the test LTHRs already used in the 005 and 019 tests.

## Summary
The change is small and matches the spec closely:
- The pure domain function in `WeeklyZoneSplit.kt` reuses `HrZones`, `countedHistogram` and `HrZones.toDto()`, so it can't drift from the Training load card.
- The Kotlin DTOs and the TypeScript interfaces match field for field, and explicit nulls are checked through the real app.
- Every acceptance criterion except part of AC4.2 has a test that would fail if the behaviour broke.

The most important fix is to finish the AC4.2 test with a seeded run per person. The NaN path is latent and is a one-line fix.

What I didn't check: the visual items in the spec's manual test plan (outline alignment, legend position, colours on iPhone and desktop) can't be verified from code. The backend results come from a cached Gradle run on identical inputs, not a fresh run.

---

## Fixes after review
- **[Minor] AC4.2 test**: fixed. `030 R4 - weekly zones follow each person's LTHR` now seeds the same 10 km `{150: 3000}` run in both databases and asserts Marina gets `easyBelowBpm` 142, `hardAboveBpm` 163 and `subtKm` 10.0, while Ricardo gets `easyKm` 10.0 and no subT.
- **[Nit] zero-seconds loop**: fixed. The per-bpm loop now runs only in the `else` branch, so an all-zero histogram can't add NaN.
- No Blockers, so no re-review. Backend ktlint, detekt and tests pass after the fixes. `StartupSyncTest > R3` failed once in the full run and then passed 3 of 3 reruns alone; it is untouched by this change and looks like an existing timing flake.
