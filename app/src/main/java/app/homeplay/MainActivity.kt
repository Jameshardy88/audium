package app.homeplay

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.homeplay.data.Prefs
import app.homeplay.playback.Playback
import app.homeplay.ui.AlbumListScreen
import app.homeplay.ui.AlbumScreen
import app.homeplay.ui.ArtistScreen
import app.homeplay.ui.ArtistsScreen
import app.homeplay.ui.AuthorListScreen
import app.homeplay.ui.AuthorScreen
import app.homeplay.ui.BookGridScreen
import app.homeplay.ui.BookScreen
import app.homeplay.ui.BooksHome
import app.homeplay.ui.GenreAlbumsScreen
import app.homeplay.ui.GenresScreen
import app.homeplay.ui.HomeplayTheme
import app.homeplay.ui.LocalNav
import app.homeplay.ui.MiniPlayer
import app.homeplay.ui.MusicHome
import app.homeplay.ui.MusicSearchScreen
import app.homeplay.ui.Nav
import app.homeplay.ui.NowPlaying
import app.homeplay.ui.PlaylistScreen
import app.homeplay.ui.PlaylistsScreen
import app.homeplay.ui.PodcastScreen
import app.homeplay.ui.PodcastsHome
import app.homeplay.ui.Screen
import app.homeplay.ui.SeriesListScreen
import app.homeplay.ui.SeriesScreen
import app.homeplay.ui.SettingsScreen
import app.homeplay.ui.PodcastSearchScreen
import app.homeplay.ui.LovedSongsScreen
import app.homeplay.ui.EqualizerScreen
import app.homeplay.ui.RadioHome

class MainActivity : androidx.fragment.app.FragmentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        Playback.connect(this)
        setContent { HomeplayTheme { App() } }
    }

    override fun onStart() {
        super.onStart()
        app.homeplay.data.ServerStatus.start(this)
        app.homeplay.data.AppScope.launch { app.homeplay.data.Updater.check() }
    }

    override fun onStop() {
        app.homeplay.data.ServerStatus.stop(this)
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) Playback.disconnect()
        super.onDestroy()
    }
}

private val roots = listOf(Screen.MusicHome, Screen.BooksHome, Screen.PodcastsHome, Screen.RadioHome)

@Composable
private fun App() {
    var tab by rememberSaveable {
        mutableIntStateOf(if (!Prefs.ndConfigured && Prefs.absConfigured) 1 else 0)
    }
    val stacks = remember { roots.map { mutableStateListOf<Screen>(it) } }
    var nowPlaying by remember { mutableStateOf(false) }
    val stack = stacks[tab]
    val saveable = rememberSaveableStateHolder()

    // First launch with nothing set up: open Settings.
    remember {
        if (!Prefs.ndConfigured && !Prefs.absConfigured) stacks[0].add(Screen.SettingsPage("servers"))
        true
    }

    BackHandler(enabled = nowPlaying || stack.size > 1) {
        if (nowPlaying) nowPlaying = false else stack.removeAt(stack.lastIndex)
    }

    val nav = Nav(
        push = { stack.add(it) },
        pop = { if (stack.size > 1) stack.removeAt(stack.lastIndex) },
        canPop = stack.size > 1,
    )

    val tabs = listOf(
        Triple("Music", Icons.Filled.MusicNote, 0),
        Triple("Books", Icons.Filled.AutoStories, 1),
        Triple("Podcasts", Icons.Filled.Podcasts, 2),
        Triple("Radio", Icons.Filled.Radio, 3),
    )

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                Column {
                    app.homeplay.ui.ServerBanner(onOpenSettings = { stack.add(Screen.SettingsPage("servers")) })
                    app.homeplay.ui.UpdateBanner()
                    MiniPlayer(onOpen = { nowPlaying = true })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.98f), tonalElevation = 0.dp) {
                        tabs.forEach { (label, icon, i) ->
                            NavigationBarItem(
                                selected = tab == i,
                                onClick = {
                                    if (tab == i) {
                                        while (stacks[i].size > 1) stacks[i].removeAt(stacks[i].lastIndex)
                                    } else {
                                        tab = i
                                    }
                                },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = Color.Transparent,
                                ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(bottom = padding.calculateBottomPadding()).fillMaxSize()) {
                CompositionLocalProvider(LocalNav provides nav) {
                    AnimatedContent(
                        targetState = Triple(tab, stack.size, stack.last()),
                        transitionSpec = {
                            val sameTab = initialState.first == targetState.first
                            when {
                                !sameTab -> fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                                targetState.second > initialState.second ->
                                    slideInHorizontally(tween(280)) { it } togetherWith slideOutHorizontally(tween(280)) { -it / 4 }
                                else ->
                                    slideInHorizontally(tween(280)) { -it / 4 } togetherWith slideOutHorizontally(tween(280)) { it }
                            }
                        },
                        label = "nav",
                    ) { (t, depth, screen) ->
                        saveable.SaveableStateProvider("$t:$depth:$screen") {
                            ScreenContent(screen)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = nowPlaying,
            enter = slideInVertically(tween(320)) { it },
            exit = slideOutVertically(tween(260)) { it },
        ) {
            NowPlaying(onClose = { nowPlaying = false })
        }
    }
}


@Composable
private fun ScreenContent(screen: Screen) {
    when (screen) {
        Screen.MusicHome -> MusicHome()
        Screen.BooksHome -> BooksHome()
        Screen.PodcastsHome -> PodcastsHome()
        Screen.Settings -> SettingsScreen()
        is Screen.SettingsPage -> app.homeplay.ui.SettingsPageScreen(screen.id)
        Screen.RadioHome -> RadioHome()
        Screen.Equalizer -> EqualizerScreen()
        Screen.LovedSongs -> LovedSongsScreen()
        Screen.PodcastSearch -> PodcastSearchScreen()
        Screen.UpNext -> app.homeplay.ui.UpNextScreen()
        Screen.PodcastSetup -> app.homeplay.ui.PodcastSetupScreen()
        is Screen.Stats -> app.homeplay.ui.StatsScreen(screen.section)
        Screen.SearchAll -> app.homeplay.ui.SearchAllScreen()
        is Screen.MixPage -> app.homeplay.ui.MixScreen(screen.mix)
        Screen.YearInReview -> app.homeplay.ui.YearInReviewScreen()
        is Screen.NewEpisodes -> app.homeplay.ui.NewEpisodesScreen(screen.libraryId)
        is Screen.AlbumList -> AlbumListScreen(screen.title, screen.type)
        is Screen.GenreAlbums -> GenreAlbumsScreen(screen.genre)
        Screen.Artists -> ArtistsScreen()
        is Screen.ArtistPage -> ArtistScreen(screen.artist)
        Screen.Genres -> GenresScreen()
        Screen.Playlists -> PlaylistsScreen()
        is Screen.AlbumPage -> AlbumScreen(screen.album)
        is Screen.PlaylistPage -> PlaylistScreen(screen.playlist)
        Screen.MusicSearch -> MusicSearchScreen()
        is Screen.BookGrid -> BookGridScreen(screen)
        is Screen.SeriesList -> SeriesListScreen(screen.libraryId)
        is Screen.SeriesPage -> SeriesScreen(screen.libraryId, screen.series)
        is Screen.AuthorList -> AuthorListScreen(screen.libraryId)
        is Screen.AuthorPage -> AuthorScreen(screen.libraryId, screen.author)
        is Screen.BookPage -> BookScreen(screen.item)
        is Screen.PodcastPage -> PodcastScreen(screen.item)
    }
}
