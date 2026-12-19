package com.noticias.tv

import android.content.Context
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ChannelRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadCachedOrDefault(): ChannelConfig {
        val raw = prefs.getString(KEY_CACHED_JSON, null) ?: return DefaultChannels.CONFIG
        return parseConfig(raw) ?: DefaultChannels.CONFIG
    }

    suspend fun fetchRemoteConfig(): ChannelConfig? = withContext(Dispatchers.IO) {
        val remoteUrl = BuildConfig.REMOTE_CONFIG_URL
        if (remoteUrl.isBlank()) return@withContext null

        var connection: HttpURLConnection? = null
        try {
            val url = URL("$remoteUrl?t=${System.currentTimeMillis() / 60000}")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 6000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext null
            }

            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = parseConfig(body) ?: return@withContext null

            prefs.edit().putString(KEY_CACHED_JSON, body).apply()
            parsed
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseConfig(rawJson: String): ChannelConfig? {
        return try {
            val root = JSONObject(rawJson)
            val titulo = root.optString("titulo", "NOTICIAS").trim().ifEmpty { "NOTICIAS" }
            val array = root.optJSONArray("canales") ?: return null

            val list = mutableListOf<Channel>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val nombre = obj.optString("nombre").trim()
                val url = obj.optString("url").trim()
                if (nombre.isEmpty() || url.isEmpty()) continue

                val id = obj.optString("id").trim().ifEmpty { "ch_$i" }
                val sigla = obj.optString("sigla").trim().ifEmpty {
                    nombre.take(4).uppercase()
                }
                val fallbackColor = FALLBACK_COLORS[i % FALLBACK_COLORS.size]
                val color = sanitizeHexColor(obj.optString("color"), fallbackColor.first)
                val colorOscuro = sanitizeHexColor(
                    obj.optString("colorOscuro"),
                    darkenHex(color, fallbackColor.second)
                )

                list.add(
                    Channel(
                        id = id,
                        sigla = sigla,
                        nombre = nombre,
                        url = url,
                        color = color,
                        colorOscuro = colorOscuro
                    )
                )
            }

            if (list.isEmpty()) null else ChannelConfig(titulo = titulo, canales = list)
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitizeHexColor(raw: String?, fallback: String): String {
        val candidate = raw?.trim().orEmpty()
        if (candidate.isEmpty()) return fallback
        return try {
            Color.parseColor(candidate)
            candidate
        } catch (_: IllegalArgumentException) {
            fallback
        }
    }

    private fun darkenHex(hex: String, fallback: String): String {
        return try {
            val c = Color.parseColor(hex)
            val r = (Color.red(c) * 0.65f).toInt().coerceIn(0, 255)
            val g = (Color.green(c) * 0.65f).toInt().coerceIn(0, 255)
            val b = (Color.blue(c) * 0.65f).toInt().coerceIn(0, 255)
            String.format("#%02X%02X%02X", r, g, b)
        } catch (_: Exception) {
            fallback
        }
    }

    companion object {
        private const val PREFS_NAME = "noticias_tv_config"
        private const val KEY_CACHED_JSON = "cached_canales_json"

        private val FALLBACK_COLORS = listOf(
            "#0277BD" to "#014B7A",
            "#283593" to "#17205E",
            "#C62828" to "#871414",
            "#E65100" to "#9E3500",
            "#00695C" to "#004038",
            "#6A1B9A" to "#421061"
        )
    }
}
