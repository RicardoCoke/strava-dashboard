# Intent: Calendar tab

**Feature ID:** 031 · **Status:** Approved · **Date:** 2026-12-13

## Problem
There is no view that shows training week by week. To see how a week went (volume, load, intensity mix) or to spot patterns across weeks, I have to piece it together from separate charts and tiles. I want something like the intervals.icu calendar, with the runs laid out on the days they happened.

## Who & when
Ricardo and Marina, whenever they want to look back over recent weeks, for example on a Sunday evening to review the week just done. (assumed: mostly looking back, as the interview default says.)

## Desired outcome
A new "Calendar" tab shows one row per Monday-to-Sunday week, newest on top. Each day holds a card per run. A summary column on the left gives the week's totals and intensity mix. Next week appears with empty days and the weather forecast.

## Success criteria
- S1: A "Calendar" tab sits alongside the existing tabs. It shows the last 12 weeks, newest on top, each Monday to Sunday, with a "load older weeks" button that adds more.
- S2: Each day header shows its date, and today is clearly highlighted.
- S3: Each run appears as a card on its day with time, km, avg HR, pace, load, a bar of time in each HR zone, and the run name. Old Strava runs also show GAP.
- S4: Each week's summary column shows total time, km, load, elevation, Form / Fitness / Fatigue, ramp, and a zone-mix label (e.g. Base, Threshold, Pyramid).
- S5: Next week is shown with empty days and the weather forecast per day, and planned sessions are not shown.
- S6: On a phone the days stack one per row instead of 7 columns.
- S7: The Ricardo/Marina switch changes the calendar to that person's runs, as on the other tabs.
- S8: A day with no run is visibly empty, not broken.

## Non-goals
- Rides or other sports. The app stores runs only, and changing sync and storage is out of scope.
- kcal, body weight, power, the map icon and the max-HR heart. The app doesn't store them, and maps are off-limits (no GPS).
- Planned sessions from the plan CSV (feature 004) on future days.
- Clickable cards or a run detail page.
- Editing, adding or moving workouts.
- Translating labels. They stay in English like the rest of the app.

## Constraints
- Runs only, from the data the app already stores.
- Two people selected by the existing person switch. No login.
- Phone layout must work.
- No GPS or map content.

## Data sensitivity
Heart rate (per-run average and time in zones) and training load or form are personal body metrics. Run names may hint at places. No GPS, no tokens. Weather is for the run window, not an exact location. (assumed)

## Related features
- 005 training load: load, fitness, fatigue, form and ramp come from here.
- 017 weekly summary: overlaps with the week totals.
- 018 run weather forecast: source of the forecast. It is currently a condition plus rain mm for 09:00-11:00 only, not the temperature and wind in the screenshot.
- 004 calendar-like build: plan CSV sessions, deliberately not shown here. The name is similar, so the two are easy to confuse.
- 019 user switch and 023 recovery tab: the person switch and the tab pattern to follow.
- 021 garmin activities: Strava runs are old, Garmin runs are current, and only the old ones have GAP.

## Assumptions
- The week starts on Monday and the calendar uses local time. (assumed)
- Weekly "Fitness / Fatigue / Form" is the value at the end of that week. (assumed)
- A day with two runs shows two cards. (assumed)
- The tab is read-only. (assumed)

## Decisions (open questions answered, approved 2026-12-13)
1. Zone-mix label: a word only (no intervals.icu-style number), from a simple rule on the week's time split across easy / middle / hard, using the same HR zones as training load (005). Base = almost all easy; Polarized = more hard than middle; Pyramid = easy > middle > hard; Threshold = middle is the biggest share after easy. Exact cut-offs are for the spec.
2. Weather: add min/max temperature and wind (speed plus a direction arrow) to the forecast, so it matches the screenshot. This extends the existing Open-Meteo call from 018.
3. Forecast reach: the forecast already covers 16 days, so every day of next week gets weather.
4. Run card "Load" is the training load from 005, the same load that Form / Fitness / Fatigue are built from.
5. The current week shows totals so far, with Form / Fitness / Fatigue as of today.
