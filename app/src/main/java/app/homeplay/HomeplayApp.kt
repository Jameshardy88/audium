package app.homeplay

import android.app.Application
import app.homeplay.data.Net
import app.homeplay.data.Prefs
import coil.ImageLoader
import coil.ImageLoaderFactory

class HomeplayApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        app.homeplay.data.EventLog.init(this)
        app.homeplay.data.EventLog.watchCrashes()
        app.homeplay.data.PinnedMusic.syncSoon(this)
        runCatching { app.homeplay.data.OvernightDownloads.schedule(this) }
        runCatching { app.homeplay.data.Discover.schedule(this) }
    }

    /** Cover art goes through the same connection (and Audiobookshelf login) as everything else. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(Net.client)
            .crossfade(true)
            .build()
}
