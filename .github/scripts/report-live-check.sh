#!/usr/bin/env bash
# Opens an issue for a failed live check, or comments on the open one for the same check.
# Needs GH_TOKEN (issues: write), CHECK (short name) and DETAIL (what it means, what to do).
set -euo pipefail

title="Live check failed: $CHECK"
run_url="$GITHUB_SERVER_URL/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID"
body="$DETAIL

Run: $run_url"

gh label create live-check --repo "$GITHUB_REPOSITORY" --color D93F0B \
  --description "Opened by the weekly live checks" 2>/dev/null || true

existing=$(gh issue list --repo "$GITHUB_REPOSITORY" --state open --label live-check \
  --json number,title --jq ".[] | select(.title == \"$title\") | .number" | head -1)

if [ -n "$existing" ]; then
  gh issue comment "$existing" --repo "$GITHUB_REPOSITORY" --body "Failed again. Run: $run_url"
else
  gh issue create --repo "$GITHUB_REPOSITORY" --title "$title" --label live-check --body "$body"
fi
