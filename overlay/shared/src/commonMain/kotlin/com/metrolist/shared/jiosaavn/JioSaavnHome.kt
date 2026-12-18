/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * JioSaavn shelves for the app's Home screen, so browsing both sources is the default
 * experience rather than something hidden behind the search tab.
 */

package com.metrolist.shared.jiosaavn

import com.metrolist.shared.model.HomeSection
import com.metrolist.shared.settings.SEARCH_SOURCE_YTM
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.utils.Logger

private const val TAG = "JioSaavnHome"

/** How many JioSaavn shelves the Home screen takes; the rest stay in the JioSaavn screen. */
private const val HOME_SECTION_LIMIT = 10

/** Shelf headers carrying this browseId open the full JioSaavn catalogue. */
const val JIOSAAVN_BROWSE_ID = "jiosaavn:catalog"

/**
 * JioSaavn shelves for Home, honouring the source selector:
 * "ytm" shows none, "all" and "jiosaavn" show them.
 */
suspend fun jioSaavnHomeSections(limit: Int = HOME_SECTION_LIMIT): List<HomeSection> {
    if (!Settings.shared.jioSaavnSearch || Settings.shared.searchSource == SEARCH_SOURCE_YTM) return emptyList()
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
}
