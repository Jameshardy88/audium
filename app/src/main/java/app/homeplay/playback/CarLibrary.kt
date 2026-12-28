package app.homeplay.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import app.homeplay.data.Abs
import app.homeplay.data.Navidrome
import app.homeplay.data.Prefs
import app.homeplay.data.Radio
import app.homeplay.data.Song

/** What Android Auto shows when you browse Audium on the car's screen. */
object CarLibrary {
    const val ROOT = "root"
    private const val CONTINUE = "continue"
    private const val PLAYLISTS = "playlists"
    private const val ALBUMS = "albums"
    private const val LOVED = "loved"
    private const val RADIO = "radio"

    fun folder(id: String, title: String, art: String? = null): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .setArtworkUri(art?.let(Uri::parse))
                .build()
        )
        .build()

    private fun playable(id: String, title: String, subtitle: String, art: String?): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(subtitle)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setArtworkUri(art?.let(Uri::parse))
                .build()
        )
        .build()

    private suspend fun libraryId(type: String): String? {
        val saved = if (type == "book") Prefs.bookLibraryId else Prefs.podcastLibraryId
        return saved.ifEmpty { null } ?: Abs.libraries(type).firstOrNull()?.id
    }

    suspend fun children(ctx: Context, parentId: String): List<MediaItem> = when {
        parentId == ROOT -> buildList {
            if (Prefs.absConfigured) add(folder(CONTINUE, "Continue Listening"))
            if (Prefs.ndConfigured) {
                add(folder(PLAYLISTS, "Playlists"))
                add(folder(ALBUMS, "Recently Added Music"))
                add(folder(LOVED, "Loved Songs"))
            }
            add(folder(RADIO, "Radio"))
        }

        parentId == CONTINUE -> buildList {
            for (type in listOf("book", "podcast")) {
                val lib = runCatching { libraryId(type) }.getOrNull() ?: continue
                val shelf = runCatching { Abs.personalized(lib) }.getOrDefault(emptyList())
                    .firstOrNull { it.id == "continue-listening" } ?: continue
                shelf.items.forEach { add(playable("car-book:${it.id}", it.title, it.author, Abs.coverUrl(it.id))) }
                shelf.episodes.forEach {
                    add(playable("car-ep:${it.item.id}:${it.episode.id}", it.episode.title, it.item.title, Abs.coverUrl(it.item.id)))
                }
            }
        }

        parentId == PLAYLISTS -> Navidrome.playlists().map { folder("pl:${it.id}", it.name, Navidrome.coverUrl(it.coverArt, 300)) }
        parentId == ALBUMS -> Navidrome.albums("newest", 50).map { folder("al:${it.id}", it.name, Navidrome.coverUrl(it.coverArt, 300)) }
        parentId == LOVED -> songItems("loved", "", Navidrome.lovedSongs())
        parentId.startsWith("pl:") -> parentId.removePrefix("pl:").let { songItems("pl", it, Navidrome.playlistSongs(it)) }
        parentId.startsWith("al:") -> parentId.removePrefix("al:").let { songItems("al", it, Navidrome.album(it).second) }
        parentId == RADIO -> Radio.favourites.map { playable("radio:${it.id}", it.name, it.tags.ifEmpty { "Radio" }, it.logo.ifEmpty { null }) }
        else -> emptyList()
    }

    private fun songItems(source: String, sourceId: String, songs: List<Song>) = songs.map {
        playable("car-song:$source:$sourceId:${it.id}", it.title, it.artist, Navidrome.coverUrl(it.coverArt, 300))
    }

    /** Turns something picked in the car into a full queue. */
    suspend fun plan(ctx: Context, mediaId: String): Playback.Plan? {
        val parts = mediaId.split(":")
        return when (parts[0]) {
            "car-book" -> Playback.resumePlan(ctx, parts[1])
            "car-ep" -> Playback.resumePlan(ctx, parts[1], parts[2])
            "car-song" -> {
                val (source, sourceId, songId) = Triple(parts[1], parts[2], parts.drop(3).joinToString(":"))
                val songs = when (source) {
                    "pl" -> Navidrome.playlistSongs(sourceId)
                    "al" -> Navidrome.album(sourceId).second
                    else -> Navidrome.lovedSongs()
                }
                Playback.songsPlan(songs, songs.indexOfFirst { it.id == songId }.coerceAtLeast(0))
            }
            "radio" -> Radio.byId(mediaId.removePrefix("radio:"))?.let { Playback.Plan(listOf(Playback.stationItem(it)), 0, 0L, 1f) }
            else -> null
        }
    }
}
