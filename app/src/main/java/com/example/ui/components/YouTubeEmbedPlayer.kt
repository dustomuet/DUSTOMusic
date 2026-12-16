package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

private const val DUSTO_EMBED_ORIGIN = "https://com.dusto.music"
private const val DUSTO_EMBED_BASE_URL = "https://com.dusto.music/"
private val SAFE_VIDEO_ID_REGEX = Regex("[^A-Za-z0-9_-]")

interface YouTubeEmbedController {
    fun togglePlayPause()
    fun play()
    fun pause()
    fun seekToSeconds(seconds: Float)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeEmbedPlayer(
    videoId: String,
    modifier: Modifier = Modifier,
    onControllerReady: (YouTubeEmbedController) -> Unit,
    onPlaybackSnapshot: (isPlaying: Boolean, isBuffering: Boolean, positionMs: Long, durationMs: Long) -> Unit,
    onTrackEnded: () -> Unit,
    onEmbedError: (Int) -> Unit
) {
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val sanitizedVideoId = remember(videoId) { videoId.replace(SAFE_VIDEO_ID_REGEX, "") }

    val controller = remember {
        object : YouTubeEmbedController {
            override fun togglePlayPause() {
                webViewRef?.evaluateJavascript("if(window.dustoTogglePlay) window.dustoTogglePlay();", null)
            }

            override fun play() {
                webViewRef?.evaluateJavascript("if(window.dustoPlay) window.dustoPlay();", null)
            }

            override fun pause() {
                webViewRef?.evaluateJavascript("if(window.dustoPause) window.dustoPause();", null)
            }

            override fun seekToSeconds(seconds: Float) {
                webViewRef?.evaluateJavascript("if(window.dustoSeek) window.dustoSeek($seconds);", null)
            }
        }
    }

    LaunchedEffect(controller) {
        onControllerReady(controller)
    }

    DisposableEffect(Unit) {
        onDispose {
            onPlaybackSnapshot(false, false, -1L, -1L)
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webViewRef = null
        }
    }

    LaunchedEffect(sanitizedVideoId) {
        if (sanitizedVideoId.isNotBlank()) {
            webViewRef?.evaluateJavascript("if(window.dustoLoadVideo) window.dustoLoadVideo('$sanitizedVideoId');", null)
        }
    }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(android.graphics.Color.BLACK)
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    javaScriptCanOpenWindowsAutomatically = true
                    mediaPlaybackRequiresUserGesture = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString
                        ?.replace("; wv)", ")")
                        ?.replace("; wv", "")
                        ?.takeIf { it.isNotBlank() }
                        ?.let { userAgentString = it }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun getDefaultVideoPoster(): Bitmap {
                        return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        // Never block iframe/subframe internal loads inside YouTube's player
                        if (request?.isForMainFrame != true) return false
                        val host = request.url?.host?.lowercase().orEmpty()
                        if (host.isBlank()) return false
                        return !(host.contains("youtube.com") ||
                            host.contains("youtube-nocookie.com") ||
                            host.contains("youtu.be") ||
                            host.contains("googlevideo.com") ||
                            host.contains("google.com") ||
                            host.contains("googleapis.com") ||
                            host.contains("gstatic.com") ||
                            host.contains("ytimg.com") ||
                            host.contains("com.dusto.music"))
                    }
                }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onPlayerReady(durationSec: Float) {
                            mainHandler.post {
                                val durMs = (durationSec * 1000f).toLong().coerceAtLeast(0L)
                                onPlaybackSnapshot(false, false, 0L, durMs)
                            }
                        }

                        @JavascriptInterface
                        fun onStateChange(stateCode: Int) {
                            mainHandler.post {
                                when (stateCode) {
                                    1 -> onPlaybackSnapshot(true, false, -1L, -1L)
                                    2, -1, 5 -> onPlaybackSnapshot(false, false, -1L, -1L)
                                    3 -> onPlaybackSnapshot(false, true, -1L, -1L)
                                    0 -> onTrackEnded()
                                }
                            }
                        }

                        @JavascriptInterface
                        fun onProgress(currentSec: Float, durationSec: Float, stateCode: Int) {
                            mainHandler.post {
                                val posMs = (currentSec * 1000f).toLong().coerceAtLeast(0L)
                                val durMs = (durationSec * 1000f).toLong().coerceAtLeast(0L)
                                onPlaybackSnapshot(
                                    stateCode == 1,
                                    stateCode == 3,
                                    posMs,
                                    durMs
                                )
                            }
                        }

                        @JavascriptInterface
                        fun onPlayerError(code: Int) {
                            mainHandler.post { onEmbedError(code) }
                        }
                    },
                    "DustoYtBridge"
                )
                loadDataWithBaseURL(
                    DUSTO_EMBED_BASE_URL,
                    buildYouTubeIframeHtml(sanitizedVideoId),
                    "text/html",
                    "UTF-8",
                    DUSTO_EMBED_BASE_URL
                )
                webViewRef = this
            }
        }
    )
}

private fun buildYouTubeIframeHtml(initialVideoId: String): String {
    val safeId = initialVideoId.replace(SAFE_VIDEO_ID_REGEX, "")
    val initialEmbedSrc =
        "https://www.youtube.com/embed/$safeId?enablejsapi=1&autoplay=1&playsinline=1&controls=0&disablekb=1&fs=0&iv_load_policy=3&rel=0&modestbranding=1&origin=$DUSTO_EMBED_ORIGIN&widget_referrer=$DUSTO_EMBED_BASE_URL"
    return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="UTF-8" />
          <meta name="referrer" content="strict-origin-when-cross-origin" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <style>
            html, body, #player-wrap { margin: 0; padding: 0; width: 100%; height: 100%; background: #000000; overflow: hidden; }
            #player { width: 100%; height: 100%; border: 0; display: block; }
          </style>
        </head>
        <body>
          <div id="player-wrap">
            <iframe
              id="player"
              width="100%"
              height="100%"
              src="$initialEmbedSrc"
              frameborder="0"
              referrerpolicy="strict-origin-when-cross-origin"
              allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
              allowfullscreen></iframe>
          </div>
          <script src="https://www.youtube.com/iframe_api" onerror="DustoYtBridge.onPlayerError(5)"></script>
          <script>
            var player = null;
            var pendingId = '$safeId';
            var activeLoadedId = '$safeId';
            var retriedNoCookieForId = '';
            var progressTimer = null;

            function buildEmbedUrl(hostBase, vid) {
              return hostBase + '/embed/' + vid +
                '?enablejsapi=1&autoplay=1&playsinline=1&controls=0&disablekb=1&fs=0&iv_load_policy=3&rel=0&modestbranding=1' +
                '&origin=$DUSTO_EMBED_ORIGIN&widget_referrer=$DUSTO_EMBED_BASE_URL';
            }

            function retryWithNoCookie(vid) {
              if (progressTimer) { clearInterval(progressTimer); progressTimer = null; }
              if (player && typeof player.destroy === 'function') {
                try { player.destroy(); } catch (e) {}
                player = null;
              }
              var wrap = document.getElementById('player-wrap');
              if (!wrap) return false;
              wrap.innerHTML = '';
              var newFrame = document.createElement('iframe');
              newFrame.id = 'player';
              newFrame.width = '100%';
              newFrame.height = '100%';
              newFrame.frameBorder = '0';
              newFrame.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
              newFrame.setAttribute('allow', 'accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share');
              newFrame.allowFullscreen = true;
              newFrame.src = buildEmbedUrl('https://www.youtube-nocookie.com', vid);
              wrap.appendChild(newFrame);
              bindPlayer();
              return true;
            }

            function bindPlayer() {
              if (typeof YT === 'undefined' || !YT.Player) return;
              player = new YT.Player('player', {
                events: {
                  onReady: function(ev) {
                    var dur = (typeof ev.target.getDuration === 'function') ? (ev.target.getDuration() || 0) : 0;
                    DustoYtBridge.onPlayerReady(dur);
                    if (pendingId && pendingId !== activeLoadedId && typeof ev.target.loadVideoById === 'function') {
                      activeLoadedId = pendingId;
                      ev.target.loadVideoById(pendingId);
                    } else if (typeof ev.target.playVideo === 'function') {
                      ev.target.playVideo();
                    }
                    startProgressPoll();
                  },
                  onStateChange: function(ev) {
                    DustoYtBridge.onStateChange(ev.data);
                  },
                  onError: function(ev) {
                    var code = ev && ev.data ? ev.data : 5;
                    if ((code === 152 || code === 153) && activeLoadedId && retriedNoCookieForId !== activeLoadedId) {
                      retriedNoCookieForId = activeLoadedId;
                      if (retryWithNoCookie(activeLoadedId)) return;
                    }
                    DustoYtBridge.onPlayerError(code);
                  }
                }
              });
            }

            function onYouTubeIframeAPIReady() {
              bindPlayer();
            }

            function startProgressPoll() {
              if (progressTimer) clearInterval(progressTimer);
              progressTimer = setInterval(function() {
                if (player && typeof player.getCurrentTime === 'function') {
                  var cur = player.getCurrentTime() || 0;
                  var dur = player.getDuration() || 0;
                  var st = player.getPlayerState ? player.getPlayerState() : -1;
                  DustoYtBridge.onProgress(cur, dur, st);
                }
              }, 500);
            }

            window.dustoLoadVideo = function(vid) {
              if (!vid || vid === activeLoadedId) return;
              pendingId = vid;
              retriedNoCookieForId = '';
              if (player && typeof player.loadVideoById === 'function') {
                activeLoadedId = vid;
                player.loadVideoById(vid);
              } else {
                var frame = document.getElementById('player');
                if (frame) {
                  activeLoadedId = vid;
                  frame.src = buildEmbedUrl('https://www.youtube.com', vid);
                }
              }
            };

            window.dustoPlay = function() {
              if (player && typeof player.playVideo === 'function') {
                player.playVideo();
              }
            };

            window.dustoTogglePlay = function() {
              if (!player || typeof player.getPlayerState !== 'function') return;
              if (player.getPlayerState() === YT.PlayerState.PLAYING) {
                player.pauseVideo();
              } else {
                player.playVideo();
              }
            };

            window.dustoPause = function() {
              if (player && typeof player.pauseVideo === 'function') {
                player.pauseVideo();
              }
            };

            window.dustoSeek = function(sec) {
              if (player && typeof player.seekTo === 'function') {
                player.seekTo(sec, true);
              }
            };
          </script>
        </body>
        </html>
    """.trimIndent()
}
