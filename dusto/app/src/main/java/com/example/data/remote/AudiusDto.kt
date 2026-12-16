package com.example.data.remote

import com.example.model.AlbumOrPlaylist
import com.example.model.Artist
import com.example.model.Track
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class DiscoveryHostsResponse(
    val data: List<String>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class AudiusTrackListResponse(
    val data: List<AudiusTrackDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class AudiusTrackResponse(
    val data: AudiusTrackDto? = null
)

@JsonClass(generateAdapter = true)
data class AudiusUserListResponse(
    val data: List<AudiusUserDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class AudiusUserResponse(
    val data: AudiusUserDto? = null
)

@JsonClass(generateAdapter = true)
data class AudiusPlaylistListResponse(
    val data: List<AudiusPlaylistDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class AudiusPlaylistResponse(
    val data: List<AudiusPlaylistDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class AudiusArtworkDto(
    @Json(name = "150x150") val x150: String? = null,
    @Json(name = "480x480") val x480: String? = null,
    @Json(name = "1000x1000") val x1000: String? = null,
    @Json(name = "640x") val x640: String? = null,
    @Json(name = "2000x") val x2000: String? = null,
    val mirrors: List<String>? = null
) {
    fun bestSquareUrl(): String =
        x480?.takeIf { it.isNotBlank() }
            ?: x1000?.takeIf { it.isNotBlank() }
            ?: x150?.takeIf { it.isNotBlank() }
            ?: x640?.takeIf { it.isNotBlank() }
            ?: ""

    fun bestCoverUrl(): String =
        x2000?.takeIf { it.isNotBlank() }
            ?: x640?.takeIf { it.isNotBlank() }
            ?: bestSquareUrl()
}

@JsonClass(generateAdapter = true)
data class AudiusAccessDto(
    val stream: Boolean? = null,
    val download: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class AudiusTrackDto(
    val id: String? = "",
    val title: String? = "",
    val genre: String? = null,
    val mood: String? = null,
    val duration: Int? = 0,
    @Json(name = "play_count") val playCount: Long? = 0L,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "is_streamable") val isStreamable: Boolean? = true,
    @Json(name = "is_downloadable") val isDownloadable: Boolean? = null,
    val downloadable: Boolean? = null,
    val access: AudiusAccessDto? = null,
    val artwork: AudiusArtworkDto? = null,
    val user: AudiusUserDto? = null
) {
    fun toTrack(host: String): Track {
        val trackId = id.orEmpty()
        val cleanHost = host.trimEnd('/')
        val art = artwork?.bestSquareUrl().orEmpty()
            .ifBlank { user?.profilePicture?.bestSquareUrl().orEmpty() }
        val rightsDownload = (isDownloadable == true) || (downloadable == true) || (access?.download == true)
        val streamUrl = "$cleanHost/v1/tracks/$trackId/stream?app_name=DUSTO_MUSIC"
        val downloadUrl = if (rightsDownload) {
            "$cleanHost/v1/tracks/$trackId/download?app_name=DUSTO_MUSIC"
        } else {
            ""
        }
        return Track(
            id = trackId,
            title = title?.takeIf { it.isNotBlank() } ?: "Titre inconnu",
            artistName = user?.name?.takeIf { it.isNotBlank() }
                ?: user?.handle?.takeIf { it.isNotBlank() }
                ?: "Artiste inconnu",
            artistId = user?.id.orEmpty(),
            artworkUrl = art,
            streamUrl = streamUrl,
            downloadUrl = downloadUrl,
            genre = genre.orEmpty(),
            mood = mood.orEmpty(),
            durationSec = (duration ?: 0).coerceAtLeast(0),
            playCount = playCount ?: 0L,
            releaseDate = releaseDate.orEmpty(),
            isDownloadable = rightsDownload
        )
    }
}

@JsonClass(generateAdapter = true)
data class AudiusUserDto(
    val id: String? = "",
    val name: String? = "",
    val handle: String? = "",
    @Json(name = "is_verified") val isVerified: Boolean? = false,
    val bio: String? = null,
    @Json(name = "follower_count") val followerCount: Int? = 0,
    @Json(name = "track_count") val trackCount: Int? = 0,
    @Json(name = "profile_picture") val profilePicture: AudiusArtworkDto? = null,
    @Json(name = "cover_photo") val coverPhoto: AudiusArtworkDto? = null
) {
    fun toArtist(): Artist {
        val avatar = profilePicture?.bestSquareUrl().orEmpty()
        val cover = coverPhoto?.bestCoverUrl().orEmpty().ifBlank { avatar }
        return Artist(
            id = id.orEmpty(),
            name = name?.takeIf { it.isNotBlank() }
                ?: handle?.takeIf { it.isNotBlank() }
                ?: "Artiste",
            handle = handle.orEmpty(),
            isVerified = isVerified == true,
            bio = bio.orEmpty(),
            followerCount = followerCount ?: 0,
            trackCount = trackCount ?: 0,
            profilePictureUrl = avatar,
            coverPhotoUrl = cover
        )
    }
}

@JsonClass(generateAdapter = true)
data class AudiusPlaylistContentDto(
    @Json(name = "track_id") val trackId: String? = ""
)

@JsonClass(generateAdapter = true)
data class AudiusPlaylistDto(
    val id: String? = "",
    @Json(name = "playlist_name") val playlistName: String? = "",
    val description: String? = null,
    @Json(name = "is_album") val isAlbum: Boolean? = false,
    @Json(name = "total_play_count") val totalPlayCount: Long? = 0L,
    val artwork: AudiusArtworkDto? = null,
    val user: AudiusUserDto? = null,
    @Json(name = "playlist_contents") val playlistContents: List<AudiusPlaylistContentDto>? = emptyList()
) {
    fun toAlbumOrPlaylist(): AlbumOrPlaylist {
        val albumFlag = isAlbum == true
        val art = artwork?.bestSquareUrl().orEmpty()
            .ifBlank { user?.profilePicture?.bestSquareUrl().orEmpty() }
        return AlbumOrPlaylist(
            id = id.orEmpty(),
            title = playlistName?.takeIf { it.isNotBlank() } ?: if (albumFlag) "Album" else "Playlist",
            description = description.orEmpty(),
            creatorName = user?.name?.takeIf { it.isNotBlank() }
                ?: user?.handle?.takeIf { it.isNotBlank() }
                ?: "Dustø",
            creatorId = user?.id.orEmpty(),
            isAlbum = albumFlag,
            artworkUrl = art,
            totalPlayCount = totalPlayCount ?: 0L,
            trackCount = playlistContents?.size ?: 0,
            isCustomUserPlaylist = false
        )
    }
}
