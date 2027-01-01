package app.homeplay.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import app.homeplay.data.Abs
import app.homeplay.data.AbsItem
import app.homeplay.data.Downloads
import app.homeplay.data.WantToRead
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

    // The car shows at most four tabs, so everything else lives inside them.
    private const val BOOKS = "books"
    private const val MUSIC = "music"
    private const val MORE = "more"
    private const val SERIES = "series"
    private const val AUTHORS = "authors"
    private const val COLLECTIONS = "collections"
    private const val WANT = "want"
    private const val NEW_BOOKS = "newbooks"
    private const val ALL_BOOKS = "allbooks"
    private const val ON_PHONE = "onphone"
    private const val SHOWS = "shows"

    /** Longer lists are split by first letter, because scrolling through hundreds while driving is no good. */
    private const val LONG = 60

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

    /** Podcasts and radio, which a child's profile leaves out. */
    private fun offLimits(id: String) = app.homeplay.data.People.kidsMode &&
        (id == MORE || id == SHOWS || id == RADIO || id.startsWith("one-show:") || id.startsWith("car-ep:") || id.startsWith("radio:"))

    suspend fun children(ctx: Context, parentId: String): List<MediaItem> = when {
        offLimits(parentId) -> emptyList()
        parentId == ROOT -> buildList {
            if (Prefs.absConfigured) {
                add(folder(CONTINUE, "Continue"))
                add(folder(BOOKS, "Books"))
            }
            if (Prefs.ndConfigured) add(folder(MUSIC, "Music"))
            if (!app.homeplay.data.People.kidsMode) add(if (Prefs.absConfigured) folder(MORE, "Podcasts & Radio") else folder(RADIO, "Radio"))
        }

        parentId == BOOKS -> buildList {
            if (WantToRead.items.isNotEmpty()) add(folder(WANT, "Want to Read"))
            add(folder(SERIES, "Series"))
            add(folder(AUTHORS, "Authors"))
            add(folder(COLLECTIONS, "Collections"))
            add(folder(NEW_BOOKS, "Recently Added"))
            add(folder(ON_PHONE, "On This Phone"))
            add(folder(ALL_BOOKS, "All Books"))
        }
        parentId == WANT -> WantToRead.items.map(::book)
        parentId == ON_PHONE -> Downloads.downloadedItems(ctx).filter { !it.isPodcast }.map(::book)
        parentId == NEW_BOOKS -> libraryId("book")?.let { Abs.items(it, sort = "addedAt", desc = true).take(40).map(::book) }.orEmpty()
        parentId == ALL_BOOKS || parentId.startsWith("$ALL_BOOKS:") ->
            lettered(parentId, ALL_BOOKS, libraryId("book")?.let { Abs.items(it) }.orEmpty(), { it.title }, ::book)
        parentId == SERIES || parentId.startsWith("$SERIES:") ->
            lettered(parentId, SERIES, libraryId("book")?.let { Abs.seriesList(it) }.orEmpty(), { it.name }) { s ->
                folder("one-series:${s.id}", s.name, s.books.firstOrNull()?.let { Abs.coverUrl(it.id) })
            }
        parentId == AUTHORS || parentId.startsWith("$AUTHORS:") ->
            lettered(parentId, AUTHORS, libraryId("book")?.let { Abs.authors(it) }.orEmpty(), { it.name }) { a ->
                folder("one-author:${a.id}", a.name, Abs.authorImageUrl(a.id))
            }
        parentId == COLLECTIONS -> libraryId("book")?.let { lib -> Abs.collections(lib).map { folder("one-list:${it.key}", it.name, it.books.firstOrNull()?.let { b -> Abs.coverUrl(b.id) }) } }.orEmpty()
        parentId.startsWith("one-series:") -> libraryId("book")?.let { Abs.seriesBooks(it, parentId.substringAfter(':')).map(::book) }.orEmpty()
        parentId.startsWith("one-author:") -> libraryId("book")?.let { Abs.items(it, Abs.filter("authors", parentId.substringAfter(':'))).map(::book) }.orEmpty()
        parentId.startsWith("one-list:") -> libraryId("book")?.let { lib -> Abs.collections(lib).firstOrNull { it.key == parentId.substringAfter(':') }?.books?.map(::book) }.orEmpty()

        parentId == MUSIC -> listOf(folder(PLAYLISTS, "Playlists"), folder(ALBUMS, "Recently Added"), folder(LOVED, "Loved Songs"))

        parentId == MORE -> listOf(folder(SHOWS, "Podcasts"), folder(RADIO, "Radio"))
        parentId == SHOWS -> libraryId("podcast")?.let { lib -> Abs.items(lib).map { folder("one-show:${it.id}", it.title, Abs.coverUrl(it.id)) } }.orEmpty()
        parentId.startsWith("one-show:") -> parentId.substringAfter(':').let { id ->
            val d = Abs.detail(ctx, id)
            d.episodes.take(50).map { playable("car-ep:$id:${it.id}", it.title, d.item.title, Abs.coverUrl(id)) }
        }

        parentId == CONTINUE -> buildList {
            for (type in if (app.homeplay.data.People.kidsMode) listOf("book") else listOf("book", "podcast")) {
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

    private fun book(b: AbsItem) = playable("car-book:${b.id}", b.title, b.author, Abs.coverUrl(b.id))

    /** The whole list if it's short, letters if it's long, or one letter's worth when [parentId] names one. */
    private fun <T> lettered(parentId: String, root: String, all: List<T>, name: (T) -> String, row: (T) -> MediaItem): List<MediaItem> {
        fun letter(t: T): String {
            val n = name(t).trim().removePrefix("The ").removePrefix("A ").removePrefix("An ")
            val c = java.text.Normalizer.normalize(n.take(1), java.text.Normalizer.Form.NFD).take(1).uppercase()
            return if (c.isNotEmpty() && c[0] in 'A'..'Z') c else "#"
        }
        if (parentId != root) return parentId.substringAfter(':').let { l -> all.filter { letter(it) == l }.map(row) }
        if (all.size <= LONG) return all.map(row)
        return all.groupBy(::letter).toSortedMap().map { (l, of) -> folder("$root:$l", "$l  (${of.size})") }
    }

    private fun songItems(source: String, sourceId: String, songs: List<Song>) = songs.map {
        playable("car-song:$source:$sourceId:${it.id}", it.title, it.artist, Navidrome.coverUrl(it.coverArt, 300))
    }

    /** Turns something picked in the car into a full queue. */
    suspend fun plan(ctx: Context, mediaId: String): Playback.Plan? {
        if (offLimits(mediaId)) return null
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
