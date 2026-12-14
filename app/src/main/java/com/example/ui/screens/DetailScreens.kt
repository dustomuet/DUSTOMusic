package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.AlbumOrPlaylist
import com.example.model.PlaybackUiState
import com.example.model.PlaylistTrackDoc
import com.example.model.Track
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.TrackRowItem
import com.example.ui.theme.DustoBlack
import com.example.ui.theme.DustoCrimson
import com.example.ui.theme.DustoCrimsonGlow
import com.example.ui.theme.DustoSilver
import com.example.ui.theme.DustoWhite
import com.example.ui.viewmodel.ArtistDetailState
import com.example.ui.viewmodel.UiState

@Composable
fun ArtistDetailScreen(
    artistState: UiState<ArtistDetailState>,
    playbackState: PlaybackUiState,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    activeDownloadIds: Set<String>,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenCollection: (AlbumOrPlaylist) -> Unit
) {
    when (artistState) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = DustoCrimson)
            }
        }
        is UiState.Error -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(16.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = DustoWhite)
                }
                Spacer(modifier = Modifier.height(16.dp))
                ErrorGlassCard(message = artistState.message, onRetry = onRetry)
            }
        }
        is UiState.Success -> {
            val data = artistState.data
            val artist = data.artist
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomContentPadding.calculateBottomPadding() + 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(270.dp)
                    ) {
                        if (artist.coverPhotoUrl.isNotBlank()) {
                            AsyncImage(
                                model = artist.coverPhotoUrl,
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .alpha(0.65f)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0x55000000), DustoBlack)
                                    )
                                )
                        )
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(8.dp)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = DustoWhite)
                        }

                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(74.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1A1C24))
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
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = DustoWhite,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (artist.isVerified) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(Icons.Default.Verified, contentDescription = "Vérifié", tint = DustoCrimsonGlow)
                                    }
                                }
                                Text(
                                    text = "${artist.followerCount} abonnés • ${artist.trackCount} titres",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DustoSilver
                                )
                            }
                        }
                    }
                }

                if (artist.bio.isNotBlank()) {
                    item {
                        Text(
                            text = artist.bio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = DustoSilver,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                if (data.tracks.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { onPlayTracks(data.tracks, 0) },
                                colors = ButtonDefaults.buttonColors(containerColor = DustoCrimson),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tout lire")
                            }
                            OutlinedButton(
                                onClick = { onPlayTracks(data.tracks.shuffled(), 0) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Shuffle, contentDescription = null, tint = DustoWhite)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Aléatoire", color = DustoWhite)
                            }
                        }
                    }
                }

                if (data.collections.isNotEmpty()) {
                    item {
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            Text("Albums & Playlists", style = MaterialTheme.typography.titleLarge, color = DustoWhite)
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(data.collections, key = { it.id }) { col ->
                                    CollectionCardItem(item = col, onClick = { onOpenCollection(col) })
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Titres populaires",
                        style = MaterialTheme.typography.titleLarge,
                        color = DustoWhite,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                itemsIndexed(data.tracks, key = { _, t -> "art_tr_${t.id}" }) { idx, track ->
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        TrackRowItem(
                            track = track,
                            isPlayingThis = playbackState.currentTrack?.id == track.id,
                            isActuallyPlaying = playbackState.isPlaying,
                            isFavorite = favoriteIds.contains(track.id),
                            isDownloaded = downloadedIds.contains(track.id),
                            isDownloading = activeDownloadIds.contains(track.id),
                            onPlayClick = { onPlayTracks(data.tracks, idx) },
                            onFavoriteClick = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onDownloadClick = { onDownloadTrack(track) },
                            onArtistClick = null
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CollectionDetailScreen(
    isAlbumPage: Boolean,
    collectionState: UiState<AlbumOrPlaylist>,
    customPlaylistTracks: List<PlaylistTrackDoc>,
    playbackState: PlaybackUiState,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    activeDownloadIds: Set<String>,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenArtist: (String) -> Unit,
    onRenamePlaylist: (String, String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveTrackFromPlaylist: (String, String) -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    when (collectionState) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = DustoCrimson)
            }
        }
        is UiState.Error -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(16.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = DustoWhite)
                }
                Spacer(modifier = Modifier.height(16.dp))
                ErrorGlassCard(message = collectionState.message, onRetry = onRetry)
            }
        }
        is UiState.Success -> {
            val col = collectionState.data
            if (showEditDialog) {
                var name by remember { mutableStateOf(col.title) }
                var desc by remember { mutableStateOf(col.description) }
                AlertDialog(
                    onDismissRequest = { showEditDialog = false },
                    containerColor = Color(0xFF151720),
                    title = { Text("Modifier la playlist", color = DustoWhite) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("Nom") },
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = desc,
                                onValueChange = { desc = it },
                                label = { Text("Description") }
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            if (name.isNotBlank()) {
                                onRenamePlaylist(col.id, name, desc)
                                showEditDialog = false
                            }
                        }) { Text("Enregistrer", color = DustoCrimsonGlow) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showEditDialog = false }) { Text("Annuler", color = DustoSilver) }
                    }
                )
            }

            if (showDeleteConfirm) {
                AlertDialog(
                    onDismissRequest = { showDeleteConfirm = false },
                    containerColor = Color(0xFF151720),
                    title = { Text("Supprimer « ${col.title} » ?", color = DustoWhite) },
                    text = { Text("Cette action supprimera définitivement votre playlist.", color = DustoSilver) },
                    confirmButton = {
                        TextButton(onClick = {
                            showDeleteConfirm = false
                            onDeletePlaylist(col.id)
                        }) { Text("Supprimer", color = DustoCrimsonGlow) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDeleteConfirm = false }) { Text("Annuler", color = DustoSilver) }
                    }
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = DustoWhite)
                        }
                        if (col.isCustomUserPlaylist) {
                            Row {
                                IconButton(
                                    onClick = { showEditDialog = true },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Renommer", tint = DustoWhite)
                                }
                                IconButton(
                                    onClick = { showDeleteConfirm = true },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = DustoCrimsonGlow)
                                }
                            }
                        }
                    }
                }

                item {
                    LiquidGlassSurface(cornerRadius = 24.dp, crimsonAccent = true, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(168.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xFF1A1C24)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (col.artworkUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = col.artworkUrl,
                                        contentDescription = col.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = DustoSilver,
                                        modifier = Modifier.size(54.dp)
                                    )
                                }
                            }

                            Text(
                                text = if (isAlbumPage || col.isAlbum) "ALBUM" else "PLAYLIST",
                                style = MaterialTheme.typography.labelMedium,
                                color = DustoCrimsonGlow
                            )
                            Text(
                                text = col.title,
                                style = MaterialTheme.typography.headlineLarge,
                                color = DustoWhite
                            )
                            Text(
                                text = "${col.creatorName} • ${col.tracks.size} titres",
                                style = MaterialTheme.typography.bodyMedium,
                                color = DustoSilver
                            )
                            if (col.description.isNotBlank()) {
                                Text(
                                    text = col.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DustoSilver,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (col.tracks.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { onPlayTracks(col.tracks, 0) },
                                        colors = ButtonDefaults.buttonColors(containerColor = DustoCrimson),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("collection_play_all")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Lire")
                                    }
                                    OutlinedButton(
                                        onClick = { onPlayTracks(col.tracks.shuffled(), 0) },
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Shuffle, contentDescription = null, tint = DustoWhite)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Aléatoire", color = DustoWhite)
                                    }
                                }
                            }
                        }
                    }
                }

                if (col.tracks.isEmpty()) {
                    item {
                        LiquidGlassSurface(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Aucun morceau pour le moment. Utilisez le menu d'un titre pour l'ajouter ici.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = DustoSilver,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    val downloadableCount = col.tracks.count { it.isDownloadable && !downloadedIds.contains(it.id) }
                    if (downloadableCount > 0) {
                        item {
                            OutlinedButton(
                                onClick = {
                                    col.tracks.filter { it.isDownloadable && !downloadedIds.contains(it.id) }
                                        .forEach { onDownloadTrack(it) }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, tint = DustoWhite)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Télécharger $downloadableCount titres disponibles hors ligne", color = DustoWhite)
                            }
                        }
                    }

                    itemsIndexed(col.tracks, key = { idx, t -> "col_${idx}_${t.id}" }) { idx, track ->
                        val docItemId = if (col.isCustomUserPlaylist) {
                            customPlaylistTracks.getOrNull(idx)?.id
                        } else null

                        TrackRowItem(
                            track = track,
                            isPlayingThis = playbackState.currentTrack?.id == track.id,
                            isActuallyPlaying = playbackState.isPlaying,
                            isFavorite = favoriteIds.contains(track.id),
                            isDownloaded = downloadedIds.contains(track.id),
                            isDownloading = activeDownloadIds.contains(track.id),
                            onPlayClick = { onPlayTracks(col.tracks, idx) },
                            onFavoriteClick = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onDownloadClick = { onDownloadTrack(track) },
                            onArtistClick = if (track.artistId.isNotBlank()) {
                                { onOpenArtist(track.artistId) }
                            } else null,
                            extraMenuLabel = if (docItemId != null) "Retirer de cette playlist" else null,
                            onExtraMenuClick = if (docItemId != null) {
                                { onRemoveTrackFromPlaylist(col.id, docItemId) }
                            } else null
                        )
                    }
                }
            }
        }
    }
}
