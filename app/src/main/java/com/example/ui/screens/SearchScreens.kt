package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.remote.SearchSuggestionsBundle
import com.example.data.remote.extractSpotifyResource
import com.example.model.AlbumOrPlaylist
import com.example.model.Artist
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
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    searchHistory: List<SearchHistoryEntity>,
    recommendedSearches: List<String>,
    recommendedArtists: List<Artist>,
    searchSuggestions: SearchSuggestionsBundle,
    isLoadingSuggestions: Boolean,
    bottomContentPadding: PaddingValues,
    onQueryInputChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onDeleteHistoryQuery: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onPlayTrack: (Track) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val hasActiveDraft = query.trim().length >= 2

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Recherche",
                    style = MaterialTheme.typography.headlineLarge,
                    color = DustoWhite
                )

                OutlinedTextField(
                    value = query,
                    onValueChange = { next ->
                        query = next
                        onQueryInputChange(next)
                    },
                    placeholder = { Text("Titres, artistes, ou lien Spotify...", color = DustoSilver) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = DustoCrimsonGlow) },
                    trailingIcon = {
                        if (query.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    query = ""
                                    onQueryInputChange("")
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Effacer", tint = DustoSilver)
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (query.isNotBlank()) onSubmitSearch(query.trim())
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

                val detectedSpotifyRef = remember(query) { extractSpotifyResource(query) }
                if (detectedSpotifyRef != null) {
                    LiquidGlassSurface(
                        cornerRadius = 16.dp,
                        crimsonAccent = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSubmitSearch(query.trim()) }
                            .testTag("search_spotify_link_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, tint = DustoCrimsonGlow)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lien Spotify détecté (${detectedSpotifyRef.type})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DustoWhite
                                )
                                Text(
                                    text = "Appuyez pour extraire pochette oEmbed & lancer sur YouTube Music",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DustoSilver
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = DustoCrimsonGlow)
                        }
                    }
                }
            }
        }

        if (hasActiveDraft) {
            if (isLoadingSuggestions) {
                item {
                    LinearProgressIndicator(
                        color = DustoCrimson,
                        trackColor = Color(0x22FFFFFF),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            if (searchSuggestions.queries.isNotEmpty()) {
                item {
                    Text(
                        text = "Suggestions de recherche",
                        style = MaterialTheme.typography.titleMedium,
                        color = DustoWhite
                    )
                }
                itemsIndexed(searchSuggestions.queries, key = { idx, q -> "sug_q_${idx}_$q" }) { idx, suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSubmitSearch(suggestion) }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("search_suggestion_row_$idx"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = DustoCrimsonGlow,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = suggestion,
                            style = MaterialTheme.typography.bodyLarge,
                            color = DustoWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                query = suggestion
                                onQueryInputChange(suggestion)
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.NorthWest,
                                contentDescription = "Remplir la recherche",
                                tint = DustoSilver,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (searchSuggestions.artists.isNotEmpty()) {
                item {
                    Text(
                        text = "Artistes suggérés",
                        style = MaterialTheme.typography.titleMedium,
                        color = DustoWhite
                    )
                }
                items(searchSuggestions.artists, key = { "sug_art_${it.id}" }) { artist ->
                    LiquidGlassSurface(
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenArtist(artist.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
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
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = DustoWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (artist.isVerified) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            Icons.Default.Verified,
                                            contentDescription = null,
                                            tint = DustoCrimsonGlow,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Voir la page artiste",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DustoSilver
                                )
                            }
                        }
                    }
                }
            }

            if (searchSuggestions.tracks.isNotEmpty()) {
                item {
                    Text(
                        text = "Titres complets suggérés",
                        style = MaterialTheme.typography.titleMedium,
                        color = DustoWhite
                    )
                }
                items(searchSuggestions.tracks, key = { "sug_trk_${it.id}" }) { track ->
                    LiquidGlassSurface(
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayTrack(track) }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1A1C25))
                            ) {
                                if (track.artworkUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = track.artworkUrl,
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DustoWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artistName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DustoSilver,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = "Lire ${track.title}",
                                tint = DustoCrimsonGlow
                            )
                        }
                    }
                }
            }
        } else {
            if (searchHistory.isNotEmpty()) {
                item {
                    Column {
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
                    }
                }
            }

            if (recommendedSearches.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = "Recommandations pour vous",
                            subtitle = "Inspirées de vos écoutes, goûts et tendances"
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recommendedSearches.forEachIndexed { idx, rec ->
                                AssistChip(
                                    onClick = { onSubmitSearch(rec) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = DustoCrimsonGlow,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(rec, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = Color(0x28FFFFFF),
                                        labelColor = DustoWhite
                                    ),
                                    modifier = Modifier.testTag("search_recommendation_chip_$idx")
                                )
                            }
                        }
                    }
                }
            }

            if (recommendedArtists.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = "Artistes recommandés",
                            subtitle = "À découvrir en intégralité"
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(recommendedArtists, key = { "rec_art_${it.id}" }) { artist ->
                                LiquidGlassSurface(
                                    cornerRadius = 18.dp,
                                    modifier = Modifier
                                        .width(116.dp)
                                        .clickable { onOpenArtist(artist.id) }
                                        .testTag("recommended_artist_chip_${artist.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(64.dp)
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
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = DustoWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Parcourir par genre", style = MaterialTheme.typography.titleLarge, color = DustoWhite)
            }

            val genreRows = MUSIC_GENRES.chunked(2)
            items(genreRows) { rowGenres ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowGenres.forEach { genre ->
                        val isRed = genre.hashCode() % 2 == 0
                        Box(
                            modifier = Modifier
                                .weight(1f)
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
                    if (rowGenres.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private enum class SearchTab(val label: String) {
    ALL("Tous"),
    TRACKS("Titres complets"),
    RADIOS("Radios 24/7"),
    ARTISTS("Artistes"),
    COLLECTIONS("Albums & Playlists")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchResultsScreen(
    query: String,
    searchState: UiState<SearchResultsBundle>,
    recommendedSearches: List<String> = emptyList(),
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
    onOpenCollection: (AlbumOrPlaylist) -> Unit,
    onOpenYouTubeMusic: (Track) -> Unit = {}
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

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SearchTab.entries) { tab ->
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
                val fullTracksOnly = bundle.tracks.filter { it.provider != "Radio 24/7" }
                val radioTracksOnly = bundle.tracks.filter { it.provider == "Radio 24/7" }
                val noResults = bundle.tracks.isEmpty() && bundle.artists.isEmpty() && bundle.playlistsAndAlbums.isEmpty()
                if (noResults) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = "Aucun résultat trouvé pour « $query ».",
                                style = MaterialTheme.typography.titleMedium,
                                color = DustoSilver
                            )
                            if (recommendedSearches.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Suggestions complètes dans Dustø :",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = DustoWhite
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    recommendedSearches.take(6).forEach { rec ->
                                        AssistChip(
                                            onClick = { onNewSearch(rec) },
                                            label = { Text(rec) },
                                            colors = AssistChipDefaults.assistChipColors(
                                                containerColor = Color(0x28FFFFFF),
                                                labelColor = DustoWhite
                                            )
                                        )
                                    }
                                }
                            }
                        }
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

                        val displayedTracks = when (selectedTab) {
                            SearchTab.RADIOS -> radioTracksOnly
                            SearchTab.TRACKS -> fullTracksOnly
                            SearchTab.ALL -> bundle.tracks
                            else -> emptyList()
                        }

                        if (displayedTracks.isNotEmpty()) {
                            item {
                                Text(
                                    text = if (selectedTab == SearchTab.RADIOS) "Radios 24/7" else "Titres",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = DustoWhite
                                )
                            }
                            itemsIndexed(displayedTracks, key = { _, t -> "sr_${t.id}" }) { idx, track ->
                                if (track.provider == "Spotify") {
                                    SpotifyHybridTrackCard(
                                        track = track,
                                        isFavorite = favoriteIds.contains(track.id),
                                        isPlayingThis = playbackState.currentTrack?.id == track.id,
                                        onOpenYouTubeMusic = { onOpenYouTubeMusic(track) },
                                        onPlayPreview = { onPlayTracks(displayedTracks, idx) },
                                        onFavoriteClick = { onToggleFavorite(track) },
                                        onAddToPlaylist = { onAddToPlaylist(track) }
                                    )
                                } else {
                                    TrackRowItem(
                                        track = track,
                                        isPlayingThis = playbackState.currentTrack?.id == track.id,
                                        isActuallyPlaying = playbackState.isPlaying,
                                        isFavorite = favoriteIds.contains(track.id),
                                        isDownloaded = downloadedIds.contains(track.id),
                                        isDownloading = activeDownloadIds.contains(track.id),
                                        onPlayClick = { onPlayTracks(displayedTracks, idx) },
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
}

@Composable
private fun SpotifyHybridTrackCard(
    track: Track,
    isFavorite: Boolean,
    isPlayingThis: Boolean,
    onOpenYouTubeMusic: () -> Unit,
    onPlayPreview: () -> Unit,
    onFavoriteClick: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    LiquidGlassSurface(
        cornerRadius = 22.dp,
        crimsonAccent = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("spotify_hybrid_card_${track.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1A1C25))
                ) {
                    if (track.artworkUrl.isNotBlank()) {
                        AsyncImage(
                            model = track.artworkUrl,
                            contentDescription = "Pochette Spotify de ${track.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (track.streamUrl.isNotBlank()) "SPOTIFY • APERÇU & YT MUSIC" else "SPOTIFY OEMBED • 0 $",
                        style = MaterialTheme.typography.labelSmall,
                        color = SuccessGreen
                    )
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isPlayingThis) DustoCrimsonGlow else DustoWhite,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artistName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = DustoSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onFavoriteClick,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
                        tint = if (isFavorite) DustoCrimson else DustoSilver
                    )
                }
                IconButton(
                    onClick = onAddToPlaylist,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.PlaylistAdd,
                        contentDescription = "Ajouter à une playlist",
                        tint = DustoSilver
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenYouTubeMusic,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DustoCrimson,
                        contentColor = DustoWhite
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("spotify_open_ytmusic_btn_${track.id}")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Écouter sur YouTube Music", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (track.streamUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = onPlayPreview,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("spotify_preview_btn_${track.id}")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = DustoWhite, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("30s", color = DustoWhite)
                    }
                }
            }
        }
    }
}
