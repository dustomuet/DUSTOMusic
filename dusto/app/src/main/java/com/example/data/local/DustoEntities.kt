package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.Track

@Entity(tableName = "downloaded_tracks")
data class DownloadedTrackEntity(
    @PrimaryKey val trackId: String,
    val title: String,
    val artistName: String,
    val artistId: String,
    val artworkUrl: String,
    val localAudioPath: String,
    val localArtPath: String,
    val genre: String,
    val durationSec: Int,
    val fileSizeBytes: Long,
    val ivBase64: String,
    val downloadedAtMs: Long = System.currentTimeMillis()
) {
    fun toTrack(): Track = Track(
        id = trackId,
        title = title,
        artistName = artistName,
        artistId = artistId,
        artworkUrl = localArtPath.ifBlank { artworkUrl },
        streamUrl = VaultUri.build(trackId),
        genre = genre,
        durationSec = durationSec,
        isDownloadable = true,
        isLocalVault = true,
        localVaultUri = VaultUri.build(trackId),
        provider = when {
            trackId.startsWith("local_") -> "Fichier local"
            trackId.startsWith("ia_trk_") -> "Archive.org"
            else -> "Audius"
        }
    )
}

@Entity(tableName = "cached_catalog_tracks")
data class CachedTrackEntity(
    @PrimaryKey val cacheKey: String,
    val trackId: String,
    val sectionKey: String,
    val title: String,
    val artistName: String,
    val artistId: String,
    val artworkUrl: String,
    val streamUrl: String,
    val downloadUrl: String,
    val genre: String,
    val durationSec: Int,
    val playCount: Long,
    val isDownloadable: Boolean,
    val cachedAtMs: Long = System.currentTimeMillis()
) {
    fun toTrack(): Track {
        val isDz = trackId.startsWith("dz_trk_")
        val isYt = trackId.startsWith("yt_vid_")
        return Track(
            id = trackId,
            title = title,
            artistName = artistName,
            artistId = artistId,
            artworkUrl = artworkUrl,
            streamUrl = streamUrl,
            downloadUrl = downloadUrl,
            genre = genre,
            durationSec = durationSec,
            playCount = playCount,
            isDownloadable = isDownloadable && !isDz && !isYt,
            isPreviewOnly = isDz,
            provider = when {
                isYt -> "YouTube"
                isDz -> "Deezer"
                trackId.startsWith("ia_trk_") -> "Archive.org"
                trackId.startsWith("rb_stn_") -> "Radio 24/7"
                else -> "Audius"
            }
        )
    }
}

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAtMs: Long = System.currentTimeMillis()
)
