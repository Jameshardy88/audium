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
            File(context.applicationContext.filesDir, "media-cache"),
            LeastRecentlyUsedCacheEvictor(MAX_BYTES),
            StandaloneDatabaseProvider(context.applicationContext),
        ).also { cache = it }
    }

    fun dataSourceFactory(context: Context): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(get(context))
            .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(Net.client))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
}
