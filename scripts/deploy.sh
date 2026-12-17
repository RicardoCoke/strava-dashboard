#!/usr/bin/env bash
# Build main and release it to the Raspberry Pi. Run from anywhere in Git Bash: scripts/deploy.sh
# If the new version doesn't answer, the previous one goes back.
set -euo pipefail

PI="${PI:-rcoke@192.168.1.162}" # rcoke.local doesn't resolve from Windows; override with PI=user@host
cd "$(dirname "$0")/.."

# release.sh runs this detached at origin/main, because main itself may be checked out in another worktree.
on_main=$([ "$(git branch --show-current)" = main ] && echo yes || echo no)
[ "$on_main" = yes ] || [ "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" ] ||
  { echo "Deploy only from main." >&2; exit 1; }
[ -z "$(git status --porcelain)" ] || { echo "Working tree not clean." >&2; exit 1; }
[ "$on_main" = no ] || git pull --ff-only

(cd backend && ./gradlew buildFatJar)
(cd frontend && npm run build)

# Puts version $1 live and keeps the one that was live as $2. Nothing is live before the first deploy.
swap() {
  ssh "$PI" "cd ~/strava-dashboard && [ -e app.jar.$1 ] &&
    { [ ! -e app.jar ] || mv app.jar app.jar.$2; } && mv app.jar.$1 app.jar &&
    rm -rf frontend.$2 && { [ ! -e frontend ] || mv frontend frontend.$2; } && mv frontend.$1 frontend &&
    sudo -n systemctl restart strava-dashboard"
}

answers() {
  for _ in $(seq 30); do
    ssh "$PI" "curl -fs -o /dev/null http://localhost:8080/" && return
    sleep 2
  done
  return 1
}

# Upload beside the live files and swap with mv: overwriting app.jar in place breaks the running JVM's shutdown.
scp backend/build/libs/strava-dashboard-backend-all.jar "$PI:strava-dashboard/app.jar.new"
ssh "$PI" "rm -rf ~/strava-dashboard/frontend.new"
scp -r frontend/dist/frontend/browser "$PI:strava-dashboard/frontend.new"
swap new old

echo "Waiting for the app to come up..."
if answers; then
  echo "Deployed $(git rev-parse --short HEAD) to $PI"; exit 0
fi
echo "App did not answer on :8080 after 60s. Putting the previous version back..." >&2
if swap old new && answers; then
  echo "The previous version is running again." >&2
else
  echo "The app still doesn't answer." >&2
fi
echo "Check: ssh $PI journalctl -u strava-dashboard -n 100" >&2
exit 1
