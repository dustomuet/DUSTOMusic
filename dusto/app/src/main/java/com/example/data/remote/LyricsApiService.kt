package com.example.data.remote

import com.example.model.LyricLine
import com.example.model.LyricsResult
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class LrcLibEntryDto(
    val id: Long = 0L,
    val trackName: String? = null,
    val artistName: String? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null
)

interface LrcLibApi {
    @GET("api/get")
    suspend fun getLyrics(
        @Query("artist_name") artistName: String,
        @Query("track_name") trackName: String,
        @Query("duration") duration: Int? = null
    ): LrcLibEntryDto

    @GET("api/search")
    suspend fun searchLyrics(
        @Query("q") query: String
    ): List<LrcLibEntryDto>
}

class LyricsRepository(okHttpClient: OkHttpClient) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    private val api: LrcLibApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://lrclib.net/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(LrcLibApi::class.java)
    }

    suspend fun fetchLyrics(artistName: String, trackTitle: String, durationSec: Int): LyricsResult {
        val cleanTitle = trackTitle
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), "")
            .trim()
        val cleanArtist = artistName.trim()

        val direct = runCatching {
            api.getLyrics(
                artistName = cleanArtist,
                trackName = cleanTitle.ifBlank { trackTitle },
                duration = durationSec.takeIf { it > 0 }
            )
        }.getOrNull()

        val entry = if (direct != null && (!direct.syncedLyrics.isNullOrBlank() || !direct.plainLyrics.isNullOrBlank())) {
            direct
        } else {
            val searchQuery = "$cleanArtist $cleanTitle".trim()
            runCatching {
                api.searchLyrics(searchQuery).firstOrNull {
                    !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank()
                }
            }.getOrNull()
        } ?: return LyricsResult()

        val synced = parseLrc(entry.syncedLyrics.orEmpty())
        return LyricsResult(
            syncedLines = synced,
            plainLyrics = entry.plainLyrics
        )
    }

    private fun parseLrc(lrcContent: String): List<LyricLine> {
        if (lrcContent.isBlank()) return emptyList()
        val regex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)""")
        return lrcContent.lines().mapNotNull { line ->
            val match = regex.find(line.trim()) ?: return@mapNotNull null
            val min = match.groupValues[1].toLongOrNull() ?: 0L
            val sec = match.groupValues[2].toLongOrNull() ?: 0L
            val fracRaw = match.groupValues[3]
            val millis = when (fracRaw.length) {
                0 -> 0L
                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                else -> fracRaw.take(3).toLongOrNull() ?: 0L
            }
            val text = match.groupValues[4].trim()
            if (text.isBlank()) null
            else LyricLine(timestampMs = (min * 60_000L) + (sec * 1_000L) + millis, text = text)
        }.sortedBy { it.timestampMs }
    }
}
