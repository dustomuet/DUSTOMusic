package com.example.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.util.Log
import com.example.data.local.AppSettingsState

private const val TAG = "EqualizerManager"

/**
 * Manages real Android AudioEffect DSP (Equalizer + BassBoost + Virtualizer) bound to
 * ExoPlayer's audioSessionId. Maps our 7 UI frequency bands (60Hz..15kHz) cleanly onto
 * whatever hardware band count the device DSP supports.
 */
class EqualizerManager {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var boundSessionId: Int = 0
    private var latestSettings: AppSettingsState = AppSettingsState()

    private val uiBandCenterFreqsHz = floatArrayOf(60f, 170f, 400f, 1000f, 2400f, 6000f, 15000f)

    @Synchronized
    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == boundSessionId) return
        release()
        boundSessionId = audioSessionId
        try {
            equalizer = Equalizer(0, audioSessionId)
            bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
            virtualizer = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
            applySettings(latestSettings)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to attach Equalizer to audio session $audioSessionId", e)
        }
    }

    @Synchronized
    fun applySettings(settings: AppSettingsState) {
        latestSettings = settings
        val eq = equalizer ?: return
        try {
            eq.enabled = settings.eqEnabled
            val numBands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minMb = range[0].toFloat()
            val maxMb = range[1].toFloat()

            for (bandIdx in 0 until numBands) {
                val centerHz = eq.getCenterFreq(bandIdx.toShort()) / 1000f
                val targetDb = interpolateUiGainDb(centerHz, settings.eqBandsDb)
                // Map -12..+12 dB into device millibel range
                val normalized = (targetDb / 12f).coerceIn(-1f, 1f)
                val targetMb = if (normalized >= 0f) {
                    (normalized * maxMb).toInt()
                } else {
                    (-normalized * minMb).toInt()
                }.coerceIn(range[0].toInt(), range[1].toInt()).toShort()
                eq.setBandLevel(bandIdx.toShort(), targetMb)
            }

            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    bb.enabled = settings.eqEnabled && settings.bassBoostStrength > 0
                    bb.setStrength(settings.bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }

            virtualizer?.let { virt ->
                if (virt.strengthSupported) {
                    virt.enabled = settings.eqEnabled && settings.virtualizerStrength > 0
                    virt.setStrength(settings.virtualizerStrength.coerceIn(0, 1000).toShort())
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed applying EQ settings", e)
        }
    }

    private fun interpolateUiGainDb(freqHz: Float, uiBandsDb: List<Float>): Float {
        if (uiBandsDb.size != uiBandCenterFreqsHz.size) return 0f
        if (freqHz <= uiBandCenterFreqsHz.first()) return uiBandsDb.first()
        if (freqHz >= uiBandCenterFreqsHz.last()) return uiBandsDb.last()

        for (i in 0 until uiBandCenterFreqsHz.size - 1) {
            val f0 = uiBandCenterFreqsHz[i]
            val f1 = uiBandCenterFreqsHz[i + 1]
            if (freqHz in f0..f1) {
                val t = (freqHz - f0) / (f1 - f0)
                return uiBandsDb[i] + t * (uiBandsDb[i + 1] - uiBandsDb[i])
            }
        }
        return 0f
    }

    @Synchronized
    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        boundSessionId = 0
    }
}
