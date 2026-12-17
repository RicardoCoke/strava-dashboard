# Spec: Compare page with stacked graphs, intervals-only view and seven heart-rate zones

**Feature ID:** 035 · **Status:** Approved · **Intent:** [intent.md](./intent.md) · **Date:** 2026-12-16

## Summary
The Compare page's single overlay chart becomes up to four stacked graphs (pace, power, heart rate, cadence) with one x-axis and one cursor, a lap strip per run above them, and a switch per run. When both runs are interval workouts, the page opens on an intervals-only view in which rep N starts at the same x for both runs, and the table compares the reps; other pairs get a table per kilometre. Seven heart-rate zones, worked out from the person's LTHR, are added to Compare and replace easy / subT / hard in the weekly distance bars (030) and the calendar (031). Training load, form and race-day numbers keep their three zones.

## Requirements
| ID | Requirement | Priority |
|---|---|---|
| R1 | One Garmin call per run returns speed, heart rate, distance, power, cadence and timed laps from the activity file. Nothing new is stored | Must |
| R2 | Each run's chart points carry pace, heart rate, power and cadence | Must |
| R3 | The page shows one graph per metric, stacked, with a shared x-axis, a small y-axis, one colour per run and a light fill | Must |
| R4 | One cursor crosses all graphs, and each graph's label shows both runs' values there | Must |
| R5 | Each graph can be collapsed; the open ones share the freed height; the choice is remembered in the browser | Must |
| R6 | Each run can be switched on or off, and everything of that run goes with it | Must |
| R7 | One lap strip per run above the graphs, and faint lap-boundary lines through all graphs | Must |
| R8 | Reps come from the laps; the 025 fastest-window search is used only when the laps don't fit the session | Must |
| R9 | The backend lays out an intervals-only version of both runs, with rep N at the same x for both | Must |
| R10 | A "Whole run / Intervals only" switch, opening on intervals only when that view exists, and disabled with a reason otherwise | Must |
| R11 | One comparison table: a row per rep, per piece (different rep lengths) or per km, with pace, heart rate, power, cadence and the difference | Must |
| R12 | Missing power, cadence or heart rate, and per-km-only runs, are shown without errors | Must |
| R13 | Seven heart-rate zones are worked out from the person's LTHR, in one place in the backend, with one set of colours | Must |
| R14 | Compare has a time-in-zone table for both runs | Must |
| R15 | The weekly distance bars use the seven zones | Must |
| R16 | The calendar's zone bars use the seven zones; the week's zone-mix word doesn't change | Must |
| R17 | Training load, form, fitness, fatigue, ramp, strain and race-day values don't change | Must |
| R18 | Zoom works as in 025, lap strips move with the graphs, and the page is usable at 360 px | Must |

## Acceptance criteria

**Conventions.** "Earlier" / "later", run labels (`Earlier · 10 Nov`) and "cut-over" are as in 025. A *stream pair* is a comparison with `resolution: "stream"`, a *per-km pair* one with `"splits"`. Examples use LTHR 175 unless stated. All test data is invented. `M` is the planned rep length in minutes and `N` the planned number of reps, both from `RunClassifier`.

### R1: One Garmin call per run
- **AC1.1** Given a FIT file whose records have `power` 280 and `cadence` 88 with `fractional_cadence` 0.5, when it is parsed, then the sample has power 280 W and cadence 177 steps per minute (2 × (88 + 0.5)). A missing `fractional_cadence` counts as 0. A record without power or cadence has null for that field. Power in a Stryd pod's developer field named `Power` is used when the standard field is missing.
- **AC1.2** Given two lap messages with `start_time` 0 s and 900 s after the first record, then the laps' start seconds are 0 and 900. Given a lap without `start_time`, then it starts where the previous lap ended (0 for the first).
- **AC1.3** Given both runs pass 025's up-front checks, when they are compared, then exactly one `ActivitySource.runStream(id)` call is made per run, earlier first, each taking one budget unit. The old second call for a run without heart rate is gone.
- **AC1.4** Given the file has no usable speed samples, or there is no file, then `runStream` is `NotFound` and the pair falls back with `noDetailFile`. `callLimit`, `rateLimited`, `garminUnavailable`, `notConfigured` and `beforeGarmin` behave as in 025 R5. The `treadmill` reason is gone: treadmill files are fetched like any other.
- **AC1.5** Given a file without heart rate, power or cadence, then `runStream` still succeeds, and the missing streams are null. A power or cadence stream of only zeros (a pod that was not connected) is null too.
- **AC1.6** After a comparison, nothing has been written to the run store or the sync state, and no log line contains a sample value.
- **AC1.7** Positions are still never read: `FitSample` has no position field (021 test stays green).

### R2: Chart points
- **AC2.1** Given 1 Hz samples from 0 to 60 s at 4.0 m/s, 150 bpm, 280 W and 176 spm, then there are 6 points and the first is `{distanceKm: 0.04, timeSeconds: 10, paceSecondsPerKm: 250, heartRateBpm: 150, powerWatts: 280, cadenceSpm: 176}`.
- **AC2.2** Power and cadence use 025's time-weighted mean (AC6.3 there: a sample holds until the next one, gaps over 30 s are skipped), rounded half-up. Power of 0 W counts. Cadence of 0 and heart rate of 0 or less are skipped. A bucket without a sample has null for all four metrics.
- **AC2.3** Given every speed sample also has the file's own cumulative distance, then positions and paces come from that distance (minus its first value), so a run Garmin shows as 11.23 km ends at 11.23 km on the axis. Otherwise the speed is integrated as in 025.
- **AC2.4** Split points have `powerWatts: null` and `cadenceSpm: null`; their other fields are as in 025 AC6.4.

### R3: Stacked graphs
- **AC3.1** Given a stream pair with all metrics, then the chart has four grids in the order pace, power, heart rate, cadence, all with the same left and right edge. Every x-axis has `min: 0` and the same `max`: the largest end of either run's points or laps, whether or not that run is switched on. Only the lowest open graph shows x-axis labels and the axis name.
- **AC3.2** Each graph has one line per switched-on run: earlier `palette.secondary`, later `palette.accent`, width 1.5, with an area fill of the same colour at opacity 0.12 down to the bottom of the graph. The pace axis is inverted (faster is higher), so its fill uses `origin: 'end'`; the others use `'start'`. `connectNulls` is false. Symbols show only for a per-km pair.
- **AC3.3** Each y-axis has exactly two labels, its minimum and maximum, taken from the switched-on runs' points in the current view (pace as `m:ss`, the rest as whole numbers). When they are equal, the axis runs from value − 1 to value + 1.
- **AC3.4** The chart's accessible label is `Pace, power, heart rate and cadence of two runs by distance` (or `by time`), naming only the metrics that are shown, with `, intervals only` added in that view.
- **AC3.5** The distance / time switch works as in 025 AC7.2 in both views and sends no request. The 025 legend, floating tooltip and "Solid line: pace · dashed line: heart rate" caption are removed.

### R4: Shared cursor
- **AC4.1** Given the pointer moves over, or a finger taps, any graph, then a vertical line shows at that x in every open graph, and the x value shows at the bottom axis (`2.40 km`, or `12:30` in time).
- **AC4.2** Each graph's label row reads its name and unit, then one value per switched-on run beside a dot in the run's colour, for example `Pace /km  ● 4:10  ● 4:05`. Units are `/km`, `W`, `bpm` and `spm`.
- **AC4.3** A run's value at x is that of its first point at or after x (a point stands for the bucket or kilometre that ends there). It is `—` when that value is null, when x is past the run's last point, and when x falls in an intervals-only gap (AC9.4).
- **AC4.4** Without a cursor (before the first hover, or after the pointer leaves) the values read `—`.

### R5: Collapsing graphs
- **AC5.1** Each label row is a button with `aria-expanded`. Clicking it removes or restores the graph; the label row stays.
- **AC5.2** The open graphs share 360 px equally: four open are 90 px each, two open are 180 px each. With none open, the label rows remain and no chart is drawn.
- **AC5.3** Given power and cadence are collapsed, when the page is opened again, then both are still collapsed, for either person. They are stored as `["power","cadence"]` under the localStorage key `sd.compare.collapsedGraphs`. Missing, malformed or unavailable storage means nothing is collapsed.
- **AC5.4** Collapsing keeps the visible x window.

### R6: Run switches
- **AC6.1** A `role="group"` with `aria-label="Runs shown"` holds one button per run: a dot in the run's colour and the run label, with `aria-pressed`. Both are pressed when a pair is loaded, also after a switch-off in the previous pair.
- **AC6.2** Given the earlier run is switched off, then its lines, cursor values, lap strip and lap-boundary lines are gone, as are its columns in the stats, comparison and time-in-zone tables. The Difference column is hidden too. The later run stays where it was on the x-axis.
- **AC6.3** Given both are switched off, then the graphs and tables are replaced by "Both runs are switched off."
- **AC6.4** Switching a run sends no request and keeps the visible x window.

### R7: Lap strips and boundaries
- **AC7.1** Given a stream pair, then each run's `laps` has one block per file lap longer than 0 s, clipped to the run's points. Its start and end are given in km and in seconds, on the same scale as the points.
- **AC7.2** Given a 360 s lap covering 1440 m at 165 bpm and 285 W, then its block is `durationSeconds 360, paceSecondsPerKm 250, powerWatts 285, heartRateBpm 165, zone 4, lthrPercent 94`. Zone and percentage are worked out from the rounded bpm; the percentage is rounded half-up (165 / 175 = 94.3 → 94).
- **AC7.3** Given a per-km pair, then `laps` comes from the stored laps. Km positions are the cumulative lap distances, seconds are read off the run's split points at those distances (linear in between), and `powerWatts` is null. A run without points or stored laps has `laps: []` and no strip.
- **AC7.4** Each switched-on run has a strip above the graphs, in its own colour, aligned with the graphs' plot area. A block's left edge and width follow its start and end on the current axis. Both strips end at the same point, so the shorter run's blocks no longer sit exactly above its part of the graphs. In the intervals view lap j of one run pairs with lap j of the other (rep, recovery, rep…) and both blocks span from the later start to the later end, so each rep's two cards start and end together; a lap the other run lacks follows on. In the whole-run view each strip uses its own run's length. It is a card with the time `6:00`, the pace `4:10` in large type, heart rate `165` and power `285 W` with icons, a pill `Z4 94%` in the zone's colour, and a bar in the run's colour along the bottom. Values that are missing are left out. A narrow card drops the clock and power icons and the percentage, but keeps the heart (unless the card is too narrow for it and three digits); a very narrow one, such as a short recovery, is a thin bar.
- **AC7.5** A block narrower than 2 rem hides its text. Every block has the full text as `title` and accessible name, for example `6:00 · 4:10 /km · 285 W · 165 bpm · Z4 SubThreshold · 94% of LTHR`, in the form `<duration> · <pace> /km · <power> W · <bpm> bpm · Z<n> <zone name> · <percent>% of LTHR`, with missing parts left out.
- **AC7.6** Each switched-on run draws a vertical line in its own colour at opacity 0.25 at every lap start and end, in every open graph.
- **AC7.7** Given no valid LTHR, then `zone` and `lthrPercent` are null and those two lines are missing.

### R8: Finding the reps
- **AC8.1** Laps fit an `NxM` session when all of these hold:
  1. At least N laps last between 50 % and 115 % of M minutes and have a distance above 0. The N fastest are the reps (treadmill: the N with the highest average heart rate, as `RepLapFinder` does; ties go to the earlier lap), in lap order.
  2. There is at least one other lap between any two consecutive reps.
  3. Not every chosen lap is 990–1010 m long (those are automatic kilometre laps).
  4. Outdoors, the slowest chosen lap is at least 85 % as fast as the fastest.
- **AC8.2** (S11) Given a 5x6min run with laps of 900, 360, 120, 360, 120, **319**, 161, 360, 120, 360 and 600 s, reps at 4.0 m/s and the rest at 2.5 m/s, then the reps are laps 2, 4, 6, 8 and 10. Rep 3 is 319 s long at 250 s/km.
- **AC8.3** Given an 8x3min run with 3-minute recoveries at 2.5 m/s, then the 8 fast laps are the reps, not the recoveries.
- **AC8.4** Given a 5x6min or 6x5min run with only 1000 m laps, then the laps don't fit.
- **AC8.5** Given the laps don't fit and the run has a stream, then the reps are `StreamRepPaceFinder.windows` (N windows of exactly M minutes). Given neither works, then the run's reps are not found. Without a stream only the laps are tried.
- **AC8.6** `RepLapFinder.find` returns the same laps as before, so VO2max values don't change.

### R9: Intervals-only layout
- **AC9.1** A run's *segment* k runs from the start of rep k to the start of rep k + 1; its last segment is the last rep only. Everything before rep 1 and after the last rep is left out, and recoveries are kept.
- **AC9.2** Slot 1 starts at 0. Slot k + 1 starts at slot k plus the longer of the two runs' segment k, worked out separately in seconds and in metres. Both runs draw segment k from slot k.
- **AC9.3** Given the AC8.2 run against a 5x6min run with full reps and 90 s recoveries, then both runs' rep blocks start at 0, 480, 960, 1440 and 1920 s. The first run's rep 3 block is 960–1279 s and its recovery 1279–1440 s. The second run's recoveries end 30 s before the next rep. On the distance axis, rep k also has the same `startKm` in both runs.
- **AC9.4** A segment's points use 10-second buckets counted from the rep's start. Where a run's segment is shorter than its slot, one point with null values is added at the start of the next slot, so the line has a gap there.
- **AC9.5** Given 5x6min against 8x3min, then rep k of both starts at the same x for k = 1–5, each with its own length, and slots 6–8 hold only the second run.
- **AC9.6** In this view `laps` holds one block per rep and one per recovery between reps (several recovery laps are joined), with the same fields as AC7.2. Boundary lines follow these blocks.
- **AC9.7** `intervals` is null, with `intervalsUnavailable.reason`, when: either run isn't a `Workout` (`notBothWorkouts`); else it is a per-km pair (`noDetailedData`); else a run's reps aren't found (`repsNotFound`, with `runId`, earlier run first). Otherwise `intervalsUnavailable` is null.

### R10: View switch
- **AC10.1** Next to the x-axis switch, a `role="group"` with `aria-label="Chart view"` has the buttons "Whole run" and "Intervals only", each with `aria-pressed`.
- **AC10.2** (S8) Given a loaded pair with `intervals`, then "Intervals only" is pressed and the x-axis is Time, so full-length reps of both runs also end at the same x. Given `intervals: null`, then "Whole run" is pressed, "Intervals only" is disabled and the x-axis is Distance. This is decided again for every new pair; after that, the view and the axis only change when the user switches them.
- **AC10.3** Given "Intervals only" is disabled, then a note says why:
  - `notBothWorkouts`: "Intervals only needs two interval workouts."
  - `noDetailedData`: "Intervals only needs second-by-second data for both runs."
  - `repsNotFound`: "Couldn't find the 5x6min reps in the Earlier · 10 Nov run."
- **AC10.4** Switching the view sends no request. It changes the graphs, strips and boundary lines; the tables stay as they are.

### R11: Comparison table
- **AC11.1** The table's mode is:
  - `reps` when both runs are workouts with the same M and both runs' reps are found (for a per-km pair: from the stored laps);
  - `pieces` when both are workouts with different M, it is a stream pair and both runs' reps are found;
  - `km` in every other case.
- **AC11.2** (S9) In `reps` mode row k pairs rep k with rep k, with pace, heart rate, power and cadence for both runs, and later − earlier for each, worked out from the rounded values. Extra reps have one side null and null differences.
- **AC11.3** (S11) Given the AC8.2 run, then row 3 uses its 319 s only: 250 s/km, and heart rate, power and cadence over those 319 s.
- **AC11.4** In `pieces` mode the longer reps are cut as in 025 R10. A piece ends at the latest where the recorded rep ends: rep 3 of 319 s gives pieces of 180 and 139 s. A piece that would start after the rep's end is null and keeps its row number. Leftover time past the last whole piece is ignored.
- **AC11.5** (S10) In `km` mode there is one row per kilometre, plus a last shorter row for what is left. Given a 2.5 km run at 4.0 m/s, then there are 3 rows of 250 s/km. A stream pair uses the samples; a per-km pair uses the stored splits, with power and cadence null.
- **AC11.6** `average` covers all of a run's own rows (total time over total distance; time-weighted means). It is null only when there are no rows.
- **AC11.7** The card is titled "Reps" (`reps`, `pieces`) or "Kilometres" (`km`). Under the title a row of buttons picks one metric, Pace (the default), Heart rate, Power or Cadence, and a toggle "Show all reps" ("Show all kilometres" in `km` mode) switches to cards; pressing it again goes back to the picked metric. Picking a metric switches the cards off. The choices stay when another pair is loaded.
  - **Table** (one metric): the columns are `#`, one per switched-on run, and Difference. The first row is "All", on a raised background. A cell is `4:10`, `165`, `285` or `176`, without unit; a null is `—`. The difference is `8 s/km faster`, `−3 bpm`, `+5 W` or `+2 spm` (empty when null), with a bar from the middle of a track: left for negative, right for positive, as long as its share of the largest difference of that metric in the table.
  - **Cards** (Show all): one card per row, titled "All reps", "Rep 3", "All kilometres" or "Km 3". Each lists Pace, HR, Power and Cadence with a value per switched-on run and the difference `+5 s`, `−3 bpm`, `+5 W` or `+2 spm`. The title carries the pace difference, `8 s/km faster`, as a pill.
  - Pace and heart-rate differences are green when negative (faster, lower heart rate) and red when positive; power, cadence, zero and null are grey. The earlier run's values are in muted text, the later run's in full text, with the run-coloured dot in the column headers. Above the cards a legend shows each switched-on run's dot and label, and the cards' own column headers are visually hidden. The bar is decorative (hidden from screen readers).
- **AC11.8** 025's pieces caveat still follows the table in `pieces` mode. In `km` mode a note reads "The last row can be shorter than 1 km." When both runs are workouts and the mode is `km`, a note comes first: "Showing kilometres: these reps can't be compared without second-by-second data." or "Showing kilometres: couldn't find the 5x6min reps in the Earlier · 10 Nov run." This replaces 025's "Whole-session averages" lines, which repeat the stats block.

### R12: Missing data
- **AC12.1** Given neither run has any power value, then there is no power graph or label row. The same goes for heart rate and cadence. This depends on the pair, not on which run is switched on.
- **AC12.2** Given only one run has power, then the graph shows that run's line, and the other run's value reads `no data`.
- **AC12.3** Given a per-km pair, then the pace and heart-rate graphs show, with 025's coarse note above them. The whole-run view is used, and the lap strips and the tables work as in AC7.3 and AC11.1.
- **AC12.4** 025 AC7.7 stays: one run without points gives a note, and two give "No pace data for these runs." instead of the graphs. The tables still show.

### R13: Seven zones
- **AC13.1** Zones 2–7 start at the smallest whole bpm at or above 84, 89, 94, 99, 102 and 105 % of LTHR, in integer maths. For LTHR 175 the ranges are 0–146, 147–155, 156–164, 165–173, 174–178, 179–183 and 184+. For LTHR 160 they are 0–134, 135–142, 143–150, 151–158, 159–163, 164–167 and 168+.
- **AC13.2** The names and percentage labels are Recovery `0–84%`, Aerobic `84–89%`, Tempo `90–94%`, SubThreshold `95–99%`, SuperThreshold `100–102%`, Aerobic Capacity `103–105%` and Anaerobic `106%+`.
- **AC13.3** The zone colours are the same everywhere: `palette.hrZones` and the CSS tokens `--color-zone-1` to `--color-zone-7` hold the values below. Each reaches 3:1 contrast on `--color-surface` and `--color-surface-raised`.

  | Zone | Name | Colour | Hex |
  |---|---|---|---|
  | Z1 | Recovery | teal | `#3db49d` |
  | Z2 | Aerobic | green | `#3db43d` |
  | Z3 | Tempo | yellow | `#fcd548` |
  | Z4 | SubThreshold | orange | `#fc9c48` |
  | Z5 | SuperThreshold | pink-red | `#e34072` |
  | Z6 | Aerobic Capacity | purple | `#8a63d6` |
  | Z7 | Anaerobic | grey | `#797386` |

- **AC13.4** Colour is never the only sign of a zone: each place also shows or reads out its name or number.

### R14: Time in zones on Compare
- **AC14.1** Given a run with the stored histogram `{140: 1800, 150: 600, 160: 300, 170: 240, 176: 60}`, then its `zoneTime` is seconds 1800, 600, 300, 240, 60, 0, 0 and percent 60, 20, 10, 8, 2, 0, 0. The percentages always add up to 100 (largest remainder, `WeeklyZoneSplit.apportion`).
- **AC14.2** `zoneTime` is null when the run has no counted histogram (`TrainingLoadCalculator.countedHistogram`), when the histogram is empty, and when there is no valid LTHR.
- **AC14.3** The "Time in zones" card has a row per zone, Z1 first: `Z1 Recovery`, `0–84%`, `0–146 bpm`, then per switched-on run a bar in the zone's colour as wide as its percentage, the time (`30:00`) and the share (`60%`). It always covers the whole run, in both views, and works for per-km pairs.
- **AC14.4** A run with `zoneTime: null` shows `—` in each row, and the note "No heart-rate time stored for the Earlier · 10 Nov run."
- **AC14.5** Given no valid LTHR, then `zones` is null and the card shows only "Set LTHR_BPM in .env to see the time in heart-rate zones."

### R15: Weekly distance bars
- **AC15.1** Given 030's example week (30.0 km with `{140: 2400, 160: 600}` and 10.0 km with `{140: 2400, 180: 600}`), then `zoneKm` is `[32.0, 0.0, 6.0, 0.0, 0.0, 2.0, 0.0]`, `noHrKm` 0.0, `zonePercents` `[80, 0, 15, 0, 0, 5, 0]` and `noHrPercent` 0. 030's rules for sums, rounding and runs without heart rate are unchanged.
- **AC15.2** The bars stack `no HR` (grey), then `Z1` to `Z7` in the zone colours. The rounded top, the current-week outline and `selectedMode: false` are as in 030. The legend lists these eight names and may take two rows.
- **AC15.3** The tooltip's second line reads `Z1 80% · Z3 15% · Z6 5%`, leaving out zeros, with `no HR` last.
- **AC15.4** The line under the chart is `weeklyDistance.zones.label`: "Zones from LTHR 175 bpm: Z1 Recovery 0–146 · Z2 Aerobic 147–155 · Z3 Tempo 156–164 · Z4 SubThreshold 165–173 · Z5 SuperThreshold 174–178 · Z6 Aerobic Capacity 179–183 · Z7 Anaerobic 184+". Without a valid LTHR, 030 R6 applies unchanged.

### R16: Calendar
- **AC16.1** Given a run with `{140: 1800, 160: 1100, 180: 110}`, then `zoneSeconds` is `[1800, 0, 1100, 0, 0, 110, 0]`, or null under 031 AC5.5's conditions.
- **AC16.2** The zone bar has one segment per zone with time, in the zone colours, and the label `Time in zones: Z1 30 min, Z3 18 min, Z6 2 min`.
- **AC16.3** `zoneMix` still uses the three zones: the existing `ZoneMixTest` and the zone-mix cases in `CalendarBuilderTest` pass without edits.

### R17: Training load unchanged
- **AC17.1** `HrZones`, `TrimpCalculator`, `TrainingLoadCalculator`, `RaceDayFormProjector` and `StrainCalculator` aren't changed, and their tests pass without edits. `GET /api/training-load` and the Training load card's text (`easy < 153 · subT 153–175 · hard > 175`) are the same as before. Plan pages keep "% easy" and "% subT".

### R18: Zoom and mobile
- **AC18.1** 1x / 2x / 4x work as in 025 AC7.9, for all graphs at once. On touch, pinching at 1x zooms all graphs. Changing the zoom, the axis, the view or the pair goes back to the left edge.
- **AC18.2** The lap strips always show the same x window as the graphs, during scrolling and pinching too.
- **AC18.3** At 360 px nothing scrolls sideways except the graphs and their strips. Buttons and label rows are at least 44 px high, and table cells wrap. Manual check at 360 px and 1280 px.

## Traceability
| Success criterion (intent) | Covered by |
|---|---|
| S1: four stacked graphs, one x-axis, colours, small y-axis, fill | R2, R3, R4 (AC4.2) |
| S2: one cursor, both values in each label | R4 |
| S3: collapse and expand | R5 |
| S4: switch each run on or off | R6 |
| S5: lap strip per run | R7 |
| S6: lap-boundary lines | R7 (AC7.6) |
| S7: whole run / intervals only, aligned reps, gaps | R9, R10 |
| S8: opens on intervals only for two workouts | R10 (AC10.2); see Risks for per-km pairs |
| S9: one row per rep with differences | R11 (AC11.2) |
| S10: one row per km otherwise | R11 (AC11.5) |
| S11: short rep stays rep 3, rest counts as rest | AC8.2, AC9.3, AC11.3 |
| S12: no power or cadence, per-km runs | R12 |
| S13: phone | R18 |
| S14: seven zones | R13 |
| S15: time-in-zone table | R14 |
| S16: weekly bars and calendar | R15, R16 |
| S17: load numbers unchanged | R17, AC16.3 |
| Decisions 1–6 | R8 · AC9.5 and AC11.4 · R13 and R17 · R10 · AC5.3 and AC6.1 · AC12.1 and AC12.2 |

## Design

### Data from Garmin
- **Endpoints:** no new one. `GET /download-service/files/activity/{id}` (the FIT zip), through `GarminActivitySource`'s existing cache of 8 parsed files. No pagination.
- **New fields read from the file:** record `power` (W), `cadence` and `fractional_cadence` (strides per minute of one foot), and `distance` (already parsed, for splits); lap `start_time`. Positions are still not read.
- **Sync & storage:** the sync doesn't change. Compare fetches on demand, one budget unit per run (80 per 15 minutes, shared with the sync). Nothing is stored; the zones come from the histograms the sync already stores.
- **Errors:** as in 025: rejected key (after one token refresh), network failure or timeout → `garminUnavailable`; 429 → `rateLimited` until `Retry-After`, with no further call; budget used up → `callLimit`. Each gives a per-km pair with the existing note.

### Domain model & logic
- **`domain/HeartRateZones.kt` (new, pure):** `class HeartRateZones(val lthr: Bpm)` with the first bpm of Z2–Z7 (`(lthr × percent + 99) / 100`), `indexOf(bpm): Int` (0–6), `percentOf(bpm): Int` and `seconds(histogram): List<Int>` (7 values), plus the names and percentage labels. `HrZones` stays as it is, for the load formula and `ZoneMix`.
- **`ActivitySource.runStream(id): SourceResult<RunStream>` (new port method).** `RunStream` moves from `WorkoutCompareModels.kt` to `domain/model/RunStream.kt` and gains `distance`, `power` and `cadence` (`ValueStream(times, values)`, nullable) and `laps: List<TimedLap>` (`TimedLap(lap: Lap, start: Seconds)`), all with empty defaults. `Lap` itself doesn't change, because it is stored. `driftStream`, `speedStream` and `heartRateStream` stay for the sync.
- **`DistanceCurve`** can also be built from times and given distances, and gets `timeAt(meters)` (the first time that distance is reached). `StreamRepPaceFinder` keeps integrating speed, so stored rep paces don't change.
- **`CompareCalculator`:** `bpmSums` becomes one time-weighted mean for any sample values, with a skip rule per metric (AC2.2). `streamPoints` takes a window, so the whole run and each interval segment use the same code.
- **`RepComparer`:** its `Effort` gains its duration, power and cadence, and is built from a stream window, a stored lap or a split. Rep, piece, km and lap-block values all come from it.
- **`RepLaps.kt` (new, pure):** `find(laps, workout, treadmill): List<Int>?`, the positions of the rep laps or null when they don't fit (AC8.1). The "strongest N, in lap order" step is extracted from `RepLapFinder` and shared.
- **`IntervalLayout.kt` (new, pure):** takes both runs' streams and rep spans, and returns each run's points and blocks at their slot positions (R9). The frontend draws them exactly like a whole run, so it has no alignment logic.
- **`WorkoutCompareService`** gets the person's `LthrSetting`. `fetch` and `speed` merge into one `runStream` call.
- **`WeeklyZoneSplit`, `WeeklyDistance`, `RunningDashboardService`** use `HeartRateZones`. `WeekZoneSplit` becomes `(zoneKm: List<Double>, noHrKm, zonePercents: List<Int>, noHrPercent)`.
- **`CalendarBuilder`** derives `HeartRateZones` from the LTHR in the `HrZones` it already receives and fills a new `CalendarRun.zoneSeconds`. `ZoneTime` stays for `ZoneMix`.
- **Units, rounding, time zones:** metres → km with 3 decimals; m/s → s/km with `paceOf`; seconds, bpm, W and spm as whole numbers, half-up. Differences come from rounded values. Chart times count from the first speed sample, so time zones and DST don't affect them. Dates use `startLocal`.

### Persistence
None. No tables, columns or migrations.

### Backend API
`GET /api/workout-compare/runs` is unchanged.

**`GET /api/workout-compare?a=<id>&b=<id>`**: `X-Person` picks the person. Response 200, for two 5x6min runs. The example is shortened: 1 point, 1 lap and 1 row each; `zones.zones` and `zoneTime` always have 7 items.
```json
{
  "resolution": "stream",
  "coarse": null,
  "zones": {
    "lthrBpm": 175,
    "label": "Zones from LTHR 175 bpm: Z1 Recovery 0–146 · Z2 Aerobic 147–155 · Z3 Tempo 156–164 · Z4 SubThreshold 165–173 · Z5 SuperThreshold 174–178 · Z6 Aerobic Capacity 179–183 · Z7 Anaerobic 184+",
    "zones": [
      { "name": "Recovery", "percentRange": "0–84%", "bpmRange": "0–146" }
    ]
  },
  "runs": [
    {
      "id": 20811000001,
      "date": "2026-11-10",
      "name": "5x6min threshold",
      "typeKey": "5x6min",
      "treadmill": false,
      "stats": {
        "distanceKm": 11.2,
        "movingTimeSeconds": 3480,
        "averagePaceSecondsPerKm": 311,
        "averageHeartRateBpm": 149,
        "elevationGainMeters": 38,
        "efficiencyFactor": 1.296,
        "hrDriftPct": null
      },
      "points": [
        { "distanceKm": 0.04, "timeSeconds": 10, "paceSecondsPerKm": 250, "heartRateBpm": 150, "powerWatts": 280, "cadenceSpm": 176 }
      ],
      "laps": [
        { "startKm": 2.25, "endKm": 3.69, "startSeconds": 900, "endSeconds": 1260, "durationSeconds": 360, "paceSecondsPerKm": 250, "powerWatts": 285, "heartRateBpm": 165, "zone": 4, "lthrPercent": 94 }
      ],
      "zoneTime": [
        { "seconds": 1800, "percent": 60 }
      ]
    },
    {
      "id": 20811000002,
      "date": "2026-11-24",
      "name": "5x6min",
      "typeKey": "5x6min",
      "treadmill": false,
      "stats": {
        "distanceKm": 11.0,
        "movingTimeSeconds": 3400,
        "averagePaceSecondsPerKm": 309,
        "averageHeartRateBpm": 147,
        "elevationGainMeters": null,
        "efficiencyFactor": 1.321,
        "hrDriftPct": null
      },
      "points": [],
      "laps": [],
      "zoneTime": null
    }
  ],
  "intervals": [
    {
      "points": [
        { "distanceKm": 0.04, "timeSeconds": 10, "paceSecondsPerKm": 250, "heartRateBpm": 152, "powerWatts": 284, "cadenceSpm": 178 }
      ],
      "laps": [
        { "startKm": 0.0, "endKm": 1.44, "startSeconds": 0, "endSeconds": 360, "durationSeconds": 360, "paceSecondsPerKm": 250, "powerWatts": 285, "heartRateBpm": 165, "zone": 4, "lthrPercent": 94 }
      ]
    },
    { "points": [], "laps": [] }
  ],
  "intervalsUnavailable": null,
  "table": {
    "mode": "reps",
    "pieceMinutes": null,
    "piecesRunId": null,
    "average": {
      "earlier": { "paceSecondsPerKm": 250, "heartRateBpm": 166, "powerWatts": 285, "cadenceSpm": 178 },
      "later": { "paceSecondsPerKm": 245, "heartRateBpm": 164, "powerWatts": 290, "cadenceSpm": null },
      "paceDiffSecondsPerKm": -5,
      "heartRateDiffBpm": -2,
      "powerDiffWatts": 5,
      "cadenceDiffSpm": null
    },
    "rows": [
      {
        "earlier": { "paceSecondsPerKm": 250, "heartRateBpm": 165, "powerWatts": 285, "cadenceSpm": 178 },
        "later": null,
        "paceDiffSecondsPerKm": null,
        "heartRateDiffBpm": null,
        "powerDiffWatts": null,
        "cadenceDiffSpm": null
      }
    ]
  }
}
```
- `resolution`, `coarse` and each run's `id` to `stats`: as in 025.
- `zones`: null without a valid LTHR. All of its texts are ready to show.
- `points`: km with 3 decimals, whole seconds, the rest int or null. In `intervals` the km and seconds are positions in the layout, not in the run.
- `laps`: positions like `points`; `durationSeconds` int; `paceSecondsPerKm`, `powerWatts`, `heartRateBpm`, `zone` (1–7) and `lthrPercent` int or null.
- `zoneTime`: 7 items in zone order, or null.
- `intervals`: `[earlier, later]` or null. `intervalsUnavailable`: null exactly when `intervals` isn't; else `{ "reason": "notBothWorkouts" | "noDetailedData" | "repsNotFound", "runId": int | null }`, with `runId` only for `repsNotFound`.
- `table` replaces 025's `reps` and is never null. `mode`: `"reps" | "pieces" | "km"`. `pieceMinutes` and `piecesRunId`: ints only in `pieces`. Row i is number i + 1. A cell's pace is an int or null, its other fields int or null. Differences are later − earlier.
- Errors, unchanged: 400 `invalid_runs` · 404 `run_not_found` · 404 `person_not_configured` · 500 `internal_error`.

**`GET /api/dashboard/running`**: only these parts of `weeklyDistance` change. `zones` is the same object as above, or null.
```json
"zoneSplit": {
  "zoneKm": [32.0, 0.0, 6.0, 0.0, 0.0, 2.0, 0.0],
  "noHrKm": 0.0,
  "zonePercents": [80, 0, 15, 0, 0, 5, 0],
  "noHrPercent": 0
}
```

**`GET /api/calendar`**: only a run's `zoneSeconds` changes, from an object to 7 ints in zone order, or null.
```json
"zoneSeconds": [1800, 0, 1100, 0, 0, 110, 0]
```

### Frontend (Angular)
- **Route:** `/compare`, unchanged.
- **`WorkoutComparePage`** keeps the list, selection, axis and zoom. It adds `shown` (both on for every new pair) and `view`; `view` and `axis` are `linkedSignal`s on the loaded pair (AC10.2). It renders, in order: coarse note, run switches, view / x-axis / zoom switches with the view note, graphs card, stats, comparison table, time in zones.
- **`compare-graphs/compare-graphs.ts` (new, presentational):** inputs `data`, `view`, `axis`, `zoom`, `shown`. It holds the cursor, the collapsed graphs and the visible window `{start, end}` in percent, which resets when data, view, axis or zoom change.
- **`zone-table/zone-table.ts` (new, presentational):** inputs `data`, `shown`.
- **`collapsed-graphs.ts` (new):** reads and writes the localStorage key, like `seen-revision.ts`.
- **`workout-compare.options.ts`:** a pure layout function (top and height per graph, total height) shared by the options and the label rows, the rebuilt `buildCompareOptions`, and the cursor lookup. **`workout-compare.view.ts`:** label, lap, table and note texts.
- **Chart:** one ECharts instance with one grid, x-axis and y-axis per open graph. `axisPointer.link` over all x-axes draws the shared cursor; the tooltip has `trigger: 'axis'` and `showContent: false`. Boundary lines are `markLine`s on the run's series. The label rows are HTML on top of the canvas at the layout's positions. No new ECharts parts are needed.
- **Zoom:** the options always carry their own `dataZoom` for all x-axes, starting from the current window (read untracked): at 1x the exported `TOUCH_ZOOM`, at 2x / 4x 025's slider.
- **Lap strips:** HTML, positioned in percent of the x-axis. An inner element is widened and shifted by the visible window, so it follows every scroll and pinch. CSS container queries shrink the card of a narrow block and turn a very narrow one into a thin bar.
- **`ChartComponent`:** new `height` input (default 300), new outputs `zoomChange` (from `datazoom`, whose payload is either the event itself or its `batch[0]`) and `cursorChange` (from ECharts' `updateAxisPointer`, bound in `chartInit`, because ngx-echarts has no output for it). `legendChange` is removed; only Compare used it.
- **Service & interfaces:** `HeartRateZones` in a new `core/api/heart-rate-zones.models.ts`, used by the Compare and dashboard models. `workout-compare.models.ts`, `running-dashboard.models.ts` and `calendar.models.ts` mirror the JSON above. `isWorkoutCompareResponse` also checks `table.rows` and each run's `laps`.
- **States:** list, prompt, loading ("Loading comparison…") and error ("Couldn't load the comparison." + Retry) as in 025. Empty: "No pace data for these runs." (graphs), "No per-km data for these runs." (table without rows). Normal: as above. The dashboard and calendar states don't change.

### Files expected to change
Backend, under `backend/src/main/kotlin/app/stravadashboard/`:
- New: `domain/HeartRateZones.kt`, `domain/model/RunStream.kt`, `domain/workoutcompare/RepLaps.kt`, `domain/workoutcompare/IntervalLayout.kt`, `domain/workoutcompare/Effort.kt`, `api/HeartRateZonesDtos.kt`, `api/CompareTableMappers.kt`
- `domain/ports/ActivitySource.kt`, `domain/StreamRepPaceFinder.kt` (`DistanceCurve`), `domain/vo2max/RepLapFinder.kt` (extracted step)
- `domain/workoutcompare/`: `CompareCalculator.kt`, `RepComparer.kt`, `WorkoutCompareModels.kt`, `WorkoutCompareService.kt`
- `domain/WeeklyZoneSplit.kt`, `domain/WeeklyDistance.kt`, `domain/RunningDashboardService.kt`, `domain/calendar/CalendarModels.kt`, `domain/calendar/CalendarBuilder.kt`
- `garmin/GarminFit.kt`, `garmin/GarminActivitySource.kt`, `PersonStack.kt`
- `api/`: `WorkoutCompareDtos.kt`, `WorkoutCompareMappers.kt`, `RunningDashboardDtos.kt`, `RunningDashboardMappers.kt`, `CalendarDtos.kt`, `TrainingLoadMappers.kt` (comment and visibility only)
- Test support: `FitFixtures.kt` (power, cadence, lap start), `Fakes.kt` (`runStream`), `Segment.kt`
- Tests to update for the new contracts: `WorkoutCompareServiceTest`, `RepComparerTest`, `WorkoutCompareMappersTest`, `WorkoutCompareRoutesTest`, `WeeklyZoneSplitTest`, `WeeklyZonesRoutesTest`, `RunningDashboardContractTest`, `CalendarRoutesTest`, `CalendarDtosTest`, `PersonIsolationTest`

Frontend, under `frontend/src/`:
- New: `app/core/api/heart-rate-zones.models.ts`, `app/features/workout-compare/compare-graphs/`, `app/features/workout-compare/zone-table/`, `app/features/workout-compare/collapsed-graphs.ts`, `app/features/workout-compare/compare-table.scss` (the table styles, moved from the page)
- `app/features/workout-compare/`: page `.ts` / `.html` / `.scss`, `workout-compare.options.ts`, `workout-compare.view.ts`
- `app/shared/chart/`: `chart.ts`, `touch-zoom.ts` (export), `palette.ts`; `styles.scss`
- `app/core/api/`: `workout-compare.models.ts`, `running-dashboard.models.ts`, `calendar.models.ts`
- `app/features/running-dashboard/chart-options/weekly-distance.options.ts`; `app/features/calendar/calendar.view.ts`, `calendar-week/calendar-week.ts`, `calendar-week/calendar-week.scss`
- `app/testing/`: `workout-compare-fixtures.ts`, `dashboard-fixtures.ts`, `calendar-fixtures.ts`, and the specs of the files above

## Edge cases
| Case | Expected behaviour |
|---|---|
| No activities in range | Run list, weekly bars and calendar show their existing empty states |
| Manual activity (no GPS, no file) | `noDetailFile`: per-km pair. Without splits it has no points, strip or km rows; stats still show |
| Activity without heart rate | No zone, percentage or bpm in its blocks and cells; `zoneTime` null; AC12.1 / AC12.2 for the graph. No error |
| Power recorded by another Connect IQ field than Stryd's | Not read: "no data" |
| Power pod not connected during a run | Only zeros in the file: "no data" |
| Treadmill run | Like any other run. Its rep laps are the ones with the highest heart rate (AC8.1) |
| Strava-era run | Per-km pair. Its laps are often automatic km laps: km rows with the note |
| Run with one lap, or none | One block, or no strip. Reps come from the window search |
| Last lap of a few seconds | Kept as a very narrow block without text |
| Rep stopped before half its length | Not recognised as a rep. Usually the laps then don't fit, and the window search is used |
| Watch paused | Empty buckets are gaps. Lap durations are elapsed time, so they include the pause |
| Walking recoveries | Pace slower than 10:00 /km is a gap in the line; the block still shows its pace |
| One rep (`1x45min`) | One slot without recovery |
| Runs of different length | The x-axis fits the longer one; the shorter run's values read `—` past its end |
| Heart-rate histogram not fetched yet | `zoneTime` null with the note; filled after a later sync |
| LTHR changed in `.env` | All zones follow on the next start, for past runs too. Nothing is stored |
| Week spans DST change / time zones | Weeks and days bucket by `startLocal`, as before; chart times are seconds from the start |
| Old frontend with new backend | Not possible: Ktor serves both, and the main script loads fresh on each visit |

## Privacy
- **Data fields & sensitivity:** heart rate per 10 s, per lap and per zone (health data, GDPR Art. 9); pace, power and cadence (personal performance data; power and cadence are new). Laps have times and distances only. No GPS.
- **Storage & retention:** nothing new in the database. Samples stay in the existing in-memory cache of 8 files per person and in the response. The browser stores only the names of the collapsed graphs.
- **Applicable privacy-check items:**
  - **1, 21** ✅ No secrets; invented fixtures only. No real LTHR other than the one already in the intent.
  - **2, 3** ✅ Key handling unchanged; the key never leaves the backend.
  - **5** ✅ At most one Garmin call per run, fewer than today.
  - **6** ✅ Nothing stored; only the used fields are parsed.
  - **7** ✅ Positions aren't read.
  - **8, 9, 10** ✅ No new log lines, no client logging, fixed error texts.
  - **11, 12** ✅ Same routes and person check; `PersonIsolationTest` covers the zones per person.
  - **13** ✅ Run names only through interpolation. Labels, `title`s and chart text hold dates, numbers and fixed words.
  - **14** n/a: GET only.
  - **15, 16, 17** ✅ Chart-ready fields only, no new dependency, no third party.
  - **18, 19, 20** n/a: no new stored data.
  - **4** n/a: no OAuth change.

## Test plan
| AC | Test type | Test name |
|---|---|---|
| AC1.1, AC1.2, AC1.5, AC1.7 | backend client (GarminFitTest) | `035 R1 - power, cadence and lap starts from FIT` |
| AC1.3, AC1.4, AC1.6 | backend unit (service) | `035 R1 - one stream call per run`, existing 025 R5 tests on `runStream` |
| AC2.1–AC2.4 | backend unit | `035 R2 - points carry power and cadence`, `035 R2 - positions use the file's own distance` |
| AC3.1–AC3.5 | frontend options unit | `R3 - one grid per metric on one x range`, `R3 - y axis shows min and max`, `R3 - chart label names the shown metrics` |
| AC4.1–AC4.4 | frontend options unit + component | `R4 - linked cursor`, `R4 - label values at the cursor` |
| AC5.1, AC5.4 | frontend component | `R5 - collapsing a graph keeps its label and the x window` |
| AC5.2 | frontend options unit | `R5 - open graphs share the height` |
| AC5.3 | frontend unit | `R5 - collapsed graphs survive a reload, bad storage does not break` |
| AC6.1–AC6.4 | frontend component | `R6 - a run and all its parts switch off together`, `R6 - a new pair starts with both runs on` |
| AC7.1–AC7.3, AC7.7 | backend unit | `035 R7 - lap blocks from file laps`, `035 R7 - lap blocks from stored laps`, `035 R7 - no LTHR gives no zone` |
| AC7.4–AC7.6 | frontend component + options unit | `R7 - strip blocks follow the axis`, `R7 - boundary lines per run` |
| AC8.1–AC8.5 | backend unit (RepLaps) | `035 R8 - short third rep is still rep 3`, `035 R8 - equal recoveries are not reps`, `035 R8 - automatic km laps do not fit`, `035 R8 - falls back to windows` |
| AC8.6 | backend unit | existing `SegmentExtractorTest` |
| AC9.1–AC9.6 | backend unit (IntervalLayout) | `035 R9 - rep N starts at the same x`, `035 R9 - shorter recovery leaves a gap`, `035 R9 - different rep lengths line up by number` |
| AC9.7 | backend unit (service) | `035 R9 - reason when intervals are unavailable` |
| AC10.1–AC10.4 | frontend component | `R10 - opens on intervals only when available`, `R10 - disabled switch says why` |
| AC11.1–AC11.6 | backend unit (RepComparer) | `035 R11 - table mode per pair`, `035 R11 - short rep uses its own time`, `035 R11 - piece ends with the rep`, `035 R11 - one row per km` |
| AC11.7, AC11.8 | frontend view unit + component | `R11 - table cells, differences and notes` |
| AC12.1–AC12.4 | frontend component | `R12 - metric hidden, no data or drawn`, `R12 - per-km pair` |
| AC13.1, AC13.2 | backend unit | `035 R13 - seven zones from LTHR` |
| AC13.3 | frontend unit (palette) | `035 R13 - zone colours reach 3 to 1 on both surfaces` |
| AC14.1, AC14.2 | backend unit | `035 R14 - time per zone adds up to 100 percent` |
| AC13.4, AC14.3–AC14.5 | frontend component | `R14 - zone table for both runs, one run and no LTHR` |
| contract | backend route | `035 - compare response shape` |
| AC15.1 | backend unit + route | `035 R15 - weekly km per zone` |
| AC15.2–AC15.4 | frontend options unit + component | `035 R15 - eight stacked segments, tooltip and label` |
| AC16.1 | backend route | `035 R16 - calendar seconds per zone` |
| AC16.2 | frontend view unit + component | `035 R16 - zone bar segments and label` |
| AC16.3, AC17.1 | backend | existing 005, 011, 020 and 031 zone-mix tests, unedited |
| AC18.1, AC18.2 | frontend component | `R18 - strips follow the zoom window` |
| AC18.3 | manual at 360 px and 1280 px | browser check, with a pinch on a real phone |

## Out of scope
From the intent: maps or GPS; more than two runs, the other person's runs, other sports; editing or re-splitting laps; normalized power; a zone-settings page; changes to the load formula or past load values; range selection and other Intervals.icu features.

Also not built: remembering the axis, zoom or view, and lining up recoveries.

## Amendment (2026-12-16, found while building)
Two real 5x6min files were checked before building the frontend. The reference session itself is a treadmill run, and 025 never fetched those files, so the spec's per-km fallback would have hidden exactly what the intent asks for.
- Treadmill files have pace, heart rate, power, cadence and laps. The `treadmill` fallback reason was removed (R1, R8, R9 and R11 apply to treadmill runs).
- Power comes from a Stryd pod, in its own developer field. It is read when the standard field is missing (AC1.1).
- One file had a Stryd field with only zeros. That counts as no power (AC1.5).

## Amendment (2026-12-17, Reps table redesign)
The user picked a new look for the comparison table from drafted designs: one metric at a time with a difference bar, and a "Show all reps" toggle for a card per rep. AC11.7 was rewritten for it and replaces the table with stacked cells and units. The API and the other R11 criteria are unchanged.

## Suggested follow-ups
- A line under the strips with the full details of the lap at the cursor, for narrow blocks on a phone.
- A colour legend on the calendar.

## Risks & decisions to confirm
**Confirmed 2026-12-16** (all defaults approved)
1. **Percentage of LTHR next to the zone.** The intent wants 165 bpm shown as 94 %, but 165 is the first bpm of Z4, whose label is 95–99 %. So a block can read "Z4 · 94%". Rounding up instead would match the labels at every zone edge (165 → 95 %). Default: 94 %, as in the intent.
2. **Zone colours.** Confirmed: all seven were measured from the reference screenshots. All reach at least 3:1 on both surfaces.
3. **Stats columns.** Default: a switched-off run also leaves the stats table, reading "everything for that run" literally.

**What the data can't deliver**
- **Per-km pairs of two workouts open on the whole run (S8).** A kilometre mixes rep and recovery, so intervals-only needs the file of both runs. The rep table still works when the stored laps fit.
- **Power may be missing.** Only the standard power field and Stryd's are read.
- **Text doesn't fit in narrow lap blocks.** At 1x on a phone a 2-minute recovery is about 12 px wide. The text appears at 4x.

**Decisions made here**
- The cursor values sit in the label row above each graph, not between the y-axis minimum and maximum (S1), because two values don't fit there on a phone.
- The rep rules in AC8.1 (50–115 % of the planned length, 85 % speed, no automatic km laps) are estimates to tune on real sessions.
- In the window search a short rep is still measured over the full planned time. Only laps can show it as short.
- In intervals only, the strip shows reps and whole recoveries, not every single lap.
- Pairs without comparable reps get the km table, also when one or both runs are workouts.
- Compare uses Garmin's own distance instead of integrated speed, so paces can differ by about 1 % from what the page shows today.
- The x-axis, cursor and colours rely on one ECharts canvas. jsdom can't draw it, so alignment, pinch and touch need the manual check in AC18.3.
- Superseded: 025 R7 (chart), R9–R12 (rep section) and the second budget unit in AC5.1; 030 R4 and R7, R9, R10 (zone names and colours); 031 AC5.5 and AC6.4. Those documents aren't edited.
