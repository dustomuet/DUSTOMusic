package com.example.data.remote

import android.net.Uri
import com.example.model.AlbumOrPlaylist
import com.example.model.Artist
import com.example.model.Track
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.POST
import retrofit2.http.Query
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

const val SPOTIFY_REDIRECT_URI = "dustomusic://spotify-callback"
private val SPOTIFY_ID_REGEX = Regex("^[A-Za-z0-9]{15,32}$")
private val OG_TITLE_REGEX = Regex("""<meta\s+property=["']og:title["']\s+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val OG_DESC_REGEX = Regex("""<meta\s+property=["']og:description["']\s+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val MUSIC_DESC_REGEX = Regex("""<meta\s+name=["']music:musician_description["']\s+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

data class SpotifyResourceRef(
    val type: String,
    val id: String,
    val canonicalUrl: String
)

@JsonClass(generateAdapter = true)
data class SpotifyOEmbedDto(
    @Json(name = "title") val title: String? = null,
    @Json(name = "thumbnail_url") val thumbnailUrl: String? = null,
    @Json(name = "provider_name") val providerName: String? = null,
    @Json(name = "type") val type: String? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyTokenResponseDto(
    @Json(name = "access_token") val accessToken: String? = null,
    @Json(name = "token_type") val tokenType: String? = null,
    @Json(name = "expires_in") val expiresInSec: Long? = null,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "scope") val scope: String? = null
)

@JsonClass(generateAdapter = true)
data class SpotifySearchResponseDto(
    @Json(name = "tracks") val tracks: SpotifyTracksPageDto? = null,
    @Json(name = "artists") val artists: SpotifyArtistsPageDto? = null,
    @Json(name = "albums") val albums: SpotifyAlbumsPageDto? = null,
    @Json(name = "playlists") val playlists: SpotifyPlaylistsPageDto? = null
)

// Spotify renvoie parfois des éléments null dans "items" : on accepte donc List<X?>.
@JsonClass(generateAdapter = true)
data class SpotifyTracksPageDto(
    @Json(name = "items") val items: List<SpotifyTrackDto?>? = null,
    @Json(name = "total") val total: Int? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyArtistsPageDto(
    @Json(name = "items") val items: List<SpotifyArtistFullDto?>? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyAlbumsPageDto(
    @Json(name = "items") val items: List<SpotifyAlbumFullDto?>? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyPlaylistsPageDto(
    @Json(name = "items") val items: List<SpotifyPlaylistDto?>? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyFollowersDto(
    @Json(name = "total") val total: Int? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyArtistFullDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "images") val images: List<SpotifyImageDto>? = null,
    @Json(name = "followers") val followers: SpotifyFollowersDto? = null
) {
    fun toArtistOrNull(): Artist? {
        val rawId = id?.takeIf { it.isNotBlank() } ?: return null
        val cleanName = name?.takeIf { it.isNotBlank() } ?: return null
        val pic = images.bestImageUrl()
        return Artist(
            id = "sp_art_$rawId",
            name = cleanName,
            followerCount = followers?.total ?: 0,
            profilePictureUrl = pic,
            coverPhotoUrl = pic
        )
    }
}

@JsonClass(generateAdapter = true)
data class SpotifyAlbumFullDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "total_tracks") val totalTracks: Int? = null,
    @Json(name = "images") val images: List<SpotifyImageDto>? = null,
    @Json(name = "artists") val artists: List<SpotifyArtistRefDto>? = null,
    @Json(name = "tracks") val tracks: SpotifyAlbumTracksPageDto? = null
) {
    fun toAlbumOrNull(): AlbumOrPlaylist? {
        val rawId = id?.takeIf { it.isNotBlank() } ?: return null
        val cleanName = name?.takeIf { it.isNotBlank() } ?: return null
        val firstArtist = artists.orEmpty().firstOrNull()
        return AlbumOrPlaylist(
            id = "sp_alb_$rawId",
            title = cleanName,
            description = releaseDate.orEmpty(),
            creatorName = artists.orEmpty().mapNotNull { it.name }.joinToString(", "),
            creatorId = firstArtist?.id?.let { "sp_art_$it" }.orEmpty(),
            isAlbum = true,
            artworkUrl = images.bestImageUrl(),
            trackCount = totalTracks ?: 0
        )
    }
}

@JsonClass(generateAdapter = true)
data class SpotifyAlbumTracksPageDto(
    @Json(name = "items") val items: List<SpotifyTrackDto?>? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyPlaylistOwnerDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "display_name") val displayName: String? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyPlaylistCountDto(
    @Json(name = "total") val total: Int? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyPlaylistDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "description") val description: String? = null,
    @Json(name = "images") val images: List<SpotifyImageDto>? = null,
    @Json(name = "owner") val owner: SpotifyPlaylistOwnerDto? = null,
    @Json(name = "tracks") val tracks: SpotifyPlaylistCountDto? = null,
    @Json(name = "items") val items: SpotifyPlaylistCountDto? = null
) {
    fun toPlaylistOrNull(): AlbumOrPlaylist? {
        val rawId = id?.takeIf { it.isNotBlank() } ?: return null
        val cleanName = name?.takeIf { it.isNotBlank() } ?: return null
        return AlbumOrPlaylist(
            id = "sp_pl_$rawId",
            title = cleanName,
            description = description.orEmpty().replace(Regex("<[^>]*>"), "").trim(),
            creatorName = owner?.displayName.orEmpty(),
            creatorId = "",
            isAlbum = false,
            artworkUrl = images.bestImageUrl(),
            trackCount = (items ?: tracks)?.total ?: 0
        )
    }
}

private fun List<SpotifyImageDto>?.bestImageUrl(): String = this.orEmpty()
    .sortedByDescending { (it.width ?: 0) * (it.height ?: 0) }
    .firstOrNull { !it.url.isNullOrBlank() }
    ?.url
    .orEmpty()

@JsonClass(generateAdapter = true)
data class SpotifyTrackDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "duration_ms") val durationMs: Long? = null,
    @Json(name = "preview_url") val previewUrl: String? = null,
    @Json(name = "artists") val artists: List<SpotifyArtistRefDto>? = null,
    @Json(name = "album") val album: SpotifyAlbumRefDto? = null
) {
    fun toTrackOrNull(fallbackAlbum: SpotifyAlbumRefDto? = null): Track? {
        val album = this.album ?: fallbackAlbum
        val rawId = id?.takeIf { it.isNotBlank() } ?: return null
        val cleanTitle = name?.takeIf { it.isNotBlank() } ?: return null
        val artistNames = artists.orEmpty().mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } }
        val artistDisplay = artistNames.joinToString(", ").ifBlank { "Artiste Spotify" }
        val highResCover = album?.images.orEmpty()
            .sortedByDescending { (it.width ?: 0) * (it.height ?: 0) }
            .firstOrNull { !it.url.isNullOrBlank() }
            ?.url
            .orEmpty()
        val preview = previewUrl?.takeIf { it.isNotBlank() }.orEmpty()
        return Track(
            id = "sp_trk_$rawId",
            title = cleanTitle,
            artistName = artistDisplay,
            artistId = "",
            albumTitle = album?.name.orEmpty(),
            albumId = album?.id?.let { "sp_alb_$it" }.orEmpty(),
            artworkUrl = highResCover,
            streamUrl = preview,
            downloadUrl = "",
            genre = "Spotify",
            durationSec = ((durationMs ?: 0L) / 1000L).toInt().coerceAtLeast(0),
            releaseDate = album?.releaseDate.orEmpty(),
            isDownloadable = false,
            isPreviewOnly = preview.isNotBlank(),
            provider = "Spotify"
        )
    }
}

@JsonClass(generateAdapter = true)
data class SpotifyArtistRefDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "name") val name: String? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyAlbumRefDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "images") val images: List<SpotifyImageDto>? = null
)

@JsonClass(generateAdapter = true)
data class SpotifyImageDto(
    @Json(name = "url") val url: String? = null,
    @Json(name = "width") val width: Int? = null,
    @Json(name = "height") val height: Int? = null
)

interface SpotifyOEmbedApi {
    @GET("oembed")
    suspend fun getOEmbed(
        @Query("url") url: String,
        @Query("format") format: String = "json"
    ): SpotifyOEmbedDto
}

interface SpotifyAccountsApi {
    @FormUrlEncoded
    @POST("api/token")
    suspend fun exchangeAuthorizationCode(
        @Field("grant_type") grantType: String = "authorization_code",
        @Field("code") code: String,
        @Field("redirect_uri") redirectUri: String = SPOTIFY_REDIRECT_URI,
        @Field("client_id") clientId: String,
        @Field("code_verifier") codeVerifier: String
    ): SpotifyTokenResponseDto

    @FormUrlEncoded
    @POST("api/token")
    suspend fun refreshToken(
        @Field("grant_type") grantType: String = "refresh_token",
        @Field("refresh_token") refreshToken: String,
        @Field("client_id") clientId: String
    ): SpotifyTokenResponseDto
}

interface SpotifyWebApi {
    // Depuis février 2026 : limit max = 10 (défaut 5). Au-delà => HTTP 400. On pagine avec offset.
    @GET("v1/search")
    suspend fun search(
        @Header("Authorization") bearerToken: String,
        @Query("q") query: String,
        @Query("type") type: String = "track,artist,album,playlist",
        @Query("limit") limit: Int = SPOTIFY_PAGE_SIZE,
        @Query("offset") offset: Int = 0,
        @Query("market") market: String? = "from_token"
    ): SpotifySearchResponseDto

    @GET("v1/albums/{id}")
    suspend fun getAlbum(
        @Header("Authorization") bearerToken: String,
        @Path("id") id: String,
        @Query("market") market: String? = "from_token"
    ): SpotifyAlbumFullDto

    @GET("v1/artists/{id}")
    suspend fun getArtist(
        @Header("Authorization") bearerToken: String,
        @Path("id") id: String
    ): SpotifyArtistFullDto

    @GET("v1/artists/{id}/albums")
    suspend fun getArtistAlbums(
        @Header("Authorization") bearerToken: String,
        @Path("id") id: String,
        @Query("include_groups") includeGroups: String = "album,single",
        @Query("limit") limit: Int = SPOTIFY_PAGE_SIZE,
        @Query("offset") offset: Int = 0,
        @Query("market") market: String? = "from_token"
    ): SpotifyAlbumsPageDto
}

const val SPOTIFY_PAGE_SIZE = 10

object SpotifyPkceHelper {
    private val secureRandom = SecureRandom()

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(64)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun generateState(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun generateCodeChallenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(StandardCharsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun buildAuthorizeUri(clientId: String, codeChallenge: String, state: String): Uri {
        return Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", clientId.trim())
            .appendQueryParameter("redirect_uri", SPOTIFY_REDIRECT_URI)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("state", state)
            .appendQueryParameter("scope", "user-read-private")
            .build()
    }
}

fun extractSpotifyResource(input: String): SpotifyResourceRef? {
    val trimmed = input.trim()
    if (trimmed.isBlank()) return null
    val lower = trimmed.lowercase()

    if (lower.startsWith("spotify:")) {
        val parts = trimmed.split(':')
        if (parts.size >= 3) {
            val type = parts[1].lowercase()
            val id = parts[2].substringBefore('?')
            if (type in setOf("track", "album", "playlist", "artist") && SPOTIFY_ID_REGEX.matches(id)) {
                return SpotifyResourceRef(type, id, "https://open.spotify.com/$type/$id")
            }
        }
        return null
    }

    if (!lower.contains("open.spotify.com")) return null
    val normalized = if (lower.startsWith("http://") || lower.startsWith("https://")) trimmed else "https://$trimmed"
    val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
    val segments = uri.path?.split('/')?.filter { it.isNotBlank() }.orEmpty()
        .dropWhile { it.startsWith("intl-", ignoreCase = true) }
    if (segments.size < 2) return null
    val type = segments[0].lowercase()
    val id = segments[1]
    if (type in setOf("track", "album", "playlist", "artist") && SPOTIFY_ID_REGEX.matches(id)) {
        return SpotifyResourceRef(type, id, "https://open.spotify.com/$type/$id")
    }
    return null
}

fun parseSpotifyArtistFromDescription(description: String?, oEmbedTitle: String?): String {
    val cleanDesc = description?.decodeHtmlEntities()?.trim().orEmpty()
    if (cleanDesc.contains(" · ")) {
        val firstPart = cleanDesc.substringBefore(" · ").trim()
        if (firstPart.isNotBlank() && !firstPart.equals("Spotify", ignoreCase = true)) {
            return firstPart
        }
    }
    val cleanTitle = oEmbedTitle?.decodeHtmlEntities()?.trim().orEmpty()
    val byMatch = Regex("by (.+)$", RegexOption.IGNORE_CASE).find(cleanTitle)?.groupValues?.getOrNull(1)?.trim()
    if (!byMatch.isNullOrBlank()) return byMatch
    if (cleanTitle.contains(" - ")) {
        return cleanTitle.substringAfter(" - ").trim()
    }
    return "Spotify"
}

private fun String.decodeHtmlEntities(): String = this
    .replace("&amp;", "&")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&#x27;", "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")

class SpotifyServiceManager(audiusManager: AudiusServiceManager) {
    private val okHttpClient: OkHttpClient = audiusManager.okHttpClient

    val oEmbedApi: SpotifyOEmbedApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://open.spotify.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(audiusManager.moshi))
            .build()
            .create(SpotifyOEmbedApi::class.java)
    }

    val accountsApi: SpotifyAccountsApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://accounts.spotify.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(audiusManager.moshi))
            .build()
            .create(SpotifyAccountsApi::class.java)
    }

    val webApi: SpotifyWebApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.spotify.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(audiusManager.moshi))
            .build()
            .create(SpotifyWebApi::class.java)
    }

    suspend fun resolveViaOEmbed(resource: SpotifyResourceRef): Track {
        val oembed = oEmbedApi.getOEmbed(url = resource.canonicalUrl)
        val (ogTitle, ogDesc, musicianDesc) = fetchOpenGraphMetadata(resource.canonicalUrl)

        val rawTitle = ogTitle?.takeIf { it.isNotBlank() }
            ?: oembed.title?.takeIf { it.isNotBlank() }
            ?: "Titre Spotify"
        val cleanTitle = rawTitle.decodeHtmlEntities()
            .substringBefore(" - song and lyrics by ")
            .substringBefore(" - song by ")
            .trim()
        val artistName = musicianDesc?.decodeHtmlEntities()?.takeIf { it.isNotBlank() }
            ?: parseSpotifyArtistFromDescription(ogDesc, oembed.title)

        return Track(
            id = "sp_${resource.type}_${resource.id}",
            title = cleanTitle.ifBlank { rawTitle },
            artistName = artistName.ifBlank { "Spotify" },
            artistId = "",
            albumTitle = if (resource.type == "album") cleanTitle else "",
            artworkUrl = oembed.thumbnailUrl.orEmpty(),
            streamUrl = "",
            downloadUrl = "",
            genre = "Spotify",
            isDownloadable = false,
            isPreviewOnly = false,
            provider = "Spotify"
        )
    }

    private suspend fun fetchOpenGraphMetadata(canonicalUrl: String): Triple<String?, String?, String?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(canonicalUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use Triple(null, null, null)
                    val html = response.body?.string().orEmpty().take(32_000)
                    val ogTitle = OG_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
                    val ogDesc = OG_DESC_REGEX.find(html)?.groupValues?.getOrNull(1)
                    val musician = MUSIC_DESC_REGEX.find(html)?.groupValues?.getOrNull(1)
                    Triple(ogTitle, ogDesc, musician)
                }
            }.getOrDefault(Triple(null, null, null))
        }

    /**
     * Recherche dans tout le catalogue Spotify (titres, artistes, albums, playlists).
     * L'API ne renvoie que 10 résultats par type et par page : on lance [pages] pages en parallèle.
     */
    suspend fun searchFullCatalog(accessToken: String, query: String, pages: Int = 4): SearchResultsBundle =
        coroutineScope {
            val bearer = "Bearer $accessToken"
            val responses = (0 until pages.coerceIn(1, 6)).map { page ->
                async {
                    runCatching {
                        webApi.search(
                            bearerToken = bearer,
                            query = query,
                            offset = page * SPOTIFY_PAGE_SIZE
                        )
                    }.getOrNull()
                }
            }.map { it.await() }

            // Si TOUTES les pages échouent (jeton invalide, quota...), on remonte l'erreur.
            if (responses.all { it == null }) {
                webApi.search(bearerToken = bearer, query = query)
            }
            val ok = responses.filterNotNull()
            SearchResultsBundle(
                tracks = ok.flatMap { it.tracks?.items.orEmpty() }
                    .mapNotNull { it?.toTrackOrNull() }
                    .distinctBy { it.id },
                artists = ok.flatMap { it.artists?.items.orEmpty() }
                    .mapNotNull { it?.toArtistOrNull() }
                    .distinctBy { it.id },
                playlistsAndAlbums = (
                    ok.flatMap { it.albums?.items.orEmpty() }.mapNotNull { it?.toAlbumOrNull() } +
                        ok.flatMap { it.playlists?.items.orEmpty() }.mapNotNull { it?.toPlaylistOrNull() }
                    ).distinctBy { it.id }
            )
        }

    suspend fun searchCatalogWithToken(accessToken: String, query: String): List<Track> =
        searchFullCatalog(accessToken, query, pages = 3).tracks

    suspend fun getAlbumDetail(accessToken: String, albumId: String): AlbumOrPlaylist {
        val dto = webApi.getAlbum("Bearer $accessToken", albumId)
        val base = dto.toAlbumOrNull() ?: throw IllegalStateException("Album Spotify introuvable")
        val ref = SpotifyAlbumRefDto(id = dto.id, name = dto.name, releaseDate = dto.releaseDate, images = dto.images)
        val tracks = dto.tracks?.items.orEmpty().mapNotNull { it?.toTrackOrNull(ref) }
        return base.copy(tracks = tracks, trackCount = tracks.size.takeIf { it > 0 } ?: base.trackCount)
    }

    suspend fun getArtistDetail(
        accessToken: String,
        artistId: String
    ): Triple<Artist, List<Track>, List<AlbumOrPlaylist>> = coroutineScope {
        val bearer = "Bearer $accessToken"
        val artistDef = async { webApi.getArtist(bearer, artistId) }
        val albumsDef = async {
            runCatching {
                (0 until 3).map { page ->
                    async {
                        webApi.getArtistAlbums(bearer, artistId, offset = page * SPOTIFY_PAGE_SIZE)
                            .items.orEmpty().mapNotNull { it?.toAlbumOrNull() }
                    }
                }.flatMap { it.await() }.distinctBy { it.id }
            }.getOrElse { emptyList() }
        }
        val artist = artistDef.await().toArtistOrNull() ?: throw IllegalStateException("Artiste Spotify introuvable")
        // L'endpoint "top tracks" a été retiré : on cherche les titres de l'artiste.
        val tracks = runCatching {
            searchFullCatalog(accessToken, "artist:\"${artist.name}\"", pages = 3).tracks
                .filter { it.artistName.contains(artist.name, ignoreCase = true) }
        }.getOrElse { emptyList() }
        Triple(artist.copy(trackCount = tracks.size), tracks, albumsDef.await())
    }
}
