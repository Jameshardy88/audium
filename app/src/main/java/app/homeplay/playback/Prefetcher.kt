package app.homeplay.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import app.homeplay.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.InterruptedIOException
import java.util.Collections

/**
 * Downloads the rest of the current song and the next few songs in the queue onto
 * the phone while there is signal, so playback carries on through dead zones.
 * For books and podcasts it fetches the current file (from where you are first) and the next one.
 * If the signal drops mid-download it tries again every 30 seconds.
 */
class Prefetcher(
    private val player: Player,
    private val factory: CacheDataSource.Factory,
    private val scope: CoroutineScope,
) : Player.Listener {

    private var job: Job? = null
    private var targetIds: List<String> = emptyList()
    private val writers = Collections.synchronizedList(mutableListOf<CacheWriter>())

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = schedule()
    override fun onTimelineChanged(timeline: Timeline, reason: Int) = schedule()
    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = schedule()

    /** Call on the main thread. */
    fun schedule() {
        val targets = upcoming()
        val ids = targets.map { it.mediaId }
        if (ids == targetIds && job?.isActive == true) return
        cancel()
        targetIds = ids
        if (targets.isEmpty()) return

        // How far into the current file we are, so a long book saves ahead from here first.
        val duration = player.duration
        val fraction = if (duration > 0) (player.currentPosition.toDouble() / duration).coerceIn(0.0, 1.0) else 0.0

        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                var failed = false
                for ((n, item) in targets.withIndex()) {
                    if (!isActive) return@launch
                    val config = item.localConfiguration ?: continue
                    val scheme = config.uri.scheme
                    if (scheme != "http" && scheme != "https") continue // already a file on the phone
                    val key = config.customCacheKey ?: config.uri.toString()
                    val length = runCatching {
                        androidx.media3.datasource.cache.ContentMetadata.getContentLength(factory.cache!!.getContentMetadata(key))
                    }.getOrDefault(-1L)
                    if (n == 0 && fraction > 0.02 && length > 0) {
                        // Save from just before where you are to the end, before filling in the start.
                        val from = (length * fraction).toLong() - 2_000_000L
                        if (from > 0) {
                            val ahead = CacheWriter(factory.createDataSourceForDownloading(), DataSpec.Builder().setUri(config.uri).setKey(config.customCacheKey).setPosition(from).build(), null, null)
                            writers.add(ahead)
                            try { ahead.cache() } catch (e: InterruptedIOException) { return@launch } catch (e: Exception) { failed = true } finally { writers.remove(ahead) }
                            if (failed) continue
                        }
                    }
                    val spec = DataSpec.Builder()
                        .setUri(config.uri)
                        .setKey(config.customCacheKey)
                        .build()
                    val writer = CacheWriter(factory.createDataSourceForDownloading(), spec, null, null)
                    writers.add(writer)
                    try {
                        writer.cache()
                    } catch (e: InterruptedIOException) {
                        return@launch // cancelled because the queue changed
                    } catch (e: Exception) {
                        failed = true // probably no signal; move on and retry later
                    } finally {
                        writers.remove(writer)
                    }
                }
                if (!failed) break
                delay(30_000)
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        synchronized(writers) { writers.forEach { it.cancel() } }
    }

    private fun upcoming(): List<MediaItem> {
        val count = player.mediaItemCount
        if (count == 0) return emptyList()
        val timeline = player.currentTimeline
        var index = player.currentMediaItemIndex
        if (index !in 0 until count) return emptyList()

        val result = mutableListOf(player.getMediaItemAt(index))
        if (timeline.windowCount != count) return result

        val kind = result[0].mediaMetadata.extras?.getString(Items.KIND)
        if (kind == "radio") return emptyList() // live, nothing to save ahead
        val ahead = if (kind == null || kind == "music") Prefs.prefetchCount else 1
        for (i in 0 until ahead) {
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (index == C.INDEX_UNSET) break
            result += player.getMediaItemAt(index)
        }
        return result
    }
}
