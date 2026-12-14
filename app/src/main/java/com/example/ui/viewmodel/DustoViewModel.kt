package com.example.ui.viewmodel

import android.util.Log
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
import com.example.player.PlayerController
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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

private const val TAG = "DustoViewModel"
private const val STOP_TIMEOUT_MS = 5_000L

class DustoViewModel(
    private val container: AppContainer,
    private val currentUserId: String
) : ViewModel() {

    private val catalogRepo: MusicCatalogRepository = container.catalogRepository
    private val userRepo: FirestoreUserRepository = container.userRepository
    private val lyricsRepo: LyricsRepository = container.lyricsRepository
    private val aiDjRepo: AiDjRepository = container.aiDjRepository
    private val cacheManager: DustoCacheManager = container.cacheManager
    private val dao: DustoDao = container.dao
    private val settingsStore: SettingsDataStore = container.settingsDataStore

    val playerController: PlayerController = PlayerController(
        context = container.appContext,
        dao = dao,
        onTrackPlayedEnough = { track, playedMs ->
            viewModelScope.launch {
                userRepo.recordListeningHistory(track, playedMs)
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
        userRepo.observeUserProfile(currentUserId),
        "Impossible de charger le profil"
    )

    val favoritesState: StateFlow<UiState<List<FavoriteTrackDoc>>> = FlowHelper(
        userRepo.observeFavorites(currentUserId),
        "Impossible de charger les favoris"
    )

    val playlistsState: StateFlow<UiState<List<UserPlaylistDoc>>> = FlowHelper(
        userRepo.observePlaylists(currentUserId),
        "Impossible de charger les playlists"
    )

    val historyState: StateFlow<UiState<List<HistoryEntryDoc>>> = FlowHelper(
        userRepo.observeHistory(currentUserId),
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

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var customPlaylistJob: Job? = null
    private var lastLyricsTrackId: String? = null

    init {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                if (user.uid == currentUserId) {
                    userRepo.ensureUserProfile(user)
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

    fun executeSearch(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        _lastSearchQuery.value = clean
        viewModelScope.launch {
            dao.insertSearchQuery(SearchHistoryEntity(clean))
            _searchState.value = UiState.Loading
            catalogRepo.searchAll(clean)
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
            catalogRepo.getArtistDetail(artistId)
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
            catalogRepo.getAlbumOrPlaylistDetail(collectionId)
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
            combine(
                playlistsState,
                userRepo.observePlaylistTracks(currentUserId, playlistId)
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
        val offlineOnly = settingsState.value.offlineModeOnly
        playerController.playQueue(tracks, startIndex, offlineOnly)
    }

    fun playSingleTrack(track: Track) = playTracks(listOf(track), 0)

    fun addToQueue(track: Track) {
        playerController.addToQueue(track)
        _snackbarEvents.tryEmit("Ajouté à la file d'attente")
    }

    fun loadLyricsForCurrentTrack(force: Boolean = false) {
        val track = playbackState.value.currentTrack ?: return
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
        viewModelScope.launch {
            userRepo.createPlaylist(name, description)
                .onSuccess { _snackbarEvents.tryEmit("Playlist « $name » créée") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur création") }
        }
    }

    fun renamePlaylist(playlistId: String, name: String, description: String) {
        viewModelScope.launch {
            userRepo.renamePlaylist(playlistId, name, description)
                .onSuccess { _snackbarEvents.tryEmit("Playlist mise à jour") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur mise à jour") }
        }
    }

    fun deletePlaylist(playlistId: String, onDeleted: () -> Unit = {}) {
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
        viewModelScope.launch {
            userRepo.addTrackToPlaylist(playlistId, track)
                .onSuccess { _snackbarEvents.tryEmit("Ajouté à la playlist") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur ajout") }
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, itemId: String) {
        viewModelScope.launch {
            userRepo.removeTrackFromPlaylist(playlistId, itemId)
                .onSuccess { _snackbarEvents.tryEmit("Morceau retiré de la playlist") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur suppression") }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            userRepo.clearHistory()
                .onSuccess { _snackbarEvents.tryEmit("Historique effacé") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Erreur") }
        }
    }

    fun downloadTrack(track: Track) {
        if (!track.isDownloadable) {
            _snackbarEvents.tryEmit("Droits d'auteur : ce morceau est en streaming uniquement.")
            return
        }
        viewModelScope.launch {
            _snackbarEvents.tryEmit("Téléchargement sécurisé de « ${track.title} »...")
            cacheManager.downloadTrack(track)
                .onSuccess { _snackbarEvents.tryEmit("Disponible hors ligne dans le coffre Dustø") }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Échec du téléchargement")
                }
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
            userRepo.updateDjMood(mood)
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
            userRepo.updateEqualizerPreset(preset.label)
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

    override fun onCleared() {
        super.onCleared()
        playerController.release()
    }
}
