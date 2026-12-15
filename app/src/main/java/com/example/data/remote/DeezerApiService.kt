package com.example.data.remote

import com.example.model.AlbumOrPlaylist
import com.example.model.Artist
import com.example.model.Track
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class DeezerArtistDto(
    val id: Long = 0L,
    val name: String? = null,
    val picture: String? = null,
    @Json(name = "picture_medium") val pictureMedium: String? = null,
    @Json(name = "picture_big") val pictureBig: String? = null,
    @Json(name = "picture_xl") val pictureXl: String? = null,
    @Json(name = "nb_album") val nbAlbum: Int? = 0,
    @Json(name = "nb_fan") val nbFan: Int? = 0
) {
    fun bestPictureUrl(): String =
        pictureBig?.takeIf { it.isNotBlank() }
            ?: pictureXl?.takeIf { it.isNotBlank() }
            ?: pictureMedium?.takeIf { it.isNotBlank() }
            ?: picture.orEmpty()

    fun toArtist(): Artist = Artist(
        id = "dz_art_$id",
        name = name?.takeIf { it.isNotBlank() } ?: "Artiste",
        isVerified = true,
        followerCount = nbFan ?: 0,
        trackCount = nbAlbum ?: 0,
        profilePictureUrl = bestPictureUrl(),
        coverPhotoUrl = pictureXl?.takeIf { it.isNotBlank() } ?: bestPictureUrl()
    )
}

@JsonClass(generateAdapter = true)
data class DeezerAlbumSummaryDto(
    val id: Long = 0L,
    val title: String? = null,
    val cover: String? = null,
    @Json(name = "cover_medium") val coverMedium: String? = null,
    @Json(name = "cover_big") val coverBig: String? = null,
    @Json(name = "cover_xl") val coverXl: String? = null,
    @Json(name = "nb_tracks") val nbTracks: Int? = 0,
    @Json(name = "release_date") val releaseDate: String? = null,
    val artist: DeezerArtistDto? = null
) {
    fun bestCoverUrl(): String =
        coverBig?.takeIf { it.isNotBlank() }
            ?: coverXl?.takeIf { it.isNotBlank() }
            ?: coverMedium?.takeIf { it.isNotBlank() }
            ?: cover.orEmpty()

    fun toAlbumOrPlaylist(): AlbumOrPlaylist = AlbumOrPlaylist(
        id = "dz_alb_$id",
        title = title?.takeIf { it.isNotBlank() } ?: "Album",
        creatorName = artist?.name?.takeIf { it.isNotBlank() } ?: "Artiste",
        creatorId = artist?.let { "dz_art_${it.id}" }.orEmpty(),
        isAlbum = true,
        artworkUrl = bestCoverUrl(),
        trackCount = nbTracks ?: 0,
        isCustomUserPlaylist = false
    )
}

@JsonClass(generateAdapter = true)
data class DeezerCreatorDto(
    val id: Long? = 0L,
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class DeezerPlaylistSummaryDto(
    val id: Long = 0L,
    val title: String? = null,
    val description: String? = null,
    @Json(name = "nb_tracks") val nbTracks: Int? = 0,
    val picture: String? = null,
    @Json(name = "picture_medium") val pictureMedium: String? = null,
    @Json(name = "picture_big") val pictureBig: String? = null,
    @Json(name = "picture_xl") val pictureXl: String? = null,
    val user: DeezerCreatorDto? = null,
    val creator: DeezerCreatorDto? = null
) {
    fun bestPictureUrl(): String =
        pictureBig?.takeIf { it.isNotBlank() }
            ?: pictureXl?.takeIf { it.isNotBlank() }
            ?: pictureMedium?.takeIf { it.isNotBlank() }
            ?: picture.orEmpty()

    fun toAlbumOrPlaylist(): AlbumOrPlaylist = AlbumOrPlaylist(
        id = "dz_pl_$id",
        title = title?.takeIf { it.isNotBlank() } ?: "Playlist",
        description = description.orEmpty(),
        creatorName = user?.name ?: creator?.name ?: "Dustø Charts",
        creatorId = (user?.id ?: creator?.id)?.let { "dz_art_$it" }.orEmpty(),
        isAlbum = false,
        artworkUrl = bestPictureUrl(),
        trackCount = nbTracks ?: 0,
        isCustomUserPlaylist = false
    )
}

@JsonClass(generateAdapter = true)
data class DeezerTrackDto(
    val id: Long = 0L,
    val title: String? = null,
    val duration: Int? = 0,
    val rank: Long? = 0L,
    val preview: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    val artist: DeezerArtistDto? = null,
    val album: DeezerAlbumSummaryDto? = null
) {
    fun toTrack(fallbackAlbumTitle: String = "", fallbackArtworkUrl: String = "", genreHint: String = ""): Track? {
        val previewUrl = preview?.takeIf { it.isNotBlank() } ?: return null
        val art = album?.bestCoverUrl()?.takeIf { it.isNotBlank() }
            ?: fallbackArtworkUrl.takeIf { it.isNotBlank() }
            ?: artist?.bestPictureUrl().orEmpty()
        return Track(
            id = "dz_trk_$id",
            title = title?.takeIf { it.isNotBlank() } ?: "Titre inconnu",
            artistName = artist?.name?.takeIf { it.isNotBlank() } ?: "Artiste inconnu",
            artistId = artist?.let { "dz_art_${it.id}" }.orEmpty(),
            albumTitle = album?.title?.takeIf { it.isNotBlank() } ?: fallbackAlbumTitle,
            albumId = album?.let { "dz_alb_${it.id}" }.orEmpty(),
            artworkUrl = art,
            streamUrl = previewUrl,
            downloadUrl = "",
            genre = genreHint,
            durationSec = (duration ?: 30).coerceAtLeast(1),
            playCount = rank ?: 0L,
            releaseDate = releaseDate ?: album?.releaseDate.orEmpty(),
            isDownloadable = false,
            isPreviewOnly = true,
            provider = "Deezer"
        )
    }
}

@JsonClass(generateAdapter = true)
data class DeezerTrackListResponse(
    val data: List<DeezerTrackDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeezerArtistListResponse(
    val data: List<DeezerArtistDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeezerAlbumListResponse(
    val data: List<DeezerAlbumSummaryDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeezerPlaylistListResponse(
    val data: List<DeezerPlaylistSummaryDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeezerChartResponse(
    val tracks: DeezerTrackListResponse? = null,
    val albums: DeezerAlbumListResponse? = null,
    val artists: DeezerArtistListResponse? = null,
    val playlists: DeezerPlaylistListResponse? = null
)

@JsonClass(generateAdapter = true)
data class DeezerAlbumDetailDto(
    val id: Long = 0L,
    val title: String? = null,
    val label: String? = null,
    @Json(name = "cover_medium") val coverMedium: String? = null,
    @Json(name = "cover_big") val coverBig: String? = null,
    @Json(name = "cover_xl") val coverXl: String? = null,
    @Json(name = "nb_tracks") val nbTracks: Int? = 0,
    val fans: Long? = 0L,
    val artist: DeezerArtistDto? = null,
    val tracks: DeezerTrackListResponse? = null
) {
    fun bestCoverUrl(): String =
        coverBig?.takeIf { it.isNotBlank() }
            ?: coverXl?.takeIf { it.isNotBlank() }
            ?: coverMedium.orEmpty()

    fun toAlbumOrPlaylist(): AlbumOrPlaylist {
        val coverUrl = bestCoverUrl()
        val albumName = title?.takeIf { it.isNotBlank() } ?: "Album"
        val mappedTracks = tracks?.data.orEmpty().mapNotNull {
            it.toTrack(fallbackAlbumTitle = albumName, fallbackArtworkUrl = coverUrl)
        }
        return AlbumOrPlaylist(
            id = "dz_alb_$id",
            title = albumName,
            description = label.orEmpty(),
            creatorName = artist?.name?.takeIf { it.isNotBlank() } ?: "Artiste",
            creatorId = artist?.let { "dz_art_${it.id}" }.orEmpty(),
            isAlbum = true,
            artworkUrl = coverUrl,
            totalPlayCount = fans ?: 0L,
            trackCount = mappedTracks.size,
            isCustomUserPlaylist = false,
            tracks = mappedTracks
        )
    }
}

@JsonClass(generateAdapter = true)
data class DeezerPlaylistDetailDto(
    val id: Long = 0L,
    val title: String? = null,
    val description: String? = null,
    @Json(name = "picture_medium") val pictureMedium: String? = null,
    @Json(name = "picture_big") val pictureBig: String? = null,
    @Json(name = "picture_xl") val pictureXl: String? = null,
    val fans: Long? = 0L,
    val creator: DeezerCreatorDto? = null,
    val tracks: DeezerTrackListResponse? = null
) {
    fun bestPictureUrl(): String =
        pictureBig?.takeIf { it.isNotBlank() }
            ?: pictureXl?.takeIf { it.isNotBlank() }
            ?: pictureMedium.orEmpty()

    fun toAlbumOrPlaylist(): AlbumOrPlaylist {
        val coverUrl = bestPictureUrl()
        val plTitle = title?.takeIf { it.isNotBlank() } ?: "Playlist"
        val mappedTracks = tracks?.data.orEmpty().mapNotNull {
            it.toTrack(fallbackArtworkUrl = coverUrl)
        }
        return AlbumOrPlaylist(
            id = "dz_pl_$id",
            title = plTitle,
            description = description.orEmpty(),
            creatorName = creator?.name?.takeIf { it.isNotBlank() } ?: "Dustø Charts",
            creatorId = creator?.id?.let { "dz_art_$it" }.orEmpty(),
            isAlbum = false,
            artworkUrl = coverUrl,
            totalPlayCount = fans ?: 0L,
            trackCount = mappedTracks.size,
            isCustomUserPlaylist = false,
            tracks = mappedTracks
        )
    }
}

interface DeezerApi {
    @GET("chart")
    suspend fun getGlobalChart(@Query("limit") limit: Int = 40): DeezerChartResponse

    @GET("chart/{genreId}/tracks")
    suspend fun getGenreChartTracks(
        @Path("genreId") genreId: Int,
        @Query("limit") limit: Int = 35
    ): DeezerTrackListResponse

    @GET("search/track")
    suspend fun searchTracks(
        @Query("q") query: String,
        @Query("limit") limit: Int = 35
    ): DeezerTrackListResponse

    @GET("search/artist")
    suspend fun searchArtists(
        @Query("q") query: String,
        @Query("limit") limit: Int = 20
    ): DeezerArtistListResponse

    @GET("search/album")
    suspend fun searchAlbums(
        @Query("q") query: String,
        @Query("limit") limit: Int = 20
    ): DeezerAlbumListResponse

    @GET("search/playlist")
    suspend fun searchPlaylists(
        @Query("q") query: String,
        @Query("limit") limit: Int = 15
    ): DeezerPlaylistListResponse

    @GET("artist/{artistId}")
    suspend fun getArtist(@Path("artistId") artistId: Long): DeezerArtistDto

    @GET("artist/{artistId}/top")
    suspend fun getArtistTopTracks(
        @Path("artistId") artistId: Long,
        @Query("limit") limit: Int = 30
    ): DeezerTrackListResponse

    @GET("artist/{artistId}/albums")
    suspend fun getArtistAlbums(
        @Path("artistId") artistId: Long,
        @Query("limit") limit: Int = 25
    ): DeezerAlbumListResponse

    @GET("album/{albumId}")
    suspend fun getAlbum(@Path("albumId") albumId: Long): DeezerAlbumDetailDto

    @GET("playlist/{playlistId}")
    suspend fun getPlaylist(@Path("playlistId") playlistId: Long): DeezerPlaylistDetailDto

    @GET("track/{trackId}")
    suspend fun getTrack(@Path("trackId") trackId: Long): DeezerTrackDto
}

class DeezerServiceManager(audiusManager: AudiusServiceManager) {
    val api: DeezerApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.deezer.com/")
            .client(audiusManager.okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(audiusManager.moshi))
            .build()
            .create(DeezerApi::class.java)
    }
}

fun mapGenreToDeezerId(genre: String): Int? = when (genre.lowercase()) {
    "pop", "french pop", "k-pop" -> 132
    "hip-hop/rap" -> 116
    "electronic" -> 106
    "house", "techno" -> 113
    "rock" -> 152
    "r&b/soul" -> 165
    "jazz" -> 129
    "classical" -> 98
    "metal" -> 464
    "latin / reggaeton" -> 122
    "indie" -> 85
    else -> null
}
