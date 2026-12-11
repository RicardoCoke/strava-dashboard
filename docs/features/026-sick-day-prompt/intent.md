# Intent: Sick day prompt

**Feature ID:** 026 · **Status:** Approved · **Date:** 2026-12-11

## Problem
When I'm getting sick, my Recovery drops, my resting HR climbs and my HRV falls, but the Recovery page just shows a red-ish day like any other bad day. I can't tell "sick" from "slept badly or trained hard", and nothing records that I was ill, so later I can't explain a dip in the graphs.

## Who & when
Ricardo and Marina, each on their own data via the person switch. Whenever we open the Recovery page and a recent day looks like illness.

## Desired outcome
Days that look like illness (low Recovery, resting HR clearly up, HRV clearly down) are picked out on the Recovery graphs. The app asks me whether I was sick, and I can answer Yes, No, or dismiss the question with a cross. Flagged days get a soft, darker red band behind them in the graphs, with "Sick" on mouseover.

## Success criteria
- S1: A day is flagged only when all three hold: Recovery is under 40 %, resting HR is at least 5 bpm above baseline, and HRV is at least 15 % below baseline.
- S2: A day missing resting HR or HRV is never flagged.
- S3: On the Recovery page, flagged days show a soft, darker red band behind the day in the Sleep, Recovery and Strain graphs.
- S4: Hovering a flagged day shows the word "Sick" ("Sick?" before an answer, "Sick" after Yes; decision 6).
- S5: The app asks me "Are you sick?" with a Yes button, a No button and a cross to dismiss without answering.
- S6: It works the same for Ricardo and Marina, each seeing only their own flags and answers.
- S7: Recovery % and the other numbers on the page are unchanged.

## Non-goals
- No change to how Recovery % is calculated.
- No streaks, counts or statistics of sick days.
- No alerts outside the app (no push, email or phone notifications).
- Not shown on the Performance page (assumed, see Assumptions).
- No medical advice or diagnosis; it is a prompt only.

## Constraints
- Recovery under 40 %, resting HR +5 bpm vs baseline, HRV down 15 % vs baseline (user stated).
- Highlight is a "lower tone" (softer, darker) red, distinct from the existing red zone.
- Yes / No buttons plus a cross to skip (user stated).
- Home network only, no login; the person switch decides whose data is used.

## Data sensitivity
Health data: resting HR, HRV, recovery score, and now a new "was sick" answer per person per day. Stays in each person's own data, not shared between the two people, and not logged.

## Related features
- 020 whoop-rings: source of Recovery % and its 30-day baselines.
- 023 recovery-tab: the page and graphs that get the highlight.
- 015 garmin-resting-hr-hrv: already flags resting HR +5 bpm and HRV -15 % against a 7-day baseline. Same thresholds, different baseline; the two flags could disagree on a given day.
- 017 weekly-summary: header bell, an existing in-app notification pattern the question might reuse.
- 019 user-switch: per-person data.

## Assumptions
- (assumed, default not objected to) Baseline is the same 30-day baseline Recovery % uses, not 015's 7-day one.
- (assumed, default not objected to) Highlight appears on all three Recovery page graphs (Sleep, Recovery, Strain), not on the Performance page.
- (assumed, default not objected to) Non-goals above: no calculation change, no sick-day counts, no outside-app alerts.
- (assumed) "Resting HR at least 5 bpm above" and "HRV at least 15 % below" are inclusive thresholds, matching 015.
- (assumed) Answers are remembered so the same day isn't asked again.

## Decisions (were open questions; the user accepted every suggested default on 2026-12-11)
1. The question appears on the Recovery page only, as a small banner above the graphs.
2. It asks only about the most recent flagged day, and only if that day is within the last 3 days (today, yesterday or the day before). Older flagged days stay highlighted but are not asked about.
3. "No" removes the band for that day. "Yes" keeps it, as "Sick".
4. Answers are saved per person on the server, so they survive a reload and show on other devices.
5. The cross hides the question for that day for good. The band stays, as an unanswered "Sick?".
6. Mouseover text is "Sick?" before an answer and "Sick" after Yes.
7. An answer can't be changed later (out of scope for now).
8. A "Yes" also covers the run of flagged days just before the asked day, so a multi-day illness is marked "Sick" with one answer. "No" and the cross cover the asked day only. (Decided by the user while approving the spec, 2026-12-11.)
