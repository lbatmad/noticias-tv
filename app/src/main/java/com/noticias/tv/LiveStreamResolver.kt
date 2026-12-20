package com.noticias.tv

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Resuelve URLs de canales en vivo de YouTube (como https://www.youtube.com/@todonoticias/live)
 * al enlace directo de reproducción actual (https://www.youtube.com/watch?v=VIDEO_ID).
 *
 * En Android TV, la app oficial de YouTube reproduce inmediatamente las URLs `watch?v=...`,
 * evitando que el usuario tenga que navegar dentro de YouTube.
 */
object LiveStreamResolver {

    private data class CacheEntry(
        val resolvedUrl: String,
        val timestampMs: Long
    )

    private const val CACHE_TTL_MS = 5 * 60 * 1000L // 5 minutos
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private val canonicalWatchRegex =
        Regex("<link\\s+rel=\"canonical\"\\s+href=\"(https://www\\.youtube\\.com/watch\\?v=[A-Za-z0-9_-]{11})\"")

    private val videoDetailsIdRegex =
        Regex("\"videoDetails\"\\s*:\\s*\\{\\s*\"videoId\"\\s*:\\s*\"([A-Za-z0-9_-]{11})\"")

    private val watchParamIdRegex =
        Regex("[?&]v=([A-Za-z0-9_-]{11})")

    private val shortUrlIdRegex =
        Regex("(?:youtu\\.be/|/embed/|/shorts/|/live/)([A-Za-z0-9_-]{11})")

    fun extractVideoId(url: String): String? {
        watchParamIdRegex.find(url)?.groupValues?.getOrNull(1)?.let { return it }
        shortUrlIdRegex.find(url)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }

    fun prewarm(channels: List<Channel>, scope: CoroutineScope) {
        channels.forEach { channel ->
            if (needsLiveResolution(channel.url)) {
                val cached = cache[channel.url]
                if (cached == null || isExpired(cached)) {
                    scope.launch(Dispatchers.IO) {
                        fetchAndCache(channel.url)
                    }
                }
            }
        }
    }

    suspend fun resolve(url: String): String = withContext(Dispatchers.IO) {
        if (!needsLiveResolution(url)) return@withContext url

        val cached = cache[url]
        if (cached != null && !isExpired(cached)) {
            return@withContext cached.resolvedUrl
        }

        fetchAndCache(url) ?: url
    }

    fun invalidate(url: String) {
        cache.remove(url)
    }

    private fun needsLiveResolution(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.contains("watch?v=") || lower.contains("youtu.be/") || lower.contains("/shorts/")) {
            return false
        }
        return lower.contains("youtube.com/") && lower.endsWith("/live")
    }

    private fun isExpired(entry: CacheEntry): Boolean {
        return (System.currentTimeMillis() - entry.timestampMs) > CACHE_TTL_MS
    }

    private fun fetchAndCache(liveUrl: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(liveUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 5000
                readTimeout = 7000
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
                )
                setRequestProperty("Accept-Language", "es-AR,es;q=0.9")
                setRequestProperty("Cookie", "SOCS=CAI")
            }

            if (connection.responseCode !in 200..299) return null

            val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val resolved = extractWatchUrl(html)
            if (resolved != null) {
                cache[liveUrl] = CacheEntry(resolved, System.currentTimeMillis())
            }
            resolved
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun extractWatchUrl(html: String): String? {
        canonicalWatchRegex.find(html)?.groupValues?.getOrNull(1)?.let { return it }

        if (html.contains("\"isLive\":true")) {
            videoDetailsIdRegex.find(html)?.groupValues?.getOrNull(1)?.let { videoId ->
                return "https://www.youtube.com/watch?v=$videoId"
            }
        }
        return null
    }
}
