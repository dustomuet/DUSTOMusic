package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class Track(
    val id: String,
    val title: String,
    val artistName: String,
    val artistId: String,
    val albumTitle: String = "",
    val albumId: String = "",
    val artworkUrl: String = "",
    val streamUrl: String = "",
    val downloadUrl: String = "",
    val genre: String = "",
    val mood: String = "",
    val durationSec: Int = 0,
    val playCount: Long = 0L,
    val releaseDate: String = "",
    val isDownloadable: Boolean = false,
    val isLocalVault: Boolean = false,
    val localVaultUri: String? = null,
    val isPreviewOnly: Boolean = false,
    val provider: String = "Audius"
)

@Immutable
data class Artist(
    val id: String,
    val name: String,
    val handle: String = "",
    val isVerified: Boolean = false,
    val bio: String = "",
    val followerCount: Int = 0,
    val trackCount: Int = 0,
    val profilePictureUrl: String = "",
    val coverPhotoUrl: String = ""
)

@Immutable
data class AlbumOrPlaylist(
    val id: String,
    val title: String,
    val description: String = "",
    val creatorName: String = "",
    val creatorId: String = "",
    val isAlbum: Boolean = false,
    val artworkUrl: String = "",
    val totalPlayCount: Long = 0L,
    val trackCount: Int = 0,
    val isCustomUserPlaylist: Boolean = false,
    val tracks: List<Track> = emptyList()
)

@Immutable
data class LyricLine(
    val timestampMs: Long,
    val text: String
)

@Immutable
data class LyricsResult(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLyrics: String? = null
) {
    val isSynced: Boolean get() = syncedLines.isNotEmpty()
}

@Immutable
data class AiDjSession(
    val djTitle: String,
    val djIntro: String,
    val vibeDescription: String,
    val searchQueries: List<String>,
    val recommendedGenres: List<String>,
    val tracks: List<Track> = emptyList()
)

enum class RepeatModeOption {
    OFF, ALL, ONE
}

@Immutable
data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val shuffleEnabled: Boolean = false,
    val volume: Float = 1f,
    val sleepTimerRemainingMs: Long? = null,
    val playbackError: String? = null
)

@Immutable
data class ListeningStats(
    val totalListeningMs: Long = 0L,
    val tracksPlayedCount: Long = 0L,
    val topGenre: String = "Aucun",
    val favoritesCount: Int = 0,
    val playlistsCount: Int = 0,
    val downloadsCount: Int = 0,
    val downloadsSizeBytes: Long = 0L
)

enum class EqPreset(val label: String, val bandsDb: List<Float>) {
    FLAT("Plat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Basse Boost", listOf(6.5f, 5.0f, 2.5f, 0f, -0.5f, 0.5f, 1.5f)),
    ELECTRO("Électro", listOf(5.0f, 3.5f, 0.5f, -1.5f, 2.0f, 4.5f, 5.5f)),
    ROCK("Rock", listOf(4.5f, 3.0f, -1.0f, -1.5f, 1.5f, 4.0f, 4.5f)),
    VOCAL("Vocal", listOf(-2.0f, -1.0f, 2.0f, 4.5f, 4.0f, 2.0f, 0.5f)),
    CLUB("Club", listOf(4.0f, 3.5f, 2.0f, 1.0f, 2.5f, 3.5f, 3.0f)),
    CLASSICAL("Classique", listOf(3.0f, 2.0f, 0f, 0.5f, 1.5f, 3.0f, 4.0f)),
    CUSTOM("Personnalisé", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f))
}

val EQ_BAND_LABELS = listOf("60Hz", "170Hz", "400Hz", "1kHz", "2.4kHz", "6kHz", "15kHz")

val MUSIC_GENRES = listOf(
    "Pop",
    "Hip-Hop/Rap",
    "Electronic",
    "French Pop",
    "Afrobeats",
    "Latin / Reggaeton",
    "R&B/Soul",
    "Rock",
    "House",
    "Techno",
    "K-Pop",
    "Indie",
    "Lo-Fi",
    "Jazz",
    "Ambient",
    "Classical",
    "Metal"
)
