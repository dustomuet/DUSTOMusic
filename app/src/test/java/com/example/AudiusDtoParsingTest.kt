package com.example

import com.example.data.remote.AudiusPlaylistListResponse
import com.example.data.remote.AudiusServiceManager
import com.example.data.remote.AudiusTrackListResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
}
