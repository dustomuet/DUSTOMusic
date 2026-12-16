package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.remote.HomeCatalogBundle
import com.example.model.AiDjSession
import com.example.model.AlbumOrPlaylist
import com.example.model.Artist
import com.example.model.MUSIC_GENRES
import com.example.model.PlaybackUiState
import com.example.model.Track
import com.example.ui.components.DustoWordmark
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.TrackRowItem
import com.example.ui.theme.DustoBlack
import com.example.ui.theme.DustoCrimson
import com.example.ui.theme.DustoCrimsonGlow
import com.example.ui.theme.DustoSilver
import com.example.ui.theme.DustoWhite
import com.example.ui.viewmodel.UiState

private val DJ_MOODS = listOf("Énergie Nocturne", "Chill Lo-Fi", "Workout", "Club Deep", "Focus")

@Composable
fun HomeScreen(
    homeState: UiState<HomeCatalogBundle>,
    selectedGenre: String?,
    genreTracksState: UiState<List<Track>>,
    aiDjState: UiState<AiDjSession>?,
    playbackState: PlaybackUiState,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    activeDownloadIds: Set<String>,
    offlineOnly: Boolean,
    bottomContentPadding: PaddingValues,
    onRetryCatalog: () -> Unit,
    onSelectGenre: (String?) -> Unit,
    onGenerateAiDj: (String, Boolean) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbumOrPlaylist: (AlbumOrPlaylist) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit
) {
    var selectedMood by remember { mutableStateOf(DJ_MOODS.first()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Top Brand Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DustoWordmark()
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onOpenDownloads,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_downloads_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Téléchargements",
                            tint = DustoWhite
                        )
                    }
                    IconButton(
                        onClick = onOpenEqualizer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_eq_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Equalizer,
                            contentDescription = "Égaliseur",
                            tint = DustoWhite
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Paramètres",
                            tint = DustoWhite
                        )
                    }
                }
            }
        }

        if (offlineOnly) {
            item {
                LiquidGlassSurface(
                    cornerRadius = 16.dp,
                    crimsonAccent = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenDownloads)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Mode hors ligne actif — Ouvrir le coffre Dustø",
                            style = MaterialTheme.typography.labelLarge,
                            color = DustoWhite,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Default.Download, contentDescription = null, tint = DustoCrimsonGlow)
                    }
                }
            }
        }

        // Hero Banner + AI DJ Card
        item {
            LiquidGlassSurface(
                cornerRadius = 26.dp,
                crimsonAccent = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_dusto_banner),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(0.32f)
                    )
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = DustoCrimsonGlow
                            )
                            Text(
                                text = "DUSTØ DJ • RECOMMANDATIONS IA",
                                style = MaterialTheme.typography.labelMedium,
                                color = DustoCrimsonGlow
                            )
                        }

                        Text(
                            text = "Votre mix personnalisé en un instant",
                            style = MaterialTheme.typography.headlineMedium,
                            color = DustoWhite
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(DJ_MOODS) { mood ->
                                FilterChip(
                                    selected = selectedMood == mood,
                                    onClick = { selectedMood = mood },
                                    label = { Text(mood) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DustoCrimson,
                                        selectedLabelColor = DustoWhite,
                                        containerColor = Color(0x44000000),
                                        labelColor = DustoSilver
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { onGenerateAiDj(selectedMood, true) },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DustoCrimson,
                                    contentColor = DustoWhite
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("launch_ai_dj_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Lancer le DJ", style = MaterialTheme.typography.labelLarge)
                            }

                            if (aiDjState is UiState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = DustoWhite,
                                    strokeWidth = 2.dp
                                )
                            }
                        }

                        when (aiDjState) {
                            is UiState.Success -> {
                                val session = aiDjState.data
                                Text(
                                    text = "${session.djTitle} — ${session.djIntro}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DustoWhite
                                )
                            }
                            is UiState.Error -> {
                                Text(
                                    text = aiDjState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DustoCrimsonGlow
                                )
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }

        // AI DJ Recommended Tracks if generated
        if (aiDjState is UiState.Success && aiDjState.data.tracks.isNotEmpty()) {
            val aiTracks = aiDjState.data.tracks
            item {
                SectionHeader(
                    title = "Pour vous • ${aiDjState.data.djTitle}",
                    subtitle = aiDjState.data.vibeDescription
                )
            }
            itemsIndexed(aiTracks.take(6), key = { _, t -> "aidj_${t.id}" }) { idx, track ->
                TrackRowItem(
                    track = track,
                    isPlayingThis = playbackState.currentTrack?.id == track.id,
                    isActuallyPlaying = playbackState.isPlaying,
                    isFavorite = favoriteIds.contains(track.id),
                    isDownloaded = downloadedIds.contains(track.id),
                    isDownloading = activeDownloadIds.contains(track.id),
                    onPlayClick = { onPlayTracks(aiTracks, idx) },
                    onFavoriteClick = { onToggleFavorite(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onDownloadClick = { onDownloadTrack(track) },
                    onArtistClick = { onOpenArtist(track.artistId) }
                )
            }
        }

        // Genres Musicales
        item {
            SectionHeader(title = "Genres musicaux", subtitle = "Explorez par univers sonore")
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedGenre == null,
                        onClick = { onSelectGenre(null) },
                        label = { Text("Tout") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DustoWhite,
                            selectedLabelColor = DustoBlack,
                            containerColor = Color(0x33FFFFFF),
                            labelColor = DustoWhite
                        )
                    )
                }
                items(MUSIC_GENRES) { genre ->
                    FilterChip(
                        selected = selectedGenre == genre,
                        onClick = { onSelectGenre(if (selectedGenre == genre) null else genre) },
                        label = { Text(genre) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DustoCrimson,
                            selectedLabelColor = DustoWhite,
                            containerColor = Color(0x28FFFFFF),
                            labelColor = DustoSilver
                        )
                    )
                }
            }
        }

        if (selectedGenre != null) {
            when (genreTracksState) {
                is UiState.Loading -> {
                    item {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = DustoCrimson)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        ErrorGlassCard(message = genreTracksState.message, onRetry = { onSelectGenre(selectedGenre) })
                    }
                }
                is UiState.Success -> {
                    val tracks = genreTracksState.data
                    item {
                        SectionHeader(title = "Sélection $selectedGenre", subtitle = "${tracks.size} titres")
                    }
                    itemsIndexed(tracks.take(20), key = { _, t -> "genre_${t.id}" }) { idx, track ->
                        TrackRowItem(
                            track = track,
                            isPlayingThis = playbackState.currentTrack?.id == track.id,
                            isActuallyPlaying = playbackState.isPlaying,
                            isFavorite = favoriteIds.contains(track.id),
                            isDownloaded = downloadedIds.contains(track.id),
                            isDownloading = activeDownloadIds.contains(track.id),
                            onPlayClick = { onPlayTracks(tracks, idx) },
                            onFavoriteClick = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onDownloadClick = { onDownloadTrack(track) },
                            onArtistClick = { onOpenArtist(track.artistId) }
                        )
                    }
                }
            }
        }

        // Main Home Catalog Sections
        when (homeState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = DustoCrimson)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    ErrorGlassCard(message = homeState.message, onRetry = onRetryCatalog)
                }
            }
            is UiState.Success -> {
                val bundle = homeState.data

                // Popular Artists
                if (bundle.popularArtists.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Artistes populaires", subtitle = "Créateurs indépendants, DJ & archives")
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(bundle.popularArtists, key = { it.id }) { artist ->
                                ArtistCardItem(artist = artist, onClick = { onOpenArtist(artist.id) })
                            }
                        }
                    }
                }

                // Trending Albums & Playlists
                if (bundle.trendingPlaylists.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Albums & Playlists tendance", subtitle = "Sélections du moment")
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(bundle.trendingPlaylists, key = { it.id }) { collection ->
                                CollectionCardItem(
                                    item = collection,
                                    onClick = { onOpenAlbumOrPlaylist(collection) }
                                )
                            }
                        }
                    }
                }

                // Live 24/7 Music Radios (Hits & Commercial genres in full)
                if (bundle.liveRadios.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Radios Hits & Genres 24/7",
                            subtitle = "Musique en continu gratuite et sans coupure de 30s"
                        )
                    }
                    itemsIndexed(bundle.liveRadios.take(10), key = { _, t -> "radio_${t.id}" }) { idx, station ->
                        TrackRowItem(
                            track = station,
                            isPlayingThis = playbackState.currentTrack?.id == station.id,
                            isActuallyPlaying = playbackState.isPlaying,
                            isFavorite = favoriteIds.contains(station.id),
                            isDownloaded = downloadedIds.contains(station.id),
                            isDownloading = activeDownloadIds.contains(station.id),
                            onPlayClick = { onPlayTracks(bundle.liveRadios, idx) },
                            onFavoriteClick = { onToggleFavorite(station) },
                            onAddToQueue = { onAddToQueue(station) },
                            onAddToPlaylist = { onAddToPlaylist(station) },
                            onDownloadClick = { onDownloadTrack(station) },
                            onArtistClick = null
                        )
                    }
                }

                // Mainstream Hits (YouTube Music catalog playable in-app)
                if (bundle.youTubeTrending.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Hits du moment",
                            subtitle = "Catalogue YouTube Music — lecture directe dans Dustø"
                        )
                    }
                    itemsIndexed(bundle.youTubeTrending.take(10), key = { _, t -> "ythome_${t.id}" }) { idx, track ->
                        TrackRowItem(
                            track = track,
                            isPlayingThis = playbackState.currentTrack?.id == track.id,
                            isActuallyPlaying = playbackState.isPlaying,
                            isFavorite = favoriteIds.contains(track.id),
                            isDownloaded = downloadedIds.contains(track.id),
                            isDownloading = activeDownloadIds.contains(track.id),
                            onPlayClick = { onPlayTracks(bundle.youTubeTrending, idx) },
                            onFavoriteClick = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onDownloadClick = { onDownloadTrack(track) },
                            onArtistClick = null
                        )
                    }
                }

                // Trending Tracks
                if (bundle.trending.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Tendances", subtitle = "Titres complets • Indépendants, Remixes & Archives")
                    }
                    itemsIndexed(bundle.trending.take(20), key = { _, t -> "trend_${t.id}" }) { idx, track ->
                        TrackRowItem(
                            track = track,
                            isPlayingThis = playbackState.currentTrack?.id == track.id,
                            isActuallyPlaying = playbackState.isPlaying,
                            isFavorite = favoriteIds.contains(track.id),
                            isDownloaded = downloadedIds.contains(track.id),
                            isDownloading = activeDownloadIds.contains(track.id),
                            onPlayClick = { onPlayTracks(bundle.trending, idx) },
                            onFavoriteClick = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onDownloadClick = { onDownloadTrack(track) },
                            onArtistClick = { onOpenArtist(track.artistId) }
                        )
                    }
                }

                // New Releases / Underground
                if (bundle.newReleases.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Nouveautés", subtitle = "Sorties récentes et découvertes")
                    }
                    itemsIndexed(bundle.newReleases.take(14), key = { _, t -> "new_${t.id}" }) { idx, track ->
                        TrackRowItem(
                            track = track,
                            isPlayingThis = playbackState.currentTrack?.id == track.id,
                            isActuallyPlaying = playbackState.isPlaying,
                            isFavorite = favoriteIds.contains(track.id),
                            isDownloaded = downloadedIds.contains(track.id),
                            isDownloading = activeDownloadIds.contains(track.id),
                            onPlayClick = { onPlayTracks(bundle.newReleases, idx) },
                            onFavoriteClick = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onDownloadClick = { onDownloadTrack(track) },
                            onArtistClick = { onOpenArtist(track.artistId) }
                        )
                    }
                }

                // Downloadable Tracks (rights-permitted)
                if (bundle.downloadableTracks.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Téléchargeables hors ligne",
                            subtitle = "Morceaux avec droits de téléchargement autorisés"
                        )
                    }
                    itemsIndexed(bundle.downloadableTracks.take(6), key = { _, t -> "dl_${t.id}" }) { idx, track ->
                        TrackRowItem(
                            track = track,
                            isPlayingThis = playbackState.currentTrack?.id == track.id,
                            isActuallyPlaying = playbackState.isPlaying,
                            isFavorite = favoriteIds.contains(track.id),
                            isDownloaded = downloadedIds.contains(track.id),
                            isDownloading = activeDownloadIds.contains(track.id),
                            onPlayClick = { onPlayTracks(bundle.downloadableTracks, idx) },
                            onFavoriteClick = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onDownloadClick = { onDownloadTrack(track) },
                            onArtistClick = { onOpenArtist(track.artistId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, subtitle: String = "") {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = DustoWhite
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = DustoSilver
            )
        }
    }
}

@Composable
fun ErrorGlassCard(message: String, onRetry: () -> Unit) {
    LiquidGlassSurface(cornerRadius = 18.dp, crimsonAccent = true, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = message, style = MaterialTheme.typography.bodyLarge, color = DustoWhite)
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = DustoCrimson),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Réessayer")
            }
        }
    }
}

@Composable
fun ArtistCardItem(artist: Artist, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(120.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(104.dp)
                .clip(CircleShape)
                .background(Color(0xFF1A1C25))
        ) {
            if (artist.profilePictureUrl.isNotBlank()) {
                AsyncImage(
                    model = artist.profilePictureUrl,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.labelLarge,
                color = DustoWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (artist.isVerified) {
                Icon(
                    imageVector = Icons.Default.Verified,
                    contentDescription = "Vérifié",
                    tint = DustoCrimsonGlow,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun CollectionCardItem(item: AlbumOrPlaylist, onClick: () -> Unit) {
    LiquidGlassSurface(
        modifier = Modifier
            .width(156.dp)
            .clickable(onClick = onClick),
        cornerRadius = 18.dp
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1B1D26))
            ) {
                if (item.artworkUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.artworkUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xCC000000), Color(0x99E50914))))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (item.isAlbum) "ALBUM" else "PLAYLIST",
                        style = MaterialTheme.typography.labelSmall,
                        color = DustoWhite
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = DustoWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.creatorName,
                style = MaterialTheme.typography.bodyMedium,
                color = DustoSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
