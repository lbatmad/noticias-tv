package com.noticias.tv

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PlayerActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var loadingOverlay: FrameLayout
    private lateinit var loadingText: TextView
    private lateinit var osdBanner: LinearLayout
    private lateinit var osdChannelTitle: TextView

    private lateinit var repository: ChannelRepository
    private var channels: List<Channel> = emptyList()
    private var currentIndex: Int = 0

    private var loadJob: Job? = null
    private var osdJob: Job? = null
    private var fallbackWatchUrl: String? = null
    private var isPausedByUser: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_player)

        webView = findViewById(R.id.playerWebView)
        loadingOverlay = findViewById(R.id.playerLoadingOverlay)
        loadingText = findViewById(R.id.playerLoadingText)
        osdBanner = findViewById(R.id.osdBanner)
        osdChannelTitle = findViewById(R.id.osdChannelTitle)

        repository = ChannelRepository(this)
        channels = repository.loadCachedOrDefault().canales

        val startChannelId = intent.getStringExtra(EXTRA_CHANNEL_ID)
        currentIndex = channels.indexOfFirst { it.id == startChannelId }.takeIf { it >= 0 } ?: 0

        setupWebView()

        val initialVideoId = intent.getStringExtra(EXTRA_VIDEO_ID)
        val initialChannel = channels.getOrNull(currentIndex)
        if (initialChannel != null && !initialVideoId.isNullOrBlank()) {
            playVideoId(initialChannel, initialVideoId)
        } else if (initialChannel != null) {
            loadChannel(currentIndex)
        } else {
            finish()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.setBackgroundColor(0xFF000000.toInt())
        webView.isFocusable = false
        webView.isFocusableInTouchMode = false

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString =
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun getDefaultVideoPoster(): Bitmap {
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                // Evitar que el usuario salga del reproductor hacia la web de YouTube
                return true
            }
        }

        webView.addJavascriptInterface(PlayerJsBridge(), "AndroidBridge")
    }

    private fun loadChannel(index: Int) {
        if (channels.isEmpty()) return
        currentIndex = ((index % channels.size) + channels.size) % channels.size
        val channel = channels[currentIndex]

        loadJob?.cancel()
        isPausedByUser = false
        showLoading(getString(R.string.opening_channel, channel.nombre))

        loadJob = lifecycleScope.launch {
            val resolvedUrl = LiveStreamResolver.resolve(channel.url)
            val videoId = LiveStreamResolver.extractVideoId(resolvedUrl)
            if (videoId != null) {
                playVideoId(channel, videoId)
            } else {
                // Si el canal no resolvió a un videoId, abrir fallback externo
                YouTubeLauncher.openUrl(this@PlayerActivity, resolvedUrl)
                finish()
            }
        }
    }

    private fun playVideoId(channel: Channel, videoId: String) {
        fallbackWatchUrl = "https://www.youtube.com/watch?v=$videoId"
        isPausedByUser = false
        showLoading(getString(R.string.opening_channel, channel.nombre))

        val html = buildEmbedHtml(videoId)
        webView.loadDataWithBaseURL(
            EMBED_ORIGIN,
            html,
            "text/html",
            "UTF-8",
            null
        )

        // Por si algún evento JS tarda, aseguramos que el cartel de carga no quede fijo
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            delay(5000)
            if (loadingOverlay.visibility == View.VISIBLE) {
                hideLoading()
                showOsd(channel)
            }
        }
    }

    private fun buildEmbedHtml(videoId: String): String {
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
              <meta name="referrer" content="strict-origin-when-cross-origin" />
              <style>
                html, body {
                  margin: 0;
                  padding: 0;
                  width: 100%;
                  height: 100%;
                  background: #000;
                  overflow: hidden;
                }
                #player {
                  position: fixed;
                  top: 0;
                  left: 0;
                  width: 100vw;
                  height: 100vh;
                  border: 0;
                  pointer-events: none;
                }
              </style>
            </head>
            <body>
              <div id="player"></div>
              <script src="https://www.youtube.com/iframe_api"></script>
              <script>
                var ytPlayer = null;
                function onYouTubeIframeAPIReady() {
                  ytPlayer = new YT.Player('player', {
                    width: '100%',
                    height: '100%',
                    videoId: '$videoId',
                    host: 'https://www.youtube.com',
                    playerVars: {
                      autoplay: 1,
                      controls: 0,
                      disablekb: 1,
                      fs: 0,
                      iv_load_policy: 3,
                      modestbranding: 1,
                      playsinline: 1,
                      rel: 0,
                      origin: '$EMBED_ORIGIN_NO_SLASH'
                    },
                    events: {
                      onReady: function(event) {
                        try {
                          event.target.unMute();
                          event.target.setVolume(100);
                          event.target.playVideo();
                        } catch (e) {}
                      },
                      onStateChange: function(event) {
                        if (event.data === YT.PlayerState.PLAYING) {
                          if (window.AndroidBridge) {
                            window.AndroidBridge.onPlaying();
                          }
                        }
                      },
                      onError: function(event) {
                        if (window.AndroidBridge) {
                          window.AndroidBridge.onError(event.data);
                        }
                      }
                    }
                  });
                }

                function togglePlayPause() {
                  if (!ytPlayer) return;
                  var state = ytPlayer.getPlayerState();
                  if (state === YT.PlayerState.PLAYING) {
                    ytPlayer.pauseVideo();
                  } else {
                    ytPlayer.unMute();
                    ytPlayer.playVideo();
                  }
                }
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    private inner class PlayerJsBridge {
        @JavascriptInterface
        fun onPlaying() {
            runOnUiThread {
                loadJob?.cancel()
                hideLoading()
                channels.getOrNull(currentIndex)?.let { showOsd(it) }
            }
        }

        @JavascriptInterface
        fun onError(errorCode: Int) {
            runOnUiThread {
                // 101 / 150 / 153 = restricción de embebido -> fallback a YouTube externo
                if (errorCode == 101 || errorCode == 150 || errorCode == 153) {
                    val url = fallbackWatchUrl ?: channels.getOrNull(currentIndex)?.url
                    if (url != null) {
                        YouTubeLauncher.openUrl(this@PlayerActivity, url)
                    }
                    finish()
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) {
            return super.dispatchKeyEvent(event)
        }

        when (event.keyCode) {
            // Un solo toque de ATRÁS vuelve directo a la pantalla de los 5 canales
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_ESCAPE -> {
                returnResultAndFinish()
                return true
            }

            // Cambiar de canal sin salir del video
            KeyEvent.KEYCODE_CHANNEL_UP,
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                loadChannel(currentIndex + 1)
                return true
            }

            KeyEvent.KEYCODE_CHANNEL_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                loadChannel(currentIndex - 1)
                return true
            }

            // OK / Enter muestra el nombre del canal actual sin pausar por accidente
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER -> {
                channels.getOrNull(currentIndex)?.let { showOsd(it) }
                return true
            }

            // Play/Pause explícito sí pausa o reanuda
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                isPausedByUser = !isPausedByUser
                webView.evaluateJavascript("togglePlayPause();", null)
                channels.getOrNull(currentIndex)?.let { showOsd(it) }
                return true
            }

            // Atajos numéricos 1..9 directo a cada canal
            in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> {
                val idx = event.keyCode - KeyEvent.KEYCODE_1
                if (idx in channels.indices) {
                    loadChannel(idx)
                    return true
                }
            }

            in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_9 -> {
                val idx = event.keyCode - KeyEvent.KEYCODE_NUMPAD_1
                if (idx in channels.indices) {
                    loadChannel(idx)
                    return true
                }
            }
        }

        // Dejar pasar volumen, silencio, home, encendido, etc.
        return super.dispatchKeyEvent(event)
    }

    private fun returnResultAndFinish() {
        val currentId = channels.getOrNull(currentIndex)?.id
        if (currentId != null) {
            setResult(RESULT_OK, Intent().putExtra(EXTRA_CHANNEL_ID, currentId))
        }
        finish()
    }

    private fun showLoading(message: String) {
        loadingText.text = message
        loadingOverlay.visibility = View.VISIBLE
        osdBanner.visibility = View.GONE
    }

    private fun hideLoading() {
        loadingOverlay.visibility = View.GONE
    }

    private fun showOsd(channel: Channel) {
        osdJob?.cancel()
        val num = currentIndex + 1
        osdChannelTitle.text = "$num  •  ${channel.nombre}"
        osdBanner.alpha = 1f
        osdBanner.visibility = View.VISIBLE

        osdJob = lifecycleScope.launch {
            delay(4000)
            osdBanner.animate()
                .alpha(0f)
                .setDuration(350)
                .withEndAction { osdBanner.visibility = View.GONE }
                .start()
        }
    }

    override fun onPause() {
        super.onPause()
        webView.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onDestroy() {
        loadJob?.cancel()
        osdJob?.cancel()
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.removeJavascriptInterface("AndroidBridge")
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_CHANNEL_ID = "extra_channel_id"
        const val EXTRA_VIDEO_ID = "extra_video_id"

        private const val EMBED_ORIGIN = "https://lbatmad.github.io/"
        private const val EMBED_ORIGIN_NO_SLASH = "https://lbatmad.github.io"

        fun createIntent(context: Context, channelId: String, videoId: String): Intent {
            return Intent(context, PlayerActivity::class.java).apply {
                putExtra(EXTRA_CHANNEL_ID, channelId)
                putExtra(EXTRA_VIDEO_ID, videoId)
            }
        }
    }
}
