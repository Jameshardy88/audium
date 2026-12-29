package app.homeplay.ui

import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Download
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.text.style.TextAlign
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
            Column(Modifier.padding(top = 4.dp)) {
                BrowseRow(Icons.Filled.Person, "Artists") { nav.push(Screen.Artists) }
                BrowseRow(Icons.Filled.Album, "Albums") { nav.push(Screen.AlbumList("Albums", "alphabeticalByName")) }
                BrowseRow(Icons.Filled.Category, "Genres") { nav.push(Screen.Genres) }
                BrowseRow(Icons.AutoMirrored.Filled.QueueMusic, "Playlists") { nav.push(Screen.Playlists) }
                BrowseRow(Icons.Filled.Favorite, "Loved Songs") { nav.push(Screen.LovedSongs) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                var busy by remember { mutableStateOf(false) }
                LaunchedEffect(busy) {
                    if (busy) {
                        runCatching { Playback.playSongs(Navidrome.randomSongs(150), 0) }
                        busy = false
                    }
                }
                PillButton("Shuffle all", onClick = { busy = true }, icon = Icons.Filled.Shuffle, primary = true, modifier = Modifier.weight(1f))
            }
        }
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            Loader(cacheKey = "daily-mixes", load = { app.homeplay.data.Mixes.daily(ctx) }, error = { _, _ -> }, loading = {}) { mixes ->
                DailyMixShelf(mixes)
            }
        }
        item {
            Loader(
                cacheKey = "music-home",
                load = {
                    coroutineScope {
                        val newest = async { Navidrome.albums("newest", 20) }
                        val recent = async { runCatching { Navidrome.albums("recent", 20) }.getOrDefault(emptyList()) }
                        val frequent = async { runCatching { Navidrome.albums("frequent", 20) }.getOrDefault(emptyList()) }
                        val random = async { runCatching { Navidrome.albums("random", 20) }.getOrDefault(emptyList()) }
                        val playlists = async { runCatching { Navidrome.playlists() }.getOrDefault(emptyList()) }
                        MusicHomeData(newest.await(), recent.await(), frequent.await(), random.await(), playlists.await())
                    }
                },
            ) { d ->
                Column {
                    AlbumShelf("Recently Added", d.newest) { nav.push(Screen.AlbumList("Recently Added", "newest")) }
                    AlbumShelf("Recently Played", d.recent) { nav.push(Screen.AlbumList("Recently Played", "recent")) }
                    if (d.playlists.isNotEmpty()) {
                        ShelfHeader("Playlists") { nav.push(Screen.Playlists) }
                        HorizontalTiles(d.playlists) { p ->
                            CoverTile(Navidrome.coverUrl(p.coverArt, 400), p.name, "${p.songCount} songs") { nav.push(Screen.PlaylistPage(p)) }
                        }
                    }
                    AlbumShelf("Most Played", d.frequent) { nav.push(Screen.AlbumList("Most Played", "frequent")) }
                    AlbumShelf("Rediscover", d.random) { nav.push(Screen.AlbumList("Rediscover", "random")) }
                }
            }
        }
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
private fun AlbumShelf(title: String, albums: List<Album>, onSeeAll: () -> Unit) {
    if (albums.isEmpty()) return
    val nav = LocalNav.current
    ShelfHeader(title, onSeeAll)
    HorizontalTiles(albums) { a ->
        CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, a.artist) { nav.push(Screen.AlbumPage(a)) }
    }
}

@Composable
fun AlbumListScreen(title: String, type: String) {
    val nav = LocalNav.current
    val cols = gridColumns()
    ScreenScaffold(title = title) {
        item {
            Loader("albums-$type", load = { Navidrome.albums(type) }) { albums ->
                Column { albums.chunked(cols).forEach { row -> AlbumGridRow(row, cols) { nav.push(Screen.AlbumPage(it)) } } }
            }
        }
    }
}

@Composable
fun GenreAlbumsScreen(genre: String) {
    val nav = LocalNav.current
    val cols = gridColumns()
    ScreenScaffold(title = genre) {
        item {
            Loader("genre-$genre", load = { Navidrome.albumsByGenre(genre) }) { albums ->
                Column { albums.chunked(cols).forEach { row -> AlbumGridRow(row, cols) { nav.push(Screen.AlbumPage(it)) } } }
            }
        }
    }
}

@Composable
private fun AlbumGridRow(row: List<Album>, cols: Int, onClick: (Album) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        row.forEach { a ->
            Box(Modifier.weight(1f)) {
                CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, a.artist, width = 1000.dp) { onClick(a) }
            }
        }
        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
fun ArtistsScreen() {
    val nav = LocalNav.current
    ScreenScaffold(title = "Artists") {
        item {
            Loader("artists", load = { Navidrome.artists() }) { artists ->
                Column {
                    artists.forEach { a ->
                        Row(
                            Modifier.fillMaxWidth().clickable { nav.push(Screen.ArtistPage(a)) }.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Cover(Navidrome.coverUrl(a.coverArt, 150), Modifier.size(48.dp), shape = CircleShape)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (a.albumCount == 1) "1 album" else "${a.albumCount} albums", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ArtistScreen(artist: Artist) {
    val nav = LocalNav.current
    val cols = gridColumns()
    ScreenScaffold(title = artist.name, largeTitle = false) {
        item {
            Box {
                ArtBackdrop(Navidrome.coverUrl(artist.coverArt, 600))
                Column(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(top = 64.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Cover(Navidrome.coverUrl(artist.coverArt, 600), Modifier.size(180.dp), shape = CircleShape, elevation = 16.dp)
                    Spacer(Modifier.height(16.dp))
                    Text(artist.name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                }
            }
        }
        item {
            Loader("artist-${artist.id}", load = { Navidrome.artistAlbums(artist.id) }) { albums ->
                Column {
                    var busy by remember { mutableStateOf(false) }
                    LaunchedEffect(busy) {
                        if (busy) {
                            runCatching {
                                val songs = albums.flatMap { Navidrome.album(it.id).second }
                                Playback.playSongs(songs, songs.indices.random(), shuffle = true)
                            }
                            busy = false
                        }
                    }
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                        PillButton("Shuffle", onClick = { busy = true }, icon = Icons.Filled.Shuffle, primary = true, modifier = Modifier.fillMaxWidth(), enabled = albums.isNotEmpty())
                    }
                    ShelfHeader("Albums")
                    albums.chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { a ->
                                Box(Modifier.weight(1f)) {
                                    CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, if (a.year > 0) a.year.toString() else null, width = 1000.dp) {
                                        nav.push(Screen.AlbumPage(a))
                                    }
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

private val genreColors = listOf(
    0xFF6E3BFF, 0xFFFF375F, 0xFF0A84FF, 0xFF30B0C7, 0xFFFF9F0A, 0xFF34C759, 0xFFBF5AF2, 0xFFFF6B3D, 0xFF5E5CE6, 0xFFAC8E68,
)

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
                                val c = Color(genreColors[(g.name.hashCode() and 0x7fffffff) % genreColors.size])
                                Box(
                                    Modifier.weight(1f).height(96.dp).clip(RoundedCornerShape(12.dp))
                                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c, c.copy(alpha = 0.65f))))
                                        .clickable { nav.push(Screen.GenreAlbums(g.name)) }
                                        .padding(14.dp),
                                ) {
                                    Text(g.name, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart))
                                    Text("${g.albumCount}", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.TopEnd))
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
    val cols = gridColumns()
    ScreenScaffold(title = "Playlists") {
        item {
            Loader("playlists", load = { Navidrome.playlists() }) { lists ->
                if (lists.isEmpty()) {
                    Message("No playlists yet. Make one in Navidrome and it will show up here.")
                } else {
                    Column {
                        lists.chunked(cols).forEach { row ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                row.forEach { p ->
                                    Box(Modifier.weight(1f)) {
                                        CoverTile(Navidrome.coverUrl(p.coverArt, 400), p.name, "${p.songCount} songs", width = 1000.dp) { nav.push(Screen.PlaylistPage(p)) }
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
                meta = listOfNotNull(album.genre.ifEmpty { null }, if (album.year > 0) album.year.toString() else null).joinToString(" · "),
                onSubtitle = if (album.artistId.isNotEmpty()) {
                    { nav.push(Screen.ArtistPage(Artist(album.artistId, album.artist, 0, album.coverArt))) }
                } else null,
            )
        }
        item {
            Loader("album-${album.id}", load = { Navidrome.album(album.id).second }) { songs ->
                SongListBody(songs, numbered = true, pinKey = "album:${album.id}")
            }
        }
    }
}

@Composable
fun PlaylistScreen(playlist: app.homeplay.data.Playlist) {
    val cover = Navidrome.coverUrl(playlist.coverArt, 800)
    ScreenScaffold(title = playlist.name, largeTitle = false) {
        item { CollectionHeader(cover = cover, title = playlist.name, subtitle = "Playlist", meta = "", onSubtitle = null) }
        item {
            Loader("playlist-${playlist.id}", load = { Navidrome.playlistSongs(playlist.id) }) { songs ->
                SongListBody(songs, numbered = false, pinKey = "playlist:${playlist.id}")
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
            CoverTile(Navidrome.coverUrl(m.coverArt, 400), m.title, m.subtitle, onPlay = { Playback.playSongs(m.songs, 0) }) { nav.push(Screen.MixPage(m)) }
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

@Composable
private fun CollectionHeader(cover: String?, title: String, subtitle: String, meta: String, onSubtitle: (() -> Unit)?) {
    Box {
        ArtBackdrop(cover)
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Cover(cover, Modifier.fillMaxWidth(0.66f).aspectRatio(1f), corner = 12.dp, elevation = 24.dp)
            Spacer(Modifier.height(20.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp).let { if (onSubtitle != null) it.clickable(onClick = onSubtitle) else it },
            )
            if (meta.isNotEmpty()) {
                Text(meta.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun SongListBody(songs: List<Song>, numbered: Boolean, pinKey: String? = null) {
    val current = rememberSnap()?.mediaId
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton("Play", onClick = { Playback.playSongs(songs, 0) }, icon = Icons.Filled.PlayArrow, modifier = Modifier.weight(1f), enabled = songs.isNotEmpty())
            PillButton("Shuffle", onClick = { Playback.playSongs(songs, songs.indices.random(), shuffle = true) }, icon = Icons.Filled.Shuffle, modifier = Modifier.weight(1f), enabled = songs.isNotEmpty())
        }
        if (pinKey != null) KeepOnPhoneRow(pinKey, songs)
        songs.forEachIndexed { i, s ->
            SongRow(s, index = if (numbered) (s.track.takeIf { it > 0 } ?: (i + 1)) else null, playing = current == "nd:${s.id}") {
                Playback.playSongs(songs, i)
            }
        }
        val minutes = songs.sumOf { it.duration } / 60
        Text(
            "${songs.size} songs, ${if (minutes >= 60) "${minutes / 60} hr ${minutes % 60} min" else "$minutes minutes"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
    }
}

@Composable
fun SongRow(s: Song, index: Int?, playing: Boolean, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var rating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Box(Modifier.width(30.dp)) {
                if (playing) Icon(Icons.Filled.Equalizer, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                else Text("$index", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Cover(Navidrome.coverUrl(s.coverArt, 120), Modifier.size(46.dp), corner = 6.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                s.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (index == null) s.artist else "${s.artist} · ${fmt(s.duration.toDouble())}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Start radio") }, onClick = { Playback.startSongRadio(s); menu = false })
                DropdownMenuItem(text = { Text("Play next") }, onClick = { Playback.playNext(s); menu = false })
                DropdownMenuItem(text = { Text("Add to queue") }, onClick = { Playback.addToQueue(s); menu = false })
                val loved = Navidrome.isLoved(s)
                DropdownMenuItem(
                    text = { Text(if (loved) "Unlove" else "Love") },
                    leadingIcon = { Icon(if (loved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, null) },
                    onClick = { scope.launch { runCatching { Navidrome.setLoved(s.id, !loved) } }; menu = false },
                )
                DropdownMenuItem(text = { Text("Rate…") }, onClick = { rating = true; menu = false })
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
            CoverTile(Navidrome.coverUrl(a.coverArt, 400), a.name, a.artist, width = 140.dp) { nav.push(Screen.AlbumPage(a)) }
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

