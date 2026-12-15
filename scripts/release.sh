#!/usr/bin/env bash
# Release the current branch: push, open a PR (or reuse the open one), wait for CI, merge, deploy main to the Pi.
# Run from a committed feature branch in Git Bash: scripts/release.sh [gh pr create options, default --fill]
# Safe to run again after a failure: an already merged branch goes straight to the deploy.
set -euo pipefail
cd "$(dirname "$0")/.."

branch=$(git branch --show-current)
[ -n "$branch" ] && [ "$branch" != main ] || { echo "Run this from a feature branch." >&2; exit 1; }
if [ -n "$(git status --porcelain)" ]; then
  echo "Not included, because it isn't committed:"
  git status --short
fi

sha=$(git rev-parse HEAD)
git fetch -q origin main:main

if git merge-base --is-ancestor "$sha" main; then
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
  git fetch -q origin main:main
fi

# deploy.sh needs a clean checkout of main; a temporary one leaves this working tree alone.
tree=.claude/worktrees/deploy-main
git worktree remove --force "$tree" 2>/dev/null || true
git worktree add -q "$tree" main
trap 'git worktree remove --force "$tree"' EXIT
(cd "$tree/frontend" && npm ci --no-audit --no-fund)
"$tree/scripts/deploy.sh"
