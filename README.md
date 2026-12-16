# Strava Dashboard

A personal running dashboard: a Kotlin/Ktor backend and an Angular frontend. Activities, resting HR and HRV come from
the Garmin Connect Personal API (feature 021); runs synced from Strava before that stay in the local database.

## Requirements
- JDK 21
- Node.js 22 or newer
- A Garmin Connect Personal API key per person: https://connect.garmin.com/app/settings/personalApiToken
- No login: the app has no authentication, so only serve it on a trusted home network (`HOST` decides where it listens)

## First-time setup
```bash
cp .env.example .env              # fill in DB_PATH and GARMIN_API_KEY
(cd frontend && npm ci)           # installs the frontend's packages
(cd backend && ./gradlew test)    # downloads dependencies and runs the backend tests
```

`RACE_LATITUDE` and `RACE_LONGITUDE` in `.env` say where the marathon in the plan is run, for its weather. Leave both out and race day shows no weather.

## Run locally
```bash
# terminal 1
cd backend && ./gradlew run       # http://localhost:8080/api/health

# terminal 2
cd frontend && npm start          # http://localhost:4200 (proxies /api to the backend)
```

## Deploy to the Raspberry Pi
The app runs at http://rcoke.local:8080 as the `strava-dashboard` systemd service, from `~/strava-dashboard` on the Pi. It is only reachable on the home network, over plain HTTP. It answers to an IP address, `localhost`, a name without a dot and names ending in `.local`; any other name gets a 403, so a website can't reach it through your browser.

The Pi's `.env` differs from the local one: `HOST=0.0.0.0` and Linux paths. `FRONTEND_DIR` is set in the service file.

To release a feature branch, type `/release` in Claude Code, or commit and run `scripts/release.sh` from Git Bash. It opens a PR, merges it once CI is green and deploys `main`. Run it again if it stops halfway.

To deploy `main` only, run `scripts/deploy.sh` from Git Bash (on a clean, up-to-date `main`). It builds, uploads, restarts the service and checks the app answers afterwards. If it doesn't, the script puts the previous version back.

The previous version stays on the Pi as `app.jar.old` and `frontend.old`. To go back to it yourself, run this on the Pi in `~/strava-dashboard`:
```bash
mv app.jar.old app.jar && rm -rf frontend && mv frontend.old frontend && sudo systemctl restart strava-dashboard
```

Never `scp` straight onto the live `app.jar`: the running JVM still loads classes from it, so its shutdown crashes (`NoClassDefFoundError`) and systemd waits 90 s before killing it, leaving the app down. The script uploads `app.jar.new` and renames it over `app.jar`, which takes about a second.

First-time install: `sudo apt-get install openjdk-21-jre-headless`, copy `deploy/strava-dashboard.service` to `/etc/systemd/system/`, then `sudo systemctl enable --now strava-dashboard`.

## Backup
The SQLite databases live in `~/strava-dashboard/data` on the Pi's SD card. `scripts/backup.sh`, run from Git Bash, copies them to `strava-dashboard-backups` in your home folder on this computer. The app can keep running. There is one copy per day of the month, so a month of copies.

The copies hold health data and the Withings login: keep that folder private and out of any repo. The Pi's `.env` and the plan files are not in them.

To make a copy every evening, run this once in PowerShell, from the repo folder:
```powershell
Register-ScheduledTask 'Strava dashboard backup' -Trigger (New-ScheduledTaskTrigger -Daily -At 21:00) -Action (New-ScheduledTaskAction 'C:\Program Files\Git\bin\bash.exe' "`"$PWD\scripts\backup.sh`"") -Settings (New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries)
```

To put a copy back: stop the service on the Pi, copy `<name>-<day>.db` over `data/<name>.db`, delete the `-wal` and `-shm` files beside it, and start the service again.

## Working with Claude Code
This repo is set up for a spec-driven workflow with sub-agents. See `CLAUDE.md` for how it works.

| Piece | Where | What it does |
|---|---|---|
| `feature-intake` skill | `.claude/skills/` | Interviews you about a new feature |
| `intent-extractor` agent | `.claude/agents/` | Writes `intent.md` (why + outcome) |
| `spec-writer` agent | `.claude/agents/` | Writes `specs.md` (requirements, API contract, tests) |
| `reviewer` agent | `.claude/agents/` | Independent, read-only review against spec, standards and privacy |
| `code-standards`, `code-review`, `privacy-check` skills | `.claude/skills/` | The rules the agents apply |

To start a feature, open Claude Code in the repo and describe it, e.g.:

> New feature: a chart of my weekly running distance for the last 12 weeks.
