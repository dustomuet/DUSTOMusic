package com.example.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.data.local.DustoDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.remote.AudiusServiceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class DustoPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val equalizerManager = EqualizerManager()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()

        val db = DustoDatabase.getInstance(applicationContext)
        val audiusManager = AudiusServiceManager()
        val cacheManager = DustoCacheManager.getInstance(
            context = applicationContext,
            dao = db.dustoDao(),
            okHttpClient = audiusManager.okHttpClient
        )
        val settingsStore = SettingsDataStore(applicationContext)

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("DustoMusic/1.0 (Android)")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)

        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(cacheManager.simpleCache)
            .setUpstreamDataSourceFactory(httpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val vaultFactory = EncryptedVaultDataSource.Factory(
            dao = db.dustoDao(),
            crypto = cacheManager.crypto
        )

        val compositeFactory = DataSource.Factory {
            RoutingDataSource(vaultFactory.createDataSource(), cacheDataSourceFactory.createDataSource())
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(compositeFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            // Keep the CPU awake while audio is playing with the screen off.
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                equalizerManager.attachToAudioSession(audioSessionId)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    equalizerManager.attachToAudioSession(player.audioSessionId)
                }
            }
        })

        serviceScope.launch {
            settingsStore.settingsFlow.collectLatest { settings ->
                equalizerManager.applySettings(settings)
            }
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val sessionPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = mediaSession?.player
        // Removing the activity from Recents must not kill an active music session.
        if (p == null || (!p.playWhenReady && p.mediaItemCount == 0)) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        equalizerManager.release()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private class RoutingDataSource(
        private val vaultDataSource: DataSource,
        private val networkCacheDataSource: DataSource
    ) : DataSource {
        private var active: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            vaultDataSource.addTransferListener(transferListener)
            networkCacheDataSource.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val target = if (dataSpec.uri.scheme == "vault") {
                vaultDataSource
            } else {
                networkCacheDataSource
            }
            active = target
            return target.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        }

        override fun getUri() = active?.uri

        override fun close() {
            try {
                active?.close()
            } finally {
                active = null
            }
        }
    }
}
