# Intent: Plan builder

**Feature ID:** 027 · **Status:** Approved · **Date:** 2026-12-11

## Problem
The training plan CSV is the source of the calendar, but it has to be written by hand. That means a pace header, week blocks, session notation, per-day easy/SubT/volume numbers and per-week totals, all in a strict semicolon format with decimal commas. It is slow and easy to get wrong, and a mistake only shows up when the plan fails to load. Working out km from minutes of easy running or SubT is manual arithmetic.

## Who & when
Me (or Marina, whichever person is selected), when a new race is picked and a new plan is needed, usually a one-off sit-down session. (assumed)

## Desired outcome
A new entry in the nav menu opens a plan builder. I enter the race date and number of weeks, fill an AM/PM grid for Monday to Sunday for each week, and download a plan CSV that the existing calendar accepts without hand edits. The page also tells me the start date to put in `.env`. Each session is entered as km or minutes, and minutes are turned into km from the pace table.

## Success criteria
- S1: The nav menu has an extra entry for creating a plan, next to Performance, Recovery and Compare.
- S2: I can enter a race date and a number of weeks, and I see the resulting start date (the date to put in `.env`).
- S3: For each week I see a Monday-Sunday grid with an AM and a PM column, and I can copy the previous week into the next one.
- S4: Each session must be given in either km or minutes. The page does not let me save or download a session with neither or both.
- S5: When I enter minutes, I see the km the page worked out for that session, using the pace for that workout type.
- S6: For SubT sessions I enter WU/CD minutes plus reps (e.g. 3x10'). The km are WU/CD at Easy pace plus the reps at SubT pace; recovery jogs are not counted.
- S7: Easy and Long use the Easy pace and SubT uses the HM pace. Race asks for a distance. Rest is an empty day. Bike, swim and gym take minutes and count as 0 running km.
- S8: The pace table starts with the current plan's paces, and I can edit it on the page.
- S9: I can download a CSV that, when put in place as the plan file, loads in the existing calendar with the right weeks, days, AM/PM halves, per-day numbers, weekly totals and the race day.
- S10: It works for whichever person is selected and uses that person's paces, not the other's.

## Non-goals
- Not replacing or overwriting the live plan on the server. Download only; I copy the file to the Pi and update `.env` myself.
- Not editing or importing an existing plan.
- Not changing how the calendar reads or shows plans.
- Not suggesting or generating workouts (no auto-periodization or taper logic).
- Not counting bike, swim or gym as running km.
- Not saving drafts between visits. (assumed)

## Constraints
- The output must match the plan CSV format from feature 004: semicolon-separated, decimal comma, pace header, WEEK 1..N blocks with the last one "RACE WEEK", race cell like "RACE 42,2K".
- The start date is Monday of race week minus (weeks - 1) weeks. The CSV itself does not hold dates.
- Two-a-days use the existing "AM ... | PM ..." form.
- Home-network app with no login. The person comes from the existing person selector.

## Data sensitivity
Pace settings, which come from personal HR and threshold settings, and the person's training plan. No GPS, tokens or raw heart-rate data are involved. Pace defaults for one person must not show up for the other. Marina's HR settings stay out of docs and the repo.

## Related features
- 004-calendar-like-build: defines the plan CSV format this feature must produce.
- 011-race-day-form: projects form to race day from the plan's planned sessions, so it reads the minutes and km this builder writes.
- 019-user-switch: person-specific behaviour.
- Recent plan work (AM/PM halves, Ironman race day) means the builder has to support those formats.

## Assumptions
- Race day is always the last day of the final week, and the final week is labelled "RACE WEEK" (assumed).
- The race can fall on any weekday, so the race-week grid is fully editable (assumed).
- Per-day EASY and SubT minutes, the day VOLUME and the weekly easy %, subT % and total km are computed by the builder from the entries, not typed (assumed).
- A day note (the "(...)" text in the day header) is optional free text (assumed).
- A session entered in km is used as-is. No pace conversion is applied (assumed).

## Resolved questions
1. Race day can be any weekday (a Saturday Ironman already counts down correctly).
2. Long runs are Easy sessions; the optional day note marks them, as in `SUNDAY (long run)`.
3. The pace table matches the existing header: Easy is a single pace, HM is a min-max range plus a target. Minutes convert with the target, or the middle of the range when there is no target.
4. The number of weeks is 1 to 30.
