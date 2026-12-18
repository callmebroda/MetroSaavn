/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * JioSaavn shelves for the app's Home screen, so browsing both sources is the default
 * experience rather than something hidden behind the search tab.
 */

package com.metrolist.shared.jiosaavn

import com.metrolist.shared.model.HomeSection
import kotlinx.coroutines.delay
import kotlin.time.Clock
import com.metrolist.shared.settings.SEARCH_SOURCE_YTM
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.utils.Logger

private const val TAG = "JioSaavnHome"

/** How many JioSaavn shelves the Home screen takes; the rest stay in the JioSaavn screen. */
private const val HOME_SECTION_LIMIT = 10

/** How long the shelves stay fresh; a Home refresh inside this window costs no network. */
private const val CACHE_TTL_MS = 15 * 60 * 1000L

/** Keeps the JioSaavn fetch out of the cold-start window entirely. */
private const val START_DELAY_MS = 1_500L

private var cachedSections: Pair<Long, List<HomeSection>>? = null

/** Shelf headers carrying this browseId open the full JioSaavn catalogue. */
const val JIOSAAVN_BROWSE_ID = "jiosaavn:catalog"

/**
 * JioSaavn shelves for Home, honouring the source selector:
 * "ytm" shows none, "all" and "jiosaavn" show them.
 */
suspend fun jioSaavnHomeSections(limit: Int = HOME_SECTION_LIMIT): List<HomeSection> {
    if (!Settings.shared.jioSaavnSearch || Settings.shared.searchSource == SEARCH_SOURCE_YTM) return emptyList()

    // Shelves are cached for a few minutes: opening Home repeatedly must not re-hit JioSaavn.
    val now = Clock.System.now().toEpochMilliseconds()
    cachedSections?.let { (at, shelves) ->
        if (now - at < CACHE_TTL_MS) return shelves
    }

    // Cold start: give the first frame and the first scroll room to settle before the burst.
    delay(START_DELAY_MS)

    return runCatching {
        JioSaavnRepository().homeShelves(maxShelves = limit).map { section ->
            HomeSection(
                title = section.title,
                items = section.songs,
                subtitle = "JioSaavn",
                browseId = JIOSAAVN_BROWSE_ID,
            )
        }
    }.onFailure { Logger.w(TAG, "home sections failed", it) }
        .getOrDefault(emptyList())
        .also { shelves ->
            if (shelves.isNotEmpty()) cachedSections = Clock.System.now().toEpochMilliseconds() to shelves
        }
}
