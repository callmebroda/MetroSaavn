/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * A JioSaavn album, playlist or artist page. Opened from a row's artist/album link or from
 * the catalogue's charts, so JioSaavn links never land on an empty YouTube page.
 */

package com.metrolist.android.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.android.playback.LocalPlayerConnection
import com.metrolist.android.ui.menu.SongMenu
import com.metrolist.shared.jiosaavn.CollectionKind
import com.metrolist.shared.jiosaavn.JioSaavnCollection
import com.metrolist.shared.jiosaavn.JioSaavnRepository
import com.metrolist.shared.jiosaavn.rawJioSaavnId
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.components.PopupContent
import com.metrolist.shared.ui.components.SongListItem
import com.metrolist.shared.ui.components.isLikedAsState

/**
 * Loads one JioSaavn collection and plays it. [id] may arrive prefixed with `jiosaavn:`
 * because it comes straight from a row's artist or album link.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JioSaavnCollectionScreen(
    kind: CollectionKind,
    id: String,
    fallbackTitle: String = "",
    onNavigateBack: () -> Unit,
) {
    val repository = remember { JioSaavnRepository() }
    val playerConnection = LocalPlayerConnection.current
    val currentSong by playerConnection?.currentSong?.collectAsState() ?: remember { mutableStateOf(null) }
    val isPlaying by playerConnection?.isPlaying?.collectAsState() ?: remember { mutableStateOf(false) }

    var collection by remember { mutableStateOf<JioSaavnCollection?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var showSongMenu by remember { mutableStateOf<SongItem?>(null) }

    LaunchedEffect(kind, id) {
        loading = true
        failed = false
        runCatching { repository.collection(kind, id.rawJioSaavnId()) }
            .onSuccess { result ->
                collection = result
                failed = result == null || result.songs.isEmpty()
            }.onFailure { failed = true }
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(collection?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle.ifBlank { "JioSaavn" }) },
                navigationIcon = { TextButton(onClick = onNavigateBack) { Text("Back") } },
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                failed || collection == null -> {
                    Column(modifier = Modifier.align(Alignment.Center).padding(24.dp)) {
                        Text("Couldn't load this from JioSaavn.", style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onNavigateBack) { Text("Go back") }
                    }
                }

                else -> {
                    val songs = collection?.songs.orEmpty()
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                            SongListItem(
                                song = song,
                                onClick = {
                                    playerConnection?.playQueue(
                                        songs = songs,
                                        startIndex = index,
                                        queueTitle = "JioSaavn · ${collection?.title.orEmpty()}",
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
