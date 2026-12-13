# Intent: Weekly distance bars coloured by heart-rate zone

**Feature ID:** 030 · **Status:** Approved · **Date:** 2026-12-13

## Problem
The Weekly distance chart on the dashboard shows only how far I ran each week. Every bar is one colour, so I can't tell whether a week was mostly easy running or had a lot of hard effort. Zwift Companion and Runalyze show this at a glance; I have to look elsewhere to get it.

## Who & when
Me and the second person using the dashboard, whenever we open the dashboard page and look at weekly volume and how the training was distributed.

## Desired outcome
Each weekly bar keeps its height (the week's km) but is split into coloured segments for easy, subT and hard, sized by the share of heart-rate time spent in each zone. The zones are the same three the Training load card already uses. Runs with no usable heart rate show as a grey "no HR" segment, so the bar still adds up to the full distance.

## Success criteria
- S1: Each weekly bar's total height still equals that week's km.
- S2: Each bar is split into easy, subT and hard colours in proportion to the share of heart-rate time in each zone. A 40 km week with 80% easy time shows about 32 km of easy colour.
- S3: The zone boundaries match the Training load card for the same person (e.g. "easy < 153 · subT 153–175 · hard > 175" for LTHR 175).
- S4: Distance from runs without heart rate data (old Strava runs, no HR recorded, HR still importing) appears as a grey "no HR" segment, so no km goes missing from the bar.
- S5: The current week is marked with a thin outline instead of the old accent colour.
- S6: The tooltip for a week shows total km, number of runs and the % per zone, and still says "(this week)" for the current week.
- S7: A small legend under the chart names easy, subT, hard and no HR with their colours.
- S8: The chart still works with the Default / 30d / 60d / 90d range picker from feature 028.
- S9: Each person sees their own zones, based on their own LTHR.

## Non-goals
- A toggle back to plain single-colour bars.
- A per-run zone breakdown.
- A zone-settings UI. Zones keep coming from LTHR_BPM in `.env`.
- 5-zone models like Zwift or Runalyze use.
- Any change to the Training load card.
- Changes to other charts.

## Constraints
- Reuse the existing three zones (easy, subT, hard), derived from each person's LTHR.
- Bar height stays the week's km. Segments are split by share of HR time, not by distance.

## Data sensitivity
Heart rate is involved. It is already stored as per-run histograms, and only per-week zone percentages would reach the browser. No GPS, no tokens, no sharing.

## Related features
- 028 (graph range picker): the new bars must work with the 30d / 60d / 90d ranges.
- The Training load card and its zone logic: this feature must stay consistent with it and must not change it.
- 021 (switch to Garmin): older Strava-synced runs may lack HR and fall into "no HR".
- No existing `intent.md` files were found in this worktree to compare against.

## Assumptions
- The time share in each zone applies to the whole run's distance, so a run's km is split by its HR-time share (assumed).
- Runs whose HR is pending or unavailable count wholly as "no HR" (assumed).
- A run with a partial HR histogram is treated by the share of the time that has HR, and is not split further (assumed).
- The same zone colours should be readable on the app's existing light and dark styling (assumed).

## Resolved questions
1. When HR finishes importing later, is it fine for a past week's bar to change colours on the next refresh? **Yes.**
2. Zone colours: reuse the existing palette: easy = accent `#00f19f`, subT = caution `#ffc857`, hard = worse `#ff6b4a`, no HR = secondary `#6f8299`.
