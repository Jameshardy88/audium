package app.homeplay.ui

import androidx.compose.runtime.staticCompositionLocalOf
import app.homeplay.data.AbsAuthor
import app.homeplay.data.AbsItem
import app.homeplay.data.AbsSeries
import app.homeplay.data.Album
import app.homeplay.data.Artist
import app.homeplay.data.Playlist

/** Every page in the app. Each tab keeps its own history of these. */
sealed interface Screen {
    // Tab home pages
    data object Home : Screen
    data object MusicHome : Screen
    data object BooksHome : Screen
    data object PodcastsHome : Screen
    data object Settings : Screen
    data object RadioHome : Screen
    data object Equalizer : Screen
    data object LovedSongs : Screen
    data object PodcastSearch : Screen
    data class Stats(val section: String) : Screen
    data object SearchAll : Screen
    data class MixPage(val mix: app.homeplay.data.Mixes.Mix) : Screen
    data object YearInReview : Screen
    data object UpNext : Screen
    data object PodcastSetup : Screen
    data object Downloads : Screen
    data object ReportProblem : Screen
    data object Discover : Screen
    data class SettingsPage(val id: String) : Screen
    data class NewEpisodes(val libraryId: String) : Screen

    // Music
    data class AlbumList(val title: String, val type: String) : Screen
    data class GenreAlbums(val genre: String) : Screen
    data object Artists : Screen
    data class ArtistPage(val artist: Artist) : Screen
    data object Genres : Screen
    data object Playlists : Screen
    data class AlbumPage(val album: Album) : Screen
    data class PlaylistPage(val playlist: Playlist) : Screen
    data object MusicSearch : Screen

    // Books and podcasts
    data class BookGrid(val title: String, val libraryId: String, val filter: String?, val sort: String, val desc: Boolean) : Screen
    data class SeriesList(val libraryId: String) : Screen
    data class Collections(val libraryId: String) : Screen
    data class CollectionPage(val libraryId: String, val key: String, val name: String) : Screen
    data class SeriesPage(val libraryId: String, val series: AbsSeries) : Screen
    data class AuthorList(val libraryId: String) : Screen
    data class AuthorPage(val libraryId: String, val author: AbsAuthor) : Screen
    data class Recommended(val libraryId: String) : Screen
    data class BookPage(val item: AbsItem) : Screen
    data class PodcastPage(val item: AbsItem) : Screen
}

/** Pages a child's profile can't open: anything that reaches past their own books and music, or changes the setup. */
fun offLimits(s: Screen): Boolean = when (s) {
    Screen.PodcastsHome, Screen.RadioHome, Screen.PodcastSearch, Screen.PodcastSetup, Screen.UpNext, Screen.Discover, Screen.ReportProblem -> true
    is Screen.Recommended, is Screen.NewEpisodes, is Screen.PodcastPage -> true
    is Screen.SettingsPage -> s.id !in KID_SETTINGS
    else -> false
}

internal val KID_SETTINGS = setOf("people", "appearance", "playback", "sound", "sleep", "car", "offline")

class Nav(
    val push: (Screen) -> Unit,
    val pop: () -> Unit,
    val canPop: Boolean,
)

val LocalNav = staticCompositionLocalOf { Nav({}, {}, false) }
