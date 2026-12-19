#!/usr/bin/env bash
#
# Regenerate the patch set from a working checkout that you have already fixed up.
#
#   ./scripts/regenerate.sh [patched-checkout]
#
# Everything modified in the checkout is split back into patches/ (tracked files)
# and overlay/ (new files). Review the diff before committing.

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK="${1:-$REPO_ROOT/.upstream}"

if [ ! -d "$WORK/.git" ]; then
    echo "not a git checkout: $WORK" >&2
    exit 1
fi

declare -A PATCHES=(
    ["shared/src/commonMain/kotlin/com/metrolist/shared/youtube/di/SharedModule.kt"]="0001-shared-resolve-jiosaavn-ids.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/ui/navigation/Screen.kt"]="0002-shared-jiosaavn-route.patch"
    ["androidApp/src/main/kotlin/com/metrolist/android/ui/MetrolistApp.kt"]="0003-android-route-entry.patch"
    ["androidApp/src/main/kotlin/com/metrolist/android/ui/screens/SearchScreen.kt"]="0004-android-search-screen.patch"
    ["androidApp/build.gradle.kts"]="0005-android-branding-arm64.patch"
    ["settings.gradle.kts"]="0006-android-only-modules.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/viewmodels/SearchViewModel.kt"]="0007-shared-unified-search.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/ui/components/Badges.kt"]="0008-shared-source-badge.patch"
    ["androidApp/src/main/kotlin/com/metrolist/android/ui/menu/SongMenu.kt"]="0009-android-song-menu.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/settings/Settings.kt"]="0010-shared-jiosaavn-setting.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/ui/settings/ContentSettingsRegistration.kt"]="0011-shared-settings-toggle.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/ui/settings/SettingsOrdering.kt"]="0012-shared-settings-ordering.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/utils/ShareUrls.kt"]="0013-shared-share-urls.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/viewmodels/PlayerViewModel.kt"]="0014-shared-player-share.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/ui/mobile/MobileItemMenu.kt"]="0015-shared-mobile-menu-share.patch"
    ["androidApp/src/main/kotlin/com/metrolist/android/ui/screens/LibraryScreen.kt"]="0016-android-library-share.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/ui/screens/SearchScreen.kt"]="0017-shared-search-source-slot.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/ui/menu/SongDetailsContent.kt"]="0018-shared-details-source.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/discord/DiscordActivityBuilder.kt"]="0019-shared-discord-source.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/utils/CrashReporting.kt"]="0020-shared-no-crash-reporting.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/viewmodels/HomeViewModel.kt"]="0021-shared-home-shelves.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/repository/LyricsRepository.kt"]="0022-shared-lyrics-lookup.patch"
    ["androidApp/src/main/kotlin/com/metrolist/android/playback/AndroidQueueCoordinator.kt"]="0023-android-queue-radio.patch"
    ["androidApp/src/main/kotlin/com/metrolist/android/ui/screens/SearchScreen.kt"]="0024-android-search-queue.patch"
    ["shared/src/commonMain/kotlin/com/metrolist/shared/ui/screens/HomeShelfBuilder.kt"]="0025-shared-home-shelf-builder.patch"
    ["androidApp/src/main/kotlin/com/metrolist/android/ui/screens/HomeScreen.kt"]="0026-android-home-source-chips.patch"
)

cd "$WORK"

for file in "${!PATCHES[@]}"; do
    out="$REPO_ROOT/patches/${PATCHES[$file]}"
    git diff -- "$file" > "$out"
    if [ -s "$out" ]; then
        echo "wrote patches/${PATCHES[$file]}"
    else
        echo "warning: $file has no changes; patch left empty" >&2
    fi
done

echo "==> overlay (untracked files)"
git ls-files --others --exclude-standard | while read -r file; do
    case "$file" in
        .upstream/*) continue ;;
    esac
    mkdir -p "$REPO_ROOT/overlay/$(dirname "$file")"
    cp "$file" "$REPO_ROOT/overlay/$file"
    echo "    $file"
done

echo
echo "Review with: git -C $REPO_ROOT status && git -C $REPO_ROOT diff"
