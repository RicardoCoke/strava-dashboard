# Intent: Gym tab

**Feature ID:** 036 · **Status:** Approved · **Date:** 2026-12-17

## Problem
My gym workouts live in a Google Sheet. I want to quickly see what exercises, sets and reps I have to do, and how many sets go to each muscle group (squats, lunges and leg press count as Legs; calf raises as Calf).

## Who & when
Me (and possibly Marina), on my phone at the gym, checking what to do next. Also fine on desktop.

## Desired outcome
A new "Gym" tab in the app shows my staple workouts as a compact sheet: every exercise grouped by block, with sets x reps, load, rest and the cue, readable at a glance on a phone. Above it, one card shows how many working sets go to each muscle group (e.g. squats, lunges and leg press all count as "Legs", calf raises as "Calf"). The page only shows the workout; nothing to tick or edit.

## Success criteria
- S1: The app has a "Gym" tab (nav menu entry) with the usual page header (menu button, title, person switch, weekly-summary bell).
- S2: I see the workout title and subtitle (e.g. "Workout A", "Heavy + vertical · ~45 min").
- S3: A "Sets per muscle" card shows one stacked bar of working sets split by muscle group, a legend (colour dot, group, count) and the total (e.g. Workout A: Legs 9, Calf 8, Plyo 8, total 25 sets).
- S4: The card carries a muted footnote: "Warm-up not counted · a per-leg set counts once".
- S5: One table lists every exercise grouped by block (Warm-up, Plyos, Strength, Calves for Workout A). Each block header shows its muscle group and set count.
- S6: Each row shows a coloured dot for its muscle group, the exercise name with its cue as a second line, sets x reps with the load under it when one is given, and the rest time.
- S7: A prescription like "3 x 8/leg" counts as 3 sets.
- S8: Readable on a phone without sideways scrolling; also fine on desktop.
- S9: The "At home" session appears at the bottom of Workout A and of Workout B.

## Non-goals
- No ticking off sets (decided: read-only), no logging of weights or reps, no history.
- No editing of workouts in the app.
- No automatic sync from Google Sheets.

## Constraints
- Visual style is "C - Compact sheet", picked by me from four mockups (checklist, one exercise at a time, compact sheet, by-muscle tiles).
- Phone-first, as used at the gym.
- Warm-up sets are not counted in the muscle totals.
- Source workouts: Workout A, Workout B and an "At home" tab from my Google Sheet "Leg workouts for running". I have only supplied Workout A so far (a CSV export holds one tab); its exercises are described by the CSV columns Block, Exercise, Sets x reps, Rest, Load, Notes. The export as I made it is in `sample-workout-a.csv` in this folder (a title row, then the header row, then one row per exercise).

## Data sensitivity
None. Exercise plans only, no heart rate, location or body metrics. (Personal training data, but not sensitive.)

## Related features
- 019 user switch: the person switch on the page header.
- 004 / 027: precedent for providing a plan as a CSV file; this feature may reuse that way of supplying data.
- 035 compare stacked graphs: only the shared app header and mobile rules overlap. No conflict.

## Decisions (confirmed 2026-12-17)
- The workout data comes from CSV files per person on the Raspberry Pi, supplied the same way as the training plan CSV. I export them from the Google Sheet and the page only shows them.
- Plyos are their own group "Plyo", not counted toward Legs or Calf.
- Romanian deadlift counts as Legs, not its own Hamstrings group.
- Several workouts are supported. The page opens on Workout A, with a picker to switch to Workout B; the picker shows only when there is more than one workout.
- The "At home" content is added as a final block at the bottom of whichever workout is shown, and its working sets count in that workout's one Sets per muscle bar.
- Marina's gym page shows her own workouts, and an empty state if she has none.
- The app decides each exercise's muscle group from its name (e.g. squat, lunge, leg press = Legs; calf raise = Calf); I don't type it into the CSV. The spec defines what happens to an exercise the app can't place.
- Read-only: no ticking off sets.

## Open questions
None. The Workout B and "At home" tabs arrived on 2026-12-17. At home is all core work (planks), so a Core group was added; see specs.md R5.
