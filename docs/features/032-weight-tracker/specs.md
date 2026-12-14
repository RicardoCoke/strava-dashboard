# Spec: Weight tracker

**Feature ID:** 032 · **Status:** Approved · **Intent:** [intent.md](./intent.md) · **Date:** 2026-12-13

## Summary
The backend fetches weigh-ins from the Garmin Connect Personal API (`/weight-service/weight/range/...`). The fetch is a new step inside the existing wellness refresh (feature 015), which runs on the background sync schedule. It keeps the first weigh-in of each day for 120 days in a new per-person `weight_days` table. A new endpoint, `GET /api/weight?days=7|30|60|90`, returns chart-ready data from the local cache:
- one entry per day, with the weigh-in and a 7-day centred trend
- a 2-week projection band, from a least-squares line over the last 28 days
- Monday–Sunday weekly averages, each with its change against the most recent earlier week that has data

A new "Weight" page (`/weight`, in the side menu) shows the chart with the weekly list beside it, and a "1 week / 30 / 60 / 90 days" range picker (default 90 days).

## Requirements
| ID | Requirement | Priority |
|---|---|---|
| R1 | A Garmin weigh-in source calls the weight range endpoint. It keeps the first valid weigh-in per local date, converts grams to kg, maps every failure to a result value and never logs weights | Must |
| R2 | The weight refresh runs inside the wellness refresh after the rings step. The first run back-fills 121 days and later runs re-fetch the last 7 days. Weigh-ins are stored per person for 120 days. A weight failure never breaks resting HR, HRV, rings or activity sync | Must |
| R3 | The daily series covers the range plus 14 future days. Each past day has its weigh-in and a 7-day centred trend value, with nulls where there's no data | Must |
| R4 | The projection band covers today to today + 14. It is computed from the last 28 days only, so it's the same for every range. It is ± the residual scatter, and it widens with distance | Must |
| R5 | Weekly averages cover each Monday–Sunday week that overlaps the range, newest first. Each week has its average, the change against the most recent earlier week with data, and an in-progress flag for the current week | Must |
| R6 | `GET /api/weight?days=7\|30\|60\|90` returns the exact JSON contract below, per person, from SQLite only | Must |
| R7 | A "Weight" tab at `/weight` is reachable from the side menu and follows the person switch | Must |
| R8 | A range picker has the options 1 week, 30, 60 and 90 days. The default is 90 days, and the choice isn't stored | Must |
| R9 | The chart shows daily weigh-in dots, a trend line and a light green projection band, with a tooltip, an aria label and a footnote | Must |
| R10 | The weekly list shows the average and a signed change, green for lower and red for higher. It shows "no weigh-ins" for empty weeks and "in progress" for the current week | Must |
| R11 | The page has loading, error, empty and normal states, and reloads quietly after a sync | Must |
| R12 | The list sits beside the chart on desktop and below it on mobile, in the 002 dark style | Must |

## Acceptance criteria

**Conventions.** Unless stated otherwise, the examples use today = **2026-12-09 (Wednesday)** and the server zone UTC (`TEST_ZONE`). `rangeStart = today − (days − 1)`. All weights are invented. "Rounded" means half-up (`BigDecimal.HALF_UP`).

### R1: Garmin weigh-in source
- **AC1.1** Given a key and the range 2026-11-10 to 2026-12-09, when `GarminWeightSource.fetch` runs, then it sends exactly one `GET https://personal.connectapi.garmin.com/weight-service/weight/range/2026-11-10/2026-12-09?includeAll=true`. The request has `Authorization: Bearer <token>` (from the existing `GarminConnect` token exchange) and `Accept: application/json`.
- **AC1.2** Given the range 2026-08-11 to 2026-12-09 (121 days), then it sends two calls, oldest first: `…/2026-08-11/2026-11-09` (91 days) and `…/2026-11-10/2026-12-09`. If the first call fails, the second isn't sent and that failure is the result. Entries dated outside a call's own range are dropped.
- **AC1.3** Given a summary with `summaryDate: "2026-12-08"` and `allWeightMetrics` `[{"weight": 82600.0, "timestampGMT": 1796720400000}, {"weight": 82300.0, "timestampGMT": 1796709600000}]`, then the result contains `WeighIn(2026-12-08, Kg(82.3))`. The earliest `timestampGMT` wins, and grams are divided by 1000.
- **AC1.4** These rules apply to messy data:
  - A metric whose `weight` is null, 0 or negative is skipped, and the earliest valid one counts. A date with no valid metric gives no weigh-in.
  - Metrics without a `timestampGMT` sort after those with one. Ties keep the list order.
  - When `allWeightMetrics` is missing or empty, `latestWeight.weight` is used if it's valid.
  - A `summaryDate` that isn't an ISO date is skipped.
  - Other keys (`bmi`, `bodyFat`, `bodyWater`, `boneMass`, `muscleMass`, `visceralFat`, `metabolicAge` and so on) are not declared in the DTO and are ignored.
- **AC1.5** Responses map as follows:
  - A 204 gives `Ok(emptyList())`.
  - A 401 or 403 goes through `GarminConnect`'s existing single retry with a fresh token, then gives `Failed(KeyRejected)`.
  - A 429 with `Retry-After: 120` gives `Failed(RateLimited(now + 120 s))`, or now + 15 min without a usable header (existing `retryAt`).
  - A 404, any other non-2xx, a timeout, a network error, or a body that isn't the expected JSON gives `Failed(Unavailable)`.
- **AC1.6** For every case in AC1.1–AC1.5, the captured logs contain no weight, no date, no URL path or query, no key and no token. On success, the only line is `Garmin Connect returned {} weight days ({} with a weigh-in)`, with counts only.

### R2: Refresh, storage and retention
- **AC2.1** Given `WellnessSync` built with a `WeightSync`, when a wellness refresh succeeds and the rings step returns no retry time, then `WeightSync.refresh(today)` runs once, after the rings step. Given the wellness fetch fails (`KeyRejected`, `RateLimited` or `Unavailable`) or isn't due, then no weight call is made.
- **AC2.2** Given the rings step returned a retry time (429), then the weight step is skipped, and the wellness state is saved with that `retryAfter`, as it is today.
- **AC2.3** `WeightPolicy.fetchRange(lastSuccessAt, today, zone)` works as follows:
  - `lastSuccessAt` null gives `2026-08-11..2026-12-09` (today − 120 to today).
  - `2026-12-08T07:00:00Z` gives `2026-12-02..2026-12-09` (the local date of the last success, minus 6 days).
  - `2026-07-01T07:00:00Z` gives `2026-08-11..2026-12-09` (never earlier than today − 120).
- **AC2.4** Given `Ok`, then these steps run in order:
  1. In one transaction, the stored weigh-ins dated inside the range are replaced by the returned weigh-ins inside the range.
  2. Rows dated before today − 120 (2026-08-11) are deleted.
  3. `weight_state.last_success_at` is set to now.
  4. One info line is logged: `Weight refresh finished: status=OK, weighIns=<count>`.
- **AC2.5** Given a stored weigh-in for 2026-12-05 of 82.9 kg, and a later refresh whose range includes that date returns 82.7 kg for it (edited in Garmin), then the stored value is 82.7. If that refresh returns nothing for 2026-12-05 (deleted in Garmin), the row is gone.
- **AC2.6** Given a weight failure, these outcomes apply:
  - `Failed(RateLimited(until))`: no weight row and no `last_success_at` changes. `refresh` returns `until`, and the wellness state is saved with `retryAfter = until` and `lastStatus = OK`.
  - `Failed(KeyRejected)` or `Failed(Unavailable)`: nothing changes, `refresh` returns null, and the wellness state keeps `lastStatus = OK` and `retryAfter = null`.
  - One info line is logged: `Weight refresh stopped: status=<RATE_LIMITED|KEY_REJECTED|UNAVAILABLE>`.
- **AC2.7** Given `WeightSync.refresh` throws an unexpected exception (not a `CancellationException`), then `WellnessSync` catches it. Only `Weight refresh failed unexpectedly: <ClassName>` is logged, the wellness state stays `OK`, and the background job still clears its running flag. The activity `SyncState` and `GET /api/sync` don't change.
- **AC2.8** Given `WellnessSync` without a weight step, then its behaviour is unchanged. The existing `WellnessSyncTest` and `WellnessSyncRingsTest` pass without edits.
- **AC2.9** Given a person without a Garmin key, then no `WeightSync` exists for them and no weight call is made (there's no background sync for them, as today).
- **AC2.10** Given a database file from before this feature, when `DatabaseFactory.connect` runs, then `weight_days` and `weight_state` are created and no existing table or row changes. Each person's weigh-ins are only in their own file.

### R3: Daily series and trend
- **AC3.1** Given `days=30`, then `days` has exactly 44 entries, ascending, one per date from 2026-11-10 to 2026-12-23 with none missing. The other ranges work the same way:
  - `days=7`: 21 entries (2026-12-03 to 2026-12-23)
  - `days=60`: 74 entries (from 2026-10-11)
  - `days=90`: 104 entries (from 2026-09-11)
- **AC3.2** For date D ≤ today, `weightKg` is that date's stored weigh-in rounded to 1 decimal, or null. For D > today, it is null.
- **AC3.3** For D ≤ today, `trendKg` is the mean of the unrounded stored weigh-ins dated D − 3 to min(D + 3, today), rounded to 2 decimals. It is null when there are none, and null for D > today. Example: weigh-ins on D − 3 = 83.0, D − 1 = 82.0, D + 2 = 82.6 and D + 4 = 90.0 give `trendKg` 82.53 for D.
- **AC3.4** The trend reads stored weigh-ins outside the range. Given the only nearby weigh-in is on rangeStart − 2, then `trendKg` on rangeStart equals that weigh-in. The `trendKg` for a given date is the same for `days=7` and `days=90`.
- **AC3.5** Given a past day with no weigh-in within 3 days on either side, then `trendKg` is null (a gap). It is never 0 and never interpolated.

### R4: Projection band
Fit window: the weigh-ins dated today − 27 to today (28 days). For each one, x = its day offset from today (≤ 0) and y = its unrounded kg value. n = the count, x̄ = mean x, Sxx = Σ(x − x̄)². b is the least-squares slope and a is the fitted value at x = 0. s = √(Σ(y − (a + b·x))² / (n − 2)).
- **AC4.1** Given fewer than 4 weigh-ins in the fit window, or fewer than 14 days between the earliest and the latest of them, then `bandLowerKg` and `bandUpperKg` are null on every entry. Example: weigh-ins on today − 13, − 9, − 4 and 0 give no band (13 days apart). Weigh-ins on today − 14, − 9, − 4 and 0 do give a band.
- **AC4.2** Otherwise, for d = 0 to 14, the entry dated today + d gets:
  - centre = a + b·d
  - half = max(0.1, s·√(1 + 1/n + (d − x̄)²/Sxx))
  - `bandLowerKg` = centre − half and `bandUpperKg` = centre + half, each rounded to 2 decimals

  Entries before today have null band fields.
- **AC4.3** Example with scatter: weigh-ins today − 21 = 84.0, − 14 = 83.0, − 7 = 83.5 and today = 82.5. Then today's entry has lower 82.03 and upper 83.27, and today + 14 has lower 80.94 and upper 82.76. The band is 1.24 kg wide at today and 1.82 kg wide at today + 14.
- **AC4.4** Example without scatter: weigh-ins today − 21 = 84.0, − 14 = 83.5, − 7 = 83.0 and today = 82.5. Then s = 0, so half = 0.1: today has 82.40 to 82.60, and today + 14 has 81.40 to 81.60.
- **AC4.5** The band values for today to today + 14 are identical for `days=7`, `30`, `60` and `90`.
- **AC4.6** Adding weigh-ins dated before today − 27 doesn't change the band.

### R5: Weekly averages
- **AC5.1** Given `days=N`, then `weeks` holds every Monday–Sunday week with `weekEnd ≥ rangeStart` and `weekStart ≤ today`, newest first. With today 2026-12-09:
  - `days=7`: 2 weeks (starting 2026-12-07 and 2026-11-30)
  - `30`: 5 weeks (2026-12-07 back to 2026-11-09)
  - `60`: 10 weeks (back to 2026-10-05)
  - `90`: 14 weeks (back to 2026-09-07)
- **AC5.2** `averageKg` is the mean of the week's stored daily weigh-ins, rounded to 1 decimal. It uses every day of the week up to today, including days before rangeStart. It is null when the week has no weigh-ins.
- **AC5.3** `changeKg` = this week's rounded average − the rounded average of the most recent earlier week that has a weigh-in, rounded to 1 decimal. That earlier week is searched back to today − 120, so it may be before rangeStart. Example: unrounded averages of 82.44 and 82.86 for the previous week give averages 82.4 and 82.9, so the change is −0.5 (not −0.4).
- **AC5.4** Given week W has no weigh-ins, then W has `averageKg: null` and `changeKg: null`. The next week with data compares against the latest week before W that has data. Given no earlier week has data at all, `changeKg` is null.
- **AC5.5** `inProgress` is true only for the week that contains today, including on a Sunday. Its average and change use its weigh-ins so far.
- **AC5.6** Days are Garmin's local `summaryDate`, used as-is. A week starts on `date.with(previousOrSame(MONDAY))`. Given the zone Europe/Amsterdam and now = 2026-12-08T23:30:00Z (00:30 local on Wed 9 Dec), then today is 2026-12-09, and the current week is 2026-12-07 to 2026-12-13.

### R6: `GET /api/weight`
- **AC6.1** Given stored weigh-ins, when `GET /api/weight?days=90` is called, then it returns 200 with exactly the top-level keys `days` and `weeks`, using the field names and types in the contract below.
- **AC6.2** Given `days` is missing, isn't an integer, or isn't 7, 30, 60 or 90 (for example `14`, `0` or `abc`), then it returns 400 `{"error":"invalid_days","message":"days must be 7, 30, 60 or 90."}`.
- **AC6.3** Given `X-Person: marina`, then only Marina's database is read. Given Ricardo or no header, only his. Given Marina isn't configured, it returns the existing 404 `person_not_configured`. This is tested with different stored weights per person.
- **AC6.4** The endpoint reads SQLite only. The fake Garmin engine gets zero requests.
- **AC6.5** Given no stored weigh-ins (or a person without a Garmin key), then it returns 200 with N + 14 entries whose value fields are all null. `weeks` lists the range's weeks, each with `averageKg: null` and `changeKg: null`.

### R7: Weight tab
- **AC7.1** The `/weight` route lazy-loads `WeightShell` (`loadComponent`). Opening or refreshing `/weight` shows the Weight page. In production this goes through Ktor's existing SPA fallback, with no backend change. Unknown paths still redirect to `/`.
- **AC7.2** The side menu lists a sixth link (after 031's Calendar), "Weight" (`href="/weight"`), after "Plan builder". It has `aria-current="page"` and the `active` class on `/weight`.
- **AC7.3** The page header uses the Recovery markup: `.page-header` with `<app-nav-menu />` and `<h1>Weight</h1>` in `.header-start`, then `<app-person-switch />` and `<app-weekly-summary-bell />` in `.header-actions`.
- **AC7.4** `WeightShell` renders `<app-weight-page />` inside `@for (person of [store.person()]; track person)`, as `RecoveryShell` does. Given the switch is flipped, then:
  - the page is recreated and the pending request is cancelled
  - `GET /api/weight?days=90` is sent with the new `X-Person`
  - the loading state shows in between, and no chart or list of the previous person is shown

### R8: Range picker
- **AC8.1** Below the header there's a `role="group"` with `aria-label="Range"`. It holds four `<button type="button">` elements in this order: "1 week", "30 days", "60 days", "90 days". Only the selected one has `aria-pressed="true"`. It uses the global `.range` styles.
- **AC8.2** Given the page opens, then "90 days" is pressed and the request is `GET /api/weight?days=90`.
- **AC8.3** Given "1 week" is clicked, then `GET /api/weight?days=7` is sent, and the chart and the list show that response. Given a range change while a request is pending, the older request is cancelled and only the latest response shows.
- **AC8.4** Given a reload, the range is back to 90 days. Nothing is written to `localStorage`, `sessionStorage` or the URL.

### R9: Chart
- **AC9.1** `buildWeightOptions(days)` returns these axes:
  - a category x-axis with one label per entry (`formatDayMonth`, for example `9 Dec`), from rangeStart to today + 14
  - a value y-axis named "Weight (kg)" with `scale: true`, so it doesn't start at 0
- **AC9.2** The series, in this order:
  1. "Weigh-ins": `scatter`, data `weightKg`, colour `palette.weighIn`.
  2. "Trend": `line`, data `trendKg`, colour `palette.weightTrend`, width 2, `showSymbol: false`, `connectNulls: false`.
  3. "Projection low": `line`, `stack: 'projection'`, `silent: true`, `showSymbol: false`, line width 0, data `bandLowerKg`.
  4. "Projection": `line`, `stack: 'projection'`, `showSymbol: false`, line width 0, `areaStyle.color` `palette.weightBand`, data `bandUpperKg − bandLowerKg`, or null when either is null.

  Nulls stay `null` in every series, never 0.
- **AC9.3** The tooltip uses the axis trigger, and its lines come from a pure `weightTooltipLines(day)`:
  - the date, for example `"Wed 9 Dec"`
  - `"Weigh-in 82.1 kg"`, when `weightKg` isn't null
  - `"Trend 82.3 kg"`, when `trendKg` isn't null
  - `"Projection 81.6–82.9 kg"`, when the band isn't null

  Numbers use `formatOneDecimal`. Lines for null values are left out. The tooltip uses only numbers, dates and fixed words.
- **AC9.4** The chart's `aria-label` (`app-chart`'s `label` input) is `"Weight per day with trend and 2-week projection, last 90 days"`. The number follows the selected range: 7, 30, 60 or 90.
- **AC9.5** Under the chart, the muted footnote is: "Dots: first weigh-in of each day · Line: average of weigh-ins within 3 days · Green band: where the last 4 weeks' trend heads in the next 2 weeks". Given every `bandLowerKg` is null, one more muted line shows: "No projection yet: it needs at least 4 weigh-ins spread over 2 weeks within the last 4 weeks."
- **AC9.6** The chart has no legend and no goal line.

### R10: Weekly list
- **AC10.1** The weekly list is a card with `<h2>Weekly average</h2>` and an `<ol aria-label="Weekly average">`. It has one `<li>` per `weeks` entry, in response order (newest first).
- **AC10.2** Each row has three parts:
  - the label `"7 Dec – 13 Dec"` (`formatDayMonth(weekStart) + ' – ' + formatDayMonth(weekEnd)`)
  - the average `"82.4 kg"` (`formatOneDecimal`)
  - the change `"-0.5"`, `"+0.3"` or `"0.0"` (`formatSignedOneDecimal`)
- **AC10.3** The tone class comes from `toneForChange(changeKg)` and is set on the average and the change:
  - a change below 0 gets `tone-better` (green)
  - a change above 0 gets `tone-worse` (red)
  - a change of 0.0 gets `tone-neutral`

  Given `changeKg` is null, there's no change text and no tone class.
- **AC10.4** Given `averageKg` is null, the row shows "no weigh-ins" with no change and no tone class.
- **AC10.5** Given `inProgress`, that row, and only that row, also shows the text "in progress". This works with or without an average.
- **AC10.6** A pure `weekRows(weeks)` in `weight.view.ts` builds the rows (label, average text, change text, tone, inProgress).

### R11: Page states
- **AC11.1** Loading (on first load and after a range change): the header and the picker stay usable. The chart and the list are replaced by `<app-ring-spinner>` and "Loading weight…" in a `role="status"` region.
- **AC11.2** Error: given a non-401 error (including 404 `person_not_configured`), or a 200 body that fails `isWeightResponse`, the page shows "Couldn't load weight." and a Retry button that reloads the selected range.
- **AC11.3** Empty: given every `weightKg` is null, one card shows "No weigh-ins in the last 90 days." (the number follows the range) with no chart and no list.
- **AC11.4** Normal: the chart card and the weekly list card are shown (R9, R10).
- **AC11.5** The page provides `SyncStore` and calls `start()` on init, as the Recovery page does. When `dataVersion` goes up, the page reloads the selected range without showing the loading state. If that reload fails, it keeps the current content.

### R12: Layout and look
- **AC12.1** At ≥ 768 px, the chart card and the list card sit side by side (`grid-template-columns: 2fr 1fr`), with the list on the right. Below 768 px they stack, chart first. At 360 px there's no horizontal scroll and the picker fits on one row. (Manual check.)
- **AC12.2** Only existing classes and tokens are used: `.card`, `.range`, `.retry` and `.tone-*`, plus `--color-*`. `palette.ts` gains `weighIn: '#9aa3ad'`, `weightTrend: '#00f19f'` and `weightBand: 'rgba(0, 241, 159, 0.12)'`, which reuse existing values (textMuted, accent and readyBand).

## Traceability
| Success criterion (intent) | Covered by |
|---|---|
| S1 new tab, last 90 days by default | R7, R8 (AC8.2), R3 (AC3.1), R9 |
| S2 switch 90 / 60 / 30 / 7 days, graph updates | R8, R6 (AC6.2), R3 (AC3.1), R5 (AC5.1) |
| S3 smoothed trend line through weigh-ins | R3 (AC3.3–AC3.5), R9 (AC9.2) |
| S4 light green band ~2 weeks ahead, scatter-wide, widening | R4, R9 (AC9.2, AC9.5), R12 (AC12.2) |
| S5 list beside graph: each Mon–Sun week, average, change | R5 (AC5.1–AC5.4), R10 (AC10.1, AC10.2), R12 (AC12.1) |
| S6 lower week green, higher red | R5 (AC5.3), R10 (AC10.3) |
| S7 current week marked in progress | R5 (AC5.5), R10 (AC10.5) |
| S8 Garmin weigh-ins appear without manual entry | R1, R2, R11 (AC11.5) |
| S9 each person sees only their own weight | R2 (AC2.10), R6 (AC6.3), R7 (AC7.4) |
| Constraint: first weigh-in of the day counts | R1 (AC1.3, AC1.4) |
| Constraint: stored only in the local per-person DB | R2 (AC2.10), Privacy |
| Resolved Q1: projection fixed, last 4 weeks | R4 (AC4.5, AC4.6) |
| Resolved Q2: in-progress week shows average, change, colour, label | R5 (AC5.5), R10 (AC10.3, AC10.5) |
| Resolved Q3: empty week "no weigh-ins", next compares with latest week with data | R5 (AC5.4), R10 (AC10.4) |

## Design

### Data from Strava
None. This feature makes no Strava calls, uses no Strava scopes and reads no activities.

### Data from Garmin (Garmin Connect Personal API, existing `GarminConnect`)
- **Endpoint:** `GET https://personal.connectapi.garmin.com/weight-service/weight/range/{start}/{end}?includeAll=true`, with `start` and `end` as ISO dates (inclusive).
- **Auth:** the existing per-person key goes through the token exchange in `GarminConnect`, and the token is sent as `Authorization: Bearer <token>`. The token is cached for 24 h minus 5 min. A 401 or 403 on a cached token gets one retry with a fresh one. A key that is still rejected gives `KeyRejected`. There are no scopes, and the call is read-only.
- **Fields used (assumed, verify in build step 1):**
  - `dailyWeightSummaries[].summaryDate`: the local date.
  - `dailyWeightSummaries[].allWeightMetrics[].weight`: grams.
  - `dailyWeightSummaries[].allWeightMetrics[].timestampGMT`: epoch ms, used for ordering only and never stored.
  - `dailyWeightSummaries[].latestWeight.weight`: the fallback.

  No body-composition field is decoded. Example (invented):
  ```json
  {
    "dailyWeightSummaries": [
      {
        "summaryDate": "2026-12-08",
        "latestWeight": { "weight": 82600.0, "timestampGMT": 1796720400000 },
        "allWeightMetrics": [
          { "weight": 82600.0, "timestampGMT": 1796720400000, "bmi": null, "bodyFat": null },
          { "weight": 82300.0, "timestampGMT": 1796709600000, "bmi": null, "bodyFat": null }
        ]
      }
    ]
  }
  ```
- **Pagination:** none. One call returns the whole date range. Ranges longer than 91 days are split into calls of up to 91 days, oldest first, as `GarminWellnessSource.fetch` does.
- **Sync and caching:** the fetch runs only inside `WellnessSync.refreshIfDue()` (background job, at most every 15 min), after a successful wellness fetch and the rings step. The first run fetches today − 120 to today (2 calls). Later runs fetch from the last success − 6 days to today (1 call), so same-week edits and late scale syncs are picked up. `GET /api/weight` never calls Garmin.
- **Errors:**
  - 401/403: one token retry, then `KeyRejected`. The cache is kept and the next refresh tries again.
  - 429: `RateLimited(until)`. The wellness `retryAfter` is set, which delays the whole next wellness refresh (the same rule as rings).
  - 404, 5xx, network failure, timeout or bad JSON: `Unavailable`. The cache is kept.
  - 204: no weigh-ins in the range.

  None of these affects the resting HR/HRV status, the rings or the activity sync.
- **Build step 1 (verification, before writing the DTO):** make one manual call with a real key for a range of about 121 days. It confirms four things: the path on the Personal API host, the response shape, the grams unit, and that 121 days (or 91) is accepted. Don't commit the response, and don't paste real weights into fixtures, logs or docs. If the shape or unit differs, adapt only the Garmin DTO and mapper, and note the change at the end of this spec. The `/api/weight` contract stays as it is. If the endpoint doesn't exist on the Personal API, stop and report it.

### Domain model and logic
New package `domain/weight/`. It's pure: no Ktor, Exposed or Garmin DTO imports.
- `WeightModels.kt`:
  - `@JvmInline value class Kg(val value: Double)`
  - `data class WeighIn(val date: LocalDate, val weight: Kg)` (the first valid weigh-in of a Garmin local date)
  - `sealed interface WeightFetchResult { data class Ok(val weighIns: List<WeighIn>); data class Failed(val result: WellnessFetchResult) }`, which mirrors the rings' `DayFetchResult`
  - `data class WeightDay(val date: LocalDate, val weight: Kg?, val trendKg: Double?, val bandLowerKg: Double?, val bandUpperKg: Double?)`, unrounded
  - `data class WeekAverage(val weekStart: LocalDate, val averageKg: Double?, val changeKg: Double?, val inProgress: Boolean)`, already rounded to 1 decimal, because the change is defined on the rounded averages (AC5.3)
  - `data class WeightHistory(val days: List<WeightDay>, val weeks: List<WeekAverage>)`
- `WeightPolicy.kt`:
  - Constants: `RANGES = setOf(7, 30, 60, 90)`, `RETENTION_DAYS = 120L`, `REFETCH_DAYS = 6L`, `MAX_CALL_DAYS = 91L` (if the Garmin source needs it), `TREND_HALF_WINDOW_DAYS = 3L`, `FIT_DAYS = 28L`, `PROJECTION_DAYS = 14L`, `MIN_FIT_WEIGH_INS = 4`, `MIN_FIT_SPAN_DAYS = 14L`, `MIN_BAND_HALF_WIDTH_KG = 0.1`.
  - Functions: `fetchRange(lastSuccessAt: Instant?, today: LocalDate, zone: ZoneId): ClosedRange<LocalDate>` and `pruneCutoff(today) = today − 120`.
- `WeightSeries.build(weighIns, rangeStart, today): List<WeightDay>`: the dates rangeStart to today + 14, with the weigh-in and trend (AC3.x) and the band from `WeightProjection` (AC4.x).
- `WeightProjection.band(weighIns, today): Map<LocalDate, ClosedFloatingPointRange<Double>>`: empty when AC4.1 applies. This is ordinary least squares, and the half-width is the standard 1-σ prediction interval, floored at 0.1 kg.
- `WeeklyWeights.build(weighIns, rangeStart, today): List<WeekAverage>` (AC5.x).
- `WeightSync(source: WeightSource, repo: WeightRepository, clock: Clock, zone: ZoneId)` has `suspend fun refresh(today: LocalDate): Instant?`, which returns the 429 retry time or null (AC2.3–AC2.6).
- `WeightService(repo: WeightRepository, clock: Clock, zone: ZoneId)` has `suspend fun history(days: Int): WeightHistory`. It reads `repo.findBetween(today − 120, today)` and calls the three builders. Without a Garmin key the repository is simply empty (AC6.5), so no "configured" flag is needed.
- Ports in `domain/ports/`:
  - `WeightSource.fetch(oldest: LocalDate, newest: LocalDate): WeightFetchResult`
  - `WeightRepository { findBetween(from, to): List<WeighIn>; replaceRange(from, to, weighIns, fetchedAt: Instant); pruneBefore(date); lastSuccessAt(): Instant?; saveLastSuccessAt(at: Instant) }`
- `WellnessSync` (edited) gains the constructor param `weight: WeightSync? = null`. `refreshRings` now returns its retry time instead of saving it. After the wellness success, it runs `val retry = refreshRings(today) ?: refreshWeight(today)`, then `retry?.let { repo.saveState(ok.copy(retryAfter = it)) }`. `refreshWeight` uses the same try/catch shape as `refreshRings` (AC2.7).
- `domain/model/Units.kt` gains `roundTwoDecimals(value: Double): Double`, the same as `roundOneDecimal` with scale 2.
- **Units and time:** Garmin grams ÷ 1000 gives kg, and that's the only conversion. There's no lb, metre or pace. A day is Garmin's local `summaryDate`, never converted. `today` = `LocalDate.now(clock.withZone(zone))` (server zone, as in 015, 020 and 023). Weeks run Monday to Sunday on those dates.

### Persistence
`persistence/Tables.kt` gets two new objects, which are added to `SchemaUtils.create` in `DatabaseFactory.connect`. The tables are new, so no column migration is needed.
- `weight_days`: `date TEXT PRIMARY KEY` (ISO local date), `weight_kg REAL NOT NULL` (first weigh-in of the day, unrounded), `fetched_at INTEGER NOT NULL` (epoch seconds).
- `weight_state`: `id INTEGER PRIMARY KEY` (always 1), `last_success_at INTEGER NULL` (epoch seconds).
- `ExposedWeightRepository` runs every call in `Database.query`. `replaceRange` deletes and batch-inserts in one transaction, and `saveLastSuccessAt` upserts row 1.
- Retention: rows dated before today − 120 are pruned after each successful weight refresh. Each person has their own file (`PersonStores.weight`).

### Backend API
`GET /api/weight?days=<7|30|60|90>`. `X-Person` picks the person (019). There's no login (021) and the app runs on the home network only.

Response 200 (exact field names; example `days=7`, today 2026-12-09, illustrative values):
```json
{
  "days": [
    { "date": "2026-12-03", "weightKg": 83.0, "trendKg": 82.87, "bandLowerKg": null, "bandUpperKg": null },
    { "date": "2026-12-04", "weightKg": null, "trendKg": 82.8, "bandLowerKg": null, "bandUpperKg": null },
    "… one entry per date …",
    { "date": "2026-12-09", "weightKg": 82.1, "trendKg": 82.32, "bandLowerKg": 81.62, "bandUpperKg": 82.88 },
    { "date": "2026-12-10", "weightKg": null, "trendKg": null, "bandLowerKg": 81.55, "bandUpperKg": 82.85 },
    "… one entry per date …",
    { "date": "2026-12-23", "weightKg": null, "trendKg": null, "bandLowerKg": 80.94, "bandUpperKg": 82.76 }
  ],
  "weeks": [
    { "weekStart": "2026-12-07", "weekEnd": "2026-12-13", "averageKg": 82.4, "changeKg": -0.5, "inProgress": true },
    { "weekStart": "2026-11-30", "weekEnd": "2026-12-06", "averageKg": 82.9, "changeKg": 0.2, "inProgress": false }
  ]
}
```
Types and units (all weights in kg):
- `days`: an array of `days` + 14 entries, ascending, from rangeStart to today + 14.
- `days[].date`, `weeks[].weekStart` and `weeks[].weekEnd`: ISO date strings `YYYY-MM-DD`. `weekStart` is a Monday and `weekEnd` a Sunday.
- `weightKg`: a number with 1 decimal, or null. It's null after today.
- `trendKg`: a number with 2 decimals, or null. It's null after today.
- `bandLowerKg` and `bandUpperKg`: numbers with 2 decimals, or null. Both are null or both are set, they're only set from today to today + 14, and lower < upper.
- `weeks`: newest first. `averageKg` is a number with 1 decimal or null. `changeKg` is a number with 1 decimal or null, and it's always null when `averageKg` is null. `inProgress` is a boolean, true for at most one entry.

Errors (`{"error","message"}`):
- 400 `invalid_days`: "days must be 7, 30, 60 or 90." (new `ErrorResponse.INVALID_WEIGHT_DAYS`, same code as 023, different message).
- 404 `person_not_configured` (existing).
- 500 `internal_error` (existing StatusPages).

Files:
- `api/WeightDtos.kt`: `WeightResponse`, `WeightDayDto`, `WeightWeekDto`.
- `api/WeightMappers.kt`: `WeightHistory.toDto()`. It rounds the day values (`roundOneDecimal` for `weightKg`, `roundTwoDecimals` for trend and band) and derives `weekEnd = weekStart + 6`.
- `api/WeightRoutes.kt`: `get("/api/weight")` parses `days` against `WeightPolicy.RANGES` and returns 400 otherwise.

### Frontend (Angular)
- **Route:** `app.routes.ts` adds `{ path: 'weight', loadComponent: () => import('./features/weight/weight-shell').then((m) => m.WeightShell) }` before `**`.
- **Menu:** `shared/nav-menu/nav-menu.html` adds a sixth `<a routerLink="/weight" routerLinkActive="active" ariaCurrentWhenActive="page" (click)="close()">Weight</a>` after "Plan builder", and the doc comment in `nav-menu.ts` names 032. `trapTab` already finds the last control itself.
- **`features/weight/weight-shell.ts`** (new): the `RecoveryShell` pattern, keyed on `PersonStore.person()`.
- **`features/weight/weight-page.ts|.html|.scss`** (new container, OnPush):
  - `providers: [SyncStore]`, with `sync.start()` in `ngOnInit`.
  - `range = signal<WeightRange>(90)`.
  - `state = signal<{kind:'loading'} | {kind:'error'} | {kind:'loaded'; data: WeightResponse}>`.
  - A `loads` Subject piped through `switchMap(service.getWeight)`, so the latest request wins, plus a quiet reload on `dataVersion`. This is a copy of the `RecoveryPage` pattern without the sick-day parts.
  - `computed` values: `empty`, `options` (`buildWeightOptions`), `label` (`weightChartLabel(range)`), `rows` (`weekRows`) and `hasProjection`.
  - The weekly list is rendered inline in the page template, so there's no separate child component. The chart goes through the shared `<app-chart>`.
- **`features/weight/weight.options.ts`** (new, pure): `buildWeightOptions(days: WeightDay[]): EChartsOption`, `weightTooltipLines(day: WeightDay): string[]` and `weightChartLabel(range: WeightRange): string`. They use `baseChartStyle`, `categoryAxisStyle`, `valueAxisStyle` and `tooltipStyle` from `shared/chart/chart-theme`, the band pattern of `race-day-form.options.ts` (a hidden stacked lower edge plus an area), and `formatDayMonth`, `formatShortDate` and `formatOneDecimal`.
- **`features/weight/weight.view.ts`** (new, pure):
  - `WEIGHT_RANGES: readonly { range: WeightRange; label: string }[]` (1 week, 30 days, 60 days, 90 days)
  - `weekRows(weeks): WeekRow[]`, where `WeekRow = { key: string; label: string; average: string; change: string | null; tone: Tone | null; inProgress: boolean }`
  - `emptyText(range)` and `isEmpty(days)`
- **Service and TS interfaces:** `core/api/weight.models.ts` (new) mirrors the JSON above:
  ```ts
  export type WeightRange = 7 | 30 | 60 | 90;
  export interface WeightDay {
    date: string;
    weightKg: number | null;
    trendKg: number | null;
    bandLowerKg: number | null;
    bandUpperKg: number | null;
  }
  export interface WeightWeek {
    weekStart: string;
    weekEnd: string;
    averageKg: number | null;
    changeKg: number | null;
    inProgress: boolean;
  }
  export interface WeightResponse {
    days: WeightDay[];
    weeks: WeightWeek[];
  }
  /** Light check: days and weeks are arrays; each day has a string date, each week a string weekStart. */
  export function isWeightResponse(value: unknown): value is WeightResponse;
  ```
  `core/api/weight.service.ts` (new): `getWeight(days: WeightRange): Observable<unknown>` sends `GET /api/weight` with `params: { days }`.
- **States:**
  - Loading: spinner and "Loading weight…" (AC11.1).
  - Error: "Couldn't load weight." with Retry (AC11.2).
  - Empty: "No weigh-ins in the last N days." (AC11.3).
  - Normal: the chart card (`<h2>Daily weight</h2>`, chart, footnote, optional no-projection line) and the list card (`<h2>Weekly average</h2>`, `<ol>`) inside `.weight-layout` (AC11.4, AC12.1).
- **Chart:** a category x-axis of dates and a kg y-axis with `scale: true`. The series are weigh-in dots, a trend line, and a stacked light-green band for today to today + 14 (AC9.2). The tooltip is numbers only (AC9.3). There's no legend, and the footnote explains the three series.
- **Palette:** `weighIn`, `weightTrend` and `weightBand` (AC12.2). `palette.spec.ts`'s `toEqual` list gets the three entries, plus one test that they reuse the existing values.

### Files expected to change
**Backend (new)**
- `backend/src/main/kotlin/app/stravadashboard/garmin/GarminWeightSource.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/ports/WeightSource.kt`, `WeightRepository.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/weight/WeightModels.kt`, `WeightPolicy.kt`, `WeightSeries.kt`, `WeightProjection.kt`, `WeeklyWeights.kt`, `WeightSync.kt`, `WeightService.kt`
- `backend/src/main/kotlin/app/stravadashboard/persistence/ExposedWeightRepository.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/WeightDtos.kt`, `WeightMappers.kt`, `WeightRoutes.kt`
- Tests:
  - `backend/src/test/kotlin/app/stravadashboard/garmin/GarminWeightSourceTest.kt`
  - `domain/weight/WeightPolicyTest.kt`, `WeightSeriesTest.kt`, `WeightProjectionTest.kt`, `WeeklyWeightsTest.kt`, `WeightSyncTest.kt`
  - `domain/wellness/WellnessSyncWeightTest.kt`
  - `persistence/ExposedWeightRepositoryTest.kt`
  - `api/WeightRoutesTest.kt`
  - `testsupport/WeightFakes.kt`
- Fixtures (invented): `backend/src/test/resources/garmin/weight-range.json`

**Backend (edited, additive)**
- `backend/src/main/kotlin/app/stravadashboard/garmin/GarminDtos.kt` (+ `GarminWeightRangeDto`, `GarminDailyWeightSummaryDto`, `GarminWeightMetricDto`)
- `backend/src/main/kotlin/app/stravadashboard/garmin/GarminWellnessSource.kt` (`GarminCall.toWellness()` from `private` to `internal`, and the chunk loop shared if that's smaller than a copy)
- `backend/src/main/kotlin/app/stravadashboard/domain/wellness/WellnessSync.kt` (+ `weight` param, `refreshRings` returns its retry time)
- `backend/src/main/kotlin/app/stravadashboard/domain/model/Units.kt` (+ `roundTwoDecimals`)
- `backend/src/main/kotlin/app/stravadashboard/persistence/Tables.kt` (+ 2 tables), `DatabaseFactory.kt` (+ 2 names)
- `backend/src/main/kotlin/app/stravadashboard/api/ErrorResponse.kt` (+ `INVALID_WEIGHT_DAYS`)
- `backend/src/main/kotlin/app/stravadashboard/PersonStack.kt` (`PersonStores.weight`, a `WeightSync` in `backgroundSync`, `weightRoutes(WeightService(...))`)
- `backend/src/test/kotlin/app/stravadashboard/api/PersonIsolationTest.kt` (+ `/api/weight?days=90` in the route list, + a per-person weight test)

**Frontend (new)**
- `frontend/src/app/core/api/weight.models.ts`, `weight.service.ts`, `weight.service.spec.ts`
- `frontend/src/app/features/weight/weight-shell.ts`, `weight-shell.spec.ts`
- `frontend/src/app/features/weight/weight-page.ts`, `.html`, `.scss`, `weight-page.spec.ts`
- `frontend/src/app/features/weight/weight.options.ts`, `weight.options.spec.ts`
- `frontend/src/app/features/weight/weight.view.ts`, `weight.view.spec.ts`
- `frontend/src/app/testing/weight-fixtures.ts`

**Frontend (edited)**
- `frontend/src/app/app.routes.ts`, `frontend/src/app/app.spec.ts` (+ `/weight` route test)
- `frontend/src/app/shared/nav-menu/nav-menu.html`, `nav-menu.ts` (comment), `nav-menu.spec.ts` (five links)
- `frontend/src/app/shared/chart/palette.ts`, `palette.spec.ts`
- `frontend/src/app/shared/chart/echarts-setup.ts` (registers `ScatterChart` for the weigh-in dots)

## Edge cases
| Case | Expected behaviour |
|---|---|
| No weigh-ins at all (new scale, or never weighed) | 200 with all-null days and "no weigh-ins" weeks. The page shows the empty state (AC11.3) |
| Person has no Garmin key | No sync for that person, and the repository is empty. Same as above |
| No weigh-ins in the picked range, but some older | Empty state for that range. A longer range shows them |
| Several weigh-ins on one day | The earliest `timestampGMT` with a valid weight counts (AC1.3, AC1.4) |
| Weight 0, negative or null from Garmin | Skipped, never stored or shown as 0 |
| Weigh-in edited or deleted in Garmin within the last 7 days | Picked up by the next refresh (AC2.5) |
| Weigh-in edited more than 7 days ago | Not picked up. The old value stays until it is pruned (see Risks) |
| Days without a weigh-in | No dot. The trend continues if a weigh-in is within 3 days, otherwise there's a gap (AC3.5) |
| Sparse weigh-ins (about once a week) | The trend shows short flat steps around each weigh-in. The projection needs 4 weigh-ins over at least 14 days in the last 28 days, which weekly weigh-ins meet |
| Too few recent weigh-ins for a projection | No band, the x-axis still runs to today + 14, and the "No projection yet" line shows (AC9.5) |
| All recent weigh-ins exactly on a line (s = 0) | The band is 0.2 kg wide (0.1 kg floor), so it stays visible (AC4.4) |
| Week with no weigh-ins | "no weigh-ins" with no colour. The next week compares with the latest earlier week with data (AC5.4) |
| Current week with no weigh-in yet (Monday morning) | "no weigh-ins" and "in progress" |
| First week ever (no earlier data) | Average shown, no change and no colour |
| Week only partly inside the range | Shown, with the whole week's average (also days before rangeStart). The chart shows only the in-range dots (see Risks) |
| Comparison week partly older than 120 days | Averaged over its stored days only |
| Time zones and DST | Days are Garmin's local `summaryDate`, never converted. `today` uses the server zone (AC5.6). A DST change is just one more date. A weigh-in dated after today is outside the fetch range and dropped |
| Unit conversion | Grams ÷ 1000 gives kg, only in the Garmin mapper. Everything after that is kg. No lb |
| 7-day range | 21 x-axis entries, 14 of them projection. That's intended, since the projection is fixed |
| Garmin 429 during the weight step | Weight rows are kept. The wellness `retryAfter` delays the next refresh. Resting HR, HRV and rings already saved are unaffected |
| Garmin weight endpoint missing or 404 | `Unavailable`, logged by status only. Resting HR, HRV and rings work as before, and the page shows the empty state |
| Marina not configured, switch set to Marina | 404 `person_not_configured`, so the error state with Retry |
| Range change while a request is pending | The older request is cancelled, and only the latest result shows |
| Person flip on the Weight page | The page is recreated, the range resets to 90 and the request is cancelled |
| Manual activities, activities without GPS or HR | Not relevant: no activity data is read |

## Privacy
- **Data fields and sensitivity:** daily body weight in kg (health data, see privacy-check "Health data … weight") and its local date. The weekly averages, trend and band are derived from it. There's no body composition, BMI, time of day, GPS or HR.
- **Storage and retention:** `weight_days` (date + kg + fetch time) and `weight_state` (one timestamp) are stored in each person's own SQLite file only. Rows older than today − 120 are pruned after each successful weight refresh. `timestampGMT` is only used in memory to pick the first weigh-in. The browser keeps the data in memory only. The range isn't stored.
- **Scopes:** no Strava scopes. The existing per-person Garmin Personal API key is used for one more read-only GET. No new secret or env var is added.
- **Applicable privacy-check items:**
  - 1 ✅ No new secrets. The fixtures are invented. The build-step-1 response from the real key is not committed.
  - 2 ✅ The Garmin key and token stay in the backend (unchanged `GarminConnect`). They're never in responses, URLs or browser storage.
  - 3 ✅ The existing token refresh on 401/403 applies, and a rejected key stops at `KeyRejected`.
  - 4 n/a: no OAuth flow.
  - 5 ✅ No Strava scopes. Only the weight endpoint is added.
  - 6 ✅ Only the date and the first weigh-in in kg are stored. Body-composition fields aren't declared in the DTO, so they're never decoded or stored. The raw response isn't kept.
  - 7 n/a: no GPS.
  - 8 ✅ Logs carry counts, statuses and exception class names only. They never contain weights, dates, URLs or tokens (AC1.6, AC2.4, AC2.6, AC2.7). There's no `console` output of data.
  - 9 ✅ The Garmin client has no `Logging` plugin (unchanged `garminHttpClient`).
  - 10 ✅ Errors are fixed `ErrorResponse` texts. Garmin bodies are never passed through.
  - 11 ⚠ Existing: there's been no auth since 021, and the app is home-network only. This feature adds one read endpoint.
  - 12 n/a: no cookie change.
  - 13 ✅ Only numbers, dates and fixed words are rendered with interpolation. The tooltip formatter joins numbers and dates. No `[innerHTML]`.
  - 14 n/a: a GET only. The refresh rides on the existing CSRF-protected `POST /api/sync`.
  - 15 ✅ The response holds only the chart and list fields. It's same-origin, with no CORS.
  - 16 ✅ No new dependency, CDN or third party.
  - 17 ✅ No Strava data.
  - 18 ❌ Existing gap (015, 020, 023): there's no in-app delete. Delete the person's DB file, or wait for the 120-day prune.
  - 19 n/a.
  - 20 ✅ DB backups now also hold weight data. They're already treated as personal data.
  - 21 ✅ The fixtures (`garmin/weight-range.json`, `weight-fixtures.ts`) use invented weights and dates.

## Test plan
| AC | Test type | Test name |
|---|---|---|
| AC1.1 | backend client (MockEngine) | `R1 - requests weight range with includeAll and bearer token` |
| AC1.2 | backend client | `R1 - 121 days go in two calls and stop at the first failure` |
| AC1.3, AC1.4 | backend client | `R1 - first valid weigh-in per day in kg`, `R1 - latestWeight fallback and bad dates skipped` |
| AC1.5 | backend client | `R1 - 204 empty, 401 retry then key rejected, 429 retry-after, 404 and bad JSON unavailable` |
| AC1.6 | backend client (log capture) | `R1 - logs never contain weights, dates or urls` |
| AC2.1, AC2.2 | backend unit (`WellnessSyncWeightTest`) | `R2 - weight runs after rings only on wellness success`, `R2 - rings 429 skips weight` |
| AC2.3 | backend unit (`WeightPolicyTest`) | `R2 - first fetch back-fills 121 days, later from last success minus 6, capped` |
| AC2.4, AC2.5 | backend unit (`WeightSyncTest`, in-memory SQLite) | `R2 - success replaces range, prunes and records success`, `R2 - edited and deleted weigh-ins are replaced` |
| AC2.6 | backend unit | `R2 - 429 returns retry time, other failures keep rows` + `WellnessSyncWeightTest`: `R2 - weight 429 sets wellness retryAfter and keeps OK` |
| AC2.7 | backend unit | `R2 - unexpected weight error is contained` |
| AC2.8 | existing `WellnessSyncTest`, `WellnessSyncRingsTest` pass unchanged | — |
| AC2.9 | backend route (app test, no key) | `R2 - no garmin key makes no weight call` |
| AC2.10 | backend persistence | `R2 - weight tables created on an existing file without changing others` |
| AC3.1, AC3.2 | backend unit (`WeightSeriesTest`) | `R3 - range plus 14 days ascending`, `R3 - weigh-in rounded, null after today` |
| AC3.3–AC3.5 | backend unit | `R3 - centred 7-day trend`, `R3 - trend uses weigh-ins before range start`, `R3 - no nearby weigh-in is a gap` |
| AC4.1 | backend unit (`WeightProjectionTest`) | `R4 - no band with too few or too close weigh-ins` |
| AC4.2–AC4.4 | backend unit | `R4 - band from least squares widens ahead`, `R4 - zero scatter uses 0.1 kg floor` |
| AC4.5, AC4.6 | backend unit + route | `R4 - band same for every range and ignores older weigh-ins` |
| AC5.1 | backend unit (`WeeklyWeightsTest`) | `R5 - weeks overlapping range newest first` |
| AC5.2, AC5.3 | backend unit | `R5 - whole-week average and change from rounded averages` |
| AC5.4 | backend unit | `R5 - empty week skipped for comparison` |
| AC5.5, AC5.6 | backend unit | `R5 - current week in progress`, `R5 - today and weeks in server zone` |
| AC6.1, AC6.5 | backend route (`WeightRoutesTest`) | `R6 - weight response shape`, `R6 - no weigh-ins gives nulls` |
| AC6.2 | backend route | `R6 - invalid days gives 400` |
| AC6.3 | backend route (`PersonIsolationTest`) | `R6 - weight follows X-Person` |
| AC6.4 | backend route | `R6 - weight endpoint makes no garmin calls` |
| (service) | frontend service | `R6 - getWeight calls GET /api/weight with days` |
| AC7.1 | frontend (`app.spec.ts`) | `032 R7 - /weight shows the Weight page` |
| AC7.2 | frontend component (`nav-menu.spec.ts`) | `032 R7 - menu lists Weight after Plan builder` |
| AC7.3 | frontend component (page) | `R7 - header has menu, title, switch and bell` |
| AC7.4 | frontend component (`WeightShell`) | `R7 - flip recreates weight page with new person` |
| AC8.1, AC8.2 | frontend component | `R8 - picker defaults to 90 days` |
| AC8.3 | frontend component | `R8 - range change reloads and latest wins` |
| AC8.4 | frontend component | `R8 - range is not stored` |
| AC9.1, AC9.2 | frontend options unit | `R9 - axes and four series with nulls kept`, `R9 - band stacked from lower edge` |
| AC9.3 | frontend options unit | `R9 - tooltip lines for a day` |
| AC9.4 | frontend options unit | `R9 - aria label names the range` |
| AC9.5 | frontend component | `R9 - footnote and no-projection line` |
| AC9.6 | frontend options unit | `R9 - no legend` |
| AC10.1–AC10.6 | frontend view unit + component | `R10 - week rows text, sign and tone`, `R10 - no weigh-ins and in progress rows`, `R10 - list in response order` |
| AC11.1 | frontend component | `R11 - shows loading` |
| AC11.2 | frontend component | `R11 - shows error with retry` |
| AC11.3 | frontend component | `R11 - empty range shows no weigh-ins text` |
| AC11.4 | frontend component | `R11 - renders chart and weekly list` |
| AC11.5 | frontend component | `R11 - reloads quietly when dataVersion changes` |
| AC12.1 | manual at 360 px and 1280 px + SCSS review | `R12 - list beside chart on desktop, below on mobile` |
| AC12.2 | frontend unit (`palette.spec.ts`) | `032 R12 - weight colours reuse existing values` |

## Out of scope
- Manual weight entry in the dashboard.
- Body fat, BMI, calories or any other body-composition metric.
- A goal weight, goal line or goal setting.
- Units other than kg.
- Editing or deleting weigh-ins from the dashboard.
- Weight on the Performance page, in the weekly summary bell or in any other card.
- Remembering the range across reloads or person switches.
- Showing the time of day or the number of weigh-ins per day.

## Suggested follow-ups
- An in-app "delete my Garmin data" action covering wellness, rings and weight (privacy item 18).
- Re-fetching the whole 120 days now and then (for example daily), so that edits older than 7 days are picked up.
- A "today" marker line on the chart where the projection starts.
- Keeping the range when the person is switched (lift it into the shell).

## Risks & decisions to confirm
- **Garmin endpoint not verified (risk):** the path on the Personal API host, the response shape, the grams unit, the 121/91-day range limits and "204 = no data" are all assumptions. Build step 1 checks them with one manual call. If the endpoint doesn't exist on the Personal API, the feature can't get data, and the build stops there.
- **Trend line = 7-day centred average (±3 days) (decision):** it runs through the dots and ends close to where the band starts. The common alternative, a 10 % exponential average, lags about 9 days. During weight loss it would sit visibly above the dots and leave a jump to the band.
- **Projection maths (please confirm):**
  - The band is a least-squares line over the last 28 days, ± 1 standard deviation of the scatter around it, widened with the standard prediction-interval factor.
  - With daily weigh-ins it widens only about 10–20 % over 2 weeks. With few weigh-ins it widens more (example in AC4.3: 1.24 → 1.82 kg).
  - It needs at least 4 weigh-ins spread over at least 14 days, so a few days of data can't throw a wild line across the chart.
- **Weekly numbers don't depend on the range (please confirm):**
  - A week only partly in the range uses all of its weigh-ins, and its change compares with the latest earlier week with data, even outside the range. So "82.4 kg, -0.5" reads the same on every range.
  - On the 7-day view, last week's average may include days whose dots aren't on the chart.
  - The intent's assumption "using the weigh-ins available" is read this way.
- **Change from rounded averages (decision):** the change is computed from the displayed 1-decimal averages, so 82.4 against 82.9 always shows −0.5.
- **List order (please confirm):** newest week at the top.
- **Picker labels and order (please confirm):** "1 week · 30 days · 60 days · 90 days", ascending like the Recovery page, with 90 pressed by default. The intent lists them as 90, 60, 30, 7.
- **Menu position (please confirm):** "Weight" is the last entry, after "Plan builder".
- **Coupled to the wellness refresh (decision):** weight is fetched only after a successful resting HR/HRV fetch and the rings step (skipped when rings hit a 429). A weight 429 delays the next whole wellness refresh, the same rule as rings. Weight has no status line of its own, so a Garmin failure shows only as missing new weigh-ins.
- **Storing 120 days of weight (please confirm):** this is new health data kept per person. 120 days gives the 90-day view its trend and week comparisons, and it matches the wellness retention.
- **The Weight page starts the background sync (decision, as Recovery):** opening `/weight` directly brings in this morning's weigh-in and reloads quietly.
- **No "not connected" state:** a person without a Garmin key just sees the empty state, as on Recovery.

## Build note: real Garmin response (2026-12-14)

One call from the build machine, which printed only the response shape (no key, dates or weights):
- `GET /weight-service/weight/range/{from}/{to}?includeAll=true` with the Bearer token answers **200**, and Garmin accepts a **121-day** range in one call.
- The top level has `dailyWeightSummaries` (array), `totalAverage` (object), `previousDateWeight` and `nextDateWeight` (null). The Garmin client ignores unknown keys, so this decodes with `GarminWeightRangeDto` as written.
- That account had **no weigh-ins** in the last 121 days, so `dailyWeightSummaries` was empty. The per-day fields (`summaryDate`, `allWeightMetrics`, `latestWeight`, `weight` in grams, `timestampGMT`) are still unverified and come from Garmin's Python client. Check them after the first real weigh-in. If they differ, the sync logs `Garmin Connect returned N weight days (0 with a weigh-in)` with N above 0.
