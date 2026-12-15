# Intent: Withings re-sync button

**Feature ID:** 034 · **Status:** Approved · **Date:** 2026-12-15

## Problem
My Weight tab only picks up new Withings weigh-ins when the background refresh happens to run (at most every 15 minutes, and only after a successful Garmin wellness fetch). After stepping on the scale I have no way to say "fetch it now", so I wait and wonder whether the tab is stale.

## Who & when
Me (Ricardo), right after a weigh-in or when the tab looks out of date. Marina has no Withings and is unaffected.

## Desired outcome
The Weight tab has a button that fetches my latest Withings weigh-ins on demand. While it runs, the button is disabled and reads "Syncing…". When it finishes, the chart and list update in place.

## Success criteria
- S1: With Withings connected, the Weight tab shows a re-sync button.
- S2: Pressing it fetches new weigh-ins from Withings, and today's weigh-in appears without waiting for the background refresh.
- S3: While it runs, the button is disabled and reads "Syncing…", and the chart and list update in place when it is done, with no page reload.
- S4: If the sync fails, the tab shows "Couldn't sync with Withings." and my saved weigh-ins stay visible.
- S5: Marina never sees the button.

## Non-goals
- Re-reading the full 120 days. The button covers the same range as the automatic sync: since the last success, plus about a week. Older edits or deletions in the Withings app are not picked up.
- A "Last synced" time or any new field in the weight API.
- Changing the automatic background refresh.
- Any new Withings data, or a re-sync for Garmin weigh-ins.

## Constraints
- Error text is exactly "Couldn't sync with Withings."; the busy label is "Syncing…".
- Kept from 032 and 033: kg only, the first weigh-in of each day counts, 120-day retention.
- Weights and tokens are never logged; tokens stay in the backend.

## Data sensitivity
Body metric (weight) and Withings OAuth tokens, as in 033. Nothing new is stored or exposed to the browser.

## Related features
- 032 Weight tracker: the tab that gets the button.
- 033 Withings weight source: the connection, token handling, and the "Withings disconnected" and "Connect Withings" notices this reuses.

## Assumptions
- The button contacts Withings directly and neither waits for nor triggers a Garmin sync.
- The automatic background refresh stays as it is.

## Resolved questions
1. The button shows only while Withings is connected. Not connected and disconnected keep the existing "Connect Withings" notice without the button.
2. If Withings rejects the tokens during a re-sync, the tab shows the existing "Withings disconnected" notice instead of "Couldn't sync with Withings."
3. Pressing the button skips the 15-minute spacing of the background refresh.
