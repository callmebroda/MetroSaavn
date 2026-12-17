/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Unofficial JioSaavn web API client. The endpoints used here are the same ones the
 * JioSaavn web player calls: a search call, a song details call that returns the
 * encrypted media URL, and a token call that turns that URL into a signed CDN URL.
 */

package com.metrolist.shared.jiosaavn

import com.metrolist.shared.network.createHttpClient
import com.metrolist.shared.utils.Logger
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal object JioSaavnApi {
    private const val TAG = "JioSaavnApi"
    private const val BASE_URL = "https://www.jiosaavn.com/api.php"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    /** Highest bitrate JioSaavn serves to the web client. */
    private const val PREFERRED_BITRATE = "320"

    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    private val client = createHttpClient()

    suspend fun search(
        query: String,
        limit: Int = 30,
    ): List<JioSaavnSong> =
        runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "search.getResults")
                        parameter("_format", "json")
                        parameter("_marker", "0")
                        parameter("api_version", "4")
                        parameter("ctx", "android")
                        parameter("q", query)
                        parameter("n", limit.toString())
                        parameter("p", "1")
                        header("User-Agent", USER_AGENT)
                        header("Accept", "application/json, text/plain, */*")
                        header("Referer", "https://www.jiosaavn.com/")
                        header("Accept-Language", "en-IN,en;q=0.9")
                    }.bodyAsText()
            json.decodeFromString<JioSaavnSearchResponse>(body).results.filter { it.id.isNotBlank() }
        }.getOrElse {
            Logger.e(TAG, "search failed for '$query'", it)
            emptyList()
        }

    suspend fun getSongDetails(songId: String): JioSaavnSong? =
        runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "song.getDetails")
                        parameter("cc", "in")
                        parameter("_marker", "0")
                        parameter("_format", "json")
                        parameter("api_version", "4")
                        parameter("ctx", "android")
                        parameter("pids", songId)
                        header("User-Agent", USER_AGENT)
                    }.bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            val songObject: JsonObject? =
                root[songId]?.jsonObject
                    ?: root.values.firstOrNull()?.jsonObject
            songObject?.let { json.decodeFromJsonElement<JioSaavnSong>(it) }
        }.getOrElse {
            Logger.e(TAG, "song details failed for '$songId'", it)
            null
        }

    /**
     * Resolves a signed, direct-playable CDN URL at the highest bitrate the service offers.
     * Returns null when the service refuses the request (geo block, removed track, token change).
     */
    suspend fun getStreamUrl(songId: String): String? {
        val details = getSongDetails(songId) ?: return null
        val encryptedUrl = details.moreInfo?.encryptedMediaUrl?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "song.generateAuthToken")
                        parameter("url", encryptedUrl)
                        parameter("bitrate", PREFERRED_BITRATE)
                        parameter("api_version", "4")
                        parameter("_format", "json")
                        parameter("ctx", "web6dot0")
                        parameter("_marker", "0")
                        header("User-Agent", USER_AGENT)
                    }.bodyAsText()
            val authUrl =
                json
                    .parseToJsonElement(body)
                    .jsonObject["auth_url"]
                    ?.jsonPrimitive
                    ?.contentOrNull
                    ?.replace("\\/", "/")
                    ?.takeIf { it.isNotBlank() }
            authUrl?.let(::normalizeCdnUrl)
        }.getOrElse {
            Logger.e(TAG, "auth token failed for '$songId'", it)
            null
        }
    }

    /** Older tokens come back on the 96 kbps "web" path; the aac host serves the full bitrate file. */
    private fun normalizeCdnUrl(url: String): String =
        if (url.contains("_web")) url.replaceFirst("web", "aac") else url
}
