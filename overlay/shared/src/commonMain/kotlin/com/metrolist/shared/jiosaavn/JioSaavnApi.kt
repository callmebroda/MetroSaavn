/**
 * MetroSaavn - JioSaavn streaming support for Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Unofficial JioSaavn web API client. The endpoints used here are the same ones the
 * JioSaavn web player calls: a search call, a song details call that returns the
 * encrypted media URL, and a token call that turns that URL into a signed CDN URL.
 */

package com.metrolist.shared.jiosaavn

import com.metrolist.shared.settings.Settings
import io.ktor.client.request.HttpRequestBuilder
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import com.metrolist.shared.network.createHttpClient
import com.metrolist.shared.utils.Logger
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal object JioSaavnApi {
    private const val TAG = "JioSaavnApi"

    /** Albums and playlists can be long; this keeps one request from ballooning. */
    private const val MAX_SONGS_PER_COLLECTION = 200

    /** Rows fetched per request; the rest arrive as the user scrolls. */
    const val COLLECTION_PAGE_SIZE = 50

    /** How many songs one station batch returns. */
    const val STATION_BATCH = 50
    private const val BASE_URL = "https://www.jiosaavn.com/api.php"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    /** Bitrates JioSaavn serves; the app exposes 96/160/320 in the quality picker. */
    const val BITRATE_96 = "96"
    const val BITRATE_160 = "160"
    const val BITRATE_320 = "320"

    /** The CDN refuses requests without a JioSaavn referer (Akamai 403), so playback needs both. */
    const val CDN_REFERER = "https://www.jiosaavn.com/"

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
        page: Int = 1,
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
                        parameter("p", page.toString())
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
                        applyRegion()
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
    suspend fun getStreamUrl(
        songId: String,
        bitrate: String = BITRATE_320,
    ): String? {
        val details = getSongDetails(songId) ?: return null
        val encryptedUrl = details.moreInfo?.encryptedMediaUrl?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "song.generateAuthToken")
                        parameter("url", encryptedUrl)
                        parameter("bitrate", bitrate)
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

    /**
     * Charts, top playlists and new albums from the same launch payload, as tappable
     * collection references. Their tracks are fetched only when one is opened.
     */
    suspend fun homeCollections(limit: Int = 20): List<JioSaavnCollectionRef> =
        runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "webapi.getLaunchData")
                        parameter("_format", "json")
                        parameter("_marker", "0")
                        parameter("api_version", "4")
                        parameter("ctx", "android")
                        applyRegion()
                        header("User-Agent", USER_AGENT)
                        header("Referer", CDN_REFERER)
                    }.bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            buildList {
                for (key in listOf("charts", "top_playlists", "new_albums")) {
                    val array = root[key] as? JsonArray ?: continue
                    for (element in array) {
                        val obj = element as? JsonObject ?: continue
                        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                        val kind =
                            when (obj["type"]?.jsonPrimitive?.contentOrNull) {
                                "playlist" -> CollectionKind.PLAYLIST
                                "album" -> CollectionKind.ALBUM
                                else -> continue
                            }
                        add(JioSaavnCollectionRef(title = title.decodeHtml(), kind = kind, id = id))
                    }
                }
            }.distinctBy { it.id }.take(limit)
        }.getOrElse {
            Logger.e(TAG, "home collections failed", it)
            emptyList()
        }

    private fun String.decodeHtml(): String =
        replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")

    /**
     * Home sections for browsing: JioSaavn's launch payload is a map of lists (new_trending,
     * new_albums, charts, ...). Any list whose entries are playable songs becomes a section,
     * so new keys upstream adds show up without a code change.
     */
    suspend fun home(limitPerSection: Int = 50): List<JioSaavnSection> =
        runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "webapi.getLaunchData")
                        parameter("_format", "json")
                        parameter("_marker", "0")
                        parameter("api_version", "4")
                        parameter("ctx", "android")
                        applyRegion()
                        header("User-Agent", USER_AGENT)
                        header("Accept", "application/json, text/plain, */*")
                        header("Referer", CDN_REFERER)
                    }.bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            buildList {
                for ((key, value) in root) {
                    val array = value as? JsonArray ?: continue
                    val songs =
                        array.mapNotNull { element ->
                            val obj = element as? JsonObject ?: return@mapNotNull null
                            val song = runCatching { json.decodeFromJsonElement<JioSaavnSong>(obj) }.getOrNull()
                            song?.takeIf { it.type == "song" && it.id.isNotBlank() }
                        }
                    if (songs.size >= 4) {
                        add(JioSaavnSection(title = sectionTitle(key), songs = songs.take(limitPerSection).map { it.toSongItem() }))
                    }
                }
            }
        }.getOrElse {
            Logger.e(TAG, "home failed", it)
            emptyList()
        }

    /** Songs of an album, playlist or artist top-songs page, in one shape. */
    suspend fun collection(
        kind: CollectionKind,
        id: String,
    ): JioSaavnCollection? =
        runCatching {
            val (call, param) =
                when (kind) {
                    CollectionKind.ALBUM -> "content.getAlbumDetails" to ("albumid" to id)
                    CollectionKind.PLAYLIST -> "playlist.getDetails" to ("listid" to id)
                    CollectionKind.ARTIST -> "artist.getArtistPageDetails" to ("artistId" to id)
                }
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", call)
                        parameter(param.first, param.second)
                        parameter("api_version", "4")
                        parameter("_format", "json")
                        parameter("ctx", "web6dot0")
                        parameter("_marker", "0")
                        header("User-Agent", USER_AGENT)
                        header("Referer", CDN_REFERER)
                    }.bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            val songs =
                when (kind) {
                    // The artist page only carries ~10 top songs; the rest live behind this call.
                    CollectionKind.ARTIST -> songsIn(root) + artistMoreSongs(id)
                    // Album and playlist payloads list ids in `list`; fetch details when the
                    // modules scan comes back short.
                    else -> songsIn(root).let { if (it.size >= 2) it else songsByIds(root["list"]) }
                }.distinctBy { it.id }
            if (songs.isEmpty()) return@runCatching null
            val title =
                (root["title"] ?: root["name"] ?: root["listname"])
                    ?.jsonPrimitive
                    ?.contentOrNull
                    ?.takeIf { it.isNotBlank() }
                    ?: kind.name.lowercase().replaceFirstChar { it.uppercase() }
            val loaded = songs.take(COLLECTION_PAGE_SIZE)
            JioSaavnCollection(
                title = title,
                songs = loaded.map { it.toSongItem() },
                remainingIds = songs.drop(COLLECTION_PAGE_SIZE).map { it.id },
            )
        }.getOrElse {
            Logger.e(TAG, "collection ${kind.name} failed for $id", it)
            null
        }

    /** Search suggestions; the probe confirmed songs.data[] carries the titles. */
    suspend fun suggestions(
        query: String,
        limit: Int = 8,
    ): List<String> =
        runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "autocomplete.get")
                        parameter("_format", "json")
                        parameter("_marker", "0")
                        applyRegion()
                        parameter("query", query)
                        header("User-Agent", USER_AGENT)
                        header("Referer", CDN_REFERER)
                    }.bodyAsText()
            val songs = json.parseToJsonElement(body).jsonObject["songs"]?.jsonObject ?: return@runCatching emptyList()
            val data = songs["data"] as? JsonArray ?: return@runCatching emptyList()
            data.mapNotNull { element ->
                (element as? JsonObject)?.get("title")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            }.distinct().take(limit)
        }.getOrElse { emptyList() }

    /** JioSaavn's own "similar songs" feed, used to build a radio queue. */
    suspend fun related(
        songId: String,
        limit: Int = 25,
    ): List<com.metrolist.shared.model.SongItem> =
        runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "song.getRelatedSongs")
                        parameter("pid", songId)
                        parameter("api_version", "4")
                        parameter("_format", "json")
                        parameter("ctx", "web6dot0")
                        parameter("_marker", "0")
                        header("User-Agent", USER_AGENT)
                        header("Referer", CDN_REFERER)
                    }.bodyAsText()
            val related = songsIn(json.parseToJsonElement(body).jsonObject)
            if (related.isNotEmpty()) {
                related.take(limit).map { it.toSongItem() }
            } else {
                // The similar-songs feed is not always populated; a title/artist search gives
                // the queue something genuinely related instead of nothing at all.
                similarBySearch(songId, limit)
            }
        }.getOrElse {
            Logger.e(TAG, "related failed for $songId", it)
            emptyList()
        }

    /**
     * JioSaavn's own recommendation engine, the same one its app uses: create a station seeded
     * by the song, then read songs off it. This returns genuinely related tracks, not remixes of
     * the seed the way song.getRelatedSongs does.
     *
     * The entity id must be a JSON array of the id, and the call runs in the android context —
     * both taken from Echo Music's JioSaavn extension, which is the reference that works.
     */
    suspend fun stationSongs(
        songId: String,
        limit: Int = STATION_BATCH,
    ): List<JioSaavnSong> {
        val stationId = createStation(songId) ?: return emptyList()
        return runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "webradio.getSong")
                        parameter("stationid", stationId)
                        parameter("k", limit.toString())
                        parameter("api_version", "4")
                        parameter("_format", "json")
                        parameter("_marker", "0")
                        parameter("ctx", "android")
                        header("User-Agent", USER_AGENT)
                        header("Referer", CDN_REFERER)
                    }.bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            root.entries
                .filter { it.key != "stationid" }
                .mapNotNull { (_, value) ->
                    val song = (value as? JsonObject)?.get("song") as? JsonObject ?: return@mapNotNull null
                    runCatching { json.decodeFromJsonElement<JioSaavnSong>(song) }.getOrNull()
                }.filter { it.id.isNotBlank() && it.type != null && it.type == "song" }
                .distinctBy { it.id }
                .take(limit)
        }.getOrElse {
            Logger.w(TAG, "station songs failed for $songId", it)
            emptyList()
        }
    }

    private suspend fun createStation(songId: String): String? =
        runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "webradio.createEntityStation")
                        // JSON array of the id, exactly as the reference implementation sends it.
                        parameter("entity_id", "[\"$songId\"]")
                        parameter("entity_type", "queue")
                        parameter("api_version", "4")
                        parameter("_format", "json")
                        parameter("_marker", "0")
                        parameter("ctx", "android")
                        header("User-Agent", USER_AGENT)
                        header("Referer", CDN_REFERER)
                    }.bodyAsText()
            json.parseToJsonElement(body).jsonObject["stationid"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }.getOrNull()

    /**
     * content.getTrending carries extra song lists the launch payload does not, which is why the
     * catalogue looked thin. Scanned tolerantly, so an unexpected shape simply adds nothing.
     */
    suspend fun trendingSections(limit: Int = 8): List<JioSaavnSection> =
        runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "content.getTrending")
                        parameter("api_version", "4")
                        parameter("_format", "json")
                        parameter("_marker", "0")
                        parameter("ctx", "web6dot0")
                        applyRegion()
                        header("User-Agent", USER_AGENT)
                        header("Referer", CDN_REFERER)
                    }.bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            buildList {
                for ((key, value) in root) {
                    val songs = songsIn(value as? JsonObject ?: continue)
                    if (songs.size >= 4) add(JioSaavnSection(title = sectionTitle(key), songs = songs.map { it.toSongItem() }))
                }
            }.distinctBy { it.title }.take(limit)
        }.getOrElse { emptyList() }

    /** Loads one more page of a collection by track id, for infinite scroll. */
    suspend fun songsPage(ids: List<String>): List<com.metrolist.shared.model.SongItem> =
        songsByIds(kotlinx.serialization.json.JsonPrimitive(ids.take(COLLECTION_PAGE_SIZE).joinToString(",")))
            .map { it.toSongItem() }

    /** The artist's albums, as tappable references for the artist page. */
    suspend fun artistAlbums(
        artistId: String,
        limit: Int = 30,
    ): List<JioSaavnCollectionRef> =
        runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "artist.getArtistMoreAlbum")
                        parameter("artistId", artistId)
                        parameter("api_version", "4")
                        parameter("_format", "json")
                        parameter("ctx", "web6dot0")
                        parameter("_marker", "0")
                        header("User-Agent", USER_AGENT)
                        header("Referer", CDN_REFERER)
                    }.bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            buildList {
                fun scan(element: kotlinx.serialization.json.JsonElement) {
                    when (element) {
                        is JsonArray ->
                            element.forEach { child ->
                                val obj = child as? JsonObject ?: return@forEach
                                val id = obj["albumid"]?.jsonPrimitive?.contentOrNull
                                    ?: obj["id"]?.jsonPrimitive?.contentOrNull
                                val title = obj["title"]?.jsonPrimitive?.contentOrNull
                                    ?: obj["name"]?.jsonPrimitive?.contentOrNull
                                if (!id.isNullOrBlank() && !title.isNullOrBlank()) {
                                    add(JioSaavnCollectionRef(title = title.decodeHtml(), kind = CollectionKind.ALBUM, id = id))
                                } else {
                                    scan(obj)
                                }
                            }

                        is JsonObject -> element.values.forEach(::scan)
                        else -> Unit
                    }
                }
                scan(root)
            }.distinctBy { it.id }.take(limit)
        }.getOrElse {
            Logger.w(TAG, "artist albums failed for $artistId", it)
            emptyList()
        }

    /** The artist's remaining songs; the page itself stops at ten. */
    private suspend fun artistMoreSongs(artistId: String): List<JioSaavnSong> =
        runCatching {
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "artist.getArtistMoreSong")
                        parameter("artistId", artistId)
                        parameter("api_version", "4")
                        parameter("_format", "json")
                        parameter("ctx", "web6dot0")
                        parameter("_marker", "0")
                        header("User-Agent", USER_AGENT)
                        header("Referer", CDN_REFERER)
                    }.bodyAsText()
            songsIn(json.parseToJsonElement(body).jsonObject)
        }.getOrElse { emptyList() }

    /** Album and playlist payloads keep their track ids in a comma-separated `list`. */
    private suspend fun songsByIds(list: kotlinx.serialization.json.JsonElement?): List<JioSaavnSong> {
        val ids =
            list?.jsonPrimitive?.contentOrNull
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.take(MAX_SONGS_PER_COLLECTION)
                .orEmpty()
        if (ids.isEmpty()) return emptyList()
        return runCatching {
            // song.getDetails accepts several pids at once, so this is one request, not N.
            val body =
                client
                    .get(BASE_URL) {
                        parameter("__call", "song.getDetails")
                        parameter("pids", ids.joinToString(","))
                        parameter("api_version", "4")
                        parameter("_format", "json")
                        parameter("ctx", "web6dot0")
                        parameter("_marker", "0")
                        header("User-Agent", USER_AGENT)
                        header("Referer", CDN_REFERER)
                    }.bodyAsText()
            songsIn(json.parseToJsonElement(body).jsonObject)
        }.getOrElse {
            Logger.w(TAG, "song details by id failed", it)
            emptyList()
        }
    }

    /** Last-resort "similar": search the song's own title and artist, minus the seed itself. */
    private suspend fun similarBySearch(
        songId: String,
        limit: Int,
    ): List<com.metrolist.shared.model.SongItem> {
        val details = getSongDetails(songId) ?: return emptyList()
        val artist = details.moreInfo?.artistMap?.primaryArtists?.firstOrNull()?.name ?: details.moreInfo?.music.orEmpty()
        val query = listOf(details.title, artist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return emptyList()
        return search(query, limit = limit + 1)
            .filter { it.id != songId }
            .take(limit)
            .map { it.toSongItem() }
    }

    /** Every song object found in a payload, whatever key it sits under. */
    private fun songsIn(root: JsonObject): List<JioSaavnSong> =
        buildList {
            fun scan(element: kotlinx.serialization.json.JsonElement) {
                when (element) {
                    is JsonArray ->
                        element.forEach { child ->
                            val obj = child as? JsonObject
                            if (obj != null) {
                                val song = runCatching { json.decodeFromJsonElement<JioSaavnSong>(obj) }.getOrNull()
                                // Album and playlist payloads list songs under `modules` without a
                                // type field, so accept those too; playlists/albums never carry more_info.
                                val looksLikeSong =
                                    song != null &&
                                        song.id.isNotBlank() &&
                                        (song.type == "song" || (song.type == null && song.moreInfo != null))
                                if (looksLikeSong) {
                                    add(song!!)
                                } else {
                                    scan(obj)
                                }
                            }
                        }

                    is JsonObject -> element.values.forEach(::scan)
                    else -> Unit
                }
            }
            root.values.forEach(::scan)
        }.distinctBy { it.id }

    /**
     * Home shelves for the app's Home screen: the song sections from the launch payload plus a
     * handful of charts and playlists expanded into their tracks, so JioSaavn gets the same
     * variety of shelves YouTube Music shows.
     */
    suspend fun homeShelves(
        maxShelves: Int = 10,
        playlistsToExpand: Int = 8,
        songsPerShelf: Int = 50,
    ): List<JioSaavnSection> =
        coroutineScope {
            val base = home(limitPerSection = songsPerShelf)
            val refs = homeCollections(limit = playlistsToExpand)
            val expanded =
                refs
                    .map { ref ->
                        async {
                            collection(ref.kind, ref.id)?.let { it.title to it.songs.take(songsPerShelf) }
                        }
                    }.awaitAll()
                    .filterNotNull()
                    .map { (title, songs) -> JioSaavnSection(title = title, songs = songs) }
            (base + trendingSections() + expanded)
                .filter { it.songs.isNotEmpty() }
                .distinctBy { it.title }
                .take(maxShelves)
        }

    /**
     * Country is the user's content region when they have picked one. When it is "SYSTEM" we send
     * nothing and let JioSaavn use its own default, rather than baking in a taste of our own.
     */
    private fun HttpRequestBuilder.applyRegion() {
        val country = Settings.shared.contentCountry
        if (country.isNotBlank() && !country.equals("SYSTEM", ignoreCase = true)) {
            parameter("cc", country.lowercase())
        }
    }

    private fun sectionTitle(key: String): String =
        when (key) {
            "new_trending" -> "Trending now"
            "new_albums" -> "New releases"
            "charts" -> "Charts"
            "artist_recos" -> "Because you listen"
            "top_playlists" -> "Top playlists"
            "featured_playlists" -> "Featured playlists"
            "radio" -> "Radio stations"
            else -> key.replace('_', ' ').replaceFirstChar { it.uppercase() }
        }

    /** Older tokens come back on the 96 kbps "web" path; the aac host serves the full bitrate file. */
    private fun normalizeCdnUrl(url: String): String =
        if (url.contains("_web")) url.replaceFirst("web", "aac") else url
}

enum class CollectionKind { ALBUM, PLAYLIST, ARTIST }

/** A browsable collection we have not fetched yet. */
data class JioSaavnCollectionRef(
    val title: String,
    val kind: CollectionKind,
    val id: String,
)

/** An album, playlist or artist page: a title and its songs. */
data class JioSaavnCollection(
    val title: String,
    val songs: List<com.metrolist.shared.model.SongItem>,
    /** Track ids not loaded yet; the screen pulls these as the user scrolls. */
    val remainingIds: List<String> = emptyList(),
)
