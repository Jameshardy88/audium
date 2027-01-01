package app.homeplay.ui

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.homeplay.MainActivity
import app.homeplay.R
import app.homeplay.data.Abs
import app.homeplay.data.Navidrome
import app.homeplay.data.Prefs
import app.homeplay.playback.Playback
import kotlinx.coroutines.delay

/** The choices shown when you press and hold Audium's icon on the home screen. */
object Shortcuts {
    const val BOOK = "app.homeplay.RESUME_BOOK"
    const val MUSIC = "app.homeplay.SHUFFLE_MUSIC"
    const val SEARCH = "app.homeplay.SEARCH"

    /** The one just picked, until the app has acted on it. */
    var picked by mutableStateOf<String?>(null)

    fun from(intent: Intent?) {
        val action = intent?.action ?: return
        // Opening Audium from the recent apps list hands over the old request again.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (action == BOOK || action == MUSIC || action == SEARCH) picked = action
    }

    /** Only offers what's set up. */
    fun offer(ctx: Context) {
        fun one(action: String, label: String, icon: Int) = ShortcutInfoCompat.Builder(ctx, action)
            .setShortLabel(label).setIcon(IconCompat.createWithResource(ctx, icon))
            .setIntent(Intent(ctx, MainActivity::class.java).setAction(action)).build()
        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(ctx, listOfNotNull(
                if (Prefs.absConfigured) one(BOOK, "Resume book", R.drawable.shortcut_book) else null,
                if (Prefs.ndConfigured) one(MUSIC, "Shuffle music", R.drawable.shortcut_shuffle) else null,
                one(SEARCH, "Search", R.drawable.shortcut_search),
            ))
        }
    }

    /** Starts playing. Returns a message if it couldn't. */
    suspend fun play(ctx: Context, action: String): String? = try {
        // Opened from cold, the player takes a moment to be ready.
        var tries = 0
        while (Playback.controller == null && tries++ < 100) delay(100)
        if (action == BOOK) {
            val book = Abs.itemsInProgress().firstOrNull { !it.isPodcast }
            if (book == null) "You're not part way through a book" else { Playback.resume(ctx, book.id); null }
        } else {
            val songs = Navidrome.randomSongs(150)
            if (songs.isEmpty()) "There are no songs to shuffle yet" else { Playback.playSongs(songs, 0); null }
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        "Couldn't start. ${friendlyError(e.message ?: "")}"
    }
}
