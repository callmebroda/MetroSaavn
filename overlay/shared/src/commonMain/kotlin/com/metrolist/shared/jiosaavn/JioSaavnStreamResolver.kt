/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Playback router: songs whose id carries [JIOSAAVN_ID_PREFIX] are resolved against
 * JioSaavn, everything else is handed to the regular YouTube resolver untouched.
 */

package com.metrolist.shared.jiosaavn

import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playback.PlaybackFailureCategory
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.utils.Logger
import com.metrolist.shared.youtube.playback.PlaybackNetworkState
import com.metrolist.shared.youtube.playback.PlaybackResource
import com.metrolist.shared.youtube.playback.StreamResolver

class JioSaavnStreamResolver(
    private val delegate: StreamResolver,
    private val repository: JioSaavnRepository,
) : StreamResolver {
    override suspend fun resolve(
        videoId: String,
        hints: ContentHints,
        audioQuality: AudioQuality,
        sourceSong: SongItem?,
    ): PlaybackResource =
        if (videoId.isJioSaavnSongId()) {
            jioSaavnResource(videoId)
                ?: delegate.resolve(videoId, hints, audioQuality, sourceSong)
        } else {
            delegate.resolve(videoId, hints, audioQuality, sourceSong)
        }

    override suspend fun refresh(
        videoId: String,
        hints: ContentHints,
        audioQuality: AudioQuality,
        sourceSong: SongItem?,
    ): PlaybackResource =
        if (videoId.isJioSaavnSongId()) {
            jioSaavnResource(videoId)
                ?: delegate.refresh(videoId, hints, audioQuality, sourceSong)
        } else {
            delegate.refresh(videoId, hints, audioQuality, sourceSong)
        }

    override suspend fun resolveRemote(
        videoId: String,
        hints: ContentHints,
        audioQuality: AudioQuality,
        sourceSong: SongItem?,
        refresh: Boolean,
        excludedProfiles: Set<String>,
    ): PlaybackResource =
        if (videoId.isJioSaavnSongId()) {
            jioSaavnResource(videoId)
                ?: delegate.resolveRemote(videoId, hints, audioQuality, sourceSong, refresh, excludedProfiles)
        } else {
            delegate.resolveRemote(videoId, hints, audioQuality, sourceSong, refresh, excludedProfiles)
        }

    private suspend fun jioSaavnResource(videoId: String): PlaybackResource? {
        val bitrate = Settings.shared.jioSaavnQuality.ifBlank { JioSaavnApi.BITRATE_320 }
        val url =
            runCatching { repository.streamUrl(videoId, bitrate) }
                .onFailure { Logger.e(TAG, "stream resolution failed for $videoId", it) }
                .getOrNull()
                ?: return null

        return PlaybackResource(
            videoId = videoId,
            url = url,
            // The JioSaavn CDN answers 403 to anything without a jiosaavn.com referer.
            headers =
                mapOf(
                    "Referer" to JioSaavnApi.CDN_REFERER,
                    "User-Agent" to "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
                    "Accept" to "*/*",
                ),
            loudnessDb = null,
            expiresAt = null,
            mimeType = "audio/mp4",
            bitrate = bitrate.toIntOrNull()?.times(1000),
            clientName = CLIENT_NAME,
            profileId = CLIENT_NAME,
            // The CDN serves plain range requests; no bounded-range contract is needed.
            requireBoundedRange = false,
            useRangeChunks = false,
        )
    }

    override suspend fun prewarm() = delegate.prewarm()

    override suspend fun clearPlaybackFailures(videoId: String) = delegate.clearPlaybackFailures(videoId)

    override suspend fun invalidateNetworkScope(state: PlaybackNetworkState) = delegate.invalidateNetworkScope(state)

    override suspend fun resetExtractionBackoff() = delegate.resetExtractionBackoff()

    override suspend fun invalidateAttestation() = delegate.invalidateAttestation()

    override suspend fun refreshPlayerConfigAfterStreamRejection(): Boolean = delegate.refreshPlayerConfigAfterStreamRejection()

    override suspend fun close() = delegate.close()

    override suspend fun reportPlaybackFailure(
        videoId: String,
        clientName: String?,
        responseCode: Int?,
        profileId: String?,
        hints: ContentHints,
        category: PlaybackFailureCategory,
    ) {
        if (!videoId.isJioSaavnSongId()) {
            delegate.reportPlaybackFailure(videoId, clientName, responseCode, profileId, hints, category)
        }
    }

    override suspend fun reportPlaybackSuccess(
        profileId: String?,
        hints: ContentHints,
    ) = delegate.reportPlaybackSuccess(profileId, hints)

    private companion object {
        const val TAG = "JioSaavnResolver"
        const val CLIENT_NAME = "jiosaavn"
    }
}
