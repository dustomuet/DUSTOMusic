package com.example.data.remote

import com.example.model.AlbumOrPlaylist
import com.example.model.Artist
import com.example.model.Track
import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.ToJson
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class IaText(val value: String? = null)

class IaTextAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): IaText {
        val parsed = when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                null
            }
            JsonReader.Token.STRING -> reader.nextString()
            JsonReader.Token.BEGIN_ARRAY -> {
                val items = mutableListOf<String>()
                reader.beginArray()
                while (reader.hasNext()) {
                    when (reader.peek()) {
                        JsonReader.Token.STRING -> items.add(reader.nextString())
                        JsonReader.Token.NUMBER -> items.add(reader.nextString())
                        JsonReader.Token.NULL -> reader.nextNull<Unit>()
                        else -> reader.skipValue()
                    }
                }
                reader.endArray()
                items.firstOrNull { it.isNotBlank() }
            }
            JsonReader.Token.NUMBER -> reader.nextString()
            JsonReader.Token.BOOLEAN -> reader.nextBoolean().toString()
            else -> {
                reader.skipValue()
                null
            }
        }
        return IaText(parsed)
    }

    @ToJson
    fun toJson(writer: JsonWriter, value: IaText?) {
        val text = value?.value
        if (text == null) writer.nullValue() else writer.value(text)
    }
}

@JsonClass(generateAdapter = true)
data class IaDocDto(
    val identifier: String = "",
    val title: IaText? = null,
    val creator: IaText? = null,
    val description: IaText? = null,
    val downloads: Long? = 0L
) {
    fun artworkUrl(): String =
        if (identifier.isNotBlank()) "https://archive.org/services/img/$identifier" else ""

    fun toAlbumOrPlaylist(): AlbumOrPlaylist {
        val cleanTitle = title?.value?.takeIf { it.isNotBlank() } ?: identifier
        val cleanCreator = creator?.value?.takeIf { it.isNotBlank() } ?: "Archive.org"
        return AlbumOrPlaylist(
            id = "ia_alb_$identifier",
            title = cleanTitle,
            description = description?.value.orEmpty(),
            creatorName = cleanCreator,
            creatorId = if (cleanCreator != "Archive.org") "ia_art_${encodeIaQueryParam(cleanCreator)}" else "",
            isAlbum = true,
            artworkUrl = artworkUrl(),
            totalPlayCount = downloads ?: 0L,
            trackCount = 0,
            isCustomUserPlaylist = false
        )
    }
}

@JsonClass(generateAdapter = true)
data class IaSearchInnerResponse(
    val docs: List<IaDocDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class IaSearchResponse(
    val response: IaSearchInnerResponse? = null
)

@JsonClass(generateAdapter = true)
data class IaItemMetadata(
    val identifier: IaText? = null,
    val title: IaText? = null,
    val creator: IaText? = null,
    val description: IaText? = null,
    val date: IaText? = null,
    val genre: IaText? = null
)

@JsonClass(generateAdapter = true)
data class IaFileDto(
    val name: String = "",
    val source: String? = null,
    val format: String? = null,
    val title: IaText? = null,
    val artist: IaText? = null,
    val creator: IaText? = null,
    val album: IaText? = null,
    val length: IaText? = null,
    val genre: IaText? = null,
    val track: String? = null
)

@JsonClass(generateAdapter = true)
data class IaMetadataResponse(
    val metadata: IaItemMetadata? = null,
    val files: List<IaFileDto>? = emptyList()
) {
    fun toTracks(fallbackIdentifier: String, genreHint: String = ""): List<Track> {
        val ident = metadata?.identifier?.value?.takeIf { it.isNotBlank() } ?: fallbackIdentifier
        if (ident.isBlank()) return emptyList()

        val albumTitle = metadata?.title?.value?.takeIf { it.isNotBlank() } ?: ident
        val albumCreator = metadata?.creator?.value?.takeIf { it.isNotBlank() } ?: "Artiste indépendant"
        val artwork = "https://archive.org/services/img/$ident"

        val mp3Files = files.orEmpty()
            .filter { f ->
                val lower = f.name.lowercase()
                lower.endsWith(".mp3") && !lower.contains("_64kb.mp3")
            }
            .sortedByDescending { it.source == "original" }
            .distinctBy { f ->
                f.name.substringBeforeLast('.').lowercase()
            }

        val mapped = mp3Files.mapNotNull { f ->
            val durSec = parseIaDurationSeconds(f.length?.value)
            if (durSec in 1..30) return@mapNotNull null

            val encodedPath = f.name.split('/').joinToString("/") { seg ->
                URLEncoder.encode(seg, StandardCharsets.UTF_8.name()).replace("+", "%20")
            }
            val url = "https://archive.org/download/$ident/$encodedPath"
            val trackTitle = f.title?.value?.takeIf { it.isNotBlank() }
                ?: f.name.substringAfterLast('/').substringBeforeLast('.')
                    .replace('_', ' ')
                    .trim()
            val artist = f.artist?.value?.takeIf { it.isNotBlank() }
                ?: f.creator?.value?.takeIf { it.isNotBlank() }
                ?: albumCreator
            val resolvedGenre = f.genre?.value?.takeIf { it.isNotBlank() }
                ?: metadata?.genre?.value?.takeIf { it.isNotBlank() }
                ?: genreHint

            Track(
                id = "ia_trk_${ident}::${f.name}",
                title = trackTitle,
                artistName = artist,
                artistId = "ia_art_${encodeIaQueryParam(artist)}",
                albumTitle = f.album?.value?.takeIf { it.isNotBlank() } ?: albumTitle,
                albumId = "ia_alb_$ident",
                artworkUrl = artwork,
                streamUrl = url,
                downloadUrl = url,
                genre = resolvedGenre,
                durationSec = durSec,
                playCount = 0L,
                releaseDate = metadata?.date?.value.orEmpty(),
                isDownloadable = true,
                isPreviewOnly = false,
                provider = "Archive.org"
            )
        }
        return mapped
    }

    fun toAlbumOrPlaylist(fallbackIdentifier: String): AlbumOrPlaylist {
        val ident = metadata?.identifier?.value?.takeIf { it.isNotBlank() } ?: fallbackIdentifier
        val tracks = toTracks(ident)
        val cleanCreator = metadata?.creator?.value?.takeIf { it.isNotBlank() } ?: "Archive.org"
        return AlbumOrPlaylist(
            id = "ia_alb_$ident",
            title = metadata?.title?.value?.takeIf { it.isNotBlank() } ?: ident,
            description = metadata?.description?.value.orEmpty().replace(Regex("<[^>]*>"), " ").trim(),
            creatorName = cleanCreator,
            creatorId = if (cleanCreator != "Archive.org") "ia_art_${encodeIaQueryParam(cleanCreator)}" else "",
            isAlbum = true,
            artworkUrl = "https://archive.org/services/img/$ident",
            trackCount = tracks.size,
            isCustomUserPlaylist = false,
            tracks = tracks
        )
    }

    fun toArtistFromFallback(creatorName: String): Artist = Artist(
        id = "ia_art_${encodeIaQueryParam(creatorName)}",
        name = creatorName,
        isVerified = false,
        profilePictureUrl = metadata?.identifier?.value?.let { "https://archive.org/services/img/$it" }.orEmpty()
    )
}

interface InternetArchiveApi {
    @GET("advancedsearch.php")
    suspend fun searchAudioCollections(
        @Query("q") query: String,
        @Query("fl[]") fields: List<String> = listOf("identifier", "title", "creator", "description", "downloads"),
        @Query("sort[]") sort: String = "downloads desc",
        @Query("rows") rows: Int = 10,
        @Query("page") page: Int = 1,
        @Query("output") output: String = "json"
    ): IaSearchResponse

    @GET("metadata/{identifier}")
    suspend fun getItemMetadata(
        @Path("identifier") identifier: String
    ): IaMetadataResponse
}

class InternetArchiveServiceManager(audiusManager: AudiusServiceManager) {
    val moshi: Moshi = audiusManager.moshi.newBuilder()
        .add(IaTextAdapter())
        .build()

    val api: InternetArchiveApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://archive.org/")
            .client(audiusManager.okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(InternetArchiveApi::class.java)
    }
}

fun parseIaDurationSeconds(raw: String?): Int {
    if (raw.isNullOrBlank()) return 0
    val trimmed = raw.trim()
    trimmed.toDoubleOrNull()?.let { return it.toInt().coerceAtLeast(0) }
    val parts = trimmed.split(':')
    return when (parts.size) {
        2 -> {
            val m = parts[0].toIntOrNull() ?: 0
            val s = parts[1].toDoubleOrNull()?.toInt() ?: 0
            (m * 60 + s).coerceAtLeast(0)
        }
        3 -> {
            val h = parts[0].toIntOrNull() ?: 0
            val m = parts[1].toIntOrNull() ?: 0
            val s = parts[2].toDoubleOrNull()?.toInt() ?: 0
            (h * 3600 + m * 60 + s).coerceAtLeast(0)
        }
        else -> 0
    }
}

private fun encodeIaQueryParam(value: String): String =
    URLEncoder.encode(value.trim(), StandardCharsets.UTF_8.name()).replace("+", "%20")

fun decodeIaArtistName(artistId: String): String =
    runCatching {
        java.net.URLDecoder.decode(
            artistId.removePrefix("ia_art_").replace("%20", "+"),
            StandardCharsets.UTF_8.name()
        )
    }.getOrElse { artistId.removePrefix("ia_art_") }
