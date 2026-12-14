# Intent: Withings weight source

**Feature ID:** 033 · **Status:** Approved · **Date:** 2026-12-14

## Problem
The Weight tab (032) only reads weigh-ins from Garmin Connect, but my scale is a Withings scale that syncs only to the Withings app. Withings has no direct link to Garmin Connect, and the workarounds (Withings to MyFitnessPal to Garmin, or the community withings-sync script) are flaky and don't backfill history. So the tab has no real data for me.

## Who & when
Me (Ricardo) only, after a morning weigh-in or on a weekly review, looking at the existing Weight tab. Marina is unaffected.

## Desired outcome
My Weight tab shows the weigh-ins from my Withings scale, read straight from Withings. The trend line, projection band and weekly list from 032 work on my real scale data, with no Garmin detour and no flaky middle service. After a one-time sign-in to Withings, it keeps working without me touching it.

## Success criteria
- S1: I can connect my Withings account once, from the app, by approving access on the Withings site.
- S2: After connecting, my Weight tab shows my Withings weigh-ins, with the 032 trend, band and weekly list working as before.
- S3: The first sync brings in about the last 120 days of weigh-ins, so the default 90-day view is full from the start.
- S4: New weigh-ins from my scale show up on later syncs without manual entry or re-connecting.
- S5: While Withings is my source, my Garmin weigh-ins do not appear or mix in; there is a single source.
- S6: Marina's Weight tab is unchanged and still reads from Garmin.
- S7: If my Withings connection stops working (expired or revoked), the Weight tab shows a "Withings disconnected" notice with the Connect link, while my cached weigh-ins stay visible, instead of the tab silently going stale.

## Non-goals
- Merging Withings and Garmin weigh-ins, or any tie-break between them.
- Withings for Marina, or a general multi-provider setup.
- Body fat, BMI or any other body composition metric; units other than kg.
- Manual weight entry.
- Importing more than 120 days of history.
- Any other Withings data (sleep, activity, blood pressure).

## Constraints
- Data source for me: the Withings public API, read directly; Withings replaces Garmin as my weight source.
- Kept from 032 unchanged: kg only, the first weigh-in of each day counts, 120-day retention.
- Sign-in is a "Connect Withings" link in the app: approve on the Withings site, Withings returns me to the Pi, which saves the token in my database.
- Requires me to register a free Withings developer app; its client ID and secret go in `.env`.
- Client secret and tokens stay in the backend (env vars or my per-person database); never sent to the browser, never in URLs or logs.
- No login in the app; served only on the home network (Raspberry Pi).
- Weights are never logged. Test fixtures use invented data only.

## Data sensitivity
Body metric (weight) plus OAuth credentials (client secret, access and refresh tokens). Weights stay in my local per-person database, same as 032. Credentials stay backend-only and are never logged or exposed to the browser.

## Related features
- 032 Weight tracker: this feature only changes where my weigh-ins come from; the tab itself is unchanged.
- 015 Garmin resting HR/HRV and 009/022 sync: existing sync approach the new source should fit into.
- 019 User switch: per-person data and per-person source.
- 021 Garmin activities: precedent for switching a person's data source and keeping old data.

## Assumptions
- Withings replaces Garmin only for the person who has connected; a person without a connection stays on Garmin (assumed).
- Connecting Withings clears my cached weigh-ins and refills the last 120 days from Withings, so only one source is ever shown. The Garmin data itself stays in Garmin Connect.
- Withings tokens are short-lived and renewed automatically in the background (assumed).
- The Withings callback (redirect) URL is the Pi's home-network address. Withings' docs don't say whether it accepts one; if it refuses it when I register the developer app, the fallback is a tiny public https page registered as the callback that only forwards my browser straight back to the Pi with the one-time code (the code is valid for 30 seconds).
- Timestamps are assigned to a calendar day in my local time zone (assumed).
- Backfill happens on first sync after connecting, not on a schedule (assumed).

## Resolved questions
1. An expired or revoked connection shows a "Withings disconnected" notice with the Connect link on the Weight tab; cached weigh-ins stay visible (S7).
2. Connecting replaces my cached Garmin weigh-ins with Withings ones: the cache is cleared and 120 days are refilled from Withings.
3. If Withings refuses the Pi's address as callback, the fallback is a public forwarding page, not pasting a code.
