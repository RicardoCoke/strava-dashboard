#!/usr/bin/env bash
# Copy the databases from the Raspberry Pi to this computer. Run from anywhere in Git Bash: scripts/backup.sh
# Keeps one copy per day of the month. They hold health data and the Withings login: keep BACKUP_DIR out of any repo.
set -euo pipefail

PI="${PI:-rcoke@192.168.1.162}" # as in deploy.sh; override with PI=user@host
BACKUP_DIR="${BACKUP_DIR:-$HOME/strava-dashboard-backups}"

mkdir -p "$BACKUP_DIR"
new=$(mktemp -d "$BACKUP_DIR/new.XXXXXX")
trap 'rm -rf "$new"' EXIT

# SQLite's own backup, through Python: copying the file of a running app could catch it half written.
ssh -o BatchMode=yes -o ConnectTimeout=10 "$PI" 'bash -s' <<'REMOTE' | tar -x -C "$new"
set -euo pipefail
copies=$(mktemp -d)
trap 'rm -rf "$copies"' EXIT
cd ~/strava-dashboard/data
python3 - "$copies" *.db <<'PYTHON'
import sqlite3, sys
folder, *names = sys.argv[1:]
for name in names:
    copy = sqlite3.connect(f"{folder}/{name}")
    sqlite3.connect(f"file:{name}?mode=rw", uri=True).backup(copy)
    if copy.execute("PRAGMA quick_check").fetchone() != ("ok",):
        sys.exit(f"{name} is damaged")
    copy.close()
PYTHON
tar -c -C "$copies" .
REMOTE

day=$(date +%d)
for db in "$new"/*.db; do
  [ -s "$db" ] || { echo "No databases came back from $PI." >&2; exit 1; }
  mv "$db" "$BACKUP_DIR/$(basename "$db" .db)-$day.db"
done
echo "Saved to $BACKUP_DIR:"
ls -l "$BACKUP_DIR" | grep -- "-$day.db"
