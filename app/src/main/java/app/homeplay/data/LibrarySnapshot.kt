package app.homeplay.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Saves your whole library list to the phone (not the audio): every artist, album and song,
 * your playlists, books, series, authors and shows. Then the app can be browsed and searched with no signal.
 * Runs overnight with the downloads, or from Settings.
 */
object LibrarySnapshot {
    suspend fun run(context: Context, onProgress: (String) -> Unit = {}) = withContext(Dispatchers.IO) {
        if (Prefs.ndConfigured) {
            onProgress("Music lists")
            runCatching { Navidrome.artists() }
            runCatching { Navidrome.genres() }
            val playlists = runCatching { Navidrome.playlists() }.getOrDefault(emptyList())
            for (t in listOf("newest", "recent", "frequent", "starred")) runCatching { Navidrome.albums(t, 20) }
            val all = runCatching { Navidrome.albums("alphabeticalByName") }.getOrDefault(emptyList())
            for (t in listOf("newest", "recent", "frequent", "starred")) runCatching { Navidrome.albums(t) }
            playlists.forEach { runCatching { Navidrome.playlistSongs(it.id) } }
            all.forEachIndexed { i, a ->
                if (i % 25 == 0) onProgress("Albums ${i + 1} of ${all.size}")
                runCatching { Navidrome.album(a.id) }
            }
            all.map { it.artistId }.filter { it.isNotEmpty() }.distinct().forEach { runCatching { Navidrome.artistAlbums(it) } }
        }
        if (Prefs.absConfigured) {
            onProgress("Books and podcasts")
            runCatching { Abs.refreshProgress() }
            runCatching { Abs.itemsInProgress() }
            for (kind in listOf("book", "podcast")) {
                val libs = runCatching { Abs.libraries(kind) }.getOrDefault(emptyList())
                for (lib in libs) {
                    val items = runCatching { Abs.items(lib.id) }.getOrDefault(emptyList())
                    runCatching { Abs.personalized(lib.id) }
                    if (kind == "book") {
                        runCatching { Abs.seriesList(lib.id) }
                        runCatching { Abs.authors(lib.id) }
                        runCatching { Abs.filterData(lib.id) }
                    } else {
                        runCatching { Abs.recentEpisodes(lib.id) }
                    }
                    items.forEachIndexed { i, it ->
                        if (i % 25 == 0) onProgress("${lib.name} ${i + 1} of ${items.size}")
                        runCatching { Abs.detail(context, it.id) }
                    }
                }
            }
        }
        Prefs.lastSnapshot = System.currentTimeMillis()
        onProgress("")
    }
}
