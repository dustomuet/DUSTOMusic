package com.example.ui.screens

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.SearchHistoryEntity
import com.example.data.remote.SearchResultsBundle
import com.example.model.AlbumOrPlaylist
import com.example.model.MUSIC_GENRES
import com.example.model.PlaybackUiState
import com.example.model.Track
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.TrackRowItem
import com.example.ui.theme.DustoCrimson
import com.example.ui.theme.DustoCrimsonDeep
import com.example.ui.theme.DustoCrimsonGlow
import com.example.ui.theme.DustoSilver
import com.example.ui.theme.DustoWhite
import com.example.ui.viewmodel.UiState

@Composable
fun SearchScreen(
    searchHistory: List<SearchHistoryEntity>,
    bottomContentPadding: PaddingValues,
    onSubmitSearch: (String) -> Unit,
    onDeleteHistoryQuery: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    var query by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = bottomContentPadding.calculateBottomPadding()
            )
    ) {
        Text(
            text = "Recherche",
            style = MaterialTheme.typography.headlineLarge,
            color = DustoWhite
        )
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Titres, artistes, albums, genres...", color = DustoSilver) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = DustoCrimsonGlow) },
            trailingIcon = {
                if (query.isNotBlank()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Effacer", tint = DustoSilver)
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                if (query.isNotBlank()) onSubmitSearch(query)
            }),
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = DustoCrimson,
                unfocusedBorderColor = Color(0x44FFFFFF),
                focusedTextColor = DustoWhite,
                unfocusedTextColor = DustoWhite,
                focusedContainerColor = Color(0x8814161F),
                unfocusedContainerColor = Color(0x8814161F)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_input_field")
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (searchHistory.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recherches récentes", style = MaterialTheme.typography.titleMedium, color = DustoWhite)
                TextButton(onClick = onClearHistory) {
                    Text("Tout effacer", color = DustoCrimsonGlow)
                }
            }
            searchHistory.take(5).forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSubmitSearch(entry.query) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.History, contentDescription = null, tint = DustoSilver, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = entry.query,
                        style = MaterialTheme.typography.bodyLarge,
                        color = DustoWhite,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onDeleteHistoryQuery(entry.query) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Supprimer", tint = DustoSilver, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        Text("Parcourir par genre", style = MaterialTheme.typography.titleLarge, color = DustoWhite)
        Spacer(modifier = Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 152.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            items(MUSIC_GENRES) { genre ->
                val isRed = genre.hashCode() % 2 == 0
                Box(
                    modifier = Modifier
                        .height(84.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                if (isRed) listOf(DustoCrimson, Color(0xFF28060A))
                                else listOf(Color(0xFF242838), DustoCrimsonDeep)
                            )
                        )
                        .clickable { onSubmitSearch(genre) }
                        .padding(14.dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    Text(
                        text = genre,
                        style = MaterialTheme.typography.titleMedium,
                        color = DustoWhite
                    )
                }
            }
        }
    }
}

private enum class SearchTab(val label: String) {
    ALL("Tous"),
    TRACKS("Titres"),
    ARTISTS("Artistes"),
    COLLECTIONS("Albums & Playlists")
}

@Composable
fun SearchResultsScreen(
    query: String,
    searchState: UiState<SearchResultsBundle>,
    playbackState: PlaybackUiState,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    activeDownloadIds: Set<String>,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onNewSearch: (String) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenCollection: (AlbumOrPlaylist) -> Unit
) {
    var editableQuery by remember(query) { mutableStateOf(query) }
    var selectedTab by remember { mutableStateOf(SearchTab.ALL) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = DustoWhite)
            }
            OutlinedTextField(
                value = editableQuery,
                onValueChange = { editableQuery = it },
                singleLine = true,
                placeholder = { Text("Rechercher...", color = DustoSilver) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (editableQuery.isNotBlank()) onNewSearch(editableQuery)
                }),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DustoCrimson,
                    unfocusedBorderColor = Color(0x44FFFFFF),
                    focusedTextColor = DustoWhite,
                    unfocusedTextColor = DustoWhite
                ),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchTab.entries.forEach { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = { Text(tab.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DustoCrimson,
                        selectedLabelColor = DustoWhite,
                        containerColor = Color(0x28FFFFFF),
                        labelColor = DustoSilver
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (searchState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DustoCrimson)
                }
            }
            is UiState.Error -> {
                ErrorGlassCard(message = searchState.message, onRetry = { onNewSearch(editableQuery) })
            }
            is UiState.Success -> {
                val bundle = searchState.data
                val noResults = bundle.tracks.isEmpty() && bundle.artists.isEmpty() && bundle.playlistsAndAlbums.isEmpty()
                if (noResults) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Aucun résultat pour « $query ».",
                            style = MaterialTheme.typography.titleMedium,
                            color = DustoSilver
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if ((selectedTab == SearchTab.ALL || selectedTab == SearchTab.ARTISTS) && bundle.artists.isNotEmpty()) {
                            item {
                                Text("Artistes", style = MaterialTheme.typography.titleLarge, color = DustoWhite)
                            }
                            items(bundle.artists.take(if (selectedTab == SearchTab.ALL) 5 else 20), key = { "art_${it.id}" }) { artist ->
                                LiquidGlassSurface(
                                    cornerRadius = 16.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenArtist(artist.id) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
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
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(artist.name, style = MaterialTheme.typography.titleMedium, color = DustoWhite)
                                                if (artist.isVerified) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Icon(Icons.Default.Verified, contentDescription = null, tint = DustoCrimsonGlow, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            Text("${artist.followerCount} abonnés • ${artist.trackCount} titres", style = MaterialTheme.typography.bodyMedium, color = DustoSilver)
                                        }
                                    }
                                }
                            }
                        }

                        if ((selectedTab == SearchTab.ALL || selectedTab == SearchTab.COLLECTIONS) && bundle.playlistsAndAlbums.isNotEmpty()) {
                            item {
                                Text("Albums & Playlists", style = MaterialTheme.typography.titleLarge, color = DustoWhite)
                            }
                            items(bundle.playlistsAndAlbums.take(if (selectedTab == SearchTab.ALL) 5 else 20), key = { "col_${it.id}" }) { col ->
                                LiquidGlassSurface(
                                    cornerRadius = 16.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenCollection(col) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF1A1C25))
                                        ) {
                                            if (col.artworkUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = col.artworkUrl,
                                                    contentDescription = col.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(col.title, style = MaterialTheme.typography.titleMedium, color = DustoWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${if (col.isAlbum) "Album" else "Playlist"} • ${col.creatorName}", style = MaterialTheme.typography.bodyMedium, color = DustoSilver)
                                        }
                                    }
                                }
                            }
                        }

                        if ((selectedTab == SearchTab.ALL || selectedTab == SearchTab.TRACKS) && bundle.tracks.isNotEmpty()) {
                            item {
                                Text("Titres", style = MaterialTheme.typography.titleLarge, color = DustoWhite)
                            }
                            itemsIndexed(bundle.tracks, key = { _, t -> "sr_${t.id}" }) { idx, track ->
                                TrackRowItem(
                                    track = track,
                                    isPlayingThis = playbackState.currentTrack?.id == track.id,
                                    isActuallyPlaying = playbackState.isPlaying,
                                    isFavorite = favoriteIds.contains(track.id),
                                    isDownloaded = downloadedIds.contains(track.id),
                                    isDownloading = activeDownloadIds.contains(track.id),
                                    onPlayClick = { onPlayTracks(bundle.tracks, idx) },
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
    }
}
