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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.AppSettingsState
import com.example.model.EQ_BAND_LABELS
import com.example.model.EqPreset
import com.example.model.ListeningStats
import com.example.model.MUSIC_GENRES
import com.example.model.UserProfileDoc
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.formatBytesHuman
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.DustoCrimson
import com.example.ui.theme.DustoCrimsonGlow
import com.example.ui.theme.DustoSilver
import com.example.ui.theme.DustoWhite
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.UiState
import com.google.firebase.auth.FirebaseUser
import java.util.Locale

// Screen 14: Profil & Statistiques d'écoute
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    firebaseUser: FirebaseUser?,
    isGuestMode: Boolean = false,
    profileState: UiState<UserProfileDoc?>,
    stats: ListeningStats,
    bottomContentPadding: PaddingValues,
    onTogglePreferredGenre: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenDownloads: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val profile = (profileState as? UiState.Success)?.data
    val displayName = if (isGuestMode) {
        "Invité Dustø"
    } else {
        profile?.displayName?.ifBlank { null }
            ?: firebaseUser?.displayName?.ifBlank { null }
            ?: "Auditeur Dustø"
    }
    val email = if (isGuestMode) {
        "Session locale (sans compte)"
    } else {
        profile?.email?.ifBlank { null } ?: firebaseUser?.email.orEmpty()
    }
    val photoUrl = if (isGuestMode) "" else profile?.photoUrl?.ifBlank { null } ?: firebaseUser?.photoUrl?.toString().orEmpty()
    val preferredGenres = profile?.preferredGenres.orEmpty()

    var showSignOutConfirm by remember { mutableStateOf(false) }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            containerColor = Color(0xFF151720),
            title = { Text("Se déconnecter ?", color = DustoWhite) },
            text = {
                Text(
                    "Vos favoris, playlists et statistiques restent synchronisés sur votre compte Google.",
                    color = DustoSilver
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOutClick()
                    },
                    modifier = Modifier.testTag("confirm_signout_btn")
                ) { Text("Déconnexion", color = DustoCrimsonGlow) }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) { Text("Annuler", color = DustoSilver) }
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
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Profil",
                    style = MaterialTheme.typography.headlineLarge,
                    color = DustoWhite
                )
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("profile_settings_btn")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "Paramètres", tint = DustoWhite)
                }
            }
        }

        // User Card
        item {
            LiquidGlassSurface(
                cornerRadius = 24.dp,
                crimsonAccent = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1C1F2B)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (photoUrl.isNotBlank()) {
                            AsyncImage(
                                model = photoUrl,
                                contentDescription = displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                tint = DustoWhite,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = DustoWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (email.isNotBlank()) {
                            Text(
                                text = email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = DustoSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "DJ Mood : ${profile?.djMood ?: "Énergie Nocturne"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = DustoCrimsonGlow
                        )
                    }
                }
            }
        }

        if (isGuestMode) {
            item {
                LiquidGlassSurface(
                    cornerRadius = 18.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Mode invité : vos écoutes et playlists restent sur cet appareil. Connectez Google pour la synchronisation cloud.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DustoSilver,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Listening Statistics
        item {
            SectionHeader(title = "Statistiques d'écoute", subtitle = "Votre activité Dustø en temps réel")
            Spacer(modifier = Modifier.height(10.dp))
            val minutes = (stats.totalListeningMs / 60_000L).coerceAtLeast(0L)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatGlassTile(
                        label = "Temps d'écoute",
                        value = "$minutes min",
                        modifier = Modifier.weight(1f)
                    )
                    StatGlassTile(
                        label = "Titres joués",
                        value = "${stats.tracksPlayedCount}",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatGlassTile(
                        label = "Genre favori",
                        value = stats.topGenre,
                        modifier = Modifier.weight(1f)
                    )
                    StatGlassTile(
                        label = "Coffre hors ligne",
                        value = "${stats.downloadsCount} (${formatBytesHuman(stats.downloadsSizeBytes)})",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Preferred Genres for AI DJ & Recommendations
        item {
            SectionHeader(
                title = "Goûts musicaux",
                subtitle = "Utilisés par votre DJ IA pour calibrer vos sessions"
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MUSIC_GENRES.forEach { genre ->
                    val selected = preferredGenres.contains(genre)
                    FilterChip(
                        selected = selected,
                        onClick = { onTogglePreferredGenre(genre) },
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

        // Shortcuts
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onOpenEqualizer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Equalizer, contentDescription = null, tint = DustoWhite)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ouvrir l'égaliseur 7 bandes", color = DustoWhite)
                }
                OutlinedButton(
                    onClick = onOpenDownloads,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = DustoWhite)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Gérer le coffre hors ligne", color = DustoWhite)
                }
                if (isGuestMode) {
                    Button(
                        onClick = onSignOutClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DustoCrimson,
                            contentColor = DustoWhite
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("guest_to_google_signin_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Se connecter avec Google")
                    }
                } else {
                    Button(
                        onClick = { showSignOutConfirm = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0x33E50914),
                            contentColor = DustoCrimsonGlow
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Déconnexion")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatGlassTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(cornerRadius = 18.dp, modifier = modifier) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = DustoSilver
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.titleLarge,
                color = DustoWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// Screen 15: Paramètres
@Composable
fun SettingsScreen(
    settings: AppSettingsState,
    streamCacheBytes: Long,
    totalVaultBytes: Long,
    sleepTimerRemainingMs: Long?,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onToggleOfflineOnly: (Boolean) -> Unit,
    onToggleAmoledBlack: (Boolean) -> Unit,
    onToggleFadeSleepTimer: (Boolean) -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onClearStreamCache: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenDownloads: () -> Unit,
    onSaveSpotifyClientId: (String) -> Unit = {},
    onConnectSpotifyPkce: (String) -> Unit = {},
    onDisconnectSpotify: () -> Unit = {}
) {
    var spotifyClientIdInput by remember(settings.spotifyClientId) {
        mutableStateOf(settings.spotifyClientId)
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
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = DustoWhite)
                }
                Text(
                    text = "Paramètres",
                    style = MaterialTheme.typography.headlineMedium,
                    color = DustoWhite
                )
            }
        }

        item {
            SettingsToggleCard(
                icon = Icons.Default.WifiOff,
                title = "Mode hors ligne strict",
                subtitle = "Lire uniquement les titres enregistrés dans votre coffre chiffré",
                checked = settings.offlineModeOnly,
                onCheckedChange = onToggleOfflineOnly,
                testTag = "settings_offline_switch"
            )
        }

        item {
            SettingsToggleCard(
                icon = Icons.Default.DarkMode,
                title = "Noir pur AMOLED",
                subtitle = "Fond noir absolu #000000 pour les écrans OLED",
                checked = settings.amoledBlackMode,
                onCheckedChange = onToggleAmoledBlack,
                testTag = "settings_amoled_switch"
            )
        }

        item {
            SettingsToggleCard(
                icon = Icons.Default.Bedtime,
                title = "Fondu minuterie de sommeil",
                subtitle = "Baisse progressive du volume avant la mise en pause",
                checked = settings.fadeSleepTimer,
                onCheckedChange = onToggleFadeSleepTimer,
                testTag = "settings_fade_switch"
            )
        }

        // Sleep Timer Quick Picker
        item {
            LiquidGlassSurface(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Minuterie de sommeil", style = MaterialTheme.typography.titleMedium, color = DustoWhite)
                        if (sleepTimerRemainingMs != null) {
                            Text(
                                text = formatDurationMs(sleepTimerRemainingMs),
                                fontFamily = JetBrainsMonoFontFamily,
                                color = DustoCrimsonGlow
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(10, 15, 30, 45, 60)) { mins ->
                            FilterChip(
                                selected = false,
                                onClick = { onStartSleepTimer(mins) },
                                label = { Text("$mins min") },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color(0x28FFFFFF),
                                    labelColor = DustoWhite
                                )
                            )
                        }
                        if (sleepTimerRemainingMs != null) {
                            item {
                                FilterChip(
                                    selected = true,
                                    onClick = onCancelSleepTimer,
                                    label = { Text("Arrêter") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DustoCrimson,
                                        selectedLabelColor = DustoWhite
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // Audio & Cache Management
        item {
            LiquidGlassSurface(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.Cached, contentDescription = null, tint = DustoCrimsonGlow)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Stockage & Cache audio", style = MaterialTheme.typography.titleMedium, color = DustoWhite)
                            Text(
                                text = "Cache streaming : ${formatBytesHuman(streamCacheBytes)} • Coffre : ${formatBytesHuman(totalVaultBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = DustoSilver
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onClearStreamCache,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("clear_stream_cache_btn")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = DustoWhite)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Vider cache", color = DustoWhite)
                        }
                        OutlinedButton(
                            onClick = onOpenDownloads,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Text("Coffre hors ligne", color = DustoWhite)
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onOpenEqualizer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.Equalizer, contentDescription = null, tint = DustoWhite)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Configurer l'égaliseur 7 bandes", color = DustoWhite)
            }
        }

        // Spotify Metadata & OAuth 2.0 PKCE (0 $ / Sans Client Secret)
        item {
            LiquidGlassSurface(
                cornerRadius = 20.dp,
                crimsonAccent = settings.isSpotifyConnected,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = DustoCrimsonGlow)
                            Text(
                                text = "Spotify API (OAuth PKCE)",
                                style = MaterialTheme.typography.titleMedium,
                                color = DustoWhite
                            )
                        }
                        Text(
                            text = if (settings.isSpotifyConnected) "Connecté" else "oEmbed 0$",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (settings.isSpotifyConnected) SuccessGreen else DustoSilver
                        )
                    }
                    Text(
                        text = "Les liens Spotify collés dans la recherche fonctionnent gratuitement via oEmbed sans clé. Optionnel : ajoutez votre Client ID Spotify (OAuth PKCE, sans Client Secret) pour activer /v1/search.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DustoSilver
                    )
                    Text(
                        text = "Redirect URI : dustomusic://spotify-callback",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = DustoCrimsonGlow
                    )
                    OutlinedTextField(
                        value = spotifyClientIdInput,
                        onValueChange = { spotifyClientIdInput = it },
                        singleLine = true,
                        label = { Text("Client ID Spotify personnel", color = DustoSilver) },
                        placeholder = { Text("Ex: 3f8a9c...", color = DustoSilver.copy(alpha = 0.6f)) },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = DustoCrimson,
                            unfocusedBorderColor = Color(0x44FFFFFF),
                            focusedTextColor = DustoWhite,
                            unfocusedTextColor = DustoWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("spotify_client_id_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSaveSpotifyClientId(spotifyClientIdInput) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("spotify_save_client_id_btn")
                        ) {
                            Text("Enregistrer", color = DustoWhite, maxLines = 1)
                        }
                        if (settings.isSpotifyConnected) {
                            Button(
                                onClick = onDisconnectSpotify,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0x33E50914),
                                    contentColor = DustoCrimsonGlow
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("spotify_disconnect_btn")
                            ) {
                                Text("Déconnecter", maxLines = 1)
                            }
                        } else {
                            Button(
                                onClick = { onConnectSpotifyPkce(spotifyClientIdInput) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DustoCrimson,
                                    contentColor = DustoWhite
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("spotify_connect_pkce_btn")
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Connecter", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        item {
            LiquidGlassSurface(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Dustø Music", style = MaterialTheme.typography.titleMedium, color = DustoWhite)
                    Text(
                        text = "Version 1.0 • Architecture hybride Spotify + YouTube Music, Media3 & Coffre AES-256",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DustoSilver
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    LiquidGlassSurface(
        cornerRadius = 20.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = if (checked) DustoCrimsonGlow else DustoSilver)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = DustoWhite)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = DustoSilver)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = DustoWhite,
                    checkedTrackColor = DustoCrimson
                ),
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}

// Screen 16: Égaliseur 7 bandes + BassBoost + Virtualizer
@Composable
fun EqualizerScreen(
    settings: AppSettingsState,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onToggleEqEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onUpdateBand: (Int, Float) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit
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
        verticalArrangement = Arrangement.spacedBy(16.dp)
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
                        text = "Égaliseur 7 bandes",
                        style = MaterialTheme.typography.headlineMedium,
                        color = DustoWhite
                    )
                }
                Switch(
                    checked = settings.eqEnabled,
                    onCheckedChange = onToggleEqEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = DustoWhite,
                        checkedTrackColor = DustoCrimson
                    ),
                    modifier = Modifier.testTag("eq_master_switch")
                )
            }
        }

        // Presets
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Préréglages", style = MaterialTheme.typography.titleMedium, color = DustoWhite)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EqPreset.entries) { preset ->
                        FilterChip(
                            selected = settings.eqPreset == preset,
                            onClick = { onSelectPreset(preset) },
                            label = { Text(preset.label) },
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
        }

        // 7-band Vertical Faders
        item {
            LiquidGlassSurface(
                cornerRadius = 24.dp,
                crimsonAccent = settings.eqEnabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = if (settings.eqEnabled) DustoCrimsonGlow else DustoSilver
                        )
                        Text(
                            text = if (settings.eqEnabled) "Traitement DSP actif" else "Activez l'égaliseur pour moduler le son",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (settings.eqEnabled) SuccessGreen else DustoSilver
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EQ_BAND_LABELS.forEachIndexed { idx, freqLabel ->
                            val dbValue = settings.eqBandsDb.getOrElse(idx) { 0f }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%+.0f", dbValue),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (settings.eqEnabled) DustoWhite else DustoSilver
                                )
                                VerticalSlider(
                                    value = dbValue,
                                    valueRange = -12f..12f,
                                    enabled = settings.eqEnabled,
                                    onValueChange = { onUpdateBand(idx, it) },
                                    modifier = Modifier
                                        .height(160.dp)
                                        .testTag("eq_band_$idx")
                                )
                                Text(
                                    text = freqLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DustoSilver,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bass Boost & Virtualizer
        item {
            LiquidGlassSurface(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Bass Boost", style = MaterialTheme.typography.titleMedium, color = DustoWhite)
                            Text(
                                text = "${(settings.bassBoostStrength / 10)}%",
                                fontFamily = JetBrainsMonoFontFamily,
                                color = DustoCrimsonGlow
                            )
                        }
                        Slider(
                            value = settings.bassBoostStrength.toFloat(),
                            onValueChange = { onBassBoostChange(it.toInt()) },
                            valueRange = 0f..1000f,
                            enabled = settings.eqEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = DustoWhite,
                                activeTrackColor = DustoCrimson,
                                inactiveTrackColor = Color(0x33FFFFFF)
                            ),
                            modifier = Modifier.testTag("eq_bass_boost_slider")
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Spatialisation / Virtualizer", style = MaterialTheme.typography.titleMedium, color = DustoWhite)
                            Text(
                                text = "${(settings.virtualizerStrength / 10)}%",
                                fontFamily = JetBrainsMonoFontFamily,
                                color = DustoCrimsonGlow
                            )
                        }
                        Slider(
                            value = settings.virtualizerStrength.toFloat(),
                            onValueChange = { onVirtualizerChange(it.toInt()) },
                            valueRange = 0f..1000f,
                            enabled = settings.eqEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = DustoWhite,
                                activeTrackColor = DustoCrimson,
                                inactiveTrackColor = Color(0x33FFFFFF)
                            ),
                            modifier = Modifier.testTag("eq_virtualizer_slider")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = DustoWhite,
            activeTrackColor = DustoCrimson,
            inactiveTrackColor = Color(0x33FFFFFF)
        ),
        modifier = modifier
            .graphicsLayer {
                rotationZ = 270f
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = constraints.minHeight,
                        maxWidth = constraints.maxHeight,
                        minHeight = constraints.minWidth,
                        maxHeight = constraints.maxWidth
                    )
                )
                layout(placeable.height, placeable.width) {
                    placeable.place(-placeable.width, 0)
                }
            }
    )
}
