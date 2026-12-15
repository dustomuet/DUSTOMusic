package com.example.di

import android.content.Context
import com.example.R
import com.example.data.firebase.AiDjRepository
import com.example.data.firebase.FirestoreUserRepository
import com.example.data.local.DustoDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.remote.AudiusServiceManager
import com.example.data.remote.DeezerServiceManager
import com.example.data.remote.InternetArchiveServiceManager
import com.example.data.remote.LyricsRepository
import com.example.data.remote.MusicCatalogRepository
import com.example.data.remote.RadioBrowserServiceManager
import com.example.data.remote.SpotifyServiceManager
import com.example.data.remote.YouTubeServiceManager
import com.example.player.DustoCacheManager
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val database: DustoDatabase by lazy {
        DustoDatabase.getInstance(appContext)
    }

    val dao by lazy { database.dustoDao() }

    val audiusManager: AudiusServiceManager by lazy {
        AudiusServiceManager()
    }

    val deezerManager: DeezerServiceManager by lazy {
        DeezerServiceManager(audiusManager)
    }

    val archiveManager: InternetArchiveServiceManager by lazy {
        InternetArchiveServiceManager(audiusManager)
    }

    val radioBrowserManager: RadioBrowserServiceManager by lazy {
        RadioBrowserServiceManager(audiusManager)
    }

    val youTubeManager: YouTubeServiceManager by lazy {
        YouTubeServiceManager(audiusManager)
    }

    val spotifyManager: SpotifyServiceManager by lazy {
        SpotifyServiceManager(audiusManager)
    }

    val catalogRepository: MusicCatalogRepository by lazy {
        MusicCatalogRepository(
            audiusManager,
            deezerManager,
            archiveManager,
            radioBrowserManager,
            youTubeManager,
            spotifyManager,
            dao
        )
    }

    val lyricsRepository: LyricsRepository by lazy {
        LyricsRepository(audiusManager.okHttpClient)
    }

    val cacheManager: DustoCacheManager by lazy {
        DustoCacheManager.getInstance(appContext, dao, audiusManager.okHttpClient)
    }

    val settingsDataStore: SettingsDataStore by lazy {
        SettingsDataStore(appContext)
    }

    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(
            appContext.getString(R.string.firestore_database_id)
        )
    }

    val userRepository: FirestoreUserRepository by lazy {
        FirestoreUserRepository(firestore)
    }

    val aiDjRepository: AiDjRepository by lazy {
        AiDjRepository(catalogRepository)
    }
}
