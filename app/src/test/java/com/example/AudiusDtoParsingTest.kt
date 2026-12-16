package com.example

import com.example.data.remote.AudiusPlaylistListResponse
import com.example.data.remote.AudiusServiceManager
import com.example.data.remote.AudiusTrackListResponse
import com.example.data.remote.DeezerAlbumDetailDto
import com.example.data.remote.DeezerChartResponse
import com.example.data.remote.DeezerPlaylistDetailDto
import com.example.data.remote.IaMetadataResponse
import com.example.data.remote.IaSearchResponse
import com.example.data.remote.InternetArchiveServiceManager
import com.example.data.remote.RadioStationDto
import com.example.data.remote.SpotifyOEmbedDto
import com.example.data.remote.SpotifyPkceHelper
import com.example.data.remote.SpotifySearchResponseDto
import com.example.data.remote.YouTubeSearchIdDto
import com.example.data.remote.YouTubeSearchItemDto
import com.example.data.remote.YouTubeSnippetDto
import com.example.data.remote.extractSpotifyResource
import com.example.data.remote.extractYouTubeVideoId
import com.example.data.remote.parseColonDurationSeconds
import com.example.data.remote.parseIaDurationSeconds
import com.example.data.remote.parseSpotifyArtistFromDescription
import com.example.data.remote.parseYouTubeMusicSearchJson
import com.example.data.remote.parseYouTubePlayableInEmbed
import com.example.data.remote.parseYouTubeWebSearchHtml
import com.example.data.remote.toTrackOrNull
import com.example.model.Track
import com.example.player.YouTubeMusicLauncher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiusDtoParsingTest {

    @Test
    fun `parses audius trending tracks with mirrors arrays and null fields`() {
        val sampleJson = """
            {
              "data": [
                {
                  "id": "ZRRBr6",
                  "title": "Midnight Pulse",
                  "genre": "Electronic",
                  "mood": null,
                  "duration": 185,
                  "play_count": 3327,
                  "release_date": "2026-12-04T18:17:22Z",
                  "is_streamable": true,
                  "is_downloadable": false,
                  "downloadable": null,
                  "access": {"stream": true, "download": true},
                  "artwork": {
                    "150x150": "https://cdn.example/150.jpg",
                    "480x480": "https://cdn.example/480.jpg",
                    "1000x1000": "https://cdn.example/1000.jpg",
                    "mirrors": ["https://mirror1.example", "https://mirror2.example"]
                  },
                  "user": {
                    "id": "2zWwGoZ",
                    "name": "Ronnie Stelly",
                    "handle": "ronniestelly",
                    "is_verified": true,
                    "bio": null,
                    "follower_count": 121,
                    "track_count": 8,
                    "profile_picture": {
                      "480x480": "https://cdn.example/avatar480.jpg",
                      "mirrors": ["https://mirror1.example"]
                    },
                    "cover_photo": {
                      "640x": "https://cdn.example/cover640.jpg",
                      "2000x": "https://cdn.example/cover2000.jpg",
                      "mirrors": ["https://mirror1.example"]
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val moshi = AudiusServiceManager().moshi
        val adapter = moshi.adapter(AudiusTrackListResponse::class.java)
        val parsed = adapter.fromJson(sampleJson)

        assertNotNull(parsed)
        val dto = parsed!!.data!!.first()
        val track = dto.toTrack("https://api.audius.co")

        assertEquals("ZRRBr6", track.id)
        assertEquals("Midnight Pulse", track.title)
        assertEquals("Ronnie Stelly", track.artistName)
        assertEquals("https://cdn.example/480.jpg", track.artworkUrl)
        assertEquals("https://api.audius.co/v1/tracks/ZRRBr6/stream?app_name=DUSTO_MUSIC", track.streamUrl)
        assertTrue(track.isDownloadable)
        assertFalse(track.isPreviewOnly)

        val artist = dto.user!!.toArtist()
        assertEquals("https://cdn.example/avatar480.jpg", artist.profilePictureUrl)
        assertEquals("https://cdn.example/cover2000.jpg", artist.coverPhotoUrl)
    }

    @Test
    fun `parses audius playlists with mirrors and null description`() {
        val sampleJson = """
            {
              "data": [
                {
                  "id": "oEEWwjJ",
                  "playlist_name": "NWO HITS",
                  "description": null,
                  "is_album": false,
                  "total_play_count": 5815,
                  "artwork": {
                    "480x480": "https://cdn.example/pl480.jpg",
                    "mirrors": ["https://mirror.example"]
                  },
                  "user": {
                    "id": "zZR8pvZ",
                    "name": "Selector",
                    "handle": "selector",
                    "is_verified": null
                  },
                  "playlist_contents": [
                    {"track_id": "t1"},
                    {"track_id": "t2"}
                  ]
                }
              ]
            }
        """.trimIndent()

        val moshi = AudiusServiceManager().moshi
        val adapter = moshi.adapter(AudiusPlaylistListResponse::class.java)
        val parsed = adapter.fromJson(sampleJson)

        assertNotNull(parsed)
        val col = parsed!!.data!!.first().toAlbumOrPlaylist()
        assertEquals("oEEWwjJ", col.id)
        assertEquals("NWO HITS", col.title)
        assertEquals("https://cdn.example/pl480.jpg", col.artworkUrl)
        assertEquals(2, col.trackCount)
    }

    @Test
    fun `parses deezer global chart response into prefixed preview tracks artists and collections`() {
        val sampleJson = """
            {
              "tracks": {
                "data": [
                  {
                    "id": 3135556,
                    "title": "Harder, Better, Faster, Stronger",
                    "duration": 224,
                    "rank": 950000,
                    "preview": "https://cdnt-preview.dzcdn.net/api/1/sample.mp3?hdnea=exp=1890000000~acl=*",
                    "artist": {
                      "id": 27,
                      "name": "Daft Punk",
                      "picture_big": "https://api.deezer.com/artist/27/image?size=big"
                    },
                    "album": {
                      "id": 302127,
                      "title": "Discovery",
                      "cover_big": "https://api.deezer.com/album/302127/image?size=big"
                    }
                  }
                ]
              },
              "artists": {
                "data": [
                  {
                    "id": 27,
                    "name": "Daft Punk",
                    "picture_big": "https://api.deezer.com/artist/27/image?size=big",
                    "nb_fan": 4500000,
                    "nb_album": 32
                  }
                ]
              },
              "albums": {
                "data": [
                  {
                    "id": 302127,
                    "title": "Discovery",
                    "cover_big": "https://api.deezer.com/album/302127/image?size=big",
                    "nb_tracks": 14,
                    "artist": { "id": 27, "name": "Daft Punk" }
                  }
                ]
              },
              "playlists": {
                "data": [
                  {
                    "id": 1111142,
                    "title": "Top Global",
                    "nb_tracks": 50,
                    "picture_big": "https://cdn.example/top_global.jpg",
                    "user": { "id": 1, "name": "Deezer" }
                  }
                ]
              }
            }
        """.trimIndent()

        val moshi = AudiusServiceManager().moshi
        val parsed = moshi.adapter(DeezerChartResponse::class.java).fromJson(sampleJson)
        assertNotNull(parsed)

        val track = parsed!!.tracks!!.data!!.first().toTrack()
        assertNotNull(track)
        assertEquals("dz_trk_3135556", track!!.id)
        assertEquals("dz_art_27", track.artistId)
        assertEquals("dz_alb_302127", track.albumId)
        assertEquals("Deezer", track.provider)
        assertTrue(track.isPreviewOnly)
        assertFalse(track.isDownloadable)

        val artist = parsed.artists!!.data!!.first().toArtist()
        assertEquals("dz_art_27", artist.id)
        assertEquals("Daft Punk", artist.name)

        val album = parsed.albums!!.data!!.first().toAlbumOrPlaylist()
        assertEquals("dz_alb_302127", album.id)
        assertTrue(album.isAlbum)

        val playlist = parsed.playlists!!.data!!.first().toAlbumOrPlaylist()
        assertEquals("dz_pl_1111142", playlist.id)
        assertFalse(playlist.isAlbum)
    }

    @Test
    fun `parses deezer album and playlist detail tracks with fallback artwork`() {
        val albumJson = """
            {
              "id": 302127,
              "title": "Discovery",
              "cover_big": "https://cdn.example/discovery.jpg",
              "artist": { "id": 27, "name": "Daft Punk" },
              "tracks": {
                "data": [
                  {
                    "id": 3135553,
                    "title": "One More Time",
                    "duration": 320,
                    "preview": "https://cdnt-preview.dzcdn.net/api/1/one_more_time.mp3",
                    "artist": { "id": 27, "name": "Daft Punk" }
                  }
                ]
              }
            }
        """.trimIndent()
        val playlistJson = """
            {
              "id": 908222,
              "title": "Hits France",
              "picture_big": "https://cdn.example/hits_fr.jpg",
              "creator": { "id": 5, "name": "Editorial" },
              "tracks": {
                "data": [
                  {
                    "id": 9991,
                    "title": "La Vie",
                    "duration": 195,
                    "preview": "https://cdnt-preview.dzcdn.net/api/1/lavie.mp3",
                    "artist": { "id": 88, "name": "Artiste FR" }
                  }
                ]
              }
            }
        """.trimIndent()

        val moshi = AudiusServiceManager().moshi
        val album = moshi.adapter(DeezerAlbumDetailDto::class.java).fromJson(albumJson)!!.toAlbumOrPlaylist()
        assertEquals("dz_alb_302127", album.id)
        assertEquals(1, album.tracks.size)
        assertEquals("https://cdn.example/discovery.jpg", album.tracks.first().artworkUrl)
        assertEquals("Discovery", album.tracks.first().albumTitle)

        val playlist = moshi.adapter(DeezerPlaylistDetailDto::class.java).fromJson(playlistJson)!!.toAlbumOrPlaylist()
        assertEquals("dz_pl_908222", playlist.id)
        assertEquals(1, playlist.tracks.size)
        assertEquals("https://cdn.example/hits_fr.jpg", playlist.tracks.first().artworkUrl)
    }

    @Test
    fun `parses internet archive search and metadata into full length downloadable tracks`() {
        val searchJson = """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "DWK123",
                    "title": "Curses From Past Times (LP)",
                    "creator": ["ProleteR", "Guest"],
                    "downloads": 995469
                  }
                ]
              }
            }
        """.trimIndent()

        val metadataJson = """
            {
              "metadata": {
                "identifier": "DWK123",
                "title": "Curses From Past Times (LP)",
                "creator": "ProleteR",
                "genre": ["Electro Swing", "Hip-Hop"]
              },
              "files": [
                {
                  "name": "ProleteR_-_01_-_April_Showers.mp3",
                  "source": "original",
                  "title": "April Showers",
                  "artist": "ProleteR",
                  "length": "04:29"
                },
                {
                  "name": "ProleteR_-_01_-_April_Showers_64kb.mp3",
                  "source": "derivative",
                  "length": "269.1"
                },
                {
                  "name": "intro_short.mp3",
                  "source": "original",
                  "length": "12"
                }
              ]
            }
        """.trimIndent()

        val manager = InternetArchiveServiceManager(AudiusServiceManager())
        val searchParsed = manager.moshi.adapter(IaSearchResponse::class.java).fromJson(searchJson)
        assertNotNull(searchParsed)
        val albumDoc = searchParsed!!.response!!.docs!!.first().toAlbumOrPlaylist()
        assertEquals("ia_alb_DWK123", albumDoc.id)
        assertEquals("ProleteR", albumDoc.creatorName)
        assertEquals("https://archive.org/services/img/DWK123", albumDoc.artworkUrl)

        val metaParsed = manager.moshi.adapter(IaMetadataResponse::class.java).fromJson(metadataJson)!!
        val album = metaParsed.toAlbumOrPlaylist("DWK123")
        assertEquals(1, album.tracks.size)
        val track = album.tracks.first()
        assertEquals("ia_trk_DWK123::ProleteR_-_01_-_April_Showers.mp3", track.id)
        assertEquals("April Showers", track.title)
        assertEquals(269, track.durationSec)
        assertEquals("Archive.org", track.provider)
        assertFalse(track.isPreviewOnly)
        assertTrue(track.isDownloadable)
        assertEquals(240, parseIaDurationSeconds("240.9"))
    }

    @Test
    fun `maps valid https radio browser stations and filters broken or http stations`() {
        val valid = RadioStationDto(
            stationuuid = "abc-123",
            name = "NRJ Hits",
            urlResolved = "https://scdn.nrjaudio.fm/fr/30001/mp3_128.mp3",
            favicon = "https://example.com/nrj.png",
            tags = "pop,hits,french",
            countrycode = "FR",
            codec = "MP3",
            bitrate = 128,
            lastcheckok = 1
        ).toTrackOrNull()
        assertNotNull(valid)
        assertEquals("rb_stn_abc-123", valid!!.id)
        assertEquals("NRJ Hits", valid.title)
        assertEquals("Radio 24/7", valid.provider)
        assertFalse(valid.isPreviewOnly)
        assertEquals("Radio 24/7 • FR • 128 kbps", valid.artistName)

        val httpOnly = RadioStationDto(
            stationuuid = "http-1",
            name = "Insecure Radio",
            urlResolved = "http://stream.example.com/live.mp3",
            codec = "MP3",
            lastcheckok = 1
        ).toTrackOrNull()
        assertNull(httpOnly)

        val broken = RadioStationDto(
            stationuuid = "broken-1",
            name = "Offline Radio",
            urlResolved = "https://stream.example.com/live.mp3",
            codec = "MP3",
            lastcheckok = 0
        ).toTrackOrNull()
        assertNull(broken)
    }

    @Test
    fun `extracts youtube video ids across watch shorts music and youtu be formats and maps dto`() {
        assertEquals("dQw4w9WgXcQ", extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractYouTubeVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=abc"))
        assertEquals("dQw4w9WgXcQ", extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ?t=42"))
        assertEquals("dQw4w9WgXcQ", extractYouTubeVideoId("https://m.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractYouTubeVideoId("youtube://dQw4w9WgXcQ"))
        assertNull(extractYouTubeVideoId("Daft Punk Discovery"))

        val track = YouTubeSearchItemDto(
            id = YouTubeSearchIdDto(videoId = "dQw4w9WgXcQ"),
            snippet = YouTubeSnippetDto(
                title = "Official &amp; Full Track",
                channelTitle = "Artist VEVO"
            )
        ).toTrackOrNull()
        assertNotNull(track)
        assertEquals("yt_vid_dQw4w9WgXcQ", track!!.id)
        assertEquals("Official & Full Track", track.title)
        assertEquals("YouTube", track.provider)
        assertFalse(track.isPreviewOnly)
        assertFalse(track.isDownloadable)
    }

    @Test
    fun `extracts spotify resource urls uris and parses oembed and web api responses`() {
        val webTrack = extractSpotifyResource("https://open.spotify.com/intl-fr/track/4uLU6hMCjMI75M1A2tKUQC?si=xyz123")
        assertNotNull(webTrack)
        assertEquals("track", webTrack!!.type)
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", webTrack.id)
        assertEquals("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", webTrack.canonicalUrl)

        val uriAlbum = extractSpotifyResource("spotify:album:2noRn2Aes5aoNVsU6iWThc")
        assertNotNull(uriAlbum)
        assertEquals("album", uriAlbum!!.type)
        assertEquals("https://open.spotify.com/album/2noRn2Aes5aoNVsU6iWThc", uriAlbum.canonicalUrl)

        assertNull(extractSpotifyResource("Daft Punk Around the World"))
        assertEquals("Daft Punk", parseSpotifyArtistFromDescription("Daft Punk · Song · 2001", "Harder, Better"))

        val moshi = AudiusServiceManager().moshi
        val oembedJson = """
            {
              "title": "Instant Crush (feat. Julian Casablancas)",
              "thumbnail_url": "https://i.scdn.co/image/ab67616d0000b273cover",
              "provider_name": "Spotify",
              "type": "rich"
            }
        """.trimIndent()
        val oembed = moshi.adapter(SpotifyOEmbedDto::class.java).fromJson(oembedJson)
        assertNotNull(oembed)
        assertEquals("https://i.scdn.co/image/ab67616d0000b273cover", oembed!!.thumbnailUrl)

        val searchJson = """
            {
              "tracks": {
                "items": [
                  {
                    "id": "5W3cjX2J3tjhG8zb6u0qHn",
                    "name": "Midnight City",
                    "duration_ms": 243960,
                    "preview_url": "https://p.scdn.co/mp3-preview/sample",
                    "artists": [{"id": "a1", "name": "M83"}],
                    "album": {
                      "id": "alb1",
                      "name": "Hurry Up, We're Dreaming",
                      "release_date": "2011-10-18",
                      "images": [
                        {"url": "https://i.scdn.co/image/small", "width": 64, "height": 64},
                        {"url": "https://i.scdn.co/image/large", "width": 640, "height": 640}
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        val spSearch = moshi.adapter(SpotifySearchResponseDto::class.java).fromJson(searchJson)
        val mapped = spSearch!!.tracks!!.items!!.first()!!.toTrackOrNull()
        assertNotNull(mapped)
        assertEquals("sp_trk_5W3cjX2J3tjhG8zb6u0qHn", mapped!!.id)
        assertEquals("M83", mapped.artistName)
        assertEquals("https://i.scdn.co/image/large", mapped.artworkUrl)
        assertEquals("Spotify", mapped.provider)
        assertTrue(mapped.isPreviewOnly)
        assertFalse(mapped.isDownloadable)
    }

    @Test
    fun `parses full spotify search with artists albums playlists and null items`() {
        val moshi = AudiusServiceManager().moshi
        val json = """
            {
              "tracks": {"items": [null, {"id": "5W3cjX2J3tjhG8zb6u0qHn", "name": "Midnight City", "artists": [{"id": "a1", "name": "M83"}]}]},
              "artists": {"items": [null, {"id": "a1", "name": "M83", "followers": {"total": 42}, "images": [{"url": "https://i.scdn.co/a", "width": 640, "height": 640}]}]},
              "albums": {"items": [{"id": "alb1", "name": "Hurry Up, We're Dreaming", "release_date": "2011-10-18", "total_tracks": 22, "artists": [{"id": "a1", "name": "M83"}]}]},
              "playlists": {"items": [null, {"id": "pl1", "name": "Synthwave", "owner": {"display_name": "Spotify"}}]}
            }
        """.trimIndent()
        val res = moshi.adapter(SpotifySearchResponseDto::class.java).fromJson(json)!!
        assertEquals(1, res.tracks!!.items!!.mapNotNull { it?.toTrackOrNull() }.size)
        val artist = res.artists!!.items!!.mapNotNull { it?.toArtistOrNull() }.single()
        assertEquals("sp_art_a1", artist.id)
        assertEquals(42, artist.followerCount)
        val album = res.albums!!.items!!.mapNotNull { it?.toAlbumOrNull() }.single()
        assertEquals("sp_alb_alb1", album.id)
        assertEquals("sp_art_a1", album.creatorId)
        assertEquals("sp_pl_pl1", res.playlists!!.items!!.mapNotNull { it?.toPlaylistOrNull() }.single().id)
    }

    @Test
    fun `generates pkce verifier challenge and youtube music launch urls`() {
        val verifier = SpotifyPkceHelper.generateCodeVerifier()
        val challenge = SpotifyPkceHelper.generateCodeChallenge(verifier)
        assertTrue(verifier.length >= 43)
        assertFalse(challenge.contains("="))
        assertNotEquals(verifier, challenge)

        val searchUrl = YouTubeMusicLauncher.buildSearchUrl("Get Lucky", "Daft Punk")
        assertTrue(searchUrl.startsWith("https://music.youtube.com/search?q="))
        assertTrue(searchUrl.contains("Get+Lucky"))
        assertTrue(searchUrl.contains("Daft+Punk"))

        val ytTrack = Track(
            id = "yt_vid_dQw4w9WgXcQ",
            title = "Never Gonna Give You Up",
            artistName = "Rick Astley",
            artistId = "",
            streamUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            provider = "YouTube"
        )
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", YouTubeMusicLauncher.buildLaunchUrl(ytTrack))

        val spotifyTrack = Track(
            id = "sp_track_123",
            title = "Instant Crush",
            artistName = "Daft Punk",
            artistId = "",
            provider = "Spotify"
        )
        assertTrue(YouTubeMusicLauncher.buildLaunchUrl(spotifyTrack).startsWith("https://music.youtube.com/search?q="))
    }

    @Test
    fun `parses youtube music innertube song results with upscaled artwork and colon duration`() {
        val sampleJson = """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicShelfRenderer": {
                                  "contents": [
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "FGBhQbmPwH8" },
                                        "thumbnail": {
                                          "musicThumbnailRenderer": {
                                            "thumbnail": {
                                              "thumbnails": [
                                                { "url": "https://lh3.googleusercontent.com/art=w60-h60-l90-rj" },
                                                { "url": "https://lh3.googleusercontent.com/art=w120-h120-l90-rj" }
                                              ]
                                            }
                                          }
                                        },
                                        "flexColumns": [
                                          {
                                            "musicResponsiveListItemFlexColumnRenderer": {
                                              "text": {
                                                "runs": [ { "text": "One More Time" } ]
                                              }
                                            }
                                          },
                                          {
                                            "musicResponsiveListItemFlexColumnRenderer": {
                                              "text": {
                                                "runs": [
                                                  { "text": "Titre" },
                                                  { "text": " • " },
                                                  { "text": "Daft Punk" },
                                                  { "text": " • " },
                                                  { "text": "Discovery" },
                                                  { "text": " • " },
                                                  { "text": "5:20" }
                                                ]
                                              }
                                            }
                                          }
                                        ]
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val tracks = parseYouTubeMusicSearchJson(sampleJson, limit = 10)
        assertEquals(1, tracks.size)
        val track = tracks.first()
        assertEquals("yt_vid_FGBhQbmPwH8", track.id)
        assertEquals("One More Time", track.title)
        assertEquals("Daft Punk", track.artistName)
        assertEquals("Discovery", track.albumTitle)
        assertEquals(320, track.durationSec)
        assertEquals("youtube://FGBhQbmPwH8", track.streamUrl)
        assertEquals("YouTube", track.provider)
        assertEquals("https://lh3.googleusercontent.com/art=w544-h544-l90-rj", track.artworkUrl)
        assertEquals(338, parseColonDurationSeconds("5:38"))
        assertEquals(3723, parseColonDurationSeconds("1:02:03"))
    }

    @Test
    fun `parses youtube web search html and playableInEmbed flags`() {
        val sampleHtml = """
            <html><body><script>var ytInitialData = {
              "contents": {
                "twoColumnSearchResultsRenderer": {
                  "primaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "itemSectionRenderer": {
                            "contents": [
                              {
                                "videoRenderer": {
                                  "videoId": "XwxLwG2_Sxk",
                                  "title": { "runs": [ { "text": "The Weeknd - Blinding Lights (Lyrics)" } ] },
                                  "ownerText": { "runs": [ { "text": "7clouds" } ] },
                                  "lengthText": { "simpleText": "3:20" },
                                  "thumbnail": {
                                    "thumbnails": [
                                      { "url": "https://i.ytimg.com/vi/XwxLwG2_Sxk/hq720.jpg" }
                                    ]
                                  }
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            };</script></body></html>
        """.trimIndent()

        val tracks = parseYouTubeWebSearchHtml(sampleHtml, limit = 10)
        assertEquals(1, tracks.size)
        val track = tracks.first()
        assertEquals("yt_vid_XwxLwG2_Sxk", track.id)
        assertEquals("The Weeknd - Blinding Lights (Lyrics)", track.title)
        assertEquals("7clouds", track.artistName)
        assertEquals(200, track.durationSec)
        assertEquals("youtube://XwxLwG2_Sxk", track.streamUrl)
        assertEquals("https://i.ytimg.com/vi/XwxLwG2_Sxk/hq720.jpg", track.artworkUrl)

        assertEquals(false, parseYouTubePlayableInEmbed("""{"playabilityStatus":{"status":"OK","playableInEmbed":false}}"""))
        assertEquals(true, parseYouTubePlayableInEmbed("""{"playabilityStatus":{"status":"OK","playableInEmbed":true}}"""))
        assertNull(parseYouTubePlayableInEmbed("""{"playabilityStatus":{"status":"LOGIN_REQUIRED"}}"""))
    }
}
