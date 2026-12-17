/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Music-source chips shown under the search bar: All sources / YouTube Music / JioSaavn.
 * The choice is persisted in [Settings.searchSource] and honoured by the search merge.
 */

package com.metrolist.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.shared.settings.SEARCH_SOURCE_ALL
import com.metrolist.shared.settings.SEARCH_SOURCE_JIOSAAVN
import com.metrolist.shared.settings.SEARCH_SOURCE_YTM
import com.metrolist.shared.settings.Settings

@Composable
fun MusicSourceSelector(
    onSourceChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by remember { mutableStateOf(Settings.shared.searchSource) }

    fun select(source: String) {
        if (selected == source) return
        selected = source
        Settings.shared.searchSource = source
        // Turning JioSaavn on from the chips should also make the source available.
        if (source != SEARCH_SOURCE_YTM) Settings.shared.jioSaavnSearch = true
        onSourceChanged()
    }

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == SEARCH_SOURCE_ALL,
            onClick = { select(SEARCH_SOURCE_ALL) },
            label = { Text("All sources") },
        )
        FilterChip(
            selected = selected == SEARCH_SOURCE_YTM,
            onClick = { select(SEARCH_SOURCE_YTM) },
            label = { Text("YouTube Music") },
        )
        FilterChip(
            selected = selected == SEARCH_SOURCE_JIOSAAVN,
            onClick = { select(SEARCH_SOURCE_JIOSAAVN) },
            label = { Text("JioSaavn") },
        )
    }
}
