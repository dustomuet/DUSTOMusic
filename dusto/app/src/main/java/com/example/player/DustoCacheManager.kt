package com.example.player

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.example.data.local.AudioVaultCrypto
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.DustoDao
import com.example.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
class DustoCacheManager private constructor(
    context: Context,
    private val dao: DustoDao,
    val crypto: AudioVaultCrypto,
    private val okHttpClient: OkHttpClient
) {
    private val appContext = context.applicationContext
    private val cacheDir = File(appContext.cacheDir, "dusto_stream_cache").apply { mkdirs() }
    private val databaseProvider = StandaloneDatabaseProvider(appContext)

    val simpleCache: SimpleCache by lazy {
        SimpleCache(
            cacheDir,
            LeastRecentlyUsedCacheEvictor(200L * 1024L * 1024L),
            databaseProvider
        )
    }

    // Le client partagé force "Accept: application/json" et coupe après 20 s : inadapté aux fichiers audio.
    private val downloadClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .readTimeout(90, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("Accept", "*/*").build())
            }
            .build()
    }

    private fun fetchAudioToVault(trackId: String, url: String): Triple<File, Long, String> {
        val request = Request.Builder().url(url).header("Accept", "*/*").build()
        return downloadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Échec du téléchargement (HTTP ${response.code})")
            }
            val body = response.body ?: throw IOException("Flux audio vide")
            val type = body.contentType()?.toString()?.lowercase().orEmpty()
            if (type.contains("json") || type.contains("html") || type.startsWith("text/")) {
                throw IOException("Le serveur n'a pas renvoyé un fichier audio.")
            }
            val stored = body.byteStream().use { stream -> crypto.encryptStreamToVault(trackId, stream) }
            if (stored.second < MIN_AUDIO_BYTES) {
                stored.first.delete()
                throw IOException("Fichier audio téléchargé vide ou incomplet.")
            }
            stored
        }
    }

    private val _activeDownloads = MutableStateFlow<Set<String>>(emptySet())
    val activeDownloads: StateFlow<Set<String>> = _activeDownloads.asStateFlow()

    val downloadedTracksFlow: Flow<List<DownloadedTrackEntity>> = dao.observeDownloadedTracks()
    val totalVaultBytesFlow: Flow<Long> = dao.observeTotalDownloadBytes()

    suspend fun getLocalTrackIfDownloaded(trackId: String): DownloadedTrackEntity? =
        dao.getDownloadedTrack(trackId)

    suspend fun downloadTrack(track: Track): Result<DownloadedTrackEntity> = withContext(Dispatchers.IO) {
        if (!track.isDownloadable) {
            return@withContext Result.failure(
                IllegalStateException("Téléchargement non autorisé par les droits de ce morceau.")
            )
        }
        val urls = listOf(track.downloadUrl, track.streamUrl)
            .filter { it.startsWith("http") }
            .distinct()
        if (urls.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("URL de téléchargement indisponible."))
        }

        _activeDownloads.value = _activeDownloads.value + track.id
        try {
            var stored: Triple<File, Long, String>? = null
            var lastError: Exception? = null
            for (candidateUrl in urls) {
                try {
                    stored = fetchAudioToVault(track.id, candidateUrl)
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                }
            }
            val (vaultFile, sizeBytes, ivBase64) = stored
                ?: throw (lastError ?: IOException("Échec du téléchargement"))

            // Cache album artwork locally for true offline viewing
            val localArtPath = if (track.artworkUrl.startsWith("http")) {
                runCatching {
                    val artReq = Request.Builder().url(track.artworkUrl).build()
                    downloadClient.newCall(artReq).execute().use { artResp ->
                        if (artResp.isSuccessful) {
                            val artFile = File(
                                crypto.vaultArtDir,
                                "${track.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.jpg"
                            )
                            artResp.body?.byteStream()?.use { input ->
                                artFile.outputStream().use { output -> input.copyTo(output) }
                            }
                            artFile.toURI().toString()
                        } else ""
                    }
                }.getOrDefault("")
            } else {
                ""
            }

            val entity = DownloadedTrackEntity(
                trackId = track.id,
                title = track.title,
                artistName = track.artistName,
                artistId = track.artistId,
                artworkUrl = track.artworkUrl,
                localAudioPath = vaultFile.absolutePath,
                localArtPath = localArtPath,
                genre = track.genre,
                durationSec = track.durationSec,
                fileSizeBytes = sizeBytes,
                ivBase64 = ivBase64
            )
            dao.insertDownloadedTrack(entity)
            Result.success(entity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _activeDownloads.value = _activeDownloads.value - track.id
        }
    }

    suspend fun importLocalAudioUris(uris: List<Uri>): Result<Int> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext Result.success(0)
        try {
            var importedCount = 0
            for (uri in uris) {
                val trackId = "local_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                var title = queryDisplayName(uri)?.substringBeforeLast('.')?.trim().orEmpty()
                var artist = "Fichier local"
                var genre = "Bibliothèque locale"
                var durationSec = 0
                var embeddedArtBytes: ByteArray? = null

                val retriever = MediaMetadataRetriever()
                runCatching {
                    retriever.setDataSource(appContext, uri)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?.takeIf { it.isNotBlank() }?.let { title = it.trim() }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?.takeIf { it.isNotBlank() }?.let { artist = it.trim() }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                        ?.takeIf { it.isNotBlank() }?.let { genre = it.trim() }
                    val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    durationSec = (durMs / 1000L).toInt().coerceAtLeast(0)
                    embeddedArtBytes = retriever.embeddedPicture
                }
                runCatching { retriever.release() }

                val stream = appContext.contentResolver.openInputStream(uri) ?: continue
                val (vaultFile, sizeBytes, ivBase64) = stream.use { input ->
                    crypto.encryptStreamToVault(trackId, input)
                }
                if (sizeBytes <= 0L) {
                    vaultFile.delete()
                    continue
                }

                val localArtPath = embeddedArtBytes?.let { bytes ->
                    runCatching {
                        val artFile = File(crypto.vaultArtDir, "$trackId.jpg")
                        artFile.writeBytes(bytes)
                        artFile.toURI().toString()
                    }.getOrDefault("")
                }.orEmpty()

                dao.insertDownloadedTrack(
                    DownloadedTrackEntity(
                        trackId = trackId,
                        title = title.ifBlank { "Audio local" },
                        artistName = artist,
                        artistId = "",
                        artworkUrl = localArtPath,
                        localAudioPath = vaultFile.absolutePath,
                        localArtPath = localArtPath,
                        genre = genre,
                        durationSec = durationSec,
                        fileSizeBytes = sizeBytes,
                        ivBase64 = ivBase64
                    )
                )
                importedCount++
            }
            if (importedCount == 0) {
                Result.failure(IOException("Aucun fichier audio valide n'a pu être importé."))
            } else {
                Result.success(importedCount)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }.getOrNull()

    suspend fun deleteDownload(trackId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val entity = dao.getDownloadedTrack(trackId)
            if (entity != null) {
                File(entity.localAudioPath).delete()
                if (entity.localArtPath.startsWith("file:")) {
                    runCatching { File(java.net.URI(entity.localArtPath)).delete() }
                }
            }
            dao.deleteDownloadedTrack(trackId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteAllDownloads(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            crypto.vaultAudioDir.listFiles()?.forEach { it.delete() }
            crypto.vaultArtDir.listFiles()?.forEach { it.delete() }
            dao.deleteAllDownloadedTracks()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getStreamCacheBytes(): Long {
        return runCatching {
            simpleCache.cacheSpace
        }.getOrDefault(0L)
    }

    suspend fun clearStreamCache(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            simpleCache.keys.toList().forEach { key ->
                simpleCache.removeResource(key)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val MIN_AUDIO_BYTES = 10_000L

        @Volatile
        private var INSTANCE: DustoCacheManager? = null

        fun getInstance(
            context: Context,
            dao: DustoDao,
            okHttpClient: OkHttpClient
        ): DustoCacheManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: DustoCacheManager(
                    context = context,
                    dao = dao,
                    crypto = AudioVaultCrypto(context),
                    okHttpClient = okHttpClient
                ).also { INSTANCE = it }
            }
        }
    }
}
