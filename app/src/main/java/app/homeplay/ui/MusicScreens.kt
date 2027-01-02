package app.homeplay.ui

import androidx.compose.foundation.layout.widthIn
import android.widget.Toast
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.ui.unit.em
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import app.homeplay.data.PinnedMusic
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.homeplay.data.Album
import app.homeplay.data.Artist
import app.homeplay.data.Navidrome
import app.homeplay.data.Prefs
import app.homeplay.data.Song
import app.homeplay.playback.Playback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

internal data class MusicHomeData(
    val newest: List<Album>,
    val recent: List<Album>,
    val frequent: List<Album>,
    val random: List<Album>,
    val playlists: List<app.homeplay.data.Playlist>,
)

@Composable
fun MusicHome() {
    val nav = LocalNav.current
    ScreenScaffold(
        title = "Music",
        actions = {
IconButton(onClick = { nav.push(Screen.Stats("music")) }) { Icon(Icons.Filled.BarChart, "Listening stats", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { nav.push(Screen.SearchAll) }) { Icon(Icons.Filled.Search, "Search everything", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { nav.push(Screen.Settings) }) { Icon(Icons.Filled.Settings, "Settings", tint = MaterialTheme.colorScheme.primary) }
        },
    ) {
        if (!Prefs.ndConfigured) {
            item { Message("Add your Navidrome server in Settings to see your music.", "Open Settings") { nav.push(Screen.SettingsPage("servers")) } }
            return@ScreenScaffold
        }
        item {
            var busy by remember { mutableStateOf(false) }
            LaunchedEffect(busy) {
                if (busy) {
                    runCatching { Playback.playSongs(Navidrome.randomSongs(150), 0) }
                    busy = false
                }
            }
            Column {
                HomeGreeting()
                MusicHomeTop { busy = true }
            }
        }
        item {
            Loader(
                cacheKey = "music-home",
                skeleton = Skeleton.SHELVES, load = {
                    coroutineScope {
                        val newest = async { Navidrome.albums("newest", 20) }
                        val recent = async { runCatching { Navidrome.albums("recent", 20) }.getOrDefault(emptyList()) }
                        val frequent = async { runCatching { Navidrome.albums("frequent", 20) }.getOrDefault(emptyList()) }
                        val random = async { runCatching { Navidrome.albums("random", 20) }.getOrDefault(emptyList()) }
                        val playlists = async { runCatching { Navidrome.playlists() }.getOrDefault(emptyList()) }
                        MusicHomeData(newest.await(), recent.await(), frequent.await(), random.await(), playlists.await())
                    }
                },
            ) { d -> MusicHomeBody(d) }
        }
    }
}

/** Quick links under the greeting. */
@Composable
private fun MusicHomeTop(onShuffle: () -> Unit) = MusicQuickLinks(onShuffle)

@Composable
internal fun MusicHomeBody(d: MusicHomeData) {
    val nav = LocalNav.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column {
        val hero = d.recent.firstOrNull() ?: d.newest.firstOrNull()
        if (hero != null) {
            Spacer(Modifier.height(20.dp))
            JumpBackInCard(hero, if (d.recent.isNotEmpty()) "JUMP BACK IN" else "NEW IN YOUR LIBRARY")
        }
        Loader(cacheKey = "daily-mixes", day = rememberToday(), load = { app.homeplay.data.Mixes.daily(ctx) }, error = { _, _ -> }, loading = {}) { mixes ->
            MixCards(mixes)
        }
        if (!app.homeplay.data.People.kidsMode) DiscoverCard()
        AlbumShelf("Recently Played", d.recent.drop(1)) { nav.push(Screen.AlbumList("Recently Played", "recent")) }
        AlbumShelf("Recently Added", d.newest, wide = true) { nav.push(Screen.AlbumList("Recently Added", "newest")) }
        if (d.playlists.isNotEmpty()) {
            ShelfHeader("Playlists") { nav.push(Screen.Playlists) }
            HorizontalTiles(d.playlists) { p ->
                CoverTile(Navidrome.coverUrl(p.coverArt, 400), p.name, "${p.songCount} songs", menu = { playlistMenu(p) }) { nav.push(Screen.PlaylistPage(p)) }
            }
        }
        AlbumShelf("Most Played", d.frequent) { nav.push(Screen.AlbumList("Most Played", "frequent")) }
        AlbumShelf("Rediscover", d.random) { nav.push(Screen.AlbumList("Rediscover", "random")) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun <T> HorizontalTiles(list: List<T>, tile: @Composable (T) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) { items(list) { tile(it) } }
}

@Composable
private fun AlbumShelf(title: String, albums: List<Album>, wide: Boolean = false, onSeeAll: () -> Unit) {
    if (albums.isEmpty()) return
    val nav = LocalNav.current
    ShelfHeader(title, onSeeAll)
    HorizontalTiles(albums) { a ->
        CoverTile(Navidrome.coverUrl(a.coverArt, 500), a.name, a.artist, width = if (wide) 200.dp else 152.dp, menu = { albumMenu(a, it) }) { nav.push(Screen.AlbumPage(a)) }
    }
}

@Composable
fun AlbumListScreen(title: String, type: String) {
    val nav = LocalNav.current
    val cols = gridColumns()
    val list = rememberLazyListState()
    val refresh = remember { PageRefresh() }
    val albums = rememberLoaded("albums-$type", refresh) { Navidrome.albums(type) }
    ScreenScaffold(title = title, state = list, refresh = refresh, overlay = {
        val all = (albums.state as? Load.Ok)?.value
        if (type == "alphabeticalByName" && all != null) LetterStrip(remember(all) { all.map { it.name } }, list) { 1 + it / cols }
    }) {
        loaded(albums, Skeleton.GRID) { all ->
            items(all.chunked(cols)) { row -> AlbumGridRow(row, cols) { nav.push(Screen.AlbumPage(it)) } }
        }
    }
}

@Composable
fun GenreAlbumsScreen(genre: String) {
    val nav = LocalNav.current
    val cols = gridColumns()
    ScreenScaffold(title = genre, largeTitle = false) {
        item {
            Loader("genre-$genre", skeleton = Skeleton.GRID, load = { Navidrome.albumsByGenre(genre) }) { albums ->
                Column {
                    CollectionBanner(genre, albums.take(3).map { Navidrome.coverUrl(it.coverArt, 400) }, "${albums.size} album${if (albums.size == 1) "" else "s"}")
                    Spacer(Modifier.height(6.dp))
                    albums.chunked(cols).forEach { row -> AlbumGridRow(row, cols) { nav.push(Screen.AlbumPage(it)) } }
                }
            }
        }
    }
}

@Composable
private fun AlbumGridRow(row: List<Album>, cols: Int, onClick: (Album) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        row.forEach { a ->
            Box(Modifier.weight(1f)) {
                CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, a.artist, width = 1000.dp, menu = { albumMenu(a, it) }) { onClick(a) }
            }
        }
        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
fun ArtistsScreen() {
    val nav = LocalNav.current
    val list = rememberLazyListState()
    val refresh = remember { PageRefresh() }
    val artists = rememberLoaded("artists", refresh) { Navidrome.artists() }
    ScreenScaffold(title = "Artists", state = list, refresh = refresh, overlay = {
        val all = (artists.state as? Load.Ok)?.value
        if (all != null) LetterStrip(remember(all) { all.map { it.name } }, list) { 1 + it }
    }) {
        loaded(artists, Skeleton.ROWS) { all ->
            items(all) { a ->
                Row(
                    Modifier.fillMaxWidth().clickable { nav.push(Screen.ArtistPage(a)) }.padding(horizontal = 20.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(Navidrome.coverUrl(a.coverArt, 150), Modifier.size(56.dp), shape = CircleShape, elevation = 4.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (a.albumCount == 1) "1 album" else "${a.albumCount} albums", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

internal data class ArtistData(val albums: List<Album>, val top: List<Song>)

@Composable
fun ArtistScreen(artist: Artist) {
    val scroll = rememberLazyListState()
    ScreenScaffold(title = artist.name, largeTitle = false, state = scroll, barAfter = portraitBarAfter()) {
        item {
            Loader("artist-${artist.id}", load = {
                coroutineScope {
                    val albums = async { Navidrome.artistAlbums(artist.id) }
                    val top = async { Navidrome.topSongs(artist.name, 10) }
                    ArtistData(albums.await(), top.await())
                }
            }) { d -> ArtistBody(artist, d, scroll) }
        }
    }
}

@Composable
private fun ArtistBody(artist: Artist, d: ArtistData, scroll: androidx.compose.foundation.lazy.LazyListState) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val lime = MaterialTheme.colorScheme.primary
    val current = rememberSnap()?.mediaId
    val photo = Navidrome.coverUrl(artist.coverArt, 1000)
    val colors = rememberArtPalette(photo)
    val albums = d.albums.sortedByDescending { it.year }
    suspend fun allSongs() = albums.flatMap { runCatching { Navidrome.album(it.id).second }.getOrDefault(emptyList()) }
    Column {
        // Hero
        PortraitHero(photo, artist.name, "ARTIST", colors, scroll) {
            val songCount = albums.sumOf { it.songCount }
            val mins = albums.sumOf { it.duration } / 60
            Text(
                listOfNotNull(
                    "${albums.size} release${if (albums.size == 1) "" else "s"}",
                    "$songCount songs".takeIf { songCount > 0 },
                    (if (mins >= 60) "${mins / 60} hr ${mins % 60} min" else "$mins min").takeIf { mins > 0 },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
            )
        }
        // Buttons
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Play", onClick = {
                scope.launch { val songs = d.top.ifEmpty { allSongs() }; if (songs.isNotEmpty()) Playback.playSongs(songs, 0) }
            }, icon = Icons.Filled.PlayArrow, primary = true, modifier = Modifier.weight(1f), enabled = albums.isNotEmpty())
            PillButton("Shuffle", onClick = {
                scope.launch { val songs = allSongs(); if (songs.isNotEmpty()) Playback.playSongs(songs, songs.indices.random(), shuffle = true) }
            }, icon = Icons.Filled.Shuffle, modifier = Modifier.weight(1f), enabled = albums.isNotEmpty())
            if (d.top.isNotEmpty()) {
                val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                Surface(
                    onClick = { Playback.startSongRadio(d.top.first()) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = lime,
                    interactionSource = source,
                    modifier = Modifier.size(48.dp).pressScale(source, 0.9f),
                ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Sensors, "Start radio from this artist", modifier = Modifier.size(22.dp)) } }
            }
        }
        Loader("artist-bio-${artist.id}", load = { Navidrome.artistBio(artist.id) }, error = { _, _ -> }, loading = {}) { Bio(it) }
        // Latest release
        albums.firstOrNull()?.let { latest ->
            HeroCard(
                art = Navidrome.coverUrl(latest.coverArt, 600),
                label = "LATEST RELEASE",
                title = latest.name,
                subtitle = listOfNotNull(latest.year.takeIf { it > 0 }?.toString(), "${latest.songCount} song${if (latest.songCount == 1) "" else "s"}").joinToString(" · "),
                onOpen = { nav.push(Screen.AlbumPage(latest)) },
                onPlay = { scope.launch { runCatching { Navidrome.album(latest.id).second }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { Playback.playSongs(it, 0) } } },
            )
        }
        // Popular
        if (d.top.isNotEmpty()) {
            var more by remember { mutableStateOf(false) }
            ShelfHeader("Popular")
            val shown = if (more) d.top else d.top.take(5)
            shown.forEachIndexed { i, so ->
                SongRow(so, index = i + 1, playing = current == "nd:${so.id}") { Playback.playSongs(d.top, i) }
            }
            if (!more && d.top.size > 5) {
                Text("Show more", style = MaterialTheme.typography.labelLarge, color = lime, modifier = Modifier.clickable { more = true }.padding(horizontal = 20.dp, vertical = 10.dp))
            }
        }
        val full = albums.drop(1).filter { it.songCount >= 5 }
        val singles = albums.drop(1).filter { it.songCount in 1..4 }
        if (full.isNotEmpty()) {
            ShelfHeader("Albums")
            TileRow(full) { a -> CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, if (a.year > 0) a.year.toString() else null, width = 156.dp, menu = { albumMenu(a, it) }) { nav.push(Screen.AlbumPage(a)) } }
        }
        if (singles.isNotEmpty()) {
            ShelfHeader("Singles and EPs")
            TileRow(singles) { a -> CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, if (a.year > 0) a.year.toString() else null, width = 132.dp, menu = { albumMenu(a, it) }) { nav.push(Screen.AlbumPage(a)) } }
        }
        Spacer(Modifier.height(28.dp))
    }
}


@Composable
fun GenresScreen() {
    val nav = LocalNav.current
    ScreenScaffold(title = "Genres") {
        item {
            Loader("genres", load = { Navidrome.genres() }) { genres ->
                Column {
                    genres.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { g ->
                                val h = (g.name.hashCode() and 0x7fffffff)
                                val glowAt = androidx.compose.ui.geometry.Offset(if (h % 2 == 0) 0f else 600f, if (h % 3 == 0) 0f else 300f)
                                val lime = MaterialTheme.colorScheme.primary
                                val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                Box(
                                    Modifier.weight(1f).height(104.dp).pressScale(source, 0.95f).clip(RoundedCornerShape(20.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(lime.copy(alpha = 0.10f + (h % 4) * 0.04f), Color.Transparent), center = glowAt, radius = 420f))
                                        .clickable(interactionSource = source, indication = null) { nav.push(Screen.GenreAlbums(g.name)) }
                                        .padding(16.dp),
                                ) {
                                    Text(g.name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart))
                                    Text("${g.albumCount}", color = lime, style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.TopEnd))
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistsScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val cols = gridColumns()
    var making by remember { mutableStateOf(false) }
    if (making) NewPlaylistSheet({ making = false }) { making = false; nav.push(Screen.PlaylistPage(it)) }
    ScreenScaffold(title = "Playlists") {
        item { PillButton("New playlist", onClick = { making = true }, icon = Icons.Filled.Add, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) }
        item {
            Loader("playlists", skeleton = Skeleton.GRID, load = { Navidrome.playlists() }) { lists ->
                if (lists.isEmpty()) {
                    Message("No playlists yet. Make one above, or press and hold any album and choose Add to a playlist.")
                } else {
                    Column {
                        lists.chunked(cols).forEach { row ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                row.forEach { p ->
                                    Box(Modifier.weight(1f)) {
                                        CoverTile(
                                            Navidrome.coverUrl(p.coverArt, 400), p.name,
                                            "${p.songCount} songs · ${if (p.duration >= 3600) "${p.duration / 3600} hr ${p.duration % 3600 / 60} min" else "${p.duration / 60} min"}",
                                            width = 1000.dp,
                                            onPlay = { scope.launch { runCatching { Navidrome.playlistSongs(p.id) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { Playback.playSongs(it, 0) } } },
                                            menu = { playlistMenu(p) },
                                        ) { nav.push(Screen.PlaylistPage(p)) }
                                    }
                                }
                                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ album and playlist pages

@Composable
fun AlbumScreen(album: Album) {
    val nav = LocalNav.current
    val cover = Navidrome.coverUrl(album.coverArt, 800)
    ScreenScaffold(title = album.name, largeTitle = false) {
        item {
            CollectionHeader(
                cover = cover,
                title = album.name,
                subtitle = album.artist,
                meta = listOfNotNull(
                    if (album.year > 0) album.year.toString() else null,
                    "${album.songCount} songs".takeIf { album.songCount > 0 },
                    (album.duration / 60).let { m -> if (m >= 60) "${m / 60} hr ${m % 60} min" else "$m min" }.takeIf { album.duration > 0 },
                ).joinToString(" · "),
                onSubtitle = if (album.artistId.isNotEmpty()) {
                    { nav.push(Screen.ArtistPage(Artist(album.artistId, album.artist, 0, album.coverArt))) }
                } else null,
            )
        }
        item {
            Loader("album-${album.id}", load = { Navidrome.album(album.id).second }) { songs ->
                Column {
                    SongListBody(songs, numbered = true, pinKey = "album:${album.id}", albumArtist = album.artist, footer = false)
                    AlbumFooter(album, songs)
                }
            }
        }
        if (album.artistId.isNotEmpty()) item {
            Loader("artist-albums-${album.artistId}", load = { Navidrome.artistAlbums(album.artistId) }, error = { _, _ -> }, loading = {}) { all ->
                val others = all.filter { it.id != album.id }.sortedByDescending { it.year }
                if (others.isNotEmpty()) Column {
                    ShelfHeader("More by ${album.artist}") { nav.push(Screen.ArtistPage(Artist(album.artistId, album.artist, 0, album.coverArt))) }
                    TileRow(others) { a -> CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, if (a.year > 0) a.year.toString() else null, width = 140.dp, menu = { albumMenu(a, it) }) { nav.push(Screen.AlbumPage(a)) } }
                    Spacer(Modifier.height(28.dp))
                }
            }
        }
    }
}

@Composable
fun PlaylistScreen(playlist: app.homeplay.data.Playlist) {
    val nav = LocalNav.current
    val cover = Navidrome.coverUrl(playlist.coverArt, 800)
    val key = "playlist-${playlist.id}"
    // The page was opened with the details as they were then, so what's changed here is remembered on top.
    var name by rememberSaveable { mutableStateOf(playlist.name) }
    var saved by remember { mutableStateOf<List<Song>?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var editing by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = editing) { editing = false }
    ScreenScaffold(title = name, largeTitle = false) {
        item {
            val mins = (saved?.sumOf { it.duration } ?: playlist.duration) / 60
            CollectionHeader(
                cover = cover, title = name, subtitle = "Playlist",
                meta = "${saved?.size ?: playlist.songCount} songs · " + if (mins >= 60) "${mins / 60} hr ${mins % 60} min" else "$mins min",
                onSubtitle = null,
            )
        }
        item {
            androidx.compose.runtime.key(version) {
                Loader(key, load = { Navidrome.playlistSongs(playlist.id) }) { songs ->
                    LaunchedEffect(songs) { saved = songs }
                    if (editing) PlaylistEditor(playlist, name, songs, onDone = { new ->
                        if (new != null) { name = new.first; LoadCache.put(key, new.second); version++ }
                        editing = false
                    }, onDeleted = { editing = false; nav.pop() })
                    else Column {
                        Featuring(songs)
                        if (songs.isEmpty()) Message("Nothing in here yet. Use the ⋯ next to any song, or press and hold an album, and choose Add to a playlist.")
                        else SongListBody(songs, numbered = false, pinKey = "playlist:${playlist.id}")
                        if (playlist.mine) PillButton("Edit playlist", onClick = { editing = true }, icon = Icons.Filled.Edit, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun DailyMixShelf(mixes: List<app.homeplay.data.Mixes.Mix>) {
    if (mixes.isEmpty()) return
    val nav = LocalNav.current
    Column {
        ShelfHeader("Your Daily Mixes")
        HorizontalTiles(mixes) { m ->
            CoverTile(Navidrome.coverUrl(m.coverArt, 400), m.title, m.subtitle, onPlay = { Playback.playSongs(m.songs, 0) }, menu = { mixMenu(m) }) { nav.push(Screen.MixPage(m)) }
        }
    }
}

@Composable
fun MixScreen(mix: app.homeplay.data.Mixes.Mix) {
    val cover = Navidrome.coverUrl(mix.coverArt, 800)
    ScreenScaffold(title = mix.title, largeTitle = false) {
        item { CollectionHeader(cover = cover, title = mix.title, subtitle = mix.subtitle, meta = "${mix.songs.size} songs · new mix every day", onSubtitle = null) }
        item { SongListBody(mix.songs, numbered = false) }
    }
}

/** Release details under an album's songs. */
@Composable
private fun AlbumFooter(album: Album, songs: List<Song>) {
    val mins = songs.sumOf { it.duration } / 60
    val facts = listOfNotNull(
        ("YEAR" to album.year.toString()).takeIf { album.year > 0 },
        "SONGS" to "${songs.size}",
        "LENGTH" to if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m",
        ("GENRE" to album.genre).takeIf { album.genre.isNotEmpty() },
    )
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 18.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        facts.forEachIndexed { i, (k, v) ->
            if (i > 0) Box(Modifier.width(1.dp).height(30.dp).background(MaterialTheme.colorScheme.outlineVariant))
            Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(k, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.1.em, fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** "Featuring" line: the artists who appear most, as small round faces. */
@Composable
private fun Featuring(songs: List<Song>) {
    val nav = LocalNav.current
    val top = songs.filter { it.artist.isNotBlank() }.groupBy { it.artist }.entries.sortedByDescending { it.value.size }
    if (top.size < 2) return
    val names = top.take(3).map { it.key }
    val rest = top.size - names.size
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width((28 + 18 * (top.take(3).size - 1)).dp).height(28.dp)) {
            top.take(3).forEachIndexed { i, e ->
                val so = e.value.first()
                Cover(
                    Navidrome.coverUrl(so.coverArt, 120),
                    Modifier.padding(start = (18 * i).dp).size(28.dp).border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                        .clickable(enabled = so.artistId.isNotEmpty()) { nav.push(Screen.ArtistPage(Artist(so.artistId, so.artist, 0, so.coverArt))) },
                    shape = CircleShape,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            "Featuring " + names.joinToString(", ") + if (rest > 0) " and $rest more" else "",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CollectionHeader(cover: String?, title: String, subtitle: String, meta: String, onSubtitle: (() -> Unit)?) =
    PageHero(cover, title, subtitle, meta, onSubtitle = onSubtitle)

@Composable
private fun SongListBody(songs: List<Song>, numbered: Boolean, pinKey: String? = null, albumArtist: String? = null, footer: Boolean = true) {
    val current = rememberSnap()?.mediaId
    Column {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp).widthIn(max = 460.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton("Play", onClick = { Playback.playSongs(songs, 0) }, icon = Icons.Filled.PlayArrow, primary = true, modifier = Modifier.weight(1f), enabled = songs.isNotEmpty())
            PillButton("Shuffle", onClick = { Playback.playSongs(songs, songs.indices.random(), shuffle = true) }, icon = Icons.Filled.Shuffle, modifier = Modifier.weight(1f), enabled = songs.isNotEmpty())
        }
        if (pinKey != null) KeepOnPhoneRow(pinKey, songs)
        songs.forEachIndexed { i, s ->
            SongRow(s, index = if (numbered) (s.track.takeIf { it > 0 } ?: (i + 1)) else null, playing = current == "nd:${s.id}", albumArtist = albumArtist) {
                Playback.playSongs(songs, i)
            }
        }
        val minutes = songs.sumOf { it.duration } / 60
        if (footer) Text(
            "${songs.size} songs, ${if (minutes >= 60) "${minutes / 60} hr ${minutes % 60} min" else "$minutes minutes"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
    }
}

@Composable
fun SongRow(s: Song, index: Int?, playing: Boolean, albumArtist: String? = null, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var rating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val playingNow = playing && (rememberSnap()?.playWhenReady == true)
    val ctx = LocalContext.current
    val queue = { next: Boolean ->
        val ok = if (next) Playback.playNext(s) else Playback.addToQueue(s)
        if (!ok) Toast.makeText(ctx, Playback.NOT_MUSIC, Toast.LENGTH_SHORT).show()
    }
    val isLoved = Navidrome.isLoved(s)
    val love: () -> Unit = {
        scope.launch {
            runCatching { Navidrome.setLoved(s.id, !isLoved) }
                .onFailure { Toast.makeText(ctx, "Couldn't save that. ${friendlyError(it.message ?: "")}", Toast.LENGTH_SHORT).show() }
        }
    }
    val rowBg by androidx.compose.animation.animateColorAsState(if (playing) MaterialTheme.colorScheme.primary.copy(alpha = 0.09f) else Color.Transparent, label = "rowBg")
    SwipeRow(
        right = SwipeSide("Play next", Icons.AutoMirrored.Filled.PlaylistPlay, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.primary) { queue(true) },
        left = SwipeSide(if (isLoved) "Unlove" else "Love", if (isLoved) Icons.Filled.FavoriteBorder else Icons.Filled.Favorite, Lime, Ink, love),
    ) {
    Row(
        Modifier.fillMaxWidth().easeIn().padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(rowBg)
            .clickable(onClick = onClick).padding(start = 12.dp, end = 0.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Box(Modifier.width(30.dp)) {
                if (playing) PlayingBars(MaterialTheme.colorScheme.primary, Modifier.size(16.dp), playingNow)
                else Text("$index", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Box(contentAlignment = Alignment.Center) {
                Cover(Navidrome.coverUrl(s.coverArt, 120), Modifier.size(48.dp), corner = 10.dp)
                if (playing) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.45f)))
                    PlayingBars(MaterialTheme.colorScheme.primary, Modifier.size(18.dp), playingNow)
                }
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                s.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sameArtist = albumArtist != null && s.artist.equals(albumArtist, ignoreCase = true)
            if (!sameArtist) Text(
                if (index == null || albumArtist != null) s.artist else "${s.artist} · ${fmt(s.duration.toDouble())}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (albumArtist != null) {
            Text(fmt(s.duration.toDouble()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Start radio") }, onClick = { Playback.startSongRadio(s); menu = false })
                DropdownMenuItem(text = { Text("Play next") }, onClick = { queue(true); menu = false })
                DropdownMenuItem(text = { Text("Add to queue") }, onClick = { queue(false); menu = false })
                DropdownMenuItem(text = { Text("Add to a playlist") }, onClick = { PlaylistPicker.asking = PlaylistPicker.Ask(s.title, listOf(s)); menu = false })
                val loved = Navidrome.isLoved(s)
                DropdownMenuItem(
                    text = { Text(if (loved) "Unlove" else "Love") },
                    leadingIcon = { Icon(if (loved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, null) },
                    onClick = { love(); menu = false },
                )
                DropdownMenuItem(text = { Text("Rate…") }, onClick = { rating = true; menu = false })
            }
        }
    }
    }
    if (rating) RateDialog(s) { rating = false }
}

/** Pick 1 to 5 stars for a song. Saved in Navidrome. */
@Composable
fun RateDialog(s: Song, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var stars by remember { mutableIntStateOf(Navidrome.ratingOf(s)) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Rate \"${s.title}\"") },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                (1..5).forEach { n ->
                    IconButton(onClick = { stars = if (stars == n) 0 else n }) {
                        Icon(
                            if (n <= stars) Icons.Filled.Star else Icons.Filled.StarBorder,
                            "$n stars",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { scope.launch { runCatching { Navidrome.setRating(s.id, stars) } }; onDone() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

/** "Keep on phone" switch for a playlist or album, with how much is saved so far. */
@Composable
private fun KeepOnPhoneRow(pinKey: String, songs: List<Song>) {
    val ctx = LocalContext.current
    var pinned by remember { mutableStateOf(PinnedMusic.isPinned(pinKey)) }
    val tick = rememberTicker()
    val status = remember(tick, pinned, songs) { PinnedMusic.status(ctx, songs) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (pinned && status.onPhone == status.total) Icons.Filled.DownloadDone else Icons.Filled.Download,
            null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Keep on phone", style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    !pinned -> "Saves every song so it plays with no signal"
                    status.onPhone == status.total -> "All ${status.total} songs saved"
                    else -> "${status.onPhone} of ${status.total} saved" + if (Prefs.pinOnMobile) "" else ", rest on Wi-Fi"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = pinned, onCheckedChange = { pinned = it; PinnedMusic.setPinned(ctx, pinKey, it) })
    }
}

@Composable
fun LovedSongsScreen() {
    ScreenScaffold(title = "Loved Songs") {
        item {
            Loader("loved", load = { Navidrome.lovedSongs() }) { songs ->
                if (songs.isEmpty()) Message("Songs you love show up here. Tap ⋯ next to any song, or the heart in the player.")
                else SongListBody(songs, numbered = false)
            }
        }
    }
}

// ------------------------------------------------------------ search

@Composable
fun MusicSearchScreen() {
    val nav = LocalNav.current
    var query by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<Navidrome.SearchResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query) {
        if (query.isBlank()) {
            result = null
            return@LaunchedEffect
        }
        delay(350)
        try {
            result = Navidrome.search(query)
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Search failed"
        }
    }

    ScreenScaffold(title = "Search") {
        item {
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                placeholder = { Text("Artists, albums, songs") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            )
        }
        error?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 20.dp)) } }
        val r = result ?: return@ScreenScaffold
        if (r.artists.isNotEmpty()) {
            shelf("artists", "Artists", r.artists) { a ->
                CoverTile(Navidrome.coverUrl(a.coverArt, 300), a.name, null, width = 110.dp, circle = true) { nav.push(Screen.ArtistPage(a)) }
            }
        }
        shelf("albums", "Albums", r.albums) { a ->
            CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, a.artist, width = 140.dp, menu = { albumMenu(a, it) }) { nav.push(Screen.AlbumPage(a)) }
        }
        if (r.songs.isNotEmpty()) {
            item { ShelfHeader("Songs") }
            itemsIndexed(r.songs) { i, s -> SongRow(s, index = null, playing = false) { Playback.playSongs(r.songs, i) } }
        }
        if (r.artists.isEmpty() && r.albums.isEmpty() && r.songs.isEmpty()) {
            item { Message("Nothing found for \"$query\".") }
        }
    }
}

