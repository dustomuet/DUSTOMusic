package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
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
import com.example.data.remote.extractYouTubeVideoId
import com.example.di.AppContainer
import com.example.model.Track
import com.example.ui.components.BottomNavTab
import com.example.ui.components.DustoBackdrop
import com.example.ui.components.DustoBottomBar
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.YouTubeEmbedController
import com.example.ui.components.YouTubeEmbedPlayer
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
import com.example.ui.theme.DustoBlack
import com.example.ui.theme.DustoTheme
import com.example.ui.viewmodel.DustoViewModel
import com.example.ui.viewmodel.GUEST_USER_ID
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val _pendingSpotifyCallback = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must configure Firebase App Check before Firebase.ai / Firestore calls or setContent
        configureAppCheck(this, intent)
        captureSpotifyCallback(intent)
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
                DustoRootContent(
                    container = container,
                    pendingSpotifyCallback = _pendingSpotifyCallback.asStateFlow(),
                    onConsumeSpotifyCallback = { _pendingSpotifyCallback.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureSpotifyCallback(intent)
    }

    private fun captureSpotifyCallback(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "dustomusic" && data.host == "spotify-callback") {
            _pendingSpotifyCallback.value = data
        }
    }
}

@Composable
private fun DustoRootContent(
    container: AppContainer,
    pendingSpotifyCallback: StateFlow<Uri?>,
    onConsumeSpotifyCallback: () -> Unit
) {
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var isGuestSession by rememberSaveable { mutableStateOf(false) }
    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    LaunchedEffect(currentUser) {
        if (currentUser != null) {
            isGuestSession = false
        }
    }

    if (showSplash) {
        SplashScreen(onFinished = { showSplash = false })
        return
    }

    val user = currentUser
    if (user == null && !isGuestSession) {
        AuthScreen(
            onAuthSuccess = { isGuestSession = false },
            onContinueAsGuest = { isGuestSession = true }
        )
    } else {
        val effectiveUid = user?.uid ?: GUEST_USER_ID
        key(effectiveUid) {
            val dustoViewModel: DustoViewModel = viewModel(
                key = effectiveUid,
                factory = viewModelFactory {
                    initializer { DustoViewModel(container = container, currentUserId = effectiveUid) }
                }
            )
            DustoAuthenticatedShell(
                firebaseUser = user,
                isGuestMode = user == null,
                onExitGuestToSignIn = { isGuestSession = false },
                pendingSpotifyCallback = pendingSpotifyCallback,
                onConsumeSpotifyCallback = onConsumeSpotifyCallback,
                viewModel = dustoViewModel
            )
        }
    }
}

@Composable
private fun DustoAuthenticatedShell(
    firebaseUser: FirebaseUser?,
    isGuestMode: Boolean,
    onExitGuestToSignIn: () -> Unit,
    pendingSpotifyCallback: StateFlow<Uri?>,
    onConsumeSpotifyCallback: () -> Unit,
    viewModel: DustoViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                viewModel.importLocalAudioFiles(uris)
            }
        }
    )
    val launchLocalAudioPicker = {
        audioPickerLauncher.launch(arrayOf("audio/*"))
    }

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
    val recommendedSearches by viewModel.recommendedSearches.collectAsStateWithLifecycle()
    val recommendedArtists by viewModel.recommendedArtists.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
    val isLoadingSuggestions by viewModel.isLoadingSuggestions.collectAsStateWithLifecycle()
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
    val youTubeState by viewModel.youTubeState.collectAsStateWithLifecycle()
    var youTubeEmbedController by remember { mutableStateOf<YouTubeEmbedController?>(null) }

    val effectivePlaybackState = remember(playbackState, youTubeState) {
        if (youTubeState.isActive) {
            playbackState.copy(
                currentTrack = youTubeState.currentTrack,
                queue = youTubeState.queue,
                currentIndex = youTubeState.currentIndex,
                isPlaying = youTubeState.isPlaying,
                isBuffering = youTubeState.isBuffering,
                positionMs = youTubeState.positionMs,
                durationMs = youTubeState.durationMs,
                playbackError = youTubeState.errorMessage
            )
        } else {
            playbackState
        }
    }

    val downloadedIds = remember(downloadedTracks) {
        downloadedTracks.map { it.trackId }.toSet()
    }

    var trackPendingPlaylist by remember { mutableStateOf<Track?>(null) }

    val pendingCallbackUri by pendingSpotifyCallback.collectAsStateWithLifecycle()
    LaunchedEffect(pendingCallbackUri) {
        val callback = pendingCallbackUri ?: return@LaunchedEffect
        viewModel.handleSpotifyAuthCallback(callback)
        onConsumeSpotifyCallback()
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(effectivePlaybackState.playbackError) {
        val err = effectivePlaybackState.playbackError
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
            if (youTubeState.isActive) viewModel.clearYouTubeError()
            else viewModel.playerController.clearError()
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
        bottom = if (isFullPlayer) 0.dp else if (effectivePlaybackState.currentTrack != null) 168.dp else 98.dp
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

    var fullPlayerVideoMode by rememberSaveable { mutableStateOf(false) }
    var videoSlotRect by remember { mutableStateOf<Rect?>(null) }
    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    val density = LocalDensity.current
    val activeYouTubeTrack = if (youTubeState.isActive) youTubeState.currentTrack else null
    val activeYouTubeVideoId = remember(activeYouTubeTrack?.id, activeYouTubeTrack?.streamUrl) {
        activeYouTubeTrack?.let { tr ->
            extractYouTubeVideoId(tr.streamUrl) ?: tr.id.removePrefix("yt_vid_").takeIf { it.isNotBlank() }
        }
    }
    LaunchedEffect(activeYouTubeTrack?.id) {
        if (activeYouTubeTrack == null) {
            youTubeEmbedController = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords -> rootBounds = coords.boundsInRoot() }
    ) {
        DustoBackdrop(
            modifier = Modifier
                .background(DustoBlack)
                .zIndex(0f)
        )

        if (!activeYouTubeVideoId.isNullOrBlank()) {
            val slot = videoSlotRect
            val root = rootBounds
            val showVideoOverlay = isFullPlayer && fullPlayerVideoMode && slot != null && root != null
            val embedModifier = if (showVideoOverlay && slot != null && root != null) {
                val offsetX = (slot.left - root.left).roundToInt()
                val offsetY = (slot.top - root.top).roundToInt()
                val widthDp = with(density) { slot.width.toDp() }
                val heightDp = with(density) { slot.height.toDp() }
                Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .size(widthDp, heightDp)
                    .clip(RoundedCornerShape(22.dp))
                    .zIndex(2f)
            } else {
                Modifier
                    .align(Alignment.BottomStart)
                    .size(240.dp)
                    .zIndex(-1f)
            }
            Box(modifier = embedModifier) {
                YouTubeEmbedPlayer(
                    videoId = activeYouTubeVideoId,
                    onControllerReady = { controller -> youTubeEmbedController = controller },
                    onPlaybackSnapshot = { playing, buffering, posMs, durMs ->
                        viewModel.updateYouTubeSnapshot(playing, buffering, posMs, durMs)
                    },
                    onTrackEnded = { viewModel.nextYouTube() },
                    onEmbedError = { code -> viewModel.handleYouTubeEmbedError(code) }
                )
            }
        }

        Scaffold(
            modifier = Modifier.zIndex(1f),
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
                            playbackState = effectivePlaybackState,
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
                            recommendedSearches = recommendedSearches,
                            recommendedArtists = recommendedArtists,
                            searchSuggestions = searchSuggestions,
                            isLoadingSuggestions = isLoadingSuggestions,
                            bottomContentPadding = bottomOverlayPadding,
                            onQueryInputChange = { viewModel.onSearchInputChanged(it) },
                            onSubmitSearch = { q ->
                                navController.navigate(DustoRoute.SearchResults(q))
                            },
                            onDeleteHistoryQuery = { viewModel.deleteSearchHistoryItem(it) },
                            onClearHistory = { viewModel.clearSearchHistory() },
                            onOpenArtist = { artistId -> navController.navigate(DustoRoute.ArtistDetail(artistId)) },
                            onPlayTrack = { track -> viewModel.playSingleTrack(track) }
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
                            recommendedSearches = recommendedSearches,
                            playbackState = effectivePlaybackState,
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
                            playbackState = effectivePlaybackState,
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
                            playbackState = effectivePlaybackState,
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
                            playbackState = effectivePlaybackState,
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
                        val currentTrack = effectivePlaybackState.currentTrack
                        val isYt = youTubeState.isActive
                        FullPlayerScreen(
                            playbackState = effectivePlaybackState,
                            lyricsState = lyricsState,
                            isFavorite = currentTrack != null && favoriteIds.contains(currentTrack.id),
                            isDownloaded = currentTrack != null && downloadedIds.contains(currentTrack.id),
                            showVideoMode = fullPlayerVideoMode,
                            onToggleVideoMode = { fullPlayerVideoMode = it },
                            onVideoSlotPositioned = { videoSlotRect = it },
                            onClose = { navController.popBackStack() },
                            onSeek = { ms ->
                                if (isYt) youTubeEmbedController?.seekToSeconds(ms / 1000f)
                                else viewModel.playerController.seekTo(ms)
                            },
                            onTogglePlayPause = {
                                if (isYt) youTubeEmbedController?.togglePlayPause()
                                else viewModel.playerController.togglePlayPause()
                            },
                            onPrevious = {
                                if (isYt) viewModel.previousYouTube()
                                else viewModel.playerController.previous()
                            },
                            onNext = {
                                if (isYt) viewModel.nextYouTube()
                                else viewModel.playerController.next()
                            },
                            onToggleShuffle = { viewModel.playerController.toggleShuffle() },
                            onToggleRepeat = { viewModel.playerController.toggleRepeatMode() },
                            onVolumeChange = { viewModel.playerController.setVolume(it) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onDownloadClick = handleDownloadAction,
                            onOpenArtist = { id -> navController.navigate(DustoRoute.ArtistDetail(id)) },
                            onOpenEqualizer = { navController.navigate(DustoRoute.Equalizer) },
                            onLoadLyrics = { viewModel.loadLyricsForCurrentTrack() },
                            onJumpToQueueIndex = { idx ->
                                if (isYt) viewModel.jumpToYouTubeIndex(idx)
                                else viewModel.playerController.jumpToQueueIndex(idx)
                            },
                            onRemoveFromQueue = { idx ->
                                if (isYt) viewModel.removeFromYouTubeQueue(idx)
                                else viewModel.playerController.removeFromQueue(idx)
                            },
                            onStartSleepTimer = { viewModel.startSleepTimer(it) },
                            onCancelSleepTimer = { viewModel.cancelSleepTimer() }
                        )
                    }

                    composable<DustoRoute.Library> {
                        val favCount = (favoritesState as? UiState.Success)?.data?.size ?: 0
                        val histCount = (historyState as? UiState.Success)?.data?.size ?: 0
                        LibraryScreen(
                            playlistsState = playlistsState,
                            isGuestMode = isGuestMode,
                            favoritesCount = favCount,
                            downloadsCount = downloadedTracks.size,
                            totalVaultBytes = totalVaultBytes,
                            historyCount = histCount,
                            bottomContentPadding = bottomOverlayPadding,
                            onCreatePlaylist = { name, desc -> viewModel.createPlaylist(name, desc) },
                            onImportLocalAudio = launchLocalAudioPicker,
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
                            playbackState = effectivePlaybackState,
                            bottomContentPadding = bottomOverlayPadding,
                            onBack = { navController.popBackStack() },
                            onImportLocalAudio = launchLocalAudioPicker,
                            onPlayTracks = { list, idx -> viewModel.playTracks(list, idx) },
                            onDeleteDownload = { viewModel.deleteDownload(it) },
                            onDeleteAllDownloads = { viewModel.deleteAllDownloads() }
                        )
                    }

                    composable<DustoRoute.Favorites> {
                        FavoritesScreen(
                            favoritesState = favoritesState,
                            playbackState = effectivePlaybackState,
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
                            playbackState = effectivePlaybackState,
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
                            isGuestMode = isGuestMode,
                            profileState = userProfileState,
                            stats = listeningStats,
                            bottomContentPadding = bottomOverlayPadding,
                            onTogglePreferredGenre = { viewModel.togglePreferredGenre(it) },
                            onOpenSettings = { navController.navigate(DustoRoute.Settings) },
                            onOpenEqualizer = { navController.navigate(DustoRoute.Equalizer) },
                            onOpenDownloads = { navController.navigate(DustoRoute.Downloads) },
                            onSignOutClick = {
                                if (isGuestMode) {
                                    onExitGuestToSignIn()
                                } else {
                                    signOut(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                }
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
                            onOpenDownloads = { navController.navigate(DustoRoute.Downloads) },
                            onSaveSpotifyClientId = { clientId -> viewModel.saveSpotifyClientId(clientId) },
                            onConnectSpotifyPkce = { clientId ->
                                viewModel.startSpotifyPkceAuth(clientId) { authUri ->
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, authUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            },
                            onDisconnectSpotify = { viewModel.disconnectSpotify() }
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
                        if (effectivePlaybackState.currentTrack != null) {
                            MiniPlayerBar(
                                playbackState = effectivePlaybackState,
                                onOpenFullPlayer = { navController.navigate(DustoRoute.FullPlayer) },
                                onTogglePlayPause = {
                                    if (youTubeState.isActive) {
                                        youTubeEmbedController?.togglePlayPause()
                                    } else {
                                        viewModel.playerController.togglePlayPause()
                                    }
                                },
                                onNextClick = {
                                    if (youTubeState.isActive) viewModel.nextYouTube()
                                    else viewModel.playerController.next()
                                }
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
