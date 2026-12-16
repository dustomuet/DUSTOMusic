package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.math.BigInteger
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts offline audio files with AES-256-CTR inside app-private storage (`filesDir/vault_audio`).
 * The 256-bit data key is sealed using an AndroidKeyStore AES-GCM master key so downloaded audio
 * files cannot be recovered or played by external tools, while CTR mode supports random-access
 * byte seeking for smooth ExoPlayer scrubbing.
 */
/**
 * Les identifiants de morceaux (ex. Archive.org : "ia_trk_xxx::dossier/fichier.mp3") contiennent des
 * caractères interdits dans le "host" d'une URI : on les encode dans un paramètre de requête.
 */
object VaultUri {
    const val SCHEME = "vault"

    fun build(trackId: String): String =
        "$SCHEME://local/track?id=" + java.net.URLEncoder.encode(trackId, "UTF-8")

    fun extractTrackId(uri: android.net.Uri): String? =
        uri.getQueryParameter("id")?.takeIf { it.isNotBlank() }
            ?: uri.host?.takeIf { it.isNotBlank() }
}

class AudioVaultCrypto(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val secureRandom = SecureRandom()

    val vaultAudioDir: File by lazy {
        File(appContext.filesDir, "vault_audio").apply { mkdirs() }
    }

    val vaultArtDir: File by lazy {
        File(appContext.filesDir, "vault_art").apply { mkdirs() }
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    @Synchronized
    private fun getOrCreateDataKey(): SecretKey {
        val wrappedBase64 = prefs.getString(PREF_WRAPPED_KEY, null)
        val wrapIvBase64 = prefs.getString(PREF_WRAP_IV, null)
        val masterKey = getOrCreateMasterKey()

        if (!wrappedBase64.isNullOrBlank() && !wrapIvBase64.isNullOrBlank()) {
            return try {
                val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
                val iv = Base64.decode(wrapIvBase64, Base64.NO_WRAP)
                cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(128, iv))
                val rawKey = cipher.doFinal(Base64.decode(wrappedBase64, Base64.NO_WRAP))
                SecretKeySpec(rawKey, "AES")
            } catch (_: Exception) {
                generateAndPersistDataKey(masterKey)
            }
        }
        return generateAndPersistDataKey(masterKey)
    }

    private fun generateAndPersistDataKey(masterKey: SecretKey): SecretKey {
        val rawKey = ByteArray(32).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey)
        val wrapped = cipher.doFinal(rawKey)
        prefs.edit()
            .putString(PREF_WRAPPED_KEY, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .putString(PREF_WRAP_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .commit()
        return SecretKeySpec(rawKey, "AES")
    }

    /**
     * Encrypts [inputStream] to a private `.dusto` vault file and returns (file, fileSize, ivBase64).
     */
    fun encryptStreamToVault(trackId: String, inputStream: InputStream): Triple<File, Long, String> {
        val iv = ByteArray(16).also { secureRandom.nextBytes(it) }
        val dataKey = getOrCreateDataKey()
        val cipher = Cipher.getInstance(CTR_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, dataKey, IvParameterSpec(iv))

        val safeId = trackId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val targetFile = File(vaultAudioDir, "$safeId.dusto")
        val tempFile = File(vaultAudioDir, "$safeId.dusto.tmp")

        var totalBytes = 0L
        try {
            CipherInputStream(inputStream, cipher).use { cis ->
                tempFile.outputStream().use { fos ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = cis.read(buffer)
                        if (read == -1) break
                        fos.write(buffer, 0, read)
                        totalBytes += read
                    }
                    fos.flush()
                }
            }
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
        if (targetFile.exists()) targetFile.delete()
        tempFile.renameTo(targetFile)

        return Triple(targetFile, totalBytes, Base64.encodeToString(iv, Base64.NO_WRAP))
    }

    /**
     * Creates a CTR Cipher positioned at [byteOffset] so ExoPlayer can seek arbitrarily.
     */
    fun openRandomAccessDecryptor(file: File, ivBase64: String, byteOffset: Long): VaultRandomAccessReader {
        val baseIv = Base64.decode(ivBase64, Base64.NO_WRAP)
        val blockIndex = byteOffset / 16L
        val offsetInBlock = (byteOffset % 16L).toInt()
        val adjustedIv = incrementCounterIv(baseIv, blockIndex)

        val cipher = Cipher.getInstance(CTR_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateDataKey(), IvParameterSpec(adjustedIv))

        val raf = RandomAccessFile(file, "r")
        raf.seek(blockIndex * 16L)
        if (offsetInBlock > 0) {
            val discard = ByteArray(offsetInBlock)
            raf.readFully(discard)
            cipher.update(discard)
        }
        return VaultRandomAccessReader(raf, cipher, file.length() - byteOffset)
    }

    private fun incrementCounterIv(baseIv: ByteArray, blockIncrement: Long): ByteArray {
        if (blockIncrement == 0L) return baseIv
        val baseInt = BigInteger(1, baseIv)
        val incremented = baseInt.add(BigInteger.valueOf(blockIncrement))
        val raw = incremented.toByteArray()
        val result = ByteArray(16)
        val copyLen = minOf(raw.size, 16)
        System.arraycopy(raw, raw.size - copyLen, result, 16 - copyLen, copyLen)
        return result
    }

    class VaultRandomAccessReader(
        private val raf: RandomAccessFile,
        private val cipher: Cipher,
        val remainingBytes: Long
    ) {
        fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val encrypted = ByteArray(length)
            val bytesRead = raf.read(encrypted, 0, length)
            if (bytesRead <= 0) return -1
            val decrypted = cipher.update(encrypted, 0, bytesRead) ?: ByteArray(0)
            System.arraycopy(decrypted, 0, buffer, offset, decrypted.size)
            return decrypted.size
        }

        fun close() {
            raf.close()
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "dusto_vault_master_key_v1"
        private const val PREFS_NAME = "dusto_vault_keys"
        private const val PREF_WRAPPED_KEY = "wrapped_data_key"
        private const val PREF_WRAP_IV = "wrapped_data_iv"
        private const val GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val CTR_TRANSFORMATION = "AES/CTR/NoPadding"
    }
}
