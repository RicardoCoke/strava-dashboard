# Project: Strava Dashboard

A small personal running dashboard for two people. It pulls activities, resting HR and HRV from the Garmin Connect Personal API and shows graphs and stats. Runs synced from Strava before the switch to Garmin (feature 021) stay in the local database.

## Repo layout
```
backend/    Kotlin + Ktor JSON API, Garmin sync, one SQLite file per person
frontend/   Angular app (dashboard UI and charts)
docs/features/NNN-slug/   intent.md, specs.md, review.md per feature
.codex/agents/    Codex agent definitions (when installed in the checkout)
.agents/skills/   Codex project skills (when installed in the checkout)
.claude/           tracked workflow, standards, templates and agent descriptions
```

## Stack
- **Backend:** Kotlin (JVM 21), Ktor 3 (Netty), kotlinx.serialization, Ktor client for Garmin and Open-Meteo, Exposed + SQLite. Gradle Kotlin DSL, ktlint, detekt, JUnit 5 + kotlin.test, Ktor's `MockEngine` and test host (no mocking library).
- **Frontend:** Angular 22 (standalone components, signals), TypeScript strict, Apache ECharts via `ngx-echarts`, ESLint, Angular's default test runner.
- **No login:** the app has no authentication and is only served on the home network. The backend holds each person's Garmin API key; the browser never sees it. Every API call carries an `X-Person` header that picks whose data is served.
- **Dev:** `ng serve` proxies `/api` to Ktor on `localhost:8080` (`frontend/proxy.conf.json`), so there's no CORS. In production Ktor serves the built Angular app from the same origin.

## Commands
| What | Command |
|---|---|
| Run backend | `cd backend && ./gradlew run` |
| Backend checks | `cd backend && ./gradlew ktlintCheck detekt test` |
| Run frontend | `cd frontend && npm start` |
| Frontend checks | `cd frontend && npm run lint && npm test -- --watch=false && npm run build` |

## How we build features (always follow this flow)

Each feature lives in `docs/features/NNN-short-slug/` (e.g. `docs/features/001-weekly-distance-chart/`).

1. **Intake.** When I describe a feature, use the `feature-intake` skill to interview me with short, focused questions in the main conversation.
2. **Intent.** Delegate to the `intent-extractor` sub-agent with the feature folder path and the interview notes. It writes `intent.md`. Show me the open questions; don't continue until I approve the intent.
3. **Spec.** Delegate to the `spec-writer` sub-agent with the folder path. It writes `specs.md` from `intent.md` only. Wait for my approval.
4. **Build.** Implement against `specs.md`, following the `code-standards` skill. Run both backend and frontend checks before calling it done.
5. **Review.** Delegate to the `reviewer` sub-agent. Pass ONLY the feature folder path and the base branch or commit to diff against. Do NOT summarise the implementation, explain decisions, or pass conversation context; the reviewer must judge the code cold. Save its report verbatim to `review.md` in the feature folder.
6. **Fix.** Address Blocker and Major findings. For each Minor or Nit, fix it or note in `review.md` why not. Re-run the reviewer if there were Blockers.

## Hard rules
- Never commit secrets. The Garmin API keys, personal heart-rate settings and DB paths come from environment variables (see `.env.example`).
- Garmin API keys stay in the backend: never send them to the browser, never put them in localStorage, URLs or logs.
- Never log API keys or raw GPS coordinates.

## Starting a task in this repository

Use this map to go straight to the feature's spec, implementation and nearest tests. For an existing feature, search its name under `docs/features/` and read the matching `specs.md`; `review.md` records earlier decisions. Check the current branch and working tree before editing. The README covers setup, the Pi and recovery. The CI commands and tool versions are in `.github/workflows/ci.yml`.

Before building a feature, fixing a bug or refactoring, invoke `ponytail:ponytail` and follow it. After finishing a feature, run `ponytail-review` on the changes before calling it done. These are additional to the project's feature workflow above.

## Where to make a change

Backend paths below are relative to `backend/src/main/kotlin/app/stravadashboard/`. Backend tests follow the packages under `backend/src/test/kotlin/app/stravadashboard/`.

| Task | Start here | Also check |
|---|---|---|
| Add or change an API field | `api/` routes, DTOs and mappers | Angular service, types and response guards in `frontend/src/app/core/api/` |
| Change a training metric or aggregation | Matching feature in `domain/` | Domain tests and the Angular view or chart in `frontend/src/app/features/` |
| Change sync or import | `domain/BackgroundSync.kt`, `domain/SyncService.kt`, `domain/SyncPolicy.kt` | `domain/ports/`, `garmin/`, persisted sync state and `frontend/src/app/core/sync/` |
| Change storage or profile settings | `persistence/DatabaseFactory.kt`, `persistence/Tables.kt`, `config/` | `PersonStack.kt` builds one set of services per person. `Application.kt` connects them to routes. |
| Change a provider or file format | `garmin/` for activities and FIT, `withings/` for weight, `weather/` for forecasts, `persistence/` for plan and gym CSV readers | Keep provider DTOs inside their adapter. Put calculations in the domain. |
| Change navigation or UI refresh | `frontend/src/app/app.routes.ts`, then the feature directory | Component tests sit alongside the code. Shared chart and formatting helpers live in `frontend/src/app/shared/`. |
| Change release, backup or deployment | `scripts/release.sh`, `scripts/deploy.sh`, `scripts/backup.sh`, `deploy/` | Read the matching README section. Release merges a PR and deploys to the Pi. |

## Data and compatibility

- The switch from Strava to Garmin is a per-person local date. Treat older Strava runs and their derived data as historical records. When changing pagination or reconciliation, cover incomplete provider listings before treating missing activities as deletions.
- A profile's database, sync state, Garmin key and plan belong together. `X-Person` selects a profile on a trusted LAN; requests without it default to Ricardo. Exercise both profiles when changing selection or persistence.
- Schema changes must work on an existing SQLite file as well as a fresh database. Use synthetic fixtures for migrations and provider tests. Keep personal databases, backups, CSV exports, tokens, health settings and GPS data out of commits and logs.
- For local setup, start from `.env.example` and the README. Use JDK 21 and Node 22 to match CI. Run `npm ci` in `frontend/` before its checks. On Windows PowerShell, use `.\gradlew.bat` from `backend/`. Angular development requests to `/api` go through the dev proxy; in production Ktor serves both the API and the built frontend.
