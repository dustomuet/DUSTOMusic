package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.EqPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dustoPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "dusto_settings")

data class AppSettingsState(
    val eqEnabled: Boolean = false,
    val eqPreset: EqPreset = EqPreset.FLAT,
    val eqBandsDb: List<Float> = EqPreset.FLAT.bandsDb,
    val bassBoostStrength: Int = 0, // 0..1000
    val virtualizerStrength: Int = 0, // 0..1000
    val offlineModeOnly: Boolean = false,
    val amoledBlackMode: Boolean = false,
    val highQualityCache: Boolean = true,
    val fadeSleepTimer: Boolean = true,
    val spotifyClientId: String = "",
    val spotifyAccessToken: String = "",
    val spotifyRefreshToken: String = "",
    val spotifyTokenExpiresAtMs: Long = 0L,
    val spotifyPendingPkceVerifier: String = "",
    val spotifyPendingState: String = ""
) {
    val isSpotifyConnected: Boolean
        get() = spotifyAccessToken.isNotBlank() || spotifyRefreshToken.isNotBlank()
}

class SettingsDataStore(context: Context) {
    private val dataStore = context.applicationContext.dustoPrefsDataStore

    val settingsFlow: Flow<AppSettingsState> = dataStore.data.map { prefs ->
        val presetName = prefs[KEY_EQ_PRESET] ?: EqPreset.FLAT.name
        val preset = EqPreset.entries.firstOrNull { it.name == presetName } ?: EqPreset.FLAT
        val bandsRaw = prefs[KEY_EQ_BANDS]
        val bands = if (!bandsRaw.isNullOrBlank()) {
            bandsRaw.split(",").mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 7 }
                ?: preset.bandsDb
        } else {
            preset.bandsDb
        }
        AppSettingsState(
            eqEnabled = prefs[KEY_EQ_ENABLED] ?: false,
            eqPreset = preset,
            eqBandsDb = bands,
            bassBoostStrength = prefs[KEY_BASS_BOOST] ?: 0,
            virtualizerStrength = prefs[KEY_VIRTUALIZER] ?: 0,
            offlineModeOnly = prefs[KEY_OFFLINE_ONLY] ?: false,
            amoledBlackMode = prefs[KEY_AMOLED_BLACK] ?: false,
            highQualityCache = prefs[KEY_HQ_CACHE] ?: true,
            fadeSleepTimer = prefs[KEY_FADE_SLEEP] ?: true,
            spotifyClientId = prefs[KEY_SPOTIFY_CLIENT_ID].orEmpty(),
            spotifyAccessToken = prefs[KEY_SPOTIFY_ACCESS_TOKEN].orEmpty(),
            spotifyRefreshToken = prefs[KEY_SPOTIFY_REFRESH_TOKEN].orEmpty(),
            spotifyTokenExpiresAtMs = prefs[KEY_SPOTIFY_EXPIRES_AT_MS] ?: 0L,
            spotifyPendingPkceVerifier = prefs[KEY_SPOTIFY_PKCE_VERIFIER].orEmpty(),
            spotifyPendingState = prefs[KEY_SPOTIFY_PKCE_STATE].orEmpty()
        )
    }

    suspend fun setEqEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_EQ_ENABLED] = enabled }
    }

    suspend fun setEqPresetAndBands(preset: EqPreset, bandsDb: List<Float>) {
        dataStore.edit {
            it[KEY_EQ_PRESET] = preset.name
            it[KEY_EQ_BANDS] = bandsDb.joinToString(",")
        }
    }

    suspend fun setBassBoost(strength: Int) {
        dataStore.edit { it[KEY_BASS_BOOST] = strength.coerceIn(0, 1000) }
    }

    suspend fun setVirtualizer(strength: Int) {
        dataStore.edit { it[KEY_VIRTUALIZER] = strength.coerceIn(0, 1000) }
    }

    suspend fun setOfflineModeOnly(enabled: Boolean) {
        dataStore.edit { it[KEY_OFFLINE_ONLY] = enabled }
    }

    suspend fun setAmoledBlackMode(enabled: Boolean) {
        dataStore.edit { it[KEY_AMOLED_BLACK] = enabled }
    }

    suspend fun setHighQualityCache(enabled: Boolean) {
        dataStore.edit { it[KEY_HQ_CACHE] = enabled }
    }

    suspend fun setFadeSleepTimer(enabled: Boolean) {
        dataStore.edit { it[KEY_FADE_SLEEP] = enabled }
    }

    suspend fun setSpotifyClientId(clientId: String) {
        dataStore.edit { it[KEY_SPOTIFY_CLIENT_ID] = clientId.trim() }
    }

    suspend fun savePendingSpotifyPkce(verifier: String, state: String) {
        dataStore.edit {
            it[KEY_SPOTIFY_PKCE_VERIFIER] = verifier
            it[KEY_SPOTIFY_PKCE_STATE] = state
        }
    }

    suspend fun saveSpotifyTokens(accessToken: String, refreshToken: String, expiresAtMs: Long) {
        dataStore.edit {
            it[KEY_SPOTIFY_ACCESS_TOKEN] = accessToken
            if (refreshToken.isNotBlank()) {
                it[KEY_SPOTIFY_REFRESH_TOKEN] = refreshToken
            }
            it[KEY_SPOTIFY_EXPIRES_AT_MS] = expiresAtMs
            it[KEY_SPOTIFY_PKCE_VERIFIER] = ""
            it[KEY_SPOTIFY_PKCE_STATE] = ""
        }
    }

    suspend fun clearSpotifySession() {
        dataStore.edit {
            it[KEY_SPOTIFY_ACCESS_TOKEN] = ""
            it[KEY_SPOTIFY_REFRESH_TOKEN] = ""
            it[KEY_SPOTIFY_EXPIRES_AT_MS] = 0L
            it[KEY_SPOTIFY_PKCE_VERIFIER] = ""
            it[KEY_SPOTIFY_PKCE_STATE] = ""
        }
    }

    companion object {
        private val KEY_EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        private val KEY_EQ_PRESET = stringPreferencesKey("eq_preset")
        private val KEY_EQ_BANDS = stringPreferencesKey("eq_bands")
        private val KEY_BASS_BOOST = intPreferencesKey("bass_boost")
        private val KEY_VIRTUALIZER = intPreferencesKey("virtualizer")
        private val KEY_OFFLINE_ONLY = booleanPreferencesKey("offline_only")
        private val KEY_AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        private val KEY_HQ_CACHE = booleanPreferencesKey("hq_cache")
        private val KEY_FADE_SLEEP = booleanPreferencesKey("fade_sleep")
        private val KEY_SPOTIFY_CLIENT_ID = stringPreferencesKey("spotify_client_id")
        private val KEY_SPOTIFY_ACCESS_TOKEN = stringPreferencesKey("spotify_access_token")
        private val KEY_SPOTIFY_REFRESH_TOKEN = stringPreferencesKey("spotify_refresh_token")
        private val KEY_SPOTIFY_EXPIRES_AT_MS = androidx.datastore.preferences.core.longPreferencesKey("spotify_expires_at_ms")
        private val KEY_SPOTIFY_PKCE_VERIFIER = stringPreferencesKey("spotify_pkce_verifier")
        private val KEY_SPOTIFY_PKCE_STATE = stringPreferencesKey("spotify_pkce_state")
    }
}
