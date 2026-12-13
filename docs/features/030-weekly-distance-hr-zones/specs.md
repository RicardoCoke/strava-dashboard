# Spec: Weekly distance bars coloured by heart-rate zone

**Feature ID:** 030 · **Status:** Approved · **Intent:** [intent.md](./intent.md) · **Date:** 2026-12-13

## Summary
Each bar in the Weekly distance chart keeps its height, the week's km, but is now stacked from four coloured segments: easy, subT, hard and a grey "no HR" segment. The backend splits each run's km by that run's share of heart-rate time in each zone. It uses the stored per-run HR histograms and the same three zones from the person's LTHR as the Training load card. It sends the km and % per zone with each week in the existing `GET /api/dashboard/running` response. The frontend stacks the segments, draws a thin outline around the current week, adds the % per zone to the tooltip, and shows a legend plus the Training load card's zones line under the chart.

## Requirements
| ID | Requirement | Priority |
|---|---|---|
| R1 | For each week, the backend splits the km of every run that has usable heart rate into easy, subT and hard. Each part is proportional to that run's seconds in the zone divided by that run's total histogram seconds. A week's zone km is the sum of its runs' parts. | Must |
| R2 | A run without usable heart rate counts all of its km as "no HR". That covers: no average HR, histogram not fetched yet (pending), histogram unavailable, or a histogram with 0 seconds. | Must |
| R3 | The four segment km (one decimal) add up exactly to the week's `distanceKm`. The four integer percents add up to 100, or are all 0 when the week has 0 km. `distanceKm` and `runCount` stay as before. | Must |
| R4 | The zones are `HrZones.of(lthr)`, the same as the Training load card's, from each person's own LTHR setting. The response carries the same zones object and label as `/api/training-load`. The Training load card and its endpoint do not change. | Must |
| R5 | `GET /api/dashboard/running` adds `weeklyDistance.zones` and a `zoneSplit` per week, exactly as in the contract below. Every other field is unchanged. | Must |
| R6 | When the person's LTHR is not set or is invalid, `zones` and every `zoneSplit` are `null`. The chart then shows plain grey bars with a one-line hint and no legend. | Must |
| R7 | The chart stacks four bar segments, bottom to top: no HR (secondary `#6f8299`), easy (accent `#00f19f`), subT (caution `#ffc857`) and hard (worse `#ff6b4a`). Only the top visible segment has rounded corners. | Must |
| R8 | The current week gets a thin outline around its whole bar, and the accent colour no longer marks it. | Must |
| R9 | The week tooltip shows the date range, total km and run count, plus "(this week)" for the current week. A second line shows the % per zone. | Must |
| R10 | A legend under the chart names easy, subT, hard and no HR with their colours. A line under the chart shows the zones label, the same text the Training load card shows. | Must |
| R11 | The zone bars work with the Default / 30d / 60d / 90d range picker (028), and the existing loading, error and empty states stay as they are. | Must |

## Acceptance criteria
Unless stated, the examples use LTHR 175, which gives easy < 153, subT 153–175 and hard > 175. Histograms are written as `{bpm: seconds}`. Every run is sport type `Run` with average HR 145 and a `COMPUTED` histogram, unless stated otherwise.

### R1: Zone split per run, summed per week
- **AC1.1** Given a week with run A, 30.0 km with `{140: 2400, 160: 600}`, and run B, 10.0 km with `{140: 2400, 180: 600}`, when `WeeklyDistance.compute(runs, today, zones)` runs, then that week has `distanceKm` 40.0. Its `zoneSplit` is easy 32.0, subT 6.0, hard 2.0 and no HR 0.0 km, with percents 80 / 15 / 5 / 0. This is the intent's S2 example.
- **AC1.2** Given a week with run A, 10.0 km with `{140: 3600}`, and run B, 10.0 km with `{180: 1800}`, then easy is 10.0 km and hard is 10.0 km, with percents 50 / 0 / 50 / 0. Each run is split by its own time share, not by the week's pooled time share, which would give 13.3 / 6.7.
- **AC1.3** Given a 4.0 km run with `{152: 60, 153: 60, 175: 60, 176: 60}`, then easy is 1.0, subT 2.0 and hard 1.0 km. 152 is easy, 153 and 175 are subT, and 176 is hard, the same as `HrZones.zoneOf`.
- **AC1.4** Given a 10.0 km run with a moving time of 3000 s whose histogram holds only `{140: 1500}` (partial HR), then easy is 10.0 km and no HR is 0.0 km. The time without HR doesn't create a no-HR part.

### R2: No HR distance
- **AC2.1** Given a week with four runs, then no HR is 26.0 km, every zone is 0.0 km, and the percents are 0 / 0 / 0 / 100. The runs are:
  - 5.0 km with `averageHeartRateBpm = null` and no histogram (manual run or old Strava run)
  - 6.0 km with average HR and `hrHistogram = null` (pending)
  - 7.0 km with an `UNAVAILABLE` histogram
  - 8.0 km with a `COMPUTED` but empty histogram `{}`
- **AC2.2** Given a 10.0 km run with a `COMPUTED` histogram `{140: 3000}` but `averageHeartRateBpm = null`, then its 10.0 km count as no HR. This is the same rule the Training load card uses to decide which runs it counts.
- **AC2.3** Given a 10.0 km run whose histogram is pending, then the week shows no HR 10.0 km. When the same run later has `{140: 3000}` stored and `compute` runs again, then the week shows easy 10.0 km and no HR 0.0 km. Past weeks may change colour once their HR has imported (resolved question 1).

### R3: Exact totals
- **AC3.1** Given a 10.0 km run with `{140: 1000, 160: 1000, 180: 1000}`, then the segments are easy 3.4, subT 3.3, hard 3.3 and no HR 0.0 km, with percents 34 / 33 / 33 / 0. Rounding uses the largest remainder: the leftover tenth goes to the largest fractional part, and a tie goes to the earlier zone in the order easy, subT, hard, no HR.
- **AC3.2** Given a 10.0 km run with `{140: 2400, 160: 600}` and a 4.0 km run without HR in the same week, then the segments are 8.0 / 2.0 / 0.0 / 4.0 km and the percents are 57 / 14 / 0 / 29, which add up to 100.
- **AC3.3** Given any runs, then for every week the four segment km add up to `distanceKm`, compared in whole tenths. Each week's `distanceKm` and `runCount` are also equal to those from `WeeklyDistance.compute(runs, today)` without zones.
- **AC3.4** Given a week with no runs, then `zoneSplit` has all four km at 0.0 and all four percents at 0. It is not null.

### R4: Same zones as Training load, per person
- **AC4.1** Given `LTHR_BPM=175`, when the dashboard and `/api/training-load` are requested, then `weeklyDistance.zones` deep-equals the training-load `zones`: `{ "lthrBpm": 175, "easyBelowBpm": 153, "hardAboveBpm": 175, "label": "Zones from LTHR 175 bpm: easy < 153 · subT 153–175 · hard > 175" }`.
- **AC4.2** Given person 1 with LTHR 175 and person 2 with LTHR 163 (invented values), when each one requests `GET /api/dashboard/running` with their own `X-Person`, then they get their own zones. Person 1's `zones.lthrBpm` is 175. Person 2's is 163, with `easyBelowBpm` 142 and `hardAboveBpm` 163, and a run of person 2 with `{150: 3000}` counts as subT. The same histogram would be easy for person 1.
- **AC4.3** `/api/training-load` responses and the Training load card are unchanged, and every existing 005 test passes without edits.

### R5: API contract
- **AC5.1** Given LTHR is set and runs are synced, when `GET /api/dashboard/running` is called, then the response is 200:
  - `weeklyDistance` has exactly the keys `weeks` and `zones`, and `weeks` still has 14 entries.
  - Each week has exactly the keys `weekStart`, `weekEnd`, `label`, `distanceKm`, `runCount`, `isCurrentWeek` and `zoneSplit`.
  - Each `zoneSplit` has exactly the keys `easyKm`, `subtKm`, `hardKm`, `noHrKm`, `easyPercent`, `subtPercent`, `hardPercent` and `noHrPercent`.
- **AC5.2** The serialized `RunningDashboardResponse` equals the contract example below, including the explicit `null`s.
- **AC5.3** `heartRateTrend`, `workoutPaceComparison` and `weekComparison` are unchanged, and their existing tests pass.

### R6: Without a usable LTHR
- **AC6.1** (backend) Given `LTHR_BPM` unset, or set to an invalid value such as `abc`, when `GET /api/dashboard/running` is called, then the response is 200 with `weeklyDistance.zones: null` and `zoneSplit: null` on every week. `distanceKm` and `runCount` are as before.
- **AC6.2** (frontend) Given `zones: null` and every `zoneSplit: null`:
  - Each bar is a single segment in `palette.secondary` with height `distanceKm`.
  - The options have no `legend`.
  - The tooltip shows only its first line.
  - The current week still has its outline (R8).
  - The line under the chart reads "Set LTHR_BPM in .env to colour the bars by heart-rate zone."

### R7: Stacked, coloured bars
- **AC7.1** Given weeks with `zoneSplit`, when `buildWeeklyDistanceOptions(weeks)` runs, then `series` starts with four bar series:
  - They are named `no HR`, `easy`, `subT` and `hard`, in that order (bottom to top), and share one `stack` value.
  - Their `itemStyle.color` is `palette.secondary`, `palette.accent`, `palette.caution` and `palette.worse`.
  - Each has one value per week: that week's `noHrKm`, `easyKm`, `subtKm` and `hardKm`.
- **AC7.2** For every week, the four zone series' values at its index add up to its `distanceKm`, so the bar height is unchanged (S1).
- **AC7.3** Only the topmost segment with km > 0 in each week has `borderRadius: [4, 4, 0, 0]`, and every other segment has 0. With a split of 32.0 / 6.0 / 2.0 / 0.0, hard is rounded. With 0 / 0 / 0 / 5.0, no HR is rounded. A 0 km week has no rounded segment.
- **AC7.4** The x-axis labels, the y-axis name `km`, `barMaxWidth: 28` and the dark styling are as before (002 R9 dark-style test still passes).

### R8: Current week outline
- **AC8.1** Given the current week among the shown weeks, then the options contain one more bar series named `This week`:
  - It is `silent: true`, not stacked, and overlaps the stacked bar (`barGap: '-100%'`).
  - Its value is `distanceKm` at the current week's index and `null` at every other index.
  - Its `itemStyle` is `{ color: 'transparent', borderColor: palette.text, borderWidth: 1, borderRadius: [4, 4, 0, 0] }`.
- **AC8.2** No data item uses a different colour because it is the current week. The current week's segments have the same zone colours as every other week.

### R9: Tooltip
- **AC9.1** Given a past week 31 Aug – 6 Sep with 40.0 km, 4 runs and percents 80 / 15 / 5 / 0, then `weekTooltipLines(week)` is `['31 Aug – 6 Sep: 40.0 km · 4 runs', 'easy 80% · subT 15% · hard 5%']`.
- **AC9.2** Given the same week marked as the current week, then the first line is `'31 Aug – 6 Sep: 40.0 km · 4 runs (this week)'`.
- **AC9.3** Zones at 0% are left out of the second line. A week with percents 0 / 0 / 0 / 100 has the second line `'no HR 100%'`. A week with `zoneSplit: null` or 0 km has only the first line.
- **AC9.4** The tooltip `formatter` gets `{ dataIndex: i }` from any of the four zone series. It returns `weekTooltipLines(weeks[i]).join('<br/>')`, which is built only from fixed labels and numbers.

### R10: Legend and zones line
- **AC10.1** Given at least one shown week with a `zoneSplit`, then `options.legend` sits at the bottom, under the x-axis labels. Its `data` is `['no HR', 'easy', 'subT', 'hard']`, so `This week` is not listed. It has `selectedMode: false`, so a click can't hide a segment and change the bar height, and `textStyle.color` is `palette.textMuted`.
- **AC10.2** Given `weekly.zones` is not null and the chart is shown, then directly under the chart the card shows `<p class="note">` with exactly `weekly.zones.label`. For LTHR 175 that is "Zones from LTHR 175 bpm: easy < 153 · subT 153–175 · hard > 175", the same text as the first line of the Training load footnote.
- **AC10.3** Given the chart is not shown because it is replaced by an empty text, then neither the note nor the legend is shown.

### R11: Range picker and states
- **AC11.1** Given 14 weeks with `zoneSplit`, today 2026-12-09 and 30d picked, then the chart shows 5 categories (9 Nov – 7 Dec). Each of the four zone series and the `This week` series has 5 values, taken from those weeks, and the outline value is at the last index. The legend and the zones note are shown.
- **AC11.2** On Default, the chart shows the last 9 weeks and its `aria-label` is still "Running kilometres per week, last 9 weeks". On a picked range, the label still ends ", last N days" (028 tests pass unchanged).
- **AC11.3** "No data in the last 30 days" (range-empty) and "No runs in the last 9 weeks" (Default-empty) still replace the chart, as in 028 AC7.1 and AC2.1.
- **AC11.4** The page-level loading ("Loading your runs…"), error ("Couldn't load your dashboard." + Retry) and "No runs in the last 5 months" states are unchanged. After a sync, the quiet reload (009 R9) redraws the bars with the new zone data and shows no loading state.

## Traceability
| Success criterion (intent) | Covered by |
|---|---|
| S1: bar height still equals the week's km | R3 (AC3.3), R7 (AC7.2) |
| S2: split by share of HR time; 40 km at 80% easy shows about 32 km easy | R1 (AC1.1–AC1.4), R3, R7 |
| S3: zone boundaries match the Training load card | R4 (AC4.1, AC4.3), R10 (AC10.2) |
| S4: runs without HR show as a grey "no HR" segment, no km missing | R2, R3 (AC3.2), R7 (AC7.1) |
| S5: current week marked by a thin outline, not the accent colour | R8 |
| S6: tooltip shows total km, runs, % per zone, "(this week)" | R9 |
| S7: legend under the chart names easy, subT, hard, no HR with colours | R10 (AC10.1) |
| S8: works with Default / 30d / 60d / 90d | R11 |
| S9: each person sees their own zones from their own LTHR | R4 (AC4.2), R6 |

## Design

### Data from Garmin / Strava
- **Endpoints, scopes, pagination:** none new. This feature makes no Garmin, Strava or Open-Meteo calls. It reads what the background sync already stores in each person's SQLite file: run distance, `startLocal`, average HR and the per-run HR histogram (seconds per bpm). Since 021 the sync builds histograms from the Garmin heart-rate stream (`SyncService.fetchHrStream`). Runs synced from Strava before 021 keep whatever histogram they got back then.
- **Sync & caching:** unchanged. The split is computed on each request from the stored data, and nothing derived is stored. 14 weeks fall well inside the 6 months of synced history.
- **Errors:** unchanged. A Garmin 429, a rejected key or a network failure only delays histogram fetches in the sync, as today. Those runs keep `hrHistogram = null` and show as no HR until a later sync stores the histogram. The quiet reload after that sync (009) then recolours the bars. Expired or rejected keys keep showing in the sync banner as today.

### Domain model & logic
**New `domain/WeeklyZoneSplit.kt`** (pure, unit-tested):
```kotlin
/** Km and share of the week's km per heart-rate zone (030). Km add up to the week's distanceKm. */
data class WeekZoneSplit(
    val easyKm: Double,
    val subtKm: Double,
    val hardKm: Double,
    val noHrKm: Double,
    val easyPercent: Int,
    val subtPercent: Int,
    val hardPercent: Int,
    val noHrPercent: Int,
)

object WeeklyZoneSplit {
    fun of(runs: List<RunActivity>, distanceKm: Double, zones: HrZones): WeekZoneSplit
    /** Largest remainder: whole numbers adding up to [total]; ties go to the earlier index. */
    fun apportion(raw: List<Double>, total: Int): List<Int>
}
```
Algorithm for one week (`runs` are that week's `Run`-type runs, as `WeeklyDistance` already filters them):
1. For each run, the usable histogram is `TrainingLoadCalculator.countedHistogram(run)` (average HR present and status `COMPUTED`), kept only when its total seconds are > 0. Otherwise the run is no HR (R2).
2. For a run with a usable histogram, each zone gets `run.distance.value × zoneSeconds / totalSeconds` metres. `zoneSeconds` sums `secondsByBpm` over the bpm values for which `zones.zoneOf(bpm)` is that zone. A no-HR run adds its whole `distance.value` to no HR.
3. Sum the metres per zone over the week, in the order easy, subT, hard, no HR. Raw tenths of a km are `metres / 100`.
4. The total is `round(distanceKm × 10)`. `distanceKm` already has one decimal, so this is exact. The tenths are `apportion(rawTenths, total)`, and each km is `tenths / 10.0`. This gives R3: the four km always add up to `distanceKm`.
5. The percents are all 0 when the total is 0. Otherwise they are `apportion(tenths.map { it × 100.0 / total }, 100)`, so a zone with 0.0 km always has 0%.
- `apportion` floors every raw value, then gives +1 to the `total − sum(floors)` entries with the largest fractional parts, with ties to the earlier index. The leftover is always between 0 and `raw.size`, so it does a `require` on that.
- Units: metres in, km with one decimal and integer percents out. All conversion happens here, and the frontend converts nothing.
- Time zones: weeks are still Monday–Sunday by the run's `startLocal` date (the equivalent of `start_date_local`), via `WeeklyDistance.weekStartOf`. Histograms have no time stamps, so the split doesn't depend on any time zone.

**Changed:**
- `WeeklyDistance.kt`:
  - `WeekTotal` gains `val zoneSplit: WeekZoneSplit? = null`.
  - `compute(runs, today, zones: HrZones? = null)` sets `zoneSplit = zones?.let { WeeklyZoneSplit.of(weekRuns, distanceKm, it) }`.
  - Other callers (week comparison, tests) are unchanged.
- `TrainingLoadCalculator.countedHistogram`: `private` → public, so both features count exactly the same runs. This is a visibility change only, with no behaviour change to the Training load card.
- `RunningDashboardService(runs, lthr: LthrSetting, clock, zone)`:
  - Computes `zones = (lthr as? LthrSetting.Valid)?.let { HrZones.of(it.lthr) }`, the same pattern as `WeeklySummaryService` and `RaceDayFormService`, and passes it to `WeeklyDistance.compute`.
  - `RunningDashboard` gains `val zones: HrZones?`.
  - `WeekComparison` keeps receiving the same `weeks`, and only reads `distanceKm`.
- `PersonStack.kt`: `RunningDashboardService(runs, settings.lthr, clock, zone)`, so each person uses their own `LTHR_BPM` / `MARINA_LTHR_BPM` (S9).

### Persistence
None. No tables or columns change. The histograms (feature 005) and distances are already stored, and the split isn't persisted.

### Backend API
**`GET /api/dashboard/running`**: no login, and `X-Person` picks the person, as today. There are no new parameters. `weeklyDistance` gains `zones`, and each week gains `zoneSplit`. Everything else is unchanged (specs 001, 003, 006, 007, 010, 028).

With a valid LTHR:
```json
{
  "weeklyDistance": {
    "weeks": [
      { "weekStart": "2026-09-07", "weekEnd": "2026-09-13", "label": "7 Sep", "distanceKm": 40.0, "runCount": 4,
        "isCurrentWeek": false,
        "zoneSplit": { "easyKm": 32.0, "subtKm": 6.0, "hardKm": 2.0, "noHrKm": 0.0,
                       "easyPercent": 80, "subtPercent": 15, "hardPercent": 5, "noHrPercent": 0 } },
      "… 12 more weeks, ascending …",
      { "weekStart": "2026-12-07", "weekEnd": "2026-12-13", "label": "7 Dec", "distanceKm": 14.0, "runCount": 2,
        "isCurrentWeek": true,
        "zoneSplit": { "easyKm": 8.0, "subtKm": 2.0, "hardKm": 0.0, "noHrKm": 4.0,
                       "easyPercent": 57, "subtPercent": 14, "hardPercent": 0, "noHrPercent": 29 } }
    ],
    "zones": { "lthrBpm": 175, "easyBelowBpm": 153, "hardAboveBpm": 175,
               "label": "Zones from LTHR 175 bpm: easy < 153 · subT 153–175 · hard > 175" }
  },
  "heartRateTrend": { "…": "unchanged" },
  "workoutPaceComparison": { "…": "unchanged" },
  "weekComparison": { "…": "unchanged" }
}
```
With `LTHR_BPM` unset or invalid: `"zones": null` and `"zoneSplit": null` on every week. Every other field is the same.

- **Types and units:**
  - `*Km` are numbers in km with one decimal, ≥ 0, and per week they add up exactly to `distanceKm`.
  - `*Percent` are ints from 0 to 100 that add up to 100, or are all 0 when `distanceKm` is 0. They are each zone's share of the week's km, no HR included.
  - `zones` is the existing `LoadZonesDto` from `/api/training-load` (`lthrBpm`, `easyBelowBpm` and `hardAboveBpm` are ints in bpm, and `label` is a string), built by the same mapper.
- **DTOs** (`api/RunningDashboardDtos.kt`):
  - `WeeklyDistanceDto(weeks, zones: LoadZonesDto?)`.
  - `WeekTotalDto(…, zoneSplit: WeekZoneSplitDto?)`.
  - New `WeekZoneSplitDto` with the eight fields above.
  - No default values, so the fields are always encoded, `null` included.
- **Mappers:** `RunningDashboardMappers.kt` maps the new fields. `TrainingLoadMappers.kt`'s `HrZones.toDto()` goes from `private` to `internal` and is reused, so the label text is identical by construction (S3).
- **Errors:** unchanged. No new error codes, and a missing or invalid LTHR is not an error here (R6).
- `/api/training-load` is unchanged.

### Frontend (Angular)
- **Route / page:** no new route. The chart stays inside `RunningDashboardPage` (`features/running-dashboard/`), and the page passes `[weekly]`, `[today]` and `[range]` as today.
- **TS interfaces** (`core/api/running-dashboard.models.ts`, matching the JSON above):
  ```ts
  import { LoadZones } from './training-load.models';

  /** Km and share of the week's km per heart-rate zone (030); km add up to distanceKm, percents to 100 (all 0 for 0 km). */
  export interface WeekZoneSplit {
    easyKm: number;
    subtKm: number;
    hardKm: number;
    noHrKm: number;
    easyPercent: number;
    subtPercent: number;
    hardPercent: number;
    noHrPercent: number;
  }

  export interface WeekTotal {
    // …existing fields…
    /** Null when the person's LTHR isn't set or is invalid. */
    zoneSplit: WeekZoneSplit | null;
  }

  export interface WeeklyDistance {
    weeks: WeekTotal[];
    /** The Training load card's zones (same label); null when LTHR isn't set or is invalid. */
    zones: LoadZones | null;
  }
  ```
  The service doesn't change.
- **Option builder** (`chart-options/weekly-distance.options.ts`, pure): `buildWeeklyDistanceOptions(weeks: WeekTotal[]): EChartsOption`, with the same signature.
  - **Zone series:** four stacked bar series, bottom to top `no HR`, `easy`, `subT` and `hard`, in `palette.secondary`, `palette.accent`, `palette.caution` and `palette.worse`. Each value is `zoneSplit?.<zone>Km`. When `zoneSplit` is null, `no HR` gets `distanceKm` and the other three are 0, so each bar is one grey segment (R6).
  - **Rounded tops:** the topmost segment with km > 0 gets `borderRadius: [4, 4, 0, 0]`.
  - **Outline series:** `This week`, silent, not stacked, `barGap: '-100%'`, as in AC8.1.
  - **Legend:** shown at the bottom, as in AC10.1, only when some week has a `zoneSplit`. The grid's bottom margin grows to make room for it.
  - **Tooltip:** `trigger: 'item'` as today. `weekTooltipLines(week): string[]` replaces `weekTooltip(week)`, and the formatter joins the lines with `'<br/>'` (the same as the VO2max tooltip).
  - **Colours:** all from the existing `palette.ts` keys, with no new palette entries.
- **Component** (`weekly-distance-chart/weekly-distance-chart.ts`):
  - Under `<app-chart>`, inside the `hasRuns()` branch, it shows `<p class="note">{{ zonesNote() }}</p>`. `zonesNote` is `weekly().zones?.label ?? 'Set LTHR_BPM in .env to colour the bars by heart-rate zone.'`, and `.note` is the existing global muted style.
  - The range filtering, label and empty texts are unchanged (028).
- **States:**
  - **Loading:** the page's "Loading your runs…" spinner, unchanged. The card isn't rendered yet.
  - **Error:** the page's "Couldn't load your dashboard." with Retry, unchanged.
  - **Empty:**
    - The page-level "No runs in the last 5 months" is unchanged.
    - Inside the card, "No runs in the last 9 weeks" (Default) or "No data in the last N days" (picked range) replaces the chart.
    - Neither the legend nor the zones note is shown.
  - **Normal:** the stacked bars, the legend under the x axis, and the zones note under the chart.
  - **Normal without LTHR (R6):** grey single-segment bars with the outline, no legend, and the LTHR hint as the note.
- **Chart:** a category x axis with the week labels as today, and a value y axis named `km`.
  - **Series:** four stacked bars in km plus the silent outline bar.
  - **Tooltip:** "31 Aug – 6 Sep: 40.0 km · 4 runs (this week)" followed by "easy 80% · subT 15% · hard 5%".
  - **Accessibility:** the chart's `aria-label` is unchanged. The zones note is plain HTML text, so screen readers get the zone bounds.

### Files expected to change
**Backend**
- `backend/src/main/kotlin/app/stravadashboard/domain/WeeklyZoneSplit.kt` (new)
- `backend/src/main/kotlin/app/stravadashboard/domain/WeeklyDistance.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/RunningDashboardService.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/trainingload/TrainingLoadCalculator.kt` (`countedHistogram` visibility only)
- `backend/src/main/kotlin/app/stravadashboard/PersonStack.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/RunningDashboardDtos.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/RunningDashboardMappers.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/TrainingLoadMappers.kt` (`HrZones.toDto()` visibility only)
- Tests:
  - `backend/src/test/kotlin/app/stravadashboard/domain/WeeklyZoneSplitTest.kt` (new)
  - `backend/src/test/kotlin/app/stravadashboard/api/WeeklyZonesRoutesTest.kt` (new, seeded the same way as `TrainingLoadRoutesTest`)
  - `backend/src/test/kotlin/app/stravadashboard/api/RunningDashboardContractTest.kt`
  - `backend/src/test/kotlin/app/stravadashboard/api/RoutesTest.kt` (week key set)
  - `backend/src/test/kotlin/app/stravadashboard/api/PersonIsolationTest.kt`

**Frontend**
- `frontend/src/app/core/api/running-dashboard.models.ts`
- `frontend/src/app/features/running-dashboard/chart-options/weekly-distance.options.ts`
- `frontend/src/app/features/running-dashboard/chart-options/weekly-distance.options.spec.ts` (new)
- `frontend/src/app/features/running-dashboard/chart-options/chart-options.spec.ts` (the 001 R8 weekly test: colour and tooltip parts move to the new spec)
- `frontend/src/app/features/running-dashboard/chart-options/chart-theme.spec.ts` (the 002 R9 "secondary bars with accent current week" test is rewritten for R7/R8)
- `frontend/src/app/features/running-dashboard/weekly-distance-chart/weekly-distance-chart.ts` and `.spec.ts`
- `frontend/src/app/testing/dashboard-fixtures.ts` (`week()` gets a `zoneSplit`, and `dashboard()` gets `zones`)
- Specs that build `weeklyDistance` literals and need `zones` added: `dashboard-shell.spec.ts`, `dashboard-cards.spec.ts`, `headline-tiles/headline-tiles.model.spec.ts` and `running-dashboard-page.redesign.spec.ts`

## Edge cases
| Case | Expected behaviour |
|---|---|
| No activities in range | The card's empty texts as today ("No runs in the last 9 weeks" / "No data in the last N days"), with no legend and no note. Empty weeks between runs are 0-height bars with an all-zero `zoneSplit`. |
| Manual activity (no GPS) | Its km are in the week's `distanceKm` as today. Without HR it's all no HR, and with an HR histogram it is split normally. GPS is never read. |
| Activity without heart rate (no average HR, old Strava run, no strap) | All of its km are no HR (AC2.1). |
| HR still importing (`hrHistogram = null`) | All no HR until a sync stores the histogram. Then the bar recolours on the quiet reload (AC2.3). |
| HR histogram `UNAVAILABLE`, or `COMPUTED` with 0 seconds (all gaps > 30 s) | All no HR. The zero-seconds guard avoids a division by zero (AC2.1). |
| Partial HR (strap dropped out) | The run is split by the share of the time that has HR, and the rest of the run is not counted as no HR (AC1.4). |
| Run with HR but 0 m distance | Adds 0 km to every segment and still counts in `runCount`. |
| Non-`Run` sport types (walk, ride, trail) | Excluded, as today. |
| bpm exactly on a boundary | `HrZones.zoneOf`: below `easyBelowBpm` is easy, up to and including LTHR is subT, above it is hard (AC1.3). |
| Rounding | The largest remainder makes the segment km add up exactly to `distanceKm`, and the percents to 100 (AC3.1–AC3.3). |
| LTHR not set or invalid for a person | `zones`/`zoneSplit` are null, with grey bars, no legend and the LTHR hint. Other cards are unaffected (R6). |
| LTHR changed in `.env` and the backend restarted | Every week is recomputed with the new zones on the next request, because nothing derived is stored. |
| The two people have different LTHRs | Each one's zones and split come from their own setting (AC4.2). |
| Current week with 0 km so far | The outline has height 0, so nothing is drawn, the same as the old accent bar. |
| Week spans a DST change / time zones | Weeks are Monday–Sunday by `startLocal` date in the backend, unchanged. The split uses histograms without time stamps, so neither DST nor the browser's time zone affects it. |
| Unit conversion | Metres → km (one decimal) and the percents are computed in the backend. The frontend shows the values as sent. No pace is involved. |
| Light/dark styling (intent assumption 4) | The app has only the dark theme (`palette.ts`, `styles.scss`). The four colours are the existing dark-theme palette values and are readable on `surface #17191c`. |

## Privacy
- **Data fields & sensitivity:**
  - **Read:** per-run HR histograms (seconds per bpm) and average HR, which are health data under GDPR Art. 9, plus run distance and local start date.
  - **Sent to the browser:** only per-week km and integer % per zone, plus the person's zone bounds (`lthrBpm`, `easyBelowBpm`, `hardAboveBpm` and the label). `/api/training-load` already sends the same zone bounds.
  - **Not sent:** no per-run zone data, no HR series and no GPS.
- **Storage & retention:** nothing new is stored. The split is computed per request from existing rows. The browser keeps the response in memory only, never in `localStorage`, `sessionStorage` or URLs.
- **Scopes / API keys:** n/a. There are no Garmin or Strava calls, and the Garmin keys are untouched and never in responses.
- **Applicable privacy-check items:**
  - #1 ✅: no secrets. Test fixtures use invented runs and histograms.
  - #2 ✅: keys stay in the backend, and the response gains only aggregates.
  - #6 ✅: no new persisted fields.
  - #7 ✅: GPS is not read or stored.
  - #8 ✅: no new logging. Histograms, bpm values and LTHR are never logged (`LthrSetting.Valid.toString()` is already redacted).
  - #10 ✅: no new error responses.
  - #13 ✅: the tooltip HTML is built only from fixed labels ("easy", "subT", "hard", "no HR", "(this week)") and numbers, and holds no activity names. The zones note uses normal interpolation.
  - #15 ✅: only the aggregated fields the chart needs, with no raw objects.
  - #16 ✅: no new dependencies or CDNs.
  - #21 ✅: invented test data.
  - Every other item is n/a: no auth, OAuth, retention or deletion change.

## Test plan
| AC | Test type | Test name |
|---|---|---|
| AC1.1 | backend unit (`WeeklyZoneSplitTest`) | `030 R1 - a 40 km week with 80 percent easy time shows 32 km easy` |
| AC1.2 | backend unit | `030 R1 - each run is split by its own time share` |
| AC1.3 | backend unit | `030 R1 - boundary bpm fall in the same zones as training load` |
| AC1.4 | backend unit | `030 R1 - partial heart rate splits the whole run by the time with heart rate` |
| AC2.1 | backend unit | `030 R2 - runs without usable heart rate count wholly as no HR` |
| AC2.2 | backend unit | `030 R2 - histogram without average heart rate is no HR like training load` |
| AC2.3 | backend unit | `030 R2 - a week recolours once its heart rate has imported` |
| AC3.1 | backend unit | `030 R3 - largest remainder keeps segments equal to the week total` |
| AC3.2 | backend unit | `030 R3 - percents add up to 100 with no HR included` |
| AC3.3 | backend unit | `030 R3 - totals and run counts are unchanged by the split` |
| AC3.4 | backend unit | `030 R3 - empty week has an all zero split` |
| AC4.1 | backend route (`WeeklyZonesRoutesTest`) | `030 R4 - dashboard zones equal training load zones` |
| AC4.2 | backend route (`PersonIsolationTest`) | `030 R4 - weekly zones follow each person's LTHR` |
| AC4.3 | existing 005 tests, unmodified | (existing `TrainingLoad*Test` suites) |
| AC5.1 | backend route (`RoutesTest` + `WeeklyZonesRoutesTest`) | `R2 - dashboard JSON matches contract` (updated key sets) · `030 R5 - weekly distance carries zones and a split per week` |
| AC5.2 | backend unit (`RunningDashboardContractTest`) | `R2 - dashboard JSON matches the full contract including nested objects and nulls` (updated) |
| AC5.3 | existing dashboard tests | (existing, with keys unchanged) |
| AC6.1 | backend route (`WeeklyZonesRoutesTest`) | `030 R6 - without a valid LTHR zones and splits are null` |
| AC6.2 | frontend unit (options) + component | `R6 - without zones the bars are plain grey with no legend` · `R6 - shows the LTHR hint under the chart` |
| AC7.1 | frontend unit (`weekly-distance.options.spec.ts`) | `R7 - four stacked zone series in zone colours` |
| AC7.2 | frontend unit | `R7 - segments add up to the week's km` |
| AC7.3 | frontend unit | `R7 - only the top visible segment is rounded` |
| AC7.4 | frontend unit (`chart-theme.spec.ts`, `chart-options.spec.ts`) | `002 R9 - all charts use dark axis grid and tooltip style` · `R8 - weekly options have km axis and labels` (updated) |
| AC8.1, AC8.2 | frontend unit | `R8 - current week has a thin outline and no accent colour` |
| AC9.1, AC9.2 | frontend unit | `R9 - tooltip shows km, runs and percent per zone` |
| AC9.3 | frontend unit | `R9 - zero zones and missing splits leave lines out` |
| AC9.4 | frontend unit | `R9 - formatter joins the week's lines for any segment` |
| AC10.1 | frontend unit | `R10 - legend under the chart names the four zones and cannot hide them` |
| AC10.2 | frontend component (`weekly-distance-chart.spec.ts`) | `R10 - shows the training load zones label under the chart` |
| AC10.3 | frontend component | `R10 - no note or legend with an empty text` |
| AC11.1 | frontend component | `R11 - 30d shows five zoned weeks with the outline last` |
| AC11.2, AC11.3 | existing 028 component tests | `R2 - default shows the last 9 of 14 weeks` · `R7 - shows no-data text when the period is empty` (unchanged, pass) |
| AC11.4 | existing page tests | (existing loading, error, empty and 009 quiet-reload specs pass) |
| R7–R10 visual | manual on iPhone and desktop | Colours readable, outline visible around the whole current bar, legend under the axis labels |

## Out of scope
From the intent's non-goals:
- A toggle back to plain single-colour bars. The R6 grey bars are a fallback for a missing setting, not a toggle.
- A per-run zone breakdown.
- A zone-settings UI. Zones keep coming from `LTHR_BPM` (and `MARINA_LTHR_BPM`) in `.env`.
- 5-zone models like Zwift or Runalyze use.
- Any change to the Training load card, its endpoint or its numbers.
- Changes to other charts.

Also deferred:
- Changing the chart's `aria-label`.
- Showing time in zone (minutes) in the tooltip.

## Suggested follow-ups
- A tooltip hint such as "2 runs still importing HR" when part of the no-HR segment is only pending.
- ECharts `aria.decal` patterns on the segments for colour-blind readability.
- Mention the zones in the chart's `aria-label`.

## Risks & decisions to confirm
- **Decision to confirm: per-run split (intent assumption 1).** Each run's km is split by that run's own time share, then summed. A week with an easy hour (10 km) and a hard half-hour (10 km) shows 10 / 10 km, not the 13.3 / 6.7 that the week's pooled time share would give (AC1.2). So S2's "80% easy time gives about 32 km" holds only approximately when runs differ in pace, which is why the intent says "about".
- **Decision to confirm: the tooltip % is each zone's share of the week's km, no HR included,** so the numbers match the bar segments and add up to 100. It is not the share of HR time. For a single run with HR the two are the same.
- **Decided (user): stack order bottom to top is no HR, easy, subT, hard.** Grey sits at the base and intensity rises upwards.
- **Decision to confirm: a zones line under the chart** with the Training load card's exact label. This makes S3 visible and gives screen readers the bounds. The intent's S7 only asks for the legend.
- **Decision to confirm: no usable LTHR gives grey bars, no legend, and the hint "Set LTHR_BPM in .env to colour the bars by heart-rate zone."** Both people have an LTHR set today, so this is only a fallback.
- **Decision: reuse instead of copy.**
  - `HrZones.of`, `LoadZonesDto`, `HrZones.toDto()` (now `internal`) and `TrainingLoadCalculator.countedHistogram` (now public) are reused, so zones, label and counted runs can't drift from the Training load card.
  - Only visibility changes. The card's behaviour and tests are untouched.
- **Decision: largest-remainder rounding** for km tenths and percents, so S1 holds exactly and not just to within ±0.1 km.
- **Supersedes 002:** "secondary bars with an accent current week" (002 R9) is replaced by zone colours and the outline (S5). That 002 test is rewritten, not deleted.
- **Risk: outline alignment.** The outline is a silent, unstacked bar series overlapping the stack via `barGap: '-100%'`. If it is misaligned on a device, fall back to a 1 px `palette.text` border on the current week's segments. That draws lines between segments.
- **Risk: colour-blind readability.** Green, yellow and red-orange can be hard to tell apart. The legend, the zones line and the tooltip % carry the same information as text, and decals are a follow-up.
- **Note:** past weeks change colour once their HR finishes importing (resolved question 1). The ECharts legend is drawn on the canvas, so it isn't read by screen readers, but the zones note is.
- **Note:** the app has no light theme, so intent assumption 4 only applies to the dark palette.
