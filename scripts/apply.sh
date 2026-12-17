#!/usr/bin/env bash
#
# MetroSaavn - fetch upstream Metrolist, then layer the JioSaavn integration on top.
#
#   ./scripts/apply.sh [upstream-ref] [target-dir]
#
#   upstream-ref  git tag/branch/sha of MetrolistGroup/Metrolist (default: contents of upstream.ref)
#   target-dir    where to check out and patch (default: .upstream)
#
# The checkout is a throwaway: nothing here is a fork, so an upstream release is a
# one-line change to upstream.ref and a rebuild.

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
UPSTREAM_URL="${UPSTREAM_URL:-https://github.com/MetrolistGroup/Metrolist.git}"

KEEP_FULL="${KEEP_FULL:-0}"
if [ "${1:-}" = "--keep-full" ]; then
    KEEP_FULL=1
    shift
fi

REF="${1:-$(tr -d '[:space:]' < "$REPO_ROOT/upstream.ref")}"
TARGET="${2:-$REPO_ROOT/.upstream}"

echo "==> upstream: $UPSTREAM_URL @ $REF"
echo "==> target:   $TARGET"

if [ -d "$TARGET/.git" ]; then
    echo "==> reusing existing checkout"
    git -C "$TARGET" fetch --depth 1 origin "$REF"
    git -C "$TARGET" checkout --force FETCH_HEAD
    git -C "$TARGET" submodule update --init --recursive --depth 1
else
    rm -rf "$TARGET"
    git clone --depth 1 --branch "$REF" --recurse-submodules --shallow-submodules \
        "$UPSTREAM_URL" "$TARGET"
fi

echo "==> overlay files (new files, never conflict)"
cp -a "$REPO_ROOT/overlay/." "$TARGET/"

echo "==> patches"
status=0
for patch in "$REPO_ROOT"/patches/*.patch; do
    name="$(basename "$patch")"
    if git -C "$TARGET" apply --3way --whitespace=nowarn "$patch" 2>/dev/null; then
        echo "    ok      $name"
    elif patch -d "$TARGET" -p1 -N -F3 --silent < "$patch"; then
        echo "    fuzz    $name (applied with offset; review the result)"
    else
        echo "    FAILED  $name" >&2
        status=1
    fi
done

if [ "$status" -ne 0 ]; then
    cat >&2 <<'EOF'

One or more patches did not apply. Upstream moved the code these patches touch.
Fix by regenerating that patch against the new upstream:

    ./scripts/apply.sh <ref> ../metrosaavn-rebase
    # edit ../metrosaavn-rebase/.upstream by hand until the build is right
    ./scripts/regenerate.sh ../metrosaavn-rebase/.upstream

EOF
    exit 1
fi

if [ "$KEEP_FULL" = "1" ]; then
    echo "==> skipping prune (--keep-full)"
else
    echo "==> pruning checkout to the Android build"
    bash "$REPO_ROOT/scripts/prune.sh" "$TARGET"
fi

echo "==> verifying integration points"
fail=0
check() {
    if grep -q "$2" "$TARGET/$1" 2>/dev/null; then
        echo "    ok      $1"
    else
        echo "    MISSING $1 ($2)" >&2
        fail=1
    fi
}
check "shared/src/commonMain/kotlin/com/metrolist/shared/youtube/di/SharedModule.kt" "JioSaavnStreamResolver"
check "shared/src/commonMain/kotlin/com/metrolist/shared/ui/navigation/Screen.kt" "JioSaavn"
check "androidApp/src/main/kotlin/com/metrolist/android/ui/MetrolistApp.kt" "Screen.JioSaavn"
check "androidApp/src/main/kotlin/com/metrolist/android/ui/screens/SearchScreen.kt" "Screen.JioSaavn"
check "androidApp/build.gradle.kts" "com.broda.metrosaavn"
check "androidApp/build.gradle.kts" "arm64-v8a"
check "shared/src/commonMain/kotlin/com/metrolist/shared/viewmodels/SearchViewModel.kt" "withJioSaavn"
check "shared/src/commonMain/kotlin/com/metrolist/shared/ui/components/Badges.kt" "JioSaavnSourceBadge"
check "shared/src/commonMain/kotlin/com/metrolist/shared/settings/Settings.kt" "jioSaavnSearch"
check "androidApp/src/main/kotlin/com/metrolist/android/ui/menu/SongMenu.kt" "isJioSaavnSongId"
check "shared/src/commonMain/kotlin/com/metrolist/shared/ui/settings/SettingsOrdering.kt" "\"sources\""
check "shared/src/commonMain/kotlin/com/metrolist/shared/utils/ShareUrls.kt" "isJioSaavnSongId"
check "shared/src/commonMain/kotlin/com/metrolist/shared/ui/screens/SearchScreen.kt" "sourceSelector"
check "shared/src/commonMain/kotlin/com/metrolist/shared/settings/Settings.kt" "searchSource"

if [ "$KEEP_FULL" != "1" ]; then
    for removed in desktopApp iosApp aur flatpak packaging docs fastlane; do
        if [ -e "$TARGET/$removed" ]; then
            echo "    STILL PRESENT $removed" >&2
            fail=1
        fi
    done
    echo "    ok      checkout pruned to the Android build"
fi

if [ "$fail" -ne 0 ]; then
    echo "Integration verification failed." >&2
    exit 1
fi

echo
echo "Ready. Build with:"
echo "    cd $TARGET && ./gradlew :androidApp:assembleDebug"
