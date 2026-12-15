package com.example.player

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.DustoDao
import com.example.model.PlaybackUiState
import com.example.model.RepeatModeOption
import com.example.model.Track
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PlayerController(
    context: Context,
    private val dao: DustoDao,
    private val resolveTrackStream: suspend (Track) -> Track = { it },
    private val onTrackPlayedEnough: (Track, Long) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null

    private var currentTrackList: MutableList<Track> = mutableListOf()
    private var pendingPlayStartIndex: Int? = null
    private var lastRecordedTrackId: String? = null
    private var currentTrackAccumulatedMs: Long = 0L

    private val _state = MutableStateFlow(
        PlaybackUiState(volume = readSystemMediaVolumeNormalized())
    )
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    init {
        connectToService()
    }

    private fun readSystemMediaVolumeNormalized(): Float {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
    }

    private fun connectToService() {
        val token = SessionToken(appContext, ComponentName(appContext, DustoPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { controller ->
                    mediaController = controller
                    controller.addListener(playerListener)
                    val pendingStart = pendingPlayStartIndex
                    if (pendingStart != null && currentTrackList.isNotEmpty()) {
                        pendingPlayStartIndex = null
                        controller.setMediaItems(currentTrackList.map { it.toMediaItem() }, pendingStart, 0L)
                        controller.prepare()
                        controller.play()
                    }
                    syncFromController(controller)
                    startTicker()
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            flushListeningHistoryIfEligible()
            currentTrackAccumulatedMs = 0L
            lastRecordedTrackId = null
            mediaController?.let { syncFromController(it) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    playbackError = "Erreur de lecture audio : ${error.errorCodeName}. Vérifiez votre connexion."
                )
            }
        }
    }

    private fun syncFromController(controller: MediaController) {
        val index = controller.currentMediaItemIndex
        val activeTrack = currentTrackList.getOrNull(index)
        val duration = controller.duration.takeIf { it > 0L }
            ?: activeTrack?.durationSec?.toLong()?.times(1000L)
            ?: 0L
        val repeat = when (controller.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatModeOption.ALL
            Player.REPEAT_MODE_ONE -> RepeatModeOption.ONE
            else -> RepeatModeOption.OFF
        }
        _state.update {
            it.copy(
                currentTrack = activeTrack,
                queue = currentTrackList.toList(),
                currentIndex = index,
                isPlaying = controller.isPlaying,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = duration.coerceAtLeast(0L),
                repeatMode = repeat,
                shuffleEnabled = controller.shuffleModeEnabled
            )
        }
    }

    private fun startTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (true) {
                val controller = mediaController
                if (controller != null) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0L }
                        ?: _state.value.currentTrack?.durationSec?.toLong()?.times(1000L)
                        ?: 0L
                    if (controller.isPlaying) {
                        currentTrackAccumulatedMs += 250L
                        val track = _state.value.currentTrack
                        if (track != null && lastRecordedTrackId != track.id && currentTrackAccumulatedMs >= 5000L) {
                            lastRecordedTrackId = track.id
                            onTrackPlayedEnough(track, currentTrackAccumulatedMs)
                        }
                    }
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            isPlaying = controller.isPlaying,
                            volume = readSystemMediaVolumeNormalized()
                        )
                    }
                }
                delay(250L)
            }
        }
    }

    private fun flushListeningHistoryIfEligible() {
        val prevTrack = _state.value.currentTrack ?: return
        if (lastRecordedTrackId != prevTrack.id && currentTrackAccumulatedMs >= 3000L) {
            lastRecordedTrackId = prevTrack.id
            onTrackPlayedEnough(prevTrack, currentTrackAccumulatedMs)
        }
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0, offlineOnly: Boolean = false) {
        if (tracks.isEmpty()) return
        scope.launch {
            val resolvedTracks = coroutineScope {
                tracks.map { track ->
                    async {
                        val local = dao.getDownloadedTrack(track.id)
                        if (local != null) {
                            local.toTrack()
                        } else if (offlineOnly) {
                            null
                        } else {
                            resolveTrackStream(track)
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            if (resolvedTracks.isEmpty()) {
                _state.update {
                    it.copy(playbackError = "Mode hors ligne actif : ce morceau n'est pas téléchargé.")
                }
                return@launch
            }

            val safeStart = startIndex.coerceIn(0, resolvedTracks.lastIndex)
            currentTrackList = resolvedTracks.toMutableList()
            lastRecordedTrackId = null
            currentTrackAccumulatedMs = 0L

            val mediaItems = resolvedTracks.map { it.toMediaItem() }
            val controller = mediaController
            if (controller != null) {
                pendingPlayStartIndex = null
                _state.update { it.copy(playbackError = null) }
                controller.setMediaItems(mediaItems, safeStart, 0L)
                controller.prepare()
                controller.play()
                syncFromController(controller)
            } else {
                pendingPlayStartIndex = safeStart
                if (controllerFuture == null || controllerFuture?.isDone == true) {
                    connectToService()
                }
                _state.update {
                    it.copy(
                        currentTrack = resolvedTracks[safeStart],
                        queue = resolvedTracks,
                        currentIndex = safeStart,
                        playbackError = null
                    )
                }
            }
        }
    }

    fun addToQueue(track: Track) {
        scope.launch {
            val local = dao.getDownloadedTrack(track.id)
            val resolved = local?.toTrack() ?: resolveTrackStream(track)
            currentTrackList.add(resolved)
            mediaController?.addMediaItem(resolved.toMediaItem())
            _state.update { it.copy(queue = currentTrackList.toList()) }
        }
    }

    fun removeFromQueue(index: Int) {
        if (index !in currentTrackList.indices) return
        if (index == _state.value.currentIndex && currentTrackList.size == 1) return
        currentTrackList.removeAt(index)
        mediaController?.removeMediaItem(index)
        _state.update { it.copy(queue = currentTrackList.toList()) }
    }

    fun jumpToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index !in currentTrackList.indices) return
        controller.seekToDefaultPosition(index)
        controller.play()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_IDLE && currentTrackList.isNotEmpty()) {
                controller.prepare()
            }
            controller.play()
        }
    }

    fun pauseIfPlaying() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        }
    }

    fun next() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
            controller.play()
        }
    }

    fun previous() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3000L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
            controller.play()
        } else {
            controller.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun toggleRepeatMode() {
        val controller = mediaController ?: return
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
    }

    fun setVolume(normalized: Float) {
        val clamped = normalized.coerceIn(0f, 1f)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (clamped * maxVol).toInt().coerceIn(0, maxVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        mediaController?.volume = 1f
        _state.update { it.copy(volume = clamped) }
    }

    fun startSleepTimer(minutes: Int, fadeOut: Boolean = true) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingMs = null) }
            mediaController?.volume = 1f
            return
        }
        val totalMs = minutes * 60_000L
        sleepTimerJob = scope.launch {
            var remaining = totalMs
            while (remaining > 0L) {
                _state.update { it.copy(sleepTimerRemainingMs = remaining) }
                if (fadeOut && remaining <= 10_000L) {
                    mediaController?.volume = (remaining / 10_000f).coerceIn(0.05f, 1f)
                }
                delay(1000L)
                remaining -= 1000L
            }
            mediaController?.pause()
            mediaController?.volume = 1f
            _state.update { it.copy(sleepTimerRemainingMs = null) }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        mediaController?.volume = 1f
        _state.update { it.copy(sleepTimerRemainingMs = null) }
    }

    fun clearError() {
        _state.update { it.copy(playbackError = null) }
    }

    private fun Track.toMediaItem(): MediaItem {
        val uriString = localVaultUri ?: streamUrl
        val extras = Bundle().apply {
            putString("track_id", id)
            putString("artist_id", artistId)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artistName)
            .setAlbumTitle(albumTitle.ifBlank { genre.ifBlank { "Dustø Music" } })
            .apply {
                if (artworkUrl.isNotBlank()) {
                    setArtworkUri(Uri.parse(artworkUrl))
                }
            }
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(uriString)
            .setMediaMetadata(metadata)
            .build()
    }

    fun release() {
        positionTickerJob?.cancel()
        sleepTimerJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        scope.coroutineContext[Job]?.cancel()
    }
}
