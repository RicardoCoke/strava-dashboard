# Spec: Graph range picker (30/60/90 days)

**Feature ID:** 028 · **Status:** Approved · **Intent:** [intent.md](./intent.md) · **Date:** 2026-12-12

## Summary
A row of four buttons (Default, 30d, 60d, 90d) at the top of the running dashboard switches all eight history graphs to the last 30, 60 or 90 days at once. The filtering happens in the browser on data the page already loads, so switching is instant and sends no requests. The backend only widens two arrays so that 90 days is possible: weekly distance sends 14 weeks instead of 9, and resting HR/HRV sends 90 days instead of 84. On Default every graph looks exactly as it does today, and the choice is never saved.

## Requirements
| ID | Requirement | Priority |
|---|---|---|
| R1 | One labelled group of four buttons, "Default", "30d", "60d" and "90d", sits directly below the dashboard header. Exactly one is pressed. Default is pressed every time the page is created. The choice is not stored anywhere. | Must |
| R2 | On Default, every one of the eight graphs shows the same data, axes, labels and empty texts as before this feature. Going back to Default from a picked range restores that view. | Must |
| R3 | Picking 30d, 60d or 90d makes all eight graphs (weekly distance, HR by type, long-run drift, efficiency factor, workout pace, training load, resting HR & HRV, VO2max with both tabs) show only the last N days, meaning today and the N−1 days before it. "Today" is the backend's date sent in each response. On the per-run time charts, the x axis spans exactly that period. No other card changes. | Must |
| R4 | Weekly distance shows whole Monday–Sunday weeks. The backend sends 14 weeks. Default shows the last 9. A picked range shows every week that overlaps the period, with the current week last. | Must |
| R5 | Resting HR & HRV: the backend sends 90 days. Default shows the last 84 and 90d shows all 90. The latest tiles, the readiness note and the card's empty state still use the last 84 days only. | Must |
| R6 | Summary numbers and notes on every card show the same values and text whatever range is picked. The range never reaches the backend. | Must |
| R7 | When a graph has nothing to show in the picked period, it shows "No data in the last N days" in place of the chart. The card's summaries stay. The card's existing loading, error, settings and empty states take priority and are unchanged. | Must |
| R8 | The range works alongside the existing features: the HR and workout-pace type pickers keep their selection, pinch zoom (024) still works inside the picked period, and quiet reloads after a sync keep the picked range. | Should |
| R9 | Accessibility: chart labels name the period that is shown. The toggle uses native buttons with `aria-pressed`, 44 px targets and a visible focus ring. | Must |

## Acceptance criteria
Examples use today = **2026-12-09 (Wednesday)** unless stated.

### R1: Range toggle
- **AC1.1** Given the running dashboard page, in any state of its own request (loading, error, empty or loaded), then directly below the page header there is a `role="group"` element with `aria-label="Graph range"`. It holds four `<button type="button">` elements in the order "Default", "30d", "60d", "90d". Only "Default" has `aria-pressed="true"`, and the others have `"false"`.
- **AC1.2** Given Default is pressed, when the user clicks "60d", then "60d" has `aria-pressed="true"` and the other three have `"false"`.
- **AC1.3** Given 90d is picked, when the page component is created again (reload, or a person switch, which recreates the page per 019), then Default is pressed. Clicking a range writes nothing to `localStorage`, `sessionStorage`, the URL or the backend.

### R2: Default is today's view
- **AC2.1** Given Default and a response with 14 weeks, then the weekly distance chart receives the last 9 weeks (2026-10-12 to 2026-12-07). Its label is "Running kilometres per week, last 9 weeks". With no runs in those 9 weeks, it shows "No runs in the last 9 weeks".
- **AC2.2** Given Default and a wellness response with 90 days, then the wellness chart receives the last 84 days (2026-09-17 to 2026-12-09). Its label is "Resting heart rate and HRV per day with 7-day baselines, last 12 weeks".
- **AC2.3** Given no span (Default), when `buildHeartRateTrendOptions`, `buildWorkoutPaceTrendOptions`, `buildLongRunDriftOptions` or `buildEfficiencyFactorOptions` is called, then the result deep-equals the result of the call without the new parameter, and `xAxis` has no `min` or `max`. On Default, training load, VO2max and normalized VO2max receive their full `days`/`weeks` arrays.
- **AC2.4** Given 30d is picked, when the user clicks "Default", then every chart label and every chart's data are back to AC2.1–AC2.3.

### R3: Picked range on all eight graphs
- **AC3.1** `rangeSpan(30, '2026-12-09')` is `{ start: '2026-11-10', end: '2026-12-09', days: 30 }`. `rangeSpan(60, …)` starts on `'2026-10-11'` and `rangeSpan(90, …)` on `'2026-09-11'`. `rangeSpan('default', …)` is `null`. The DST change does not move the start: `rangeSpan(30, '2026-11-05')` starts on `'2026-10-07'`.
- **AC3.2** Given 30d, then the HR by type chart gets only the selected type's points dated 2026-11-10 to 2026-12-09, and its options have `xAxis.min = '2026-11-10'` and `xAxis.max = '2026-12-09'`. The same applies to the selected workout-pace type, long-run drift points and efficiency-factor points, each using its own response's `windowEnd` as today.
- **AC3.3** Given 60d, then the training load chart receives exactly 60 days, 2026-10-11 to 2026-12-09, one per day.
- **AC3.4** Given 30d, then the VO2max chart and the normalized VO2max chart each receive only the weeks whose `weekEnd` ≥ 2026-11-10. That is 5 weeks, starting 9 Nov to 7 Dec.
- **AC3.5** Given the dashboard, when the user clicks "30d", then that one click passes `range = 30` to all eight graph components: `app-weekly-distance-chart`, `app-heart-rate-trend-chart`, `app-long-run-drift-section`, `app-efficiency-factor-section`, `app-workout-pace-comparison-chart`, `app-training-load-section`, `app-wellness-section` and `app-vo2max-section` (which passes it on to `app-normalized-vo2max-panel`). Race-day form, marathon pace, the plan/build calendar, the rings and the headline tiles get no range and stay as they are on Default.
- **AC3.6** Given 30d is picked while a card is still loading, when its response arrives, then the card shows the 30-day view straight away.

### R4: Weekly distance in whole weeks
- **AC4.1** (backend) Given today 2026-12-09, when `WeeklyDistance.compute` runs, then it returns 14 weeks. The first `weekStart` is 2026-09-07 and the last is 2026-12-07, and only the last has `isCurrentWeek = true`. `GET /api/dashboard/running` returns `weeklyDistance.weeks` with 14 entries.
- **AC4.2** Given today 2026-12-09 and those 14 weeks: 30d shows 5 weeks (9 Nov – 7 Dec), 60d shows 10 weeks (5 Oct – 7 Dec) and 90d shows 14 weeks (7 Sep – 7 Dec). The rule is: show a week when its `weekEnd` ≥ span start.
- **AC4.3** Given today 2026-12-12 (Saturday), 90d shows 13 weeks (14 Sep – 7 Dec).
- **AC4.4** (backend) Given the same runs, `weekComparison` and the "This week" headline tile are the same with 14 weeks as they were with 9, because they only read the current and previous week.

### R5: Resting HR & HRV over 90 days
- **AC5.1** (backend) Given today T, when `WellnessSeries.build` runs, then it returns 90 points ascending from T−89 to T, and `windowStart` = T−89. `GET /api/wellness` returns 90 `days`.
- **AC5.2** (backend) Given stored readings only on T−86, which is inside the 90 days but outside the last 84, then `days` contains that reading. `latest.restingHr` and `latest.hrv` are `null`, `daysWithData` is `0` and `readiness.note` is `null`, the same as before this feature.
- **AC5.3** `isWellnessResponse` accepts a body with 90 days and rejects one with 84.
- **AC5.4** Given the wellness card loaded, then 30d shows 30 days (T−29 to T), Default shows 84 days and 90d shows 90 days.

### R6: Summaries don't change
- **AC6.1** Given any of 30d, 60d or 90d, then each of the following shows the same text as on Default:
  - HR by type: the trend note ("Trend: … over the period"), the picker labels with run counts, and the "Not enough data…" text. The dashed trend line keeps its start and end bpm and is only clipped to the visible axis.
  - Workout pace: the summary ("Last 30 days vs previous 30 days: …"), its not-enough text, the "runs without a rep pace" note and the picker labels.
  - Long-run drift: the "Latest" and "Avg last N" header, the legend, the excluded note and the pending note.
  - Efficiency factor: the current value, caption, change line, notes and footnote.
  - Training load: the Fitness/Fatigue/Form tiles and caption, the ramp warning and the footnote.
  - Resting HR & HRV: the latest tiles, readiness note, stale line and footnote.
  - VO2max and Normalized VO2max: the current value, caption, race predictions, note and footnote.
- **AC6.2** Given the dashboard has loaded, when the user clicks any range button, then no HTTP request is sent.

### R7: Nothing in the picked period
- **AC7.1** Given 30d and a card whose data is empty for the period, then that chart is replaced by "No data in the last 30 days" and the card's other content (R6) stays. "Empty" means:
  - HR by type and workout pace: no points of the selected type in the period.
  - Long-run drift and efficiency factor: no points in the period.
  - Weekly distance: `runCount` is 0 for every shown week.
  - Resting HR & HRV: every shown day has `restingHrBpm` and `hrvMs` null.
  - VO2max and normalized VO2max: every shown week has `vo2max` null.
- **AC7.2** Given any picked range, the card-level states still win and look as they do today. These are: loading, error, settings problems, "Garmin Connect not connected", "No long runs in the last 5 months", "No long-run drift yet", "No runs in the last 5 months", "Not enough data for a comparison yet…", "No runs with a rep pace for this workout type yet", the efficiency-factor empty texts, the VO2max "none" and "importing" states, and the wellness empty line.
- **AC7.3** Given any picked range, training load never shows the range-empty text, because it always has one entry per day.
- **AC7.4** Given 30d and exactly one point in the period on a per-run chart, then the chart shows that one point and the x axis still runs from span start to today.

### R8: Works with the existing features
- **AC8.1** Given "Long runs" is selected in HR by type and a workout type is selected in workout pace, when the user switches to 30d and back to Default, then the same types are still selected.
- **AC8.2** Given options built with a span, then they contain no `dataZoom`, so `withTouchZoom(options, true)` adds the 024 pinch zoom. (Manual on iPhone: pinching zooms within the picked period. Changing the range shows the full picked period again.)
- **AC8.3** Given 30d is picked, when a sync finishes and the cards reload quietly, then they show the new data, still in the 30-day view, and "30d" is still pressed.

### R9: Accessibility
- **AC9.1** Given 30d, then the chart `aria-label`s are:
  - "Running kilometres per week, last 30 days"
  - "Heart-rate drift per long run, last 30 days"
  - "Training load: fitness, fatigue and form per day, last 30 days"
  - "Resting heart rate and HRV per day with 7-day baselines, last 30 days"
  - "VO2max per week, last 30 days"
  - "Normalized VO2max per week, last 30 days"

  The labels without a period (HR by type, workout pace, efficiency factor) are unchanged. On Default, every label is as it is today.
- **AC9.2** The toggle buttons are native buttons, so Tab reaches them and Enter or Space presses them. Each has `aria-pressed`, a minimum size of 2.75rem and the same focus outline as the Recovery page range buttons. (Unit test for the markup; keyboard check by hand.)

## Traceability
| Success criterion (intent) | Covered by |
|---|---|
| S1: on load every graph shows the same range as today | R2, R4 (AC4.1, Default part of AC2.1), R5 (AC5.2) |
| S2: one toggle at the top: Default, 30d, 60d, 90d | R1 |
| S3: 30d/60d/90d changes all history graphs together | R3, R4, R5, R7 |
| S4: Default returns every graph to its current range | R2 (AC2.4) |
| S5: weekly distance shows about 13 weeks on 90d | R4 (AC4.2, AC4.3) |
| S6: summary numbers mean the same whatever range | R6, R5 (AC5.2) |
| S7: reload always starts on Default | R1 (AC1.3) |

## Design

### Data from Strava / Garmin
- **Endpoints, scopes, pagination:** n/a. This feature makes no Garmin, Strava or Open-Meteo calls. The extra weeks and days come from the local SQLite cache. Activities go back 6 months (sync history), which covers 14 weeks. Wellness rows are kept for 120 days (023), which covers 90 days plus the 7 days of baseline before them.
- **Sync & caching:** unchanged. Picking a range doesn't fetch anything.
- **Errors:** unchanged. A Garmin 429 or rejected key still appears through the wellness card's `source.status` (`rateLimited`, `keyRejected`) as it does today. An expired or missing Garmin key, or a network failure, affects sync only, as today.

### Domain model & logic
**Backend**
- `WeeklyDistance.WEEK_COUNT`: 9 → **14**. Comment: enough whole weeks to cover 90 days on any weekday (028); the chart shows the last 9 by default. Bucketing is unchanged (Monday–Sunday by `startLocal` date).
- `WellnessPolicy`: add `const val HISTORY_DAYS = 90` (days in the chart series, 028). Keep `WINDOW_DAYS = 84`, now documented as "the days `latest`, flags and `daysWithData` look at".
- `WellnessSeries.build`: points cover `today − (HISTORY_DAYS − 1) .. today`. `latest(...)` runs on `dates.takeLast(WINDOW_DAYS)`. Baselines are unchanged (7 days before each date).
- `WellnessView.daysWithData`: count over `points.takeLast(WellnessPolicy.WINDOW_DAYS)`.
- No other domain change. Every other window (5 months HR/pace/drift, 6 months EF/load/VO2max) already covers 90 days.

**Frontend: range math** (new `frontend/src/app/shared/chart/graph-range.ts`, pure functions)
```ts
export type GraphRange = 'default' | 30 | 60 | 90;

/** Inclusive ISO local dates; days = the picked N. */
export interface DateSpan {
  start: string;
  end: string;
  days: 30 | 60 | 90;
}

/** In button order. */
export const GRAPH_RANGES: readonly { range: GraphRange; label: string }[] = [
  { range: 'default', label: 'Default' },
  { range: 30, label: '30d' },
  { range: 60, label: '60d' },
  { range: 90, label: '90d' },
];

/** today and the N−1 days before it; null on Default. Date.UTC arithmetic on the ISO text, so no time zone or DST shifts it. */
export function rangeSpan(range: GraphRange, today: string): DateSpan | null;

/** "No data in the last 30 days". */
export function noDataText(span: DateSpan): string;

/** "<prefix>, last 30 days" with a span, "<prefix>, <defaultPeriod>" without. */
export function chartLabel(prefix: string, defaultPeriod: string, span: DateSpan | null): string;
```
- "Last N days" counts today and the N−1 days before it, the same way as the existing "last 30 days" in workout pace (`today.minusDays(WINDOW_DAYS − 1)`).
- **Today** for each card is the `windowEnd` of the response it already has: `heartRateTrend.windowEnd` for weekly distance and HR by type, `workoutPaceComparison.windowEnd` for workout pace, and each section's own `windowEnd`. All of them are the backend's `LocalDate.now(zone)`, so the browser clock is never used.
- Filters compare ISO date strings, which sort the same way as dates:
  - Per-run and per-day data: keep the item when `date >= span.start`.
  - Weekly data: keep the week when `weekEnd >= span.start`, so a week is shown whenever it overlaps the period.
- No unit conversion happens in the frontend. All values are shown as the backend sent them.

### Persistence
None. No tables or columns change. The range lives in a page signal and goes away with the page.

### Backend API
No new endpoints, no new parameters, no new fields. Two arrays get longer. Auth is as today: no login, and the `X-Person` header picks the person.

**`GET /api/dashboard/running`**: only `weeklyDistance.weeks` changes, from 9 to **14** entries, oldest first, the last one being the current week. `heartRateTrend`, `workoutPaceComparison` and `weekComparison` are unchanged (specs 001, 003, 006, 007, 010).
```json
{
  "weeklyDistance": {
    "weeks": [
      { "weekStart": "2026-09-07", "weekEnd": "2026-09-13", "label": "7 Sep", "distanceKm": 41.2, "runCount": 5, "isCurrentWeek": false },
      "… 12 more weeks, ascending …",
      { "weekStart": "2026-12-07", "weekEnd": "2026-12-13", "label": "7 Dec", "distanceKm": 18.0, "runCount": 2, "isCurrentWeek": true }
    ]
  },
  "heartRateTrend": { "…": "unchanged" },
  "workoutPaceComparison": { "…": "unchanged" },
  "weekComparison": { "…": "unchanged" }
}
```
- Types and units: `weekStart`/`weekEnd` are ISO local dates (Monday/Sunday), `label` is a string, `distanceKm` is a number with 1 decimal, `runCount` is an int and `isCurrentWeek` is a boolean.
- Errors: unchanged.

**`GET /api/wellness`**: `days` goes from 84 to **90** entries, one per date ascending, ending today. `windowStart` = today − 89. `daysWithData`, `latest` and `readiness` keep using the last 84 days.
```json
{
  "windowStart": "2026-09-11",
  "windowEnd": "2026-12-09",
  "baselineDays": 7,
  "daysWithData": 80,
  "days": [
    { "date": "2026-09-11", "restingHrBpm": 49, "restingHrBaselineBpm": 48.6, "hrvMs": 61, "hrvBaselineMs": 59.3 },
    "… 88 more days, ascending, nulls for missing values …",
    { "date": "2026-12-09", "restingHrBpm": null, "restingHrBaselineBpm": 48.1, "hrvMs": null, "hrvBaselineMs": 60.0 }
  ],
  "latest": {
    "restingHr": { "date": "2026-12-08", "bpm": 53, "baselineBpm": 47.4, "deltaBpm": 5.6, "deltaLabel": "+5.6 bpm vs baseline", "flagged": true },
    "hrv": { "date": "2026-12-08", "ms": 58, "baselineMs": 60.2, "deltaPercent": -4, "deltaLabel": "−4% vs baseline", "flagged": false }
  },
  "readiness": { "note": "Resting HR above baseline while load is high", "loadHigh": true },
  "source": { "status": "ok", "lastFetchedAt": "2026-12-09T06:15:00Z" }
}
```
- Types and units: `restingHrBpm` is int or null (bpm). `hrvMs` is int or null (ms). Baselines are a number with 1 decimal, or null. `daysWithData` is an int counting days in the last 84 with resting HR or HRV.
- Errors: unchanged (`404 wellness_not_configured`).

`/api/long-run-drift`, `/api/efficiency-factor`, `/api/training-load`, `/api/vo2max` and `/api/vo2max/normalized` are unchanged.

### Frontend (Angular)
- **Route / page:** no new route. Everything is on `RunningDashboardPage` (`features/running-dashboard/`).
- **Page** (`running-dashboard-page.ts/.html`):
  - `protected readonly ranges = GRAPH_RANGES;` and `protected readonly range = signal<GraphRange>('default');`.
  - Directly after `</header>` and outside the `@switch`, add the same markup as the Recovery page range group: `<div class="range" role="group" aria-label="Graph range">` with one `<button type="button" [attr.aria-pressed]="range() === option.range" (click)="range.set(option.range)">{{ option.label }}</button>` per option.
  - Bind `[range]="range()"` on the eight graph components. Weekly distance also gets `[today]="data.heartRateTrend.windowEnd"`.
  - The `selectedHrTypeKey` and `selectedPaceTypeKey` signals stay in the page, so the type choices survive range changes (AC8.1).
- **Styles:** move the four `.range …` rules from `recovery-page.scss` to the global `styles.scss`, so both pages share them. The Recovery page looks the same as before.
- **Graph components:** each gets `readonly range = input<GraphRange>('default')` and computes `span = computed(() => rangeSpan(this.range(), <today>))`. Then:

  | Component | Shows on Default | Shows on a span | Range-empty when | Builder / child change |
  |---|---|---|---|---|
  | `WeeklyDistanceChart` (+ `today = input.required<string>()`) | `weeks.slice(-DEFAULT_WEEK_COUNT)` (9) | weeks with `weekEnd >= start` | all shown `runCount` 0 | none (gets the shown weeks); label via `chartLabel('Running kilometres per week', 'last 9 weeks', span)` |
  | `HeartRateTrendChart` | all points | points with `date >= start` | no shown points (inside the `hasEnoughData` branch) | `buildHeartRateTrendOptions(type, span = null)` adds `xAxis.min/max` when a span is given |
  | `WorkoutPaceComparisonChart` | all points | same | no shown points (after the existing "no rep pace yet" check) | `buildWorkoutPaceTrendOptions(type, span = null)` |
  | `LongRunDriftSection` → `LongRunDriftChart` (+ `span` input) | all points | same | no shown points (after `emptyKind`) | `buildLongRunDriftOptions(points, thresholds, span = null)`; label via `chartLabel` |
  | `EfficiencyFactorSection` → `EfficiencyFactorChart` (+ `span` input) | all points | same | no shown points (after `emptyText`) | `buildEfficiencyFactorOptions(points, span = null)` |
  | `TrainingLoadSection` → `TrainingLoadChart` (+ `span` input) | all days | days with `date >= start` | never | passes `{ ...data, days: shown }`; label via `chartLabel` |
  | `WellnessSection` → `WellnessChart` (+ `span` input) | `days.slice(-DEFAULT_DAYS)` (84) | days with `date >= start` | all shown days have no resting HR and no HRV (after `empty()`) | passes `{ ...data, days: shown }`; label via `chartLabel` |
  | `Vo2maxSection` → `Vo2maxChart` (+ `span` input), and passes `[range]` to `NormalizedVo2maxPanel` → `NormalizedVo2maxChart` (+ `span` input) | all weeks | weeks with `weekEnd >= start` | all shown `vo2max` null (after `emptyKind`) | labels via `chartLabel` |

  - Each builder that takes a span keeps its tooltip lookup working because it receives only the shown items.
  - The HR builder still draws the dashed trend line from `trend.startDate` to `trend.endDate`. ECharts clips line series to the axis range (`clip` defaults to true), so the line starts at the left edge.
- **Service & TS interfaces:** no service change. In `core/api/wellness.models.ts`, the shape check becomes `days.length === 90` (`HISTORY_DAYS`). In `running-dashboard.models.ts`, the `WeeklyDistance.weeks` doc comment says 14 weeks. No other interface changes.
- **States:**
  - Toggle: always shows its four buttons, with no loading, empty or error state of its own.
  - Each card, in priority order:
    1. Loading, error and settings problems: as today.
    2. The card's own empty state: as today, independent of the range.
    3. Range-empty: "No data in the last N days" in place of the chart, with the card's summaries kept.
    4. Normal: the chart with only the shown items.
  - The dashboard-wide "No runs in the last 5 months" is unchanged. It still needs no HR or pace types in 5 months, which already covers all 14 weeks.
- **Charts:**
  - Chart types, series, colours, units and tooltips are unchanged.
  - Time-axis charts (HR by type, workout pace, drift, EF) on a span: `xAxis.min = span.start` and `xAxis.max = span.end` (ISO strings, parsed by ECharts the same way as the data dates). The y axis rescales to the shown points.
  - Category-axis charts (weekly distance, training load, wellness, VO2max) get fewer or more categories.

### Files expected to change
**Backend**
- `backend/src/main/kotlin/app/stravadashboard/domain/WeeklyDistance.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/wellness/WellnessPolicy.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/wellness/WellnessSeries.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/wellness/WellnessModels.kt` (`daysWithData`)
- `backend/src/test/kotlin/app/stravadashboard/domain/AggregationsTest.kt` (9 → 14 weeks)
- `backend/src/test/kotlin/app/stravadashboard/api/RoutesTest.kt` (9 → 14)
- `backend/src/test/kotlin/app/stravadashboard/domain/wellness/WellnessSeriesTest.kt` (84 → 90, plus the AC5.2 test)
- `backend/src/test/kotlin/app/stravadashboard/api/WellnessRoutesTest.kt` (84 → 90)

**Frontend**
- `frontend/src/app/shared/chart/graph-range.ts` (new) + `graph-range.spec.ts` (new)
- `frontend/src/styles.scss`, `frontend/src/app/features/recovery/recovery-page.scss` (move `.range`)
- `frontend/src/app/features/running-dashboard/running-dashboard-page.ts`, `.html`
- `frontend/src/app/features/running-dashboard/weekly-distance-chart/weekly-distance-chart.ts`
- `frontend/src/app/features/running-dashboard/heart-rate-trend-chart/heart-rate-trend-chart.ts`, `chart-options/heart-rate-trend.options.ts`
- `frontend/src/app/features/running-dashboard/workout-pace-comparison-chart/workout-pace-comparison-chart.ts`, `chart-options/workout-pace.options.ts`
- `frontend/src/app/features/long-run-drift/long-run-drift-section.ts`, `.html`, `long-run-drift-chart/long-run-drift-chart.ts`, `long-run-drift.options.ts`
- `frontend/src/app/features/efficiency-factor/efficiency-factor-section.ts`, `.html`, `efficiency-factor-chart/efficiency-factor-chart.ts`, `efficiency-factor.options.ts`
- `frontend/src/app/features/training-load/training-load-section.ts`, `.html`, `training-load-chart/training-load-chart.ts`, `training-load.options.ts`
- `frontend/src/app/features/wellness/wellness-section.ts`, `.html`, `wellness-chart/wellness-chart.ts`, `wellness.options.ts`, `wellness.view.ts`
- `frontend/src/app/core/api/wellness.models.ts`, `frontend/src/app/core/api/running-dashboard.models.ts` (comment)
- `frontend/src/app/features/vo2max/vo2max-section.ts`, `.html`, `vo2max-chart/vo2max-chart.ts`, `vo2max.options.ts`, `normalized-vo2max-panel/normalized-vo2max-panel.ts`, `.html`, `normalized-vo2max-chart/normalized-vo2max-chart.ts`, `normalized-vo2max.options.ts`
- `frontend/src/app/testing/dashboard-fixtures.ts` (14 weeks), `frontend/src/app/testing/wellness-fixtures.ts` (90 days)
- Specs: new `running-dashboard-page.range.spec.ts`. Existing specs that break: `dashboard-cards.spec.ts` (`today` input), `wellness.options.spec.ts` (84), plus the section and option specs named in the test plan.

## Edge cases
| Case | Expected behaviour |
|---|---|
| No activities at all | Each card's existing empty state, on every range (AC7.2). |
| No activities in the picked period | "No data in the last N days" in place of the chart. Summaries stay (AC7.1). |
| One point in the period | Shown, and the axis spans the whole period (AC7.4). |
| Manual activity (no GPS) | Counted exactly where it counts today (weekly distance). The range filters by date only. |
| Activity without heart rate | Not in the HR/EF/drift points, as today. Counted in weekly distance. "Runs without HR" counts in the pickers and notes stay 5-month counts. |
| Unit conversion | None added. The frontend shows backend values as sent (km, s/km, bpm, ms). |
| Week spans DST change / time zones | Day and week bucketing stay in the backend on the run's local start date. Range edges are ISO date strings computed with `Date.UTC`, and today is the backend's `windowEnd`, so neither the browser time zone nor DST moves them (AC3.1). |
| First week only partly inside the period | Whole week shown, including runs before the start date (resolved question 2). Same for VO2max weeks. |
| Weekday changes bar count | Weekly distance: 30d shows 5–6 bars, 60d 9–10, 90d 13–14 (14 on Mon–Fri, 13 on Sat–Sun). |
| Wellness readings only 85–90 days old | The card's own empty state ("No resting HR or HRV in the last 12 weeks.") shows on every range, because card-level empty states win (AC7.2), and there are no latest tiles (AC5.2). Once the last 84 days have any reading, 90d also shows the older ones. (Amended 2026-12-12 after review: this row contradicted AC7.2.) |
| Wellness backfill not finished | Missing days are gaps (nulls), as today. |
| Range picked before a card loads | The card opens on the picked range (AC3.6). |
| Sync finishes while a range is picked | Quiet reload, range kept (AC8.3). |
| Person switch | The page is recreated (019), so it starts on Default. |
| Pinch zoom then change range | The options are replaced, so the chart shows the full picked period (024 R6 behaviour). |
| Midnight passes with the page open | Today moves when the next reload brings a new `windowEnd`. |

## Privacy
- **Data fields & sensitivity:** no new fields. The charts already show heart rate, HRV and resting HR (health data, GDPR Art. 9). The wellness response now carries 6 more days of the same fields, and the dashboard response 5 more weeks of distance and run counts. No GPS.
- **Storage & retention:** nothing new is stored. The range is a page signal, not written to `localStorage`, `sessionStorage`, URLs, cookies or the backend. Wellness retention stays 120 days.
- **Scopes / API keys:** n/a. No Garmin or Strava calls are added, and Garmin keys are untouched.
- **Applicable privacy-check items:**
  - #6 ✅: no new persisted fields.
  - #8 ✅: no new logging or `console` output.
  - #10 ✅: error responses unchanged.
  - #13 ✅: no new HTML or `[innerHTML]`. The new texts are plain interpolation, and tooltip formatters are unchanged.
  - #15 ✅: the extra weeks and days are shown by the 90d view, and no raw objects are passed through.
  - #16 ✅: no new dependency or CDN.
  - #21 ✅: fixtures use invented data.
  - Every other item is n/a: no auth, OAuth, token or retention change.

## Test plan
| AC | Test type | Test name |
|---|---|---|
| AC1.1, AC9.2 | frontend component (page) | `R1 - shows Default, 30d, 60d, 90d with Default pressed` |
| AC1.2 | frontend component (page) | `R1 - pressing a range marks only that one pressed` |
| AC1.3 | frontend component (page) | `R1 - a new page starts on Default and nothing is stored` |
| AC2.1 | frontend component (weekly chart) | `R2 - default shows the last 9 of 14 weeks` |
| AC2.2 | frontend component (wellness section) | `R2 - default shows the last 84 of 90 days` |
| AC2.3 | frontend unit (HR, pace, drift, EF option specs) | `R2 - no span leaves the options unchanged` |
| AC2.4 | frontend component (page, charts stubbed) | `R2 - back to Default restores every chart` |
| AC3.1 | frontend unit (`graph-range.spec.ts`) | `R3 - last N days end today, also across DST` |
| AC3.2 | frontend component (HR, pace charts; drift, EF sections) + unit (options) | `R3 - per-run charts show only points in the period and the axis spans it` |
| AC3.3, AC7.3 | frontend component (training load section) | `R3 - training load shows one entry per day of the period` |
| AC3.4 | frontend component (VO2max section, normalized panel) | `R3 - VO2max shows the weeks overlapping the period` |
| AC3.5 | frontend component (page) | `R3 - one click passes the range to all eight graphs` |
| AC3.6 | frontend component (drift section) | `R3 - a card that loads after the pick shows the picked range` |
| AC4.1 | backend unit (`AggregationsTest`) + route (`RoutesTest`) | `R4 - fourteen Monday to Sunday weeks ending in current week` · `R4 - dashboard sends fourteen weeks` |
| AC4.2 | frontend component (weekly chart) | `R4 - shows whole weeks overlapping the period` |
| AC4.3 | frontend component (weekly chart) | `R4 - 90d on a Saturday shows 13 weeks` |
| AC4.4 | backend unit (`WeekComparisonTest`) | `R4 - week comparison unchanged with fourteen weeks` |
| AC5.1 | backend unit (`WellnessSeriesTest`) + route (`WellnessRoutesTest`) | `R5 - ninety ascending days` · `R5 - wellness sends ninety days` |
| AC5.2 | backend unit (`WellnessSeriesTest`) | `R5 - latest and days with data use the last 84 days` |
| AC5.3 | frontend unit (`wellness.models` / section spec) | `R5 - shape check expects 90 days` |
| AC5.4 | frontend component (wellness section) | `R5 - wellness shows 30, 84 or 90 days` |
| AC6.1 | frontend component (each of the 8 cards) | `R6 - summaries unchanged on a picked range` |
| AC6.2 | frontend component (page, `HttpTestingController.verify()`) | `R6 - picking a range sends no request` |
| AC7.1 | frontend component (each card except training load) | `R7 - shows no-data text when the period is empty` |
| AC7.2 | frontend component (drift, HR, wellness) | `R7 - card empty states win over the range` |
| AC7.4 | frontend unit (drift or EF options) | `R7 - one point still spans the whole period` |
| AC8.1 | frontend component (page) | `R8 - type pickers keep their choice across ranges` |
| AC8.2 | frontend unit + manual on iPhone | `R8 - range options leave room for touch zoom` |
| AC8.3 | frontend component (one section with `SyncStore` stub) | `R8 - quiet reload after sync keeps the range` |
| AC9.1 | frontend component (charts stubbed, read `aria-label`) | `R9 - chart labels name the picked period` |
| AC9.2 | manual (desktop keyboard) | Tab to the toggle, press with Enter and Space, focus ring visible |

## Out of scope
- Per-graph range pickers.
- Remembering the choice across reloads, sessions or person switches.
- Ranges other than 30, 60 and 90 days (no custom dates, no "all time").
- Race-day form, marathon pace, the plan/build calendar, rings and headline tiles.
- Changing what any summary number calculates, including picker run counts and the HR trend note.
- The Recovery page's own 7/30/90 range (only its CSS moves).

## Suggested follow-ups
- On a picked range, make the HR trend note say "over the last 5 months" instead of "over the period", so it can't be read as the picked range.
- Show run counts for the picked range in the HR and workout-pace pickers.
- A shared range-toggle component if a third page needs one.

## Risks & decisions to confirm
- **Decision: filter in the browser, widen two backend arrays.** No new endpoint or query parameter, and no refetch on toggle, so switching is instant. The cost is 5 extra weeks in every dashboard response and 6 extra wellness days, and the frontend has to know the default sizes (9 weeks, 84 days). It already does, in its labels.
- **Decision: "last N days" = today plus the N−1 days before it, with today taken from the backend's `windowEnd`.** This matches the existing "last 30 days" in workout pace and avoids differences between the browser clock and the server.
- **Decision to confirm: toggle position.** It goes directly below the page header, above the rings, and shows in every state, like the Recovery page. The alternative is just above the graph cards.
- **Decision to confirm: one generic empty text, "No data in the last N days".**
- **Decision: the HR dashed trend line stays the 5-month line, clipped to the period, and the picker counts stay 5-month counts (S6).** The trend note "over the period" could be read as the picked range. That fix is listed as a follow-up and not built.
- **Decision: on a picked range, the y axis rescales to the shown points.** This differs from pinch zoom, which keeps the y axis fixed. Default is unchanged.
- **Decision: wellness `latest`, `daysWithData` and the readiness note keep the 84-day window,** so Default stays exactly as today even in the rare case of readings that are only 85–90 days old.
- **Note: a person switch resets the range to Default,** because the page is recreated (019). This fits "not remembered".
- **Risk:** the ECharts time-axis `min`/`max` are given as ISO date strings, which ECharts parses the same way as the data dates. If an axis looks shifted on the device, switch both to timestamps from the same parser.
- **Note:** `running-dashboard-page.scss` and `marathon-pace-section.scss` have uncommitted edits in the working tree. This spec doesn't need to touch `running-dashboard-page.scss`.
