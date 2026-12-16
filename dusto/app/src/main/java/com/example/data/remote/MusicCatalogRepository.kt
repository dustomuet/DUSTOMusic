package com.example.data.remote

import android.util.Log
import com.example.data.local.CachedTrackEntity
import com.example.data.local.DustoDao
import com.example.model.AlbumOrPlaylist
import com.example.model.Artist
import com.example.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient

private const val TAG = "MusicCatalogRepo"
private val DEEZER_EXP_REGEX = Regex("exp=(\\d+)")

data class SearchResultsBundle(
    val tracks: List<Track> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlistsAndAlbums: List<AlbumOrPlaylist> = emptyList()
)

data class SearchSuggestionsBundle(
    val queries: List<String> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val tracks: List<Track> = emptyList()
)

data class HomeCatalogBundle(
    val trending: List<Track> = emptyList(),
    val newReleases: List<Track> = emptyList(),
    val liveRadios: List<Track> = emptyList(),
    val youTubeTrending: List<Track> = emptyList(),
    val downloadableTracks: List<Track> = emptyList(),
    val popularArtists: List<Artist> = emptyList(),
    val trendingPlaylists: List<AlbumOrPlaylist> = emptyList()
)

class MusicCatalogRepository(
    private val audiusManager: AudiusServiceManager,
    private val deezerManager: DeezerServiceManager,
    private val archiveManager: InternetArchiveServiceManager,
    private val radioManager: RadioBrowserServiceManager,
    private val youTubeManager: YouTubeServiceManager,
    private val spotifyManager: SpotifyServiceManager,
    private val dao: DustoDao
) {
    val httpClient: OkHttpClient get() = audiusManager.okHttpClient

    fun isYouTubeApiConfigured(): Boolean = youTubeManager.isApiKeyConfigured()

    suspend fun resolveYouTubeInput(input: String): Result<Track> = runCatalogCatching {
        val videoId = extractYouTubeVideoId(input)
            ?: throw IllegalArgumentException("Lien ou identifiant YouTube invalide.")
        youTubeManager.resolveVideoTrack(videoId)
    }

    private suspend fun <T> withHostFailover(block: suspend (AudiusApi, String) -> T): T {
        var lastError: Exception? = null
        val maxAttempts = audiusManager.hostCount().coerceAtLeast(2)
        for (attempt in 0 until maxAttempts) {
            val api = if (attempt == 0) audiusManager.getApi() else audiusManager.rotateHost()
            val host = audiusManager.currentHost()
            try {
                return block(api, host)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Audius request failed on $host (attempt ${attempt + 1}/$maxAttempts)", e)
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Impossible de joindre le catalogue Audius.")
    }

    private fun <T> interleave(
        primary: List<T>,
        secondary: List<T>,
        primaryBatch: Int = 2,
        keySelector: (T) -> String
    ): List<T> {
        val result = ArrayList<T>(primary.size + secondary.size)
        val seen = HashSet<String>(primary.size + secondary.size)
        var i = 0
        var j = 0
        while (i < primary.size || j < secondary.size) {
            repeat(primaryBatch) {
                if (i < primary.size) {
                    val item = primary[i++]
                    if (seen.add(keySelector(item))) result.add(item)
                }
            }
            if (j < secondary.size) {
                val item = secondary[j++]
                if (seen.add(keySelector(item))) result.add(item)
            }
        }
        return result
    }

    private fun prioritizeFullLength(tracks: List<Track>): List<Track> {
        val (full, short) = tracks.partition { it.durationSec == 0 || it.durationSec >= 45 }
        return full + short
    }

    private fun normalizeSearchText(value: String): String = value
        .lowercase()
        .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun searchRelevance(query: String, title: String, artist: String = ""): Int {
        val q = normalizeSearchText(query)
        val t = normalizeSearchText(title)
        val a = normalizeSearchText(artist)
        if (q.isBlank() || t.isBlank()) return 0
        if (t == q || "$t $a" == q) return 100
        if (t.contains(q)) return 90
        if (a == q || a.contains(q)) return 85
        val terms = q.split(' ').filter { it.length > 1 }.distinct()
        if (terms.isEmpty()) return 0
        val haystack = "$t $a"
        val matched = terms.count { term -> haystack.contains(term) }
        val titleMatched = terms.count { term -> t.contains(term) }
        return (matched * 10 / terms.size) + (titleMatched * 4 / terms.size)
    }

    private fun rankTracksForQuery(query: String, tracks: List<Track>): List<Track> =
        tracks.distinctBy { it.id }
            .map { it to searchRelevance(query, it.title, it.artistName) }
            .filter { (_, score) -> score >= 7 }
            .sortedByDescending { (_, score) -> score }
            .map { (track, _) -> track }

    private suspend fun fetchArchiveTracksFromDocs(
        docs: List<IaDocDto>,
        maxAlbumsToInspect: Int = 3,
        maxTracksPerAlbum: Int = 4,
        genreHint: String = ""
    ): List<Track> = coroutineScope {
        docs.filter { it.identifier.isNotBlank() }
            .take(maxAlbumsToInspect)
            .map { doc ->
                async {
                    runCatching {
                        archiveManager.api.getItemMetadata(doc.identifier)
                            .toTracks(doc.identifier, genreHint)
                            .take(maxTracksPerAlbum)
                    }.onFailure {
                        if (it is CancellationException) throw it
                    }.getOrElse { emptyList() }
                }
            }.awaitAll().flatten()
    }

    suspend fun loadHomeCatalog(): Result<HomeCatalogBundle> {
        return try {
            val bundle = coroutineScope {
                val audiusDef = async {
                    runCatching {
                        withHostFailover { api, host ->
                            coroutineScope {
                                val trendingDeferred = async {
                                    api.getTrendingTracks(limit = 30).data.orEmpty()
                                }
                                val undergroundDeferred = async {
                                    runCatching { api.getUndergroundTrending(limit = 25).data.orEmpty() }
                                        .getOrElse { emptyList() }
                                }
                                val playlistsDeferred = async {
                                    runCatching { api.getTrendingPlaylists(limit = 16).data.orEmpty() }
                                        .getOrElse { emptyList() }
                                }
                                Triple(
                                    trendingDeferred.await() to host,
                                    undergroundDeferred.await(),
                                    playlistsDeferred.await()
                                )
                            }
                        }
                    }.onFailure {
                        if (it is CancellationException) throw it
                        Log.w(TAG, "Audius home failed", it)
                    }.getOrNull()
                }

                val archiveDef = async {
                    runCatching {
                        val docs = archiveManager.api.searchAudioCollections(
                            query = "mediatype:audio AND (collection:netlabels OR collection:audio_music) AND format:VBR+MP3",
                            rows = 12
                        ).response?.docs.orEmpty().filter { it.identifier.isNotBlank() }
                        val tracks = fetchArchiveTracksFromDocs(
                            docs = docs,
                            maxAlbumsToInspect = 3,
                            maxTracksPerAlbum = 4
                        )
                        docs.map { it.toAlbumOrPlaylist() } to tracks
                    }.onFailure {
                        if (it is CancellationException) throw it
                        Log.w(TAG, "Archive.org home failed", it)
                    }.getOrElse { emptyList<AlbumOrPlaylist>() to emptyList<Track>() }
                }

                val radioDef = async {
                    runCatching {
                        radioManager.withFailover { api ->
                            coroutineScope {
                                val topDef = async {
                                    runCatching { api.getTopStations(limit = 16) }.getOrElse { emptyList() }
                                }
                                val hitsDef = async {
                                    runCatching { api.searchStations(tag = "pop", limit = 10) }.getOrElse { emptyList() }
                                }
                                val rapDef = async {
                                    runCatching { api.searchStations(tag = "hiphop", limit = 8) }.getOrElse { emptyList() }
                                }
                                val lofiDef = async {
                                    runCatching { api.searchStations(tag = "lofi", limit = 8) }.getOrElse { emptyList() }
                                }
                                (hitsDef.await() + rapDef.await() + lofiDef.await() + topDef.await())
                                    .mapNotNull { it.toTrackOrNull() }
                                    .distinctBy { it.id }
                                    .take(24)
                            }
                        }
                    }.onFailure {
                        if (it is CancellationException) throw it
                        Log.w(TAG, "RadioBrowser home failed", it)
                    }.getOrElse { emptyList() }
                }

                val ytTrendingDef = async {
                    runCatching {
                        youTubeManager.getTrendingMusic()
                    }.onFailure {
                        if (it is CancellationException) throw it
                        Log.w(TAG, "YouTube Music home failed", it)
                    }.getOrElse { emptyList() }
                }

                val audiusTriple = audiusDef.await()
                val (archiveAlbums, archiveTracks) = archiveDef.await()
                val liveRadios = radioDef.await()
                val ytTrending = ytTrendingDef.await()

                val host = audiusTriple?.first?.second.orEmpty()
                val audiusTrendingDtos = audiusTriple?.first?.first.orEmpty()
                val audiusTrending = if (host.isNotBlank()) {
                    prioritizeFullLength(
                        audiusTrendingDtos
                            .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                            .map { it.toTrack(host) }
                    )
                } else emptyList()

                val audiusUnderground = if (host.isNotBlank()) {
                    prioritizeFullLength(
                        audiusTriple?.second.orEmpty()
                            .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                            .map { it.toTrack(host) }
                    )
                } else emptyList()

                val audiusArtists = audiusTrendingDtos
                    .mapNotNull { it.user }
                    .filter { !it.id.isNullOrBlank() }
                    .distinctBy { it.id }
                    .take(18)
                    .map { it.toArtist() }

                val audiusPlaylists = audiusTriple?.third.orEmpty()
                    .filter { !it.id.isNullOrBlank() }
                    .map { it.toAlbumOrPlaylist() }

                val archiveArtists = archiveTracks
                    .filter { it.artistId.isNotBlank() }
                    .distinctBy { it.artistId }
                    .map { t ->
                        Artist(
                            id = t.artistId,
                            name = t.artistName,
                            profilePictureUrl = t.artworkUrl
                        )
                    }

                val mergedCatalogTrending = interleave(
                    audiusTrending,
                    archiveTracks.take(6),
                    primaryBatch = 3,
                    keySelector = { it.id }
                )
                val mergedTrending = mergedCatalogTrending
                val mergedNewReleases = interleave(
                    audiusUnderground,
                    archiveTracks.drop(6),
                    primaryBatch = 2,
                    keySelector = { it.id }
                )
                val downloadable = (audiusTrending + audiusUnderground + archiveTracks)
                    .filter { it.isDownloadable }
                    .distinctBy { it.id }

                val mergedArtists = interleave(
                    audiusArtists,
                    archiveArtists,
                    primaryBatch = 3,
                    keySelector = { it.id }
                ).take(22)

                val mergedCollections = interleave(
                    audiusPlaylists,
                    archiveAlbums,
                    primaryBatch = 2,
                    keySelector = { it.id }
                ).take(22)

                if (mergedTrending.isEmpty() && mergedNewReleases.isEmpty() && liveRadios.isEmpty()) {
                    throw IllegalStateException("Catalogue temporairement indisponible")
                }

                cacheSection("trending", mergedTrending.take(30))
                cacheSection("new_releases", mergedNewReleases.take(25))

                HomeCatalogBundle(
                    trending = mergedTrending,
                    newReleases = mergedNewReleases,
                    liveRadios = liveRadios,
                    youTubeTrending = ytTrending,
                    downloadableTracks = downloadable,
                    popularArtists = mergedArtists,
                    trendingPlaylists = mergedCollections
                )
            }
            Result.success(bundle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "loadHomeCatalog failed, falling back to Room cache", e)
            val cachedTrending = dao.getCachedSection("trending").map { it.toTrack() }.filter { !it.isPreviewOnly }
            val cachedNew = dao.getCachedSection("new_releases").map { it.toTrack() }.filter { !it.isPreviewOnly }
            if (cachedTrending.isNotEmpty() || cachedNew.isNotEmpty()) {
                Result.success(
                    HomeCatalogBundle(
                        trending = cachedTrending,
                        newReleases = cachedNew,
                        downloadableTracks = (cachedTrending + cachedNew).filter { it.isDownloadable }
                    )
                )
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun getTracksByGenre(genre: String): Result<List<Track>> = runCatalogCatching {
        coroutineScope {
            val audiusDef = async {
                runCatching {
                    withHostFailover { api, host ->
                        val trending = api.getTrendingTracks(genre = genre, limit = 25).data.orEmpty()
                            .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                            .map { it.toTrack(host) }
                        val searched = if (trending.size < 10) {
                            api.searchTracks(query = genre, limit = 25).data.orEmpty()
                                .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                                .map { it.toTrack(host) }
                        } else emptyList()
                        prioritizeFullLength((trending + searched).distinctBy { it.id })
                    }
                }.onFailure {
                    if (it is CancellationException) throw it
                    Log.w(TAG, "Audius genre $genre failed", it)
                }.getOrElse { emptyList() }
            }

            val archiveDef = async {
                runCatching {
                    val sanitized = genre.replace("/", " ").replace("\"", "").trim()
                    val docs = archiveManager.api.searchAudioCollections(
                        query = "($sanitized) AND mediatype:audio AND (collection:netlabels OR collection:audio_music) AND format:MP3",
                        rows = 5
                    ).response?.docs.orEmpty()
                    fetchArchiveTracksFromDocs(
                        docs = docs,
                        maxAlbumsToInspect = 3,
                        maxTracksPerAlbum = 4,
                        genreHint = genre
                    )
                }.onFailure {
                    if (it is CancellationException) throw it
                    Log.w(TAG, "Archive.org genre $genre failed", it)
                }.getOrElse { emptyList() }
            }

            val radioDef = async {
                runCatching {
                    val radioTag = mapGenreToRadioTag(genre)
                    radioManager.withFailover { api ->
                        api.searchStations(tag = radioTag, limit = 10)
                            .mapNotNull { it.toTrackOrNull() }
                            .distinctBy { it.id }
                    }
                }.onFailure {
                    if (it is CancellationException) throw it
                    Log.w(TAG, "RadioBrowser genre $genre failed", it)
                }.getOrElse { emptyList() }
            }

            val mergedFullTracks = interleave(
                audiusDef.await(),
                archiveDef.await(),
                primaryBatch = 3,
                keySelector = { it.id }
            )
            val merged = interleave(
                mergedFullTracks,
                radioDef.await(),
                primaryBatch = 4,
                keySelector = { it.id }
            )
            if (merged.isEmpty()) {
                throw IllegalStateException("Aucun morceau complet trouvé pour $genre")
            }
            merged
        }
    }

    private fun mapGenreToRadioTag(genre: String): String = when (genre.lowercase()) {
        "hip-hop/rap" -> "hiphop"
        "french pop" -> "french"
        "latin / reggaeton" -> "reggaeton"
        "r&b/soul" -> "rnb"
        "lo-fi" -> "lofi"
        "k-pop" -> "kpop"
        else -> genre.lowercase().substringBefore('/').trim()
    }

    suspend fun searchAll(
        query: String,
        spotifyAccessToken: String? = null
    ): Result<SearchResultsBundle> = runCatalogCatching {
        coroutineScope {
            val audiusDef = async {
                runCatching {
                    withHostFailover { api, host ->
                        coroutineScope {
                            val tracksDef = async {
                                prioritizeFullLength(
                                    api.searchTracks(query = query, limit = 30).data.orEmpty()
                                        .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                                        .map { it.toTrack(host) }
                                )
                            }
                            val artistsDef = async {
                                runCatching {
                                    api.searchUsers(query = query, limit = 15).data.orEmpty()
                                        .filter { !it.id.isNullOrBlank() }
                                        .map { it.toArtist() }
                                }.getOrElse { emptyList() }
                            }
                            val playlistsDef = async {
                                runCatching {
                                    api.searchPlaylists(query = query, limit = 15).data.orEmpty()
                                        .filter { !it.id.isNullOrBlank() }
                                        .map { it.toAlbumOrPlaylist() }
                                }.getOrElse { emptyList() }
                            }
                            SearchResultsBundle(
                                tracks = tracksDef.await(),
                                artists = artistsDef.await(),
                                playlistsAndAlbums = playlistsDef.await()
                            )
                        }
                    }
                }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            }

            val archiveDef = async {
                runCatching {
                    val clean = query.replace("\"", "").trim()
                    val docs = archiveManager.api.searchAudioCollections(
                        query = "($clean) AND mediatype:audio AND (collection:netlabels OR collection:audio_music OR collection:etree OR collection:opensource_audio) AND format:MP3",
                        rows = 12
                    ).response?.docs.orEmpty().filter { it.identifier.isNotBlank() }
                    val tracks = fetchArchiveTracksFromDocs(
                        docs = docs,
                        maxAlbumsToInspect = 4,
                        maxTracksPerAlbum = 5
                    )
                    docs.map { it.toAlbumOrPlaylist() } to tracks
                }.onFailure { if (it is CancellationException) throw it }
                    .getOrElse { emptyList<AlbumOrPlaylist>() to emptyList<Track>() }
            }

            val youtubeDef = async {
                runCatching {
                    val directVideoId = extractYouTubeVideoId(query)
                    if (directVideoId != null) {
                        listOf(youTubeManager.resolveVideoTrack(directVideoId))
                    } else if (extractSpotifyResource(query) != null) {
                        emptyList()
                    } else {
                        youTubeManager.searchMusic(query)
                    }
                }.onFailure {
                    if (it is CancellationException) throw it
                    Log.w(TAG, "YouTube search failed", it)
                }.getOrElse { emptyList() }
            }

            val spotifyDef = async {
                runCatching {
                    val resource = extractSpotifyResource(query)
                    if (resource != null) {
                        SearchResultsBundle(tracks = listOf(spotifyManager.resolveViaOEmbed(resource)))
                    } else if (!spotifyAccessToken.isNullOrBlank()) {
                        spotifyManager.searchFullCatalog(spotifyAccessToken, query)
                    } else {
                        SearchResultsBundle()
                    }
                }.onFailure {
                    if (it is CancellationException) throw it
                    Log.w(TAG, "Spotify lookup/search failed", it)
                }.getOrElse { SearchResultsBundle() }
            }

            val deezerArtistsDef = async {
                runCatching {
                    deezerManager.api.searchArtists(query = query.trim(), limit = 15).data.orEmpty()
                        .map { it.toArtist() }
                        .filter { it.name.isNotBlank() }
                }.onFailure { if (it is CancellationException) throw it }
                    .getOrElse { emptyList() }
            }

            val audiusBundle = audiusDef.await() ?: SearchResultsBundle()
            val (archiveAlbums, archiveTracks) = archiveDef.await()
            val youtubeTracks = youtubeDef.await()
            val spotifyBundle = spotifyDef.await()
            val deezerArtists = deezerArtistsDef.await()
            val spotifyTracks = spotifyBundle.tracks

            val fullTracks = interleave(audiusBundle.tracks, archiveTracks, primaryBatch = 3) { it.id }
            val isDirectSpotifyLookup = extractSpotifyResource(query) != null
            val isDirectYouTubeLookup = extractYouTubeVideoId(query) != null
            // Radio stations are not songs; keep them out of normal song searches.
            // Direct links remain resolvable even if their metadata does not match the query text.
            val combinedTracks = when {
                isDirectSpotifyLookup -> (spotifyTracks + youtubeTracks + fullTracks).distinctBy { it.id }
                isDirectYouTubeLookup -> (youtubeTracks + spotifyTracks + fullTracks).distinctBy { it.id }
                else -> rankTracksForQuery(query, spotifyTracks + youtubeTracks + fullTracks)
            }

            val archiveArtists = archiveTracks
                .filter { it.artistId.isNotBlank() }
                .distinctBy { it.artistId }
                .map { Artist(id = it.artistId, name = it.artistName, profilePictureUrl = it.artworkUrl) }
            val combinedArtists = (
                spotifyBundle.artists + deezerArtists +
                    interleave(audiusBundle.artists, archiveArtists, primaryBatch = 3) { it.id }
                ).distinctBy { it.id }
                    .map { it to searchRelevance(query, it.name, it.handle) }
                    .filter { (_, score) -> score >= 7 }
                    .sortedByDescending { (_, score) -> score }
                    .map { (artist, _) -> artist }

            val combinedCollections = (
                spotifyBundle.playlistsAndAlbums +
                    interleave(audiusBundle.playlistsAndAlbums, archiveAlbums, primaryBatch = 2) { it.id }
                ).distinctBy { it.id }

            SearchResultsBundle(
                tracks = combinedTracks,
                artists = combinedArtists,
                playlistsAndAlbums = combinedCollections
            )
        }
    }

    suspend fun searchTracksOnly(query: String, limit: Int = 15): Result<List<Track>> = runCatalogCatching {
        coroutineScope {
            val audiusDef = async {
                runCatching {
                    withHostFailover { api, host ->
                        prioritizeFullLength(
                            api.searchTracks(query = query, limit = limit).data.orEmpty()
                                .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                                .map { it.toTrack(host) }
                        )
                    }
                }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList() }
            }
            val archiveDef = async {
                runCatching {
                    val clean = query.replace("\"", "").trim()
                    val docs = archiveManager.api.searchAudioCollections(
                        query = "($clean) AND mediatype:audio AND (collection:netlabels OR collection:audio_music) AND format:MP3",
                        rows = 4
                    ).response?.docs.orEmpty()
                    fetchArchiveTracksFromDocs(docs, maxAlbumsToInspect = 2, maxTracksPerAlbum = 4)
                }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList() }
            }

            interleave(audiusDef.await(), archiveDef.await(), primaryBatch = 3) { it.id }.take(limit)
        }
    }

    suspend fun fetchSearchSuggestions(query: String, limit: Int = 8): Result<SearchSuggestionsBundle> = runCatalogCatching {
        val clean = query.trim()
        if (clean.length < 2) return@runCatalogCatching SearchSuggestionsBundle()
        coroutineScope {
            val audiusDef = async {
                runCatching {
                    withHostFailover { api, host ->
                        coroutineScope {
                            val tracksDef = async {
                                prioritizeFullLength(
                                    api.searchTracks(query = clean, limit = limit).data.orEmpty()
                                        .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                                        .map { it.toTrack(host) }
                                )
                            }
                            val usersDef = async {
                                runCatching {
                                    api.searchUsers(query = clean, limit = 6).data.orEmpty()
                                        .filter { !it.id.isNullOrBlank() }
                                        .map { it.toArtist() }
                                }.getOrElse { emptyList() }
                            }
                            tracksDef.await() to usersDef.await()
                        }
                    }
                }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList<Track>() to emptyList<Artist>() }
            }

            val deezerArtistsDef = async {
                runCatching {
                    deezerManager.api.searchArtists(query = clean, limit = 6).data.orEmpty()
                        .map { it.toArtist() }
                }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList() }
            }

            val deezerQueryHintsDef = async {
                runCatching {
                    val tracks = deezerManager.api.searchTracks(query = clean, limit = 6).data.orEmpty()
                    tracks.flatMap { dto ->
                        listOfNotNull(
                            dto.artist?.name?.trim()?.takeIf { it.isNotBlank() },
                            dto.title?.trim()?.takeIf { it.isNotBlank() }
                        )
                    }.distinct()
                }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList() }
            }

            val ytSuggestDef = async {
                runCatching {
                    if (extractSpotifyResource(clean) != null || extractYouTubeVideoId(clean) != null) {
                        emptyList()
                    } else {
                        youTubeManager.searchYouTubeMusicSongs(query = clean, limit = 4)
                    }
                }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList() }
            }

            val (audiusTracks, audiusArtists) = audiusDef.await()
            val deezerArtists = deezerArtistsDef.await()
            val dzHints = deezerQueryHintsDef.await()
            val ytSuggestTracks = ytSuggestDef.await()

            val querySuggestions = buildList {
                ytSuggestTracks.forEach { add("${it.title} ${it.artistName}".trim()) }
                audiusArtists.forEach { add(it.name) }
                audiusTracks.forEach { add(it.title) }
                dzHints.forEach { add(it) }
            }
                .map { it.trim() }
                .filter { it.length >= 2 && !it.equals(clean, ignoreCase = true) }
                .distinctBy { it.lowercase() }
                .take(limit)

            SearchSuggestionsBundle(
                queries = querySuggestions,
                artists = (deezerArtists + audiusArtists)
                    .distinctBy { it.id }
                    .map { it to searchRelevance(clean, it.name, it.handle) }
                    .filter { (_, score) -> score >= 7 }
                    .sortedByDescending { (_, score) -> score }
                    .map { (artist, _) -> artist }
                    .take(6),
                tracks = (ytSuggestTracks + audiusTracks).distinctBy { it.id }.take(6)
            )
        }
    }

    suspend fun resolveSpotifyTrackInApp(track: Track): Track? {
        val cleanArtist = track.artistName
            .takeUnless { it.equals("Spotify", ignoreCase = true) }
            .orEmpty()
        val searchQuery = listOf(track.title.trim(), cleanArtist.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (searchQuery.isBlank()) return null

        // On prend plusieurs candidats YouTube et on ne garde que ceux dont l'intégration est autorisée,
        // sinon le lecteur intégré se bloque (codes 101/150) et rien ne joue.
        val candidates = runCatching { youTubeManager.searchMusic(searchQuery).take(6) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrDefault(emptyList())
        if (candidates.isEmpty()) return null

        val checked = coroutineScope {
            candidates.map { candidate ->
                async {
                    val vid = extractYouTubeVideoId(candidate.streamUrl) ?: candidate.id.removePrefix("yt_vid_")
                    val embeddable = runCatching { youTubeManager.checkPlayableInEmbed(vid) }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrNull()
                    candidate to embeddable
                }
            }.awaitAll()
        }
        val ytMatch = checked.firstOrNull { it.second == true }?.first
            ?: checked.firstOrNull { it.second == null }?.first
            ?: return null
        return ytMatch.copy(
            title = track.title.ifBlank { ytMatch.title },
            artistName = cleanArtist.ifBlank { ytMatch.artistName },
            albumTitle = track.albumTitle.ifBlank { ytMatch.albumTitle },
            artworkUrl = track.artworkUrl.ifBlank { ytMatch.artworkUrl }
        )
    }

    suspend fun findAlternativeYouTubeTracks(track: Track, excludedIds: Set<String>): List<Track> = coroutineScope {
        val cleanArtist = track.artistName
            .takeUnless { it.equals("YouTube", ignoreCase = true) || it.equals("YouTube Music", ignoreCase = true) }
            .orEmpty()
        val cleanTitle = track.title.replace(Regex("\\s*\\([^)]*\\)|\\s*\\[[^]]*\\]"), "").trim()
            .ifBlank { track.title.trim() }
        val searchQuery = listOf(cleanTitle, cleanArtist.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (searchQuery.isBlank()) return@coroutineScope emptyList()

        val key = youTubeManager.configuredApiKey()
        val apiDef = async {
            if (key != null) {
                runCatching {
                    youTubeManager.dataApi.searchMusicVideos(query = searchQuery, key = key)
                        .items.orEmpty()
                        .mapNotNull { it.toTrackOrNull() }
                }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
            } else emptyList()
        }
        val lyricsDef = async {
            runCatching {
                youTubeManager.searchYouTubeWebVideos(query = "$searchQuery lyrics", limit = 6)
            }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
        }
        val audioDef = async {
            runCatching {
                youTubeManager.searchYouTubeWebVideos(query = "$searchQuery audio", limit = 6)
            }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
        }
        val coverDef = async {
            runCatching {
                youTubeManager.searchYouTubeWebVideos(query = "$searchQuery live cover remix", limit = 4)
            }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
        }

        val combined = LinkedHashMap<String, Track>()
        (apiDef.await() + lyricsDef.await() + audioDef.await() + coverDef.await())
            .asSequence()
            .filter { !excludedIds.contains(it.id) }
            .forEach { combined.putIfAbsent(it.id, it) }

        val topPool = combined.values.take(6).toList()
        if (topPool.isEmpty()) return@coroutineScope emptyList()

        val checked = topPool.map { candidate ->
            async {
                val vid = extractYouTubeVideoId(candidate.streamUrl) ?: candidate.id.removePrefix("yt_vid_")
                val embeddable = runCatching { youTubeManager.checkPlayableInEmbed(vid) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrNull()
                candidate to embeddable
            }
        }.awaitAll()

        checked
            .filter { (_, embeddable) -> embeddable != false }
            .sortedByDescending { (_, embeddable) -> if (embeddable == true) 1 else 0 }
            .map { (candidate, _) ->
                candidate.copy(
                    title = track.title.ifBlank { candidate.title },
                    artistName = track.artistName.ifBlank { candidate.artistName },
                    artworkUrl = track.artworkUrl.ifBlank { candidate.artworkUrl }
                )
            }
    }

    suspend fun resolveLegalAudioFallbackTrack(track: Track): Track? = coroutineScope {
        val cleanArtist = track.artistName
            .takeUnless {
                it.equals("YouTube", ignoreCase = true) ||
                    it.equals("YouTube Music", ignoreCase = true) ||
                    it.equals("Spotify", ignoreCase = true)
            }
            .orEmpty()
        val cleanTitle = track.title.replace(Regex("\\s*\\([^)]*\\)|\\s*\\[[^]]*\\]"), "").trim()
            .ifBlank { track.title.trim() }
        val searchQuery = listOf(cleanTitle, cleanArtist.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (searchQuery.isBlank()) return@coroutineScope null

        val deezerDef = async {
            runCatching {
                deezerManager.api.searchTracks(query = searchQuery, limit = 6)
                    .data.orEmpty().mapNotNull { it.toTrack() }
            }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
        }
        val audiusDef = async {
            runCatching {
                withHostFailover { api, host ->
                    api.searchTracks(query = searchQuery, limit = 6).data.orEmpty().map { it.toTrack(host) }
                }
            }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
        }

        val deezerTracks = deezerDef.await().filter { it.streamUrl.isNotBlank() }
        val audiusTracks = audiusDef.await().filter { it.streamUrl.isNotBlank() }

        val needle = cleanTitle.lowercase()
        val exactAudius = audiusTracks.firstOrNull { cand ->
            val candTitle = cand.title.lowercase()
            candTitle.contains(needle) && (cleanArtist.isBlank() ||
                cand.artistName.contains(cleanArtist, ignoreCase = true) ||
                candTitle.contains(cleanArtist, ignoreCase = true))
        }
        val best = exactAudius ?: deezerTracks.firstOrNull() ?: audiusTracks.firstOrNull() ?: return@coroutineScope null
        best.copy(
            artworkUrl = track.artworkUrl.ifBlank { best.artworkUrl }
        )
    }

    suspend fun getArtistDetail(
        artistId: String,
        spotifyAccessToken: String? = null
    ): Result<Triple<Artist, List<Track>, List<AlbumOrPlaylist>>> =
        runCatalogCatching {
            when {
                artistId.startsWith("sp_art_") -> {
                    val token = spotifyAccessToken?.takeIf { it.isNotBlank() }
                        ?: throw IllegalStateException("Connectez votre compte Spotify dans les paramètres.")
                    spotifyManager.getArtistDetail(token, artistId.removePrefix("sp_art_"))
                }
                artistId.startsWith("dz_art_") -> {
                    val rawId = artistId.removePrefix("dz_art_").toLongOrNull()
                        ?: throw IllegalStateException("Identifiant artiste invalide")
                    coroutineScope {
                        val artistDef = async { deezerManager.api.getArtist(rawId) }
                        val topTracksDef = async {
                            runCatching {
                                deezerManager.api.getArtistTopTracks(rawId, limit = 30).data.orEmpty()
                                    .mapNotNull { it.toTrack() }
                            }.getOrElse { emptyList() }
                        }
                        val albumsDef = async {
                            runCatching {
                                deezerManager.api.getArtistAlbums(rawId, limit = 25).data.orEmpty()
                                    .filter { it.id > 0L }
                                    .map { it.toAlbumOrPlaylist() }
                            }.getOrElse { emptyList() }
                        }
                        Triple(artistDef.await().toArtist(), topTracksDef.await(), albumsDef.await())
                    }
                }
                artistId.startsWith("ia_art_") -> {
                    val creatorName = decodeIaArtistName(artistId).ifBlank { "Artiste" }
                    val clean = creatorName.replace("\"", "")
                    val docs = archiveManager.api.searchAudioCollections(
                        query = "(creator:\"$clean\" OR \"$clean\") AND mediatype:audio AND format:MP3",
                        rows = 10
                    ).response?.docs.orEmpty().filter { it.identifier.isNotBlank() }
                    val collections = docs.map { it.toAlbumOrPlaylist() }
                    val tracks = fetchArchiveTracksFromDocs(docs, maxAlbumsToInspect = 4, maxTracksPerAlbum = 6)
                    val artist = Artist(
                        id = artistId,
                        name = creatorName,
                        trackCount = tracks.size,
                        profilePictureUrl = collections.firstOrNull()?.artworkUrl.orEmpty(),
                        coverPhotoUrl = collections.firstOrNull()?.artworkUrl.orEmpty()
                    )
                    Triple(artist, tracks, collections)
                }
                else -> {
                    withHostFailover { api, host ->
                        coroutineScope {
                            val userDef = async { api.getUser(artistId).data }
                            val tracksDef = async {
                                runCatching {
                                    api.getUserTracks(artistId, limit = 30).data.orEmpty()
                                        .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                                        .map { it.toTrack(host) }
                                }.getOrElse { emptyList() }
                            }
                            val albumsDef = async {
                                runCatching {
                                    api.getUserAlbums(artistId, limit = 20).data.orEmpty()
                                        .filter { !it.id.isNullOrBlank() }
                                        .map { it.toAlbumOrPlaylist() }
                                }.getOrElse { emptyList() }
                            }
                            val playlistsDef = async {
                                runCatching {
                                    api.getUserPlaylists(artistId, limit = 15).data.orEmpty()
                                        .filter { !it.id.isNullOrBlank() }
                                        .map { it.toAlbumOrPlaylist() }
                                }.getOrElse { emptyList() }
                            }

                            val userDto = userDef.await()
                                ?: throw IllegalStateException("Artiste introuvable")
                            val tracks = tracksDef.await()
                            val collections = (albumsDef.await() + playlistsDef.await()).distinctBy { it.id }
                            Triple(userDto.toArtist(), tracks, collections)
                        }
                    }
                }
            }
        }

    suspend fun getAlbumOrPlaylistDetail(
        id: String,
        spotifyAccessToken: String? = null
    ): Result<AlbumOrPlaylist> = runCatalogCatching {
        when {
            id.startsWith("sp_alb_") -> {
                val token = spotifyAccessToken?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Connectez votre compte Spotify dans les paramètres.")
                spotifyManager.getAlbumDetail(token, id.removePrefix("sp_alb_"))
            }
            id.startsWith("sp_pl_") ->
                throw IllegalStateException("Le contenu des playlists Spotify n'est pas accessible via l'API : cherchez les titres directement.")
            id.startsWith("ia_alb_") -> {
                val ident = id.removePrefix("ia_alb_")
                archiveManager.api.getItemMetadata(ident).toAlbumOrPlaylist(ident)
            }
            id.startsWith("dz_alb_") -> {
                val rawId = id.removePrefix("dz_alb_").toLongOrNull()
                    ?: throw IllegalStateException("Identifiant album invalide")
                deezerManager.api.getAlbum(rawId).toAlbumOrPlaylist()
            }
            id.startsWith("dz_pl_") -> {
                val rawId = id.removePrefix("dz_pl_").toLongOrNull()
                    ?: throw IllegalStateException("Identifiant playlist invalide")
                deezerManager.api.getPlaylist(rawId).toAlbumOrPlaylist()
            }
            else -> {
                withHostFailover { api, host ->
                    val meta = runCatching {
                        api.getPlaylist(id).data?.firstOrNull()?.toAlbumOrPlaylist()
                    }.getOrNull() ?: AlbumOrPlaylist(id = id, title = "Collection")
                    val tracks = api.getPlaylistTracks(id).data.orEmpty()
                        .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                        .map { it.toTrack(host) }
                    meta.copy(
                        trackCount = tracks.size,
                        tracks = tracks,
                        artworkUrl = meta.artworkUrl.ifBlank { tracks.firstOrNull()?.artworkUrl.orEmpty() }
                    )
                }
            }
        }
    }

    suspend fun resolveFreshStreamTrack(track: Track): Track {
        if (!track.id.startsWith("dz_trk_") || track.isLocalVault) return track
        val nowSec = System.currentTimeMillis() / 1000L
        val expSec = DEEZER_EXP_REGEX.find(track.streamUrl)?.groupValues?.getOrNull(1)?.toLongOrNull()
        if (expSec != null && expSec > nowSec + 60L && track.streamUrl.isNotBlank()) {
            return track
        }
        val rawId = track.id.removePrefix("dz_trk_").toLongOrNull() ?: return track
        val freshDto = runCatching { deezerManager.api.getTrack(rawId) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull() ?: return track
        val freshPreview = freshDto.preview?.takeIf { it.isNotBlank() } ?: return track
        return track.copy(
            streamUrl = freshPreview,
            artworkUrl = track.artworkUrl.ifBlank { freshDto.album?.bestCoverUrl().orEmpty() },
            isPreviewOnly = true,
            provider = "Deezer"
        )
    }

    private suspend fun cacheSection(sectionKey: String, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        dao.clearCachedSection(sectionKey)
        dao.insertCachedTracks(
            tracks.map { t ->
                CachedTrackEntity(
                    cacheKey = "${sectionKey}_${t.id}",
                    trackId = t.id,
                    sectionKey = sectionKey,
                    title = t.title,
                    artistName = t.artistName,
                    artistId = t.artistId,
                    artworkUrl = t.artworkUrl,
                    streamUrl = t.streamUrl,
                    downloadUrl = t.downloadUrl,
                    genre = t.genre,
                    durationSec = t.durationSec,
                    playCount = t.playCount,
                    isDownloadable = t.isDownloadable
                )
            }
        )
    }

    private suspend fun <T> runCatalogCatching(block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
