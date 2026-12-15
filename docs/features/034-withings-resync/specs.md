# Spec: Withings re-sync button

**Feature ID:** 034 · **Status:** Approved · **Intent:** [intent.md](./intent.md) · **Date:** 2026-12-15

## Summary
While Withings is connected, the Weight tab shows a "Re-sync Withings" button. It calls one new endpoint, `POST /api/withings/sync`, which runs the existing weight refresh (032, 033) straight away. The tab then reloads `GET /api/weight` in place. There's no new table, config, setting or field in the weight API, and the background refresh doesn't change.

## Requirements
| ID | Requirement | Priority |
|---|---|---|
| R1 | `POST /api/withings/sync` runs one weight refresh from Withings now, with the automatic sync's range and storage rules. It ignores the 15-minute spacing and never calls Garmin | Must |
| R2 | The endpoint's answer tells apart "synced", "not connected (any more)" and "failed". A failure keeps the saved weigh-ins | Must |
| R3 | The endpoint exists only for Ricardo with Withings configured, needs a valid XSRF token, and logs no weights or tokens | Must |
| R4 | The Weight tab shows the button only while `withings` is `"connected"` | Must |
| R5 | While a sync runs, the button is disabled and reads "Syncing…". When it's done, the chart and list update in place | Must |
| R6 | A failed sync shows "Couldn't sync with Withings." and keeps the chart and list. Rejected tokens show the existing "Withings disconnected" notice instead | Must |

## Acceptance criteria

**Conventions.** As in 033: now = 2026-12-09T10:00:00Z, the server zone is UTC, and all tokens and weights are invented. `withingsEngine` and `garminEngine` are `MockEngine`s that record every request. Unless stated otherwise, the link is connected, its access token is valid until 13:00:00Z, and requests carry a valid XSRF token.

### R1: Sync now
- **AC1.1** Given `last_success_at` is 2026-12-08T07:00:00Z and Withings returns a weigh-in of 82.3 kg dated 1796796000 (2026-12-09T06:00Z), when `POST /api/withings/sync` arrives, then:
  - exactly one getmeas is sent, with `startdate=1796169600` (2026-12-02) and `enddate=1796860799` (2026-12-09T23:59:59Z)
  - the response is `204` with no body
  - `weight_days` holds 82.3 for 2026-12-09, and `last_success_at` is now
- **AC1.2** Given AC1.1 just succeeded, when a second POST arrives at the same clock time, then a second getmeas is sent and the response is `204`.
- **AC1.3** For AC1.1 and AC1.2, `garminEngine` gets 0 requests.

### R2: Outcomes
- **AC2.1** Given Withings answers getmeas with JSON `status` 2555 or 601, HTTP 500, or a network error, then the response is `503` with `error` = `withings_unavailable`. `weight_days` and `last_success_at` are unchanged, and the link stays connected.
- **AC2.2** Given the access token has expired and Withings rejects the refresh token (`status` 401), then the response is `409` with `error` = `withings_not_connected`. The link is now `Disconnected` (033 AC5.2), and `weight_days` is unchanged.
- **AC2.3** Given no link, or a `Disconnected` one, then the response is the same `409`. Both engines get 0 requests.

### R3: Access and logging
- **AC3.1** Given `X-Person: marina`, or Ricardo without `WITHINGS_*` config, then the response is `404`, and `withingsEngine` gets 0 requests.
- **AC3.2** Given a missing or wrong `X-XSRF-TOKEN`, then the response is `403` `xsrf_invalid`, and `withingsEngine` gets 0 requests.
- **AC3.3** The captured logs for AC1.1, AC2.1 and AC2.2 contain no token, weight, date or epoch timestamp.

### R4: Button visibility
- **AC4.1** Given a loaded response with `withings: "connected"`, then an enabled button "Re-sync Withings" shows between the range picker and the content. This applies in both the normal and the empty state ("No weigh-ins in the last N days.").
- **AC4.2** Given `"notConnected"`, `"disconnected"`, `null` or no `withings` key, there's no button. The 033 notices are unchanged. The loading and error states show no button either.

### R5: Busy state and update
- **AC5.1** When the button is pressed, then one `POST /api/withings/sync` is sent, and the button is disabled and reads "Syncing…". The chart and list stay visible.
- **AC5.2** When the POST answers `204`, then the button is enabled and reads "Re-sync Withings" again. One `GET /api/weight` is sent for the selected range, without the loading state, and the chart and list show its response.
- **AC5.3** Given the range changes from 90 to 30 days while a sync runs, then the 30-day view loads as usual with the button still disabled and reading "Syncing…". When the POST answers, the reload uses `days=30`.

### R6: Failure in the tab
- **AC6.1** When the POST fails with anything but `409` (`503`, `500` or a network error), then "Couldn't sync with Withings." shows next to the button with `role="alert"`. The chart and list stay visible, the button is enabled, and no reload is sent.
- **AC6.2** Given that message is showing, when the button is pressed again or another range is picked, then it disappears.
- **AC6.3** When the POST answers `409`, then "Couldn't sync with Withings." never shows, and one `GET /api/weight` reload is sent. Given that returns `"disconnected"`, then the 033 notice "Withings disconnected. Showing saved weigh-ins." shows, the button is gone, and the chart and list stay visible.

## Traceability
| Success criterion (intent) | Covered by |
|---|---|
| S1 button while connected | R4 (AC4.1) |
| S2 fetches new weigh-ins without waiting for the background refresh | R1 (AC1.1, AC1.2), R5 (AC5.2) |
| S3 disabled, "Syncing…", in-place update | R5 |
| S4 error text, saved weigh-ins stay | R2 (AC2.1), R6 (AC6.1) |
| S5 Marina never sees it | R3 (AC3.1), R4 (AC4.2) |
| Resolved Q1 only while connected | R4 (AC4.2), R2 (AC2.3) |
| Resolved Q2 rejected tokens show the disconnected notice | R2 (AC2.2), R6 (AC6.3) |
| Resolved Q3 skips the 15-minute spacing | R1 (AC1.2) |

## Design

### Data from Strava
None. No Strava calls or scopes.

### Data from Withings
Unchanged from 033: the same getmeas and token-refresh calls, `user.metrics` scope, pagination, 15 s request timeout and error mapping, all in `WithingsWeightSource` and `WithingsClient`. One press makes 1–3 calls.
- **Range:** `WeightPolicy.fetchRange`, from 6 days before the last success to today.
- **Expired access token:** renewed first. A rejected refresh token disconnects the link (AC2.2).
- **Rate limit (601 or HTTP 429):** `503`, with no automatic retry. It doesn't touch the background refresh's `retryAfter`.

### Domain and adapter logic
- **`WeightSync`:** the refresh outcome is currently reduced to a retry time, so failures other than a 429 look like a success. `refreshUnlocked` now returns its `WeightFetchResult`:
  - New `suspend fun resync(today: LocalDate): WeightFetchResult` runs it under the existing lock.
  - `refresh(today): Instant?` keeps its signature and behaviour: it calls `resync` and returns the `until` of a `RateLimited` failure, otherwise null. `WellnessSync` and the existing tests don't change.
  - `switchSource` ignores the returned value, as now.
- **`WithingsConnector`:** it already holds the link repository, `WeightSync`, clock and zone, so no wiring changes. New `suspend fun resync(): WeightFetchResult`:
  - The link is `Connected`: `weight.resync(today)`, with today in the server zone.
  - Otherwise: `Failed(KeyRejected)`, without a fetch. Without this check, an unlinked `WithingsWeightSource` would fall back to Garmin.

The shared lock matters: Withings rotates the refresh token on each renewal, so a button press and a background weight step must not renew at the same time. A press waits for a weight step in progress (Withings calls only), not for the rest of the Garmin sync.

### Persistence
No schema change.

### Backend API
`POST /api/withings/sync`, added to `withingsRoutes`, which is only registered in Ricardo's stack when Withings is configured.
- Headers: `X-Person` and `X-XSRF-TOKEN`, both added by the frontend already. No query parameters. The body is ignored (Angular sends `{}`).
- It answers when the sync has finished, not when it starts.

| Outcome | Status | Body |
|---|---|---|
| `Ok` | `204` | none |
| `Failed(KeyRejected)` | `409` | `{"error":"withings_not_connected","message":"Withings is not connected."}` |
| any other `Failed` | `503` | `{"error":"withings_unavailable","message":"Couldn't sync with Withings."}` |
| bad XSRF token | `403` | the existing `xsrf_invalid` |
| Marina, or not configured | `404` | as for the other `/api/withings` routes |
| unexpected exception | `500` | the existing `internal_error` |

`GET /api/weight` is unchanged.

### Frontend (Angular)
- **Service:** `WeightService.syncWithings(): Observable<unknown>` posts `{}` to `/api/withings/sync`. No new interface, because a success has no body.
- **`WeightPage`:** follow the "Are you sick?" answer in `recovery-page.ts`, which has the same shape (busy signal, failed signal, `409` treated as done, then a quiet reload).
  - Signals `syncing` and `syncFailed`. `load()` also clears `syncFailed`.
  - `resync()` sends the POST. On `204` or `409` it calls `this.loads.next(this.range())`, the existing quiet reload. On any other error it sets `syncFailed`.
- **Template:** inside `@case ('loaded')`, a third branch next to the two 033 notices, for `view.withings === 'connected'`: a `.resync` row with the button (existing `.retry` style) and the error text. It must not use the `.withings` class, because 033's test checks that a connected tab has no notice.
- **Styles:** `.resync` spacing, the disabled button at `opacity: 0.5` and the error in `--color-worse`, both as on the Recovery page.
- **States:**

| State | Shows |
|---|---|
| Loading, error | Unchanged, no button |
| Empty or normal, connected | Button, then the existing content |
| Syncing | Disabled "Syncing…" button, existing content stays |
| Sync failed | Button, error text, existing content stays |
| Not connected, disconnected | The 033 notice, no button |

- **Chart:** unchanged.

### Files expected to change
**Backend**
- `backend/src/main/kotlin/app/stravadashboard/domain/weight/WeightSync.kt`
- `backend/src/main/kotlin/app/stravadashboard/withings/WithingsConnector.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/WithingsRoutes.kt` (its KDoc says both routes are navigations without `X-Person`, so update that too)
- `backend/src/main/kotlin/app/stravadashboard/api/ErrorResponse.kt` (two constants)
- `backend/src/test/kotlin/app/stravadashboard/api/WithingsRoutesTest.kt`

**Frontend**
- `frontend/src/app/core/api/weight.service.ts`
- `frontend/src/app/features/weight/weight-page.ts`, `weight-page.html`, `weight-page.scss`, `weight-page.spec.ts`

## Edge cases
| Case | Expected behaviour |
|---|---|
| Nothing new in Withings (the scale hasn't uploaded yet) | `204`. The button returns to normal and the tab looks the same, with no message |
| Second weigh-in of the same day | The first one still counts (033), so the tab doesn't change |
| Background weight step running when the button is pressed | The POST waits for it, then fetches again |
| Background reload (`dataVersion`) lands while syncing | The content updates, and the button stays disabled |
| Leaving the tab or switching person while syncing | The page drops the request. The backend finishes and stores the result, which shows on the next load |
| The sync succeeds but the reload fails | The old content stays, as for any failed quiet reload (032). The next reload shows the new data |
| Last success more than 120 days ago, or never | 120 days are fetched, by the existing `fetchRange` rule |
| Time zones and DST | Unchanged: days are bucketed in the server zone (033 AC4.3) |
| Activities without GPS or HR, pace and distance units | Not relevant: no activity data |

## Privacy
- **Data fields and sensitivity:** daily body weight (health data) and the Withings OAuth tokens, as in 033.
- **Storage and retention:** nothing new. Weigh-ins are pruned at 120 days, and rejected tokens are deleted.
- **Scopes:** unchanged (`user.metrics`).
- **Applicable privacy-check items:**
  - 2, 15 ✅ The browser gets a status code and a fixed error text, never a token or a Withings body.
  - 3 ✅ Token renewal and deletion reuse 033, under the same lock.
  - 8, 9 ✅ No new log lines. The existing ones hold statuses and counts only (AC3.3).
  - 10 ✅ Fixed error bodies.
  - 11 ⚠ Existing: no login, home network only. Anyone on the network could press the button, which only reads from Withings.
  - 14 ✅ POST with the XSRF check (AC3.2).
  - 21 ✅ Invented fixtures.
  - The other items are n/a or unchanged from 033.

## Test plan
| AC | Test type | Test name |
|---|---|---|
| AC1.1–AC1.3 | backend route (`WithingsRoutesTest`) | `034 R1 - sync fetches now, also right after a success, and never calls garmin` |
| AC2.1 | backend route | `034 R2 - failed sync is 503 and keeps weigh-ins and link` |
| AC2.2, AC2.3 | backend route | `034 R2 - rejected tokens or no link is 409` |
| AC3.1 | backend route | `034 R3 - sync is 404 for marina or when not configured` |
| AC3.2 | backend route | `034 R3 - sync needs the xsrf token` |
| AC3.3 | backend route (log capture) | `034 R3 - sync logs no tokens, weights or dates` |
| AC4.1 | frontend component (`weight-page.spec.ts`) | `034 R4 - connected shows the button, also when empty` |
| AC4.2 | frontend component | `034 R4 - no button unless loaded and connected` |
| AC5.1, AC5.2 | frontend component | `034 R5 - syncs once, then reloads in place` |
| AC5.3 | frontend component | `034 R5 - range change while syncing` |
| AC6.1, AC6.2 | frontend component | `034 R6 - failure keeps the content and clears on retry or range change` |
| AC6.3 | frontend component | `034 R6 - 409 shows the disconnected notice, not the error` |

The existing `WeightSyncTest`, `WellnessSyncWeightTest` and `WithingsConnectorTest` must pass unchanged. They show that the background refresh is as before.

## Out of scope
- Re-reading the full 120 days. Older edits or deletions in the Withings app are not picked up.
- A "Last synced" time or any new field in the weight API.
- Changing the automatic background refresh.
- Any new Withings data, or a re-sync for Garmin weigh-ins.

## Suggested follow-ups
- A short "No new weigh-ins" line after a sync that finds nothing new.

## Risks & decisions to confirm
- **Button label (decision):** the intent fixes the busy and error texts but not the normal label. This spec uses "Re-sync Withings".
- **No message when nothing is new (decision):** right after a weigh-in, the scale may not have uploaded yet. The sync then succeeds and the tab looks the same, so you'd press again a little later.
- **Withings rejection codes (risk, from 033):** the status codes that count as "rejected" are still unconfirmed against the real API (033 build step 2). If a revoked token answers with another code, the button shows "Couldn't sync with Withings." instead of the disconnected notice.
