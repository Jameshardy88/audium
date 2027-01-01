package app.homeplay.data

import android.content.Context
import android.content.SharedPreferences
import java.security.SecureRandom

/** Small settings store. Everything lives on the phone only. */
object Prefs {
    private lateinit var sp: SharedPreferences
    lateinit var app: Context
        private set

    fun init(context: Context) {
        app = context.applicationContext
        sp = context.getSharedPreferences("homeplay", Context.MODE_PRIVATE)
    }

    private fun bool(key: String, default: Boolean) = sp.getBoolean(key, default)
    private fun putBool(key: String, v: Boolean) = sp.edit().putBoolean(key, v).apply()

    /** Makes sure every change so far is really on the phone. Used just before Audium restarts. */
    fun flush() { sp.edit().commit() }

    private fun str(key: String): String = sp.getString(key, "") ?: ""
    private fun put(key: String, value: String) = sp.edit().putString(key, value).apply()

    /** Accepts "nas:13378" or "http://nas:13378/" and stores "http://nas:13378". */
    fun normalizeUrl(raw: String): String {
        val t = raw.trim().trimEnd('/')
        if (t.isEmpty()) return t
        return if (t.startsWith("http://") || t.startsWith("https://")) t else "http://$t"
    }

    var absUrl: String
        get() = str("absUrl")
        set(v) = put("absUrl", normalizeUrl(v))
    var absUser: String
        get() = str("absUser")
        set(v) = put("absUser", v.trim())
    var absPass: String
        get() = str("absPass")
        set(v) = put("absPass", v.trim()) // phone keyboards often add a stray space
    var absToken: String
        get() = str("absToken")
        set(v) = put("absToken", v)

    var ndUrl: String
        get() = str("ndUrl")
        set(v) = put("ndUrl", normalizeUrl(v))
    var ndUser: String
        get() = str("ndUser")
        set(v) = put("ndUser", v.trim())
    var ndPass: String
        get() = str("ndPass")
        set(v) = put("ndPass", v.trim())

    /** Fixed per install so song and cover links stay the same (lets them be cached). */
    val ndSalt: String
        get() {
            val existing = str("ndSalt")
            if (existing.isNotEmpty()) return existing
            val bytes = ByteArray(8).also { SecureRandom().nextBytes(it) }
            val salt = bytes.joinToString("") { "%02x".format(it) }
            put("ndSalt", salt)
            return salt
        }

    val absConfigured get() = absUrl.isNotEmpty() && absUser.isNotEmpty()
    val ndConfigured get() = ndUrl.isNotEmpty() && ndUser.isNotEmpty()

    /** How many upcoming songs to keep downloaded ahead of time. */
    var prefetchCount: Int
        get() = sp.getInt("prefetch", 5)
        set(v) = sp.edit().putInt("prefetch", v).apply()

    /** Which Audiobookshelf library each tab shows, when there is more than one. */
    var bookLibraryId: String
        get() = str("bookLib")
        set(v) = put("bookLib", v)
    var podcastLibraryId: String
        get() = str("podLib")
        set(v) = put("podLib", v)

    var bookSpeed: Float
        get() = sp.getFloat("bookSpeed", 1f)
        set(v) = sp.edit().putFloat("bookSpeed", v).apply()

    /** Last known listening position, kept on the phone in case the server can't be reached. */
    fun saveLocalPosition(key: String, seconds: Double) =
        sp.edit().putString("pos:$key", "$seconds|${System.currentTimeMillis()}").apply()

    fun localPosition(key: String): Pair<Double, Long>? {
        val parts = sp.getString("pos:$key", null)?.split("|") ?: return null
        val pos = parts[0].toDoubleOrNull() ?: return null
        return pos to (parts.getOrNull(1)?.toLongOrNull() ?: 0L)
    }

    fun downloadId(key: String): Long = sp.getLong("dl:$key", -1L)
    fun setDownloadId(key: String, id: Long) = sp.edit().putLong("dl:$key", id).apply()
    fun clearDownloadId(key: String) = sp.edit().remove("dl:$key").apply()

    // ---------- Extras

    /** Look up lyrics on lrclib.net when Navidrome has none. */
    var onlineLyrics: Boolean
        get() = bool("onlineLyrics", true)
        set(v) = putBool("onlineLyrics", v)

    /** Let kept-on-phone music download over mobile data, not just Wi-Fi. */
    var pinOnMobile: Boolean
        get() = bool("pinOnMobile", false)
        set(v) = putBool("pinOnMobile", v)

    // ---------- Lidarr and Discover
    var lidarrUrl: String
        get() = str("lidarrUrl")
        set(v) = put("lidarrUrl", normalizeUrl(v))
    var lidarrKey: String
        get() = str("lidarrKey")
        set(v) = put("lidarrKey", v.trim())
    val lidarrConfigured get() = lidarrUrl.isNotEmpty() && lidarrKey.isNotEmpty()
    /** Lidarr folders: where trial songs go, and the main music library. */
    var discoverRoot: String
        get() = str("discoverRoot")
        set(v) = put("discoverRoot", v)
    var mainRoot: String
        get() = str("mainRoot")
        set(v) = put("mainRoot", v)
    /** Navidrome libraries (music folder ids): the main one, and the trial one kept out of everything else. */
    var ndMainFolder: String
        get() = str("ndMainFolder")
        set(v) = put("ndMainFolder", v)
    var ndDiscoverFolder: String
        get() = str("ndDiscoverFolder")
        set(v) = put("ndDiscoverFolder", v)
    /** How many trial songs to keep waiting. More are fetched when fewer than [discoverLow] are left. */
    var discoverTarget: Int
        get() = sp.getInt("discoverTarget", 15)
        set(v) = sp.edit().putInt("discoverTarget", v).apply()
    val discoverLow get() = (discoverTarget * 2 / 3).coerceAtLeast(1)
    var discoverState: String
        get() = str("discoverState")
        set(v) = put("discoverState", v)
    val discoverReady get() = lidarrConfigured && ndConfigured && discoverRoot.isNotEmpty() && mainRoot.isNotEmpty() && discoverRoot != mainRoot

    /** The "keep playing in the background" card on Home was dismissed, or its Tailscale step done. */
    var batteryCardDone: Boolean
        get() = bool("batteryCardDone", false)
        set(v) = putBool("batteryCardDone", v)

    /** Open on Home (true) or on whichever tab was used last. */
    var startOnHome: Boolean
        get() = bool("startOnHome", true)
        set(v) = putBool("startOnHome", v)
    var lastTab: Int
        get() = sp.getInt("lastTab", 0)
        set(v) = sp.edit().putInt("lastTab", v).apply()

    /** The last radio station played, as JSON, for Home's "carry on" row. */
    var lastStation: String
        get() = str("lastStation")
        set(v) = put("lastStation", v)

    /** 0 follows the phone's own setting, 1 is always dark, 2 is always light. */
    var themeMode: Int
        get() = sp.getInt("themeMode", 0)
        set(v) = sp.edit().putInt("themeMode", v).apply()

    /** Daily listening goal in minutes; 0 means off. */
    var dailyGoal: Int
        get() = sp.getInt("dailyGoal", 30)
        set(v) = sp.edit().putInt("dailyGoal", v).apply()

    /** The last day the "goal reached" message was shown, as yyyy-mm-dd. */
    var goalCelebrated: String
        get() = str("goalCelebrated")
        set(v) = put("goalCelebrated", v)

    /** A book that's just been finished and not celebrated yet. */
    var finishedBook: String
        get() = str("finishedBook")
        set(v) = put("finishedBook", v)

    /** Playlists and albums kept on the phone, as "playlist:ID" or "album:ID". */
    var pins: Set<String>
        get() = sp.getStringSet("pins", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("pins", v).apply()

    var eqOn: Boolean
        get() = bool("eqOn", false)
        set(v) = putBool("eqOn", v)
    var eqLevels: List<Int>
        get() = str("eqLevels").split(",").mapNotNull { it.toIntOrNull() }
        set(v) = put("eqLevels", v.joinToString(","))
    var eqPreset: Int
        get() = sp.getInt("eqPreset", -1)
        set(v) = sp.edit().putInt("eqPreset", v).apply()
    var bassBoost: Int
        get() = sp.getInt("bass", 0)
        set(v) = sp.edit().putInt("bass", v).apply()

    /** Saved radio stations, as a JSON list. */
    var radioFavs: String
        get() = str("radioFavs")
        set(v) = put("radioFavs", v)

    /** Plays that could not be reported to Navidrome yet (no signal), as "songId|epochMillis". */
    var pendingScrobbles: List<String>
        get() = str("scrobbles").split(",").filter { it.isNotBlank() }
        set(v) = put("scrobbles", v.takeLast(500).joinToString(","))

    /** Carry on playing when car Bluetooth or headphones reconnect after cutting out. */
    var autoResume: Boolean
        get() = bool("autoResume", true)
        set(v) = putBool("autoResume", v)

    /** Go back a few seconds in books and podcasts after a pause, more after a longer one. */
    var smartRewind: Boolean
        get() = bool("smartRewind", true)
        set(v) = putBool("smartRewind", v)

    /** Smart shuffle: avoid the same artist twice in a row. */
    var smartShuffle: Boolean
        get() = bool("smartShuffle", true)
        set(v) = putBool("smartShuffle", v)

    /** Remove played podcast episodes from the phone. */
    var autoDeleteEpisodes: Boolean
        get() = bool("autoDelEp", true)
        set(v) = putBool("autoDelEp", v)

    /** Remove downloaded books from the phone once finished. */
    var autoDeleteBooks: Boolean
        get() = bool("autoDelBook", true)
        set(v) = putBool("autoDelBook", v)

    // ---------- Speed per book (falls back to the narrator's speed, then your usual speed)

    /** Lyrics text size: 0 small, 1 medium, 2 large. */
    var lyricsSize: Int
        get() = sp.getInt("lyricsSize", 1)
        set(v) = sp.edit().putInt("lyricsSize", v).apply()

    /** The last few things searched for, newest first. */
    fun recentSearches(): List<String> = str("recentSearches").split('\n').filter { it.isNotBlank() }
    fun addRecentSearch(q: String) {
        val t = q.trim()
        if (t.length < 2) return
        put("recentSearches", (listOf(t) + recentSearches().filterNot { it.equals(t, ignoreCase = true) }).take(8).joinToString("\n"))
    }
    fun clearRecentSearches() = put("recentSearches", "")

    fun speedFor(itemId: String?, narrator: String?): Float {
        if (!itemId.isNullOrEmpty() && sp.contains("speed:$itemId")) return sp.getFloat("speed:$itemId", bookSpeed)
        if (!narrator.isNullOrBlank() && sp.contains("nspeed:${narrator.lowercase()}")) return sp.getFloat("nspeed:${narrator.lowercase()}", bookSpeed)
        return bookSpeed
    }

    fun setSpeedFor(itemId: String?, narrator: String?, speed: Float) {
        val e = sp.edit().putFloat("bookSpeed", speed)
        if (!itemId.isNullOrEmpty()) e.putFloat("speed:$itemId", speed)
        if (!narrator.isNullOrBlank()) e.putFloat("nspeed:${narrator.lowercase()}", speed)
        e.apply()
    }

    // ---------- Want to Read (JSON list of books)

    var wantToRead: String
        get() = str("wantToRead")
        set(v) = put("wantToRead", v)

    /** Recommended books you've said aren't for you. Each Audiobookshelf user has their own list. */
    var booksNotForMe: String
        get() = str("booksNotForMe:$absUser").ifEmpty { "[]" }
        set(v) = put("booksNotForMe:$absUser", v)

    // ---------- Backup

    /** Every setting, ready to save to a file. Download bookkeeping is left out as it only applies to this phone. */
    fun exportAll(): org.json.JSONObject {
        val o = org.json.JSONObject()
        for ((k, v) in sp.all) {
            if (k.startsWith("dl:") || k == "absToken") continue
            val t = org.json.JSONObject()
            when (v) {
                is String -> t.put("s", v)
                is Boolean -> t.put("b", v)
                is Int -> t.put("i", v)
                is Long -> t.put("l", v)
                is Float -> t.put("f", v.toDouble())
                is Set<*> -> t.put("set", org.json.JSONArray(v.map { it.toString() }))
                else -> continue
            }
            o.put(k, t)
        }
        return o
    }

    fun importAll(o: org.json.JSONObject) {
        val e = sp.edit()
        for (k in o.keys()) {
            if (k.startsWith("dl:")) continue
            val t = o.getJSONObject(k)
            when {
                t.has("s") -> e.putString(k, t.getString("s"))
                t.has("b") -> e.putBoolean(k, t.getBoolean("b"))
                t.has("i") -> e.putInt(k, t.getInt("i"))
                t.has("l") -> e.putLong(k, t.getLong("l"))
                t.has("f") -> e.putFloat(k, t.getDouble("f").toFloat())
                t.has("set") -> { val a = t.getJSONArray("set"); e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
            }
        }
        e.remove("absToken")
        e.commit()
    }

    /** Download books and new episodes overnight, on Wi-Fi while charging. */
    var overnightDownloads: Boolean
        get() = bool("overnightDl", true)
        set(v) = putBool("overnightDl", v)

    // ---------- Casting: the speaker isn't on Tailscale, so it uses the servers' home addresses

    var castAbsUrl: String
        get() = str("castAbsUrl")
        set(v) = put("castAbsUrl", normalizeUrl(v))
    var castNdUrl: String
        get() = str("castNdUrl")
        set(v) = put("castNdUrl", normalizeUrl(v))

    /** Music quality on mobile data, in kbps (0 = full quality). */
    var mobileBitrate: Int
        get() = sp.getInt("mobileKbps", 192)
        set(v) = sp.edit().putInt("mobileKbps", v).apply()

    /** Books and podcasts: trim silences. */
    var skipSilence: Boolean
        get() = bool("skipSilence", false)
        set(v) = putBool("skipSilence", v)

    /** Books and podcasts: make voices louder and clearer. */
    var voiceBoost: Boolean
        get() = bool("voiceBoost", false)
        set(v) = putBool("voiceBoost", v)

    /** Music: even out volume between songs and albums using ReplayGain tags. */
    var volumeLevelling: Boolean
        get() = bool("levelling", true)
        set(v) = putBool("levelling", v)

    /** Sleep timer: start one automatically at night. */
    var bedtimeTimer: Boolean
        get() = bool("bedtime", false)
        set(v) = putBool("bedtime", v)
    var bedtimeMinutes: Int
        get() = sp.getInt("bedtimeMin", 30)
        set(v) = sp.edit().putInt("bedtimeMin", v).apply()

    /** Podcast episodes waiting to play, one after another (JSON). */
    var upNextJson: String
        get() = str("upNextJson")
        set(v) = put("upNextJson", v)

    /** When the library list was last saved for offline browsing. */
    var lastSnapshot: Long
        get() = sp.getLong("lastSnapshot", 0L)
        set(v) = sp.edit().putLong("lastSnapshot", v).apply()

    /** Music: fade gently between songs from different albums. */
    var smoothTransitions: Boolean
        get() = bool("smoothTx", false)
        set(v) = putBool("smoothTx", v)

    // ---------- Updates

    var lastUpdateCheck: Long
        get() = sp.getLong("updChecked", 0L)
        set(v) = sp.edit().putLong("updChecked", v).apply()

    /** The version you tapped "Later" on, so the bar stays away until the next one. */
    var skippedUpdate: String
        get() = str("updSkipped")
        set(v) = put("updSkipped", v)
}
