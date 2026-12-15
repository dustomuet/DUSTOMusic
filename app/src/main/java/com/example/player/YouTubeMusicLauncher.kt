package com.example.player

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.remote.extractYouTubeVideoId
import com.example.model.Track
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private const val YOUTUBE_MUSIC_PACKAGE = "com.google.android.apps.youtube.music"

object YouTubeMusicLauncher {

    fun buildLaunchUrl(track: Track): String {
        val ytVideoId = if (track.provider == "YouTube" || track.id.startsWith("yt_vid_")) {
            extractYouTubeVideoId(track.streamUrl) ?: track.id.removePrefix("yt_vid_")
        } else null
        if (!ytVideoId.isNullOrBlank()) {
            return "https://music.youtube.com/watch?v=$ytVideoId"
        }
        return buildSearchUrl(track.title, track.artistName)
    }

    fun buildSearchUrl(title: String, artistName: String): String {
        val cleanArtist = artistName
            .takeUnless { it.equals("Spotify", ignoreCase = true) || it.equals("YouTube", ignoreCase = true) }
            .orEmpty()
        val rawQuery = listOf(title.trim(), cleanArtist.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "music" }
        val encoded = URLEncoder.encode(rawQuery, StandardCharsets.UTF_8.name())
        return "https://music.youtube.com/search?q=$encoded"
    }

    fun openTrack(context: Context, track: Track): Boolean {
        val targetUri = Uri.parse(buildLaunchUrl(track))
        val appIntent = Intent(Intent.ACTION_VIEW, targetUri).apply {
            setPackage(YOUTUBE_MUSIC_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(appIntent)
            true
        } catch (_: ActivityNotFoundException) {
            val browserIntent = Intent(Intent.ACTION_VIEW, targetUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(browserIntent)
                true
            }.getOrDefault(false)
        }
    }
}
