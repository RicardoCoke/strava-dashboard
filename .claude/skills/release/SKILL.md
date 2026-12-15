---
name: release
description: Commit the finished work, open a PR, merge it once CI is green and deploy main to the Raspberry Pi.
disable-model-invocation: true
---

# Release

Typing `/release` is the user's go-ahead for the commit, push, PR, merge and deploy below, for this branch only. Don't ask again for each step.

1. **Commit** the finished work, following the commit format in `code-standards`. On `main`, create a branch first. Stage files by name, never `git add -A`. Leave out changes that aren't part of the work (often `.env.example`). If you can't tell whether a change belongs, ask before you commit.
2. **Run** `scripts/release.sh --title "<title>" --body "<what changed and how it was checked>"` with the Bash tool, in the background: CI and the deploy together take longer than a foreground command may. It pushes, opens or reuses the PR, waits for CI, merges and deploys.
3. **If it fails**, report the step and the error.
   - CI failed: nothing was merged. Fix a problem this branch caused, commit and run the script again. Otherwise stop and ask.
   - The deploy failed (the Pi is sometimes off the network): the merge stands. Running the script again only deploys.
   - Never skip CI, merge by hand or force-push to get past a failure.
4. **Check** that the change is live on the Pi with one read-only request to what changed, without printing personal data.
5. **Report** the PR link, the deployed commit, the check, and any uncommitted files that were left out.
