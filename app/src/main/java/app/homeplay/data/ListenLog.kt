package app.homeplay.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

/** One stretch of listening to one thing, recorded on the phone. */
data class Play(
    val id: String,
    val kind: String,        // book, podcast, music, radio
    val item: String,        // book, show, song or station id
    val episode: String,
    val title: String,
    val creator: String,     // author, artist, show or station
    val collection: String,  // series, album or show
    val genres: List<String>,
    val narrator: String,
    val started: Long,
    val updated: Long,
    val seconds: Double,
    val startPos: Double,
    val endPos: Double,
    val duration: Double,
    val synced: Int,
)

/**
 * Everything played in Audium, kept on the phone for listening stats. Book and podcast
 * listening is also sent to Audiobookshelf, so its own stats include it.
 */
object ListenLog {
    private class Db(ctx: Context) : SQLiteOpenHelper(ctx, "listening.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE plays(
                    id TEXT PRIMARY KEY, kind TEXT, item TEXT, episode TEXT, title TEXT, creator TEXT,
                    collection TEXT, genres TEXT, narrator TEXT, started INTEGER, updated INTEGER,
                    seconds REAL, startPos REAL, endPos REAL, duration REAL, synced INTEGER DEFAULT 0)"""
            )
            db.execSQL("CREATE INDEX plays_started ON plays(started)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    }

    @Volatile private var db: Db? = null
    private fun db(): SQLiteDatabase = (db ?: synchronized(this) { db ?: Db(Prefs.app).also { db = it } }).writableDatabase

    /** Starts a new listening record and returns its id. */
    fun start(
        kind: String, item: String, episode: String, title: String, creator: String, collection: String,
        genres: List<String>, narrator: String, startPos: Double, duration: Double,
    ): String {
        val id = "audium-" + UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val v = ContentValues().apply {
            put("id", id); put("kind", kind); put("item", item); put("episode", episode); put("title", title)
            put("creator", creator); put("collection", collection); put("genres", genres.joinToString("|"))
            put("narrator", narrator); put("started", now); put("updated", now); put("seconds", 0.0)
            put("startPos", startPos); put("endPos", startPos); put("duration", duration); put("synced", 0)
        }
        runCatching { db().insert("plays", null, v) }
        return id
    }

    fun addTime(id: String, seconds: Double, endPos: Double) {
        runCatching {
            db().execSQL(
                "UPDATE plays SET seconds = seconds + ?, endPos = ?, updated = ? WHERE id = ?",
                arrayOf(seconds, endPos, System.currentTimeMillis(), id),
            )
        }
    }

    /** Fills in a title that arrived later, such as the song name from a radio station. */
    fun setTitle(id: String, title: String) {
        runCatching { db().execSQL("UPDATE plays SET title = ? WHERE id = ?", arrayOf(title, id)) }
    }

    fun all(): List<Play> = query("seconds >= 5", emptyArray())

    /** Book and podcast listening not yet sent to Audiobookshelf. */
    fun unsynced(before: Long): List<Play> =
        query("kind IN ('book','podcast') AND seconds >= 20 AND synced <= 0 AND synced > -5 AND updated < ?", arrayOf(before.toString()))

    fun markSynced(id: String, ok: Boolean) {
        runCatching {
            if (ok) db().execSQL("UPDATE plays SET synced = 1 WHERE id = ?", arrayOf(id))
            else db().execSQL("UPDATE plays SET synced = synced - 1 WHERE id = ?", arrayOf(id))
        }
    }

    private fun query(where: String, args: Array<String>): List<Play> = runCatching {
        db().rawQuery("SELECT * FROM plays WHERE $where ORDER BY started", args).use { c ->
            val out = ArrayList<Play>(c.count)
            fun s(n: String) = c.getString(c.getColumnIndexOrThrow(n)) ?: ""
            fun l(n: String) = c.getLong(c.getColumnIndexOrThrow(n))
            fun d(n: String) = c.getDouble(c.getColumnIndexOrThrow(n))
            while (c.moveToNext()) {
                out += Play(
                    s("id"), s("kind"), s("item"), s("episode"), s("title"), s("creator"), s("collection"),
                    s("genres").split("|").filter { it.isNotBlank() }, s("narrator"), l("started"), l("updated"),
                    d("seconds"), d("startPos"), d("endPos"), d("duration"), c.getInt(c.getColumnIndexOrThrow("synced")),
                )
            }
            out
        }
    }.getOrDefault(emptyList())
}
