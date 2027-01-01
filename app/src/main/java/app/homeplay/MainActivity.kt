package app.homeplay

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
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
import app.homeplay.ui.Travel

class MainActivity : androidx.fragment.app.FragmentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(app.homeplay.data.PersonStorage(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        Playback.connect(this)
        if (savedInstanceState == null) app.homeplay.ui.Shortcuts.from(intent)
        setContent { HomeplayTheme { App() } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        app.homeplay.ui.Shortcuts.from(intent)
    }

    override fun onStart() {
        super.onStart()
        app.homeplay.data.ServerStatus.start(this)
        app.homeplay.ui.Shortcuts.offer(this)
        app.homeplay.data.EventLog.add("Audium opened")
        app.homeplay.data.AppScope.launch { app.homeplay.data.Updater.check() }
    }

    override fun onStop() {
        app.homeplay.data.ServerStatus.stop(this)
        app.homeplay.data.EventLog.add("Audium in the background")
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) Playback.disconnect()
        super.onDestroy()
    }
}

private val roots = listOf(Screen.Home, Screen.MusicHome, Screen.BooksHome, Screen.PodcastsHome, Screen.RadioHome)

@Composable
internal fun App(player: androidx.media3.common.Player? = Playback.controller) {
    var tab by rememberSaveable {
        mutableIntStateOf(if (Prefs.startOnHome) 0 else Prefs.lastTab.coerceIn(0, if (app.homeplay.data.People.kidsMode) 2 else 4))
    }
    val stacks = remember { roots.map { mutableStateListOf<Screen>(it) } }
    var nowPlaying by remember { mutableStateOf(false) }
    // Whether the player's cover is gliding between small and full size this time. If not, the player slides.
    var coverFlies by remember { mutableStateOf(false) }
    // A short message the first time each day the listening goal is reached.
    val goalCtx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            val goal = app.homeplay.data.Prefs.dailyGoal
            val today = java.time.LocalDate.now().toString()
            if (goal > 0 && app.homeplay.data.Prefs.goalCelebrated != today) {
                val mins = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.homeplay.data.Goal.week(goal = goal).today }
                if (mins >= goal) {
                    app.homeplay.data.Prefs.goalCelebrated = today
                    android.widget.Toast.makeText(goalCtx, "Daily goal reached: $goal minutes today", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    // Picked by pressing and holding the app's icon.
    val picked = app.homeplay.ui.Shortcuts.picked
    androidx.compose.runtime.LaunchedEffect(picked) {
        if (picked == null) return@LaunchedEffect
        if (picked == app.homeplay.ui.Shortcuts.SEARCH) {
            nowPlaying = false
            tab = 0
            if (stacks[0].last() != Screen.SearchAll) stacks[0].add(Screen.SearchAll)
        } else app.homeplay.ui.Shortcuts.play(goalCtx, picked)?.let { android.widget.Toast.makeText(goalCtx, it, android.widget.Toast.LENGTH_LONG).show() }
        app.homeplay.ui.Shortcuts.picked = null
    }
    val stack = stacks[tab]
    val saveable = rememberSaveableStateHolder()

    // First launch with nothing set up: open Settings.
    remember {
        if (!Prefs.ndConfigured && !Prefs.absConfigured) stacks[0].add(Screen.SettingsPage("servers"))
        true
    }

    BackHandler(enabled = nowPlaying || stack.size > 1) {
        if (nowPlaying) { coverFlies = Travel.book(Travel.FULL, Travel.MINI); nowPlaying = false } else { Travel.bookReturn(); stack.removeAt(stack.lastIndex) }
    }

    val nav = Nav(
        push = { stack.add(it) },
        pop = { if (stack.size > 1) { Travel.bookReturn(); stack.removeAt(stack.lastIndex) } },
        canPop = stack.size > 1,
    )

    // A child on Kids mode sees only the tabs they are allowed.
    val tabs = app.homeplay.ui.AudiumTabs.filterIndexed { i, _ -> !app.homeplay.data.People.kidsMode || !app.homeplay.ui.offLimits(roots[i]) }

    val wide = app.homeplay.ui.isWide()
    val pickTab: (Int) -> Unit = { i ->
        if (tab == i) {
            while (stacks[i].size > 1) stacks[i].removeAt(stacks[i].lastIndex)
        } else {
            tab = i
            Prefs.lastTab = i
        }
    }

    // Held sideways, the camera cut-out and any side buttons sit beside the page rather than above it.
    val sides = WindowInsets.displayCutout.union(WindowInsets.navigationBars).only(WindowInsetsSides.Horizontal)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxSize().windowInsetsPadding(sides)) {
        if (wide) app.homeplay.ui.SideTabs(tabs, tab, pickTab)
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                Column {
                    app.homeplay.ui.ServerBanner(onOpenSettings = { stack.add(Screen.SettingsPage("servers")) })
                    if (!app.homeplay.data.People.kidsMode) app.homeplay.ui.UpdateBanner()
                    MiniPlayer(onOpen = { coverFlies = Travel.book(Travel.MINI, Travel.FULL); nowPlaying = true }, player = player)
                    if (wide) Spacer(Modifier.navigationBarsPadding())
                    else app.homeplay.ui.GlassTabBar(tabs, selected = tab, onSelect = pickTab)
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
                                // The cover is doing the moving, so the pages just fade past each other.
                                Travel.booked != null && (hasHeader(targetState.third) || hasHeader(initialState.third)) ->
                                    fadeIn(tween(260)) togetherWith fadeOut(tween(200))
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
        }

        AnimatedVisibility(
            visible = nowPlaying,
            enter = if (coverFlies) fadeIn(tween(260)) else slideInVertically(tween(320)) { it },
            exit = if (coverFlies) fadeOut(tween(260)) else slideOutVertically(tween(260)) { it },
        ) {
            NowPlaying(onClose = { coverFlies = Travel.book(Travel.FULL, Travel.MINI); nowPlaying = false }, player = player)
        }

        app.homeplay.ui.TravelOverlay()
        app.homeplay.ui.FinishedHost()
        app.homeplay.ui.QuickMenuHost()
    }
}


/** Pages with a big cover at the top that a tapped cover can travel to. */
private fun hasHeader(s: Screen) = s is Screen.AlbumPage || s is Screen.PlaylistPage || s is Screen.MixPage || s is Screen.BookPage || s is Screen.PodcastPage

@Composable
private fun ScreenContent(screen: Screen) {
    if (app.homeplay.data.People.kidsMode && app.homeplay.ui.offLimits(screen)) {
        app.homeplay.ui.ScreenScaffold(title = "Ask a grown-up") { item { app.homeplay.ui.Message("This page isn't part of your profile.") } }
        return
    }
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
        Screen.Home -> app.homeplay.ui.HomeScreen()
        Screen.ReportProblem -> app.homeplay.ui.ReportProblemScreen()
        Screen.Discover -> app.homeplay.ui.DiscoverScreen()
        Screen.Downloads -> app.homeplay.ui.DownloadsScreen()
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
        is Screen.Collections -> app.homeplay.ui.CollectionsScreen(screen.libraryId)
        is Screen.CollectionPage -> app.homeplay.ui.CollectionScreen(screen)
        is Screen.SeriesPage -> SeriesScreen(screen.libraryId, screen.series)
        is Screen.AuthorList -> AuthorListScreen(screen.libraryId)
        is Screen.AuthorPage -> AuthorScreen(screen.libraryId, screen.author)
        is Screen.Recommended -> app.homeplay.ui.RecommendedScreen(screen.libraryId)
        is Screen.BookPage -> BookScreen(screen.item)
        is Screen.PodcastPage -> PodcastScreen(screen.item)
    }
}
