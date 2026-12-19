/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.metrolist.shared.jiosaavn.JioSaavnCollection
import com.metrolist.shared.jiosaavn.JioSaavnCollectionRef
import com.metrolist.shared.jiosaavn.JioSaavnRepository
import com.metrolist.shared.jiosaavn.JioSaavnSection
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.components.PopupContent
import com.metrolist.shared.ui.components.SongListItem
import com.metrolist.shared.ui.components.isLikedAsState
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.launch

/**
 * The JioSaavn source on its own: browse home (trending, new releases, charts and playlists),
 * album/playlist pages opened from those charts, search, and a working quality picker.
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
    var sections by remember { mutableStateOf<List<JioSaavnSection>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchOpen by remember { mutableStateOf(false) }
    var collections by remember { mutableStateOf<List<JioSaavnCollectionRef>>(emptyList()) }
    var detail by remember { mutableStateOf<JioSaavnCollection?>(null) }
    var loadingDetail by remember { mutableStateOf(false) }
    var detailError by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isLoadingHome by remember { mutableStateOf(true) }
    var hasSearched by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showSongMenu by remember { mutableStateOf<SongItem?>(null) }
    var quality by remember { mutableStateOf(Settings.shared.jioSaavnQuality) }
    var includeInSearch by remember { mutableStateOf(Settings.shared.jioSaavnSearch) }

    // Suggestions come from JioSaavn's autocomplete; nothing is shown when it returns nothing.
    LaunchedEffect(query) {
        suggestions =
            if (query.trim().length >= 2 && !hasSearched) {
                runCatching { repository.suggestions(query.trim()) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
    }

    LaunchedEffect(Unit) {
        isLoadingHome = true
        runCatching { repository.home() }
            .onSuccess { sections = it.filter { section -> section.songs.isNotEmpty() } }
        runCatching { repository.homeCollections() }
            .onSuccess { collections = it }

        isLoadingHome = false
    }

    fun openCollection(ref: JioSaavnCollectionRef) {
        loadingDetail = true
        detailError = null
        scope.launch {
            val outcome = runCatching { repository.collection(ref.kind, ref.id) }
            loadingDetail = false
            outcome
                .onSuccess { collection ->
                    if (collection == null || collection.songs.isEmpty()) {
                        detailError = "Could not open \"${ref.title}\"."
                    } else {
                        detail = collection
                    }
                }.onFailure { detailError = "Could not open \"${ref.title}\"." }
        }
    }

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

    fun play(list: List<SongItem>, index: Int, title: String) {
        playerConnection?.playQueue(songs = list, startIndex = index, queueTitle = title)
    }

    val title =
        when {
            detail != null -> detail?.title.orEmpty()
            hasSearched -> "JioSaavn · search"
            else -> "JioSaavn"
        }
    val backLabel =
        when {
            detail != null -> "Back"
            hasSearched -> "Home"
            else -> "Back"
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                actions = {
                    IconButton(onClick = { searchOpen = !searchOpen }) {
                        Icon(MetrolistIcons.Outlined.Search, contentDescription = "Search JioSaavn")
                    }
                },
                navigationIcon = {
                    TextButton(
                        onClick = {
                            when {
                                detail != null -> {
                                    detail = null
                                    detailError = null
                                }

                                hasSearched -> {
                                    hasSearched = false
                                    query = ""
                                    submittedQuery = ""
                                    results = emptyList()
                                    errorMessage = null
                                }

                                else -> onNavigateBack()
                            }
                        },
                    ) { Text(backLabel) }
                },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            // Browse first, like the service's own app: search is one tap away, not the page.
            if (searchOpen || hasSearched) {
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
            }

            if (suggestions.isNotEmpty() && !hasSearched) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(suggestions, key = { it }) { suggestion ->
                        AssistChip(
                            onClick = {
                                query = suggestion
                                runSearch(suggestion)
                            },
                            label = { Text(suggestion) },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf("96", "160", "320").forEach { option ->
                    FilterChip(
                        selected = quality == option,
                        onClick = {
                            quality = option
                            Settings.shared.jioSaavnQuality = option
                        },
                        label = { Text("$option kbps") },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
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

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    loadingDetail -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                    detailError != null -> {
                        Text(
                            text = detailError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }

                    detail != null -> {
                        val songs = detail?.songs.orEmpty()
                        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                            itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                                SongListItem(
                                    song = song,
                                    onClick = { play(songs, index, "JioSaavn · ${detail?.title.orEmpty()}") },
                                    onShowMenu = { showSongMenu = song },
                                    isCurrent = currentSong?.id == song.id,
                                    isPlaying = isPlaying,
                                    showThumbnail = true,
                                )
                            }
                        }
                    }

                    isLoading && results.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }

                    hasSearched && errorMessage != null && results.isEmpty() -> {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }

                    hasSearched -> {
                        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                            itemsIndexed(results, key = { _, song -> song.id }) { index, song ->
                                SongListItem(
                                    song = song,
                                    onClick = { play(results, index, "JioSaavn · $submittedQuery") },
                                    onShowMenu = { showSongMenu = song },
                                    isCurrent = currentSong?.id == song.id,
                                    isPlaying = isPlaying,
                                    showThumbnail = true,
                                )
                            }
                        }
                    }

                    isLoadingHome -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                    else -> {
                        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                            if (collections.isNotEmpty()) {
                                item(key = "browse-header") {
                                    Text(
                                        text = "Charts and playlists",
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                                    )
                                }
                                item(key = "browse-row") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(collections, key = { it.id }) { ref ->
                                            AssistChip(
                                                onClick = { openCollection(ref) },
                                                label = { Text(ref.title) },
                                            )
                                        }
                                    }
                                }
                            }

                            sections.forEach { section ->
                                item(key = "header-${section.title}") {
                                    Text(
                                        text = section.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                                    )
                                }
                                itemsIndexed(
                                    section.songs,
                                    key = { _, song -> "${section.title}-${song.id}" },
                                ) { index, song ->
                                    SongListItem(
                                        song = song,
                                        onClick = { play(section.songs, index, "JioSaavn · ${section.title}") },
                                        onShowMenu = { showSongMenu = song },
                                        isCurrent = currentSong?.id == song.id,
                                        isPlaying = isPlaying,
                                        showThumbnail = true,
                                    )
                                }
                                item(key = "gap-${section.title}") {
                                    Box(Modifier.height(8.dp))
                                }
                            }

                            if (collections.isEmpty() && sections.isEmpty()) {
                                item(key = "empty") {
                                    Text(
                                        text = "Nothing to show from JioSaavn right now. Search above.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(24.dp),
                                    )
                                }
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
