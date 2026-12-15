package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.remote.extractYouTubeVideoId
import com.example.model.LyricsResult
import com.example.model.PlaybackUiState
import com.example.model.RepeatModeOption
import com.example.model.Track
import com.example.player.YouTubeMusicLauncher
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.YouTubeEmbedController
import com.example.ui.components.YouTubeEmbedPlayer
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.DustoBlack
import com.example.ui.theme.DustoCrimson
import com.example.ui.theme.DustoCrimsonGlow
import com.example.ui.theme.DustoSilver
import com.example.ui.theme.DustoWhite
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPlayerScreen(
    playbackState: PlaybackUiState,
    lyricsState: UiState<LyricsResult>,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    onClose: () -> Unit,
    onSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onDownloadClick: (Track) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenEqualizer: () -> Unit,
    onLoadLyrics: () -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onYouTubeControllerReady: (YouTubeEmbedController) -> Unit = {},
    onYouTubeSnapshot: (Boolean, Boolean, Long, Long) -> Unit = { _, _, _, _ -> },
    onYouTubeTrackEnded: () -> Unit = {},
    onYouTubeEmbedError: (Int) -> Unit = {}
) {
    val track = playbackState.currentTrack
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var showLyrics by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(track?.id, showLyrics) {
        if (track != null && showLyrics) {
            onLoadLyrics()
        }
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            containerColor = Color(0xFF151720),
            title = { Text("Minuterie de sommeil", color = DustoWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val remaining = playbackState.sleepTimerRemainingMs
                    if (remaining != null) {
                        Text(
                            text = "Temps restant : ${formatDurationMs(remaining)}",
                            color = DustoCrimsonGlow,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    listOf(10, 15, 30, 45, 60).forEach { mins ->
                        TextButton(
                            onClick = {
                                onStartSleepTimer(mins)
                                showSleepDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("$mins minutes", color = DustoWhite)
                        }
                    }
                }
            },
            confirmButton = {
                if (playbackState.sleepTimerRemainingMs != null) {
                    TextButton(onClick = {
                        onCancelSleepTimer()
                        showSleepDialog = false
                    }) { Text("Désactiver", color = DustoCrimsonGlow) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("Fermer", color = DustoSilver) }
            }
        )
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = Color(0xFF101219)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "File d'attente (${playbackState.queue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = DustoWhite
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    itemsIndexed(playbackState.queue) { index, qTrack ->
                        val active = index == playbackState.currentIndex
                        LiquidGlassSurface(
                            cornerRadius = 14.dp,
                            crimsonAccent = active,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToQueueIndex(index) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) DustoCrimsonGlow else DustoSilver,
                                    modifier = Modifier.width(28.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = qTrack.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (active) DustoCrimsonGlow else DustoWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = qTrack.artistName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = DustoSilver,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!active) {
                                    IconButton(onClick = { onRemoveFromQueue(index) }) {
                                        Icon(Icons.Default.Close, contentDescription = "Retirer", tint = DustoSilver)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DustoBlack)
    ) {
        if (track?.artworkUrl?.isNotBlank() == true) {
            AsyncImage(
                model = track.artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(48.dp)
                    .alpha(0.35f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x88060608), Color(0xCC0A0B0F), DustoBlack)
                    )
                )
        )

        if (track == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = DustoSilver, modifier = Modifier.size(64.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text("Aucun morceau en cours de lecture", style = MaterialTheme.typography.titleLarge, color = DustoWhite)
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onClose) { Text("Retour à l'accueil", color = DustoCrimsonGlow) }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .widthIn(max = 540.dp)
                    .align(Alignment.Center),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_collapse_btn")
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Réduire", tint = DustoWhite, modifier = Modifier.size(30.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = when {
                                track.isLocalVault -> "COFFRE HORS LIGNE"
                                track.provider == "Radio 24/7" -> "RADIO EN DIRECT • 24/7"
                                track.provider == "Spotify" -> "APERÇU SPOTIFY • 30S"
                                track.isPreviewOnly -> "EXTRAIT CATALOGUE • 30S"
                                else -> "LECTURE DUSTØ"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (track.isLocalVault || track.provider == "Radio 24/7") SuccessGreen else DustoCrimsonGlow
                        )
                        if (playbackState.sleepTimerRemainingMs != null) {
                            Text(
                                text = "Sommeil : ${formatDurationMs(playbackState.sleepTimerRemainingMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DustoSilver
                            )
                        }
                    }
                    Row {
                        IconButton(
                            onClick = { showSleepDialog = true },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.Bedtime,
                                contentDescription = "Minuterie de sommeil",
                                tint = if (playbackState.sleepTimerRemainingMs != null) DustoCrimsonGlow else DustoWhite
                            )
                        }
                        IconButton(
                            onClick = onOpenEqualizer,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Equalizer, contentDescription = "Égaliseur", tint = DustoWhite)
                        }
                    }
                }

                // Center Artwork OR Official Embed Player / Synced Lyrics
                val ytVideoId = remember(track.id, track.streamUrl, track.provider) {
                    if (track.provider == "YouTube" || track.id.startsWith("yt_vid_")) {
                        extractYouTubeVideoId(track.streamUrl) ?: track.id.removePrefix("yt_vid_")
                    } else null
                }?.takeIf { it.isNotBlank() }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (ytVideoId != null) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            LiquidGlassSurface(
                                cornerRadius = 22.dp,
                                crimsonAccent = playbackState.isPlaying,
                                modifier = if (showLyrics) {
                                    Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                } else {
                                    Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .align(Alignment.CenterHorizontally)
                                }
                            ) {
                                YouTubeEmbedPlayer(
                                    videoId = ytVideoId,
                                    onControllerReady = onYouTubeControllerReady,
                                    onPlaybackSnapshot = onYouTubeSnapshot,
                                    onTrackEnded = onYouTubeTrackEnded,
                                    onEmbedError = onYouTubeEmbedError
                                )
                            }
                            if (showLyrics) {
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    SyncedLyricsPane(
                                        lyricsState = lyricsState,
                                        positionMs = playbackState.positionMs,
                                        onSeekToMs = onSeek
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Streaming vidéo • sans téléchargement",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DustoSilver,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            uriHandler.openUri("https://www.youtube.com/watch?v=$ytVideoId")
                                        },
                                        modifier = Modifier.testTag("open_youtube_external_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null,
                                            tint = DustoCrimsonGlow,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Ouvrir sur YouTube", color = DustoCrimsonGlow)
                                    }
                                }
                            }
                        }
                    } else if (!showLyrics) {
                        LiquidGlassSurface(
                            cornerRadius = 28.dp,
                            crimsonAccent = playbackState.isPlaying,
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .aspectRatio(1f)
                        ) {
                            if (track.artworkUrl.isNotBlank()) {
                                AsyncImage(
                                    model = track.artworkUrl,
                                    contentDescription = "Pochette de ${track.title}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = DustoSilver, modifier = Modifier.size(72.dp))
                                }
                            }
                        }
                    } else {
                        SyncedLyricsPane(
                            lyricsState = lyricsState,
                            positionMs = playbackState.positionMs,
                            onSeekToMs = onSeek
                        )
                    }
                }

                // Track Metadata + Fav + Download
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = track.artistId.isNotBlank()) {
                                    onOpenArtist(track.artistId)
                                }
                        ) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = DustoWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artistName,
                                style = MaterialTheme.typography.titleMedium,
                                color = DustoSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onDownloadClick(track) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (isDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                                contentDescription = "Télécharger",
                                tint = if (isDownloaded) SuccessGreen else DustoSilver
                            )
                        }
                        IconButton(
                            onClick = { onToggleFavorite(track) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favori",
                                tint = if (isFavorite) DustoCrimson else DustoSilver
                            )
                        }
                    }

                    if (track.provider == "Spotify" || track.isPreviewOnly) {
                        TextButton(
                            onClick = { YouTubeMusicLauncher.openTrack(context, track) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("full_player_open_yt_music_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = DustoCrimsonGlow,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Écouter sur YouTube Music", color = DustoCrimsonGlow)
                        }
                    }

                    // Progress Slider
                    val isLiveRadio = track.provider == "Radio 24/7"
                    val durationMs = playbackState.durationMs.coerceAtLeast(1L)
                    val currentFraction = if (isLiveRadio) {
                        1f
                    } else if (isScrubbing) {
                        scrubPosition
                    } else {
                        (playbackState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    }

                    Slider(
                        value = currentFraction,
                        enabled = !isLiveRadio,
                        onValueChange = {
                            if (!isLiveRadio) {
                                isScrubbing = true
                                scrubPosition = it
                            }
                        },
                        onValueChangeFinished = {
                            if (!isLiveRadio) {
                                onSeek((scrubPosition * durationMs).toLong())
                                isScrubbing = false
                            }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = DustoWhite,
                            activeTrackColor = if (isLiveRadio) SuccessGreen else DustoCrimson,
                            inactiveTrackColor = Color(0x44FFFFFF)
                        ),
                        modifier = Modifier.testTag("player_progress_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDurationMs(
                                if (isScrubbing) (scrubPosition * durationMs).toLong() else playbackState.positionMs
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = DustoSilver
                        )
                        Text(
                            text = if (isLiveRadio) "EN DIRECT 24/7" else formatDurationMs(playbackState.durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isLiveRadio) SuccessGreen else DustoSilver
                        )
                    }

                    // Transport Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleShuffle,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = "Lecture aléatoire",
                                tint = if (playbackState.shuffleEnabled) DustoCrimsonGlow else DustoSilver
                            )
                        }
                        IconButton(
                            onClick = onPrevious,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Précédent",
                                tint = DustoWhite,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Surface(
                            onClick = onTogglePlayPause,
                            shape = CircleShape,
                            color = DustoCrimson,
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("full_player_play_pause")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (playbackState.isBuffering) {
                                    CircularProgressIndicator(color = DustoWhite, modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                                } else {
                                    Icon(
                                        imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (playbackState.isPlaying) "Pause" else "Lecture",
                                        tint = DustoWhite,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onNext,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Suivant",
                                tint = DustoWhite,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleRepeat,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (playbackState.repeatMode == RepeatModeOption.ONE) {
                                    Icons.Default.RepeatOne
                                } else {
                                    Icons.Default.Repeat
                                },
                                contentDescription = "Répétition",
                                tint = if (playbackState.repeatMode != RepeatModeOption.OFF) DustoCrimsonGlow else DustoSilver
                            )
                        }
                    }

                    // Volume Slider & Bottom Action Row (Lyrics + Queue)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Volume",
                            tint = DustoSilver,
                            modifier = Modifier.size(20.dp)
                        )
                        Slider(
                            value = playbackState.volume,
                            onValueChange = onVolumeChange,
                            colors = SliderDefaults.colors(
                                thumbColor = DustoWhite,
                                activeTrackColor = DustoWhite,
                                inactiveTrackColor = Color(0x33FFFFFF)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("player_volume_slider")
                        )
                        IconButton(
                            onClick = { showLyrics = !showLyrics },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_lyrics_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lyrics,
                                contentDescription = "Paroles",
                                tint = if (showLyrics) DustoCrimsonGlow else DustoSilver
                            )
                        }
                        IconButton(
                            onClick = { showQueueSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_queue_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = "File d'attente",
                                tint = DustoSilver
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricsPane(
    lyricsState: UiState<LyricsResult>,
    positionMs: Long,
    onSeekToMs: (Long) -> Unit
) {
    LiquidGlassSurface(
        cornerRadius = 24.dp,
        modifier = Modifier.fillMaxSize()
    ) {
        when (lyricsState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DustoCrimson)
                }
            }
            is UiState.Error -> {
                Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    Text(lyricsState.message, color = DustoSilver, style = MaterialTheme.typography.bodyLarge)
                }
            }
            is UiState.Success -> {
                val result = lyricsState.data
                if (result.isSynced) {
                    val activeIndex = result.syncedLines.indexOfLast { it.timestampMs <= positionMs }
                    val listState = rememberLazyListState()
                    LaunchedEffect(activeIndex) {
                        if (activeIndex >= 0) {
                            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                        }
                    }
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(result.syncedLines) { idx, line ->
                            val isActive = idx == activeIndex
                            Text(
                                text = line.text,
                                fontSize = if (isActive) 21.sp else 16.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (isActive) DustoWhite else DustoSilver.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSeekToMs(line.timestampMs) }
                            )
                        }
                    }
                } else if (!result.plainLyrics.isNullOrBlank()) {
                    LazyColumn(
                        contentPadding = PaddingValues(20.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Text(
                                text = result.plainLyrics,
                                style = MaterialTheme.typography.bodyLarge,
                                color = DustoWhite,
                                lineHeight = 26.sp
                            )
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Paroles non disponibles pour ce morceau.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = DustoSilver
                        )
                    }
                }
            }
        }
    }
}
