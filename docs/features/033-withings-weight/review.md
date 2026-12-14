# Review: 033-withings-weight
**Base:** main → **Head:** 10dd393 (the changes are uncommitted in the working tree on `feat/withings-weight`)
**Verdict:** APPROVE

## Checks
- Backend: ktlint pass · detekt pass (0 issues) · tests 919 passed, 0 failed. Gradle reported every task up to date, so these results come from the 11:28 run on the current sources. All four new Withings test classes are in the results.
- Frontend: lint pass · tests 673 passed, 0 failed · build pass. The build shows one budget warning, in `build-calendar.scss`, which this change doesn't touch.

## Spec coverage
| Req | Implemented | Tested | Notes |
|---|---|---|---|
| R1 | ✅ | ✅ | `AppConfigTest` covers AC1.1–AC1.4. I could not check `.env.example`: a deny rule blocks reading it. `git diff main --stat` shows 0 insertions and 5 deletions in that file, so this change adds no `WITHINGS_*` keys. Please confirm by hand that main already lists the three keys and that the 5 deleted lines were meant to go. |
| R2 | ✅ | ✅ | `WithingsRoutesTest` and `WithingsConnectorTest`. `PersonIsolationTest` covers Marina's 404. |
| R3 | ✅ | ✅ | AC3.1–AC3.6 are covered. AC3.5 is tested at the `WeightSync` level. See the Nit on a 500 response. |
| R4 | ✅ | ✅ | No separate timeout test. A timeout takes the same `IOException` branch, which is tested (`WithingsClient.kt:148`). |
| R5 | ✅ | ✅ | AC5.1–AC5.6 are covered, including exactly one refresh per fetch and that rotated tokens are saved before the next getmeas. |
| R6 | ✅ | ✅ | AC6.3 is covered by the existing 032 test `R2 - edited and deleted weigh-ins are replaced`, which doesn't depend on the source. AC6.6 is covered by `033 R6 - switch waits for a refresh in flight`. |
| R7 | ✅ | ✅ | The column types differ from the spec's text (Nit). |
| R8 | ✅ | ✅ | The `withings` key is always encoded, including null (`WeightRoutesTest`). The TypeScript interface matches the Kotlin DTO. |
| R9 | ✅ | ✅ | AC9.1–AC9.4 are covered in `weight-page.spec.ts`. AC9.5 is a manual check on the Pi and can't be verified here. |
| R10 | n/a | n/a | This is only built if Withings refuses the Pi's callback URL. Build step 1's result is not recorded (Minor). |

## Findings
### [Minor] Build notes required by the spec are missing, so R10's decision and the Withings status assumptions are unconfirmed
- **Where:** `docs/features/033-withings-weight/specs.md:256` and `:262`; `backend/src/main/kotlin/app/stravadashboard/withings/WithingsClient.kt:212-216`
- **Problem:** The spec says to write a build note recording whether Withings accepted the Pi's callback URL (step 1), and whether a real getmeas call and a deliberately bad refresh matched the assumed shape and status codes (step 2). `specs.md` has no build note. The client still carries `// shortcut: ... not a real call; build step 2 checks them` on the `MEASURE_REJECTED` and `TOKEN_REJECTED` sets.
- **Failure scenario:** Suppose Withings answers a revoked refresh token with a status outside {100, 101, 102, 200, 401, 503}. `WithingsClient.answer` maps it to `Unavailable`, not `Rejected` (lines 180-187). The link stays "connected", the dead token is retried on every wellness refresh, and the "Withings disconnected" notice never appears (S7). Separately, nobody knows yet whether R10 is needed.
- **Suggested fix:** Run build steps 1 and 2 on the Pi, append the build notes to `specs.md` (without the address), and adjust the status sets in `withings/` if they differ.

### [Nit] The callback answers 500 JSON instead of `302 /weight` when `clear()` or saving the tokens fails
- **Where:** `backend/src/main/kotlin/app/stravadashboard/domain/weight/WeightSync.kt:43-44`, `backend/src/main/kotlin/app/stravadashboard/withings/WithingsConnector.kt:74`, `backend/src/main/kotlin/app/stravadashboard/api/WithingsRoutes.kt:20-21`
- **Problem:** The spec's API section says the callback always answers `302 /weight` (specs.md:363). An exception from `repo.clear()` or `links.save()` instead goes through `StatusPages`, and the AC3.6 result line is never logged. The spec's design text (specs.md:276) does allow these exceptions to propagate.
- **Failure scenario:** The SQLite file is locked or the disk is full during the callback. The browser stays on `/api/withings/callback` showing `{"error":"internal_error",...}`, and there's no `Withings connect finished` line.
- **Suggested fix:** Either accept this and change the spec's "always 302", or catch the error in `finish`, log `result=UNAVAILABLE` with the class name, and let the route redirect.

### [Nit] Redundant catch for `UnresolvedAddressException`
- **Where:** `backend/src/main/kotlin/app/stravadashboard/withings/WithingsClient.kt:150`
- **Problem:** `java.nio.channels.UnresolvedAddressException` extends `IllegalArgumentException`, which line 152 already catches with the same handling.
- **Failure scenario:** None. It's just an extra branch to read.
- **Suggested fix:** Remove the clause at line 150 and its import.

### [Nit] The `withings_link` column types differ from AC7.1's text
- **Where:** `backend/src/main/kotlin/app/stravadashboard/persistence/Tables.kt:139,142`; `backend/src/test/kotlin/app/stravadashboard/persistence/ExposedWithingsLinkRepositoryTest.kt:38-41`
- **Problem:** The spec lists `id INTEGER PRIMARY KEY` and `access_expires_at INTEGER`. Exposed creates `INT` and `BIGINT`, and the test locks those types in.
- **Failure scenario:** None in practice: SQLite gives both the same integer affinity. The test just contradicts the spec.
- **Suggested fix:** Change the spec text to match, or leave it as is.

## Privacy checklist
1. ✅ No secrets in code, tests or fixtures: everything is `invented-*` and the IP is the documentation address `192.0.2.10`. `.env.example` is not verified (see R1).
2. ✅ The tokens stay in `withings_link`. The browser only gets the status string (`WeightDtos.kt`, `WeightMappers.kt`), and AC8.5's test checks that no token or expiry appears.
3. ✅ The access token is renewed 5 minutes before it expires, and rotated tokens are saved first (`WithingsWeightSource.kt:104-125`). Rejected tokens are set to NULL (`ExposedWithingsLinkRepository.kt:31`).
4. ✅ `state` is 32 bytes from `SecureRandom`, single-use (`getAndSet(null)`), valid for under 10 minutes, and compared with `MessageDigest.isEqual` (`WithingsConnector.kt:37-69`).
5. ✅ Only the `user.metrics` scope is requested.
6. ✅ The DTOs decode only the fields used, and only the tokens with their expiry and the daily kg are stored.
7. n/a: no GPS.
8. ✅ `CallLogging` logs the path only (`Application.kt:119-121`). The client logs only the call name with the HTTP or JSON status, or the exception class. The connector and `switchSource` log fixed text. Log-capture tests check that no code, state, token, secret, weight, date, epoch or URL appears.
9. ✅ `withingsHttpClient` has no `Logging` plugin.
10. ✅ The callback answers a bare redirect. `StatusPages` logs the path only and returns `ErrorResponse.INTERNAL`.
11. n/a: unchanged. There's no auth since 021, and the app is home-network only (accepted in the spec).
12. n/a: no cookie changes.
13. ✅ The notice is fixed text with a static `href`. No `[innerHTML]`.
14. ✅ The callback is a state-changing GET by OAuth design and is protected by `state`. No other state-changing route is added.
15. ✅ `/api/weight` gains one status string. Same origin.
16. ✅ Withings is the user's own data source. No CDN or analytics.
17. n/a: no Strava data.
18. n/a: in-app disconnect is out of scope per the spec. A revocation in Withings deletes the tokens on the next refresh (`WithingsWeightSource.kt:63-66`).
19. n/a: no webhook.
20. ✅ DB backups now also hold the tokens. The spec covers this.
21. ✅ All fixtures are invented.

## Summary
The implementation follows the spec closely. The source switch under one `Mutex`, single-use renewal with one retry, the pagination guards, the null-safe decoding and the log redaction all match the code, and each acceptance criterion has a meaningful test. All backend and frontend checks pass. The main open item is the Minor one: the Pi build notes (steps 1 and 2) aren't done, so the assumed Withings rejection statuses and R10's need are still unconfirmed.

Not checked: I couldn't read `.env.example` because of the deny rule, and AC9.5 (the end-to-end connect on the Pi) can only be done by hand.

---

## Follow-up (step 6)
No Blocker or Major findings, so the reviewer was not re-run.

- **[Minor] Build notes:** partly fixed. Build step 1 is recorded under "Build notes" at the end of `specs.md`: the Withings app was registered with the Pi's plain-http callback, so R10 is not built. Build step 2 (one real getmeas call and one deliberately bad refresh) needs 033 running on the Pi, which still runs `main`. It stays open, and so does the `shortcut:` comment on the status sets, until that check is done after deploying.
- **[Nit] 500 when `clear()` or saving the tokens fails:** not fixed, by choice. The spec's design (`switchSource`: "A failure in `clear()` or `link()` propagates, so the connect fails") deliberately sends storage failures to `StatusPages`. That handler logs the path only and answers the standard error body. Catching every exception in `finish` just to redirect would hide a broken disk behind the "Connect Withings" link. A locked or full SQLite file on the Pi is rare, and you just click Connect again.
- **[Nit] Redundant `UnresolvedAddressException` catch:** fixed. Removed the clause and its import from `WithingsClient.kt`.
- **[Nit] Column types:** not changed. `integer()`/`long()` are how every other table in `Tables.kt` declares its ids and epoch seconds, and SQLite gives `INT` and `BIGINT` the same integer affinity as `INTEGER`. The spec's wording is the loose part, not the table.
- **`.env.example` (R1 note):** this session is blocked from that file by a deny rule, so the three `WITHINGS_*` keys (no values) must be added by hand. The 5 deleted lines are an uncommitted edit that was there before this feature started, and they are not part of 033.
