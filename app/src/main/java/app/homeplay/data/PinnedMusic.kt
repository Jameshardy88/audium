package app.homeplay.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Playlists and albums you choose to keep on the phone. Their songs are downloaded in full
 * (separately from the automatic look-ahead, so they are never cleared out) and stay in step
 * with the server: songs added to a kept playlist download, removed ones are deleted.
 */
object PinnedMusic {
    private val lock = Mutex()
    private var job: Job? = null

    private fun dir(ctx: Context) = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "music").apply { mkdirs() }
    fun file(ctx: Context, songId: String) = File(dir(ctx), songId.replace('/', '_'))
    private fun key(songId: String) = "music/$songId"

    fun isPinned(key: String) = key in Prefs.pins

    /** True once the whole song is saved (not while still downloading). */
    fun isOnPhone(ctx: Context, songId: String): Boolean {
        val f = file(ctx, songId)
        val id = Prefs.downloadId(key(songId))
        if (id < 0) return f.exists() && f.length() > 0
        val dm = ctx.getSystemService(DownloadManager::class.java)
        dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (c.moveToFirst()) {
                when (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                    DownloadManager.STATUS_SUCCESSFUL -> { Prefs.clearDownloadId(key(songId)); return true }
                    DownloadManager.STATUS_FAILED -> { Prefs.clearDownloadId(key(songId)); dm.remove(id); f.delete(); return false }
                    else -> return false
                }
            }
        }
        Prefs.clearDownloadId(key(songId))
        return f.exists() && f.length() > 0
    }

    private fun isDownloading(songId: String) = Prefs.downloadId(key(songId)) >= 0

    fun setPinned(ctx: Context, key: String, on: Boolean) {
        Prefs.pins = if (on) Prefs.pins + key else Prefs.pins - key
        syncSoon(ctx)
    }

    fun syncSoon(ctx: Context) {
        val app = ctx.applicationContext
        val previous = job
        job = AppScope.launch {
            previous?.join()
            runCatching { sync(app) }
        }
    }

    private suspend fun songsFor(key: String): List<Song>? = runCatching {
        val (type, id) = key.split(":", limit = 2)
        when (type) {
            "playlist" -> Navidrome.playlistSongs(id)
            "album" -> Navidrome.album(id).second
            else -> emptyList()
        }
    }.getOrNull()

    /** Downloads anything missing and removes songs no longer in any kept playlist or album. */
    suspend fun sync(ctx: Context) = lock.withLock {
        if (!Prefs.ndConfigured) return@withLock
        val wanted = mutableSetOf<String>()
        for (pin in Prefs.pins) {
            // If the server can't be reached, keep everything we already have.
            val songs = songsFor(pin) ?: return@withLock
            songs.forEach { wanted += it.id }
        }
        val dm = ctx.getSystemService(DownloadManager::class.java)
        for (id in wanted) {
            if (isOnPhone(ctx, id) || isDownloading(id)) continue
            val req = DownloadManager.Request(Uri.parse(Navidrome.streamUrl(id)))
                .setTitle("Audium music")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setAllowedOverMetered(Prefs.pinOnMobile)
                .setDestinationUri(Uri.fromFile(file(ctx, id)))
            Prefs.setDownloadId(key(id), dm.enqueue(req))
        }
        dir(ctx).listFiles()?.forEach { f ->
            if (f.name !in wanted) {
                val dl = Prefs.downloadId(key(f.name))
                if (dl >= 0) { dm.remove(dl); Prefs.clearDownloadId(key(f.name)) }
                f.delete()
            }
        }
    }

    /** Songs kept on the phone and the space they take. */
    fun usage(ctx: Context): Pair<Int, Long> {
        val files = dir(ctx).listFiles().orEmpty().filter { it.isFile && it.length() > 0 }
        return files.size to files.sumOf { it.length() }
    }

    /** Stops keeping every playlist and album, and removes their songs from the phone. */
    fun removeAll(ctx: Context) {
        Prefs.pins = emptySet()
        val dm = ctx.getSystemService(DownloadManager::class.java)
        dir(ctx).listFiles()?.forEach { f ->
            val dl = Prefs.downloadId(key(f.name))
            if (dl >= 0) { dm.remove(dl); Prefs.clearDownloadId(key(f.name)) }
            f.delete()
        }
    }

    data class Status(val onPhone: Int, val total: Int)

    fun status(ctx: Context, songs: List<Song>) = Status(songs.count { isOnPhone(ctx, it.id) }, songs.size)
}
