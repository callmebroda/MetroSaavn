/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.metrolist.android.playback.LocalPlayerConnection
import com.metrolist.android.ui.menu.SongMenu
import com.metrolist.shared.jiosaavn.JioSaavnRepository
import com.metrolist.shared.jiosaavn.JioSaavnSearch
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.components.PopupContent
import com.metrolist.shared.ui.components.SongListItem
import com.metrolist.shared.ui.components.isLikedAsState
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.launch

/**
 * JioSaavn-only search. Rows are the same [SongListItem] the rest of the app uses and the
 * long-press menu is Metrolist's own [SongMenu], so a JioSaavn song behaves like any other.
 * Results also show up inside the normal Search screen; this screen is for browsing one
 * source on its own.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JioSaavnScreen(onNavigateBack: () -> Unit) {
    val repository = remember { JioSaavnRepository() }
    val scope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current
    val currentSong by playerConnection?.currentSong?.collectAsState() ?: remember { mutableStateOf(null) }
    val isPlaying by playerConnection?.isPlaying?.collectAsState() ?: remember { mutableStateOf(false) }

    var query by rememberSaveable { mutableStateOf("") }
    var submittedQuery by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showSongMenu by remember { mutableStateOf<SongItem?>(null) }

    fun runSearch(term: String) {
        val trimmed = term.trim()
        if (trimmed.isEmpty()) return
        submittedQuery = trimmed
        isLoading = true
        errorMessage = null
        scope.launch {
            val outcome = runCatching { repository.searchSongs(trimmed) }
            isLoading = false
            hasSearched = true
            outcome
                .onSuccess { songs ->
                    results = songs
                    if (songs.isEmpty()) errorMessage = "No JioSaavn results for \"$trimmed\"."
                }.onFailure {
                    results = emptyList()
                    errorMessage = "Could not reach JioSaavn. Check your connection and try again."
                }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("JioSaavn") },
                navigationIcon = { TextButton(onClick = onNavigateBack) { Text("Back") } },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search JioSaavn") },
                singleLine = true,
                leadingIcon = { Icon(MetrolistIcons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(onClick = { runSearch(query) }) { Text("Go") }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runSearch(query) }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            var includeInSearch by remember { mutableStateOf(Settings.shared.jioSaavnSearch) }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = includeInSearch,
                    onClick = {
                        includeInSearch = !includeInSearch
                        Settings.shared.jioSaavnSearch = includeInSearch
                    },
                    label = { Text(if (includeInSearch) "In YouTube search: On" else "In YouTube search: Off") },
                )
            }

            Text(
                text = "Streams at the highest JioSaavn bitrate (320 kbps). Nothing is downloaded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    isLoading && results.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }

                    errorMessage != null && results.isEmpty() -> {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }

                    !hasSearched -> {
                        Text(
                            text = "Search for a song, film or artist to play it from JioSaavn.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }

                    else -> {
                        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                            itemsIndexed(results, key = { _, song -> song.id }) { index, song ->
                                SongListItem(
                                    song = song,
                                    onClick = {
                                        playerConnection?.playQueue(
                                            songs = results,
                                            startIndex = index,
                                            queueTitle = "JioSaavn · $submittedQuery",
                                        )
                                    },
                                    onShowMenu = { showSongMenu = song },
                                    isCurrent = currentSong?.id == song.id,
                                    isPlaying = isPlaying,
                                    showThumbnail = true,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    PopupContent(showSongMenu) { selectedSong ->
        SongMenu(
            song = selectedSong,
            isLiked = SongLikeState.isLikedAsState(selectedSong.id),
            onDismiss = { showSongMenu = null },
            onPlayNext = { playerConnection?.addToQueue(selectedSong, playNext = true) },
            onAddToQueue = { playerConnection?.addToQueue(selectedSong) },
            onLike = { SongLikeState.toggleLike(selectedSong) },
        )
    }
}
