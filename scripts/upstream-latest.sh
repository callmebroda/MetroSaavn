#!/usr/bin/env bash
#
# Resolve the newest Metrolist release and decide whether MetroSaavn needs a rebuild.
#
#   ./scripts/upstream-latest.sh            # prints the tag, e.g. v14.2.0
#   ./scripts/upstream-latest.sh --changed  # exit 0 if it differs from status.json, 1 if not
#
# Uses gh when available (CI), otherwise the public GitHub API via curl.

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
UPSTREAM="MetrolistGroup/Metrolist"

api() {
    if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
        gh api "$1"
    else
        curl -fsSL -H "Accept: application/vnd.github+json" "https://api.github.com/$1"
    fi
}

latest_tag() {
    local tag
    # Prefer the newest published release; fall back to the newest tag.
    tag=$(api "repos/$UPSTREAM/releases/latest" 2>/dev/null | sed -n 's/.*"tag_name"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | head -1)
    if [ -z "$tag" ]; then
        tag=$(api "repos/$UPSTREAM/tags?per_page=1" 2>/dev/null | sed -n 's/.*"name"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | head -1)
    fi
    printf '%s' "$tag"
}

TAG="$(latest_tag)"
if [ -z "$TAG" ]; then
    echo "could not resolve the latest Metrolist release" >&2
    exit 2
fi

if [ "${1:-}" = "--changed" ]; then
    built=""
    if [ -f "$REPO_ROOT/status.json" ]; then
        built=$(sed -n 's/.*"upstream"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' "$REPO_ROOT/status.json" | head -1)
    fi
    if [ "$built" = "$TAG" ]; then
        echo "up to date: $TAG (last build $built)"
        exit 1
    fi
    echo "new upstream: $TAG (last build ${built:-none})"
    exit 0
fi

printf '%s\n' "$TAG"
