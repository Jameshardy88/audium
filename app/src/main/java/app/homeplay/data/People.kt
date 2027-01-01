package app.homeplay.data

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import app.homeplay.MainActivity
import app.homeplay.playback.Playback
import app.homeplay.playback.PlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Someone who uses Audium on this phone. The first person has an empty id: they keep the app's original storage. */
data class Person(val id: String, val name: String, val kid: Boolean = false)

/**
 * The people sharing this phone. Everyone has their own settings, logins, downloads, places and history,
 * because each person's files live in their own folder (see [PersonStorage]). Switching restarts Audium,
 * so nothing of one person's can still be in memory when the next one starts.
 */
object People {
    private const val FILE = "people"
    /** Storage before it's been pointed at one person. */
    private lateinit var raw: Context
    private val sp: SharedPreferences get() = raw.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Whose storage this run of the app uses. Only changes when Audium restarts. */
    @Volatile var activeId: String = ""
        private set
    private var justSwitched = false

    /** A child's profile is in use: only their own books and music, and a PIN to leave. Fixed until Audium restarts. */
    @Volatile var kidsMode: Boolean = false
        private set

    /** Called before anything else in the app, with storage not yet pointed at anyone. */
    fun attach(base: Context) {
        raw = base
        activeId = sp.getString("current", "").orEmpty().takeIf { id -> id.isEmpty() || added().any { it.id == id } }.orEmpty()
        kidsMode = added().any { it.id == activeId && it.kid }
        justSwitched = sp.getBoolean("switched", false)
    }

    /** True once, the first time Audium starts after a switch. */
    fun takeSwitched(): Boolean = justSwitched.also {
        if (it) { justSwitched = false; sp.edit().remove("switched").apply() }
    }

    private fun added(): List<Person> = runCatching {
        JSONArray(sp.getString("list", "[]")).objects().map { Person(it.str("id"), it.str("name"), it.optBoolean("kid")) }.filter { it.id.isNotEmpty() }
    }.getOrDefault(emptyList())

    private fun save(list: List<Person>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("kid", it.kid)) }
        sp.edit().putString("list", a.toString()).commit()
    }

    fun all(): List<Person> {
        val first = raw.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val name = first.getString("absUser", "").orEmpty().ifEmpty { first.getString("ndUser", "").orEmpty() }
        return listOf(Person("", tidy(name).ifEmpty { "Me" })) + added()
    }

    fun active(): Person = all().firstOrNull { it.id == activeId } ?: all().first()

    private fun tidy(name: String) = name.trim().replaceFirstChar { it.uppercase() }

    // ---------- Adding and removing

    /** What the servers said about a new person's login. An empty message means it worked; null means that server isn't set up. */
    data class Check(val books: String?, val music: String?, val musicFolders: List<String> = emptyList()) {
        val ok get() = books == "" || music == ""
    }

    /** Tries a name and password on both servers, without touching the login in use now. */
    suspend fun check(user: String, pass: String): Check = withContext(Dispatchers.IO) {
        var folders = emptyList<String>()
        val books = if (Prefs.absUrl.isEmpty()) null else answer { tryBooks(user, pass) }
        val music = if (Prefs.ndUrl.isEmpty()) null else answer { folders = tryMusic(user, pass) }
        Check(books, music, folders)
    }

    private fun answer(f: () -> Unit): String = try { f(); "" } catch (e: Exception) { e.message?.ifEmpty { null } ?: "No answer" }

    // Its own connection, so the login of whoever is using Audium now is never added to these.
    private val client by lazy { OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build() }

    private fun tryBooks(user: String, pass: String) {
        val body = JSONObject().put("username", user).put("password", pass).toString().toRequestBody("application/json".toMediaType())
        client.newCall(Request.Builder().url("${Prefs.absUrl}/login").post(body).build()).execute().use { r ->
            if (r.code == 401) throw IOException("Wrong name or password")
            if (!r.isSuccessful) throw IOException("Server error ${r.code}")
        }
    }

    private fun tryMusic(user: String, pass: String): List<String> {
        val salt = UUID.randomUUID().toString().take(12)
        val token = MessageDigest.getInstance("MD5").digest((pass + salt).toByteArray()).joinToString("") { "%02x".format(it) }
        val url = "${Prefs.ndUrl}/rest/getMusicFolders?u=${URLEncoder.encode(user, "UTF-8")}&t=$token&s=$salt&v=1.16.1&c=Audium&f=json"
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Server error ${r.code}")
            val res = JSONObject(r.body!!.string()).getJSONObject("subsonic-response")
            if (res.str("status") != "ok") {
                val err = res.optJSONObject("error")
                throw IOException(if (err?.optInt("code") == 40) "Wrong name or password" else err?.str("message") ?: "Server error")
            }
            return res.optJSONObject("musicFolders")?.optJSONArray("musicFolder")?.objects()?.map { it.str("id") }.orEmpty()
        }
    }

    /**
     * Adds someone, using the same servers as whoever is here now. Only servers that accepted the login are set up.
     * Lidarr is never copied: its key can change the whole music library.
     */
    fun add(user: String, pass: String, check: Check): Person {
        val p = Person(UUID.randomUUID().toString().take(8), tidy(user))
        val e = raw.getSharedPreferences(prefsName(p.id), Context.MODE_PRIVATE).edit()
        if (check.books == "") {
            e.putString("absUrl", Prefs.absUrl).putString("absUser", user.trim()).putString("absPass", pass.trim()).putString("castAbsUrl", Prefs.castAbsUrl)
        }
        if (check.music == "") {
            e.putString("ndUrl", Prefs.ndUrl).putString("ndUser", user.trim()).putString("ndPass", pass.trim()).putString("castNdUrl", Prefs.castNdUrl)
            // Keeps Discover's trial songs out of their music too, if they're allowed to see the main library.
            if (Prefs.ndMainFolder in check.musicFolders) e.putString("ndMainFolder", Prefs.ndMainFolder)
        }
        e.putInt("themeMode", Prefs.themeMode).putBoolean("batteryCardDone", Prefs.batteryCardDone)
        e.commit()
        save(added() + p)
        return p
    }

    /** Takes someone off this phone, with their downloads and settings. Their accounts on the servers aren't touched. */
    fun remove(p: Person) {
        if (p.id.isEmpty() || p.id == activeId) return
        save(added().filterNot { it.id == p.id })
        raw.deleteSharedPreferences(prefsName(p.id))
        raw.deleteDatabase(dbName(p.id))
        folder(raw.filesDir, p.id).deleteRecursively()
        raw.getExternalFilesDir(null)?.let { folder(it, p.id).deleteRecursively() }
    }

    // ---------- Kids mode. Kept here rather than in the child's own settings, so nothing in their profile can change it.

    /** Only from a grown-up's profile, and not for the first person, whose phone it is. */
    fun setKid(p: Person, on: Boolean) {
        if (kidsMode || p.id.isEmpty() || p.id == activeId || (on && !hasPin)) return
        save(added().map { if (it.id == p.id) it.copy(kid = on) else it })
    }

    val hasPin: Boolean get() = sp.contains("pin")

    fun setPin(pin: String) {
        if (kidsMode) return
        val salt = UUID.randomUUID().toString()
        sp.edit().putString("pinSalt", salt).putString("pin", hash(pin, salt)).remove("pinMisses").remove("pinWait").commit()
    }

    private fun hash(pin: String, salt: String) =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    /** Children can move between each other's profiles, but need the PIN to reach a grown-up's. */
    fun needsPin(to: Person) = kidsMode && !to.kid

    /** Seconds until another guess is allowed. Every fifth miss means a minute's wait, so it can't just be guessed. */
    fun pinWait(now: Long = System.currentTimeMillis()): Int {
        val left = sp.getLong("pinWait", 0L) - now
        // A clock that has been changed shouldn't lock anyone out for longer than the wait itself.
        return if (left <= 0) 0 else ((left.coerceAtMost(60_000) + 999) / 1000).toInt()
    }

    /** True for the PIN, or for the password of the first person, in case the PIN is forgotten. */
    fun unlock(typed: String, now: Long = System.currentTimeMillis()): Boolean {
        if (pinWait(now) > 0) return false
        val first = raw.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val passwords = listOf("absPass", "ndPass").map { first.getString(it, "").orEmpty() }.filter { it.isNotEmpty() }
        val ok = hash(typed, sp.getString("pinSalt", "").orEmpty()) == sp.getString("pin", null) || typed in passwords
        val misses = if (ok) 0 else sp.getInt("pinMisses", 0) + 1
        sp.edit().putInt("pinMisses", misses).apply { if (!ok && misses % 5 == 0) putLong("pinWait", now + 60_000) }.commit()
        return ok
    }

    // ---------- Switching

    suspend fun switchTo(ctx: Context, p: Person) {
        if (p.id == activeId) return
        EventLog.add("Switching person")
        // Pausing saves the place on the phone and sends it to the server; give that a moment to finish.
        val playing = withContext(Dispatchers.Main) { Playback.controller?.let { c -> c.playWhenReady.also { c.pause() } } ?: false }
        delay(if (playing) 1500 else 200)
        withContext(Dispatchers.Main) {
            Playback.disconnect()
            ctx.stopService(Intent(ctx, PlaybackService::class.java))
        }
        delay(300)
        Prefs.flush()
        sp.edit().putString("current", p.id).putBoolean("switched", true).commit()
        withContext(Dispatchers.Main) {
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    // ---------- Where each person's things are kept

    internal const val PREFS = "homeplay"
    internal const val DB = "listening.db"
    internal fun prefsName(id: String) = if (id.isEmpty()) PREFS else "$PREFS-$id"
    internal fun dbName(id: String) = if (id.isEmpty()) DB else "listening-$id.db"
    internal fun folder(root: File, id: String) = if (id.isEmpty()) root else File(root, "people/$id").apply { mkdirs() }

    /** Shared by everyone: the store of songs and book parts fetched ahead, so four people don't need four of them. */
    fun sharedFiles(): File = raw.filesDir
}

/** Points the app's storage at the person using it. Used by every part of Audium that saves something. */
class PersonStorage(base: Context) : ContextWrapper(base) {
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
        super.getSharedPreferences(if (name == People.PREFS) People.prefsName(People.activeId) else name, mode)

    override fun getFilesDir(): File = People.folder(super.getFilesDir(), People.activeId)
    override fun getExternalFilesDir(type: String?): File? = super.getExternalFilesDir(null)?.let { inside(it, type) }
    override fun getExternalFilesDirs(type: String?): Array<File?> =
        super.getExternalFilesDirs(null).map { f: File? -> f?.let { inside(it, type) } }.toTypedArray()

    private fun inside(root: File, type: String?): File {
        val mine = People.folder(root, People.activeId)
        return if (type == null) mine else File(mine, type).apply { mkdirs() }
    }

    private fun db(name: String?) = if (name == People.DB) People.dbName(People.activeId) else name
    override fun getDatabasePath(name: String?): File = super.getDatabasePath(db(name))
    override fun openOrCreateDatabase(name: String?, mode: Int, factory: SQLiteDatabase.CursorFactory?): SQLiteDatabase =
        super.openOrCreateDatabase(db(name), mode, factory)
    override fun openOrCreateDatabase(name: String?, mode: Int, factory: SQLiteDatabase.CursorFactory?, errorHandler: DatabaseErrorHandler?): SQLiteDatabase =
        super.openOrCreateDatabase(db(name), mode, factory, errorHandler)
}
