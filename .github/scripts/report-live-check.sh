#!/usr/bin/env bash
# Opens an issue for a failed live check, or comments on the open one for the same check.
# Needs FORGE_TOKEN (may write issues), CHECK (short name) and DETAIL (what it means, what
# to do). Works on GitHub and on Gitea/Forgejo; see forge.sh.
set -euo pipefail

run_url="${GITHUB_SERVER_URL%/}/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID"
"$(dirname "$0")/forge.sh" issue \
  "Live check failed: $CHECK" \
  "$DETAIL

Run: $run_url" \
  "Failed again. Run: $run_url" \
  live-check
