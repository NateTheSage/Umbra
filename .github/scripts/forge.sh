#!/usr/bin/env bash
# Small REST client for the two forges the workflows run on: GitHub, and Gitea or
# Forgejo (Gitea Actions sets GITEA_ACTIONS=true, Forgejo sets FORGEJO_ACTIONS=true).
# Needs curl and jq, and FORGE_TOKEN: a token that may write releases or issues.
#
#   forge.sh release <tag> <title> <notes-file> <prerelease:true|false> <asset>...
#   forge.sh issue <title> <body> <comment> <label>
#       opens an issue with the label, or posts <comment> on the open one with that title
set -euo pipefail

: "${FORGE_TOKEN:?FORGE_TOKEN is not set}"
: "${GITHUB_REPOSITORY:?}"

if [ "${GITEA_ACTIONS:-}" = "true" ] || [ "${FORGEJO_ACTIONS:-}" = "true" ]; then
  kind=gitea
  api="${GITHUB_SERVER_URL%/}/api/v1"
else
  kind=github
  api="${GITHUB_API_URL:-https://api.github.com}"
fi
repo="$api/repos/$GITHUB_REPOSITORY"

# call METHOD URL [curl args...]: prints the response body, fails on HTTP errors.
# The token goes to curl through a file descriptor, not its arguments, so other processes
# on a shared runner can't read it from the process list.
call() {
  local method=$1 url=$2
  shift 2
  curl -fsS --retry 3 --retry-all-errors -X "$method" \
    -H @<(printf 'Authorization: token %s\n' "$FORGE_TOKEN") \
    -H "Accept: application/json" "$@" "$url"
}

json() { call "$1" "$2" -H "Content-Type: application/json" --data-binary @-; }

release() {
  local tag=$1 title=$2 notes=$3 pre=$4
  shift 4
  local created id upload
  created=$(jq -n --arg tag "$tag" --arg name "$title" --rawfile body "$notes" --argjson pre "$pre" \
              '{tag_name: $tag, name: $name, body: $body, prerelease: $pre, draft: false}' \
            | json POST "$repo/releases")
  id=$(jq -r '.id // empty' <<<"$created")
  [ -n "$id" ] || { echo "Release was not created" >&2; exit 1; }
  # GitHub takes assets on a separate host, named in upload_url ("...{?name,label}").
  upload=$(jq -r '.upload_url // empty' <<<"$created")
  upload=${upload%%\{*}
  [ "$kind" = gitea ] || [ -n "$upload" ] || upload="$repo/releases/$id/assets"

  local file name
  for file in "$@"; do
    name=$(basename "$file")
    if [ "$kind" = gitea ]; then
      call POST "$repo/releases/$id/assets?name=$name" -F "attachment=@$file" >/dev/null
    else
      call POST "$upload?name=$name" \
        -H "Content-Type: application/octet-stream" --data-binary "@$file" >/dev/null
    fi
    echo "Uploaded $name"
  done
}

issue() {
  local title=$1 body=$2 comment=$3 label=$4

  # Make sure the label exists; Gitea needs its numeric id when opening the issue.
  local label_id
  label_id=$(call GET "$repo/labels?limit=100&per_page=100" \
               | jq -r --arg l "$label" '.[] | select(.name == $l) | .id' | head -1)
  if [ -z "$label_id" ]; then
    local color=D93F0B
    [ "$kind" = gitea ] && color="#$color"
    label_id=$(jq -n --arg n "$label" --arg c "$color" \
                 '{name: $n, color: $c, description: "Opened by the weekly live checks"}' \
               | json POST "$repo/labels" | jq -r .id)
  fi

  local existing
  existing=$(call GET "$repo/issues?state=open&labels=$label&type=issues&limit=50&per_page=50" \
               | jq -r --arg t "$title" '[.[] | select(.title == $t and (.pull_request == null))][0].number // empty')

  if [ -n "$existing" ]; then
    jq -n --arg b "$comment" '{body: $b}' | json POST "$repo/issues/$existing/comments" >/dev/null
    echo "Commented on issue #$existing"
  else
    local labels
    if [ "$kind" = gitea ]; then labels=$(jq -n --argjson id "$label_id" '[$id]')
    else labels=$(jq -n --arg l "$label" '[$l]'); fi
    jq -n --arg t "$title" --arg b "$body" --argjson labels "$labels" \
         '{title: $t, body: $b, labels: $labels}' \
      | json POST "$repo/issues" | jq -r '"Opened issue #\(.number)"'
  fi
}

command=${1:-}
shift || true
case "$command" in
  release) release "$@" ;;
  issue) issue "$@" ;;
  *) echo "usage: forge.sh release|issue ..." >&2; exit 2 ;;
esac
