#!/usr/bin/env bash
#
# Verify that the upstream code our patches and overlay depend on still exists.
#
#   ./scripts/verify-compat.sh <upstream-checkout>
#
# The patches are context-based, so a silent upstream refactor can leave a build that
# compiles but does nothing. Every anchor below is a symbol MetroSaavn actually hooks
# into; if one disappears, stop before spending CI minutes on a doomed build.

set -euo pipefail

TARGET="${1:?usage: verify-compat.sh <upstream-checkout>}"

fail=0
anchor() {
    local file="$1" pattern="$2" why="$3"
    if [ ! -f "$TARGET/$file" ]; then
        echo "    MISSING FILE  $file  ($why)" >&2
        fail=1
        return
    fi
    if grep -qF "$pattern" "$TARGET/$file"; then
        echo "    ok            $file  [$pattern]"
    else
        echo "    CHANGED       $file  no longer contains '$pattern'  ($why)" >&2
        fail=1
    fi
}

echo "==> upstream compatibility anchors"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/youtube/playback/StreamResolver.kt" "interface StreamResolver" "JioSaavnStreamResolver implements it"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/youtube/playback/PlaybackResource.kt" "data class PlaybackResource(" "resolved streams are returned as this"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/youtube/playback/PlaybackResource.kt" "val clientName: String" "PlaybackResource still takes a client name"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/model/Models.kt" "data class SongItem(" "JioSaavn rows are SongItems"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/model/Models.kt" "data class SearchSummary(" "JioSaavn results render as a search section"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/model/Models.kt" "data class SearchResultPage(" "JioSaavn rows merge into filtered results"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/api/YouTubeRepository.kt" "suspend fun getSearchSummary(" "the merge wraps this call"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/api/YouTubeRepository.kt" "suspend fun searchFiltered(" "the merge wraps this call"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/ui/components/Badges.kt" "fun SongStatusBadges(" "the source badge is drawn here"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/utils/ShareUrls.kt" "fun song(" "source-aware share links hook this"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/ui/settings/SettingsRegistrySchema.kt" "fun switch(" "the JioSaavn toggle uses this DSL"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/ui/navigation/Screen.kt" "sealed class Screen" "Screen.JioSaavn is added to it"
anchor "androidApp/src/main/kotlin/com/metrolist/android/ui/menu/SongMenu.kt" "fun SongMenu(" "source-aware menu actions"
anchor "androidApp/src/main/kotlin/com/metrolist/android/ui/screens/SearchScreen.kt" "fun SearchScreen(" "the search entry point lives here"
anchor "shared/src/commonMain/kotlin/com/metrolist/shared/ui/components/YTItemCards.kt" "fun SongListItem(" "the JioSaavn screen reuses this row"

if [ "$fail" -ne 0 ]; then
    echo
    echo "Upstream moved something MetroSaavn depends on. Update the patches and rerun:" >&2
    echo "    ./scripts/apply.sh <ref> ../metrosaavn-rebase && ./scripts/regenerate.sh ../metrosaavn-rebase/.upstream" >&2
    exit 1
fi
echo "==> compatibility ok"
