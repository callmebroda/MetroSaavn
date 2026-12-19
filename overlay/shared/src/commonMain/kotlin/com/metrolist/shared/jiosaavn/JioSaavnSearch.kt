/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Merges JioSaavn songs into Metrolist's own search results, so a search in the app
 * returns both sources in one list and each row is badged with where it came from.
 */

package com.metrolist.shared.jiosaavn

import com.metrolist.shared.model.SearchResultPage
import com.metrolist.shared.model.SearchSummary
import com.metrolist.shared.model.SearchSummaryPage
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.SEARCH_SOURCE_JIOSAAVN
import com.metrolist.shared.settings.SEARCH_SOURCE_YTM
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.utils.Logger
import kotlinx.coroutines.withTimeoutOrNull

object JioSaavnSearch {
    const val SECTION_TITLE: String = "JioSaavn"

    private const val TAG = "JioSaavnSearch"
    private const val RESULT_LIMIT = 20
    private const val SEARCH_TIMEOUT_MS = 15_000L

    private val repository = JioSaavnRepository()

    /** Last failure, shown in the UI so a silent zero-result search is diagnosable. */
    var lastError: String? = null
        private set

    /** How many songs the last merged search returned. */
    var lastCount: Int = 0
        private set

    val isEnabled: Boolean get() = Settings.shared.jioSaavnSearch

    suspend fun songs(
        query: String,
        page: Int = 1,
    ): List<SongItem> {
        if (!isEnabled || query.isBlank()) {
            lastCount = 0
            lastError = if (!isEnabled) "disabled in settings" else null
            return emptyList()
        }
        var attempt = 0
        while (attempt < 2) {
            attempt += 1
            val result =
                runCatching {
                    // A slow or blocked JioSaavn must never hold up the YouTube results.
                    withTimeoutOrNull(SEARCH_TIMEOUT_MS) { repository.searchSongs(query, RESULT_LIMIT, page) }
                }.onFailure { Logger.w(TAG, "search failed for '$query' (attempt $attempt)", it) }
                    .getOrNull()
            if (result != null) {
                lastCount = result.size
                lastError = if (result.isEmpty()) "no matches" else null
                return result
            }
        }
        lastCount = 0
        lastError = "timed out or unreachable"
        return emptyList()
    }
}

/**
 * Merges JioSaavn into the top-results page according to the selected search source:
 * "all" appends a JioSaavn section, "jiosaavn" replaces the page with it, "ytm" leaves it alone.
 */
suspend fun SearchSummaryPage.withJioSaavn(
    query: String,
    page: Int = 1,
): SearchSummaryPage {
    if (Settings.shared.searchSource == SEARCH_SOURCE_YTM) return this
    val songs = JioSaavnSearch.songs(query, page)
    if (songs.isEmpty()) return this

    val jioSaavnOnly = Settings.shared.searchSource == SEARCH_SOURCE_JIOSAAVN
    val alreadyShown = summaries.flatMap { it.items }.filterIsInstance<SongItem>().mapTo(mutableSetOf()) { it.id }
    val fresh = songs.filterNot { it.id in alreadyShown }
    if (fresh.isEmpty()) return this

    val section = SearchSummary(title = JioSaavnSearch.SECTION_TITLE, items = fresh)
    return if (jioSaavnOnly) copy(summaries = listOf(section)) else copy(summaries = summaries + section)
}

/** Merges JioSaavn songs into the Songs filter, keeping the page's continuation for YouTube paging. */
suspend fun SearchResultPage.withJioSaavn(
    query: String,
    page: Int = 1,
): SearchResultPage {
    if (Settings.shared.searchSource == SEARCH_SOURCE_YTM) return this
    val songs = JioSaavnSearch.songs(query, page)
    if (songs.isEmpty()) return this

    val jioSaavnOnly = Settings.shared.searchSource == SEARCH_SOURCE_JIOSAAVN
    val alreadyShown = items.filterIsInstance<SongItem>().mapTo(mutableSetOf()) { it.id }
    val fresh = songs.filterNot { it.id in alreadyShown }
    if (fresh.isEmpty()) return this

    return if (jioSaavnOnly) copy(items = fresh, continuation = null) else copy(items = items + fresh)
}

/** Share link for a JioSaavn row; the perma URL is carried in [SongItem.endpointParams]. */
fun SongItem.jioSaavnShareUrl(): String = jioSaavnShareUrl(title, endpointParams)

/**
 * Share link built from just a title, for call sites that hold a UI model rather than a
 * [SongItem]. Falls back to a JioSaavn search URL because song ids are not linkable alone.
 */
fun jioSaavnShareUrl(
    title: String,
    permaUrl: String? = null,
): String {
    if (permaUrl != null && permaUrl.startsWith("https://")) return permaUrl
    val encoded = title.replace("%", "%25").replace(" ", "%20").replace("#", "%23").replace("&", "%26")
    return "https://www.jiosaavn.com/search/$encoded"
}
