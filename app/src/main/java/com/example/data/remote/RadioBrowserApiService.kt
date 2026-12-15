package com.example.data.remote

import android.util.Log
import com.example.model.Track
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.ConcurrentHashMap

@JsonClass(generateAdapter = true)
data class RadioStationDto(
    val stationuuid: String? = null,
    val name: String? = null,
    @Json(name = "url_resolved") val urlResolved: String? = null,
    val url: String? = null,
    val favicon: String? = null,
    val tags: String? = null,
    val country: String? = null,
    val countrycode: String? = null,
    val codec: String? = null,
    val bitrate: Int? = 0,
    val lastcheckok: Int? = 1
) {
    fun toTrackOrNull(): Track? {
        if (lastcheckok == 0) return null
        val uuid = stationuuid?.trim().orEmpty()
        val stationName = name?.trim().orEmpty()
        if (uuid.isBlank() || stationName.isBlank()) return null

        val resolved = urlResolved?.trim()?.takeIf { it.isNotBlank() } ?: url?.trim().orEmpty()
        if (!resolved.startsWith("https://", ignoreCase = true)) return null

        val cleanCodec = codec?.trim()?.uppercase().orEmpty()
        if (cleanCodec.isNotBlank() && cleanCodec !in setOf("MP3", "AAC", "AAC+", "OGG", "OPUS")) {
            return null
        }

        val primaryTag = tags
            ?.split(',')
            ?.map { it.trim() }
            ?.firstOrNull { it.isNotBlank() }
            ?.replaceFirstChar { it.uppercase() }
            ?: "Radio Hits"

        val subtitle = buildString {
            append("Radio 24/7")
            if (!countrycode.isNullOrBlank()) {
                append(" • ").append(countrycode.uppercase())
            } else if (!country.isNullOrBlank()) {
                append(" • ").append(country.trim())
            }
            val kbps = bitrate ?: 0
            if (kbps > 0) {
                append(" • ").append(kbps).append(" kbps")
            }
        }

        val safeIcon = favicon?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }.orEmpty()

        return Track(
            id = "rb_stn_$uuid",
            title = stationName,
            artistName = subtitle,
            artistId = "",
            artworkUrl = safeIcon,
            streamUrl = resolved,
            downloadUrl = "",
            genre = primaryTag,
            durationSec = 0,
            isDownloadable = false,
            isPreviewOnly = false,
            provider = "Radio 24/7"
        )
    }
}

interface RadioBrowserApi {
    @GET("json/stations/search")
    suspend fun searchStations(
        @Query("tag") tag: String? = null,
        @Query("name") name: String? = null,
        @Query("bitrateMin") bitrateMin: Int = 96,
        @Query("order") order: String = "clickcount",
        @Query("reverse") reverse: Boolean = true,
        @Query("hidebroken") hidebroken: Boolean = true,
        @Query("limit") limit: Int = 20
    ): List<RadioStationDto>

    @GET("json/stations/topclick/{limit}")
    suspend fun getTopStations(
        @Path("limit") limit: Int = 30
    ): List<RadioStationDto>
}

class RadioBrowserServiceManager(audiusManager: AudiusServiceManager) {
    private val hosts = listOf(
        "https://de1.api.radio-browser.info/",
        "https://nl1.api.radio-browser.info/",
        "https://at1.api.radio-browser.info/"
    )

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val radioClient: OkHttpClient = audiusManager.okHttpClient.newBuilder()
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "DustoMusic/1.0 (Android)")
                .build()
            chain.proceed(req)
        }
        .build()

    private val apiCache = ConcurrentHashMap<String, RadioBrowserApi>()

    private fun apiForHost(host: String): RadioBrowserApi =
        apiCache.getOrPut(host) {
            Retrofit.Builder()
                .baseUrl(host)
                .client(radioClient)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(RadioBrowserApi::class.java)
        }

    suspend fun <T> withFailover(block: suspend (RadioBrowserApi) -> T): T {
        var lastErr: Exception? = null
        for (host in hosts) {
            try {
                return block(apiForHost(host))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("RadioBrowser", "Mirror $host failed", e)
                lastErr = e
            }
        }
        throw lastErr ?: IllegalStateException("Stations radio temporairement indisponibles.")
    }
}
