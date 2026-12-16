package com.example.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.data.local.DustoDatabase
import com.example.data.remote.AudiusServiceManager
import com.example.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Téléchargement d'un titre autorisé dans un service de premier plan indépendant du lecteur. */
class DustoDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var cache: DustoCacheManager

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val db = DustoDatabase.getInstance(applicationContext)
        val api = AudiusServiceManager()
        cache = DustoCacheManager.getInstance(applicationContext, db.dustoDao(), api.okHttpClient)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_DOWNLOAD) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Morceau" }
        startForeground(NOTIFICATION_ID, notification("Téléchargement : $title"))
        val track = intent.toTrack()
        if (track == null || !track.isDownloadable) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        scope.launch {
            val result = cache.downloadTrack(track)
            val message = if (result.isSuccess) "Disponible hors ligne : ${track.title}" else
                "Échec : ${result.exceptionOrNull()?.localizedMessage ?: "source indisponible"}"
            val manager = getSystemService(NotificationManager::class.java)
            manager.notify(NOTIFICATION_ID, notification(message).apply { flags = flags or Notification.FLAG_AUTO_CANCEL })
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun Intent.toTrack(): Track? {
        val id = getStringExtra(EXTRA_ID) ?: return null
        val stream = getStringExtra(EXTRA_STREAM).orEmpty()
        return Track(
            id = id,
            title = getStringExtra(EXTRA_TITLE).orEmpty(),
            artistName = getStringExtra(EXTRA_ARTIST).orEmpty(),
            artistId = getStringExtra(EXTRA_ARTIST_ID).orEmpty(),
            albumTitle = getStringExtra(EXTRA_ALBUM).orEmpty(),
            artworkUrl = getStringExtra(EXTRA_ARTWORK).orEmpty(),
            streamUrl = stream,
            downloadUrl = getStringExtra(EXTRA_DOWNLOAD).orEmpty(),
            genre = getStringExtra(EXTRA_GENRE).orEmpty(),
            durationSec = getIntExtra(EXTRA_DURATION, 0),
            isDownloadable = getBooleanExtra(EXTRA_ALLOWED, false),
            provider = getStringExtra(EXTRA_PROVIDER).orEmpty()
        )
    }

    private fun notification(message: String): Notification = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle("DUSTØ — Téléchargement")
        .setContentText(message)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Téléchargements DUSTØ", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        const val ACTION_DOWNLOAD = "com.example.dusto.DOWNLOAD_TRACK"
        const val EXTRA_ID = "track_id"
        const val EXTRA_TITLE = "track_title"
        const val EXTRA_ARTIST = "track_artist"
        const val EXTRA_ARTIST_ID = "track_artist_id"
        const val EXTRA_ALBUM = "track_album"
        const val EXTRA_ARTWORK = "track_artwork"
        const val EXTRA_STREAM = "track_stream"
        const val EXTRA_DOWNLOAD = "track_download"
        const val EXTRA_GENRE = "track_genre"
        const val EXTRA_DURATION = "track_duration"
        const val EXTRA_ALLOWED = "track_allowed"
        const val EXTRA_PROVIDER = "track_provider"
        private const val CHANNEL_ID = "dusto_downloads"
        private const val NOTIFICATION_ID = 4207

        fun intent(context: android.content.Context, track: Track): Intent =
            Intent(context, DustoDownloadService::class.java).apply {
                action = ACTION_DOWNLOAD
                putExtra(EXTRA_ID, track.id)
                putExtra(EXTRA_TITLE, track.title)
                putExtra(EXTRA_ARTIST, track.artistName)
                putExtra(EXTRA_ARTIST_ID, track.artistId)
                putExtra(EXTRA_ALBUM, track.albumTitle)
                putExtra(EXTRA_ARTWORK, track.artworkUrl)
                putExtra(EXTRA_STREAM, track.streamUrl)
                putExtra(EXTRA_DOWNLOAD, track.downloadUrl)
                putExtra(EXTRA_GENRE, track.genre)
                putExtra(EXTRA_DURATION, track.durationSec)
                putExtra(EXTRA_ALLOWED, track.isDownloadable)
                putExtra(EXTRA_PROVIDER, track.provider)
            }
    }
}
