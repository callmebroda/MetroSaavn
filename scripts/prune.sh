#!/usr/bin/env bash
#
# Trim an upstream Metrolist checkout down to what an Android build actually needs.
#
#   ./scripts/prune.sh <upstream-checkout>
#
# Everything removed here was verified to have no reference from the Gradle build of
# :shared / :listenTogetherProto / :opusDecoder / :androidApp:
#
#   desktopApp, iosApp          other platform apps; desktopApp is dropped from
#                               settings.gradle.kts by patches/0006
#   metro-wv2-helper            Windows login helper used only by desktopApp
#   aur, flatpak, packaging     distribution packaging for desktop/Linux
#   docs, fastlane, skills      documentation, Play Store metadata, agent skills
#   .githooks, .github          upstream CI (this repo ships its own workflow)
#   flake.nix, flake.lock       Nix dev shell
#   Makefile, AGENTS.md,        developer convenience files
#   CLAUDE.md, SECURITY.md,
#   funding.json
#
# Kept on purpose: metroproto and listenTogetherProto (used by shared), opusDecoder
# (used by androidApp), scripts/ (referenced by shared/build.gradle.kts), assets/
# (README images are small; androidApp's "assets" hits are build-dir paths), README,
# LICENSE.

set -euo pipefail

TARGET="${1:?usage: prune.sh <upstream-checkout>}"

if [ ! -f "$TARGET/settings.gradle.kts" ]; then
    echo "not a Metrolist checkout: $TARGET" >&2
    exit 1
fi

before=$(du -sm "$TARGET" | cut -f1)

DROP_DIRS=(
    desktopApp
    iosApp
    metro-wv2-helper
    aur
    flatpak
    packaging
    docs
    fastlane
    skills
    .githooks
    .github
)
DROP_FILES=(
    flake.nix
    flake.lock
    Makefile
    AGENTS.md
    CLAUDE.md
    SECURITY.md
    funding.json
)

cd "$TARGET"
for dir in "${DROP_DIRS[@]}"; do
    if [ -e "$dir" ]; then
        rm -rf "$dir"
        echo "    removed $dir/"
    fi
done
for file in "${DROP_FILES[@]}"; do
    if [ -e "$file" ]; then
        rm -f "$file"
        echo "    removed $file"
    fi
done

# Nothing in the Gradle config may still point at a removed module or directory.
echo "==> checking Gradle config for dangling references"
dangling=0
if grep -q 'include(":desktopApp")' settings.gradle.kts; then
    echo "    settings.gradle.kts still includes :desktopApp" >&2
    dangling=1
fi
for project in desktopApp iosApp metro-wv2-helper; do
    if grep -rn "project(\":$project\")\|project(':${project//-/}')" --include=*.kts . >/dev/null 2>&1; then
        echo "    a build script still references :$project" >&2
        dangling=1
    fi
done

if [ "$dangling" -ne 0 ]; then
    echo "prune left the build inconsistent; re-run with --keep-full to skip pruning" >&2
    exit 1
fi

after=$(du -sm "$TARGET" | cut -f1)
echo "==> checkout: ${before} MB -> ${after} MB"
