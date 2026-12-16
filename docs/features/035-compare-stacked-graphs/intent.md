# Intent: Compare page with stacked graphs, intervals-only view and seven heart-rate zones

**Feature ID:** 035 · **Status:** Approved · **Date:** 2026-12-16

## Problem
The Compare page (feature 025) is "not really how I want it". It overlays only pace and heart rate on one chart, so lines are hard to read and I can't see power or cadence at all. For an interval session like 5x6min, the warm-up and cool-down take up most of the chart and the reps I care about are squeezed. Reps from two runs don't start at the same place, so comparing rep 3 with rep 3 by eye is hard.

The app also splits heart rate into only three zones (easy, subT, hard). I train by seven, and can't see how long each run spent in them.

## Who & when
Me (or Marina), on phone or desktop, after a key interval session, checking it against the last similar session.

## Desired outcome
Compare looks and works like an Intervals.icu activity view, for two runs at once. I see each metric (pace, power, heart rate, cadence) in its own graph, stacked and sharing one x-axis, with one cursor reading all values. I can collapse any graph, and switch either run on or off by its colour. For interval sessions I can switch to an intervals-only view: warm-up and cool-down are dropped, each rep starts at the same place for both runs, and a table compares the reps (pace, heart rate, power, cadence, and the difference). I also see how long each run spent in each of my seven heart-rate zones, side by side, and the rest of the app shows those same seven zones.

## Success criteria
- S1: Pace, power, heart rate and cadence each appear as their own graph, stacked vertically, sharing one x-axis. Each has its own colour per run, a small y-axis (min, value at cursor, max), and a light fill.
- S2: One vertical cursor crosses all graphs, and each graph's label shows both runs' values at the cursor.
- S3: I can collapse and expand each graph (e.g. hide power or cadence) and the others use the freed space.
- S4: The two runs have different colours. I can switch each run on or off individually, and everything for that run (lines, lap strip, table column) goes with it.
- S5: Above the graphs, one lap strip per run, in that run's colour, with one block per lap sized by its length. Each block shows duration, pace, power, average heart rate, the heart-rate zone (Z1 to Z7, see S14) and the average heart rate as a whole percentage of the person's LTHR (e.g. 165 bpm is 94% of 175). It hides together with its run.
- S6: Faint vertical lines mark lap boundaries through all graphs.
- S7: A switch picks "whole run" or "intervals only". For an interval session, intervals only drops warm-up and cool-down, keeps the recoveries, and starts each rep at the same x position for both runs. A shorter recovery leaves a small gap in that run's line.
- S8: When both runs are interval workouts, the page opens on intervals only.
- S9: For an interval session, the table has one row per rep (rep 1, rep 2, ...), with pace per km, heart rate, power and cadence for both runs and the difference.
- S10: Easy and long runs have no reps, so the table has one row per km instead.
- S11: A rep that was recorded short (e.g. a 5m19s third rep in a 5x6min) still shows up as rep 3 and is lined up with the other run's rep 3. Its numbers use the 5m19s that was run. The remaining ~40 s of the planned 6 minutes count as rest, not as work, so rep 4 still lines up with the other run's rep 4.
- S12: Runs with no power or no cadence show that graph as "no data" (or leave it out) without errors. Runs with only per-km data (Strava-era, no file) still compare at per-km resolution with a visible note that it is coarser.
- S13: Still usable on a phone: nothing scrolls sideways except the graphs, and the lap strips scroll sideways with the graph.
- S14: The app uses these seven heart-rate zones, worked out from each person's own LTHR:

  | Zone | Name | % of LTHR (label) | bpm at LTHR 175 | Colour |
  |---|---|---|---|---|
  | Z1 | Recovery | 0 - 84% | 0 - 146 | teal |
  | Z2 | Aerobic | 84% - 89% | 147 - 155 | green |
  | Z3 | Tempo | 90% - 94% | 156 - 164 | yellow |
  | Z4 | SubThreshold | 95% - 99% | 165 - 173 | orange |
  | Z5 | SuperThreshold | 100% - 102% | 174 - 178 | pink-red |
  | Z6 | Aerobic Capacity | 103% - 105% | 179 - 183 | purple |
  | Z7 | Anaerobic | 106%+ | 184+ | grey |

  A zone ends just below 84 / 89 / 94 / 99 / 102 / 105% of LTHR. This rule gives exactly the bpm column at LTHR 175. The colours are the ones in the reference images.
- S15: Compare has a time-in-zone table for both runs side by side, as in the second reference image: for each of the seven zones the name, % range, bpm range, and per run a bar in the zone's colour, the time and the share of the run. A run switched off (S4) disappears from it too.
- S16: The seven zones and their colours replace easy / subT / hard wherever the app shows heart-rate zones today: the weekly distance bars (030) and the calendar (031).
- S17: Training load, form and race-day numbers do not change. They keep their three-zone formula.

## Non-goals
- No maps or GPS display.
- Still exactly two runs, current person only, runs only.
- No editing or re-splitting of laps.
- No new training metrics beyond what the references show (no normalized power, no zone-settings UI).
- No change to the training load formula (TRIMP weights), or to past load, form and race-day values.
- (assumed) Not a copy of every Intervals.icu feature (no range selection or sub-selection stats).

## Constraints
- References are two Intervals.icu screenshots: one run's stacked graphs with lap strip and shared cursor, and its time-in-zone table (zone, name, % range, bpm range, bar, time, share).
- Must work on mobile.
- Keep the 025 limits: own runs only, per-second data on demand within the Garmin call budget of 80 per 15 minutes, per-km splits as fallback.

## Data sensitivity
Heart rate, pace, power and cadence: personal performance data, per person. Power and cadence are new to the app. No GPS or location is shown, and raw coordinates must not be logged.

## Related features
- 025 workout compare: this reworks its page. The new page replaces the single overlay chart (S3 in 025) and the 025 "no attempt to line up reps" non-goal now changes. Rep detection and the different-rep-length "pieces" table (S8-S13 in 025) are reshaped by S7 and S9 here.
- 025 stays: run list (latest 30), type filter (all / workouts / long / easy), stats block, distance/time axis switch, 1x/2x/4x zoom, fallback to per-km splits, mobile rules.
- 024 chart pinch-zoom and 028 graph range picker: precedent for chart behaviour.
- 030 weekly distance bars and 031 calendar: they show easy / subT / hard today and move to the seven zones (S16).
- 005 training load and 011 race-day form: they keep the three zones for their formula (S17), so the app holds both models. Text that explains that formula keeps naming the three zones.
- 021 Garmin activities: source of the per-second file and laps.

## Assumptions
- (assumed) The whole-run view stays available, and the switch sits next to the axis switch.
- (assumed) The run list, filter, stats block and zoom keep their 025 behaviour.
- (assumed) The time-in-zone table always covers the whole run, also in the intervals-only view. Each run's time per bpm is already stored, so it should work for runs without per-second data too.
- (assumed) The calendar's week label (Base / Polarized / Threshold / Pyramid) keeps its current three-zone rule, so past labels don't change.
- (assumed) Plan pages that say "% easy" and "% subT" describe planned sessions, not heart-rate zones, and stay as they are.
- (assumed) Without a valid LTHR there are no zones: the strip shows no zone or percentage, and the zone table says why.
- (assumed) Power and cadence are new data for the app. They are fetched with the rest of the per-second data and not stored; some runs will have neither.

## Decisions (2026-12-16)
1. Reps come from the laps. The 025 fastest-window detection is used only when the laps don't fit the session. A rep recorded short is used as it is, and the remainder counts as rest (S11).
2. Different rep lengths (5x6min vs 8x3min): intervals-only lines reps up by rep number, each run on its own rep length. The 025 piece-cutting stays, in the table only.
3. Zones: the seven zones in S14, everywhere the app shows zones, but not in the training load formula.
4. Only one of the two runs is an interval workout: open on whole run, with intervals-only disabled and a short note.
5. Collapsed graphs are remembered between visits. Both runs always start switched on.
6. A run without power or cadence: hide that graph when neither run has data, and show "no data" when only one lacks it.

## Open questions
None.
