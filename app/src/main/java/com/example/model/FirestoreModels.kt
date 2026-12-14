package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val preferredGenres: List<String> = emptyList(),
    val totalListeningMs: Long = 0L,
    val tracksPlayedCount: Long = 0L,
    val equalizerPreset: String = EqPreset.FLAT.label,
    val djMood: String = "Énergie Nocturne",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FavoriteTrackDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val title: String = "",
    val artistName: String = "",
    val artistId: String = "",
    val artworkUrl: String = "",
    val streamUrl: String = "",
    val genre: String = "",
    val durationSec: Long = 0L,
    val downloadable: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toTrack(): Track = Track(
        id = trackId.ifBlank { id },
        title = title,
        artistName = artistName,
        artistId = artistId,
        artworkUrl = artworkUrl,
        streamUrl = streamUrl,
        genre = genre,
        durationSec = durationSec.toInt(),
        isDownloadable = downloadable
    )
}

@Keep
@IgnoreExtraProperties
data class UserPlaylistDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val coverUrl: String = "",
    val trackCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toAlbumOrPlaylist(): AlbumOrPlaylist = AlbumOrPlaylist(
        id = id,
        title = name,
        description = description,
        creatorName = "Ma Playlist",
        creatorId = userId,
        isAlbum = false,
        artworkUrl = coverUrl,
        trackCount = trackCount.toInt(),
        isCustomUserPlaylist = true
    )
}

@Keep
@IgnoreExtraProperties
data class PlaylistTrackDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val playlistId: String = "",
    val trackId: String = "",
    val title: String = "",
    val artistName: String = "",
    val artistId: String = "",
    val artworkUrl: String = "",
    val streamUrl: String = "",
    val genre: String = "",
    val durationSec: Long = 0L,
    val downloadable: Boolean = false,
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toTrack(): Track = Track(
        id = trackId,
        title = title,
        artistName = artistName,
        artistId = artistId,
        artworkUrl = artworkUrl,
        streamUrl = streamUrl,
        genre = genre,
        durationSec = durationSec.toInt(),
        isDownloadable = downloadable
    )
}

@Keep
@IgnoreExtraProperties
data class HistoryEntryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val title: String = "",
    val artistName: String = "",
    val artistId: String = "",
    val artworkUrl: String = "",
    val streamUrl: String = "",
    val genre: String = "",
    val durationSec: Long = 0L,
    val downloadable: Boolean = false,
    val playedMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toTrack(): Track = Track(
        id = trackId,
        title = title,
        artistName = artistName,
        artistId = artistId,
        artworkUrl = artworkUrl,
        streamUrl = streamUrl,
        genre = genre,
        durationSec = durationSec.toInt(),
        isDownloadable = downloadable
    )
}
