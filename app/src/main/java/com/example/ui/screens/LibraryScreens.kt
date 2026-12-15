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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.DownloadedTrackEntity
import com.example.model.FavoriteTrackDoc
import com.example.model.HistoryEntryDoc
import com.example.model.PlaybackUiState
import com.example.model.Track
import com.example.model.UserPlaylistDoc
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.TrackRowItem
import com.example.ui.components.formatBytesHuman
import com.example.ui.components.formatDurationSec
import com.example.ui.theme.DustoCrimson
import com.example.ui.theme.DustoCrimsonGlow
import com.example.ui.theme.DustoSilver
import com.example.ui.theme.DustoWhite
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.UiState

// Screen 10: Bibliothèque
@Composable
fun LibraryScreen(
    playlistsState: UiState<List<UserPlaylistDoc>>,
    isGuestMode: Boolean = false,
    favoritesCount: Int,
    downloadsCount: Int,
    totalVaultBytes: Long,
    historyCount: Int,
    bottomContentPadding: PaddingValues,
    onCreatePlaylist: (String, String) -> Unit,
    onImportLocalAudio: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenEqualizer: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, desc ->
                onCreatePlaylist(name, desc)
                showCreateDialog = false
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
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Bibliothèque",
                        style = MaterialTheme.typography.headlineLarge,
                        color = DustoWhite
                    )
                    Text(
                        text = if (isGuestMode) "Session invité locale (hors cloud)" else "Synchronisée avec votre compte Dustø",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DustoSilver
                    )
                }
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = DustoCrimson),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("create_playlist_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Playlist")
                }
            }
        }

        // Quick Access Hub Cards (Favorites, Downloads, History, Equalizer)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LibraryQuickCard(
                        title = "Favoris",
                        subtitle = "$favoritesCount titres",
                        icon = Icons.Default.Favorite,
                        accentTint = DustoCrimsonGlow,
                        onClick = onOpenFavorites,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lib_favorites_card")
                    )
                    LibraryQuickCard(
                        title = "Hors ligne",
                        subtitle = "$downloadsCount • ${formatBytesHuman(totalVaultBytes)}",
                        icon = Icons.Default.DownloadDone,
                        accentTint = SuccessGreen,
                        onClick = onOpenDownloads,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lib_downloads_card")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LibraryQuickCard(
                        title = "Historique",
                        subtitle = "$historyCount écoutes",
                        icon = Icons.Default.History,
                        accentTint = DustoWhite,
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lib_history_card")
                    )
                    LibraryQuickCard(
                        title = "Égaliseur 7 bandes",
                        subtitle = "Audio DSP",
                        icon = Icons.Default.Equalizer,
                        accentTint = DustoCrimsonGlow,
                        onClick = onOpenEqualizer,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lib_eq_card")
                    )
                }
                OutlinedButton(
                    onClick = onImportLocalAudio,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("import_local_audio_lib_btn")
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, tint = DustoCrimsonGlow)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Importer des fichiers audio (MP3, FLAC, WAV)", color = DustoWhite)
                }
            }
        }

        item {
            SectionHeader(
                title = "Vos playlists",
                subtitle = "Créez et organisez vos sélections musicales"
            )
        }

        when (playlistsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = DustoCrimson)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    ErrorGlassCard(message = playlistsState.message, onRetry = {})
                }
            }
            is UiState.Success -> {
                val playlists = playlistsState.data
                if (playlists.isEmpty()) {
                    item {
                        LiquidGlassSurface(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Aucune playlist personnalisée",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DustoWhite
                                )
                                Text(
                                    text = "Créez votre première playlist pour rassembler vos morceaux favoris.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DustoSilver
                                )
                                OutlinedButton(
                                    onClick = { showCreateDialog = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = DustoWhite)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Créer une playlist", color = DustoWhite)
                                }
                            }
                        }
                    }
                } else {
                    items(playlists, key = { it.id }) { pl ->
                        LiquidGlassSurface(
                            cornerRadius = 18.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPlaylist(pl.id) }
                                .testTag("playlist_card_${pl.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF1A1C24)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (pl.coverUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = pl.coverUrl,
                                            contentDescription = pl.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.QueueMusic,
                                            contentDescription = null,
                                            tint = DustoCrimsonGlow,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = DustoWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${pl.trackCount} titres" +
                                            if (pl.description.isNotBlank()) " • ${pl.description}" else "",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = DustoSilver,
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
    }
}

@Composable
private fun LibraryQuickCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        cornerRadius = 20.dp,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accentTint,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = DustoWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = DustoSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// Screen 11: Téléchargements (Coffre chiffré AES-256)
@Composable
fun DownloadsScreen(
    downloadedTracks: List<DownloadedTrackEntity>,
    totalVaultBytes: Long,
    playbackState: PlaybackUiState,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onImportLocalAudio: () -> Unit = {},
    onPlayTracks: (List<Track>, Int) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onDeleteAllDownloads: () -> Unit
) {
    var showClearConfirm by remember { mutableStateOf(false) }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = Color(0xFF151720),
            title = { Text("Vider le coffre hors ligne ?", color = DustoWhite) },
            text = {
                Text(
                    "Tous les fichiers audio chiffrés (${formatBytesHuman(totalVaultBytes)}) seront supprimés de cet appareil.",
                    color = DustoSilver
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onDeleteAllDownloads()
                }) { Text("Tout supprimer", color = DustoCrimsonGlow) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Annuler", color = DustoSilver) }
            }
        )
    }

    val tracks = remember(downloadedTracks) { downloadedTracks.map { it.toTrack() } }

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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = DustoWhite)
                    }
                    Text(
                        text = "Téléchargements",
                        style = MaterialTheme.typography.headlineMedium,
                        color = DustoWhite
                    )
                }
                if (downloadedTracks.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_vault_btn")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Vider le coffre", tint = DustoCrimsonGlow)
                    }
                }
            }
        }

        // Vault Storage Meter
        item {
            LiquidGlassSurface(
                cornerRadius = 22.dp,
                crimsonAccent = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = SuccessGreen)
                        Text(
                            text = "COFFRE AUDIO CHIFFRÉ AES-256",
                            style = MaterialTheme.typography.labelMedium,
                            color = SuccessGreen
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = formatBytesHuman(totalVaultBytes),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.headlineLarge,
                                color = DustoWhite
                            )
                            Text(
                                text = "${downloadedTracks.size} morceaux stockés hors ligne (non exportables)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = DustoSilver
                            )
                        }
                    }

                    if (tracks.isNotEmpty()) {
                        Button(
                            onClick = { onPlayTracks(tracks, 0) },
                            colors = ButtonDefaults.buttonColors(containerColor = DustoCrimson),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("play_all_offline_btn")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tout écouter sans Internet")
                        }
                    }

                    OutlinedButton(
                        onClick = onImportLocalAudio,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("import_local_audio_vault_btn")
                    ) {
                        Icon(Icons.Default.AudioFile, contentDescription = null, tint = DustoWhite)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Importer MP3 / FLAC / WAV", color = DustoWhite)
                    }
                }
            }
        }

        if (downloadedTracks.isEmpty()) {
            item {
                LiquidGlassSurface(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Aucun morceau hors ligne. Téléchargez des titres autorisés ou importez vos propres fichiers MP3, FLAC ou WAV depuis votre téléphone.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = DustoSilver
                        )
                        OutlinedButton(
                            onClick = onImportLocalAudio,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("import_local_audio_empty_btn")
                        ) {
                            Icon(Icons.Default.AudioFile, contentDescription = null, tint = DustoCrimsonGlow)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Importer des fichiers audio locaux", color = DustoWhite)
                        }
                    }
                }
            }
        } else {
            itemsIndexed(downloadedTracks, key = { _, e -> e.trackId }) { idx, entity ->
                val track = tracks[idx]
                val isPlayingThis = playbackState.currentTrack?.id == entity.trackId
                LiquidGlassSurface(
                    cornerRadius = 18.dp,
                    crimsonAccent = isPlayingThis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayTracks(tracks, idx) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1A1C24)),
                            contentAlignment = Alignment.Center
                        ) {
                            val artModel = entity.localArtPath.ifBlank { entity.artworkUrl }
                            if (artModel.isNotBlank()) {
                                AsyncImage(
                                    model = artModel,
                                    contentDescription = entity.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = DustoSilver)
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entity.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isPlayingThis) DustoCrimsonGlow else DustoWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${entity.artistName} • ${formatDurationSec(entity.durationSec)} • ${formatBytesHuman(entity.fileSizeBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = DustoSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onDeleteDownload(entity.trackId) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_dl_${entity.trackId}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Supprimer ${entity.title}",
                                tint = DustoSilver
                            )
                        }
                    }
                }
            }
        }
    }
}

// Screen 12: Favoris
@Composable
fun FavoritesScreen(
    favoritesState: UiState<List<FavoriteTrackDoc>>,
    playbackState: PlaybackUiState,
    downloadedIds: Set<String>,
    activeDownloadIds: Set<String>,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenArtist: (String) -> Unit
) {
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = DustoWhite)
                }
                Text(
                    text = "Titres favoris",
                    style = MaterialTheme.typography.headlineMedium,
                    color = DustoWhite
                )
            }
        }

        when (favoritesState) {
            is UiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = DustoCrimson)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    ErrorGlassCard(message = favoritesState.message, onRetry = {})
                }
            }
            is UiState.Success -> {
                val tracks = favoritesState.data.map { it.toTrack() }
                if (tracks.isEmpty()) {
                    item {
                        LiquidGlassSurface(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Vous n'avez pas encore de titres favoris. Touchez le cœur sur n'importe quel morceau pour l'enregistrer ici.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = DustoSilver,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onPlayTracks(tracks, 0) },
                                colors = ButtonDefaults.buttonColors(containerColor = DustoCrimson),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tout lire (${tracks.size})")
                            }
                            OutlinedButton(
                                onClick = { onPlayTracks(tracks.shuffled(), 0) },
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
                    itemsIndexed(tracks, key = { _, t -> "fav_${t.id}" }) { idx, track ->
                        TrackRowItem(
                            track = track,
                            isPlayingThis = playbackState.currentTrack?.id == track.id,
                            isActuallyPlaying = playbackState.isPlaying,
                            isFavorite = true,
                            isDownloaded = downloadedIds.contains(track.id),
                            isDownloading = activeDownloadIds.contains(track.id),
                            onPlayClick = { onPlayTracks(tracks, idx) },
                            onFavoriteClick = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onDownloadClick = { onDownloadTrack(track) },
                            onArtistClick = if (track.artistId.isNotBlank()) {
                                { onOpenArtist(track.artistId) }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

// Screen 13: Historique d'écoute
@Composable
fun HistoryScreen(
    historyState: UiState<List<HistoryEntryDoc>>,
    playbackState: PlaybackUiState,
    favoriteIds: Set<String>,
    downloadedIds: Set<String>,
    activeDownloadIds: Set<String>,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onClearHistory: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenArtist: (String) -> Unit
) {
    var showClearConfirm by remember { mutableStateOf(false) }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = Color(0xFF151720),
            title = { Text("Effacer l'historique d'écoute ?", color = DustoWhite) },
            text = { Text("Les entrées récentes seront supprimées de votre compte.", color = DustoSilver) },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearHistory()
                }) { Text("Effacer", color = DustoCrimsonGlow) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Annuler", color = DustoSilver) }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = DustoWhite)
                    }
                    Text(
                        text = "Historique d'écoute",
                        style = MaterialTheme.typography.headlineMedium,
                        color = DustoWhite
                    )
                }
                if (historyState is UiState.Success && historyState.data.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_history_btn")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Effacer l'historique", tint = DustoCrimsonGlow)
                    }
                }
            }
        }

        when (historyState) {
            is UiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = DustoCrimson)
                    }
                }
            }
            is UiState.Error -> {
                item { ErrorGlassCard(message = historyState.message, onRetry = {}) }
            }
            is UiState.Success -> {
                val tracks = historyState.data.map { it.toTrack() }
                if (tracks.isEmpty()) {
                    item {
                        LiquidGlassSurface(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Votre historique d'écoute est vide pour l'instant. Lancez un morceau pour le voir apparaître ici.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = DustoSilver,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(tracks, key = { idx, t -> "hist_${idx}_${t.id}" }) { idx, track ->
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
                            onArtistClick = if (track.artistId.isNotBlank()) {
                                { onOpenArtist(track.artistId) }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF151720),
        title = { Text("Nouvelle playlist", color = DustoWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom de la playlist") },
                    singleLine = true,
                    modifier = Modifier.testTag("new_playlist_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optionnel)") }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim(), description.trim()) },
                modifier = Modifier.testTag("confirm_create_playlist_btn")
            ) {
                Text("Créer", color = DustoCrimsonGlow)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler", color = DustoSilver) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPickerModal(
    track: Track,
    playlists: List<UserPlaylistDoc>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onCreatePlaylist: (String, String) -> Unit
) {
    var showCreateInline by remember { mutableStateOf(false) }

    if (showCreateInline) {
        CreatePlaylistDialog(
            onDismiss = { showCreateInline = false },
            onConfirm = { name, desc ->
                onCreatePlaylist(name, desc)
                showCreateInline = false
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF10121A)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Ajouter à une playlist", style = MaterialTheme.typography.titleLarge, color = DustoWhite)
                    Text(
                        text = "${track.title} • ${track.artistName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DustoSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(onClick = { showCreateInline = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = DustoCrimsonGlow)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Nouvelle", color = DustoCrimsonGlow)
                }
            }

            if (playlists.isEmpty()) {
                Text(
                    text = "Aucune playlist disponible. Créez-en une avec le bouton Nouvelle ci-dessus.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DustoSilver,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(playlists, key = { it.id }) { pl ->
                        LiquidGlassSurface(
                            cornerRadius = 16.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectPlaylist(pl.id)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.QueueMusic, contentDescription = null, tint = DustoCrimsonGlow)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.titleMedium, color = DustoWhite)
                                    Text("${pl.trackCount} titres", style = MaterialTheme.typography.bodyMedium, color = DustoSilver)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
