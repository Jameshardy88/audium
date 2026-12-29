package app.homeplay.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Keeps audiobooks and podcast episodes on the phone so they play with no signal.
 * Uses Android's built-in download manager, which carries on in the background
 * and shows progress in the notification shade.
 */
object Downloads {
    data class DlFile(val ino: String, val ext: String, val title: String)

    sealed interface DlState {
        data object None : DlState
        data class Active(val fraction: Float) : DlState
        data object Done : DlState
    }

    data class Summary(val done: Int, val total: Int, val active: Boolean, val fraction: Float) {
        val complete get() = total > 0 && done == total
    }

    private fun root(ctx: Context) = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "abs")
    private fun itemDir(ctx: Context, itemId: String) = File(root(ctx), itemId)
    fun file(ctx: Context, itemId: String, ino: String, ext: String) = File(itemDir(ctx, itemId), "$ino.$ext")
    private fun key(itemId: String, ino: String) = "$itemId/$ino"

    fun state(ctx: Context, itemId: String, ino: String, ext: String): DlState {
        val key = key(itemId, ino)
        val f = file(ctx, itemId, ino, ext)
        val id = Prefs.downloadId(key)
        if (id < 0) return if (f.exists() && f.length() > 0) DlState.Done else DlState.None

        val dm = ctx.getSystemService(DownloadManager::class.java)
        dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (c.moveToFirst()) {
                when (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        Prefs.clearDownloadId(key)
                        return DlState.Done
                    }
                    DownloadManager.STATUS_FAILED -> {
                        Prefs.clearDownloadId(key)
                        dm.remove(id)
                        f.delete()
                        return DlState.None
                    }
                    else -> {
                        val soFar = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        return DlState.Active(if (total > 0) soFar.toFloat() / total else 0f)
                    }
                }
            }
        }
        Prefs.clearDownloadId(key)
        return if (f.exists() && f.length() > 0) DlState.Done else DlState.None
    }

    fun isOnPhone(ctx: Context, itemId: String, ino: String, ext: String) =
        state(ctx, itemId, ino, ext) == DlState.Done

    fun summary(ctx: Context, itemId: String, files: List<DlFile>): Summary {
        var done = 0
        var active = false
        var fractionSum = 0f
        for (f in files) {
            when (val s = state(ctx, itemId, f.ino, f.ext)) {
                DlState.Done -> { done++; fractionSum += 1f }
                is DlState.Active -> { active = true; fractionSum += s.fraction }
                DlState.None -> {}
            }
        }
        return Summary(done, files.size, active, if (files.isEmpty()) 0f else fractionSum / files.size)
    }

    suspend fun download(ctx: Context, itemId: String, files: List<DlFile>, wifiOnly: Boolean = false) = withContext(Dispatchers.IO) {
        Abs.loginBlocking() // fresh login so the download manager has a working token
        val dm = ctx.getSystemService(DownloadManager::class.java)
        for (f in files) {
            if (state(ctx, itemId, f.ino, f.ext) != DlState.None) continue
            val target = file(ctx, itemId, f.ino, f.ext)
            target.parentFile?.mkdirs()
            target.delete()
            val req = DownloadManager.Request(Uri.parse(Abs.fileUrl(itemId, f.ino)))
                .addRequestHeader("Authorization", "Bearer ${Prefs.absToken}")
                .setDestinationUri(Uri.fromFile(target))
                .setTitle(f.title)
                .setDescription("Audium")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .apply { if (wifiOnly) setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI) }
            Prefs.setDownloadId(key(itemId, f.ino), dm.enqueue(req))
        }
    }

    fun deleteFile(ctx: Context, itemId: String, ino: String, ext: String) {
        val key = key(itemId, ino)
        val id = Prefs.downloadId(key)
        if (id >= 0) ctx.getSystemService(DownloadManager::class.java).remove(id)
        Prefs.clearDownloadId(key)
        file(ctx, itemId, ino, ext).delete()
    }

    fun deleteItem(ctx: Context, itemId: String) {
        val dir = itemDir(ctx, itemId)
        val dm = ctx.getSystemService(DownloadManager::class.java)
        dir.listFiles().orEmpty().forEach { f ->
            val key = key(itemId, f.nameWithoutExtension)
            val id = Prefs.downloadId(key)
            if (id >= 0) dm.remove(id)
            Prefs.clearDownloadId(key)
        }
        dir.deleteRecursively()
    }

    /** Each book or show on the phone: its details, how many files and how much space. */
    fun onPhone(ctx: Context): List<Triple<AbsItem, Int, Long>> =
        root(ctx).listFiles().orEmpty()
            .filter { it.isDirectory && it.listFiles().orEmpty().isNotEmpty() }
            .mapNotNull { dir ->
                val item = loadMeta(ctx, dir.name)?.let(Abs::parseSummary) ?: return@mapNotNull null
                val files = dir.listFiles().orEmpty().filter { it.isFile }
                Triple(item, files.size, files.sumOf { it.length() })
            }

    /** Books and podcasts that have at least one file on the phone. */
    fun downloadedItems(ctx: Context): List<AbsItem> =
        root(ctx).listFiles().orEmpty()
            .filter { it.isDirectory && it.listFiles().orEmpty().isNotEmpty() }
            .mapNotNull { dir -> loadMeta(ctx, dir.name)?.let(Abs::parseSummary) }

    private fun metaFile(ctx: Context, itemId: String) =
        File(File(ctx.filesDir, "meta").apply { mkdirs() }, "$itemId.json")

    fun saveMeta(ctx: Context, itemId: String, json: JSONObject) {
        runCatching { metaFile(ctx, itemId).writeText(json.toString()) }
    }

    fun loadMeta(ctx: Context, itemId: String): JSONObject? {
        val f = metaFile(ctx, itemId)
        if (!f.exists()) return null
        return runCatching { JSONObject(f.readText()) }.getOrNull()
    }

    /**
     * Removes finished books and played episodes from the phone (if those settings are on),
     * including ones finished in another app. Skips whatever is playing now.
     */
    fun cleanUpFinished(ctx: Context, progress: Map<String, ServerProgress>, playingItemId: String?) {
        if (!Prefs.autoDeleteBooks && !Prefs.autoDeleteEpisodes) return
        root(ctx).listFiles().orEmpty().filter { it.isDirectory }.forEach { dir ->
            val itemId = dir.name
            if (itemId == playingItemId) return@forEach
            val meta = loadMeta(ctx, itemId) ?: return@forEach
            val podcast = meta.optString("mediaType") == "podcast"
            if (!podcast) {
                if (Prefs.autoDeleteBooks && progress[Abs.progressKey(itemId, null)]?.isFinished == true) deleteItem(ctx, itemId)
                return@forEach
            }
            if (!Prefs.autoDeleteEpisodes) return@forEach
            val eps = meta.optJSONObject("media")?.optJSONArray("episodes") ?: return@forEach
            for (i in 0 until eps.length()) {
                val ep = eps.getJSONObject(i)
                val ino = ep.optJSONObject("audioFile")?.optString("ino").orEmpty()
                if (ino.isEmpty()) continue
                if (progress[Abs.progressKey(itemId, ep.optString("id"))]?.isFinished != true) continue
                dir.listFiles().orEmpty().filter { it.nameWithoutExtension == ino }.forEach { f -> deleteFile(ctx, itemId, ino, f.extension) }
            }
        }
    }
}
