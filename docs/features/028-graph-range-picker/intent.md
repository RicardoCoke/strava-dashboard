# Intent: Graph range picker (30/60/90 days)

**Feature ID:** 028 · **Status:** Approved · **Date:** 2026-12-12

## Problem
The history graphs each show a fixed, different stretch of time (9 weeks to about 6 months). I can't zoom in on just the last month or two to see what my recent training looks like, without the older data stretching the picture.

## Who & when
Me (and the second person using the app), on the running dashboard, when I want a closer look at recent training.

## Desired outcome
A single control at the top of the dashboard lets me switch every history graph to the last 30, 60 or 90 days at once. If I don't touch it, the dashboard looks exactly as it does today.

## Success criteria
- S1: On load, with no interaction, every graph shows the same range as today.
- S2: At the top of the dashboard there is one toggle with the options Default, 30d, 60d, 90d.
- S3: Choosing 30d, 60d or 90d changes all history graphs together to that many days back from today.
- S4: Choosing Default returns every graph to its current range.
- S5: Weekly distance shows about 13 weeks on 90d (more than the 9 it shows by default).
- S6: Summary numbers under graphs (e.g. "last 30 days vs the 30 before" under workout pace) mean the same as today whatever range is picked.
- S7: Reloading the page always starts on Default.

## Non-goals
- Per-graph range pickers.
- Remembering the choice across reloads or sessions.
- Ranges other than 30, 60 and 90 days (no custom dates, no "all time").
- Changing race-day form (future-looking), marathon pace or the plan.
- Changing what the summary numbers calculate.

## Constraints
- Graphs covered: weekly distance, HR by type, long-run drift, efficiency, workout pace, training load, resting HR/HRV, VO2max.
- Default ranges stay as they are today.

## Data sensitivity
Heart rate, HRV and other body metrics are shown, but no new data is collected or stored. The choice is not saved.

## Related features
- 024-chart-pinch-zoom: touch zoom on the same charts; the two should not conflict (assumed).
- 010-workout-pace-picker: has its own picker on the workout pace graph; the new toggle sits alongside it (assumed).
- 001, 005, 006, 008, 013, 014, 015, 016: the graphs whose ranges are affected.
- 011, 012, 027: explicitly excluded.

## Assumptions
- "Last N days" is counted back from today (assumed).
- If a graph has little or no data in the chosen range, it shows what it has or an empty state rather than an error (assumed).
- The default range of a graph can be longer or shorter than the picked one; picking 30d always narrows it, and 90d may narrow (6-month graphs) or widen (weekly distance) it (assumed).
- The toggle works the same for both people (assumed).

## Open questions
None. Resolved 2026-12-12:
1. Resting HR/HRV on 90d shows the full 90 days, wider than its 84-day default (the data is kept for 120 days).
2. Weekly distance shows whole weeks covering the picked range (about 5 bars on 30d), the current week included as today.
