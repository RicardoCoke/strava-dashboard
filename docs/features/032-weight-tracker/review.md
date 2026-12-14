# Review: 032-weight-tracker
**Base:** main → **Head:** 0170c73 + uncommitted working tree (feat/weight-tracker)
**Verdict:** APPROVE

## Checks
- Backend: ktlint pass · detekt pass (0 issues) · tests 882 passed, 0 failed. Gradle reported every task UP-TO-DATE against the current working tree, so I took the counts from `backend/build/test-results/test`: 112 suites, including all 13 weight-related suites (GarminWeightSourceTest 6, WeightRoutesTest 3, WeeklyWeightsTest 5, WeightSeriesTest 5, WeightProjectionTest 4, WeightSyncTest 3, WeightPolicyTest 1, WellnessSyncWeightTest 4, ExposedWeightRepositoryTest 1, PersonIsolationTest 23, WellnessRoutesTest 10, WellnessSyncTest 7, WellnessSyncRingsTest 5).
- Frontend: lint pass · tests 667 passed, 0 failed (96 files) · build pass. There is one budget warning on `build-calendar.scss`, which is not in this diff, so the warning was already there.

## Spec coverage
| Req | Implemented | Tested | Notes |
|---|---|---|---|
| R1 | ✅ | ✅ | AC1.1–AC1.4, AC1.6 and the 204/401/403/429/404/5xx/bad-JSON/IO cases are covered. The AC1.5 cached-token retry is not exercised here, because each case builds a fresh `GarminConnect`. It goes through the shared `getJson`, which is covered by `GarminWellnessSourceTest.kt:199`. The timeout case is not tested. |
| R2 | ✅ | ⚠️ | Several secondary clauses are untested (see Minor). AC2.8 holds: `WellnessSyncTest` and `WellnessSyncRingsTest` are unchanged and pass. AC2.9 holds by construction (`PersonStack.kt:111-115`) and through the existing `StartupSyncTest` "without Garmin keys no Garmin call happens at startup". |
| R3 | ✅ | ✅ | All four range lengths, the 82.53 trend example, the lookback before rangeStart, the gap, and nulls after today. |
| R4 | ✅ | ✅ | The AC4.1 boundary (13 vs 14 days) and the AC4.3/AC4.4 numbers are tested. AC4.5/AC4.6 are tested at the domain level. |
| R5 | ✅ | ✅ | 2/5/10/14 weeks, the −0.5 rounded-average example, the empty-week skip, Sunday in progress, and the Amsterdam midnight case. |
| R6 | ✅ | ⚠️ | Shape, 400 cases, all-null case, zero Garmin calls, and per-person data all pass. The AC6.3 404 `person_not_configured` for `/api/weight` is not asserted (see Minor). |
| R7 | ✅ | ✅ | Route (`app.spec.ts`), menu order and `aria-current` (`nav-menu.spec.ts`), header markup, and the flip test (cancelled request, `X-Person: marina`, loading in between). |
| R8 | ✅ | ✅ | Default 90, labels and order, latest request wins with older requests cancelled, nothing stored. |
| R9 | ✅ | ✅ | Axes, four series with nulls kept, stacked band, tooltip lines, aria label, no legend, footnote and no-projection line. |
| R10 | ✅ | ✅ | Text, sign, `tone-better`/`tone-worse`/`tone-neutral`, "no weigh-ins", "in progress", response order. |
| R11 | ✅ | ✅ | Loading, error with Retry (404 and a malformed 200), empty, normal, and a quiet reload that keeps content on failure. |
| R12 | ✅ | ⚠️ | The palette test passes and the `.tone-*`, `.range`, `.retry`, `.card` and `--color-*` classes and tokens are all global in `styles.scss`. The AC12.1 layout at 360 px and 1280 px is a manual check that I did not do. |

## Findings
### [Minor] Some acceptance-criterion clauses have no assertion (R2 logs and failure paths, AC6.3 404)
- **Where:**
  - `backend/src/test/kotlin/app/stravadashboard/domain/wellness/WellnessSyncWeightTest.kt:52-66` (AC2.1)
  - `backend/src/test/kotlin/app/stravadashboard/domain/wellness/WellnessSyncWeightTest.kt:94-109` (AC2.7)
  - `backend/src/test/kotlin/app/stravadashboard/domain/weight/WeightSyncTest.kt:29-73` (AC2.4 step 4, AC2.6)
  - `backend/src/test/kotlin/app/stravadashboard/api/PersonRoutesTest.kt:75-93` (AC6.3)
- **Problem:** The core behaviour of each AC is tested, but these clauses are not:
  - **AC2.1:** "no weight call" is asserted only after a wellness `Unavailable`. `KeyRejected`, `RateLimited` and "not due" are not asserted.
  - **AC2.4 step 4, AC2.6, AC2.7:** the exact log lines (`Weight refresh finished: status=OK, weighIns=<n>`, `Weight refresh stopped: status=…`, `Weight refresh failed unexpectedly: <Class>`) are never captured.
  - **AC2.7:** "the background job still clears its running flag" and "activity SyncState and `GET /api/sync` don't change" are not asserted.
  - **AC6.3:** `/api/weight?days=90` was added only to `PersonIsolationTest.routes` (`PersonIsolationTest.kt:113`). That list only checks for "not 401/500" and Ricardo's side. The 404 `person_not_configured` check (`PersonRoutesTest.kt:165`) and the unknown-person check (`:149`) iterate `perPersonRoutes`, which doesn't include `/api/weight`.
- **Failure scenario:** Say a later edit changes `WeightSync.kt:33` to log `weighIns` (the list) instead of `weighIns.size`. Every weight and date would then go to the log, and all tests would still pass. That is health data, under privacy item 8. The AC6.3 gap is lower risk: `032 R6 - weight follows X-Person` would already catch a route registered outside `personStack`.
- **Suggested fix:**
  - Add a `ListAppender` assertion to `WeightSyncTest` and to the AC2.7 test, like the one in `GarminWeightSourceTest.kt:151-178`.
  - Loop AC2.1 over the three failure results.
  - Add `"/api/weight?days=90"` to `PersonRoutesTest.perPersonRoutes`.

### [Minor] `.env.example` is modified, but the spec doesn't list it
- **Where:** `.env.example` (`git diff main --stat`: 5 lines deleted, none added)
- **Problem:** The spec says "No new secret or env var is added", and `.env.example` is not in "Files expected to change". A permission rule blocked me from reading this file and its diff, so I could not see which lines were removed.
- **Failure scenario:** If the removed lines document keys that `AppConfig` still requires (fail-fast, standard A7), a fresh setup copied from `.env.example` will fail at startup or lack a person's settings. If they are unrelated local edits, they will end up in the 032 commit by accident.
- **Suggested fix:** Confirm the deletion is intended and belongs to this feature. If not, restore the file from `main` before committing.

### [Nit] A null or missing `summaryDate` fails the whole weight fetch instead of skipping that day
- **Where:** `backend/src/main/kotlin/app/stravadashboard/garmin/GarminDtos.kt:47`, `backend/src/main/kotlin/app/stravadashboard/garmin/GarminWeightSource.kt:58`
- **Problem:** `summaryDate: String` is non-null and has no default. A summary with `"summaryDate": null`, or with no `summaryDate` key, throws during decoding, and `GarminConnect` maps the whole chunk to `Unavailable`. AC1.4 skips a bad date per entry instead, which `GarminWeightSource.kt:58` already does for non-ISO strings.
- **Failure scenario:** One such entry in the refetch window makes every refresh `Unavailable`. `last_success_at` then never advances (`WeightSync.kt:32` only runs on success), so the window `lastSuccess − 6 … today` keeps containing the bad day. New weigh-ins stop arriving until the day falls outside the 120-day window. Nothing is lost, because the cache is kept. This only happens if Garmin actually sends such an entry, which is unverified.
- **Suggested fix:** `val summaryDate: String? = null` and `summary.summaryDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }`.

### [Nit] Two test files the spec lists were not created
- **Where:** `frontend/src/app/features/weight/weight-page.spec.ts:73`, `frontend/src/app/features/weight/weight-page.spec.ts:234`
- **Problem:** The spec's file list has `core/api/weight.service.spec.ts` and `features/weight/weight-shell.spec.ts`. The service test (`R6 - getWeight calls GET /api/weight with days`) only goes through `WeightPage`, not `WeightService` directly with `HttpTestingController` (standard B5). The shell flip test lives in the page spec. Coverage is equivalent, only the layout differs from the spec.
- **Suggested fix:** Optional. Either move the tests or note the deviation in `review.md`.

## Privacy checklist
1. ✅ No secrets in the diff, and the fixtures use invented keys and tokens. `.env.example` has only deletions, so it can't add a secret, but I could not read it (see Minor).
2. ✅ The Garmin key and token stay in `GarminConnect`. Nothing reaches the response, a URL or browser storage.
3. ✅ The existing single retry with a fresh token, then `KeyRejected` (shared `getJson`).
4. n/a: no OAuth flow.
5. n/a: no Strava scopes. One read-only Garmin GET was added.
6. ✅ Only date, kg and `fetched_at` are stored (`Tables.kt` `WeightDaysTable`). The DTO declares only `weight` and `timestampGMT`, so body-composition fields are never decoded. `timestampGMT` is used in memory only.
7. n/a: no GPS.
8. ✅ The source, sync and `GarminConnect` logs contain only counts, statuses, call names and class names. I checked this by reading the code, and the `GarminWeightSourceTest` log test covers the source. The sync-side log lines have no assertions (see Minor). The frontend has no `console` output.
9. ✅ `garminHttpClient` has no `Logging` plugin (`GarminHttp.kt:14-19`).
10. ✅ Errors are fixed `ErrorResponse` texts (`INVALID_WEIGHT_DAYS`), and Garmin bodies are never passed through.
11. ❌ Already the case before this feature, and the spec accepts it: there has been no auth since 021, and the app is home-network only. This feature adds one GET.
12. n/a: no cookie change.
13. ✅ The template uses interpolation only, with no `[innerHTML]` or `bypassSecurityTrust*`. The tooltip formatter joins dates, numbers and fixed words with `<br/>` (`weight.options.ts:48-51`).
14. n/a: GET only.
15. ✅ The response holds only chart and list fields, same origin.
16. ✅ No new dependency. `ScatterChart` comes from the bundled `echarts`.
17. n/a: no Strava data.
18. ❌ Already the case before this feature, and the spec accepts it (Privacy §18): there is no in-app delete, and weight data is now included in that gap.
19. n/a.
20. ✅ DB backups now also hold weight data. They are already treated as personal data.
21. ✅ `garmin/weight-range.json`, `WeightFakes.kt` and `weight-fixtures.ts` use invented weights, dates and keys.

## Summary
The implementation matches the spec closely. The Garmin mapping, the trend, the least-squares band (which reproduces the AC4.3/AC4.4 numbers), the weekly averages from rounded values, the containment of the weight step inside the wellness refresh, and the Angular states and contract all check out against the code, with matching TS and Kotlin DTOs. The most useful fixes are the log-line assertions in `WeightSyncTest` and `WellnessSyncWeightTest`, which guard against a future weight leak in the logs, and confirming the unexplained `.env.example` deletion before committing. I did not check: the `.env.example` contents (blocked by a permission rule), the AC12.1 responsive layout (manual check), and whether build step 1 confirmed the real Garmin weight endpoint and response shape (the spec has no note about it).

---

## Resolution (after review)

- **[Minor] Missing assertions: fixed.**
  - `WeightSyncTest` now asserts the success and stopped log lines, and that no weight or date reaches the log.
  - The AC2.7 test in `WellnessSyncWeightTest` asserts `Weight refresh failed unexpectedly: IllegalStateException` and that the exception message is not logged.
  - The AC2.1 test now covers "not due", `Unavailable`, `KeyRejected` and `RateLimited`. It checks that the wellness fetch ran each time and the weight fetch never did.
  - `/api/weight?days=90` is now in `PersonRoutesTest.perPersonRoutes`, so the 404 for a person who isn't configured and the unknown-person check now cover it.
  - The AC2.7 running-flag and `/api/sync` clauses get no separate test. The step's exception is caught inside `WellnessSync.contained`, so `refreshIfDue` returns normally, and that is what the test now shows. The flag is cleared in `BackgroundSync`'s existing `finally`.
  - The shared log capture lives in `testsupport/Logs.kt`.
- **[Minor] `.env.example`: not part of 032.** It is an uncommitted local edit made before this feature, which removes the old Strava keys left over from 021. It stays out of the 032 commit.
- **[Nit] Null or missing `summaryDate`: fixed.** It is now `String? = null` and that day is skipped, which a new case in `GarminWeightSourceTest` covers.
- **[Nit] Test file layout: kept as is.** The service request test and the shell flip test live in `weight-page.spec.ts`, which gives the same coverage the spec's separate files would.
- **Responsive layout (AC12.1): checked by hand** with a local mock API and invented data, at 1280 px, 375 px and 360 px. Nothing scrolls sideways, and the list sits beside the chart from 768 px up and below it on smaller screens. The check led to two fixes. On phones the range buttons now share the row, so their labels no longer wrap ("1 / week"). The "in progress" label now sits under the dates, so the change value stays on the same line. The same check found that ECharts' `ScatterChart` was not registered (`shared/chart/echarts-setup.ts`), which left the chart blank in the browser. Unit tests stub the chart, so they could not catch this.
- **Real Garmin response shape: partly verified** (see the build note at the end of `specs.md`):
  - One real call confirmed the endpoint, the auth, a 121-day range in one call, and the top-level `dailyWeightSummaries` key.
  - The account had no weigh-ins in that window, so the per-day fields and units (grams, `timestampGMT` in milliseconds) are still assumptions.
