package app.homeplay.data

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import app.homeplay.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Checks GitHub for a newer Audium, downloads it and hands it to Android to install.
 * Each time code is saved to GitHub, GitHub builds the app and publishes it as a release.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/Jameshardy88/audium/releases/latest"

    data class Release(val version: String, val notes: String, val apkUrl: String, val size: Long)

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val release: Release) : State
        data class Downloading(val release: Release, val fraction: Float) : State
        data class Failed(val message: String) : State
    }

    var state by mutableStateOf<State>(State.Idle)
        private set

    val current: String get() = BuildConfig.VERSION_NAME

    /** "0.6.12" is newer than "0.5.10" and "0.6.9". */
    fun isNewer(candidate: String, than: String): Boolean {
        fun parts(v: String) = v.trimStart('v', 'V').split('.', '-').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(than)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun parseRelease(json: String): Release? {
        val o = JSONObject(json)
        val assets = o.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name").endsWith(".apk")) {
                return Release(
                    version = o.optString("tag_name").trimStart('v'),
                    notes = o.optString("body").trim(),
                    apkUrl = a.optString("browser_download_url"),
                    size = a.optLong("size"),
                )
            }
        }
        return null
    }

    /** Checks at most every 6 hours unless [force] (the Settings button). */
    suspend fun check(force: Boolean = false) {
        if (state is State.Downloading || state is State.Checking) return
        if (!force && System.currentTimeMillis() - Prefs.lastUpdateCheck < 6 * 3_600_000L) {
            return
        }
        state = State.Checking
        state = try {
            val release = withContext(Dispatchers.IO) {
                val req = Request.Builder().url(LATEST)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "Audium")
                    .build()
                Net.client.newCall(req).execute().use { r ->
                    if (r.code == 404) return@withContext null // nothing published yet
                    if (!r.isSuccessful) throw IOException("GitHub said ${r.code}")
                    parseRelease(r.body!!.string())
                }
            }
            Prefs.lastUpdateCheck = System.currentTimeMillis()
            if (release != null && isNewer(release.version, current)) State.Available(release) else State.UpToDate
        } catch (e: Exception) {
            if (force) State.Failed("Couldn't check for updates: ${e.message ?: "no connection"}") else State.Idle
        }
    }

    private fun dir(ctx: Context) = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "updates").apply { mkdirs() }

    /** Downloads the new version, then opens Android's installer. */
    suspend fun downloadAndInstall(ctx: Context, release: Release) {
        val app = ctx.applicationContext
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            // Android asks once: "Allow Audium to install apps?"
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            state = State.Available(release)
            return
        }
        val target = File(dir(app), "Audium-${release.version}.apk")
        if (!(target.exists() && target.length() > 0 && (release.size <= 0 || target.length() == release.size))) {
            dir(app).listFiles().orEmpty().forEach { it.delete() }
            val dm = app.getSystemService(DownloadManager::class.java)
            val id = dm.enqueue(
                DownloadManager.Request(Uri.parse(release.apkUrl))
                    .setDestinationUri(Uri.fromFile(target))
                    .setTitle("Audium ${release.version}")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            )
            state = State.Downloading(release, 0f)
            while (true) {
                delay(500)
                val (status, fraction) = withContext(Dispatchers.IO) {
                    dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                        if (!c.moveToFirst()) return@use DownloadManager.STATUS_FAILED to 0f
                        val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val soFar = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        st to (if (total > 0) soFar.toFloat() / total else 0f)
                    } ?: (DownloadManager.STATUS_FAILED to 0f)
                }
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> break
                    DownloadManager.STATUS_FAILED -> {
                        dm.remove(id)
                        state = State.Failed("The download didn't finish. Check your connection and try again.")
                        return
                    }
                    else -> state = State.Downloading(release, fraction)
                }
            }
        }
        state = State.Available(release)
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", target)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun dismiss(release: Release) { Prefs.skippedUpdate = release.version }
}
