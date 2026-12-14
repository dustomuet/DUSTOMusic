package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOut
import com.example.data.local.AppSettingsState
import com.example.di.AppContainer
import com.example.model.Track
import com.example.ui.components.BottomNavTab
import com.example.ui.components.DustoBackdrop
import com.example.ui.components.DustoBottomBar
import com.example.ui.components.MiniPlayerBar
import com.example.ui.navigation.DustoRoute
import com.example.ui.screens.ArtistDetailScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CollectionDetailScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.FullPlayerScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlaylistPickerModal
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchResultsScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.DustoTheme
import com.example.ui.viewmodel.DustoViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must configure Firebase App Check before Firebase.ai / Firestore calls or setContent
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            val appContext = applicationContext
            val container = remember { AppContainer(appContext) }
            val appSettings by container.settingsDataStore.settingsFlow
                .collectAsStateWithLifecycle(initialValue = AppSettingsState())

            DustoTheme(
                darkTheme = true,
                amoledPureBlack = appSettings.amoledBlackMode
            ) {
                DustoRootContent(container = container)
            }
        }
    }
}

@Composable
private fun DustoRootContent(container: AppContainer) {
    var showSplash by rememberSaveable { mutableStateOf(true) }
    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    if (showSplash) {
        SplashScreen(onFinished = { showSplash = false })
        return
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { /* authStateFlow updates automatically */ })
    } else {
        key(user.uid) {
            val dustoViewModel: DustoViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer { DustoViewModel(container = container, currentUserId = user.uid) }
                }
            )
            DustoAuthenticatedShell(
                firebaseUser = user,
                viewModel = dustoViewModel
            )
        }
    }
}

@Composable
private fun DustoAuthenticatedShell(
    firebaseUser: FirebaseUser,
    viewModel: DustoViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    // Notification permission for Media3 playback controls on Android 13+
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* Playback works with or without notification permission */ }
    )
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenre.collectAsStateWithLifecycle()
    val genreTracksState by viewModel.genreTracksState.collectAsStateWithLifecycle()
    val aiDjState by viewModel.aiDjState.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val artistDetailState by viewModel.artistDetailState.collectAsStateWithLifecycle()
    val collectionDetailState by viewModel.collectionDetailState.collectAsStateWithLifecycle()
    val customPlaylistTracks by viewModel.customPlaylistTracks.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val favoritesState by viewModel.favoritesState.collectAsStateWithLifecycle()
    val playlistsState by viewModel.playlistsState.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteTrackIds.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val totalVaultBytes by viewModel.totalVaultBytes.collectAsStateWithLifecycle()
    val activeDownloadIds by viewModel.activeDownloadIds.collectAsStateWithLifecycle()
    val streamCacheBytes by viewModel.streamCacheBytes.collectAsStateWithLifecycle()

    val downloadedIds = remember(downloadedTracks) {
        downloadedTracks.map { it.trackId }.toSet()
    }

    var trackPendingPlaylist by remember { mutableStateOf<Track?>(null) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(playbackState.playbackError) {
        val err = playbackState.playbackError
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
            viewModel.playerController.clearError()
        }
    }

    val handleDownloadAction: (Track) -> Unit = { track ->
        if (downloadedIds.contains(track.id)) {
            viewModel.deleteDownload(track.id)
        } else {
            viewModel.downloadTrack(track)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val isFullPlayer = currentDest?.hasRoute<DustoRoute.FullPlayer>() == true

    val selectedTab = when {
        currentDest?.hasRoute<DustoRoute.Search>() == true ||
            currentDest?.hasRoute<DustoRoute.SearchResults>() == true -> BottomNavTab.SEARCH
        currentDest?.hasRoute<DustoRoute.Library>() == true ||
            currentDest?.hasRoute<DustoRoute.Downloads>() == true ||
            currentDest?.hasRoute<DustoRoute.Favorites>() == true ||
            currentDest?.hasRoute<DustoRoute.History>() == true -> BottomNavTab.LIBRARY
        currentDest?.hasRoute<DustoRoute.Profile>() == true ||
            currentDest?.hasRoute<DustoRoute.Settings>() == true -> BottomNavTab.PROFILE
        else -> BottomNavTab.HOME
    }

    val bottomOverlayPadding = PaddingValues(
        bottom = if (isFullPlayer) 0.dp else if (playbackState.currentTrack != null) 168.dp else 98.dp
    )

    trackPendingPlaylist?.let { pendingTrack ->
        val playlists = (playlistsState as? UiState.Success)?.data.orEmpty()
        PlaylistPickerModal(
            track = pendingTrack,
            playlists = playlists,
            onDismiss = { trackPendingPlaylist = null },
            onSelectPlaylist = { playlistId ->
                viewModel.addTrackToPlaylist(playlistId, pendingTrack)
            },
            onCreatePlaylist = { name, desc ->
                viewModel.createPlaylist(name, desc)
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        DustoBackdrop()

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (isFullPlayer) 16.dp else 104.dp)
                )
            }
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = DustoRoute.Home,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable<DustoRoute.Home> {
                        HomeScreen(
                            homeState = homeState,
                            selectedGenre = selectedGenre,
                            genreTracksState = genreTracksState,
                            aiDjState = aiDjState,
                            playbackState = playbackState,
                            favoriteIds = favoriteIds,
                            downloadedIds = downloadedIds,
                            activeDownloadIds = activeDownloadIds,
                            offlineOnly = settingsState.offlineModeOnly,
                            bottomContentPadding = bottomOverlayPadding,
                            onRetryCatalog = { viewModel.refreshHomeCatalog() },
                            onSelectGenre = { viewModel.selectGenre(it) },
                            onGenerateAiDj = { mood, autoPlay -> viewModel.generateAiDj(mood, autoPlay) },
                            onPlayTracks = { list, idx -> viewModel.playTracks(list, idx) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onAddToQueue = { viewModel.addToQueue(it) },
                            onAddToPlaylist = { trackPendingPlaylist = it },
                            onDownloadTrack = handleDownloadAction,
                            onOpenArtist = { artistId ->
                                navController.navigate(DustoRoute.ArtistDetail(artistId))
                            },
                            onOpenAlbumOrPlaylist = { col ->
                                if (col.isAlbum) {
                                    navController.navigate(DustoRoute.AlbumDetail(col.id))
                                } else {
                                    navController.navigate(
                                        DustoRoute.PlaylistDetail(col.id, isCustom = col.isCustomUserPlaylist)
                                    )
                                }
                            },
                            onOpenEqualizer = { navController.navigate(DustoRoute.Equalizer) },
                            onOpenSettings = { navController.navigate(DustoRoute.Settings) },
                            onOpenDownloads = { navController.navigate(DustoRoute.Downloads) }
                        )
                    }

                    composable<DustoRoute.Search> {
                        SearchScreen(
                            searchHistory = searchHistory,
                            bottomContentPadding = bottomOverlayPadding,
                            onSubmitSearch = { q ->
                                navController.navigate(DustoRoute.SearchResults(q))
                            },
                            onDeleteHistoryQuery = { viewModel.deleteSearchHistoryItem(it) },
                            onClearHistory = { viewModel.clearSearchHistory() }
                        )
                    }

                    composable<DustoRoute.SearchResults> { entry ->
                        val route = entry.toRoute<DustoRoute.SearchResults>()
                        LaunchedEffect(route.query) {
                            viewModel.executeSearch(route.query)
                        }
                        SearchResultsScreen(
                            query = route.query,
                            searchState = searchState,
                            playbackState = playbackState,
                            favoriteIds = favoriteIds,
                            downloadedIds = downloadedIds,
                            activeDownloadIds = activeDownloadIds,
                            bottomContentPadding = bottomOverlayPadding,
                            onBack = { navController.popBackStack() },
                            onNewSearch = { q ->
                                navController.navigate(DustoRoute.SearchResults(q)) {
                                    popUpTo(DustoRoute.SearchResults(route.query)) { inclusive = true }
                                }
                            },
                            onPlayTracks = { list, idx -> viewModel.playTracks(list, idx) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onAddToQueue = { viewModel.addToQueue(it) },
                            onAddToPlaylist = { trackPendingPlaylist = it },
                            onDownloadTrack = handleDownloadAction,
                            onOpenArtist = { id -> navController.navigate(DustoRoute.ArtistDetail(id)) },
                            onOpenCollection = { col ->
                                if (col.isAlbum) {
                                    navController.navigate(DustoRoute.AlbumDetail(col.id))
                                } else {
                                    navController.navigate(DustoRoute.PlaylistDetail(col.id, isCustom = false))
                                }
                            }
                        )
                    }

                    composable<DustoRoute.ArtistDetail> { entry ->
                        val route = entry.toRoute<DustoRoute.ArtistDetail>()
                        LaunchedEffect(route.artistId) {
                            viewModel.loadArtistDetail(route.artistId)
                        }
                        ArtistDetailScreen(
                            artistState = artistDetailState,
                            playbackState = playbackState,
                            favoriteIds = favoriteIds,
                            downloadedIds = downloadedIds,
                            activeDownloadIds = activeDownloadIds,
                            bottomContentPadding = bottomOverlayPadding,
                            onBack = { navController.popBackStack() },
                            onRetry = { viewModel.loadArtistDetail(route.artistId) },
                            onPlayTracks = { list, idx -> viewModel.playTracks(list, idx) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onAddToQueue = { viewModel.addToQueue(it) },
                            onAddToPlaylist = { trackPendingPlaylist = it },
                            onDownloadTrack = handleDownloadAction,
                            onOpenCollection = { col ->
                                if (col.isAlbum) {
                                    navController.navigate(DustoRoute.AlbumDetail(col.id))
                                } else {
                                    navController.navigate(DustoRoute.PlaylistDetail(col.id, isCustom = false))
                                }
                            }
                        )
                    }

                    composable<DustoRoute.AlbumDetail> { entry ->
                        val route = entry.toRoute<DustoRoute.AlbumDetail>()
                        LaunchedEffect(route.albumId) {
                            viewModel.loadRemoteCollection(route.albumId)
                        }
                        CollectionDetailScreen(
                            isAlbumPage = true,
                            collectionState = collectionDetailState,
                            customPlaylistTracks = emptyList(),
                            playbackState = playbackState,
                            favoriteIds = favoriteIds,
                            downloadedIds = downloadedIds,
                            activeDownloadIds = activeDownloadIds,
                            bottomContentPadding = bottomOverlayPadding,
                            onBack = { navController.popBackStack() },
                            onRetry = { viewModel.loadRemoteCollection(route.albumId) },
                            onPlayTracks = { list, idx -> viewModel.playTracks(list, idx) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onAddToQueue = { viewModel.addToQueue(it) },
                            onAddToPlaylist = { trackPendingPlaylist = it },
                            onDownloadTrack = handleDownloadAction,
                            onOpenArtist = { id -> navController.navigate(DustoRoute.ArtistDetail(id)) },
                            onRenamePlaylist = { _, _, _ -> },
                            onDeletePlaylist = { },
                            onRemoveTrackFromPlaylist = { _, _ -> }
                        )
                    }

                    composable<DustoRoute.PlaylistDetail> { entry ->
                        val route = entry.toRoute<DustoRoute.PlaylistDetail>()
                        LaunchedEffect(route.playlistId, route.isCustom) {
                            if (route.isCustom) {
                                viewModel.observeCustomPlaylist(route.playlistId)
                            } else {
                                viewModel.loadRemoteCollection(route.playlistId)
                            }
                        }
                        CollectionDetailScreen(
                            isAlbumPage = false,
                            collectionState = collectionDetailState,
                            customPlaylistTracks = customPlaylistTracks,
                            playbackState = playbackState,
                            favoriteIds = favoriteIds,
                            downloadedIds = downloadedIds,
                            activeDownloadIds = activeDownloadIds,
                            bottomContentPadding = bottomOverlayPadding,
                            onBack = { navController.popBackStack() },
                            onRetry = {
                                if (route.isCustom) viewModel.observeCustomPlaylist(route.playlistId)
                                else viewModel.loadRemoteCollection(route.playlistId)
                            },
                            onPlayTracks = { list, idx -> viewModel.playTracks(list, idx) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onAddToQueue = { viewModel.addToQueue(it) },
                            onAddToPlaylist = { trackPendingPlaylist = it },
                            onDownloadTrack = handleDownloadAction,
                            onOpenArtist = { id -> navController.navigate(DustoRoute.ArtistDetail(id)) },
                            onRenamePlaylist = { id, name, desc -> viewModel.renamePlaylist(id, name, desc) },
                            onDeletePlaylist = { id ->
                                viewModel.deletePlaylist(id) { navController.popBackStack() }
                            },
                            onRemoveTrackFromPlaylist = { plId, itemId ->
                                viewModel.removeTrackFromPlaylist(plId, itemId)
                            }
                        )
                    }

                    composable<DustoRoute.FullPlayer> {
                        val currentTrack = playbackState.currentTrack
                        FullPlayerScreen(
                            playbackState = playbackState,
                            lyricsState = lyricsState,
                            isFavorite = currentTrack != null && favoriteIds.contains(currentTrack.id),
                            isDownloaded = currentTrack != null && downloadedIds.contains(currentTrack.id),
                            onClose = { navController.popBackStack() },
                            onSeek = { viewModel.playerController.seekTo(it) },
                            onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                            onPrevious = { viewModel.playerController.previous() },
                            onNext = { viewModel.playerController.next() },
                            onToggleShuffle = { viewModel.playerController.toggleShuffle() },
                            onToggleRepeat = { viewModel.playerController.toggleRepeatMode() },
                            onVolumeChange = { viewModel.playerController.setVolume(it) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onDownloadClick = handleDownloadAction,
                            onOpenArtist = { id -> navController.navigate(DustoRoute.ArtistDetail(id)) },
                            onOpenEqualizer = { navController.navigate(DustoRoute.Equalizer) },
                            onLoadLyrics = { viewModel.loadLyricsForCurrentTrack() },
                            onJumpToQueueIndex = { viewModel.playerController.jumpToQueueIndex(it) },
                            onRemoveFromQueue = { viewModel.playerController.removeFromQueue(it) },
                            onStartSleepTimer = { viewModel.startSleepTimer(it) },
                            onCancelSleepTimer = { viewModel.cancelSleepTimer() }
                        )
                    }

                    composable<DustoRoute.Library> {
                        val favCount = (favoritesState as? UiState.Success)?.data?.size ?: 0
                        val histCount = (historyState as? UiState.Success)?.data?.size ?: 0
                        LibraryScreen(
                            playlistsState = playlistsState,
                            favoritesCount = favCount,
                            downloadsCount = downloadedTracks.size,
                            totalVaultBytes = totalVaultBytes,
                            historyCount = histCount,
                            bottomContentPadding = bottomOverlayPadding,
                            onCreatePlaylist = { name, desc -> viewModel.createPlaylist(name, desc) },
                            onOpenPlaylist = { id ->
                                navController.navigate(DustoRoute.PlaylistDetail(id, isCustom = true))
                            },
                            onOpenFavorites = { navController.navigate(DustoRoute.Favorites) },
                            onOpenDownloads = { navController.navigate(DustoRoute.Downloads) },
                            onOpenHistory = { navController.navigate(DustoRoute.History) },
                            onOpenEqualizer = { navController.navigate(DustoRoute.Equalizer) }
                        )
                    }

                    composable<DustoRoute.Downloads> {
                        DownloadsScreen(
                            downloadedTracks = downloadedTracks,
                            totalVaultBytes = totalVaultBytes,
                            playbackState = playbackState,
                            bottomContentPadding = bottomOverlayPadding,
                            onBack = { navController.popBackStack() },
                            onPlayTracks = { list, idx -> viewModel.playTracks(list, idx) },
                            onDeleteDownload = { viewModel.deleteDownload(it) },
                            onDeleteAllDownloads = { viewModel.deleteAllDownloads() }
                        )
                    }

                    composable<DustoRoute.Favorites> {
                        FavoritesScreen(
                            favoritesState = favoritesState,
                            playbackState = playbackState,
                            downloadedIds = downloadedIds,
                            activeDownloadIds = activeDownloadIds,
                            bottomContentPadding = bottomOverlayPadding,
                            onBack = { navController.popBackStack() },
                            onPlayTracks = { list, idx -> viewModel.playTracks(list, idx) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onAddToQueue = { viewModel.addToQueue(it) },
                            onAddToPlaylist = { trackPendingPlaylist = it },
                            onDownloadTrack = handleDownloadAction,
                            onOpenArtist = { id -> navController.navigate(DustoRoute.ArtistDetail(id)) }
                        )
                    }

                    composable<DustoRoute.History> {
                        HistoryScreen(
                            historyState = historyState,
                            playbackState = playbackState,
                            favoriteIds = favoriteIds,
                            downloadedIds = downloadedIds,
                            activeDownloadIds = activeDownloadIds,
                            bottomContentPadding = bottomOverlayPadding,
                            onBack = { navController.popBackStack() },
                            onClearHistory = { viewModel.clearHistory() },
                            onPlayTracks = { list, idx -> viewModel.playTracks(list, idx) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onAddToQueue = { viewModel.addToQueue(it) },
                            onAddToPlaylist = { trackPendingPlaylist = it },
                            onDownloadTrack = handleDownloadAction,
                            onOpenArtist = { id -> navController.navigate(DustoRoute.ArtistDetail(id)) }
                        )
                    }

                    composable<DustoRoute.Profile> {
                        ProfileScreen(
                            firebaseUser = firebaseUser,
                            profileState = userProfileState,
                            stats = listeningStats,
                            bottomContentPadding = bottomOverlayPadding,
                            onTogglePreferredGenre = { viewModel.togglePreferredGenre(it) },
                            onOpenSettings = { navController.navigate(DustoRoute.Settings) },
                            onOpenEqualizer = { navController.navigate(DustoRoute.Equalizer) },
                            onOpenDownloads = { navController.navigate(DustoRoute.Downloads) },
                            onSignOutClick = {
                                signOut(
                                    credentialManager = credentialManager,
                                    scope = scope
                                )
                            }
                        )
                    }

                    composable<DustoRoute.Settings> {
                        LaunchedEffect(Unit) {
                            viewModel.refreshCacheSize()
                        }
                        SettingsScreen(
                            settings = settingsState,
                            streamCacheBytes = streamCacheBytes,
                            totalVaultBytes = totalVaultBytes,
                            sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
                            bottomContentPadding = bottomOverlayPadding,
                            onBack = { navController.popBackStack() },
                            onToggleOfflineOnly = { viewModel.setOfflineModeOnly(it) },
                            onToggleAmoledBlack = { viewModel.setAmoledBlackMode(it) },
                            onToggleFadeSleepTimer = { viewModel.setFadeSleepTimer(it) },
                            onStartSleepTimer = { viewModel.startSleepTimer(it) },
                            onCancelSleepTimer = { viewModel.cancelSleepTimer() },
                            onClearStreamCache = { viewModel.clearStreamCache() },
                            onOpenEqualizer = { navController.navigate(DustoRoute.Equalizer) },
                            onOpenDownloads = { navController.navigate(DustoRoute.Downloads) }
                        )
                    }

                    composable<DustoRoute.Equalizer> {
                        EqualizerScreen(
                            settings = settingsState,
                            bottomContentPadding = bottomOverlayPadding,
                            onBack = { navController.popBackStack() },
                            onToggleEqEnabled = { viewModel.setEqEnabled(it) },
                            onSelectPreset = { viewModel.applyEqPreset(it) },
                            onUpdateBand = { idx, gain -> viewModel.updateEqBand(idx, gain) },
                            onBassBoostChange = { viewModel.setBassBoost(it) },
                            onVirtualizerChange = { viewModel.setVirtualizer(it) }
                        )
                    }
                }

                // Floating Liquid Glass MiniPlayer + Navigation Bar
                if (!isFullPlayer) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        if (playbackState.currentTrack != null) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                onOpenFullPlayer = { navController.navigate(DustoRoute.FullPlayer) },
                                onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                                onNextClick = { viewModel.playerController.next() }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        DustoBottomBar(
                            selectedTab = selectedTab,
                            onSelectTab = { tab ->
                                val target: DustoRoute = when (tab) {
                                    BottomNavTab.HOME -> DustoRoute.Home
                                    BottomNavTab.SEARCH -> DustoRoute.Search
                                    BottomNavTab.LIBRARY -> DustoRoute.Library
                                    BottomNavTab.PROFILE -> DustoRoute.Profile
                                }
                                navController.navigate(target) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
