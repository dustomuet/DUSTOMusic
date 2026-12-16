package com.example.data.remote

import com.example.BuildConfig
import com.example.model.Track
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.net.URI

private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

@JsonClass(generateAdapter = true)
data class YouTubeOEmbedDto(
    @Json(name = "title") val title: String? = null,
    @Json(name = "author_name") val authorName: String? = null,
    @Json(name = "author_url") val authorUrl: String? = null,
    @Json(name = "thumbnail_url") val thumbnailUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class YouTubeSearchListResponse(
    @Json(name = "items") val items: List<YouTubeSearchItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class YouTubeSearchItemDto(
    @Json(name = "id") val id: YouTubeSearchIdDto? = null,
    @Json(name = "snippet") val snippet: YouTubeSnippetDto? = null
)

@JsonClass(generateAdapter = true)
data class YouTubeSearchIdDto(
    @Json(name = "videoId") val videoId: String? = null
)

@JsonClass(generateAdapter = true)
data class YouTubeSnippetDto(
    @Json(name = "title") val title: String? = null,
    @Json(name = "channelTitle") val channelTitle: String? = null,
    @Json(name = "channelId") val channelId: String? = null,
    @Json(name = "publishedAt") val publishedAt: String? = null,
    @Json(name = "thumbnails") val thumbnails: YouTubeThumbnailsDto? = null
)

@JsonClass(generateAdapter = true)
data class YouTubeThumbnailsDto(
    @Json(name = "high") val high: YouTubeThumbnailInfoDto? = null,
    @Json(name = "medium") val medium: YouTubeThumbnailInfoDto? = null,
    @Json(name = "default") val defaultThumb: YouTubeThumbnailInfoDto? = null
)

@JsonClass(generateAdapter = true)
data class YouTubeThumbnailInfoDto(
    @Json(name = "url") val url: String? = null
)

interface YouTubeOEmbedApi {
    @GET("oembed")
    suspend fun getOEmbed(
        @Query("url") url: String,
        @Query("format") format: String = "json"
    ): YouTubeOEmbedDto
}

interface YouTubeDataApi {
    @GET("youtube/v3/search")
    suspend fun searchMusicVideos(
        @Query("part") part: String = "snippet",
        @Query("type") type: String = "video",
        @Query("videoCategoryId") videoCategoryId: String = "10",
        @Query("videoEmbeddable") videoEmbeddable: String = "true",
        @Query("maxResults") maxResults: Int = 15,
        @Query("q") query: String,
        @Query("key") key: String
    ): YouTubeSearchListResponse

    @GET("youtube/v3/videos")
    suspend fun getPopularMusicVideos(
        @Query("part") part: String = "snippet,status",
        @Query("chart") chart: String = "mostPopular",
        @Query("videoCategoryId") videoCategoryId: String = "10",
        @Query("maxResults") maxResults: Int = 20,
        @Query("key") key: String
    ): YouTubeVideoListResponse
}

@JsonClass(generateAdapter = true)
data class YouTubeVideoListResponse(
    @Json(name = "items") val items: List<YouTubeVideoItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class YouTubeVideoStatusDto(
    @Json(name = "embeddable") val embeddable: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class YouTubeVideoItemDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "snippet") val snippet: YouTubeSnippetDto? = null,
    @Json(name = "status") val status: YouTubeVideoStatusDto? = null
)

fun extractYouTubeVideoId(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isBlank()) return null
    if (YOUTUBE_ID_REGEX.matches(trimmed)) return trimmed

    val lower = trimmed.lowercase()
    if (!lower.contains("youtube.com") && !lower.contains("youtu.be") && !lower.startsWith("youtube://")) {
        return null
    }
    if (lower.startsWith("youtube://")) {
        val candidate = trimmed.removePrefix("youtube://").substringBefore('?').substringBefore('/')
        return candidate.takeIf { YOUTUBE_ID_REGEX.matches(it) }
    }

    val normalized = if (lower.startsWith("http://") || lower.startsWith("https://")) trimmed else "https://$trimmed"
    val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
    val host = uri.host?.lowercase().orEmpty()
    val segments = uri.path?.split('/')?.filter { it.isNotBlank() }.orEmpty()

    if (host.contains("youtu.be")) {
        val seg = segments.firstOrNull().orEmpty()
        return seg.takeIf { YOUTUBE_ID_REGEX.matches(it) }
    }
    if (host.contains("youtube.com") || host.contains("youtube-nocookie.com")) {
        val queryPairs = uri.rawQuery?.split('&').orEmpty()
        val vParam = queryPairs
            .firstOrNull { it.startsWith("v=") }
            ?.removePrefix("v=")
        if (!vParam.isNullOrBlank() && YOUTUBE_ID_REGEX.matches(vParam)) {
            return vParam
        }
        if (segments.size >= 2 && segments[0] in setOf("embed", "shorts", "live", "v")) {
            val seg = segments[1]
            if (YOUTUBE_ID_REGEX.matches(seg)) return seg
        }
    }
    return null
}

fun YouTubeSearchItemDto.toTrackOrNull(): Track? {
    val vid = id?.videoId?.takeIf { YOUTUBE_ID_REGEX.matches(it) } ?: return null
    val rawTitle = snippet?.title?.decodeBasicHtmlEntities()?.takeIf { it.isNotBlank() } ?: "YouTube"
    val channel = snippet?.channelTitle?.decodeBasicHtmlEntities()?.takeIf { it.isNotBlank() } ?: "YouTube"
    val thumb = snippet?.thumbnails?.high?.url
        ?: snippet?.thumbnails?.medium?.url
        ?: snippet?.thumbnails?.defaultThumb?.url
        ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
    return Track(
        id = "yt_vid_$vid",
        title = rawTitle,
        artistName = channel,
        artistId = "",
        artworkUrl = thumb,
        streamUrl = "youtube://$vid",
        genre = "YouTube",
        releaseDate = snippet?.publishedAt.orEmpty(),
        isDownloadable = false,
        isPreviewOnly = false,
        provider = "YouTube"
    )
}

private fun String.decodeBasicHtmlEntities(): String = this
    .replace("&amp;", "&")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")

class YouTubeServiceManager(audiusManager: AudiusServiceManager) {
    private val okHttpClient = audiusManager.okHttpClient
    private val moshi = audiusManager.moshi

    val oEmbedApi: YouTubeOEmbedApi = Retrofit.Builder()
        .baseUrl("https://www.youtube.com/")
        .client(audiusManager.okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(audiusManager.moshi))
        .build()
        .create(YouTubeOEmbedApi::class.java)

    val dataApi: YouTubeDataApi = Retrofit.Builder()
        .baseUrl("https://www.googleapis.com/")
        .client(audiusManager.okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(audiusManager.moshi))
        .build()
        .create(YouTubeDataApi::class.java)

    fun configuredApiKey(): String? {
        val raw = runCatching { BuildConfig.YOUTUBE_API_KEY.trim() }.getOrDefault("")
        if (raw.isBlank() || raw.startsWith("YOUR_")) return null
        return raw
    }

    fun isApiKeyConfigured(): Boolean = configuredApiKey() != null

    suspend fun resolveVideoTrack(videoId: String): Track {
        val fallbackArt = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        val oembed = runCatching {
            oEmbedApi.getOEmbed(url = "https://www.youtube.com/watch?v=$videoId")
        }.getOrNull()
        return Track(
            id = "yt_vid_$videoId",
            title = oembed?.title?.takeIf { it.isNotBlank() } ?: "Lecture YouTube Music",
            artistName = oembed?.authorName?.takeIf { it.isNotBlank() } ?: "YouTube Music",
            artistId = "",
            artworkUrl = oembed?.thumbnailUrl?.takeIf { it.isNotBlank() } ?: fallbackArt,
            streamUrl = "youtube://$videoId",
            genre = "YouTube Music",
            isDownloadable = false,
            isPreviewOnly = false,
            provider = "YouTube"
        )
    }

    suspend fun searchMusic(query: String): List<Track> {
        val key = configuredApiKey()
        val apiTracks = if (key != null) {
            runCatching {
                dataApi.searchMusicVideos(query = query, key = key)
                    .items.orEmpty()
                    .mapNotNull { it.toTrackOrNull() }
            }.getOrDefault(emptyList())
        } else emptyList()

        val webTracks = searchYouTubeWebVideos(query = query, limit = 15)
        val ytMusicSongs = searchYouTubeMusicSongs(query = query, limit = 15)

        val merged = LinkedHashMap<String, Track>()
        (apiTracks + webTracks + ytMusicSongs).forEach { track ->
            merged.putIfAbsent(track.id, track)
        }
        return merged.values.take(25).toList()
    }

    suspend fun getTrendingMusic(): List<Track> {
        val key = configuredApiKey()
        val apiTracks = if (key != null) {
            runCatching {
                dataApi.getPopularMusicVideos(key = key)
                    .items.orEmpty()
                    .mapNotNull { item ->
                        if (item.status?.embeddable == false) return@mapNotNull null
                        val vid = item.id?.takeIf { YOUTUBE_ID_REGEX.matches(it) } ?: return@mapNotNull null
                        YouTubeSearchItemDto(
                            id = YouTubeSearchIdDto(videoId = vid),
                            snippet = item.snippet
                        ).toTrackOrNull()
                    }
            }.getOrDefault(emptyList())
        } else emptyList()
        if (apiTracks.isNotEmpty()) return apiTracks
        val webHits = searchYouTubeWebVideos(query = "Top Hits 2026 Lyrics Audio", limit = 12)
        val ytMusicHits = searchYouTubeMusicSongs(query = "Top Hits Pop Rap Electronic", limit = 10)
        val merged = LinkedHashMap<String, Track>()
        (webHits + ytMusicHits).forEach { merged.putIfAbsent(it.id, it) }
        return merged.values.take(15).toList()
    }

    suspend fun searchYouTubeWebVideos(
        query: String,
        limit: Int = 15
    ): List<Track> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext emptyList()
        runCatching {
            val encoded = java.net.URLEncoder.encode(cleanQuery, "UTF-8")
            val request = okhttp3.Request.Builder()
                .url("https://www.youtube.com/results?search_query=$encoded")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
                )
                .header("Accept-Language", "fr-FR,fr;q=0.9,en;q=0.8")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val html = response.body?.string().orEmpty()
                parseYouTubeWebSearchHtml(html, limit, moshi)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun checkPlayableInEmbed(videoId: String): Boolean? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val cleanId = videoId.trim()
            if (!YOUTUBE_ID_REGEX.matches(cleanId)) return@withContext false
            runCatching {
                val request = okhttp3.Request.Builder()
                    .url("https://www.youtube.com/watch?v=$cleanId")
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
                    )
                    .header("Accept-Language", "fr-FR,fr;q=0.9,en;q=0.8")
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val html = response.body?.string().orEmpty()
                    parseYouTubePlayableInEmbed(html)
                }
            }.getOrNull()
        }

    suspend fun searchYouTubeMusicSongs(
        query: String,
        limit: Int = 20,
        songsOnly: Boolean = true
    ): List<Track> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext emptyList()
        runCatching {
            val requestDto = YtMusicSearchRequestDto(
                context = YtMusicClientContextDto(
                    client = YtMusicClientInfoDto(
                        clientName = "WEB_REMIX",
                        clientVersion = "1.20240605.01.00",
                        hl = "fr",
                        gl = "FR"
                    )
                ),
                query = cleanQuery,
                params = if (songsOnly) {
                    "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D"
                } else {
                    "EgWKAQIQAWoKEAMQBBAJEAoQBQ%3D%3D"
                }
            )
            val payload = moshi.adapter(YtMusicSearchRequestDto::class.java).toJson(requestDto)
            val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = okhttp3.Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
                .post(body)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
                )
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val raw = response.body?.string().orEmpty()
                parseYouTubeMusicSearchJson(raw, limit, moshi)
            }
        }.getOrDefault(emptyList())
    }
}

private val defaultYtMusicMoshi: Moshi by lazy { Moshi.Builder().build() }

@JsonClass(generateAdapter = true)
data class YtMusicSearchRequestDto(
    @Json(name = "context") val context: YtMusicClientContextDto,
    @Json(name = "query") val query: String,
    @Json(name = "params") val params: String? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicClientContextDto(
    @Json(name = "client") val client: YtMusicClientInfoDto
)

@JsonClass(generateAdapter = true)
data class YtMusicClientInfoDto(
    @Json(name = "clientName") val clientName: String,
    @Json(name = "clientVersion") val clientVersion: String,
    @Json(name = "hl") val hl: String,
    @Json(name = "gl") val gl: String
)

@JsonClass(generateAdapter = true)
data class YtMusicSearchResponseDto(
    @Json(name = "contents") val contents: YtMusicContentsDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicContentsDto(
    @Json(name = "tabbedSearchResultsRenderer") val tabbedSearchResultsRenderer: YtMusicTabbedResultsDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicTabbedResultsDto(
    @Json(name = "tabs") val tabs: List<YtMusicTabWrapperDto>? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicTabWrapperDto(
    @Json(name = "tabRenderer") val tabRenderer: YtMusicTabRendererDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicTabRendererDto(
    @Json(name = "content") val content: YtMusicTabContentDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicTabContentDto(
    @Json(name = "sectionListRenderer") val sectionListRenderer: YtMusicSectionListDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicSectionListDto(
    @Json(name = "contents") val contents: List<YtMusicSectionItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicSectionItemDto(
    @Json(name = "musicShelfRenderer") val musicShelfRenderer: YtMusicShelfRendererDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicShelfRendererDto(
    @Json(name = "contents") val contents: List<YtMusicShelfItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicShelfItemDto(
    @Json(name = "musicResponsiveListItemRenderer") val musicResponsiveListItemRenderer: YtMusicResponsiveItemDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicResponsiveItemDto(
    @Json(name = "playlistItemData") val playlistItemData: YtMusicPlaylistItemDataDto? = null,
    @Json(name = "thumbnail") val thumbnail: YtMusicThumbnailContainerDto? = null,
    @Json(name = "flexColumns") val flexColumns: List<YtMusicFlexColumnWrapperDto>? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicPlaylistItemDataDto(
    @Json(name = "videoId") val videoId: String? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicThumbnailContainerDto(
    @Json(name = "musicThumbnailRenderer") val musicThumbnailRenderer: YtMusicThumbnailRendererDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicThumbnailRendererDto(
    @Json(name = "thumbnail") val thumbnail: YtMusicThumbnailListDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicThumbnailListDto(
    @Json(name = "thumbnails") val thumbnails: List<YouTubeThumbnailInfoDto>? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicFlexColumnWrapperDto(
    @Json(name = "musicResponsiveListItemFlexColumnRenderer") val musicResponsiveListItemFlexColumnRenderer: YtMusicFlexColumnRendererDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicFlexColumnRendererDto(
    @Json(name = "text") val text: YtMusicTextRunsDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicTextRunsDto(
    @Json(name = "runs") val runs: List<YtMusicTextRunDto>? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicTextRunDto(
    @Json(name = "text") val text: String? = null,
    @Json(name = "navigationEndpoint") val navigationEndpoint: YtMusicNavEndpointDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicNavEndpointDto(
    @Json(name = "watchEndpoint") val watchEndpoint: YtMusicWatchEndpointDto? = null
)

@JsonClass(generateAdapter = true)
data class YtMusicWatchEndpointDto(
    @Json(name = "videoId") val videoId: String? = null
)

fun parseYouTubeMusicSearchJson(
    rawJson: String,
    limit: Int = 20,
    moshi: Moshi = defaultYtMusicMoshi
): List<Track> {
    if (rawJson.isBlank()) return emptyList()
    val parsed = runCatching {
        moshi.adapter(YtMusicSearchResponseDto::class.java).fromJson(rawJson)
    }.getOrNull() ?: return emptyList()
    val tabs = parsed.contents?.tabbedSearchResultsRenderer?.tabs.orEmpty()

    val tracks = mutableListOf<Track>()
    val seenIds = hashSetOf<String>()

    for (tab in tabs) {
        val sectionContents = tab.tabRenderer?.content?.sectionListRenderer?.contents.orEmpty()
        for (section in sectionContents) {
            val items = section.musicShelfRenderer?.contents.orEmpty()
            for (item in items) {
                val renderer = item.musicResponsiveListItemRenderer ?: continue
                val track = parseMusicResponsiveListItem(renderer) ?: continue
                if (seenIds.add(track.id)) {
                    tracks.add(track)
                    if (tracks.size >= limit) return tracks
                }
            }
        }
    }
    return tracks
}

private fun parseMusicResponsiveListItem(renderer: YtMusicResponsiveItemDto): Track? {
    val flexCols = renderer.flexColumns.orEmpty()
    val titleRuns = flexCols.getOrNull(0)
        ?.musicResponsiveListItemFlexColumnRenderer
        ?.text
        ?.runs
        .orEmpty()

    val rawTitle = titleRuns.joinToString(separator = "") { it.text.orEmpty() }.trim()
    if (rawTitle.isBlank()) return null

    var videoId = renderer.playlistItemData?.videoId.orEmpty()
    if (!YOUTUBE_ID_REGEX.matches(videoId)) {
        videoId = titleRuns
            .mapNotNull { it.navigationEndpoint?.watchEndpoint?.videoId }
            .firstOrNull { YOUTUBE_ID_REGEX.matches(it) }
            .orEmpty()
    }
    if (!YOUTUBE_ID_REGEX.matches(videoId)) return null

    val subtitleRuns = flexCols.getOrNull(1)
        ?.musicResponsiveListItemFlexColumnRenderer
        ?.text
        ?.runs
        .orEmpty()

    val subtitleParts = mutableListOf<String>()
    var currentPart = StringBuilder()
    for (run in subtitleRuns) {
        val text = run.text.orEmpty()
        if (text.trim() == "•") {
            val trimmedPart = currentPart.toString().trim()
            if (trimmedPart.isNotBlank()) subtitleParts.add(trimmedPart)
            currentPart = StringBuilder()
        } else {
            currentPart.append(text)
        }
    }
    val last = currentPart.toString().trim()
    if (last.isNotBlank()) subtitleParts.add(last)

    val nonTypeParts = subtitleParts.filterNot {
        it.equals("Titre", ignoreCase = true) ||
            it.equals("Song", ignoreCase = true) ||
            it.equals("Vidéo", ignoreCase = true) ||
            it.equals("Video", ignoreCase = true)
    }
    val durationToken = nonTypeParts.lastOrNull { isDurationToken(it) }
    val durationSec = durationToken?.let { parseColonDurationSeconds(it) } ?: 0
    val metaWithoutDuration = if (durationToken != null) nonTypeParts.dropLast(1) else nonTypeParts
    val artistName = metaWithoutDuration.firstOrNull().orEmpty().ifBlank { "YouTube Music" }
    val albumTitle = metaWithoutDuration.getOrNull(1).orEmpty()

    val thumbnails = renderer.thumbnail
        ?.musicThumbnailRenderer
        ?.thumbnail
        ?.thumbnails
        .orEmpty()
    val bestThumbRaw = thumbnails.lastOrNull()?.url.orEmpty()
    val artworkUrl = upscaleYtMusicArtwork(bestThumbRaw, videoId)

    return Track(
        id = "yt_vid_$videoId",
        title = rawTitle,
        artistName = artistName,
        artistId = "",
        albumTitle = albumTitle,
        artworkUrl = artworkUrl,
        streamUrl = "youtube://$videoId",
        genre = "YouTube Music",
        durationSec = durationSec,
        isDownloadable = false,
        isPreviewOnly = false,
        provider = "YouTube"
    )
}

private fun isDurationToken(value: String): Boolean {
    return Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$").matches(value.trim())
}

fun parseColonDurationSeconds(value: String): Int {
    val parts = value.trim().split(':').mapNotNull { it.toIntOrNull() }
    return when (parts.size) {
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> 0
    }
}

private fun upscaleYtMusicArtwork(rawUrl: String, videoId: String): String {
    if (rawUrl.isBlank()) return "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    return rawUrl.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")
}

@JsonClass(generateAdapter = true)
data class YtWebSearchDataDto(
    @Json(name = "contents") val contents: YtWebContentsDto? = null
)

@JsonClass(generateAdapter = true)
data class YtWebContentsDto(
    @Json(name = "twoColumnSearchResultsRenderer") val twoColumnSearchResultsRenderer: YtWebTwoColumnDto? = null
)

@JsonClass(generateAdapter = true)
data class YtWebTwoColumnDto(
    @Json(name = "primaryContents") val primaryContents: YtWebPrimaryContentsDto? = null
)

@JsonClass(generateAdapter = true)
data class YtWebPrimaryContentsDto(
    @Json(name = "sectionListRenderer") val sectionListRenderer: YtWebSectionListDto? = null
)

@JsonClass(generateAdapter = true)
data class YtWebSectionListDto(
    @Json(name = "contents") val contents: List<YtWebSectionItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class YtWebSectionItemDto(
    @Json(name = "itemSectionRenderer") val itemSectionRenderer: YtWebItemSectionDto? = null
)

@JsonClass(generateAdapter = true)
data class YtWebItemSectionDto(
    @Json(name = "contents") val contents: List<YtWebResultItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class YtWebResultItemDto(
    @Json(name = "videoRenderer") val videoRenderer: YtWebVideoRendererDto? = null
)

@JsonClass(generateAdapter = true)
data class YtWebVideoRendererDto(
    @Json(name = "videoId") val videoId: String? = null,
    @Json(name = "title") val title: YtMusicTextRunsDto? = null,
    @Json(name = "ownerText") val ownerText: YtMusicTextRunsDto? = null,
    @Json(name = "lengthText") val lengthText: YtWebSimpleTextDto? = null,
    @Json(name = "thumbnail") val thumbnail: YtMusicThumbnailListDto? = null
)

@JsonClass(generateAdapter = true)
data class YtWebSimpleTextDto(
    @Json(name = "simpleText") val simpleText: String? = null
)

fun parseYouTubeWebSearchHtml(
    html: String,
    limit: Int = 15,
    moshi: Moshi = defaultYtMusicMoshi
): List<Track> {
    if (html.isBlank()) return emptyList()
    val marker = "var ytInitialData = "
    val markerIdx = html.indexOf(marker)
    val rawJson = if (markerIdx >= 0) {
        val jsonStart = markerIdx + marker.length
        val jsonEnd = html.indexOf(";</script>", startIndex = jsonStart)
        if (jsonEnd > jsonStart) html.substring(jsonStart, jsonEnd) else return emptyList()
    } else if (html.trimStart().startsWith("{")) {
        html
    } else {
        return emptyList()
    }

    val parsed = runCatching {
        moshi.adapter(YtWebSearchDataDto::class.java).fromJson(rawJson)
    }.getOrNull() ?: return emptyList()

    val sections = parsed.contents
        ?.twoColumnSearchResultsRenderer
        ?.primaryContents
        ?.sectionListRenderer
        ?.contents
        .orEmpty()

    val tracks = mutableListOf<Track>()
    val seenIds = hashSetOf<String>()

    for (section in sections) {
        val items = section.itemSectionRenderer?.contents.orEmpty()
        for (item in items) {
            val vr = item.videoRenderer ?: continue
            val vid = vr.videoId?.takeIf { YOUTUBE_ID_REGEX.matches(it) } ?: continue
            val title = vr.title?.runs.orEmpty()
                .joinToString(separator = "") { it.text.orEmpty() }
                .trim()
                .ifBlank { continue }
            val channel = vr.ownerText?.runs.orEmpty()
                .joinToString(separator = "") { it.text.orEmpty() }
                .trim()
                .ifBlank { "YouTube" }
            val durationSec = vr.lengthText?.simpleText?.let { parseColonDurationSeconds(it) } ?: 0
            // Skip live streams (0 sec with no lengthText) or ultra-long (>20m) mixes unless short
            if (durationSec > 1200) continue
            val thumb = vr.thumbnail?.thumbnails.orEmpty().lastOrNull()?.url
                ?.takeIf { it.isNotBlank() }
                ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
            val track = Track(
                id = "yt_vid_$vid",
                title = title,
                artistName = channel,
                artistId = "",
                artworkUrl = thumb,
                streamUrl = "youtube://$vid",
                genre = "YouTube",
                durationSec = durationSec,
                isDownloadable = false,
                isPreviewOnly = false,
                provider = "YouTube"
            )
            if (seenIds.add(track.id)) {
                tracks.add(track)
                if (tracks.size >= limit) return tracks
            }
        }
    }
    return tracks
}

fun parseYouTubePlayableInEmbed(watchHtml: String): Boolean? {
    if (watchHtml.isBlank()) return null
    val falseFlag = "\"playableInEmbed\":false"
    val trueFlag = "\"playableInEmbed\":true"
    return when {
        watchHtml.contains(falseFlag) -> false
        watchHtml.contains("\"status\":\"UNPLAYABLE\"") -> false
        watchHtml.contains(trueFlag) -> true
        else -> null
    }
}



