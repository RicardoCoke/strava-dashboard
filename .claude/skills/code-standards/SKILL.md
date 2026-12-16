---
name: code-standards
description: Coding standards for this repo. Kotlin + Ktor backend (layering, null-safety, coroutines, errors, Garmin client) and Angular frontend (standalone components, signals, services, charts), plus API contract and testing rules. Use when writing, refactoring or reviewing any code in this repo.
---

# Code standards

Formatting and lint are enforced by tools: **ktlint + detekt** (backend), **ESLint + Prettier** (frontend). All must pass. This document covers what the tools can't.

---

# Part A: Backend (Kotlin / Ktor)

## A1. Architecture & packages
```
backend/src/main/kotlin/app/stravadashboard/
  Application.kt       // entry point + Ktor module wiring only
  PersonStack.kt       // one person's services, on their own database, Garmin key and settings
  HttpClients.kt       // the one set-up for calls to other services
  config/              // typed AppConfig loaded from env
  api/                 // routes + request/response DTOs (the JSON contract with Angular)
  domain/              // pure models + services (stats, aggregation), a folder per feature; ports/ has the interfaces
  garmin/              // Garmin Connect client, its DTOs, mappers to domain
  weather/ withings/   // the same for Open-Meteo and Withings
  persistence/         // Exposed tables + repositories
```
- Dependencies point inward: `api → domain ← garmin/weather/withings/persistence`. `domain` must not import Ktor, Exposed or those packages.
- Routes are thin: parse and validate input, call a service, return a DTO. No business logic or SQL in routes.
- The DTOs of Garmin, Open-Meteo and Withings never leave their own package. API DTOs (`api/`) are separate from domain models, so the frontend contract doesn't change by accident.
- Aggregation (weekly totals, zones, PRs) lives in pure functions in `domain`, so it's easy to unit test.

## A2. Kotlin style
- `val` over `var`; read-only collections in public APIs (`List`, not `MutableList`).
- `data class` for values, `sealed interface` for closed result/state hierarchies, `@JvmInline value class` for units and IDs (`ActivityId`, `Meters`, `Seconds`). No raw `Double` distances crossing layers.
- Explicit return types on public functions.
- No `!!`. Handle nulls with `?.`, `?:`, or `requireNotNull(x) { "why" }` at boundaries.
- No wildcard imports. No magic numbers; name them (`const val METERS_PER_KM = 1000.0`).
- Functions stay around 30 lines or less, at one level of abstraction.
- Unit-aware names: `distanceMeters`, `movingTimeSeconds`, `startLocal`.

## A3. Errors
- Expected failures (Garmin 401/429, not found, invalid input) are values (a `sealed interface` such as `SourceResult<out T>`), not exceptions thrown through layers.
- Exceptions only for programmer errors and truly unexpected failures; mapped once to HTTP responses in `StatusPages`.
- Error responses use one JSON shape: `{"error": "<code>", "message": "<safe text>"}`. Never include stack traces or raw Garmin responses.
- Never swallow exceptions; log with context (no personal data) or rethrow.

## A4. Coroutines
- Suspend all the way down for I/O; no `runBlocking` outside `main` and tests.
- No `GlobalScope`. Use structured concurrency.
- Blocking JDBC/Exposed calls run in `newSuspendedTransaction(Dispatchers.IO)`.
- Garmin is called one request at a time, and activity calls go through the person's `CallBudget`. Garmin doesn't publish its limits, so don't start calls in parallel.

## A5. Garmin and other clients
- One `GarminConnect` per person, shared by everything that reads from Garmin. HTTP clients come from `managedHttpClient` (timeouts, closed when the app stops, no `Logging` plugin).
- Handle pagination explicitly (`start`, `limit`); stop on a page that isn't full.
- On 429: wait until `Retry-After` and return a "rate limited" result; never hot-loop.
- On 401/403: get a new access token once, then fail cleanly. The next sync tries again.
- Keep activities in SQLite and sync incrementally. Never re-download history on every request.
- Runs from before `GARMIN_ACTIVITIES_FROM` came from Strava and exist only in the database: a sync never changes them.
- Withings (weight) is the only OAuth login: check `state` on the callback, keep the tokens in the database.
- Store UTC instants; bucket days and weeks with the run's local start. Convert units (metres, m/s) in `domain`, never in routes or the frontend.

## A6. API contract
- All JSON endpoints live under `/api`. There is no login; the `X-Person` header says whose data a call is about.
- Endpoints return **chart-ready data** (already aggregated, already in display units, with labels), so Angular doesn't recompute stats.
- DTO field names are camelCase; dates are ISO-8601 strings; durations in seconds; distances in the unit named in the field (`distanceKm`).
- Every endpoint's request/response shape is written in the feature's `specs.md`, and a matching TypeScript interface exists in `frontend/src/app/core/api/`.

## A7. Config & secrets
- All config in a typed `AppConfig` loaded at startup; fail fast if required values are missing.
- Secrets only from environment variables. `.env` is git-ignored; `.env.example` lists keys with no values.

## A8. Backend testing
- Each acceptance criterion gets at least one test, named after it: ``fun `R2 - weekly totals bucket by local date`()``.
- `domain`: plain unit tests.
- `garmin`, `weather`, `withings`: Ktor `MockEngine` with fixtures in `src/test/resources/` (invented data only).
- `api`: Ktor `testApplication` (status, JSON shape).
- `persistence`: a temporary SQLite file (`tempDbPath()`).
- Deterministic: inject `Clock`, no real network, no sleeps.

---

# Part B: Frontend (Angular)

## B1. Structure
```
frontend/src/app/
  core/            // singletons: api/ (typed HTTP services + interfaces), interceptors/, person/ (whose data), sync/
  shared/          // reusable presentational components, pipes (e.g. pace, distance format)
  features/<name>/ // one folder per dashboard feature: page component, child components, feature service
  testing/         // fixtures and stubs for tests
  app.config.ts, app.routes.ts
```
- Standalone components only (no NgModules). Feature routes are lazy-loaded with `loadComponent` / `loadChildren`.
- Components don't call `HttpClient` directly; they use a typed service from `core/api` or the feature folder.
- Container/presentational split: page components fetch and hold state; child components get data via `input()` and emit via `output()`.
- Pages and cards load through `sectionLoader`, which also reloads them after a sync. `app.html` makes the page again when the person changes, so a page needs no code for that.

## B2. TypeScript & Angular style
- `strict` TypeScript and strict templates on. No `any`; use `unknown` and narrow it.
- Signals for component state (`signal`, `computed`, `input()`, `output()`); convert observables at the edge with `toSignal`. Use RxJS for HTTP and streams, not for simple local state.
- `ChangeDetectionStrategy.OnPush` on every component.
- Use `inject()` instead of constructor injection.
- Use control flow blocks (`@if`, `@for` with `track`), not `*ngIf`/`*ngFor`.
- No manual `subscribe` without cleanup; prefer `toSignal`, the `async` pipe or `takeUntilDestroyed()`.
- No business logic or unit conversion in templates or components. Formatting (e.g. `5:12 /km`) goes in pure pipes in `shared/`.
- One component per file; file names follow Angular CLI conventions.

## B3. Charts
- All charts go through `ngx-echarts`, wrapped in a shared `ChartComponent` (or one component per chart type) that takes typed series via `input()`.
- Chart options are built in pure functions (`buildWeeklyDistanceOptions(data): EChartsOption`) so they can be unit-tested.
- Every chart has a loading state, an empty state ("No activities in this period") and an error state.
- Axis labels and tooltips show units. Colours come from one shared palette file.

## B4. HTTP & errors
- `HttpClient` is set up with `provideHttpClient(withInterceptors([...]), withXsrfConfiguration(...))`.
- `personInterceptor` adds the `X-Person` header. The page or its store turns an API error into a state: known `error` codes get their own text, anything else is the error state.
- Never store keys, tokens or personal data in `localStorage`/`sessionStorage`; only view settings, such as the chosen person.
- Never use `bypassSecurityTrust*` or `[innerHTML]` with activity names, descriptions or plan text: people write those themselves.

## B5. Frontend testing
- Each acceptance criterion that's visible in the UI gets a test named after it: `it('R3 - shows empty state when no activities', ...)`.
- Services: `provideHttpClientTesting()` + `HttpTestingController`.
- Components: test rendered output and inputs/outputs, not private methods.
- Chart option builders and pipes: plain unit tests.
- Fixtures use invented data.

---

# Part C: Shared rules
- New dependencies need a reason in the PR description. Backend versions live in `backend/gradle/libs.versions.toml`.
- Small commits; message format `<type>(<scope>): <summary>`, e.g. `feat(charts): weekly distance endpoint`.
- Delete dead code; don't comment it out.
