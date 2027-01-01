package app.homeplay.playback

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import app.homeplay.data.Net
import java.io.File

/**
 * Space on the phone for songs and book parts fetched ahead of time.
 * When it is full, the oldest unused files are removed automatically.
 */
object AppCache {
    private const val MAX_BYTES = 3L * 1024 * 1024 * 1024 // 3 GB

    @Volatile
    private var cache: SimpleCache? = null

    fun get(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(app.homeplay.data.People.sharedFiles(), "media-cache"),
            LeastRecentlyUsedCacheEvictor(MAX_BYTES),
            StandaloneDatabaseProvider(context.applicationContext),
        ).also { cache = it }
    }

    /** Space used by songs and book parts saved ahead. */
    fun usedBytes(context: Context): Long = runCatching { get(context).cacheSpace }.getOrDefault(0L)

    /** Empties the saved-ahead space. It refills as you play. */
    fun clear(context: Context) {
        val c = get(context)
        runCatching { c.keys.toList().forEach { c.removeResource(it) } }
    }

    fun dataSourceFactory(context: Context): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(get(context))
            // The cache remembers songs by their normal link, so a song saved on Wi-Fi is still used
            // on mobile data. Only songs fetched on mobile data come at the lower quality.
            .setUpstreamDataSourceFactory(
                androidx.media3.datasource.ResolvingDataSource.Factory(OkHttpDataSource.Factory(Net.client)) { spec ->
                    val q = MobileQuality.adjust(context, spec.uri)
                    if (q == spec.uri) spec else spec.withUri(q)
                }
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
}
