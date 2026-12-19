/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.jiosaavn

import com.metrolist.shared.model.AlbumTiny
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.SongItem

/** Song ids coming from JioSaavn carry this prefix so playback can route them away from YouTube. */
const val JIOSAAVN_ID_PREFIX: String = "jiosaavn:"

fun String.isJioSaavnSongId(): Boolean = startsWith(JIOSAAVN_ID_PREFIX, ignoreCase = true)

fun String.toJioSaavnSongId(): String = if (isJioSaavnSongId()) this else JIOSAAVN_ID_PREFIX + this

fun String.rawJioSaavnId(): String = if (isJioSaavnSongId()) substring(JIOSAAVN_ID_PREFIX.length) else this

class JioSaavnRepository {
    suspend fun searchSongs(
        query: String,
        limit: Int = 30,
        page: Int = 1,
    ): List<SongItem> = JioSaavnApi.search(query, limit, page).map { it.toSongItem() }

    suspend fun streamUrl(
        songId: String,
        bitrate: String = JioSaavnApi.BITRATE_320,
    ): String? = JioSaavnApi.getStreamUrl(songId.rawJioSaavnId(), bitrate)

    suspend fun home(): List<JioSaavnSection> = JioSaavnApi.home()

    suspend fun homeCollections(): List<JioSaavnCollectionRef> = JioSaavnApi.homeCollections()

    suspend fun homeShelves(
        maxShelves: Int = 10,
        playlistsToExpand: Int = 5,
    ): List<JioSaavnSection> = JioSaavnApi.homeShelves(maxShelves, playlistsToExpand)

    suspend fun collection(
        kind: CollectionKind,
        id: String,
    ): JioSaavnCollection? = JioSaavnApi.collection(kind, id)

    suspend fun songsPage(ids: List<String>): List<SongItem> = JioSaavnApi.songsPage(ids)

    suspend fun artistAlbums(artistId: String): List<JioSaavnCollectionRef> =
        JioSaavnApi.artistAlbums(artistId.rawJioSaavnId())

    suspend fun suggestions(query: String, limit: Int = 8): List<String> = JioSaavnApi.suggestions(query, limit)

    /**
     * Radio and autoplay. JioSaavn's station engine is what its own app uses, so it is tried
     * first; the older similar-songs endpoint is only a fallback.
     */
    suspend fun related(
        songId: String,
        limit: Int = 50,
    ) = JioSaavnApi.stationSongs(songId.rawJioSaavnId(), limit)
        .map { it.toSongItem() }
        .ifEmpty { JioSaavnApi.related(songId.rawJioSaavnId(), limit) }
}

internal fun JioSaavnSong.toSongItem(): SongItem {
    val info = moreInfo
    val primaryArtists = info?.artistMap?.primaryArtists.orEmpty().map { it.toArtistTiny() }
    val artists =
        primaryArtists.ifEmpty {
            listOfNotNull(
                info?.music?.takeIf { it.isNotBlank() }?.let { ArtistTiny(id = null, name = it.decodeEntities()) },
                subtitle?.takeIf { it.isNotBlank() }?.let { ArtistTiny(id = null, name = it.decodeEntities()) },
            )
        }

    return SongItem(
        id = id.toJioSaavnSongId(),
        title = title.decodeEntities(),
        thumbnail = image?.toHighResArtwork(),
        artists = artists,
        album =
            info
                ?.album
                ?.takeIf { it.isNotBlank() }
                ?.let { AlbumTiny(id = info.albumId?.takeIf { id -> id.isNotBlank() }?.let { id -> JIOSAAVN_ID_PREFIX + id }, name = it.decodeEntities()) },
        duration = info?.duration?.toDoubleOrNull()?.toLong(),
        isExplicit = explicitContent == "1",
        year = year?.toIntOrNull(),
        // Carries the JioSaavn perma URL so share links stay on the right service.
        endpointParams = permaUrl,
    )
}

private fun JioSaavnArtist.toArtistTiny(): ArtistTiny =
    ArtistTiny(
        // Prefixed: the app tells a JioSaavn artist from a YouTube one and opens the right page.
        id = id?.takeIf { it.isNotBlank() }?.let { JIOSAAVN_ID_PREFIX + it },
        name = name.decodeEntities(),
        thumbnail = image?.toHighResArtwork(),
    )

/** JioSaavn hands back 150x150 thumbnails; the same asset exists at 500x500. */
private fun String.toHighResArtwork(): String =
    replace("150x150", "500x500")
        .replace("50x50", "500x500")
        .replace("http://", "https://")

private fun String.decodeEntities(): String =
    replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .trim()
