package app.homeplay.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A short diary of what playback did: stalls, lost connections, reconnects, pauses and crashes.
 * Kept only on the phone. "Report a problem" lets you copy or share it.
 * Server addresses and login details are removed before anything is written.
 */
object EventLog {
    private const val KEEP = 400
    private val time = SimpleDateFormat("dd MMM HH:mm:ss", Locale.UK)
    private var file: File? = null

    fun init(ctx: Context) { file = File(ctx.filesDir, "events.log") }

    /** Strips links, server names and anything that looks like a key or token. */
    fun scrub(text: String): String = text
        .replace(Regex("""https?://[^\s"')]+"""), "[link]")
        .replace(Regex("""(?i)(token|apikey|api_key|password|pass|p|t|s|u)=[^&\s]+"""), "$1=[hidden]")
        .replace(Regex("""(?i)bearer\s+\S+"""), "Bearer [hidden]")

    @Synchronized
    fun add(message: String) {
        val f = file ?: return
        runCatching {
            f.appendText("${time.format(Date())}  ${scrub(message)}\n")
            if (f.length() > 120_000) {
                val lines = f.readLines()
                f.writeText(lines.takeLast(KEEP).joinToString("\n", postfix = "\n"))
            }
        }
    }

    @Synchronized
    fun lines(): List<String> = runCatching { file?.readLines().orEmpty() }.getOrDefault(emptyList())

    @Synchronized
    fun clear() { runCatching { file?.writeText("") } }

    /** The whole report: phone and app details first, then the most recent events. */
    fun report(ctx: Context): String {
        val pm = ctx.getSystemService(android.os.PowerManager::class.java)
        val head = listOf(
            "Audium ${app.homeplay.BuildConfig.VERSION_NAME}",
            "Android ${android.os.Build.VERSION.RELEASE} on ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
            "Battery saving for Audium: " + if (pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true) "off (good)" else "on",
            "",
        )
        return (head + lines().takeLast(200)).joinToString("\n")
    }

    /** Notes a crash before the app closes, so it shows up in the report next time. */
    fun watchCrashes() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                add("CRASH in ${thread.name}: ${e.javaClass.simpleName}: ${e.message}")
                e.stackTrace.take(12).forEach { add("    at $it") }
                e.cause?.let { add("    caused by ${it.javaClass.simpleName}: ${it.message}") }
            }
            previous?.uncaughtException(thread, e)
        }
    }
}
