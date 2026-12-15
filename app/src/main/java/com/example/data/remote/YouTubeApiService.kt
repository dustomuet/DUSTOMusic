package com.example.data.remote

import com.example.BuildConfig
import com.example.model.Track
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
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
            title = oembed?.title?.takeIf { it.isNotBlank() } ?: "Lecture YouTube",
            artistName = oembed?.authorName?.takeIf { it.isNotBlank() } ?: "YouTube",
            artistId = "",
            artworkUrl = oembed?.thumbnailUrl?.takeIf { it.isNotBlank() } ?: fallbackArt,
            streamUrl = "youtube://$videoId",
            genre = "YouTube",
            isDownloadable = false,
            isPreviewOnly = false,
            provider = "YouTube"
        )
    }

    suspend fun searchMusic(query: String): List<Track> {
        val key = configuredApiKey() ?: return emptyList()
        return dataApi.searchMusicVideos(query = query, key = key)
            .items.orEmpty()
            .mapNotNull { it.toTrackOrNull() }
    }

    suspend fun getTrendingMusic(): List<Track> {
        val key = configuredApiKey() ?: return emptyList()
        return dataApi.getPopularMusicVideos(key = key)
            .items.orEmpty()
            .mapNotNull { item ->
                if (item.status?.embeddable == false) return@mapNotNull null
                val vid = item.id?.takeIf { YOUTUBE_ID_REGEX.matches(it) } ?: return@mapNotNull null
                YouTubeSearchItemDto(
                    id = YouTubeSearchIdDto(videoId = vid),
                    snippet = item.snippet
                ).toTrackOrNull()
            }
    }
}
