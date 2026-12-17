#!/usr/bin/env bash
# Release the current branch: push, open a PR (or reuse the open one), wait for CI, merge, deploy main to the Pi.
# Run from a committed feature branch in Git Bash: scripts/release.sh [gh pr create options, default --fill]
# Safe to run again after a failure: an already merged branch goes straight to the deploy.
# Safe to run from two worktrees at once: it never touches the local main branch, and deploys one at a time.
set -euo pipefail
cd "$(dirname "$0")/.."

branch=$(git branch --show-current)
[ -n "$branch" ] && [ "$branch" != main ] || { echo "Run this from a feature branch." >&2; exit 1; }
if [ -n "$(git status --porcelain)" ]; then
  echo "Not included, because it isn't committed:"
  git status --short
fi

sha=$(git rev-parse HEAD)
# origin/main, not main: git refuses to fetch into a branch that another worktree has checked out.
git fetch -q origin main

if git merge-base --is-ancestor "$sha" origin/main; then
  echo "$branch is already in main."
else
  git push -u origin "$branch"
  pr=$(gh pr list --head "$branch" --state open --json number --jq '.[0].number // empty')
  if [ -z "$pr" ]; then
    [ $# -gt 0 ] || set -- --fill
    gh pr create --base main --head "$branch" "$@"
    pr=$(gh pr list --head "$branch" --state open --json number --jq '.[0].number // empty')
  fi

  # Look the run up by commit: right after a push, the PR can still show the previous commit's green checks.
  echo "Waiting for CI on PR $pr..."
  run=""
  for _ in $(seq 60); do
    run=$(gh run list --commit "$sha" --workflow ci.yml --event pull_request --json databaseId --jq '.[0].databaseId // empty')
    [ -z "$run" ] || break
    sleep 5
  done
  [ -n "$run" ] || { echo "CI didn't start within 5 minutes. Does PR $pr conflict with main?" >&2; exit 1; }
  gh run watch "$run" --exit-status --interval 15 >/dev/null ||
    { echo "CI didn't pass, so nothing was merged. See: gh run view $run --log-failed" >&2; exit 1; }

  gh pr merge "$pr" --merge --match-head-commit "$sha"
fi

# One deploy at a time on this machine: two at once would upload into the same files on the Pi.
lock="$(git rev-parse --git-common-dir)/deploy.lock"
for i in $(seq 90); do
  mkdir "$lock" 2>/dev/null && break
  [ "$i" -lt 90 ] || { echo "$lock has been there for 15 minutes. If no deploy is running, remove it and run this again." >&2; exit 1; }
  [ "$i" -gt 1 ] || echo "Waiting for another deploy to finish..."
  sleep 10
done
tree=.claude/worktrees/deploy-main
trap 'git worktree remove --force "$tree" 2>/dev/null || true; rmdir "$lock"' EXIT

# deploy.sh needs a clean checkout; a temporary one, detached at the latest main, leaves this working tree alone.
# Fetched again here, so a deploy that waited also ships what a parallel release merged.
git fetch -q origin main
git worktree remove --force "$tree" 2>/dev/null || true
git worktree add -q --detach "$tree" origin/main
(cd "$tree/frontend" && npm ci --no-audit --no-fund)
"$tree/scripts/deploy.sh"
