# Intent: Plan builder, typical week

**Feature ID:** 029 · **Status:** Approved · **Date:** 2026-12-13

## Problem
In the plan builder (027) every training week has to be filled in or copied one by one, even when most weeks are the same. The pace table shows three number boxes with no labels, so it is unclear which one is the fastest end, the slowest end or the target. The AM and PM columns in the week grid are not labelled on desktop.

## Who & when
Me (or Marina, whichever person is selected), when building a plan for a new race. (assumed)

## Desired outcome
I fill in one "Typical week" and every training week follows it automatically. I only open a per-week list when I want one week to differ, for example an easier first week. The pace inputs are labelled Min, Target and Max, and the workout columns are labelled AM and PM. The downloaded CSV is the same as before.

## Success criteria
- S1: The pace table has a heading row over the inputs reading Min, Target, Max, and the inputs are in that order.
- S2: A line under the heading says: "Min is the fastest end of the range, Max the slowest. Easy has only a target."
- S3: A separate "Typical week" card applies to every week from Week 1 to the week before race week.
- S4: Race week is its own card, always visible and starting empty.
- S5: A "Change single weeks" button opens a list Week 1 to Week N-1. Each week starts out showing the typical week's sessions.
- S6: When I edit a week it is tagged "Changed" and gets a "Back to typical week" button that returns it to the typical week.
- S7: Later edits to the typical week update every unchanged week. Changed weeks keep their own entries.
- S8: "Copy previous week" is available only inside the single-weeks list.
- S9: Problems in unchanged weeks are listed once, on the typical week, not once per week.
- S10: On desktop one heading row over the days reads Day, Note, AM, PM, km. On phones, where the slots stack, each slot has a small "AM" or "PM" label instead.
- S11: The downloaded CSV loads in the calendar exactly as one from 027 does, with every week filled in.

## Non-goals
- No change to the backend or the CSV format.
- No saving of drafts or the typical week between visits (same as 027). (assumed)
- No automatic progression or build-up between weeks.
- No separate "typical" version of race week.

## Constraints
- The page fills in the full weeks before it asks for the preview.
- Nothing new is stored.
- Home-network app with no login; the person comes from the person selector.

## Data sensitivity
None new. The pace values and plan are the same personal settings as in 027, and nothing new is stored or sent.

## Related features
- 027-plan-builder: this changes its page. The pace table, week grid, copy-previous-week and per-week problem listing are all affected.
- 004-calendar-like-build: the CSV format is unchanged.
- 010-workout-pace-picker: it may use the same Min, Target and Max pace idea. (assumed)

## Assumptions
- With a separate Typical week card, Week 1 is an ordinary week that follows the typical week until changed (assumed).
- If the number of weeks changes, the new weeks follow the typical week and changed weeks that remain keep their entries.
- A week counts as "Changed" from the first edit to it, and stays "Changed" until "Back to typical week" is pressed, even if its entries are typed back to match the typical week.
- When the plan has only 1 week there is only race week, so the Typical week card and the "Change single weeks" button are hidden.

## Decisions (open questions answered 2026-12-13)
1. A week edited back to match the typical week stays "Changed" until "Back to typical week" is pressed.
2. Reducing the number of weeks works as in 027: weeks are removed from the Week 1 end. A warning is asked only when a removed week is a changed one. Unchanged weeks are removed without asking.
3. With 1 week (race week only), the Typical week card and the "Change single weeks" button are hidden.
