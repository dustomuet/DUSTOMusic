package com.example.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface AudiusApi {
    @GET("v1/tracks/trending")
    suspend fun getTrendingTracks(
        @Query("genre") genre: String? = null,
        @Query("time") time: String = "week",
        @Query("limit") limit: Int = 25,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusTrackListResponse

    @GET("v1/tracks/trending/underground")
    suspend fun getUndergroundTrending(
        @Query("limit") limit: Int = 20,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusTrackListResponse

    @GET("v1/tracks/search")
    suspend fun searchTracks(
        @Query("query") query: String,
        @Query("limit") limit: Int = 30,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusTrackListResponse

    @GET("v1/tracks/{trackId}")
    suspend fun getTrack(
        @Path("trackId") trackId: String,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusTrackResponse

    @GET("v1/users/search")
    suspend fun searchUsers(
        @Query("query") query: String,
        @Query("limit") limit: Int = 20,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusUserListResponse

    @GET("v1/users/{userId}")
    suspend fun getUser(
        @Path("userId") userId: String,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusUserResponse

    @GET("v1/users/{userId}/tracks")
    suspend fun getUserTracks(
        @Path("userId") userId: String,
        @Query("limit") limit: Int = 30,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusTrackListResponse

    @GET("v1/users/{userId}/albums")
    suspend fun getUserAlbums(
        @Path("userId") userId: String,
        @Query("limit") limit: Int = 20,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusPlaylistListResponse

    @GET("v1/users/{userId}/playlists")
    suspend fun getUserPlaylists(
        @Path("userId") userId: String,
        @Query("limit") limit: Int = 20,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusPlaylistListResponse

    @GET("v1/playlists/trending")
    suspend fun getTrendingPlaylists(
        @Query("time") time: String = "week",
        @Query("limit") limit: Int = 15,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusPlaylistListResponse

    @GET("v1/playlists/search")
    suspend fun searchPlaylists(
        @Query("query") query: String,
        @Query("limit") limit: Int = 20,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusPlaylistListResponse

    @GET("v1/playlists/{playlistId}")
    suspend fun getPlaylist(
        @Path("playlistId") playlistId: String,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusPlaylistResponse

    @GET("v1/playlists/{playlistId}/tracks")
    suspend fun getPlaylistTracks(
        @Path("playlistId") playlistId: String,
        @Query("app_name") appName: String = "DUSTO_MUSIC"
    ): AudiusTrackListResponse
}

interface AudiusHostBootstrapApi {
    @GET(".")
    suspend fun getDiscoveryHosts(): DiscoveryHostsResponse
}

class AudiusServiceManager {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "DustoMusic/1.0 (Android)")
                .header("Accept", "application/json")
                .build()
            chain.proceed(request)
        }
        .addInterceptor(
            HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
        )
        .build()

    @Volatile
    private var resolvedHost: String = FALLBACK_HOSTS.first()

    @Volatile
    private var cachedApi: AudiusApi? = null

    private val bootstrapApi: AudiusHostBootstrapApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.audius.co/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(AudiusHostBootstrapApi::class.java)
    }

    fun currentHost(): String = resolvedHost

    fun hostCount(): Int = FALLBACK_HOSTS.size

    suspend fun getApi(): AudiusApi {
        cachedApi?.let { return it }
        val discovered = runCatching {
            bootstrapApi.getDiscoveryHosts().data
                ?.firstOrNull { it.startsWith("https://") }
        }.getOrNull()
        resolvedHost = (discovered ?: FALLBACK_HOSTS.first()).trimEnd('/')
        return buildApi(resolvedHost).also { cachedApi = it }
    }

    suspend fun rotateHost(): AudiusApi {
        val currentIndex = FALLBACK_HOSTS.indexOf(resolvedHost)
        val nextIndex = if (currentIndex >= 0) (currentIndex + 1) % FALLBACK_HOSTS.size else 0
        resolvedHost = FALLBACK_HOSTS[nextIndex]
        return buildApi(resolvedHost).also { cachedApi = it }
    }

    private fun buildApi(baseUrl: String): AudiusApi {
        return Retrofit.Builder()
            .baseUrl("${baseUrl.trimEnd('/')}/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(AudiusApi::class.java)
    }

    companion object {
        private val FALLBACK_HOSTS = listOf(
            "https://api.audius.co",
            "https://discoveryprovider.audius.co",
            "https://discoveryprovider2.audius.co",
            "https://discoveryprovider3.audius.co"
        )
    }
}
