package app.homeplay.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import app.homeplay.data.Prefs

/** Asks Navidrome for smaller files while on mobile data (it converts them on the fly). */
object MobileQuality {
    /** Choices for Settings: kbps, where 0 means full quality. */
    val OPTIONS = listOf(0 to "Full quality", 320 to "High (320 kbps)", 192 to "Normal (192 kbps)", 128 to "Data saver (128 kbps)")

    fun adjust(context: Context, uri: Uri): Uri {
        val kbps = Prefs.mobileBitrate
        if (kbps <= 0) return uri
        val s = uri.toString()
        if (Prefs.ndUrl.isEmpty() || !s.startsWith(Prefs.ndUrl) || !s.contains("/rest/stream")) return uri
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return uri
        if (!cm.isActiveNetworkMetered) return uri
        return uri.buildUpon()
            .appendQueryParameter("maxBitRate", kbps.toString())
            .appendQueryParameter("format", "mp3")
            .build()
    }
}
