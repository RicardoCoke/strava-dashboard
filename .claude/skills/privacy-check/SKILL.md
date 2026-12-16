---
name: privacy-check
description: Privacy and security checklist for this running dashboard (Ktor backend + Angular frontend): API keys and tokens, secrets, GPS and heart-rate data, logging, browser storage, XSS/CSRF, retention, third parties and GDPR basics. Use when specifying a feature that touches personal or health data, and when reviewing code.
---

# Privacy & security check

This app processes personal data of two people, from Garmin, Withings and (older runs) Strava. Some of it is sensitive:
- **Location** — GPS tracks, start/end coordinates and polylines can reveal home, work and routines.
- **Health data** — heart rate, HRV, sleep, weight, sick days. Heart rate counts as health data, a special category under GDPR (Art. 9).
- **Credentials** — a Garmin API key or a Withings token gives access to that person's account data.

Even for a dashboard that two people use at home, treat this data as if someone else will run the app.

## Checklist
Mark each item ✅ / ❌ / n/a in specs and reviews.

### Secrets & credentials
1. No API keys, client secret, tokens or `.env` committed (check the diff, test fixtures and config files).
2. Garmin API keys (environment variables) and Withings tokens (database) stay in the backend. They never reach the browser: not in API responses, cookies, localStorage, sessionStorage, URLs or HTML.
3. Expired access tokens are renewed. A rejected key or a revoked Withings link is shown, not retried in a loop; revoked tokens are deleted.
4. Withings OAuth: `state` is generated, stored and verified on callback (CSRF protection).

### Scopes & minimisation
5. Only the data the feature needs is requested: the fewest Garmin calls, and the smallest Withings scope (today `user.metrics`).
6. Only fields the feature uses are stored. Don't persist full raw API responses "just in case".
7. GPS positions in Garmin's activity files are not read or stored unless a requirement needs them. If shown on a map, consider trimming start/end points.

### Logging & errors
8. Backend logs and browser `console` output never contain API keys, tokens, `Authorization` headers, OAuth codes, raw GPS coordinates or HR series. Log call names, statuses and counts instead.
9. The Ktor client `Logging` plugin is not installed.
10. Error responses and pages don't expose stack traces, SQL or raw Garmin or Withings responses.

### Web security
11. There is no login, so the app is only reachable on the home network, never from the internet. It refuses host names that aren't local (`refuseForeignHosts`), so a website can't reach it through the browser.
12. Every `/api` route answers only for the person in the `X-Person` header; one person's data never shows up as the other's.
13. No XSS: Angular templates use normal interpolation for activity names, descriptions and plan text (people write those). No `[innerHTML]`, `bypassSecurityTrust*`, or ECharts `formatter` functions that build HTML from that text without escaping.
14. State-changing endpoints are POST/PUT/DELETE and CSRF-protected (Angular XSRF cookie → `X-XSRF-TOKEN` header, verified by Ktor).
15. API responses contain only the fields the UI needs (no raw Garmin objects passed through). CORS is not enabled in production (same origin).

### Third parties
16. No analytics, tracking scripts, external fonts/CDNs, or other external calls that receive personal data. Frontend libraries come from npm and are bundled, not loaded from CDNs.
17. Garmin, Withings and Strava data is not shared with or shown to third parties. Open-Meteo gets only the configured places.

### Retention & user control
18. Everything the app stores about a person is in their own database file, so deleting that file deletes it all. New data goes there too.
19. Old data is deleted (`pruneBefore` in the repositories). A new kind of data gets a limit too.
20. Backups of the databases hold health data and the Withings tokens, so they stay out of any repo.

### Tests & fixtures
21. Test fixtures use invented data — no real names, coordinates, HR or account IDs.

## In specs
The spec's **Privacy** section must list: data fields used, sensitivity, where stored, retention, and which checklist items apply.
