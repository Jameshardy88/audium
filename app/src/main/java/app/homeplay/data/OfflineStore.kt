package app.homeplay.data

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Keeps a copy of every library page the servers send (artists, albums, playlists, books and so on),
 * so you can browse and search with no signal. Fresh copies replace old ones whenever there's a connection.
 */
object OfflineStore {
    private fun dir(server: String) = File(Prefs.app.filesDir, "offline/$server").apply { mkdirs() }

    private fun file(server: String, key: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        // The method name goes in front so offline search can find the right kind of page.
        val prefix = key.substringBefore('?').replace(Regex("[^A-Za-z0-9]"), "_").take(40)
        return File(dir(server), "$prefix-$hash.json")
    }

    fun save(server: String, key: String, body: String) {
        runCatching {
            val f = file(server, key)
            val tmp = File(f.path + ".tmp")
            tmp.writeText(body)
            tmp.renameTo(f)
        }
    }

    fun load(server: String, key: String): String? = file(server, key).takeIf { it.exists() }?.readText()

    /**
     * Asks the server, keeping a copy; if the server can't be reached, uses the copy instead.
     * Problems that aren't about the connection (a wrong password, a missing page) still show as errors.
     */
    inline fun <T> fetch(server: String, key: String, isNetworkError: (IOException) -> Boolean, get: () -> String, parse: (String) -> T): T {
        val body = try {
            get().also { save(server, key, it) }
        } catch (e: IOException) {
            if (!isNetworkError(e)) throw e
            load(server, key) ?: throw IOException("No signal, and this page hasn't been saved for offline use yet.", e)
        }
        return parse(body)
    }

    /** All saved pages of one kind, e.g. every album saved from Navidrome. */
    fun all(server: String, prefix: String): Sequence<String> =
        (dir(server).listFiles { f -> f.name.startsWith("$prefix-") && f.name.endsWith(".json") } ?: emptyArray())
            .asSequence().mapNotNull { runCatching { it.readText() }.getOrNull() }

    fun sizeBytes(): Long = File(Prefs.app.filesDir, "offline").walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun clear() { File(Prefs.app.filesDir, "offline").deleteRecursively() }

    /** True for "couldn't reach the server" problems rather than the server saying no. */
    fun isConnectionProblem(e: IOException): Boolean =
        e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException ||
            e is java.net.NoRouteToHostException || e is javax.net.ssl.SSLException ||
            e.message?.contains("Failed to connect", ignoreCase = true) == true ||
            e.message?.contains("unexpected end of stream", ignoreCase = true) == true ||
            (e.javaClass == IOException::class.java && e.message?.startsWith("Server error") == true)
}
