package app.homeplay.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.homeplay.data.Downloads.DlFile
import java.util.concurrent.TimeUnit

/**
 * While the phone is charging on Wi-Fi (usually overnight), saves to the phone:
 * the books you're listening to, the next book in a series you're nearly done with,
 * and your newest unplayed podcast episodes. Then the car never has to stream.
 */
class OvernightDownloads(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!Prefs.overnightDownloads || !Prefs.absConfigured) return Result.success()
        val ctx = applicationContext
        return try {
            val progress = Abs.refreshProgress()
            val inProgress = Abs.itemsInProgress()

            // Books you're listening to (the two most recent), and what comes next in their series.
            val books = inProgress.filter { !it.isPodcast }.take(2)
            val wanted = books.toMutableList()
            for (b in books) {
                val p = progress[Abs.progressKey(b.id, null)]?.progress ?: 0.0
                if (p >= 0.75) Abs.nextInSeries(ctx, b.id)?.let { wanted += it }
            }
            for (b in wanted.distinctBy { it.id }) {
                val d = Abs.detail(ctx, b.id)
                Downloads.download(ctx, b.id, d.tracks.map { DlFile(it.ino, it.ext, d.item.title) }, wifiOnly = true)
            }

            // The newest unplayed episodes (up to 5) from your podcast libraries.
            val podcastLibs = if (People.kidsMode) emptyList() else runCatching { Abs.libraries("podcast") }.getOrDefault(emptyList())
            val episodes = podcastLibs.flatMap { runCatching { Abs.recentEpisodes(it.id) }.getOrDefault(emptyList()) }
                .filter { progress[Abs.progressKey(it.item.id, it.episode.id)]?.isFinished != true }
                .sortedByDescending { it.episode.publishedAt }
                .take(5)
            for (e in episodes) {
                runCatching { Abs.detail(ctx, e.item.id) } // keeps the show's details on the phone for offline use
                Downloads.download(ctx, e.item.id, listOf(DlFile(e.episode.ino, e.episode.ext, e.episode.title)), wifiOnly = true)
            }

            // The whole library list, for browsing with no signal (about once a day).
            if (System.currentTimeMillis() - Prefs.lastSnapshot > 20 * 3_600_000L) LibrarySnapshot.run(ctx)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val NAME = "overnight-downloads"

        fun schedule(ctx: Context) {
            val wm = WorkManager.getInstance(ctx)
            if (!Prefs.overnightDownloads) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val req = PeriodicWorkRequestBuilder<OvernightDownloads>(8, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresCharging(true)
                        .build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
