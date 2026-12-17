/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.jiosaavn

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class JioSaavnSearchResponse(
    val results: List<JioSaavnSong> = emptyList(),
)

@Serializable
internal data class JioSaavnSong(
    val id: String = "",
    val title: String = "",
    val subtitle: String? = null,
    @SerialName("header_desc") val headerDesc: String? = null,
    val type: String? = null,
    @SerialName("perma_url") val permaUrl: String? = null,
    val image: String? = null,
    val language: String? = null,
    val year: String? = null,
    @SerialName("explicit_content") val explicitContent: String? = null,
    @SerialName("more_info") val moreInfo: JioSaavnMoreInfo? = null,
)

@Serializable
internal data class JioSaavnMoreInfo(
    val music: String? = null,
    @SerialName("album_id") val albumId: String? = null,
    val album: String? = null,
    val label: String? = null,
    @SerialName("encrypted_media_url") val encryptedMediaUrl: String? = null,
    val duration: String? = null,
    val has_lyrics: String? = null,
    @SerialName("artistMap") val artistMap: JioSaavnArtistMap? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("320kbps") val threeTwentyKbps: String? = null,
)

@Serializable
internal data class JioSaavnArtistMap(
    @SerialName("primary_artists") val primaryArtists: List<JioSaavnArtist> = emptyList(),
    @SerialName("featured_artists") val featuredArtists: List<JioSaavnArtist> = emptyList(),
    val artists: List<JioSaavnArtist> = emptyList(),
)

@Serializable
internal data class JioSaavnArtist(
    val id: String? = null,
    val name: String = "",
    val role: String? = null,
    val image: String? = null,
)

/** One row of the JioSaavn home screen: a titled list of playable songs. */
data class JioSaavnSection(
    val title: String,
    val songs: List<com.metrolist.shared.model.SongItem>,
)
