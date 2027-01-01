package app.homeplay.data

data class Album(
    val id: String,
    val name: String,
    val artist: String,
    val artistId: String,
    val coverArt: String,
    val songCount: Int,
    val year: Int,
    val genre: String,
    val duration: Int,
    val playCount: Int = 0,
)

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String,
    val coverArt: String,
    val duration: Int,
    val track: Int,
    val starred: Boolean = false,
    val rating: Int = 0,
    val genre: String = "",
    val artistId: String = "",
    val trackGain: Double = Double.NaN, // ReplayGain, dB
    val albumGain: Double = Double.NaN,
)

/** [mine] is false for playlists shared by someone else and ones Navidrome fills by itself: those can't be changed. */
data class Playlist(val id: String, val name: String, val songCount: Int, val coverArt: String, val duration: Int, val mine: Boolean = true)
data class Artist(val id: String, val name: String, val albumCount: Int, val coverArt: String)
data class Genre(val name: String, val albumCount: Int, val songCount: Int)

data class AbsLibrary(val id: String, val name: String, val mediaType: String)

data class AbsItem(
    val id: String,
    val title: String,
    val author: String,
    val duration: Double,
    val isPodcast: Boolean,
    val series: String = "",
    val libraryId: String = "",
)

data class AbsTrack(val ino: String, val ext: String, val duration: Double, val startOffset: Double)
data class AbsChapter(val start: Double, val end: Double, val title: String)
data class AbsEpisode(val id: String, val title: String, val ino: String, val ext: String, val duration: Double, val publishedAt: Long, val notes: String = "")
data class AbsEpisodeRef(val item: AbsItem, val episode: AbsEpisode)
data class AbsSeries(val id: String, val name: String, val books: List<AbsItem>)
/** A collection (shared by everyone on the server) or one of your own playlists. */
data class AbsCollection(val id: String, val name: String, val description: String, val books: List<AbsItem>, val isPlaylist: Boolean) {
    val key get() = (if (isPlaylist) "p" else "c") + id
}
data class AbsAuthor(val id: String, val name: String, val numBooks: Int)

data class AbsDetail(
    val item: AbsItem,
    val description: String,
    val narrator: String,
    val year: String,
    val genres: List<String>,
    val tracks: List<AbsTrack>,
    val chapters: List<AbsChapter>,
    val episodes: List<AbsEpisode>,
    val inSeries: List<SeriesPlace> = emptyList(),
)

/** A series a book belongs to, and its number in it if it has one. */
data class SeriesPlace(val id: String, val name: String, val number: String)

data class ServerProgress(val currentTime: Double, val progress: Double, val lastUpdate: Long, val isFinished: Boolean, val finishedAt: Long = 0L)

/** One row on the Audiobookshelf home page, such as "Continue Listening" or "Recommended". */
data class AbsShelf(
    val id: String,
    val label: String,
    val items: List<AbsItem> = emptyList(),
    val series: List<AbsSeries> = emptyList(),
    val episodes: List<AbsEpisodeRef> = emptyList(),
    val authors: List<AbsAuthor> = emptyList(),
) {
    val isEmpty get() = items.isEmpty() && series.isEmpty() && episodes.isEmpty() && authors.isEmpty()
}

data class AbsFilterData(val genres: List<String>, val authors: List<AbsAuthor>, val series: List<AbsSeries>)

data class AbsBookmark(val itemId: String, val title: String, val time: Double, val createdAt: Long)

/** A podcast found by searching, not yet in the library. */
data class PodcastResult(
    val title: String,
    val author: String,
    val cover: String,
    val feedUrl: String,
    val genres: List<String>,
    val episodeCount: Int,
)

data class Station(
    val id: String,
    val name: String,
    val url: String,
    val logo: String,
    val tags: String,
    val country: String,
    val hls: Boolean,
)

data class LyricLine(val ms: Long, val text: String)
data class Lyrics(val synced: Boolean, val lines: List<LyricLine>, val source: String)
