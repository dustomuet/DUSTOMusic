package com.example.data.remote

import android.util.Log
import com.example.data.local.CachedTrackEntity
import com.example.data.local.DustoDao
import com.example.model.AlbumOrPlaylist
import com.example.model.Artist
import com.example.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient

private const val TAG = "MusicCatalogRepo"

data class SearchResultsBundle(
    val tracks: List<Track> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlistsAndAlbums: List<AlbumOrPlaylist> = emptyList()
)

data class HomeCatalogBundle(
    val trending: List<Track> = emptyList(),
    val newReleases: List<Track> = emptyList(),
    val downloadableTracks: List<Track> = emptyList(),
    val popularArtists: List<Artist> = emptyList(),
    val trendingPlaylists: List<AlbumOrPlaylist> = emptyList()
)

class MusicCatalogRepository(
    private val audiusManager: AudiusServiceManager,
    private val dao: DustoDao
) {
    val httpClient: OkHttpClient get() = audiusManager.okHttpClient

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

    suspend fun loadHomeCatalog(): Result<HomeCatalogBundle> {
        return try {
            val bundle = withHostFailover { api, host ->
                coroutineScope {
                    val trendingDeferred = async {
                        api.getTrendingTracks(limit = 25).data.orEmpty()
                    }
                    val undergroundDeferred = async {
                        runCatching { api.getUndergroundTrending(limit = 20).data.orEmpty() }
                            .getOrElse { emptyList() }
                    }
                    val playlistsDeferred = async {
                        runCatching { api.getTrendingPlaylists(limit = 16).data.orEmpty() }
                            .getOrElse { emptyList() }
                    }

                    val trendingDtos = trendingDeferred.await()
                    val undergroundDtos = undergroundDeferred.await()
                    val playlistsDtos = playlistsDeferred.await()

                    val trending = trendingDtos
                        .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                        .map { it.toTrack(host) }
                    val newReleases = undergroundDtos
                        .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                        .map { it.toTrack(host) }
                    val downloadable = (trending + newReleases)
                        .filter { it.isDownloadable }
                        .distinctBy { it.id }

                    val artists = trendingDtos
                        .mapNotNull { it.user }
                        .filter { !it.id.isNullOrBlank() }
                        .distinctBy { it.id }
                        .take(15)
                        .map { it.toArtist() }

                    val playlists = playlistsDtos
                        .filter { !it.id.isNullOrBlank() }
                        .map { it.toAlbumOrPlaylist() }

                    if (trending.isEmpty() && newReleases.isEmpty()) {
                        throw IllegalStateException("Catalogue temporairement vide sur $host")
                    }

                    cacheSection("trending", trending)
                    cacheSection("new_releases", newReleases)

                    HomeCatalogBundle(
                        trending = trending,
                        newReleases = newReleases,
                        downloadableTracks = downloadable,
                        popularArtists = artists,
                        trendingPlaylists = playlists
                    )
                }
            }
            Result.success(bundle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "loadHomeCatalog failed, falling back to Room cache", e)
            val cachedTrending = dao.getCachedSection("trending").map { it.toTrack() }
            val cachedNew = dao.getCachedSection("new_releases").map { it.toTrack() }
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
        withHostFailover { api, host ->
            val trending = api.getTrendingTracks(genre = genre, limit = 25).data.orEmpty()
                .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                .map { it.toTrack(host) }
            if (trending.isNotEmpty()) trending
            else api.searchTracks(query = genre, limit = 25).data.orEmpty()
                .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                .map { it.toTrack(host) }
        }
    }

    suspend fun searchAll(query: String): Result<SearchResultsBundle> = runCatalogCatching {
        withHostFailover { api, host ->
            coroutineScope {
                val tracksDef = async {
                    api.searchTracks(query = query, limit = 30).data.orEmpty()
                        .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                        .map { it.toTrack(host) }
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
    }

    suspend fun searchTracksOnly(query: String, limit: Int = 15): Result<List<Track>> = runCatalogCatching {
        withHostFailover { api, host ->
            api.searchTracks(query = query, limit = limit).data.orEmpty()
                .filter { it.isStreamable != false && !it.id.isNullOrBlank() }
                .map { it.toTrack(host) }
        }
    }

    suspend fun getArtistDetail(artistId: String): Result<Triple<Artist, List<Track>, List<AlbumOrPlaylist>>> =
        runCatalogCatching {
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

    suspend fun getAlbumOrPlaylistDetail(id: String): Result<AlbumOrPlaylist> = runCatalogCatching {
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
