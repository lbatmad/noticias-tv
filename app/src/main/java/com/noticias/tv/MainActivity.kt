package com.noticias.tv

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var repository: ChannelRepository
    private lateinit var titleText: TextView
    private lateinit var errorBanner: TextView
    private lateinit var channelsContainer: LinearLayout
    private lateinit var loadingOverlay: FrameLayout
    private lateinit var loadingText: TextView

    private var currentConfig: ChannelConfig = DefaultChannels.CONFIG
    private val cardViews = mutableListOf<View>()
    private var lastFocusedChannelId: String? = null
    private var launchJob: Job? = null
    private var hideErrorJob: Job? = null

    private val playerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val returnedId = result.data?.getStringExtra(PlayerActivity.EXTRA_CHANNEL_ID)
        if (!returnedId.isNullOrBlank()) {
            lastFocusedChannelId = returnedId
        }
        setLoading(false)
        restoreFocus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repository = ChannelRepository(this)
        titleText = findViewById(R.id.titleText)
        errorBanner = findViewById(R.id.errorBanner)
        channelsContainer = findViewById(R.id.channelsContainer)
        loadingOverlay = findViewById(R.id.loadingOverlay)
        loadingText = findViewById(R.id.loadingText)

        // 1. Mostrar inmediatamente los canales guardados o por defecto
        currentConfig = repository.loadCachedOrDefault()
        renderConfig(currentConfig)
        LiveStreamResolver.prewarm(currentConfig.canales, lifecycleScope)

        // 2. Actualizar en segundo plano desde canales.json en GitHub
        refreshRemoteConfig()
    }

    override fun onResume() {
        super.onResume()
        setLoading(false)
        restoreFocus()
        LiveStreamResolver.prewarm(currentConfig.canales, lifecycleScope)
    }

    private fun refreshRemoteConfig() {
        lifecycleScope.launch {
            val remote = repository.fetchRemoteConfig() ?: return@launch
            if (remote != currentConfig) {
                currentConfig = remote
                renderConfig(remote)
                LiveStreamResolver.prewarm(remote.canales, lifecycleScope)
            }
        }
    }

    private fun renderConfig(config: ChannelConfig) {
        titleText.text = config.titulo.uppercase()
        channelsContainer.removeAllViews()
        cardViews.clear()

        val channels = config.canales
        if (channels.isEmpty()) return

        // Para hasta 5 canales: 1 sola fila gigante (solo flechas ◀ ▶).
        // Si en el futuro agregan 6 o más en canales.json, se acomoda en 2 filas centradas.
        val rows: List<List<Channel>> = if (channels.size <= 5) {
            listOf(channels)
        } else {
            val topCount = (channels.size + 1) / 2
            listOf(channels.take(topCount), channels.drop(topCount))
        }

        val isSingleRow = rows.size == 1
        val cardHeightDp = if (isSingleRow) 296 else 188
        val siglaSizeSp = if (isSingleRow) 54f else 42f
        val nameSizeSp = if (isSingleRow) 20f else 18f

        var globalIndex = 0
        val inflater = LayoutInflater.from(this)

        rows.forEachIndexed { rowIndex, rowChannels ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                clipChildren = false
                clipToPadding = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rowIndex > 0) topMargin = dp(18)
                }
            }

            rowChannels.forEachIndexed { colIndex, channel ->
                val index = globalIndex++
                val card = inflater.inflate(R.layout.item_channel_card, rowLayout, false)
                card.id = View.generateViewId()

                val lp = LinearLayout.LayoutParams(0, dp(cardHeightDp), 1f).apply {
                    val gap = dp(8)
                    marginStart = if (colIndex == 0) 0 else gap
                    marginEnd = if (colIndex == rowChannels.lastIndex) 0 else gap
                }
                card.layoutParams = lp

                bindCard(card, channel, index + 1, siglaSizeSp, nameSizeSp)
                rowLayout.addView(card)
                cardViews.add(card)
            }

            channelsContainer.addView(rowLayout)
        }

        wireCircularNavigation()
        restoreFocus()
    }

    private fun bindCard(
        card: View,
        channel: Channel,
        displayNumber: Int,
        siglaSizeSp: Float,
        nameSizeSp: Float
    ) {
        val numberView = card.findViewById<TextView>(R.id.channelNumber)
        val siglaView = card.findViewById<TextView>(R.id.channelSigla)
        val nameView = card.findViewById<TextView>(R.id.channelName)
        val pillView = card.findViewById<TextView>(R.id.channelActionPill)

        numberView.text = displayNumber.toString()
        numberView.background = makeRoundedPill(Color.parseColor("#44000000"), dp(12).toFloat())

        siglaView.text = channel.sigla
        siglaView.textSize = siglaSizeSp

        nameView.text = channel.nombre
        nameView.textSize = nameSizeSp

        val baseColor = safeParseColor(channel.color, Color.parseColor("#0277BD"))
        val darkColor = safeParseColor(channel.colorOscuro, Color.parseColor("#014B7A"))

        val unfocusedBg = makeCardDrawable(baseColor, darkColor, focused = false)
        val focusedBg = makeCardDrawable(baseColor, darkColor, focused = true)
        val unfocusedPill = makeRoundedPill(Color.parseColor("#44000000"), dp(16).toFloat())
        val focusedPill = makeRoundedPill(
            ContextCompat.getColor(this, R.color.focus_border),
            dp(16).toFloat()
        )

        fun applyVisualState(focused: Boolean, animate: Boolean) {
            card.background = if (focused) focusedBg else unfocusedBg
            pillView.background = if (focused) focusedPill else unfocusedPill
            pillView.text = getString(if (focused) R.string.pill_watch_now else R.string.pill_live)
            pillView.setTextColor(
                if (focused) Color.parseColor("#090F1D") else Color.WHITE
            )

            val targetScale = if (focused) 1.08f else 1.0f
            val targetAlpha = if (focused) 1.0f else 0.82f
            val targetElevation = if (focused) dp(24).toFloat() else dp(4).toFloat()

            card.elevation = targetElevation
            if (animate) {
                card.animate()
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .alpha(targetAlpha)
                    .setDuration(140)
                    .start()
            } else {
                card.scaleX = targetScale
                card.scaleY = targetScale
                card.alpha = targetAlpha
            }
        }

        applyVisualState(focused = false, animate = false)

        card.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                lastFocusedChannelId = channel.id
            }
            applyVisualState(focused = hasFocus, animate = true)
        }

        card.setOnClickListener {
            lastFocusedChannelId = channel.id
            openChannel(channel)
        }

        card.tag = channel
    }

    private fun wireCircularNavigation() {
        val count = cardViews.size
        if (count <= 1) return

        for (i in 0 until count) {
            val current = cardViews[i]
            val prev = cardViews[(i - 1 + count) % count]
            val next = cardViews[(i + 1) % count]
            current.nextFocusLeftId = prev.id
            current.nextFocusRightId = next.id
        }
    }

    private fun restoreFocus() {
        if (cardViews.isEmpty()) return
        val targetView = cardViews.firstOrNull { (it.tag as? Channel)?.id == lastFocusedChannelId }
            ?: cardViews.first()
        targetView.post {
            if (!isFinishing && loadingOverlay.visibility != View.VISIBLE) {
                targetView.requestFocus()
            }
        }
    }

    private fun openChannel(channel: Channel) {
        if (launchJob?.isActive == true) return

        if (!isNetworkAvailable()) {
            showError(getString(R.string.error_no_internet))
            return
        }

        hideError()
        setLoading(true, getString(R.string.opening_channel, channel.nombre))

        launchJob = lifecycleScope.launch {
            try {
                val targetUrl = LiveStreamResolver.resolve(channel.url)
                val videoId = LiveStreamResolver.extractVideoId(targetUrl)
                if (videoId != null) {
                    setLoading(false)
                    playerLauncher.launch(
                        PlayerActivity.createIntent(this@MainActivity, channel.id, videoId)
                    )
                } else {
                    val opened = YouTubeLauncher.openUrl(this@MainActivity, targetUrl)
                    if (!opened) {
                        setLoading(false)
                        showError(getString(R.string.error_no_youtube))
                    } else {
                        delay(1500)
                        setLoading(false)
                    }
                }
            } catch (_: Exception) {
                setLoading(false)
                showError(getString(R.string.error_generic, channel.nombre))
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && loadingOverlay.visibility == View.VISIBLE) {
            launchJob?.cancel()
            setLoading(false)
            restoreFocus()
            return true
        }

        // Atajo con botones numéricos del control remoto (1..9)
        val numberIndex = when (keyCode) {
            in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> keyCode - KeyEvent.KEYCODE_1
            in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_9 -> keyCode - KeyEvent.KEYCODE_NUMPAD_1
            else -> -1
        }
        if (numberIndex in cardViews.indices && loadingOverlay.visibility != View.VISIBLE) {
            val view = cardViews[numberIndex]
            view.requestFocus()
            (view.tag as? Channel)?.let { openChannel(it) }
            return true
        }

        // Botón Play / Pause también abre el canal seleccionado
        if ((keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY)
            && loadingOverlay.visibility != View.VISIBLE
        ) {
            val focusedChannel = currentFocus?.tag as? Channel
            if (focusedChannel != null) {
                openChannel(focusedChannel)
                return true
            }
        }

        return super.onKeyDown(keyCode, event)
    }

    private fun setLoading(show: Boolean, message: String = "") {
        if (show) {
            loadingText.text = message
            loadingOverlay.visibility = View.VISIBLE
        } else {
            loadingOverlay.visibility = View.GONE
        }
    }

    private fun showError(message: String) {
        hideErrorJob?.cancel()
        errorBanner.text = message
        errorBanner.visibility = View.VISIBLE
        hideErrorJob = lifecycleScope.launch {
            delay(6000)
            errorBanner.visibility = View.GONE
        }
    }

    private fun hideError() {
        hideErrorJob?.cancel()
        errorBanner.visibility = View.GONE
    }

    @Suppress("DEPRECATION")
    private fun isNetworkAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } else {
            cm.activeNetworkInfo?.isConnected == true
        }
    }

    private fun makeCardDrawable(topColor: Int, bottomColor: Int, focused: Boolean): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topColor, bottomColor)
        ).apply {
            cornerRadius = dp(22).toFloat()
            if (focused) {
                setStroke(dp(6), ContextCompat.getColor(this@MainActivity, R.color.focus_border))
            } else {
                setStroke(dp(2), Color.parseColor("#33FFFFFF"))
            }
        }
    }

    private fun makeRoundedPill(fillColor: Int, radiusPx: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
        }
    }

    private fun safeParseColor(hex: String, fallback: Int): Int {
        return try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            fallback
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
