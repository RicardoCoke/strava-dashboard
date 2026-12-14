# Spec: Withings weight source

**Feature ID:** 033 · **Status:** Approved · **Intent:** [intent.md](./intent.md) · **Date:** 2026-12-14

## Summary
Ricardo's weigh-ins come from the Withings public API instead of Garmin Connect once he has connected Withings. Nothing else about the Weight tab (032) changes.
- A "Connect Withings" link on his Weight tab starts a standard OAuth 2 flow: `GET /api/withings/connect` redirects to Withings, and Withings redirects back to `GET /api/withings/callback`. The callback saves the tokens in his own SQLite file, clears the cached (Garmin) weigh-ins and refills the last 120 days from Withings straight away.
- From then on, the existing weight step of the wellness refresh (032) reads Withings instead of Garmin. It renews the 3-hour access token by itself, and when Withings rejects the tokens it deletes them and marks the link "disconnected".
- `GET /api/weight` gains one field, `withings`, so the tab can show a "Connect Withings" link before connecting and a "Withings disconnected" notice afterwards. The cached weigh-ins stay visible in both cases.

Marina, and Ricardo without the three `WITHINGS_*` env vars, keep the 032 Garmin behaviour exactly.

## Requirements
| ID | Requirement | Priority |
|---|---|---|
| R1 | `WITHINGS_CLIENT_ID`, `WITHINGS_CLIENT_SECRET` and `WITHINGS_REDIRECT_URI` configure Withings for Ricardo only. All three must be set together and need a Garmin key. The values are never printed | Must |
| R2 | `GET /api/withings/connect` redirects the browser to Withings' consent page with scope `user.metrics` and a fresh single-use `state` | Must |
| R3 | `GET /api/withings/callback` checks `state` and swaps the code for tokens. It then switches the weight source in one locked step (clear the cache, save the tokens, refill 120 days) and redirects to `/weight`. A failed callback changes nothing | Must |
| R4 | A Withings weigh-in source reads `getmeas` (weight, real measures) with pagination. It keeps the first valid weigh-in per local day, in kg, maps every failure to a result value and never logs weights or tokens | Must |
| R5 | The access token is renewed before it expires and rotated tokens are saved. When Withings rejects the tokens, they are deleted and the link becomes "disconnected", with no fallback to Garmin | Must |
| R6 | Once a Withings link exists (connected or disconnected), the weight step reads Withings only. Before that it reads Garmin. Fetch ranges, storage and retention follow 032 unchanged. A source switch can't interleave with a refresh | Must |
| R7 | A new per-person `withings_link` table holds the tokens. `WeightRepository` gains `clear()` | Must |
| R8 | `GET /api/weight` adds a top-level `withings`: `"notConnected"`, `"connected"`, `"disconnected"` or `null` (not offered). The other fields are unchanged | Must |
| R9 | The Weight tab shows a "Connect Withings" link when not connected, and a "Withings disconnected" notice with the same link when disconnected. Chart and list stay visible | Must |
| R10 | A static forwarding page for the callback, built **only if** Withings refuses the Pi's home-network address as callback URL (build step 1) | Could |

## Acceptance criteria

**Conventions.** Unless stated otherwise:
- now = **2026-12-09T10:00:00Z** (Wednesday), the server zone is UTC (`TEST_ZONE`) and today is 2026-12-09.
- Withings is configured with `WITHINGS_CLIENT_ID=invented-id`, `WITHINGS_CLIENT_SECRET=invented-secret` and `WITHINGS_REDIRECT_URI=http://192.0.2.10:8080/api/withings/callback` (a documentation-only IP).
- Ricardo has a Garmin key. Tokens, codes, states and weights are invented.
- `withingsEngine` and `garminEngine` are Ktor `MockEngine`s that record every request.

### R1: Withings settings
- **AC1.1** Given the three `WITHINGS_*` values and `GARMIN_API_KEY`, when `AppConfig.fromEnvironment` runs, then `config.ricardo.withings` holds the three values (trimmed). `config.marina?.withings` is null, even when every `MARINA_*` key is set.
- **AC1.2** Given none of the three is set (or all are blank), then `withings` is null and startup works as today.
- **AC1.3** These configs stop startup with a fixed message that contains no configured value:
  - One or two of the three set: `WITHINGS_CLIENT_ID, WITHINGS_CLIENT_SECRET and WITHINGS_REDIRECT_URI must be set together (see .env.example)`.
  - `WITHINGS_REDIRECT_URI` isn't an absolute `http` or `https` URL (for example `pi/callback` or `ftp://x/y`): `WITHINGS_REDIRECT_URI must be an absolute http(s) URL`.
  - All three set but no `GARMIN_API_KEY`: `WITHINGS_* needs GARMIN_API_KEY: the weight refresh runs in the Garmin sync`.
- **AC1.4** `AppConfig.toString()` contains `withings=<set>` or `withings=<unset>` and never the ID, the secret or the URI. `WithingsSettings.toString()` is `WithingsSettings(<redacted>)`.

### R2: Connect
- **AC2.1** Given Withings is configured, when the browser opens `GET /api/withings/connect` without an `X-Person` header, then the response is `302` with `Cache-Control: no-store` and a `Location` of `https://account.withings.com/oauth2_user/authorize2`. Its decoded query parameters are exactly:
  - `response_type=code`
  - `client_id=invented-id`
  - `scope=user.metrics`
  - `redirect_uri=http://192.0.2.10:8080/api/withings/callback`
  - `state=<S>`, where S is 43 base64url characters (32 random bytes)

  No request reaches `withingsEngine`.
- **AC2.2** Given two connects in a row, then their states differ, and only the second is pending. A callback with the first fails as in AC3.3.
- **AC2.3** In these cases `GET /api/withings/connect` and `GET /api/withings/callback` return 404, and no table changes:
  - Withings isn't configured
  - the request has `X-Person: marina`
- **AC2.4** For AC2.1, the captured logs contain neither S, nor `invented-id`, nor `account.withings.com`. `CallLogging` logs the status, method and path only, never the query string or the `Location` header.

### R3: Callback
- **AC3.1** Given a pending state S from AC2.1 that is less than 10 minutes old, and given Withings' token endpoint answers `{"status":0,"body":{"access_token":"invented-access-1","refresh_token":"invented-refresh-1","expires_in":10800}}`, when `GET /api/withings/callback?code=invented-code&state=S` arrives, then these steps run in order:
  1. One `POST https://wbsapi.withings.net/v2/oauth2` is sent, form-encoded, with exactly `action=requesttoken`, `grant_type=authorization_code`, `client_id=invented-id`, `client_secret=invented-secret`, `code=invented-code` and `redirect_uri=http://192.0.2.10:8080/api/withings/callback`.
  2. Every `weight_days` row (the Garmin weigh-ins) and the `weight_state` row are deleted.
  3. `withings_link` row 1 is saved with `invented-access-1`, `invented-refresh-1` and `access_expires_at` 2026-12-09T13:00:00Z.
  4. One getmeas call fetches `startdate=1786406400` (2026-08-11T00:00:00Z, today − 120) to `enddate=1796860799` (2026-12-09T23:59:59Z). Its weigh-ins are stored, and `weight_state.last_success_at` is set to now.
  5. The response is `302`, with `Location: /weight` and `Cache-Control: no-store`.

  `garminEngine` gets no weight request.
- **AC3.2** Given step 4 fails (`Unavailable`, `RateLimited` or an unexpected exception), then steps 2 and 3 still stand, and the response is still `302 /weight`. `last_success_at` stays null, so the next wellness refresh fetches today − 120 to today from Withings.
- **AC3.3** Given any of these, the response is still `302 /weight`, and no `weight_days`, `weight_state` or `withings_link` row changes:
  - no pending state
  - a different state
  - a state that is 10 minutes old or older
  - a state already used: a second callback with S
  - an `error` parameter (for example `error=access_denied`)
  - no `code`
  - the token endpoint answers a non-zero `status`, `status` 0 without both tokens or with `expires_in` ≤ 0, an HTTP error, a timeout or a body that isn't JSON

  The token endpoint isn't called for the state, error and missing-code cases. Any callback consumes the pending state.
- **AC3.4** Given Withings is already linked (connected or disconnected) and the cache holds Withings weigh-ins, when a new connect and callback succeed, then AC3.1 applies unchanged: the cache is cleared, the new tokens are saved and 120 days are refilled.
- **AC3.5** Given a weight refresh for Ricardo is in progress (its fetch is suspended) when the callback's token exchange returns, then step 2 starts only after that refresh has stored its result. After the callback, `weight_days` holds only the weigh-ins from step 4.
- **AC3.6** Each callback logs exactly one line: `Withings connect finished: result=<CONNECTED|STATE_INVALID|DENIED|TOKEN_REJECTED|RATE_LIMITED|UNAVAILABLE>`. The captured logs for AC3.1–AC3.5 never contain any of these:
  - `invented-code` or S
  - a token or `invented-secret`
  - `account.withings.com`
  - a weight, a date or an epoch timestamp

### R4: Withings weigh-in source
- **AC4.1** Given a connected link whose access token is valid until 2026-12-09T12:00:00Z, when `fetch(2026-12-02, 2026-12-09)` runs, then exactly one `POST https://wbsapi.withings.net/measure` is sent. It has `Authorization: Bearer invented-access-1` and the form `action=getmeas`, `meastype=1`, `category=1`, `startdate=1796169600`, `enddate=1796860799`, with no `offset`.
- **AC4.2** Given two groups with `attrib` 0 and `category` 1, listed in this order:
  - `date` 1796713800 (2026-12-08T07:10Z) with measure `{"type":1,"value":82600,"unit":-3}`
  - `date` 1796709600 (06:00Z) with `{"type":1,"value":82300,"unit":-3}`

  then the result holds `WeighIn(2026-12-08, Kg(82.3))`: the earliest `date` wins. kg = `BigDecimal.valueOf(value).scaleByPowerOfTen(unit).toDouble()`, so `8255` with unit `-2` gives exactly 82.55.
- **AC4.3** A group's day is its `date` in the server zone. Given the zone Europe/Amsterdam, a group dated 1796772600 (2026-12-08T23:30:00Z) is a weigh-in for 2026-12-09.
- **AC4.4** These rules apply to messy data:
  - A group is skipped when its `attrib` is 1 (ambiguous: the scale couldn't tell whose weight it was) or 4 (estimated at sign-up), its `category` isn't 1, it has no `date`, or its local date is outside `oldest..newest`. Any other `attrib` is kept, including 2 (entered in the Withings app).
  - Within a group, only a measure with `type` 1, a `value`, a `unit` and a kg value above 0 counts. A group without one gives no weigh-in, and the earliest valid group of that day counts.
  - Unknown keys are ignored. No other measure type (fat mass, BMI and so on) is decoded.
- **AC4.5** Pagination works like this:
  - Given the first response has `"more": 1, "offset": 400` (or `"more": true`), then a second request is sent with the same form plus `offset=400`.
  - Given a response with `"more": 0`, `false` or no `more`, the loop stops. Weigh-ins from all pages are merged, and the earliest per day wins across pages.
  - Given more than 10 pages, or `more` set with an `offset` that isn't higher than the one before, then the result is `Failed(Unavailable)`, with no partial result.
- **AC4.6** getmeas answers map as follows:
  - HTTP 429, or JSON `status` 601: `Failed(RateLimited(now + 15 min))`
  - JSON `status` 100, 101, 102, 200 or 401: handled by AC5.3
  - any other non-zero `status`, a non-2xx HTTP status, a timeout, a network error, or a body that isn't the expected JSON: `Failed(Unavailable)`

  A failure on any page is the result of the whole fetch.
- **AC4.7** On success the only log line is `Withings returned {} measure groups ({} days with a weigh-in)`. Failures log only `Withings {call} failed: http=<code>`, `Withings {call} failed: status=<code>` or `Withings {call} request failed: <ExceptionClass>`, where call is `measures`, `token` or `refresh`. The captured logs for AC4.1–AC4.6 contain no token, weight, date, epoch timestamp or URL.

### R5: Token renewal and disconnect
- **AC5.1** Given the access token expires at 2026-12-09T10:04:00Z (less than 5 minutes after now), when `fetch` runs, then this happens first:
  1. One `POST https://wbsapi.withings.net/v2/oauth2` is sent with exactly `action=requesttoken`, `grant_type=refresh_token`, `client_id=invented-id`, `client_secret=invented-secret` and `refresh_token=invented-refresh-1`.
  2. Given it answers `invented-access-2`, `invented-refresh-2` and `expires_in` 10800, then the link row holds those values (expiry 13:00:00Z) before the getmeas is sent.
  3. The getmeas uses `Bearer invented-access-2`.

  Given an expiry of 10:06:00Z instead, no refresh call is made.
- **AC5.2** Given the refresh answers JSON `status` 100, 101, 102, 200, 401 or 503, then:
  - the link becomes `Disconnected`: `access_token`, `refresh_token` and `access_expires_at` are set to NULL, and row 1 is kept
  - the result is `Failed(KeyRejected)`, and no getmeas is sent
  - the only line logged is `Withings tokens rejected; disconnected`
- **AC5.3** Given getmeas answers JSON `status` 100, 101, 102, 200 or 401 with a token that wasn't refreshed during this fetch, then one refresh (AC5.1) and one retry of the same page follow. Given the retry is rejected again, or the token had already been refreshed during this fetch, then the link is disconnected as in AC5.2.
- **AC5.4** Given the refresh hits a limit (601, or HTTP 429), the result is `Failed(RateLimited(now + 15 min))`. Given a timeout, a network error, an HTTP error, any other non-zero `status`, or `status` 0 without both tokens, the result is `Failed(Unavailable)`. In both cases the link stays connected with the old tokens.
- **AC5.5** Given the link is `Disconnected`, when `fetch` runs, then the result is `Failed(KeyRejected)`. `withingsEngine` gets 0 requests and `garminEngine` gets 0 weight requests. The cached weigh-ins and `last_success_at` are unchanged (032 AC2.6).
- **AC5.6** The captured logs for AC5.1–AC5.5 contain no token and no `invented-secret`.

### R6: Source selection and refresh
- **AC6.1** Given Ricardo has Withings configured but no `withings_link` row, when the wellness refresh reaches the weight step, then the Garmin weight endpoint is called exactly as in 032, and `withingsEngine` gets 0 requests.
- **AC6.2** Given a connected `withings_link` row, when the weight step runs, then it calls only Withings, and the Garmin weight endpoint gets 0 requests. The ranges are 032's unchanged `WeightPolicy.fetchRange`:
  - Given `last_success_at` 2026-12-08T07:00:00Z, the range is 2026-12-02 to 2026-12-09 (AC4.1).
  - Given `last_success_at` null, the range is 2026-08-11 to 2026-12-09.

  The result is stored as in 032 AC2.4: the range is replaced, rows before today − 120 are pruned, and the success time is recorded.
- **AC6.3** Given a stored Withings weigh-in for 2026-12-05 of 82.9 kg, and a later refresh covering that date returns 82.7 kg for it (edited in Withings), then the stored value is 82.7. If the refresh returns nothing for 2026-12-05 (deleted in Withings), the row is gone.
- **AC6.4** A Withings failure behaves as a Garmin weight failure does in 032 AC2.6 and AC2.7:
  - `RateLimited` sets the wellness `retryAfter`.
  - `KeyRejected` and `Unavailable` keep the rows and the wellness status `OK`.
  - Resting HR, HRV, rings and the activity sync are unaffected.
- **AC6.5** Given Marina, her weight step uses Garmin exactly as in 032. Ricardo's connect, refresh or disconnect never reads or writes her file, and her `withings_link` table stays empty.
- **AC6.6** `WeightSync.refresh` and `WeightSync.switchSource` run under one `Mutex`. Given a refresh whose source fetch is suspended, when `switchSource` is called, then `clear()` runs only after that refresh's `replaceRange` and `saveLastSuccessAt`.

### R7: Persistence
- **AC7.1** Given a database file from before this feature, when `DatabaseFactory.connect` runs, then the `withings_link` table is created, and no existing table or row changes. Its columns:
  - `id INTEGER PRIMARY KEY`
  - `access_token TEXT NULL`
  - `refresh_token TEXT NULL`
  - `access_expires_at INTEGER NULL` (epoch seconds)
- **AC7.2** `ExposedWithingsLinkRepository` behaves like this:
  - With no row, `get()` is null.
  - After `save(tokens)`, `get()` is `Connected(tokens)`.
  - After `disconnect()`, `get()` is `Disconnected`, and all three token columns are NULL in the file.
  - A later `save` makes it `Connected` again.
- **AC7.3** `ExposedWeightRepository.clear()` deletes every `weight_days` row and the `weight_state` row in one transaction. Afterwards `lastSuccessAt()` is null and `findBetween` is empty.

### R8: `GET /api/weight`
- **AC8.1** `GET /api/weight?days=90` returns 200 with exactly the top-level keys `days`, `weeks` and `withings`. `days` and `weeks` are 032's contract, unchanged.
- **AC8.2** `withings` takes these values:
  - Ricardo with Withings configured: `"notConnected"` without a row, `"connected"` with tokens, `"disconnected"` after AC5.2.
  - Ricardo without Withings config: `null`.
  - `X-Person: marina`: always `null`.
- **AC8.3** Given `"disconnected"`, then `days` and `weeks` are still built from the cached weigh-ins.
- **AC8.4** The endpoint reads SQLite only: `withingsEngine` and `garminEngine` get 0 requests.
- **AC8.5** No `/api` response body contains a token, a token expiry or a Withings user ID. Tested on `/api/weight` with `invented-access-1` and `invented-refresh-1` stored.

### R9: Weight tab notice
- **AC9.1** Given a loaded response with `withings: "notConnected"`, then below the range picker one `.card` shows "Weigh-ins from Garmin Connect." and a link "Connect Withings". This applies in both the empty and the normal state. The link has `href="/api/withings/connect"`, with no `routerLink` and no `target`.
- **AC9.2** Given `"disconnected"`, then a `.card` with `role="alert"` shows "Withings disconnected. Showing saved weigh-ins." and the same link. The chart and the weekly list (or the empty card) still render below it.
- **AC9.3** Given `"connected"`, `null` or no `withings` key, there's no notice and no Connect link.
- **AC9.4** The loading and error states show no notice. A quiet reload after a sync (032 AC11.5) updates the notice from the new response, without the loading state.
- **AC9.5** Clicking the link is a full-page navigation to the backend. After Withings and the callback redirect to `/weight`, the page loads as usual: range 90, and `SyncStore.start()` is called. (Manual check on the Pi.)

### R10: Callback forwarding page (conditional)
Build this only if build step 1 shows Withings refuses `http://<pi>/api/withings/callback`. (Manual checks.)
- **AC10.1** Given the page is opened at `https://<public static host>/<path>?code=invented-code&state=invented-state`, then it calls `location.replace(PI_CALLBACK + location.search)` at once. `PI_CALLBACK` is a constant in the page holding the Pi's `/api/withings/callback` URL, and the query string passes through unchanged.
- **AC10.2** The page loads no other resource: no external script, style, font, image or analytics. Its only text is "Returning to the dashboard…".
- **AC10.3** With `WITHINGS_REDIRECT_URI` set to the page's public URL, the backend sends that value in both the authorize URL (AC2.1) and the token exchange (AC3.1). No backend change is needed.

## Traceability
| Success criterion (intent) | Covered by |
|---|---|
| S1 connect once, from the app, by approving on the Withings site | R1, R2, R3 (AC3.1), R9 (AC9.1, AC9.5), R10 |
| S2 tab shows Withings weigh-ins; 032 trend, band and weekly list work as before | R3 (AC3.1), R4, R6 (AC6.2), R8 (AC8.1) |
| S3 first sync brings about the last 120 days | R3 (AC3.1 step 4, AC3.2), R6 (AC6.2) |
| S4 new weigh-ins appear on later syncs, no manual entry or re-connect | R5 (AC5.1), R6 (AC6.2, AC6.3) |
| S5 while Withings is the source, no Garmin weigh-ins appear or mix in | R3 (AC3.1 step 2, AC3.5), R5 (AC5.5), R6 (AC6.2, AC6.6), R7 (AC7.3) |
| S6 Marina unchanged, still Garmin | R1 (AC1.1), R2 (AC2.3), R6 (AC6.5), R8 (AC8.2), R9 (AC9.3) |
| S7 expired or revoked: "Withings disconnected" notice with Connect link, cached weigh-ins visible | R5 (AC5.2–AC5.5), R8 (AC8.2, AC8.3), R9 (AC9.2) |
| Constraint: kg only, first weigh-in per day, 120-day retention | R4 (AC4.2, AC4.4), R6 (AC6.2) |
| Constraint: "Connect Withings" link, return to the Pi, token in my database | R2, R3, R7 |
| Constraint: client ID and secret in `.env`; secret and tokens backend-only, never in URLs or logs | R1 (AC1.4), R2 (AC2.4), R3 (AC3.6), R4 (AC4.7), R5 (AC5.6), R8 (AC8.5) |
| Constraint: weights never logged, invented fixtures | AC3.6, AC4.7, Privacy item 21 |
| Resolved Q1: disconnected notice, cached data stays | R5 (AC5.5), R9 (AC9.2) |
| Resolved Q2: connecting clears the cache and refills 120 days | R3 (AC3.1, AC3.4) |
| Resolved Q3: fallback is a public forwarding page | R10 |

## Design

### Data from Strava
None. This feature makes no Strava calls and uses no Strava scopes.

### Data from Withings (public API, OAuth 2)
- **Consent (browser):** `GET https://account.withings.com/oauth2_user/authorize2` with `response_type=code`, `client_id`, `scope=user.metrics`, `redirect_uri` and `state`, built with Ktor's `URLBuilder`. Withings sends the browser to `redirect_uri?code=…&state=…`, or `?error=…&state=…` when access is denied. The code is valid for 30 s and single-use.
- **Token and refresh:** `POST https://wbsapi.withings.net/v2/oauth2`, sent with `submitForm`:
  - Exchange: `action=requesttoken`, `grant_type=authorization_code`, `client_id`, `client_secret`, `code`, `redirect_uri` (the same configured value).
  - Refresh: `action=requesttoken`, `grant_type=refresh_token`, `client_id`, `client_secret`, `refresh_token`.
  - Fields used: `status`, `body.access_token`, `body.refresh_token` and `body.expires_in` (seconds, 10800 today). `userid`, `scope`, `csrf_token` and `token_type` aren't declared, so they're never decoded or stored.
  - Each refresh returns a new refresh token. It's saved before the new access token is used.
- **Measures:** `POST https://wbsapi.withings.net/measure` with `Authorization: Bearer <access_token>` and the form fields:
  - `action=getmeas`
  - `meastype=1` (weight)
  - `category=1` (real measures, not goals)
  - `startdate` = `oldest.atStartOfDay(zone)` in epoch seconds
  - `enddate` = `newest.plusDays(1).atStartOfDay(zone)` in epoch seconds − 1
  - `offset`, on follow-up pages only

  Fields used: `status`, `body.measuregrps[].date` (epoch s), `.attrib`, `.category`, `.measures[].type`, `.value`, `.unit`, `body.more` (`0`/`1` or boolean) and `body.offset`. Example (invented):
  ```json
  {
    "status": 0,
    "body": {
      "updatetime": 1796800000,
      "timezone": "Europe/Amsterdam",
      "measuregrps": [
        { "grpid": 1001, "attrib": 0, "date": 1796713800, "created": 1796713860, "modified": 1796713860, "category": 1,
          "deviceid": "invented-device", "measures": [ { "value": 82600, "type": 1, "unit": -3, "algo": 0, "fm": 3 } ] },
        { "grpid": 1000, "attrib": 0, "date": 1796709600, "created": 1796709660, "modified": 1796709660, "category": 1,
          "deviceid": "invented-device", "measures": [ { "value": 82300, "type": 1, "unit": -3, "algo": 0, "fm": 3 } ] }
      ],
      "more": 0,
      "offset": 0
    }
  }
  ```
- **Scopes:** `user.metrics` only. All calls are read-only.
- **Pagination:** the loop follows `more` and `offset`, with at most 10 pages (AC4.5). 121 days of daily weigh-ins fit in one page.
- **Sync and caching:**
  - Withings is called in only two places: the callback (one exchange and one refill), and the 032 weight step inside `WellnessSync.refreshIfDue()` (background job, at most every 15 min, only after a successful Garmin wellness fetch and the rings step).
  - The ranges are 032's `WeightPolicy.fetchRange`: today − 120 to today when there's no success yet, otherwise the last success − 6 days to today.
  - `GET /api/weight` never calls Withings.
  - Withings allows 120 requests a minute per app. A refresh makes 1–3 calls.
- **Errors:** Withings answers almost everything with HTTP 200 and a JSON `status`:

  | Answer | token / refresh call | measures call |
  |---|---|---|
  | `status` 0 | OK, if both tokens are present and `expires_in` > 0, else Unavailable | OK |
  | `status` 100, 101, 102, 200 or 401 (authentication failed) | Rejected: the connect fails, or a refresh disconnects | Token invalid: one refresh and one retry, then disconnect (AC5.3) |
  | `status` 503 (invalid params, for example a bad refresh token) | Rejected | Unavailable |
  | `status` 601, or HTTP 429 | RateLimited(now + 15 min) | RateLimited(now + 15 min) |
  | any other `status`, other non-2xx, timeout, I/O error, bad JSON | Unavailable | Unavailable |

  An expired access token is renewed before the call (AC5.1). A revoked or expired refresh token gives Rejected. The tokens are then deleted, the link is marked `Disconnected` and the tab shows the notice (S7).
- **HTTP client:** `withingsHttpClient(engine)` is configured like `garminHttpClient`: `ContentNegotiation` with `ignoreUnknownKeys`, 5 s connect and 15 s request timeouts, and **no `Logging` plugin**. It runs on its own Java engine, closed on `ApplicationStopped`. `module()` gets a `withingsEngine: HttpClientEngine? = null` test seam, as Garmin and Open-Meteo have.
- **Build step 1 (before code):** register the free Withings developer app with the callback `http://<pi-address>:<port>/api/withings/callback`.
  - If Withings accepts it, use that URL as `WITHINGS_REDIRECT_URI` and skip R10.
  - If Withings refuses it, build R10, register the page's public https URL instead, and set that URL as `WITHINGS_REDIRECT_URI`.
  - Write which case applied as a build note at the end of this spec, without the address.
- **Build step 2 (once the connect flow works on the Pi):** make one manual getmeas call for 121 days, and one refresh with a deliberately wrong refresh token. Print only key names, value types, `attrib` counts and the JSON `status`, never values. They confirm three things:
  - the measures shape and the type of `more`
  - that weight's `unit` is usually `-3`
  - that a bad refresh token answers a status in the Rejected set

  If anything differs, adapt only `withings/` and add a build note. The `/api/weight` contract doesn't change. Commit nothing from the real responses.

### Domain model and logic
- `domain/weight/WithingsLink.kt` (new, pure):
  - `data class WithingsTokens(val accessToken: String, val refreshToken: String, val accessExpiresAt: Instant)`. Its `toString()` is `WithingsTokens(<redacted>)`.
  - `sealed interface WithingsLink { data class Connected(val tokens: WithingsTokens); data object Disconnected }`
  - `enum class WithingsStatus { NOT_CONNECTED, CONNECTED, DISCONNECTED }`
- `domain/ports/WithingsLinkRepository.kt` (new):
  - `get(): WithingsLink?`, which is null when Withings was never connected
  - `save(tokens)`
  - `disconnect()`, which nulls the tokens and keeps the row
- `domain/ports/WeightRepository.kt` gains `clear()`.
- `WeightSync` (edited) gains a `Mutex`:
  - `refresh(today)` takes the lock, then runs today's body unchanged.
  - New `suspend fun switchSource(today: LocalDate, link: suspend () -> Unit)` runs under the same lock: `repo.clear()`, then `link()`, then the refresh body. The refresh part catches anything except `CancellationException` and logs only the class name (AC3.2). A failure in `clear()` or `link()` propagates, so the connect fails.
  - The ordering is safe whichever step fails. If `clear()` fails, nothing has changed. If `link()` fails after `clear()`, the cache is empty and Garmin is still the source, so the next refresh back-fills 120 days from Garmin.
- `WeightModels.kt`: `WeightHistory` gains `val withings: WithingsStatus? = null`.
- `WeightService(repo, clock, zone, links: WithingsLinkRepository? = null)`:
  - With `links` null (Marina, or no Withings config), `withings` is null.
  - Otherwise it maps `get()`: null gives `NOT_CONNECTED`, `Connected` gives `CONNECTED` and `Disconnected` gives `DISCONNECTED`.
  - Existing callers and tests keep compiling.
- **Units and time:**
  - kg = `value × 10^unit`, computed with `BigDecimal` (exact), only in `withings/`. There are no other units.
  - A weigh-in's day is `Instant.ofEpochSecond(date).atZone(zone).toLocalDate()`, using the server zone that 032 uses for `today`. Withings' own `timezone` fields are ignored.
  - The first weigh-in of a day is the smallest `date`.
  - DST is handled by `ZonedDateTime`.

### Backend adapter (`withings/`, new package, like `garmin/`)
- `WithingsDtos.kt`: these DTOs are `@Serializable` with `@SerialName` for snake_case, and every field is nullable:
  - `WithingsTokenResponse(status, body: WithingsTokenBody?)`
  - `WithingsTokenBody(accessToken, refreshToken, expiresIn)`
  - `WithingsMeasureResponse(status, body: WithingsMeasureBody?)`
  - `WithingsMeasureBody(measuregrps, more: JsonPrimitive?, offset: Int?)`
  - `WithingsMeasureGroup(date: Long?, attrib: Int?, category: Int?, measures)`
  - `WithingsMeasure(value: Long?, type: Int?, unit: Int?)`
- `WithingsClient.kt`:
  - `withingsHttpClient(engine)`.
  - `internal sealed interface WithingsCall<out T> { Ok(value); Rejected; RateLimited(until); Unavailable }`.
  - `class WithingsClient(http, settings: WithingsSettings, clock)` with:
    - `authorizeUrl(state): String`
    - `exchange(code): WithingsCall<WithingsTokens>`
    - `refresh(refreshToken): WithingsCall<WithingsTokens>`
    - `measures(accessToken, start: Long, end: Long, offset: Int?): WithingsCall<WithingsMeasureBody>`

    The client maps the error table above and writes the AC4.7 log lines.
- `WithingsWeightSource.kt`: `class WithingsWeightSource(client, links, untilLinked: WeightSource, clock, zone) : WeightSource`. `fetch` works from `links.get()`:
  - null: `untilLinked.fetch(...)`, which is the Garmin source (AC6.1)
  - `Disconnected`: `Failed(KeyRejected)`, with no call (AC5.5)
  - `Connected`: refresh if the token expires within 5 min (AC5.1), page through getmeas (AC4.5, AC5.3), then `firstWeighIns` (AC4.2–AC4.4)

  The constants `TOKEN_MARGIN = 5 min` and `MAX_PAGES = 10` live in this file.
- `WithingsConnector.kt`: `class WithingsConnector(client, links, weightSync, clock, zone)`.
  - `fun start(): String` makes a new state (32 bytes from `SecureRandom`, base64url without padding) and keeps it in an `AtomicReference<PendingState?>` with its creation time, replacing any earlier one. It returns the authorize URL.
  - `suspend fun finish(code: String?, state: String?, error: String?): Boolean` runs these steps:
    1. `getAndSet(null)` the pending state. It must exist, be under 10 min old and match (`MessageDigest.isEqual`).
    2. There must be no `error` and a `code`.
    3. `client.exchange(code)`.
    4. On `Ok`, `weightSync.switchSource(today) { links.save(tokens) }`.
    5. It logs the AC3.6 line.

### Persistence
- `persistence/Tables.kt` gets `WithingsLinkTable` (`withings_link`, AC7.1), which is added to `SchemaUtils.create` in `DatabaseFactory.connect`. The table is new, so no column migration is needed. Every person's file gets the table, and Marina's stays empty.
- `persistence/ExposedWithingsLinkRepository.kt` (new):
  - `get()` reads row 1.
  - `save` upserts row 1.
  - `disconnect` upserts row 1 with NULL tokens.

  Every call runs in `Database.query`.
- `ExposedWeightRepository.clear()` deletes all `weight_days` rows and `weight_state` rows in one `Database.query`.
- `PersonStores` gains `val withingsLink = ExposedWithingsLinkRepository(database)`.
- Retention:
  - Tokens are kept until Withings rejects them, then deleted. The row stays as the marker that Withings is the source.
  - Weigh-ins follow 032: pruned before today − 120.

### Config and wiring
- `config/WithingsSettings.kt` (new):
  - `data class WithingsSettings(clientId, clientSecret, redirectUri)`, with a redacted `toString`.
  - `parse(env): WithingsSettings?`, which applies AC1.2 and AC1.3.
- `AppConfig`:
  - gains `val withings: WithingsSettings? = null`
  - `fromEnvironment` also checks the Garmin-key rule
  - `toString` prints `withings=<set|unset>`
  - `ricardo` passes `withings` on
- `PersonSettings` gains `val withings: WithingsSettings? = null` as its last parameter. `marinaSettings` never sets it.
- `PersonStack.personStack`:
  - `withings = settings.withings?.takeIf { garmin != null }`, so a test config without a Garmin key simply gets no Withings.
  - When `garmin != null`, it builds one `WeightSync`. Its source is `WithingsWeightSource(client, stores.withingsLink, GarminWeightSource(garmin), clock, zone)` when `withings` is set, otherwise `GarminWeightSource(garmin)`. That instance goes to `backgroundSync(...)` (instead of being built there) and to `WithingsConnector`.
  - Routes: `withings?.let { withingsRoutes(WithingsConnector(...)) }` and `weightRoutes(WeightService(stores.weight, clock, zone, withings?.let { stores.withingsLink }))`.
- `Application.kt`:
  - `module(..., withingsEngine: HttpClientEngine? = null)`, passed on through `SharedDeps`.
  - `install(CallLogging) { format { call -> "${call.response.status()}: ${call.request.httpMethod.value} - ${call.request.path()}" } }`. That's path only: Ktor's default format appends the `Location` of a 302, which would log the state (AC2.4).
- `.env.example`: add `WITHINGS_CLIENT_ID=`, `WITHINGS_CLIENT_SECRET=` and `WITHINGS_REDIRECT_URI=` with no values, if they aren't already there (the file has an uncommitted change). Add a comment: Ricardo only, all three or none, needs `GARMIN_API_KEY`.

### Backend API
There's no login (021), and the app runs on the home network only. Both `withings` routes are top-level browser navigations with no `X-Person` header, so they resolve to Ricardo (019). They exist only in his stack when Withings is configured, and give 404 otherwise.

`GET /api/withings/connect`
- No query parameters.
- Response: `302 Found`, `Location: https://account.withings.com/oauth2_user/authorize2?…` (AC2.1), `Cache-Control: no-store`, with no body.

`GET /api/withings/callback?code=<string>&state=<string>[&error=<string>]`
- Response: always `302 Found`, `Location: /weight`, `Cache-Control: no-store`, with no body. Success or failure shows only in the next `GET /api/weight` (`withings`) and in the log line from AC3.6.

`GET /api/weight?days=<7|30|60|90>` (032, extended). Response 200, example `days=7` with values abridged:
```json
{
  "days": [
    { "date": "2026-12-03", "weightKg": 83.0, "trendKg": 82.87, "bandLowerKg": null, "bandUpperKg": null },
    "… one entry per date, unchanged from 032 …"
  ],
  "weeks": [
    { "weekStart": "2026-12-07", "weekEnd": "2026-12-13", "averageKg": 82.4, "changeKg": -0.5, "inProgress": true }
  ],
  "withings": "connected"
}
```
- `withings` is a string or null:
  - `"notConnected"`: Withings is offered but not connected yet. Weigh-ins come from Garmin.
  - `"connected"`: weigh-ins come from Withings.
  - `"disconnected"`: Withings rejected the tokens. The cached Withings weigh-ins are shown, and nothing new arrives until a reconnect.
  - `null`: Withings isn't offered for this person (Marina, or Ricardo without `WITHINGS_*`).
- Everything else, including the errors (400 `invalid_days`, 404 `person_not_configured`, 500 `internal_error`), is as in 032.

Files:
- `api/WithingsRoutes.kt` (new): `fun Route.withingsRoutes(connector: WithingsConnector)`. It reads the three query parameters, calls the connector and responds with the redirect. There's no other logic.
- `api/WeightDtos.kt`: `WeightResponse` gains `val withings: String?`.
- `api/WeightMappers.kt` maps `WithingsStatus` to `"notConnected"`, `"connected"` or `"disconnected"`, and null to null. Kotlin serialization must encode the null explicitly (`encodeDefaults` doesn't apply: the field has no default).

### Frontend (Angular)
- **Route / page:** no new route. The existing `/weight` (`WeightShell` → `WeightPage`) gets the notice.
- **`core/api/weight.models.ts`:**
  ```ts
  /** Ricardo's weight source (feature 033); null when Withings isn't offered for this person. */
  export type WithingsStatus = 'notConnected' | 'connected' | 'disconnected';
  export interface WeightResponse {
    days: WeightDay[];
    weeks: WeightWeek[];
    withings: WithingsStatus | null;
  }
  ```
  `isWeightResponse` stays as it is (the light check). A missing or unknown `withings` value shows no notice.
- **`features/weight/weight-page.ts`:** the `view` computed gains `withings: state.data.withings ?? null`.
- **`features/weight/weight-page.html`:** inside `@case ('loaded')`, before the empty/normal `@if`:
  - `notConnected`: a `.card` with "Weigh-ins from Garmin Connect." and `<a href="/api/withings/connect">Connect Withings</a>`.
  - `disconnected`: a `.card` with `role="alert"`, "Withings disconnected. Showing saved weigh-ins." and the same link.

  The `href` is a plain one, not `routerLink`, so the browser leaves the SPA and the backend redirects to Withings. In dev, `ng serve` proxies `/api` as before. Fixed text only.
- **`features/weight/weight-page.scss`:** spacing for the notice card only (`margin-bottom`), using existing tokens.
- **States:**
  - Loading: unchanged, with no notice.
  - Error: unchanged ("Couldn't load weight." + Retry), with no notice, because the status is unknown.
  - Empty: the notice if there is one, then "No weigh-ins in the last N days."
  - Normal: the notice if there is one, then the chart card and the weekly list.
  - A quiet reload replaces the notice in place.
- **Chart:** unchanged (032 R9).

### Files expected to change
**Backend (new)**
- `backend/src/main/kotlin/app/stravadashboard/config/WithingsSettings.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/weight/WithingsLink.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/ports/WithingsLinkRepository.kt`
- `backend/src/main/kotlin/app/stravadashboard/withings/WithingsDtos.kt`, `WithingsClient.kt`, `WithingsWeightSource.kt`, `WithingsConnector.kt`
- `backend/src/main/kotlin/app/stravadashboard/persistence/ExposedWithingsLinkRepository.kt`
- `backend/src/main/kotlin/app/stravadashboard/api/WithingsRoutes.kt`
- Tests:
  - `backend/src/test/kotlin/app/stravadashboard/withings/WithingsWeightSourceTest.kt`
  - `backend/src/test/kotlin/app/stravadashboard/withings/WithingsConnectorTest.kt`
  - `backend/src/test/kotlin/app/stravadashboard/api/WithingsRoutesTest.kt`
  - `backend/src/test/kotlin/app/stravadashboard/persistence/ExposedWithingsLinkRepositoryTest.kt`
  - `backend/src/test/kotlin/app/stravadashboard/testsupport/WithingsFake.kt` (a `MockEngine` with canned token and measure answers that records the forms)
- Fixtures (invented): `backend/src/test/resources/withings/token.json`, `measure-getmeas.json`

**Backend (edited)**
- `backend/src/main/kotlin/app/stravadashboard/Application.kt` (`withingsEngine` seam, `CallLogging` format)
- `backend/src/main/kotlin/app/stravadashboard/PersonStack.kt` (`PersonStores.withingsLink`, one `WeightSync` built in `personStack`, `SharedDeps.withingsEngine`, Withings wiring, `WeightService` param)
- `backend/src/main/kotlin/app/stravadashboard/config/AppConfig.kt`, `PersonSettings.kt`
- `backend/src/main/kotlin/app/stravadashboard/domain/ports/WeightRepository.kt` (+ `clear`)
- `backend/src/main/kotlin/app/stravadashboard/domain/weight/WeightSync.kt` (+ `Mutex`, `switchSource`), `WeightModels.kt` (+ `withings`), `WeightService.kt` (+ `links`)
- `backend/src/main/kotlin/app/stravadashboard/persistence/Tables.kt`, `DatabaseFactory.kt`, `ExposedWeightRepository.kt` (+ `clear`)
- `backend/src/main/kotlin/app/stravadashboard/api/WeightDtos.kt`, `WeightMappers.kt`
- Tests:
  - `backend/src/test/kotlin/app/stravadashboard/AppConfigTest.kt`
  - `api/WeightRoutesTest.kt` (the key set is now `days`, `weeks`, `withings`)
  - `api/PersonIsolationTest.kt` (Marina's `withings` is null)
  - `domain/weight/WeightSyncTest.kt`
  - `persistence/ExposedWeightRepositoryTest.kt`
  - any fake implementing `WeightRepository` (+ `clear`)
- `.env.example` (+ 3 keys, no values)

**Frontend (edited)**
- `frontend/src/app/core/api/weight.models.ts`
- `frontend/src/app/features/weight/weight-page.ts`, `weight-page.html`, `weight-page.scss`, `weight-page.spec.ts`
- `frontend/src/app/testing/weight-fixtures.ts` (`WEIGHT_BODY.withings = null`)

**Only if R10 is needed**
- `tools/withings-callback/index.html`. It's committed with the placeholder `PI_CALLBACK = 'http://PI_ADDRESS:8080/api/withings/callback'`. The published copy carries the real address and isn't committed.

## Edge cases
| Case | Expected behaviour |
|---|---|
| No weigh-ins in Withings for the last 120 days | The connect succeeds and the cache is empty. 200 with all-null days, and the tab shows the empty state with no notice (`connected`) |
| No activities in range / manual activities without GPS / activities without HR | Not relevant: no activity data is read or changed |
| Several weigh-ins on one day | The smallest `date` with a valid weight counts (AC4.2), also across pages |
| Weigh-in entered by hand in the Withings app (`attrib` 2) | Kept, like a scale weigh-in |
| Ambiguous weigh-in (`attrib` 1: a guest, or not yet assigned) or sign-up estimate (`attrib` 4) | Skipped (AC4.4). Once assigned to Ricardo in the Withings app, its `attrib` changes, so the next refresh covering that day stores it |
| Weight value 0, negative, or missing `value`/`unit` | Skipped, never stored as 0 |
| Weigh-in edited or deleted in Withings within the last 7 days | Picked up by the next refresh (AC6.3). Older edits aren't, as in 032 |
| Time zones, DST, weigh-in near midnight | The day is the server zone's local date of `date` (AC4.3), and DST is handled by `ZonedDateTime`. When travelling, a weigh-in near midnight can land on the Pi's neighbouring day (see Risks) |
| Unit conversion | `value × 10^unit` gives kg, exactly, only in `WithingsWeightSource`. No lb, no metres or pace |
| Access token expired (more than 3 h since the last refresh) | Renewed before the call (AC5.1) |
| Refresh token revoked in the Withings account, or expired | Rejected: the tokens are deleted, `disconnected`, the notice shows and the cache stays (AC5.2, AC9.2) |
| Withings down, 5xx or timeout | `Unavailable`: the cache and the link are kept, and the next refresh tries again |
| Withings 601 / 429 | `RateLimited(+15 min)`, which delays the next wellness refresh (032 rule) |
| Garmin wellness fetch fails (key rejected, 429, down) | The weight step doesn't run, so no Withings refresh until Garmin works again (032 coupling, see Risks) |
| User denies access on the Withings page | The callback has `error=access_denied`, nothing changes, and the redirect goes to `/weight` with the link still shown |
| Code older than 30 s, or the Pi restarted between connect and callback | The exchange is rejected or the state is unknown, so nothing changes and the user clicks Connect again |
| Connect opened in two tabs | Only the latest state is valid. The other tab's callback changes nothing |
| Callback replayed (browser back or reload) | The state is already used, so nothing changes, including when already connected |
| A Garmin weight refresh runs while the callback arrives | The switch waits for it under the `WeightSync` lock, then clears and refills from Withings. No Garmin weigh-in is left (AC3.5) |
| Refill in the callback fails | Connected, with an empty cache, until the next wellness refresh back-fills 120 days (AC3.2) |
| Saving rotated tokens fails after a successful refresh | The fetch throws, and the exception is contained by `WellnessSync` (032 AC2.7). If Withings has already invalidated the old refresh token, the next refresh is rejected, so `disconnected` and a reconnect is needed |
| `WITHINGS_*` partly set, bad URI, or no Garmin key | Startup fails with a fixed message (AC1.3) |
| Marina selected | `withings: null`, no notice, Garmin as in 032. The connect and callback URLs never resolve to her (no `X-Person` on navigations, and 404 with `X-Person: marina`) |
| Another device on the home network opens `/api/withings/connect` | It can link its own Withings account to Ricardo's tab. That's the existing no-auth, home-network-only risk (Privacy item 11) |

## Privacy
- **Data fields and sensitivity:**
  - Daily body weight in kg and its local date: health data, as in 032.
  - OAuth credentials: the Withings client secret (env only), and the access and refresh tokens (DB only).
  - Not stored: Withings `userid`, `scope`, `csrf_token`, `deviceid`, measure times, time zones and body-composition types. GPS and HR aren't involved.
- **Storage and retention:**
  - The tokens are in `withings_link` row 1 of Ricardo's SQLite file only. They're deleted when Withings rejects them, and the empty row stays as the source marker.
  - Weigh-ins: `weight_days` and `weight_state` (032), pruned at 120 days, and cleared on every connect.
  - The OAuth `state` is kept in memory only, for up to 10 min, and used once.
  - The browser gets only the `withings` status string.
  - The tokens aren't encrypted at rest. A copied DB file gives at most 3 h of read access, because using the refresh token also needs the client secret, which is only in `.env`.
- **Scopes:** Withings `user.metrics` only. No Strava scopes. Garmin's use is unchanged.
- **Applicable privacy-check items:**
  - 1 ✅ No secrets in the diff. `.env.example` lists the keys without values. The fixtures use `invented-*` tokens and invented weights. Nothing from the real responses of build step 2 is committed.
  - 2 ✅ The tokens and the client secret stay in the backend (DB and env). They're never in API responses, cookies, browser storage, HTML or logs. The only credential in a URL is the one-time `code` on the callback, which OAuth requires: it lives 30 s, is useless without the secret, and is never logged (AC3.6).
  - 3 ✅ The access token is renewed before it expires (AC5.1). Rejected tokens are deleted (AC5.2).
  - 4 ✅ `state`: 32 random bytes, single-use, valid for 10 min, compared in constant time (AC2.1, AC3.3).
  - 5 ✅ Minimal scope: `user.metrics`.
  - 6 ✅ Only the tokens with their expiry, and the date with the first weigh-in in kg, are stored. Undeclared DTO fields are never decoded (AC4.4).
  - 7 n/a: no GPS.
  - 8 ✅ The log lines are fixed texts with counts, statuses and class names (AC2.4, AC3.6, AC4.7, AC5.6). `CallLogging` is path-only, so neither the query string nor the `Location` header is logged. No `console` output.
  - 9 ✅ The Withings client has no `Logging` plugin.
  - 10 ✅ The callback always answers with a bare 302. Withings bodies and errors are never passed through.
  - 11 ⚠ Existing: there's no auth since 021, and the app is home-network only. Anyone on the LAN could start a connect (see Edge cases).
  - 12 n/a: no cookie change.
  - 13 ✅ The notice is fixed text with a static `href`. No `[innerHTML]`.
  - 14 ⚠ By OAuth design, the callback is a state-changing GET. It's protected by `state` (item 4), and the connect GET only creates the in-memory state. No other state-changing route is added.
  - 15 ✅ `/api/weight` adds one status string. Same origin, no CORS.
  - 16 ⚠ Withings is a new third party, and it's the user's own data source. No analytics or CDN. With R10, the public static host sees the one-time code in its access logs (30 s, useless without the secret), and the page loads nothing else (AC10.2).
  - 17 n/a: no Strava data. Withings data is shown only to its owner.
  - 18 ⚠ There's no in-app disconnect or delete (not in the intent). Revoking the app in the Withings account deletes the tokens on the next refresh. Weigh-ins are pruned at 120 days, or the DB file can be deleted.
  - 19 n/a: no Withings notification webhook.
  - 20 ✅ DB backups now also hold the Withings tokens, and they're already treated as personal data. See the note on encryption above.
  - 21 ✅ All fixtures are invented, and so is the example IP (`192.0.2.10`).

## Test plan
| AC | Test type | Test name |
|---|---|---|
| AC1.1, AC1.2 | backend unit (`AppConfigTest`) | `033 R1 - withings settings for ricardo only`, `033 R1 - no withings keys means off` |
| AC1.3 | backend unit | `033 R1 - partial, bad uri or no garmin key fails fast without values` |
| AC1.4 | backend unit | `033 R1 - toString hides withings values` |
| AC2.1, AC2.2 | backend route (`WithingsRoutesTest`) | `R2 - connect redirects to withings consent with a fresh state` |
| AC2.3 | backend route | `R2 - withings routes 404 when not configured or for marina` |
| AC2.4 | backend route (log capture) | `R2 - connect logs no state or consent url` |
| AC3.1 | backend route | `R3 - callback exchanges code, switches source and refills 120 days` |
| AC3.2 | backend unit (`WithingsConnectorTest`) | `R3 - failed refill keeps the link and leaves the back-fill to the next refresh` |
| AC3.3 | backend unit + route | `R3 - bad, old, reused state or denied access changes nothing`, `R3 - rejected or failed exchange changes nothing` |
| AC3.4 | backend unit | `R3 - reconnect clears and refills again` |
| AC3.5, AC6.6 | backend unit (`WeightSyncTest`) | `R6 - switch waits for a refresh in flight` |
| AC3.6 | backend route (log capture) | `R3 - callback logs one result line and no code, state, token or weight` |
| AC4.1 | backend client (`WithingsWeightSourceTest`, MockEngine) | `R4 - getmeas form and bearer token` |
| AC4.2, AC4.3 | backend client | `R4 - first weigh-in per local day in kg`, `R4 - day uses the server zone` |
| AC4.4 | backend client | `R4 - skips ambiguous, sign-up, non-weight and invalid measures` |
| AC4.5 | backend client | `R4 - follows pages and stops on runaway paging` |
| AC4.6 | backend client | `R4 - 601 and 429 rate limited, other failures unavailable` |
| AC4.7 | backend client (log capture) | `R4 - logs counts only` |
| AC5.1 | backend client | `R5 - refreshes before expiry and saves rotated tokens first` |
| AC5.2 | backend client | `R5 - rejected refresh disconnects and deletes tokens` |
| AC5.3 | backend client | `R5 - invalid token gets one refresh and one retry` |
| AC5.4 | backend client | `R5 - transient refresh failure keeps the connection` |
| AC5.5 | backend client | `R5 - disconnected makes no call and never falls back to garmin` |
| AC5.6 | backend client (log capture) | `R5 - logs no tokens or secret` |
| AC6.1, AC6.2 | backend client (`FakeWeightSource` as `untilLinked`) | `R6 - garmin until linked, withings after` |
| AC6.3, AC6.4 | backend unit (`WeightSyncTest`, `WellnessSyncWeightTest` unchanged) | `R6 - withings edits and deletes replace the range` |
| AC6.5 | backend route (`PersonIsolationTest`) | `R6 - marina weight stays on garmin` |
| AC7.1 | backend persistence | `R7 - withings_link created on an existing file without changing others` |
| AC7.2 | backend persistence (`ExposedWithingsLinkRepositoryTest`) | `R7 - save, disconnect nulls tokens, save again` |
| AC7.3 | backend persistence (`ExposedWeightRepositoryTest`) | `R7 - clear deletes weigh-ins and last success` |
| AC8.1, AC8.2 | backend route (`WeightRoutesTest`) | `R6 - weight response shape` (updated key set), `R8 - withings status per link state` |
| AC8.2 (Marina) | backend route (`PersonIsolationTest`) | `R8 - marina gets null withings` |
| AC8.3 | backend route | `R8 - disconnected still serves cached weigh-ins` |
| AC8.4, AC8.5 | backend route | `R8 - weight reads sqlite only and never returns tokens` |
| AC9.1 | frontend component (`weight-page.spec.ts`) | `033 R9 - not connected shows Connect Withings link` |
| AC9.2 | frontend component | `033 R9 - disconnected shows alert with link and keeps chart` |
| AC9.3 | frontend component | `033 R9 - connected or null shows no notice` |
| AC9.4 | frontend component | `033 R9 - no notice while loading or on error`, `033 R9 - quiet reload updates the notice` |
| AC9.5 | manual on the Pi | Connect → approve → back on `/weight` with Withings data |
| AC10.1–AC10.3 | manual (only if R10 is built) | Forwarding page passes code and state to the Pi, loads nothing else |

## Out of scope
- Merging Withings and Garmin weigh-ins, or any tie-break between them.
- Withings for Marina, or a general multi-provider setup.
- Body fat, BMI or any other body-composition metric. Units other than kg.
- Manual weight entry in the dashboard.
- Importing more than 120 days of history.
- Any other Withings data (sleep, activity, blood pressure).
- A "Disconnect Withings" button or in-app data deletion.
- An on-screen message for a failed connect: the tab simply still shows the link.
- Showing the data source on the chart when connected.
- Withings push notifications (webhooks).

## Suggested follow-ups
- An in-app "Disconnect Withings" action that revokes, deletes the tokens and clears the cache (privacy item 18).
- A short "Couldn't connect Withings" line after a failed callback (for example via `/weight?withings=failed`).
- Running the weight step even when the Garmin wellness fetch fails, so a Garmin outage doesn't stall Withings.
- A "Source: Withings" footnote on the chart.
- Using each measure's own Withings `timezone` for day bucketing while travelling.

## Risks & decisions to confirm
- **Pi address as callback is unverified (risk):** Withings may refuse a plain-http home-network callback URL. Build step 1 checks it when registering the app. If it's refused, R10 is built (the resolved fallback). Chrome's newer local-network protections could someday block a public page from navigating to a private address. Top-level navigations are allowed today, but if it breaks, the fallback needs another look.
- **Withings status codes and `more` type are assumptions (risk):** the Rejected set {100, 101, 102, 200, 401, 503}, 601 for rate limits, and `more` as `0/1` or boolean are taken from the Withings docs and community reports. Build step 2 checks them. A wrong Rejected set either disconnects too eagerly (you reconnect) or keeps retrying a dead token every 15 min, with no notice.
- **Weight step stays coupled to the Garmin wellness refresh (decision):** Withings is fetched only after a successful Garmin resting HR/HRV fetch and the rings step, exactly where 032 fetched Garmin weight. This is the smallest change, but a Garmin outage or a rejected Garmin key also stops new Withings weigh-ins. That's also why Withings requires `GARMIN_API_KEY` (AC1.3).
- **Connect refills inline (decision):** the callback runs the 120-day Withings fetch before redirecting, so the tab is full on return (about 1–2 s extra). If that fetch fails, the next background refresh does it.
- **Reconnect also clears and refills (decision):** one code path for first connect and reconnect. The cache briefly empties and refills from Withings.
- **Source switch is permanent (decision):** once connected, Ricardo's tab never goes back to Garmin, even when disconnected (S5). Going back means deleting the `withings_link` row by hand (and the weigh-ins with it, for a clean refill).
- **Skipped measures (confirmed):** ambiguous (`attrib` 1) and sign-up (`attrib` 4) weigh-ins are skipped, because they may be a guest on the scale. Weigh-ins typed into the Withings app (`attrib` 2) are kept.
- **Day bucketing in the Pi's zone (decision):** this matches 032's `today`. Withings' per-measure time zone is ignored, so a weigh-in near midnight while abroad can land on the neighbouring day.
- **Tokens unencrypted in SQLite (decision):** the refresh token can't be used without the client secret from `.env`, and the access token lives 3 h. Encrypting would add a key to manage for little gain.
- **Failed connect is silent on screen (confirmed):** you return to `/weight` with the "Connect Withings" link still there. The reason is only in the log line.
- **032 contract change:** `/api/weight` gains a top-level `withings` key. 032's `R6 - weight response shape` test is updated, and the frontend interface gains the field. Older cached frontends ignore it.
- **Dev testing:** the consent flow only returns to the registered callback (the Pi, or the R10 page), so connecting end to end is tested on the Pi. Everything else is covered by MockEngine tests.

## Build notes
- **Build step 1 (2026-12-14):** the Withings developer app was registered with the Pi's plain-http home-network callback (`http://<pi-address>:8080/api/withings/callback`), and `WITHINGS_REDIRECT_URI` on the Pi is set to it. R10, the forwarding page, is not built.
- **Build step 2:** still to do once 033 runs on the Pi.
