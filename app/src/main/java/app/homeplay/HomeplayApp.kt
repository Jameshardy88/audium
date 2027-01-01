package app.homeplay

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import app.homeplay.data.Net
import app.homeplay.data.People
import app.homeplay.data.PersonStorage
import app.homeplay.data.Prefs
import coil.ImageLoader
import coil.ImageLoaderFactory
import java.io.File

class HomeplayApp : Application(), ImageLoaderFactory {
    // Android needs the app's own base context left as it is (wrapping it crashes the widget), so the
    // storage calls are passed on from here instead.
    private lateinit var storage: PersonStorage

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        People.attach(base)
        storage = PersonStorage(base)
    }

    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = storage.getSharedPreferences(name, mode)
    override fun getFilesDir(): File = storage.filesDir
    override fun getExternalFilesDir(type: String?): File? = storage.getExternalFilesDir(type)
    override fun getExternalFilesDirs(type: String?): Array<File?> = storage.getExternalFilesDirs(type)
    override fun getDatabasePath(name: String?): File = storage.getDatabasePath(name)
    override fun openOrCreateDatabase(name: String?, mode: Int, factory: SQLiteDatabase.CursorFactory?): SQLiteDatabase =
        storage.openOrCreateDatabase(name, mode, factory)
    override fun openOrCreateDatabase(name: String?, mode: Int, factory: SQLiteDatabase.CursorFactory?, errorHandler: DatabaseErrorHandler?): SQLiteDatabase =
        storage.openOrCreateDatabase(name, mode, factory, errorHandler)

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        app.homeplay.data.EventLog.init(this)
        app.homeplay.data.EventLog.watchCrashes()
        app.homeplay.data.PinnedMusic.syncSoon(this)
        runCatching { app.homeplay.data.OvernightDownloads.schedule(this) }
        runCatching { app.homeplay.data.Discover.schedule(this) }
        // The widget should show what this person was playing, not the last one.
        if (People.takeSwitched()) runCatching { app.homeplay.playback.PlayerWidget.refresh(this) }
    }

    /** Cover art goes through the same connection (and Audiobookshelf login) as everything else. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(Net.client)
            .crossfade(true)
            .build()
}
