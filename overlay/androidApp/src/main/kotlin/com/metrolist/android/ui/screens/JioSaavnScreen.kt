/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.android.playback.LocalPlayerConnection
import com.metrolist.shared.jiosaavn.JioSaavnRepository
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.launch

/**
 * Standalone JioSaavn search. Results are ordinary [SongItem]s whose ids carry the
 * `jiosaavn:` prefix, so the player routes them to the JioSaavn resolver.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JioSaavnScreen(onNavigateBack: () -> Unit) {
    val repository = remember { JioSaavnRepository() }
    val scope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current

    var query by rememberSaveable { mutableStateOf("") }
    var submittedQuery by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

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
                navigationIcon = {
                    TextButton(onClick = onNavigateBack) { Text("Back") }
                },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search JioSaavn") },
                singleLine = true,
                leadingIcon = {
                    Icon(MetrolistIcons.Outlined.Search, contentDescription = null)
                },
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

            Text(
                text = "Streams at the highest JioSaavn bitrate (320 kbps) and never downloads.",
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
                                JioSaavnRow(
                                    song = song,
                                    onClick = {
                                        playerConnection?.playQueue(
                                            songs = results,
                                            startIndex = index,
                                            queueTitle = "JioSaavn · $submittedQuery",
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JioSaavnRow(
    song: SongItem,
    onClick: () -> Unit,
) {
    ListItem(
        leadingContent = {
            AsyncImage(
                url = song.thumbnail,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)),
                contentDescription = null,
            )
        },
        headlineContent = {
            Text(
                text = song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = song.artists.joinToString(", ") { it.name }.ifBlank { song.album?.name.orEmpty() },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        trailingContent = {
            Text(
                text = song.duration?.let(::formatDuration).orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

private fun formatDuration(seconds: Long): String {
    if (seconds <= 0L) return ""
    val minutes = seconds / 60
    val remaining = seconds % 60
    return "$minutes:${remaining.toString().padStart(2, '0')}"
}
