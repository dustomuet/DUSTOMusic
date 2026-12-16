package com.example.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.example.data.local.AudioVaultCrypto
import com.example.data.local.DustoDao
import com.example.data.local.VaultUri
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException

@OptIn(UnstableApi::class)
class EncryptedVaultDataSource(
    private val dao: DustoDao,
    private val crypto: AudioVaultCrypto
) : BaseDataSource(/* isNetwork = */ false) {

    private var currentUri: Uri? = null
    private var reader: AudioVaultCrypto.VaultRandomAccessReader? = null
    private var bytesRemaining: Long = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        currentUri = uri
        val trackId = VaultUri.extractTrackId(uri)
            ?: throw IOException("URI de coffre invalide: $uri")

        val entity = runBlocking { dao.getDownloadedTrack(trackId) }
            ?: throw IOException("Morceau hors ligne introuvable: $trackId")

        val file = File(entity.localAudioPath)
        if (!file.exists()) {
            throw IOException("Fichier chiffré manquant: ${file.name}")
        }

        val totalSize = file.length()
        if (dataSpec.position >= totalSize) {
            throw IOException("Position hors limites: ${dataSpec.position} >= $totalSize")
        }

        transferInitializing(dataSpec)
        val decryptor = crypto.openRandomAccessDecryptor(file, entity.ivBase64, dataSpec.position)
        reader = decryptor
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(dataSpec.length, decryptor.remainingBytes)
        } else {
            decryptor.remainingBytes
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val toRead = minOf(length.toLong(), bytesRemaining).toInt()
        val read = reader?.read(buffer, offset, toRead) ?: return C.RESULT_END_OF_INPUT
        if (read <= 0) return C.RESULT_END_OF_INPUT

        bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        try {
            reader?.close()
        } finally {
            reader = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    class Factory(
        private val dao: DustoDao,
        private val crypto: AudioVaultCrypto
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = EncryptedVaultDataSource(dao, crypto)
    }
}
