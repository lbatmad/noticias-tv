package com.noticias.tv

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object YouTubeLauncher {

    private val PREFERRED_PACKAGES = listOf(
        "com.google.android.youtube.tv",      // YouTube oficial para Android TV / Google TV
        "com.google.android.youtube",         // YouTube estándar (algunos TV Box)
        "com.teamsmart.videomanager.tv",      // SmartTube (estable)
        "com.liskovsoft.smarttubetv.beta",    // SmartTube (beta)
        "com.liskovsoft.smarttubetv"          // SmartTube (legacy)
    )

    fun openUrl(context: Context, url: String): Boolean {
        val uri = Uri.parse(url)
        val pm = context.packageManager

        for (pkg in PREFERRED_PACKAGES) {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
            }
            if (intent.resolveActivity(pm) != null) {
                try {
                    context.startActivity(intent)
                    return true
                } catch (_: ActivityNotFoundException) {
                    // Continuar con el siguiente paquete disponible
                }
            }
        }

        // Fallback genérico al sistema (navegador o app registrada para YouTube)
        val fallback = Intent(Intent.ACTION_VIEW, uri)
        return try {
            context.startActivity(fallback)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
