# Spec: Sick day prompt

**Feature ID:** 026 · **Status:** Approved · **Intent:** [intent.md](./intent.md) · **Date:** 2026-12-11

## Summary
The backend marks a day as "looks sick" when Recovery is under 40 %, resting HR is at least 5 bpm above its 30-day baseline and HRV is at least 15 % below its 30-day baseline. These are the same baselines Recovery % uses (020). `GET /api/rings/history` gains a per-day `sick` mark and a `sickPromptDate`. A new `POST /api/rings/sick-days` stores a Yes, No or dismissed answer per person. On the Recovery page, each marked day gets a soft, dark red band behind it in the Sleep, Recovery and Strain graphs, with "Sick?" or "Sick" in the tooltip. A small banner above the graphs asks "Are you sick?" about the most recent flagged day in the last 3 days. A Yes also marks the run of flagged days just before it. No number on the page changes.

## Requirements
| ID | Requirement | Priority |
|---|---|---|
| R1 | A pure rule flags a day only when Recovery (shown %) < 40, resting HR ≥ 30-day baseline + 5 bpm and HRV ≤ 30-day baseline − 15 %. A day missing any input is never flagged | Must |
| R2 | Answers (yes, no, dismissed) are stored per person and date in the person's own database. One answer per date, never changed, pruned with the ring data | Must |
| R3 | `GET /api/rings/history` adds `sick` per day (`"possible"`, `"confirmed"` or `null`) and `sickPromptDate` (the day to ask about, or `null`) | Must |
| R4 | `POST /api/rings/sick-days` saves an answer for the day being asked about only. A Yes also covers the run of flagged, unanswered days just before it. It is XSRF-protected and validates its input | Must |
| R5 | Each day with a `sick` mark gets a soft, darker red band behind it in all three Recovery graphs | Must |
| R6 | Hovering a marked day shows "Sick?" (`possible`) or "Sick" (`confirmed`) in the tooltip | Must |
| R7 | The Recovery page shows a banner "Are you sick?" with Yes, No and a cross when `sickPromptDate` is set, and handles saving, error and done states | Must |
| R8 | Flags and answers are per person (`X-Person`). Neither person sees the other's | Must |
| R9 | Recovery %, the other numbers, `GET /api/rings`, the 015 wellness card and the Performance page don't change | Must |

## Acceptance criteria

**Conventions.** `today` = `LocalDate.now(clock.withZone(zone))` (server zone, as in 020 and 023). Day D is Garmin's local `calendarDate`, used as-is. "Baseline" = `RingsCalculator.baseline(D)`, the mean of the values on D−30 .. D−1 that exist, with at least 3 values, otherwise null. This is the same baseline Recovery uses (020 R5). The "ask window" is `today − 2 .. today`. All test numbers are invented.

### R1 — Sick-day rule
- **AC1.1** Given `recoveryPercent` 39, resting HR 55 with baseline 50.0, and HRV 51.0 with baseline 60.0, when `SickDays.matches(recoveryPercent, restingHr, restingHrBaseline, hrv, hrvBaseline)` runs, then it returns `true`. All three thresholds are inclusive: +5.0 bpm and −15.0 % exactly count.
- **AC1.2** Given AC1.1's inputs with one change, then it returns `false`: `recoveryPercent` 40, or resting HR 55 with baseline 50.1 (+4.9), or HRV 51.1 with baseline 60.0 (−14.8 %).
- **AC1.3** The comparisons are `recoveryPercent < 40`, `restingHr − restingHrBaseline >= 5.0` and `(hrv − hrvBaseline) / hrvBaseline <= −0.15`, the same form as 015's `WellnessSeries`. `recoveryPercent` is `roundHalfUpToInt(recovery(D))`, the number the page shows. Given unrounded recovery 39.5 (shown 40), D is not flagged. Given 39.49 (shown 39), it is.
- **AC1.4** `RingsCalculator.looksSick(D)` is `false` when any of these holds: no resting HR on D, no HRV on D, a resting HR baseline with fewer than 3 values, an HRV baseline with fewer than 3 values, or `recovery(D)` is null. A missing sleep doesn't block a flag (Recovery then uses HRV and resting HR, per 020 AC5.2).
- **AC1.5** Given stored days D−3, D−2 and D−1 with resting HR 50 / HRV 60.0, and D with resting HR 55 / HRV 51.0 and no sleep, then `recovery(D)` = 8.8 (shown 9) and `looksSick(D)` is `true`. This goes through the real calculator path.
- **AC1.6** The baseline is the 30-day one, not 015's 7-day one. Given baseline values only on D−20, D−15 and D−10, then D (as in AC1.5) is flagged. Given them only on D−33, D−32 and D−31, then D is not flagged (no baseline).

### R2 — Stored answers
- **AC2.1** At startup each person's database gets the table `sick_days (date TEXT PRIMARY KEY, answer TEXT NOT NULL)` via `SchemaUtils.create`. Existing tables and rows are unchanged.
- **AC2.2** `insertIfAbsent(D, YES)` stores the row and returns `true`. A second call for D with any answer returns `false`, and the stored answer stays `YES` (decision 7).
- **AC2.3** `findBetween(from, to)` returns only dates in `from..to`, as `YES`, `NO` or `DISMISSED`. A row with any other stored text is skipped.
- **AC2.4** Given a rings refresh that finishes with no failure, then `sick_days` rows dated before `today − 92` (`RingsPolicy.RETENTION_DAYS`) are deleted, together with `ring_days`. Given a refresh that stopped on a failure, then nothing is pruned (as `ring_days` today).
- **AC2.5** Only the date and the answer are stored. There is no timestamp and no copy of HR, HRV or Recovery values.

### R3 — `GET /api/rings/history` additions
- **AC3.1** Each day's `sick` is set by this table, with the stored answer A and `looksSick(D)` = L:

  | A | L | `sick` |
  |---|---|---|
  | `YES` | any | `"confirmed"` |
  | `NO` | any | `null` |
  | `DISMISSED` or none | true | `"possible"` |
  | `DISMISSED` or none | false | `null` |

- **AC3.2** `sickPromptDate` is the latest D in the ask window with `looksSick(D)`, if D has no stored answer. Otherwise it is `null`. Test cases:
  - flagged on today − 1 and today − 3, no answers → `today − 1`
  - flagged only on today − 3 → `null` (its band still shows as `"possible"`)
  - flagged on today (answered `NO`) and today − 1 (unanswered) → `null`, because only the most recent flagged day is asked about
  - flagged only on today − 2, unanswered → `today − 2`
  - flagged today, answered `DISMISSED` → `null`
- **AC3.3** For the same cache, `sickPromptDate` is the same for `days=7`, `30` and `90`.
- **AC3.4** Given the person has no Garmin key, then every `sick` is `null` and `sickPromptDate` is `null`.
- **AC3.5** The JSON shape is exactly as in the Backend API section: `sick` is the last key of each day, and `sickPromptDate` follows `days`. Both keys are always present (`null`, not missing).
- **AC3.6** The service reads `sick_days` for `first .. today` only. The wellness and ring reads are unchanged (023 AC5.10). No Garmin or other outbound request is made.

### R4 — `POST /api/rings/sick-days`
- **AC4.1** Given `sickPromptDate` is D, a valid XSRF header and the body `{"date":"D","answer":"yes"}`, then the response is 204 with no body and `YES` is stored for D. The next history response has D `sick: "confirmed"` and `sickPromptDate: null`.
- **AC4.2** The same with `"answer":"no"` → 204, and then D has `sick: null` (band removed, decision 3).
- **AC4.3** The same with `"answer":"dismissed"` → 204, and then D has `sick: "possible"` and `sickPromptDate: null` (decision 5).
- **AC4.4** Given `date` isn't the current `sickPromptDate`, then the response is 409 `{"error":"sick_day_not_asked","message":"This day is not being asked about."}` and nothing is stored. That covers: the prompt is `null`, the day isn't flagged, the day is outside the ask window, the day already has an answer, or the person has no Garmin key.
- **AC4.5** Given a body that isn't JSON, lacks `date` or `answer`, has a `date` that isn't `YYYY-MM-DD`, or has an `answer` that isn't exactly `yes`, `no` or `dismissed`, then the response is 400 `{"error":"invalid_sick_answer","message":"date must be YYYY-MM-DD and answer yes, no or dismissed."}` and nothing is stored. Ktor's `call.receive` exceptions are caught in the route, so a bad body never reaches `StatusPages` (which would answer 500).
- **AC4.6** Given no `X-XSRF-TOKEN` header, or one that doesn't match the cookie, then the response is 403 `xsrf_invalid` (existing) and nothing is stored. Checks run in this order: XSRF, then input (400), then the service (409 / 204).
- **AC4.7** Given two valid answers for D, then the first gets 204 and the second gets 409, and the stored answer is the first. A race between two requests is settled by `insertIfAbsent` returning `false` → 409.
- **AC4.9** (decision 8) Given `sickPromptDate` is D, D−1 and D−2 flagged and unanswered, D−3 not flagged and D−4 flagged, when Yes is posted for D, then D, D−1 and D−2 are stored `YES` and D−4 is untouched (still `"possible"`). The run walks back from D−1 while the day is flagged and has no stored answer. It stops at the first day that isn't flagged or already has an answer, and never goes before `today − 89` (the 90-day graph's first day).
- **AC4.10** Given the same days, when No or the cross is posted for D, then only D is stored. D−1 and D−2 stay `"possible"`.
- **AC4.8** The endpoint makes no outbound request. It adds no log line. The date and answer travel in the body, so `CallLogging` (method and path) never records them.

### R5 — Band in the graphs
- **AC5.1** Each of `buildSleepHistoryOptions`, `buildRecoveryHistoryOptions` and `buildStrainHistoryOptions` gives its single series a `markArea` of `{ silent: true, itemStyle: { color: palette.sickBand }, data }`. `data` holds one pair `[{ xAxis: formatDayMonth(day.date) }, { xAxis: formatDayMonth(day.date) }]` per day whose `sick` is not `null`, in date order. With no marked day, `data` is `[]`.
- **AC5.2** `palette.sickBand` is `'rgba(140, 20, 35, 0.4)'`, a dark, muted red that is distinct from `recoveryRed` (`#ff0026`) and `worse` (`#ff6b4a`). `palette.spec.ts` lists it.
- **AC5.3** Each graph still has exactly one data series and no legend (023 AC7.4). *Build change:* on a line series ECharts draws a one-day `markArea` with no width (checked in the browser), so the Sleep and Strain graphs carry the band on a second, empty, silent `bar` series (`data: []`), whose `markArea` spans the day's column. The Recovery bars keep it on their own series. The x-axis gets `axisTick: { show: false, interval: 0 }`, because a band snaps to ticks and at 90 days ECharts thins them, which made a one-day band about 3 days wide. `MarkAreaComponent` is registered in `shared/chart/echarts-setup.ts`. It was missing, so no `markArea` had ever been drawn, including 013's drift zones (013 AC7.2), which now show too.
- **AC5.4** Manual check, at 7, 30 and 90 days, at 360 px and at 1280 px: a single marked day's band fills that day's whole column, from the top to the bottom of the plot area, behind the line or bar. Red Recovery bars stay clearly visible on top of it. Consecutive marked days read as one wider band. The look is "softer, darker" than the red zone.

### R6 — Tooltip
- **AC6.1** New pure `historyTooltip(metric, day)` returns `formatShortDate(day.date) + '<br/>' + historyTooltipLine(metric, day)`, plus `'<br/>Sick?'` when `sick` is `"possible"` or `'<br/>Sick'` when it is `"confirmed"`. Example: `Thu 10 Dec<br/>Recovery 12% (red)<br/>Sick?`. The axis-tooltip formatter of all three graphs uses it.
- **AC6.2** Given a marked day whose value for that graph is `null`, then the tooltip still shows, for example `Thu 10 Dec<br/>Strain no data<br/>Sick?`.
- **AC6.3** The tooltip is built from dates, numbers and fixed words only.

### R7 — "Are you sick?" banner
- **AC7.1** Given a loaded response with `sickPromptDate: "2026-12-10"`, then between the range picker and the three cards there is a `<section class="notice sick-prompt" aria-labelledby="sick-question">` with:
  - `<p id="sick-question">Are you sick?</p>`
  - the line `Thu 10 Dec: low recovery, resting HR up, HRV down.` (`formatShortDate`)
  - a `Yes` button and a `No` button
  - a cross button showing `×`, with `aria-label="Dismiss without answering"`, at the top-right

  All are `type="button"`.
- **AC7.2** Given `sickPromptDate: null`, or the page is in the loading or error state, then no banner is rendered.
- **AC7.3** When `Yes`, `No` or the cross is clicked, then `POST /api/rings/sick-days` is sent with the body `{"date":"2026-12-10","answer":"yes"}`, `"no"` or `"dismissed"`. All three buttons are `disabled` until it settles.
- **AC7.4** Given a 204 or a 409, then the banner is removed at once and a quiet reload `GET /api/rings/history?days=<current range>` is sent. The graphs stay visible during it (no loading state), then show the new marks. If that reload fails, the current graphs stay (023 AC9.5 pattern).
- **AC7.5** Given any other failure (403, 500 or a network error), then the banner stays, the buttons are enabled again and a `role="alert"` line reads `Couldn't save your answer.`. Clicking again retries.
- **AC7.6** Given `/` (Performance), then no banner and no band appear, and no request goes to `/api/rings/sick-days` or `/api/rings/history`. The existing Performance specs pass unchanged.
- **AC7.7** Given a range change, then the banner is hidden while loading, and shows again after the load if `sickPromptDate` is still set.
- **AC7.8** Nothing is written to `localStorage` or `sessionStorage`. The "answered" state lives in a component signal, and the server holds the answer.
- **AC7.9** Look (manual): the banner uses the existing `.notice` style. Each button is at least 44 × 44 px and has the global focus ring. At 360 px the banner fits without horizontal scroll.

### R8 — Per person
- **AC8.1** Given an answer posted with `X-Person: marina`, then it is stored only in Marina's database. Ricardo's history is unchanged. Flags are computed from each person's own cache. Tested with different stored values per person.
- **AC8.2** Given `X-Person: marina` and Marina isn't configured, then `POST /api/rings/sick-days` gets the existing 404 `person_not_configured`.
- **AC8.3** Given the person switch is flipped on `/recovery`, then the page is recreated (023 AC10.1). The banner and its "answered" state reset, and the next history request carries the new `X-Person`. The POST carries the current `X-Person` through the existing interceptor.

### R9 — Nothing else changes
- **AC9.1** For the same cache, `GET /api/rings` is byte-identical with and without stored answers and flagged days.
- **AC9.2** For the same cache, every day's `sleepPercent`, `recoveryPercent`, `recoveryZone` and `strain` in `GET /api/rings/history` are identical with and without stored answers. Test: seed once, read, insert answers, read again, compare those four fields.
- **AC9.3** `RingsCalculator.recovery`, `sleepPerformance`, `baseline` and `zoneOf`, and 020's constants in `RingsPolicy`, are unchanged (checked in review on the diff).
- **AC9.4** `GET /api/wellness` (015) is unchanged. Its 7-day flags are neither reused nor changed.

## Traceability
| Success criterion (intent) | Covered by |
|---|---|
| S1 flagged only when all three thresholds hold | R1 (AC1.1–AC1.3, AC1.5), R3 (AC3.1) |
| S2 missing resting HR or HRV is never flagged | R1 (AC1.4) |
| S3 soft, darker red band in Sleep, Recovery and Strain | R3 (AC3.1), R5 |
| S4 hover shows "Sick?" or "Sick" | R6, R3 (AC3.1) |
| S5 "Are you sick?" with Yes, No and a cross | R7 (AC7.1, AC7.3), R4 |
| S6 same for Ricardo and Marina, own data only | R8, R2 (AC2.1) |
| S7 Recovery % and other numbers unchanged | R9 |
| Decision 1: Recovery page only, banner above the graphs | R7 (AC7.1, AC7.6) |
| Decision 2: most recent flagged day, within the last 3 days | R3 (AC3.2) |
| Decision 3: No removes the band, Yes keeps it as "Sick" | R3 (AC3.1), R4 (AC4.1, AC4.2) |
| Decision 4: answers saved per person on the server | R2, R4, R8 |
| Decision 5: cross hides the question for good, band stays "Sick?" | R4 (AC4.3), R3 (AC3.1, AC3.2) |
| Decision 6: "Sick?" before an answer, "Sick" after Yes | R6 (AC6.1) |
| Decision 7: answer can't be changed | R2 (AC2.2), R4 (AC4.4, AC4.7) |
| Decision 8: Yes covers the run of flagged days before it | R4 (AC4.9, AC4.10) |
| Assumption: 30-day baseline, as Recovery | R1 (AC1.6) |
| Assumption: inclusive thresholds | R1 (AC1.1, AC1.2) |
| Assumption: answered days aren't asked again | R3 (AC3.2), R4 (AC4.4) |
| Non-goals: no calculation change, Performance untouched | R9, R7 (AC7.6) |

## Design

### Data from Strava
None. No Strava endpoint, scope, token or activity is used (Strava was removed in 021).

### Data from Garmin
No new call and no schedule change. The rule reads only what 015 and 020 already cache: `wellness_days` (resting HR, HRV) and `ring_days` (sleep, strain, for Recovery's sleep component). Both endpoints read SQLite only, so no pagination or caching changes are needed. Garmin errors stay as they are: 401/403 → one retry with a fresh token, then `KeyRejected`; 429 → `retryAfter`; network → stop. When the cache is behind after a 429 or a rejected key, flags are computed on what's cached. A day not synced yet has no HRV, so it isn't flagged (AC1.4).

### Domain model & logic
- **`domain/rings/RingsPolicy.kt`**: add `SICK_RECOVERY_BELOW = 40`, `SICK_RHR_RISE_BPM = 5.0`, `SICK_HRV_DROP_FRACTION = 0.15` and `SICK_ASK_DAYS = 3L`, with a one-line `// Feature 026` comment. The 020 constants are untouched.
- **New `domain/rings/SickDays.kt`** (pure):
  - `enum class SickAnswer { YES, NO, DISMISSED }`, `enum class SickMark { POSSIBLE, CONFIRMED }`, `enum class SickAnswerResult { SAVED, NOT_ASKED }`.
  - `object SickDays`:
    - `matches(recoveryPercent: Int, restingHr: Double, restingHrBaseline: Double, hrv: Double, hrvBaseline: Double): Boolean` (AC1.1–AC1.3)
    - `mark(looksSick: Boolean, answer: SickAnswer?): SickMark?` (AC3.1 table)
    - `promptDate(today: LocalDate, looksSick: (LocalDate) -> Boolean, answers: Map<LocalDate, SickAnswer>): LocalDate?` (AC3.2: `(0 until SICK_ASK_DAYS).map(today::minusDays).firstOrNull(looksSick)?.takeIf { it !in answers }`)
    - `runBefore(date: LocalDate, earliest: LocalDate, looksSick: (LocalDate) -> Boolean, answers: Map<LocalDate, SickAnswer>): List<LocalDate>`: the days D−1, D−2, … while flagged, unanswered and `>= earliest` (AC4.9)
- **`RingsCalculator`**: add `fun looksSick(day: LocalDate): Boolean`. It gets `recovery(day)`, the day's resting HR and HRV, and their `baseline(day)`. Any null → `false`. Otherwise it returns `SickDays.matches(roundHalfUpToInt(recovery), …)`. `recovery`, `sleepPerformance`, `baseline` and `zoneOf` don't change.
- **`RingsModels.kt`**: `RingsHistoryDay` gains `val sick: SickMark? = null` as its last field (the default keeps existing call sites compiling). New `data class RingsHistory(val days: List<RingsHistoryDay>, val sickPromptDate: LocalDate?)`.
- **`RingsService`** gains a `sickDays: SickDayRepository` constructor parameter.
  - `history(days)` returns `RingsHistory`. It builds the calculator as today, reads `sickDays.findBetween(first, today)`, maps each day to `copy(sick = SickDays.mark(calc.looksSick(date), answers[date]))`, and sets `sickPromptDate = SickDays.promptDate(today, calc::looksSick, answers)`. Not configured → all-null days and `null`.
  - New `suspend fun answerSick(date: LocalDate, answer: SickAnswer): SickAnswerResult`. It returns `NOT_ASKED` when not configured. Otherwise it builds the calculator for `first = today − 89` (reads `first − 31 .. today`, as `history(90)`), reads answers for `first .. today`, and returns `NOT_ASKED` unless `promptDate(...) == date`. It returns `NOT_ASKED` if `sickDays.insertIfAbsent(date, answer)` is `false`. On a Yes it then calls `insertIfAbsent(d, YES)` for each day of `runBefore(date, first, …)` (AC4.9), and returns `SAVED`.
- **`RingsSync`** gains a last parameter `sickDays: SickDayRepository? = null`. Right after `repo.pruneBefore(cutoff)` it calls `sickDays?.pruneBefore(cutoff)` with the same cutoff and the same "no failure" guard (AC2.4).
- Units: bpm, ms, and integer %. There are no metres, pace or GPS. Dates are Garmin's `calendarDate`. The ask window is 3 calendar dates ending on the server-zone `today`, so a DST change doesn't matter.

### Persistence
- `persistence/Tables.kt`: new `object SickDaysTable : Table("sick_days") { date = text("date"); answer = text("answer"); primaryKey(date) }`.
- `persistence/DatabaseFactory.kt`: add `SickDaysTable` to `SchemaUtils.create`. It's a new table, so `addColumnIfMissing` isn't needed and there's no migration.
- New port `domain/ports/SickDayRepository.kt`: `findBetween(from, to): Map<LocalDate, SickAnswer>`, `insertIfAbsent(date, answer): Boolean` and `pruneBefore(date)`.
- New `persistence/ExposedSickDayRepository.kt`. `insertIfAbsent` uses Exposed `insertIgnore` and returns `insertedCount == 1`. Answers are stored as the enum name (`YES`, `NO`, `DISMISSED`). Dates are ISO strings, as in `ring_days`.
- `PersonStack.kt`: `PersonStores` gains `val sickDays = ExposedSickDayRepository(database)`. It's passed to `RingsService(..., stores.sickDays)` and to `RingsSync(..., sickDays = stores.sickDays)`. Each person's own file (019).

### Backend API

**`GET /api/rings/history?days=<7|30|90>`** (changed, additive). `X-Person` selects the person. There's no other auth (home network, as every route since 021).

Response 200 (exact; example `days=7`, today 2026-12-11):
```json
{
  "days": [
    { "date": "2026-12-05", "sleepPercent": 88, "recoveryPercent": 71, "recoveryZone": "green", "strain": 11.2, "sick": null },
    { "date": "2026-12-06", "sleepPercent": 92, "recoveryPercent": 64, "recoveryZone": "yellow", "strain": 14.8, "sick": null },
    { "date": "2026-12-07", "sleepPercent": 70, "recoveryPercent": 22, "recoveryZone": "red", "strain": 6.1, "sick": "confirmed" },
    { "date": "2026-12-08", "sleepPercent": 75, "recoveryPercent": 18, "recoveryZone": "red", "strain": 3.4, "sick": "possible" },
    { "date": "2026-12-09", "sleepPercent": 81, "recoveryPercent": 31, "recoveryZone": "red", "strain": 4.0, "sick": null },
    { "date": "2026-12-10", "sleepPercent": 64, "recoveryPercent": 12, "recoveryZone": "red", "strain": null, "sick": "possible" },
    { "date": "2026-12-11", "sleepPercent": null, "recoveryPercent": null, "recoveryZone": null, "strain": 2.3, "sick": null }
  ],
  "sickPromptDate": "2026-12-10"
}
```
Types:
- The 023 fields don't change.
- `sick`: `"possible"` (band, "Sick?") · `"confirmed"` (band, "Sick") · `null` (no band).
- `sickPromptDate`: ISO date `YYYY-MM-DD` within `today − 2 .. today`, or `null`.

Errors are unchanged: 400 `invalid_days`, 404 `person_not_configured`, 500 `internal_error`.

**`POST /api/rings/sick-days`** (new). `X-Person` selects the person. The `X-XSRF-TOKEN` header must match the `XSRF-TOKEN` cookie (`hasValidXsrfToken()`, as `POST /api/sync`).

Request body (JSON, exact):
```json
{ "date": "2026-12-10", "answer": "yes" }
```
- `date`: ISO date string `YYYY-MM-DD`.
- `answer`: `"yes" | "no" | "dismissed"` (lowercase, exact).

Response: **204 No Content**, empty body.

Errors (`{"error","message"}`):
- 403 `xsrf_invalid`: "Request could not be verified. Reload the page." (existing)
- 400 `invalid_sick_answer`: "date must be YYYY-MM-DD and answer yes, no or dismissed." (new `ErrorResponse.INVALID_SICK_ANSWER`)
- 409 `sick_day_not_asked`: "This day is not being asked about." (new `ErrorResponse.SICK_DAY_NOT_ASKED`)
- 404 `person_not_configured` (existing)
- 500 `internal_error` (existing)

Files:
- `api/RingsDtos.kt`: `RingsHistoryDayDto` gets `val sick: String?` last. `RingsHistoryResponse` gets `val sickPromptDate: String?` after `days`. New `@Serializable data class SickDayAnswerRequest(val date: String, val answer: String)`.
- `api/RingsMappers.kt`: `RingsHistory.toHistoryDto()` (replaces `List<RingsHistoryDay>.toHistoryDto()`). `sick` is `mark?.name?.lowercase()`.
- `api/RingsRoutes.kt`: `post("/api/rings/sick-days")` follows AC4.6's order. A small private `parseSickAnswer(request): Pair<LocalDate, SickAnswer>?` does the parsing, so the route stays thin.

### Frontend (Angular)
- **Route / page:** no new route. Only `/recovery` (`features/recovery/`) changes.
- **`core/api/rings.models.ts`:** add `export type SickMark = 'possible' | 'confirmed'` and `export type SickAnswer = 'yes' | 'no' | 'dismissed'`. `RingsHistoryDay` gets `sick: SickMark | null`, and `RingsHistoryResponse` gets `sickPromptDate: string | null`. `isRingsHistoryResponse` stays the same light check. The backend always sends both keys.
- **`core/api/rings.service.ts`:** add `answerSick(date: string, answer: SickAnswer): Observable<unknown>` → `POST /api/rings/sick-days` with body `{ date, answer }`. Angular's existing `withXsrfConfiguration` adds the header.
- **`features/recovery/recovery-history.options.ts`:**
  - `sickBands(days)` builds AC5.1's `markArea`, added to the `line()` helper's output and to the Recovery bar series.
  - `historyTooltip(metric, day)` (AC6.1) is exported and used by `frame()`'s formatter.
  - `const SICK_TEXT: Record<SickMark, string> = { possible: 'Sick?', confirmed: 'Sick' }`.
- **`shared/chart/palette.ts`:** add `sickBand: 'rgba(140, 20, 35, 0.4)'` with the comment `// The sick-day band (feature 026): a muted dark red behind the day.`
- **`features/recovery/recovery-page.ts`:**
  - The `loaded` state carries `sickPromptDate` next to `days`.
  - New signals: `answered = signal<string | null>(null)`, `saving = signal(false)` and `answerFailed = signal(false)`.
  - `prompt = computed(...)` → `{ date, label: formatShortDate(date) } | null`. It is null unless the state is loaded, `sickPromptDate` is set and it isn't `answered()`.
  - `answer(value: SickAnswer)` sets `saving` and clears `answerFailed`, then calls `answerSick(...)` with `takeUntilDestroyed(destroyRef)`.
    - On success, or an `HttpErrorResponse` with status 409: `answered.set(date)`, `saving.set(false)` and `loads.next(range())` (the existing quiet path, no loading state).
    - Otherwise: `saving.set(false)` and `answerFailed.set(true)`.
- **`features/recovery/recovery-page.html`:** in `@case ('loaded')`, before `.cards`: `@if (prompt(); as prompt) { <section class="notice sick-prompt" ...> }` as in AC7.1 and AC7.5. It's inline in the page: there is no new component, because it is one small block with one action.
- **`features/recovery/recovery-page.scss`:** `.sick-prompt` uses `position: relative`. The cross is absolutely positioned at the top-right. The buttons are at least 44 px high and use existing tokens only (Yes / No styled like `.retry`, the cross transparent with `--color-text-muted`).
- **States:**
  - Page: loading (spinner, no banner) · error with Retry (no banner) · per-graph empty (023, no chart so no band in that card) · normal (graphs with bands, plus the banner if asked).
  - Banner: hidden · asking · saving (buttons disabled) · save failed (alert line, buttons enabled) · done (removed, quiet reload).
- **Chart:** unchanged axes and series (023). Each series gains a `markArea` band per marked day (category x, whole plot height) and a tooltip line `Sick?` or `Sick`.

### Files expected to change
**Backend (new)**
- `backend/src/main/kotlin/app/stravadashboard/domain/rings/SickDays.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/ports/SickDayRepository.kt`
- `backend/src/main/kotlin/app/stravadashboard/persistence/ExposedSickDayRepository.kt`
- Tests: `backend/src/test/kotlin/app/stravadashboard/domain/rings/SickDaysTest.kt`, `backend/src/test/kotlin/app/stravadashboard/persistence/ExposedSickDayRepositoryTest.kt`

**Backend (edited)**
- `backend/src/main/kotlin/app/stravadashboard/domain/rings/RingsPolicy.kt`, `RingsModels.kt`, `RingsCalculator.kt`, `RingsService.kt`, `RingsSync.kt`
- `backend/src/main/kotlin/app/stravadashboard/persistence/Tables.kt`, `DatabaseFactory.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/RingsDtos.kt`, `RingsMappers.kt`, `RingsRoutes.kt`, `ErrorResponse.kt`
- `backend/src/main/kotlin/app/stravadashboard/PersonStack.kt`
- Tests: `RingsCalculatorTest.kt`, `RingsServiceTest.kt` (`.days.first()`, extra repo), `RingsSyncTest.kt`, `RingsRoutesTest.kt` (history strings gain `"sick":null` and `"sickPromptDate":null`, plus the new POST tests), `PersonIsolationTest.kt`

**Frontend (edited)**
- `frontend/src/app/core/api/rings.models.ts`, `rings.service.ts`
- `frontend/src/app/features/recovery/recovery-history.options.ts`, `recovery-history.options.spec.ts`
- `frontend/src/app/features/recovery/recovery-page.ts`, `.html`, `.scss`, `recovery-page.spec.ts`
- `frontend/src/app/shared/chart/palette.ts`, `palette.spec.ts`
- `frontend/src/app/testing/rings-history-fixtures.ts` (`sick: null` default, plus a response helper with `sickPromptDate`)

No Performance page, rings section, wellness or weekly-summary file changes.

## Edge cases
| Case | Expected behaviour |
|---|---|
| No activities / no data in range / new user | No flags (no HRV or fewer than 3 baseline values), no banner. Graphs as in 023 |
| No Garmin key | All `sick` null, `sickPromptDate` null. A POST gets 409 |
| Manual activity (no GPS) / activity without HR | Not relevant: no activity data is read |
| Day without resting HR or without HRV | Never flagged (S2, AC1.4) |
| Day without sleep | Can be flagged. Recovery uses HRV and resting HR only (020) |
| Fewer than 3 baseline values in D−30 .. D−1 | Not flagged |
| Today not synced yet (early morning) | Today isn't flagged. Yesterday or the day before may be asked about |
| Several consecutive flagged days | All banded. Only the latest within the ask window is asked about. A Yes marks the whole run "Sick". No or the cross leave the earlier days "Sick?" |
| Flagged day older than today − 2 | Banded "Sick?", never asked about (decision 2) |
| Answered Yes, then a Garmin re-fetch changes that day so it no longer matches | Still "Sick". The answer wins (AC3.1, see Risks) |
| Dismissed or unanswered, then the day no longer matches | Band disappears |
| Page left open past midnight, or answered on another device | The POST gets 409. The banner hides and the page reloads with the current prompt |
| Double click on Yes | Buttons are disabled while saving. A second request would get 409 anyway |
| Range change while the banner shows | The banner hides during loading and comes back after the load |
| Person flip while saving | The page is recreated and the subscription is cancelled. If the server already saved, the reloaded history shows it |
| Graph with all values null (empty card) | No chart, so no band in that card. The other cards show bands |
| Lone marked day at 90 days on 360 px | Band about 3 px wide, still visible (manual, AC5.4) |
| Time zones / DST | Garmin `calendarDate`, one entry per date. `today` and the ask window use the server zone |
| Units | bpm, ms and integer %. No metres, pace or GPS |
| Answers older than 92 days | Pruned with `ring_days` after a successful refresh. Never shown anyway (90-day maximum range) |

## Privacy
- **Data fields & sensitivity:** a new per-person, per-date answer (`YES`, `NO` or `DISMISSED`). "Was sick" is health data (GDPR Art. 9). The flag is derived from resting HR, HRV and Recovery, which are already health data from 015 and 020. No location, GPS or raw HR series.
- **Storage & retention:** `sick_days (date, answer)` in each person's own SQLite file, with no timestamp. It is pruned with `ring_days` at 92 days. Flags aren't stored: they're computed on each request. The browser keeps the response in memory only, with nothing in `localStorage` or `sessionStorage`.
- **Scopes:** no Strava scopes. No new Garmin call. The existing per-person key is unchanged and unused by this feature.
- **Applicable privacy-check items:**
  - 1 ✅ No secrets. Fixtures are invented.
  - 2 ✅ The Garmin key is untouched and never sent to the browser.
  - 3 n/a No new token use.
  - 4 n/a No OAuth.
  - 5 ✅ No Strava scopes.
  - 6 ✅ Only date and answer are stored. The response adds only `sick` and `sickPromptDate`.
  - 7 n/a No GPS.
  - 8 ✅ No new log line. Date and answer are in the POST body, not the URL, so `CallLogging` doesn't record them. No `console` output.
  - 9 ✅ No client logging change.
  - 10 ✅ Fixed error texts. A bad body gives 400, not a stack trace (AC4.5).
  - 11 ⚠ Existing: no login since 021, served on the home network only. The new write endpoint can only answer the day currently being asked about (AC4.4).
  - 12 n/a No session cookie. The XSRF cookie is unchanged.
  - 13 ✅ Banner and tooltip use fixed words, dates and numbers. No `[innerHTML]`. The ECharts formatter builds HTML from no user text.
  - 14 ✅ State change is a POST with double-submit XSRF (`hasValidXsrfToken`), as `POST /api/sync`.
  - 15 ✅ Only the fields the UI needs. Same origin, no CORS.
  - 16 ✅ No third party.
  - 17 ✅ No Strava data.
  - 18 ❌ Existing gap: no in-app delete. Answers age out at 92 days, or delete the person's DB file.
  - 19 n/a
  - 20 ✅ DB backups already count as personal data. They now also hold sick-day answers.
  - 21 ✅ Invented fixtures only.

## Test plan
| AC | Test type | Test name |
|---|---|---|
| AC1.1–AC1.3 | backend unit (`SickDays`) | `R1 - flags at inclusive thresholds`, `R1 - each threshold just missed is not flagged`, `R1 - uses the shown recovery percent` |
| AC1.4 | backend unit (`RingsCalculator`) | `R1 - missing resting HR, HRV, baseline or recovery is never flagged` |
| AC1.5 | backend unit (`RingsCalculator`) | `R1 - stored days that look sick are flagged` |
| AC1.6 | backend unit (`RingsCalculator`) | `R1 - uses the 30-day baseline not the 7-day one` |
| AC2.1 | backend persistence | `R2 - sick_days table added without changing existing rows` |
| AC2.2, AC2.3, AC2.5 | backend persistence | `R2 - one answer per date and never overwritten`, `R2 - finds answers in range` |
| AC2.4 | backend unit (`RingsSync` + fakes) | `R2 - sick answers pruned with ring days`, `R2 - nothing pruned after a failed refresh` |
| AC3.1 | backend unit (`SickDays.mark`) | `R3 - sick mark from answer and flag` |
| AC3.2 | backend unit (`SickDays.promptDate`) | `R3 - asks about the latest flagged day in the last 3 days only if unanswered` |
| AC3.3, AC3.5 | backend route | `R3 - history adds sick and sickPromptDate for every range` |
| AC3.4 | backend route | `R3 - no garmin key gives no flags and no prompt` |
| AC3.6 | backend unit (`RingsService` + spy repos) | `R3 - reads answers for the range only` |
| AC4.1–AC4.3 | backend route | `R4 - yes confirms`, `R4 - no removes the band`, `R4 - dismissed keeps possible and stops asking` |
| AC4.4 | backend route | `R4 - a day not being asked about gives 409` |
| AC4.5 | backend route | `R4 - invalid body gives 400 and stores nothing` |
| AC4.6 | backend route | `R4 - missing xsrf header gives 403` |
| AC4.7 | backend unit (`RingsService` + repo) | `R4 - second answer for a day gives not asked` |
| AC4.8 | backend route | `R4 - sick-day post makes no external calls` |
| AC4.9, AC4.10 | backend unit (`SickDays.runBefore`) + route | `R4 - yes covers the run of flagged days before it`, `R4 - no and dismissed cover the asked day only` |
| AC5.1, AC5.3 | frontend options unit | `R5 - marked days get a band in all three graphs`, `R5 - no marked days gives empty band data` |
| AC5.2 | frontend unit (palette) | `026 R5 - palette has sick band` (+ updated `002 R1` list) |
| AC5.4 | manual at 360 px and 1280 px, 7/30/90 days | `R5 - band fills the day column behind the data` |
| AC6.1–AC6.3 | frontend options unit | `R6 - tooltip shows Sick? or Sick`, `R6 - tooltip on a null value still shows Sick?` |
| AC7.1, AC7.2 | frontend component (`RecoveryPage`) | `R7 - shows sick prompt above the graphs`, `R7 - no prompt when sickPromptDate is null or not loaded` |
| AC7.3 | frontend component | `R7 - yes, no and cross post the answer and disable buttons` |
| AC7.4 | frontend component | `R7 - success or 409 hides the prompt and reloads quietly` |
| AC7.5 | frontend component | `R7 - failed save shows alert and keeps the prompt` |
| AC7.6 | existing Performance specs unchanged | — |
| AC7.7 | frontend component | `R7 - range change hides and restores the prompt` |
| AC7.8 | frontend component | `R7 - answers are not stored in the browser` |
| AC7.9 | manual at 360 px + SCSS review | `R7 - banner look and tap targets` |
| AC8.1, AC8.2 | backend route (`PersonIsolationTest`) | `026 R8 - sick answers follow X-Person`, `026 R8 - post for unconfigured marina gives 404` |
| AC8.3 | frontend component (`RecoveryShell`) | `R8 - flip resets the prompt and uses the new person` |
| AC9.1, AC9.2 | backend route | `R9 - rings and history numbers unchanged by answers` |
| AC9.3 | review of the diff | — |
| AC9.4 | existing 015 route tests | — |

## Out of scope
- Any change to how Recovery %, Sleep % or Strain are calculated.
- Streaks, counts or statistics of sick days.
- Alerts outside the app (push, email, phone).
- Sick-day bands or the question on the Performance page or the 015 wellness card.
- Medical advice or diagnosis. The banner is a prompt only.
- Changing an answer after it's given (decision 7).
- A legend explaining the band.

## Suggested follow-ups
- Let an answer be changed or undone.
- Mention sick days in each chart's `aria-label`, for example "…, 2 days marked sick", for screen readers.
- Show confirmed sick days on the Performance charts.
- In-app "delete my health data" (privacy item 18).

## Risks & decisions to confirm
- **The Recovery < 40 % condition is redundant today (FYI):** with 020's formula, a day with HRV at least 15 % below baseline and resting HR at least 5 bpm above it scores at most about 29 % Recovery. In practice the two HR conditions decide, and many days at 30–39 % will not be flagged. The check is kept as you stated it, and it still matters if the Recovery formula changes. AC1.1–AC1.3 test it directly on the pure rule.
- **"Yes" sticks (please confirm):** a Yes day stays banded "Sick" even if a later Garmin re-fetch changes its values so it no longer matches. Unanswered and dismissed days follow the data. The idea is that your answer is the record.
- **Only the latest flagged day is asked about (decision 2):** a Yes covers the run before it (decision 8). A No or the cross leaves earlier flagged days as "Sick?".
- **Answers are deleted after 92 days (please confirm):** they're pruned with the ring data. The longest graph is 90 days, so they would never be shown after that.
- **Extra line in the banner (please confirm):** besides "Are you sick?", the banner shows "Thu 10 Dec: low recovery, resting HR up, HRV down.", because the question can be about yesterday or the day before. Drop the line if you want only the question.
- **The cross is stored on the server:** dismissing on the phone also hides the question on the laptop (decisions 4 and 5).
- **Band width in ECharts (build check):** `markArea` with the same category at both ends is expected to fill the day's column. Build step: check AC5.4 in the browser on all three graphs. If a line graph draws it narrower, change the band ends in `sickBands` (for example to the day's index ± 0.5) and update the AC5.1 test. AC5.4 is the result that counts.
- **The band colour is a first guess:** `rgba(140, 20, 35, 0.4)` on the dark surface gives about `#46171f`. It's easy to tweak during the manual check.
- **015 and 026 can disagree:** the wellness card's flags use a 7-day baseline, and this feature uses the 30-day one. A day can be "resting HR up" on one card and not banded on Recovery, or the other way round. The intent accepts this.
- **New write endpoint with no login:** it's XSRF-protected, like `POST /api/sync`, and can only answer the day currently being asked about. Anyone on the home network could still answer that day.
