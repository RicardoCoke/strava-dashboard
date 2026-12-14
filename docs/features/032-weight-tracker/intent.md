# Intent: Weight tracker

**Feature ID:** 032 · **Status:** Approved · **Date:** 2026-12-13

## Problem
The dashboard shows running and recovery data but nothing about body weight. To follow a weight-loss effort I have to look at the Garmin Connect app, where it is hard to see the real trend through day-to-day noise or to compare week against week.

## Who & when
Both of us, each on our own data via the person switch. Checking in regularly (e.g. after a morning weigh-in or on a weekly review) to see whether weight is actually heading down.

## Desired outcome
A new tab shows my weight over a selectable period, with a smoothed trend and a light green band showing where it is likely headed. Next to it, a weekly list shows each week's average weight and whether it went up or down versus the week before, so progress is clear at a glance without being fooled by daily fluctuations.

## Success criteria
- S1: A new tab shows a graph of my weight over the last 90 days by default.
- S2: I can switch the range between 90, 60, 30 days and 1 week (7 days), and the graph updates.
- S3: A smoothed trend line runs through my weigh-ins.
- S4: A light green band extends about 2 weeks beyond today, showing where the trend is headed. It is as wide as my normal day-to-day scatter and gets wider the further ahead it goes.
- S5: A list beside the graph shows each Monday-Sunday week in the selected range with its average weight and the change versus the previous week (e.g. "82.4 kg, -0.5").
- S6: A week with lower average than the previous week is green, a higher one is red.
- S7: The current unfinished week is clearly marked as in progress.
- S8: Weigh-ins recorded in Garmin Connect appear in the tab without manual entry.
- S9: Each person sees only their own weight, via the existing person switch.

## Non-goals
- Manual weight entry in the dashboard.
- Body fat, BMI, calories or any other body composition metric.
- Goal weight, goal line or goal setting.
- Units other than kg.

## Constraints
- Data source: Garmin Connect weigh-ins (Garmin scale or entered in the Garmin Connect app), synced like resting HR.
- Unit: kg.
- If several weigh-ins fall on one day, the first one counts.
- Weeks run Monday to Sunday.
- Range options: 90 (default), 60, 30 days and 7 days.
- Lives in its own tab.
- Stored only in the local per-person database.

## Data sensitivity
Body metric (weight). Personal data: stays in the local per-person database, same handling as heart rate, never sent to outside services and never logged.

## Related features
- 015 Garmin resting HR/HRV: same sync approach and source.
- 023 Recovery tab: closest existing tab pattern for a Garmin-synced body metric.
- 028 Graph range picker: existing range selection behaviour; this tab's picker has different options (90/60/30/7).
- 019 User switch: provides per-person data.

## Assumptions
- Garmin's Personal API exposes weigh-ins: `GET /weight-service/weight/range/{start}/{end}?includeAll=true` (confirmed in Garmin's own client, github.com/garmin/connect-personal-api-python, `get_weight_measurements`). Response fields and units not yet checked against a real call.
- "1 week" means the last 7 days (assumed).
- The 2-week projection stays visible regardless of selected range (assumed).
- Days without a weigh-in are simply skipped, not filled in (assumed).
- Past weigh-ins are back-filled from Garmin on first sync, enough to cover 90 days (assumed).
- A week with no previous week to compare against shows no change value (assumed).
- Weeks that are only partly inside the selected range still appear, using the weigh-ins available (assumed).

## Resolved questions
1. The 2-week projection is fixed for every range. The trend is always computed from the last 4 weeks of weigh-ins, even on the 7-day view, so it isn't jumpy.
2. The in-progress week shows its average so far and its change vs last week, coloured the same way, with an "in progress" label.
3. A week with no weigh-ins shows as "no weigh-ins" with no colour; the next week compares against the most recent week that has data.
