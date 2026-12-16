package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.AiDjRepository
import com.example.data.firebase.FirestoreUserRepository
import com.example.data.local.AppSettingsState
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.DustoDao
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.SettingsDataStore
import com.example.data.remote.HomeCatalogBundle
import com.example.data.remote.LyricsRepository
import com.example.data.remote.MusicCatalogRepository
import com.example.data.remote.SearchResultsBundle
import com.example.data.remote.SearchSuggestionsBundle
import com.example.data.remote.SpotifyPkceHelper
import com.example.data.remote.SpotifyServiceManager
import com.example.di.AppContainer
import com.example.model.AiDjSession
import com.example.model.AlbumOrPlaylist
import com.example.model.Artist
import com.example.model.EqPreset
import com.example.model.FavoriteTrackDoc
import com.example.model.HistoryEntryDoc
import com.example.model.ListeningStats
import com.example.model.LyricsResult
import com.example.model.PlaybackUiState
import com.example.model.PlaylistTrackDoc
import com.example.model.Track
import com.example.model.UserPlaylistDoc
import com.example.model.UserProfileDoc
import com.example.player.DustoCacheManager
import com.example.player.DustoDownloadService
import com.example.player.PlayerController
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ArtistDetailState(
    val artist: Artist,
    val tracks: List<Track>,
    val collections: List<AlbumOrPlaylist>
)

data class YouTubePlaybackUiState(
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
) {
    val currentTrack: Track? get() = queue.getOrNull(currentIndex)
    val isActive: Boolean get() = currentIndex in queue.indices
}

private const val TAG = "DustoViewModel"
private const val STOP_TIMEOUT_MS = 5_000L
const val GUEST_USER_ID = "dusto_guest_local"

class DustoViewModel(
    private val container: AppContainer,
    private val currentUserId: String
) : ViewModel() {

    val isGuestMode: Boolean = currentUserId == GUEST_USER_ID

    private val catalogRepo: MusicCatalogRepository = container.catalogRepository
    private val userRepo: FirestoreUserRepository = container.userRepository
    private val lyricsRepo: LyricsRepository = container.lyricsRepository
    private val aiDjRepo: AiDjRepository = container.aiDjRepository
    private val cacheManager: DustoCacheManager = container.cacheManager
    private val dao: DustoDao = container.dao
    private val settingsStore: SettingsDataStore = container.settingsDataStore
    private val spotifyManager: SpotifyServiceManager = container.spotifyManager

    private val _guestProfile = MutableStateFlow<UserProfileDoc?>(
        UserProfileDoc(
            id = GUEST_USER_ID,
            userId = GUEST_USER_ID,
            displayName = "Invité Dustø",
            preferredGenres = listOf("Pop", "Hip-Hop/Rap", "Electronic")
        )
    )
    private val _guestFavorites = MutableStateFlow<List<FavoriteTrackDoc>>(emptyList())
    private val _guestPlaylists = MutableStateFlow<List<UserPlaylistDoc>>(emptyList())
    private val _guestPlaylistTracks = MutableStateFlow<Map<String, List<PlaylistTrackDoc>>>(emptyMap())
    private val _guestHistory = MutableStateFlow<List<HistoryEntryDoc>>(emptyList())

    val playerController: PlayerController = PlayerController(
        context = container.appContext,
        dao = dao,
        resolveTrackStream = { track -> catalogRepo.resolveFreshStreamTrack(track) },
        onTrackPlayedEnough = { track, playedMs ->
            viewModelScope.launch {
                if (isGuestMode) {
                    val entry = HistoryEntryDoc(
                        id = "${track.id}_${System.currentTimeMillis()}",
                        userId = GUEST_USER_ID,
                        trackId = track.id,
                        title = track.title,
                        artistName = track.artistName,
                        artistId = track.artistId,
                        artworkUrl = track.artworkUrl,
                        streamUrl = track.streamUrl,
                        genre = track.genre,
                        durationSec = track.durationSec.toLong(),
                        downloadable = track.isDownloadable,
                        playedMs = playedMs
                    )
                    _guestHistory.value = (listOf(entry) + _guestHistory.value).take(100)
                    _guestProfile.value = _guestProfile.value?.let { profile ->
                        profile.copy(
                            totalListeningMs = profile.totalListeningMs + playedMs,
                            tracksPlayedCount = profile.tracksPlayedCount + 1L
                        )
                    }
                } else {
                    userRepo.recordListeningHistory(track, playedMs)
                }
            }
        }
    )

    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    val settingsState: StateFlow<AppSettingsState> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppSettingsState())

    val downloadedTracks: StateFlow<List<DownloadedTrackEntity>> = cacheManager.downloadedTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val totalVaultBytes: StateFlow<Long> = cacheManager.totalVaultBytesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0L)

    val activeDownloadIds: StateFlow<Set<String>> = cacheManager.activeDownloads

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = dao.observeSearchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private fun <T> FlowHelper(
        flow: kotlinx.coroutines.flow.Flow<T>,
        errorLabel: String
    ): StateFlow<UiState<T>> = flow
        .map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, errorLabel, rootError)
            emit(UiState.Error(rootError.message ?: errorLabel))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val userProfileState: StateFlow<UiState<UserProfileDoc?>> = FlowHelper(
        if (isGuestMode) _guestProfile else userRepo.observeUserProfile(currentUserId),
        "Impossible de charger le profil"
    )

    val favoritesState: StateFlow<UiState<List<FavoriteTrackDoc>>> = FlowHelper(
        if (isGuestMode) _guestFavorites else userRepo.observeFavorites(currentUserId),
        "Impossible de charger les favoris"
    )

    val playlistsState: StateFlow<UiState<List<UserPlaylistDoc>>> = FlowHelper(
        if (isGuestMode) _guestPlaylists else userRepo.observePlaylists(currentUserId),
        "Impossible de charger les playlists"
    )

    val historyState: StateFlow<UiState<List<HistoryEntryDoc>>> = FlowHelper(
        if (isGuestMode) _guestHistory else userRepo.observeHistory(currentUserId),
        "Impossible de charger l'historique"
    )

    val favoriteTrackIds: StateFlow<Set<String>> = favoritesState
        .map { state ->
            when (state) {
                is UiState.Success -> state.data.map { it.trackId }.toSet()
                else -> emptySet()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    val listeningStats: StateFlow<ListeningStats> = combine(
        userProfileState,
        favoritesState,
        playlistsState,
        historyState,
        downloadedTracks
    ) { profileState, favState, plState, histState, downloads ->
        val profile = (profileState as? UiState.Success)?.data
        val favs = (favState as? UiState.Success)?.data.orEmpty()
        val pls = (plState as? UiState.Success)?.data.orEmpty()
        val hist = (histState as? UiState.Success)?.data.orEmpty()
        val topGenre = (hist.mapNotNull { it.genre.takeIf { g -> g.isNotBlank() } } +
            favs.mapNotNull { it.genre.takeIf { g -> g.isNotBlank() } })
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key ?: "Électronique"
        ListeningStats(
            totalListeningMs = profile?.totalListeningMs ?: hist.sumOf { it.playedMs },
            tracksPlayedCount = profile?.tracksPlayedCount ?: hist.size.toLong(),
            topGenre = topGenre,
            favoritesCount = favs.size,
            playlistsCount = pls.size,
            downloadsCount = downloads.size,
            downloadsSizeBytes = downloads.sumOf { it.fileSizeBytes }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ListeningStats())

    private val _homeState = MutableStateFlow<UiState<HomeCatalogBundle>>(UiState.Loading)
    val homeState: StateFlow<UiState<HomeCatalogBundle>> = _homeState.asStateFlow()

    private val _selectedGenre = MutableStateFlow<String?>(null)
    val selectedGenre: StateFlow<String?> = _selectedGenre.asStateFlow()

    private val _genreTracksState = MutableStateFlow<UiState<List<Track>>>(UiState.Success(emptyList()))
    val genreTracksState: StateFlow<UiState<List<Track>>> = _genreTracksState.asStateFlow()

    private val _searchState = MutableStateFlow<UiState<SearchResultsBundle>>(
        UiState.Success(SearchResultsBundle())
    )
    val searchState: StateFlow<UiState<SearchResultsBundle>> = _searchState.asStateFlow()

    private val _searchSuggestions = MutableStateFlow(SearchSuggestionsBundle())
    val searchSuggestions: StateFlow<SearchSuggestionsBundle> = _searchSuggestions.asStateFlow()

    private val _isLoadingSuggestions = MutableStateFlow(false)
    val isLoadingSuggestions: StateFlow<Boolean> = _isLoadingSuggestions.asStateFlow()

    val recommendedArtists: StateFlow<List<Artist>> = _homeState
        .map { state ->
            (state as? UiState.Success)?.data?.popularArtists.orEmpty().take(12)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val recommendedSearches: StateFlow<List<String>> = combine(
        userProfileState,
        favoritesState,
        historyState,
        _homeState
    ) { profileState, favState, histState, homeState ->
        val profile = (profileState as? UiState.Success)?.data
        val favs = (favState as? UiState.Success)?.data.orEmpty()
        val hist = (histState as? UiState.Success)?.data.orEmpty()
        val home = (homeState as? UiState.Success)?.data

        val suggestions = LinkedHashSet<String>()
        profile?.preferredGenres?.take(4)?.forEach { suggestions.add(it) }
        favs.asSequence().map { it.artistName }.filter { it.isNotBlank() }.take(3).forEach { suggestions.add(it) }
        hist.asSequence().map { it.artistName }.filter { it.isNotBlank() }.take(3).forEach { suggestions.add(it) }
        home?.popularArtists?.asSequence()?.map { it.name }?.filter { it.isNotBlank() }?.take(4)
            ?.forEach { suggestions.add(it) }
        home?.trending?.asSequence()?.mapNotNull { it.genre.takeIf { g -> g.isNotBlank() } }?.take(3)
            ?.forEach { suggestions.add(it) }
        listOf(
            "Lo-Fi Chill",
            "Synthwave",
            "Deep House",
            "French Touch",
            "Ambient Piano",
            "Afrobeats",
            "Phonk",
            "Jazz Instrumental"
        ).forEach { suggestions.add(it) }

        suggestions.take(12).toList()
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        listOf("Lo-Fi Chill", "Synthwave", "Deep House", "French Touch", "Ambient Piano", "Afrobeats")
    )

    private val _lastSearchQuery = MutableStateFlow("")
    val lastSearchQuery: StateFlow<String> = _lastSearchQuery.asStateFlow()

    private val _artistDetailState = MutableStateFlow<UiState<ArtistDetailState>>(UiState.Loading)
    val artistDetailState: StateFlow<UiState<ArtistDetailState>> = _artistDetailState.asStateFlow()

    private val _collectionDetailState = MutableStateFlow<UiState<AlbumOrPlaylist>>(UiState.Loading)
    val collectionDetailState: StateFlow<UiState<AlbumOrPlaylist>> = _collectionDetailState.asStateFlow()

    private val _customPlaylistTracks = MutableStateFlow<List<PlaylistTrackDoc>>(emptyList())
    val customPlaylistTracks: StateFlow<List<PlaylistTrackDoc>> = _customPlaylistTracks.asStateFlow()

    private val _lyricsState = MutableStateFlow<UiState<LyricsResult>>(UiState.Success(LyricsResult()))
    val lyricsState: StateFlow<UiState<LyricsResult>> = _lyricsState.asStateFlow()

    private val _aiDjState = MutableStateFlow<UiState<AiDjSession>?>(null)
    val aiDjState: StateFlow<UiState<AiDjSession>?> = _aiDjState.asStateFlow()

    private val _streamCacheBytes = MutableStateFlow(0L)
    val streamCacheBytes: StateFlow<Long> = _streamCacheBytes.asStateFlow()

    private val _youTubeState = MutableStateFlow(YouTubePlaybackUiState())
    val youTubeState: StateFlow<YouTubePlaybackUiState> = _youTubeState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val failedYouTubeTrackIds = hashSetOf<String>()
    private val pendingYouTubeFailovers = ArrayDeque<Track>()
    private var youtubeRetryCountForCurrentTrack = 0
    private var consecutiveYouTubeSkips = 0
    private var customPlaylistJob: Job? = null
    private var searchSuggestJob: Job? = null
    private var resolveTrackJob: Job? = null
    private var failoverJob: Job? = null
    private var lastLyricsTrackId: String? = null

    init {
        if (!isGuestMode) {
            viewModelScope.launch {
                Firebase.auth.currentUser?.let { user ->
                    if (user.uid == currentUserId) {
                        userRepo.ensureUserProfile(user)
                    }
                }
            }
        }
        refreshHomeCatalog()
        refreshCacheSize()
    }

    fun refreshHomeCatalog() {
        viewModelScope.launch {
            _homeState.value = UiState.Loading
            catalogRepo.loadHomeCatalog()
                .onSuccess { bundle -> _homeState.value = UiState.Success(bundle) }
                .onFailure { err ->
                    _homeState.value = UiState.Error(
                        err.localizedMessage ?: "Erreur réseau lors du chargement du catalogue."
                    )
                }
        }
    }

    fun selectGenre(genre: String?) {
        _selectedGenre.value = genre
        if (genre == null) {
            _genreTracksState.value = UiState.Success(emptyList())
            return
        }
        viewModelScope.launch {
            _genreTracksState.value = UiState.Loading
            catalogRepo.getTracksByGenre(genre)
                .onSuccess { list -> _genreTracksState.value = UiState.Success(list) }
                .onFailure { err ->
                    _genreTracksState.value = UiState.Error(
                        err.localizedMessage ?: "Impossible de charger le genre $genre"
                    )
                }
        }
    }

    fun onSearchInputChanged(input: String) {
        searchSuggestJob?.cancel()
        val clean = input.trim()
        if (clean.length < 2) {
            _searchSuggestions.value = SearchSuggestionsBundle()
            _isLoadingSuggestions.value = false
            return
        }
        val localMatches = (searchHistory.value.map { it.query } + recommendedSearches.value)
            .filter { it.contains(clean, ignoreCase = true) && !it.equals(clean, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(4)
        _searchSuggestions.value = _searchSuggestions.value.copy(queries = localMatches)
        searchSuggestJob = viewModelScope.launch {
            _isLoadingSuggestions.value = true
            delay(250L)
            catalogRepo.fetchSearchSuggestions(clean)
                .onSuccess { remote ->
                    val mergedQueries = (localMatches + remote.queries)
                        .distinctBy { it.lowercase() }
                        .take(8)
                    _searchSuggestions.value = remote.copy(queries = mergedQueries)
                }
            _isLoadingSuggestions.value = false
        }
    }

    fun executeSearch(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        _lastSearchQuery.value = clean
        viewModelScope.launch {
            dao.insertSearchQuery(SearchHistoryEntity(clean))
            _searchState.value = UiState.Loading
            val spotifyToken = ensureFreshSpotifyToken()
            catalogRepo.searchAll(clean, spotifyAccessToken = spotifyToken)
                .onSuccess { bundle -> _searchState.value = UiState.Success(bundle) }
                .onFailure { err ->
                    _searchState.value = UiState.Error(
                        err.localizedMessage ?: "Erreur de recherche. Vérifiez votre connexion."
                    )
                }
        }
    }

    fun deleteSearchHistoryItem(query: String) {
        viewModelScope.launch { dao.deleteSearchQuery(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { dao.clearSearchHistory() }
    }

    fun loadArtistDetail(artistId: String) {
        viewModelScope.launch {
            _artistDetailState.value = UiState.Loading
            catalogRepo.getArtistDetail(artistId, spotifyAccessToken = ensureFreshSpotifyToken())
                .onSuccess { (artist, tracks, collections) ->
                    _artistDetailState.value = UiState.Success(
                        ArtistDetailState(artist, tracks, collections)
                    )
                }
                .onFailure { err ->
                    _artistDetailState.value = UiState.Error(
                        err.localizedMessage ?: "Impossible de charger la page artiste."
                    )
                }
        }
    }

    fun loadRemoteCollection(collectionId: String) {
        customPlaylistJob?.cancel()
        viewModelScope.launch {
            _collectionDetailState.value = UiState.Loading
            catalogRepo.getAlbumOrPlaylistDetail(collectionId, spotifyAccessToken = ensureFreshSpotifyToken())
                .onSuccess { col -> _collectionDetailState.value = UiState.Success(col) }
                .onFailure { err ->
                    _collectionDetailState.value = UiState.Error(
                        err.localizedMessage ?: "Impossible de charger la collection."
                    )
                }
        }
    }

    fun observeCustomPlaylist(playlistId: String) {
        customPlaylistJob?.cancel()
        _collectionDetailState.value = UiState.Loading
        customPlaylistJob = viewModelScope.launch {
            val tracksFlow = if (isGuestMode) {
                _guestPlaylistTracks.map { it[playlistId].orEmpty() }
            } else {
                userRepo.observePlaylistTracks(currentUserId, playlistId)
            }
            combine(
                playlistsState,
                tracksFlow
            ) { plState, tracks ->
                val meta = (plState as? UiState.Success)?.data
                    ?.firstOrNull { it.id == playlistId }
                    ?.toAlbumOrPlaylist()
                    ?: AlbumOrPlaylist(
                        id = playlistId,
                        title = "Ma Playlist",
                        creatorName = "Dustø",
                        isCustomUserPlaylist = true
                    )
                _customPlaylistTracks.value = tracks
                meta.copy(
                    tracks = tracks.map { it.toTrack() },
                    trackCount = tracks.size,
                    artworkUrl = meta.artworkUrl.ifBlank { tracks.firstOrNull()?.artworkUrl.orEmpty() }
                )
            }.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                _collectionDetailState.value = UiState.Error(
                    (firestoreError ?: error).message ?: "Erreur playlist"
                )
            }.collect { combined ->
                _collectionDetailState.value = UiState.Success(combined)
            }
        }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        val target = tracks.getOrNull(startIndex)
        if (target != null && (target.provider == "YouTube" || target.id.startsWith("yt_vid_"))) {
            val ytOnly = tracks.filter { it.provider == "YouTube" || it.id.startsWith("yt_vid_") }
            val ytStart = ytOnly.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
            playYouTubeTracks(ytOnly, ytStart)
            return
        }
        if (target != null && target.provider == "Spotify") {
            resolveAndPlaySpotifyInApp(target)
            return
        }
        resolveTrackJob?.cancel()
        failoverJob?.cancel()
        _youTubeState.value = YouTubePlaybackUiState()
        val offlineOnly = settingsState.value.offlineModeOnly
        playerController.playQueue(tracks, startIndex, offlineOnly)
    }

    fun playSingleTrack(track: Track) = playTracks(listOf(track), 0)

    private fun resolveAndPlaySpotifyInApp(track: Track) {
        resolveTrackJob?.cancel()
        resolveTrackJob = viewModelScope.launch {
            playerController.pauseIfPlaying()
            _snackbarEvents.tryEmit("Chargement de « ${track.title} »...")
            val resolved = catalogRepo.resolveSpotifyTrackInApp(track)
            if (resolved != null) {
                playYouTubeTracks(listOf(resolved), 0)
            } else {
                // Aucune vidéo YouTube lisible : titre complet Audius, sinon extrait Deezer, sinon l'aperçu Spotify.
                val fallback = catalogRepo.resolveLegalAudioFallbackTrack(track)
                    ?: track.takeIf { it.streamUrl.isNotBlank() }
                if (fallback != null) {
                    _youTubeState.value = YouTubePlaybackUiState()
                    playerController.playQueue(listOf(fallback), 0, offlineOnly = false)
                    if (fallback.isPreviewOnly) {
                        _snackbarEvents.tryEmit("Version complète introuvable : extrait de 30 s.")
                    }
                } else {
                    _snackbarEvents.tryEmit("Impossible de trouver une source audio pour ce titre.")
                }
            }
        }
    }

    fun playYouTubeTracks(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        resolveTrackJob?.cancel()
        failoverJob?.cancel()
        failedYouTubeTrackIds.clear()
        pendingYouTubeFailovers.clear()
        youtubeRetryCountForCurrentTrack = 0
        consecutiveYouTubeSkips = 0
        playerController.pauseIfPlaying()
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        val active = tracks[safeIdx]
        _youTubeState.value = _youTubeState.value.copy(
            queue = tracks,
            currentIndex = safeIdx,
            isPlaying = false,
            isBuffering = true,
            positionMs = 0L,
            durationMs = if (active.durationSec > 0) active.durationSec * 1000L else 0L,
            errorMessage = null
        )
        recordYouTubeHistory(active)
    }

    fun jumpToYouTubeIndex(index: Int) {
        jumpToYouTubeIndexInternal(index, resetFailState = true)
    }

    private fun jumpToYouTubeIndexInternal(index: Int, resetFailState: Boolean) {
        val current = _youTubeState.value
        if (index !in current.queue.indices) return
        failoverJob?.cancel()
        failedYouTubeTrackIds.clear()
        pendingYouTubeFailovers.clear()
        youtubeRetryCountForCurrentTrack = 0
        if (resetFailState) {
            consecutiveYouTubeSkips = 0
        }
        val active = current.queue[index]
        _youTubeState.value = current.copy(
            currentIndex = index,
            isBuffering = true,
            positionMs = 0L,
            durationMs = if (active.durationSec > 0) active.durationSec * 1000L else 0L,
            errorMessage = null
        )
        recordYouTubeHistory(active)
    }

    fun nextYouTube() {
        val current = _youTubeState.value
        val nextIdx = current.currentIndex + 1
        if (nextIdx in current.queue.indices) {
            jumpToYouTubeIndex(nextIdx)
        }
    }

    fun previousYouTube() {
        val current = _youTubeState.value
        val prevIdx = current.currentIndex - 1
        if (prevIdx in current.queue.indices) {
            jumpToYouTubeIndex(prevIdx)
        }
    }

    fun updateYouTubeSnapshot(isPlaying: Boolean, isBuffering: Boolean, positionMs: Long, durationMs: Long) {
        if (isPlaying) {
            consecutiveYouTubeSkips = 0
            youtubeRetryCountForCurrentTrack = 0
        }
        val prev = _youTubeState.value
        _youTubeState.value = prev.copy(
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            positionMs = if (positionMs >= 0L) positionMs else prev.positionMs,
            durationMs = if (durationMs > 0L) durationMs else prev.durationMs,
            errorMessage = if (isPlaying) null else prev.errorMessage
        )
    }

    fun handleYouTubeEmbedError(code: Int) {
        val current = _youTubeState.value
        val active = current.currentTrack
        if (active != null && code in listOf(100, 101, 150, 152, 153)) {
            failedYouTubeTrackIds.add(active.id)
            failoverJob?.cancel()
            failoverJob = viewModelScope.launch {
                if (youtubeRetryCountForCurrentTrack < 4) {
                    if (pendingYouTubeFailovers.isEmpty()) {
                        val found = catalogRepo.findAlternativeYouTubeTracks(active, failedYouTubeTrackIds)
                        found.forEach { cand ->
                            if (!failedYouTubeTrackIds.contains(cand.id)) {
                                pendingYouTubeFailovers.addLast(cand)
                            }
                        }
                    }
                    var nextAlt: Track? = null
                    while (pendingYouTubeFailovers.isNotEmpty()) {
                        val candidate = pendingYouTubeFailovers.removeFirst()
                        if (!failedYouTubeTrackIds.contains(candidate.id)) {
                            nextAlt = candidate
                            break
                        }
                    }
                    if (nextAlt != null) {
                        youtubeRetryCountForCurrentTrack++
                        val latest = _youTubeState.value
                        val idx = latest.currentIndex
                        if (idx in latest.queue.indices) {
                            val updatedQueue = latest.queue.toMutableList().apply { set(idx, nextAlt) }
                            _youTubeState.value = latest.copy(
                                queue = updatedQueue,
                                isBuffering = true,
                                durationMs = if (nextAlt.durationSec > 0) nextAlt.durationSec * 1000L else latest.durationMs,
                                errorMessage = null
                            )
                            return@launch
                        }
                    }
                }

                // All YouTube embed candidates blocked (e.g. copyright 101/150) -> fall back to in-app ExoPlayer audio
                val audioFallback = catalogRepo.resolveLegalAudioFallbackTrack(active)
                if (audioFallback != null) {
                    _youTubeState.value = YouTubePlaybackUiState()
                    playerController.playQueue(listOf(audioFallback), 0, offlineOnly = false)
                    val notice = if (audioFallback.isPreviewOnly) {
                        "YouTube bloque l'intégration (droits d'auteur) : extrait audio activé."
                    } else {
                        "YouTube bloque l'intégration (droits d'auteur) : lecture audio Dustø activée."
                    }
                    _snackbarEvents.tryEmit(notice)
                    return@launch
                }

                val latestQueue = _youTubeState.value
                val nextIdx = latestQueue.currentIndex + 1
                if (consecutiveYouTubeSkips < 1 && nextIdx in latestQueue.queue.indices) {
                    consecutiveYouTubeSkips++
                    _snackbarEvents.tryEmit("Source indisponible, passage au titre suivant...")
                    jumpToYouTubeIndexInternal(nextIdx, resetFailState = false)
                } else {
                    _youTubeState.value = latestQueue.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "Lecture intégrée bloquée par droits d'auteur (code $code)."
                    )
                }
            }
            return
        }
        val msg = when (code) {
            2 -> "Identifiant audio invalide."
            5 -> "Erreur du lecteur intégré. Réessayez ce morceau."
            101, 150 -> "Ce titre bloque la lecture intégrée par choix de l'auteur. Essayez un autre résultat."
            100 -> "Morceau introuvable ou indisponible."
            152, 153 -> "Lecteur bloqué par les paramètres de diffusion (code $code)."
            else -> "Lecture impossible (code $code)."
        }
        _youTubeState.value = current.copy(
            isPlaying = false,
            isBuffering = false,
            errorMessage = msg
        )
    }

    fun clearYouTubeError() {
        _youTubeState.value = _youTubeState.value.copy(errorMessage = null)
    }

    private fun recordYouTubeHistory(track: Track) {
        viewModelScope.launch {
            if (isGuestMode) {
                val entry = HistoryEntryDoc(
                    id = "${track.id}_${System.currentTimeMillis()}",
                    userId = GUEST_USER_ID,
                    trackId = track.id,
                    title = track.title,
                    artistName = track.artistName,
                    artistId = track.artistId,
                    artworkUrl = track.artworkUrl,
                    streamUrl = track.streamUrl,
                    genre = track.genre,
                    durationSec = track.durationSec.toLong(),
                    downloadable = false,
                    playedMs = 30_000L
                )
                _guestHistory.value = (listOf(entry) + _guestHistory.value).take(100)
            } else {
                userRepo.recordListeningHistory(track, 30_000L)
            }
        }
    }

    fun removeFromYouTubeQueue(index: Int) {
        val current = _youTubeState.value
        if (index !in current.queue.indices) return
        if (index == current.currentIndex && current.queue.size == 1) return
        val updated = current.queue.toMutableList().apply { removeAt(index) }
        val nextIndex = when {
            index < current.currentIndex -> current.currentIndex - 1
            current.currentIndex >= updated.size -> updated.lastIndex
            else -> current.currentIndex
        }
        _youTubeState.value = current.copy(queue = updated, currentIndex = nextIndex)
    }

    fun addToQueue(track: Track) {
        if (track.provider == "YouTube" || track.id.startsWith("yt_vid_")) {
            val current = _youTubeState.value
            val updated = current.queue + track
            val nextIndex = if (current.currentIndex < 0) 0 else current.currentIndex
            _youTubeState.value = current.copy(queue = updated, currentIndex = nextIndex)
            _snackbarEvents.tryEmit("Ajouté à la file d'attente")
            return
        }
        playerController.addToQueue(track)
        _snackbarEvents.tryEmit("Ajouté à la file d'attente")
    }

    fun loadLyricsForCurrentTrack(force: Boolean = false) {
        val track = (if (_youTubeState.value.isActive) _youTubeState.value.currentTrack else null)
            ?: playbackState.value.currentTrack
            ?: return
        if (!force && lastLyricsTrackId == track.id && _lyricsState.value is UiState.Success) return
        lastLyricsTrackId = track.id
        viewModelScope.launch {
            _lyricsState.value = UiState.Loading
            runCatching {
                lyricsRepo.fetchLyrics(track.artistName, track.title, track.durationSec)
            }.onSuccess { result ->
                _lyricsState.value = UiState.Success(result)
            }.onFailure { err ->
                _lyricsState.value = UiState.Error(err.localizedMessage ?: "Paroles indisponibles.")
            }
        }
    }

    fun toggleFavorite(track: Track) {
        val isFav = favoriteTrackIds.value.contains(track.id)
        if (isGuestMode) {
            _guestFavorites.value = if (isFav) {
                _guestFavorites.value.filterNot { it.trackId == track.id }
            } else {
                val doc = FavoriteTrackDoc(
                    id = track.id,
                    userId = GUEST_USER_ID,
                    trackId = track.id,
                    title = track.title,
                    artistName = track.artistName,
                    artistId = track.artistId,
                    artworkUrl = track.artworkUrl,
                    streamUrl = track.streamUrl,
                    genre = track.genre,
                    durationSec = track.durationSec.toLong(),
                    downloadable = track.isDownloadable
                )
                listOf(doc) + _guestFavorites.value
            }
            _snackbarEvents.tryEmit(if (!isFav) "Ajouté aux favoris (session locale)" else "Retiré des favoris")
            return
        }
        viewModelScope.launch {
            userRepo.toggleFavorite(track, isFav)
                .onSuccess { nowFav ->
                    _snackbarEvents.tryEmit(
                        if (nowFav) "Ajouté aux favoris" else "Retiré des favoris"
                    )
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur Firestore")
                }
        }
    }

    fun createPlaylist(name: String, description: String) {
        if (isGuestMode) {
            val id = "guest_pl_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            val created = UserPlaylistDoc(
                id = id,
                userId = GUEST_USER_ID,
                name = name,
                description = description
            )
            _guestPlaylists.value = listOf(created) + _guestPlaylists.value
            _snackbarEvents.tryEmit("Playlist « $name » créée (session locale)")
            return
        }
        viewModelScope.launch {
            userRepo.createPlaylist(name, description)
                .onSuccess { _snackbarEvents.tryEmit("Playlist « $name » créée") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur création") }
        }
    }

    fun renamePlaylist(playlistId: String, name: String, description: String) {
        if (isGuestMode) {
            _guestPlaylists.value = _guestPlaylists.value.map {
                if (it.id == playlistId) it.copy(name = name, description = description) else it
            }
            _snackbarEvents.tryEmit("Playlist mise à jour")
            return
        }
        viewModelScope.launch {
            userRepo.renamePlaylist(playlistId, name, description)
                .onSuccess { _snackbarEvents.tryEmit("Playlist mise à jour") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur mise à jour") }
        }
    }

    fun deletePlaylist(playlistId: String, onDeleted: () -> Unit = {}) {
        if (isGuestMode) {
            _guestPlaylists.value = _guestPlaylists.value.filterNot { it.id == playlistId }
            _guestPlaylistTracks.value = _guestPlaylistTracks.value - playlistId
            _snackbarEvents.tryEmit("Playlist supprimée")
            onDeleted()
            return
        }
        viewModelScope.launch {
            userRepo.deletePlaylist(playlistId)
                .onSuccess {
                    _snackbarEvents.tryEmit("Playlist supprimée")
                    onDeleted()
                }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur suppression") }
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        if (isGuestMode) {
            val current = _guestPlaylistTracks.value[playlistId].orEmpty()
            val item = PlaylistTrackDoc(
                id = "${track.id}_${System.currentTimeMillis()}",
                userId = GUEST_USER_ID,
                playlistId = playlistId,
                trackId = track.id,
                title = track.title,
                artistName = track.artistName,
                artistId = track.artistId,
                artworkUrl = track.artworkUrl,
                streamUrl = track.streamUrl,
                genre = track.genre,
                durationSec = track.durationSec.toLong(),
                downloadable = track.isDownloadable,
                orderIndex = current.size.toLong()
            )
            val updatedList = current + item
            _guestPlaylistTracks.value = _guestPlaylistTracks.value + (playlistId to updatedList)
            _guestPlaylists.value = _guestPlaylists.value.map {
                if (it.id == playlistId) {
                    it.copy(
                        trackCount = updatedList.size.toLong(),
                        coverUrl = it.coverUrl.ifBlank { track.artworkUrl }
                    )
                } else it
            }
            _snackbarEvents.tryEmit("Ajouté à la playlist")
            return
        }
        viewModelScope.launch {
            userRepo.addTrackToPlaylist(playlistId, track)
                .onSuccess { _snackbarEvents.tryEmit("Ajouté à la playlist") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur ajout") }
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, itemId: String) {
        if (isGuestMode) {
            val updated = _guestPlaylistTracks.value[playlistId].orEmpty().filterNot { it.id == itemId }
            _guestPlaylistTracks.value = _guestPlaylistTracks.value + (playlistId to updated)
            _guestPlaylists.value = _guestPlaylists.value.map {
                if (it.id == playlistId) it.copy(trackCount = updated.size.toLong()) else it
            }
            _snackbarEvents.tryEmit("Morceau retiré de la playlist")
            return
        }
        viewModelScope.launch {
            userRepo.removeTrackFromPlaylist(playlistId, itemId)
                .onSuccess { _snackbarEvents.tryEmit("Morceau retiré de la playlist") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur suppression") }
        }
    }

    fun clearHistory() {
        if (isGuestMode) {
            _guestHistory.value = emptyList()
            _snackbarEvents.tryEmit("Historique effacé")
            return
        }
        viewModelScope.launch {
            userRepo.clearHistory()
                .onSuccess { _snackbarEvents.tryEmit("Historique effacé") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur") }
        }
    }

    fun importLocalAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _snackbarEvents.tryEmit("Importation de ${uris.size} fichier(s) audio...")
            cacheManager.importLocalAudioUris(uris)
                .onSuccess { count ->
                    _snackbarEvents.tryEmit("$count fichier(s) importé(s) dans le coffre Dustø")
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Échec de l'importation audio")
                }
        }
    }

    fun downloadTrack(track: Track) {
        if (track.provider == "YouTube" || track.id.startsWith("yt_vid_")) {
            _snackbarEvents.tryEmit("Lecture YouTube intégrée : streaming uniquement selon les conditions YouTube.")
            return
        }
        if (track.provider == "Radio 24/7") {
            _snackbarEvents.tryEmit("Station radio en direct : lecture en streaming continu 24/7.")
            return
        }
        if (track.isPreviewOnly) {
            _snackbarEvents.tryEmit("Ce morceau est en streaming uniquement.")
            return
        }
        if (!track.isDownloadable) {
            _snackbarEvents.tryEmit("Droits d'auteur : ce morceau est en streaming uniquement.")
            return
        }
        runCatching {
            ContextCompat.startForegroundService(
                container.appContext,
                DustoDownloadService.intent(container.appContext, track)
            )
            _snackbarEvents.tryEmit("Téléchargement en arrière-plan lancé : ${track.title}. Tu peux écouter un autre morceau.")
        }.onFailure { err ->
            _snackbarEvents.tryEmit(err.localizedMessage ?: "Impossible de démarrer le téléchargement en arrière-plan")
        }
    }

    fun deleteDownload(trackId: String) {
        viewModelScope.launch {
            cacheManager.deleteDownload(trackId)
                .onSuccess { _snackbarEvents.tryEmit("Téléchargement supprimé") }
        }
    }

    fun deleteAllDownloads() {
        viewModelScope.launch {
            cacheManager.deleteAllDownloads()
                .onSuccess { _snackbarEvents.tryEmit("Coffre hors ligne vidé") }
        }
    }

    fun refreshCacheSize() {
        _streamCacheBytes.value = cacheManager.getStreamCacheBytes()
    }

    fun clearStreamCache() {
        viewModelScope.launch {
            cacheManager.clearStreamCache()
                .onSuccess {
                    refreshCacheSize()
                    _snackbarEvents.tryEmit("Cache audio vidé")
                }
        }
    }

    fun generateAiDj(mood: String, autoPlay: Boolean = false) {
        viewModelScope.launch {
            _aiDjState.value = UiState.Loading
            if (isGuestMode) {
                _guestProfile.value = _guestProfile.value?.copy(djMood = mood)
            } else {
                userRepo.updateDjMood(mood)
            }
            val profile = (userProfileState.value as? UiState.Success)?.data
            val favs = (favoritesState.value as? UiState.Success)?.data?.map { it.toTrack() }.orEmpty()
            val hist = (historyState.value as? UiState.Success)?.data?.map { it.toTrack() }.orEmpty()
            val genres = profile?.preferredGenres ?: listOf("Electronic", "House")

            aiDjRepo.generatePersonalizedDjSession(mood, genres, favs, hist)
                .onSuccess { session ->
                    _aiDjState.value = UiState.Success(session)
                    if (autoPlay && session.tracks.isNotEmpty()) {
                        playTracks(session.tracks, 0)
                    }
                }
                .onFailure { err ->
                    _aiDjState.value = UiState.Error(
                        err.localizedMessage ?: "Impossible de joindre le DJ IA."
                    )
                }
        }
    }

    fun togglePreferredGenre(genre: String) {
        val current = (userProfileState.value as? UiState.Success)?.data?.preferredGenres.orEmpty()
        val updated = if (current.contains(genre)) current - genre else (current + genre).take(10)
        if (isGuestMode) {
            _guestProfile.value = _guestProfile.value?.copy(preferredGenres = updated)
            return
        }
        viewModelScope.launch {
            userRepo.updatePreferredGenres(updated)
        }
    }

    // Equalizer & Settings actions
    fun setEqEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setEqEnabled(enabled) }
    }

    fun applyEqPreset(preset: EqPreset) {
        viewModelScope.launch {
            settingsStore.setEqPresetAndBands(preset, preset.bandsDb)
            if (isGuestMode) {
                _guestProfile.value = _guestProfile.value?.copy(equalizerPreset = preset.label)
            } else {
                userRepo.updateEqualizerPreset(preset.label)
            }
        }
    }

    fun updateEqBand(index: Int, gainDb: Float) {
        val current = settingsState.value.eqBandsDb.toMutableList()
        if (index in current.indices) {
            current[index] = gainDb.coerceIn(-12f, 12f)
            viewModelScope.launch {
                settingsStore.setEqPresetAndBands(EqPreset.CUSTOM, current)
            }
        }
    }

    fun setBassBoost(strength: Int) {
        viewModelScope.launch { settingsStore.setBassBoost(strength) }
    }

    fun setVirtualizer(strength: Int) {
        viewModelScope.launch { settingsStore.setVirtualizer(strength) }
    }

    fun setOfflineModeOnly(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setOfflineModeOnly(enabled) }
    }

    fun setAmoledBlackMode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAmoledBlackMode(enabled) }
    }

    fun setFadeSleepTimer(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setFadeSleepTimer(enabled) }
    }

    fun startSleepTimer(minutes: Int) {
        playerController.startSleepTimer(minutes, settingsState.value.fadeSleepTimer)
        if (minutes > 0) {
            _snackbarEvents.tryEmit("Minuterie de sommeil activée : $minutes min")
        }
    }

    fun cancelSleepTimer() {
        playerController.cancelSleepTimer()
        _snackbarEvents.tryEmit("Minuterie annulée")
    }

    fun saveSpotifyClientId(clientId: String) {
        viewModelScope.launch {
            settingsStore.setSpotifyClientId(clientId)
            _snackbarEvents.tryEmit("Client ID Spotify enregistré")
        }
    }

    fun startSpotifyPkceAuth(clientIdInput: String, onLaunchUri: (Uri) -> Unit) {
        val cleanId = clientIdInput.trim()
        if (cleanId.isBlank()) {
            _snackbarEvents.tryEmit("Entrez votre Client ID Spotify dans les paramètres.")
            return
        }
        viewModelScope.launch {
            settingsStore.setSpotifyClientId(cleanId)
            val verifier = SpotifyPkceHelper.generateCodeVerifier()
            val state = SpotifyPkceHelper.generateState()
            val challenge = SpotifyPkceHelper.generateCodeChallenge(verifier)
            settingsStore.savePendingSpotifyPkce(verifier, state)
            val authUri = SpotifyPkceHelper.buildAuthorizeUri(cleanId, challenge, state)
            onLaunchUri(authUri)
        }
    }

    fun handleSpotifyAuthCallback(callbackUri: Uri) {
        if (callbackUri.scheme != "dustomusic" || callbackUri.host != "spotify-callback") return
        val error = callbackUri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            _snackbarEvents.tryEmit("Connexion Spotify annulée ($error)")
            return
        }
        val code = callbackUri.getQueryParameter("code") ?: return
        val returnedState = callbackUri.getQueryParameter("state").orEmpty()
        viewModelScope.launch {
            val currentSettings = settingsState.value
            val expectedState = currentSettings.spotifyPendingState
            val verifier = currentSettings.spotifyPendingPkceVerifier
            val clientId = currentSettings.spotifyClientId
            if (verifier.isBlank() || clientId.isBlank()) {
                _snackbarEvents.tryEmit("Session OAuth Spotify expirée, réessayez.")
                return@launch
            }
            if (expectedState.isNotBlank() && returnedState != expectedState) {
                _snackbarEvents.tryEmit("État OAuth invalide.")
                return@launch
            }
            runCatching {
                spotifyManager.accountsApi.exchangeAuthorizationCode(
                    code = code,
                    clientId = clientId,
                    codeVerifier = verifier
                )
            }.onSuccess { token ->
                val access = token.accessToken.orEmpty()
                if (access.isNotBlank()) {
                    val expiresAt = System.currentTimeMillis() + ((token.expiresInSec ?: 3600L) * 1000L)
                    settingsStore.saveSpotifyTokens(
                        accessToken = access,
                        refreshToken = token.refreshToken.orEmpty(),
                        expiresAtMs = expiresAt
                    )
                    _snackbarEvents.tryEmit("Spotify connecté (OAuth PKCE) !")
                } else {
                    _snackbarEvents.tryEmit("Jeton Spotify vide.")
                }
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Erreur OAuth Spotify : ${err.localizedMessage ?: "échec"}")
            }
        }
    }

    fun disconnectSpotify() {
        viewModelScope.launch {
            settingsStore.clearSpotifySession()
            _snackbarEvents.tryEmit("Compte Spotify déconnecté")
        }
    }

    private suspend fun ensureFreshSpotifyToken(): String? {
        val current = settingsState.value
        val now = System.currentTimeMillis()
        if (current.spotifyAccessToken.isNotBlank() && current.spotifyTokenExpiresAtMs > now + 60_000L) {
            return current.spotifyAccessToken
        }
        if (current.spotifyRefreshToken.isNotBlank() && current.spotifyClientId.isNotBlank()) {
            val refreshed = runCatching {
                spotifyManager.accountsApi.refreshToken(
                    refreshToken = current.spotifyRefreshToken,
                    clientId = current.spotifyClientId
                )
            }.getOrNull()
            val newAccess = refreshed?.accessToken?.takeIf { it.isNotBlank() }
            if (newAccess != null) {
                val expiresAt = now + ((refreshed.expiresInSec ?: 3600L) * 1000L)
                settingsStore.saveSpotifyTokens(
                    accessToken = newAccess,
                    refreshToken = refreshed.refreshToken?.takeIf { it.isNotBlank() } ?: current.spotifyRefreshToken,
                    expiresAtMs = expiresAt
                )
                return newAccess
            }
        }
        return current.spotifyAccessToken.takeIf { it.isNotBlank() }
    }

    override fun onCleared() {
        super.onCleared()
        playerController.release()
    }
}
