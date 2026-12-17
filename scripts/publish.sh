#!/usr/bin/env bash
#
# Record what was just built, so the next run knows whether upstream moved.
#
#   ./scripts/publish.sh <upstream-tag> <commit-sha> <apk-path> <run-url>
#
# Writes status.json and upstream.ref, then commits them back with [skip ci] so the
# push does not start another build.

set -euo pipefail

TAG="${1:?usage: publish.sh <tag> <sha> <apk> <run-url>}"
SHA="${2:-unknown}"
APK="${3:-}"
RUN_URL="${4:-}"

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

APK_NAME="$(basename "${APK:-none}")"
APK_BYTES=0
if [ -n "$APK" ] && [ -f "$APK" ]; then
    APK_BYTES=$(wc -c < "$APK" | tr -d ' ')
fi

BUILT_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

cat > status.json <<JSON
{
  "upstream": "$TAG",
  "upstreamCommit": "$SHA",
  "builtAt": "$BUILT_AT",
  "apk": "$APK_NAME",
  "apkBytes": $APK_BYTES,
  "run": "$RUN_URL",
  "patches": $(ls patches/*.patch | wc -l | tr -d ' ')
}
JSON

printf '%s\n' "$TAG" > upstream.ref

# Keep the repo description in step with what is actually published. Best effort:
# GITHUB_TOKEN usually cannot edit repository metadata, and that must not fail a build.
if [ -n "${GH_TOKEN:-}" ] && [ -n "${GITHUB_REPOSITORY:-}" ]; then
    DESC="MetroSaavn - JioSaavn as a second source for Metrolist ${TAG}. Last build ${BUILT_AT}."
    gh api -X PATCH "repos/${GITHUB_REPOSITORY}" -f description="$DESC" >/dev/null 2>&1 ||
        echo "note: could not update the repository description (needs admin rights)"
fi

if [ -n "${GH_TOKEN:-}" ] && [ -n "${GITHUB_REPOSITORY:-}" ]; then
    git config user.name "metrosaavn-bot"
    git config user.email "metrosaavn-bot@users.noreply.github.com"
    git add status.json upstream.ref
    if git diff --cached --quiet; then
        echo "status.json already current"
    else
        git commit -q -m "build: upstream ${TAG} [skip ci]"
        # The branch may have moved while the APK was building; rebase before pushing.
        for attempt in 1 2 3; do
            if git pull --rebase --autostash -q origin main && git push -q origin HEAD:main; then
                echo "recorded build for ${TAG}"
                break
            fi
            echo "push attempt ${attempt} failed; retrying"
            git rebase --abort 2>/dev/null || true
            sleep 3
        done
        git rev-parse --abbrev-ref HEAD >/dev/null
    fi
fi

cat status.json
