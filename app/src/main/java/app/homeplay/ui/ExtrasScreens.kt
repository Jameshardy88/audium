package app.homeplay.ui

import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.lazy.items
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.homeplay.data.Abs
import app.homeplay.data.PodcastResult
import app.homeplay.data.Prefs
import app.homeplay.data.Radio
import app.homeplay.data.Station
import app.homeplay.playback.AudioFx
import app.homeplay.playback.Playback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String) {
    TextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (value.isEmpty()) null else {
            { IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Close, "Clear") } }
        },
        singleLine = true,
        shape = RoundedCornerShape(50),
        colors = TextFieldDefaults.colors(
            cursorColor = MaterialTheme.colorScheme.primary,
            focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    )
}

// ---------------------------------------------------------------- Radio tab

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RadioHome() {
    val nav = LocalNav.current
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Station>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    val now = rememberSnap()
    val playing = now?.mediaId

    LaunchedEffect(query) {
        if (query.isBlank()) { results = null; return@LaunchedEffect }
        delay(400)
        try {
            results = Radio.search(query.trim()); error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Couldn't search stations: ${e.message}"
        }
    }

    ScreenScaffold(
        title = "Radio",
        actions = {
IconButton(onClick = { nav.push(Screen.Stats("radio")) }) { Icon(Icons.Filled.BarChart, "Listening stats", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { nav.push(Screen.SearchAll) }) { Icon(Icons.Filled.Search, "Search everything", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { nav.push(Screen.Settings) }) { Icon(Icons.Filled.Settings, "Settings", tint = MaterialTheme.colorScheme.primary) }
        },
    ) {
        item { SearchField(query, { query = it }, "Search stations, e.g. Planet Rock") }
        if (query.isBlank()) item {
            QuickLinks(listOf(
                QuickLink("Add by link", Icons.Filled.Add) { adding = true },
                QuickLink("Search everything", Icons.Filled.Search) { nav.push(Screen.SearchAll) },
            ))
        }
        if (query.isNotBlank()) {
            error?.let { e -> item { Message(e) } }
            val r = results
            if (r == null && error == null) item { CenteredSpinner() }
            if (r != null && r.isEmpty()) item { Message("No stations found.") }
            r?.forEach { s -> item(key = "r-${s.id}") { StationRow(s, playing == "radio:${s.id}") } }
            return@ScreenScaffold
        }
        if (Radio.favourites.isNotEmpty()) {
            val current = Radio.favourites.firstOrNull { playing == "radio:${it.id}" }
            val hero = current ?: Radio.favourites.first()
            item {
                Spacer(Modifier.height(20.dp))
                HeroCard(
                    art = hero.logo.ifEmpty { null },
                    label = if (current != null) "ON AIR NOW" else "YOUR STATION",
                    title = hero.name,
                    // The song on air, when the station says what it is.
                    subtitle = now?.title?.takeIf { current != null && now.isRadio && it != hero.name } ?: listOf(hero.tags.split(",").firstOrNull().orEmpty().trim(), hero.country).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { "Live radio" },
                    playLabel = if (current != null) "Playing" else "Listen live",
                    onOpen = { Playback.playStation(hero) },
                    onPlay = { if (current == null) Playback.playStation(hero) },
                    fallbackIcon = Icons.Filled.Radio,
                )
            }
            item { ShelfHeader("Your Stations") }
            item {
                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(Radio.favourites, key = { it.id }) { st -> StationTile(st, playing == "radio:${st.id}") }
                }
            }
        } else {
            item {
                Text(
                    "Tap the star on a station to keep it here. Search above for any station, or tap + to paste a stream link.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
        item { ShelfHeader("Popular Near You") }
        item {
            val cols = gridColumns()
            Loader("radio-popular", skeleton = Skeleton.GRID, load = { Radio.popular() }) { list ->
                Column {
                    list.chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { st -> StationTile(st, playing == "radio:${st.id}", Modifier.weight(1f)) }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { adding = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            dragHandle = {
                Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
            },
        ) {
            SheetTitle("Add a station", "Paste the station's stream link. It's usually on the station's website, often ending in .mp3, .aac or .m3u8.")
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetField(name, { name = it }, "Station name", Icons.Filled.Radio)
                SheetField(url, { url = it.trim() }, "Stream link", Icons.Filled.Link, KeyboardType.Uri)
                val ok = url.startsWith("http")
                if (url.isNotEmpty() && !ok) Text("The link should start with http:// or https://", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("Try it", onClick = {
                        Playback.playStation(Station("try:${url.hashCode()}", name.ifBlank { "New station" }, url, "", "", "", false))
                    }, icon = Icons.Filled.PlayArrow, enabled = ok, modifier = Modifier.weight(1f))
                    PillButton("Add", onClick = { Radio.addCustom(name, url); adding = false }, icon = Icons.Filled.Add, primary = true, enabled = ok, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(20.dp))
        }
    }
}

/** A rounded text box for sheets, with an icon. */
@Composable
internal fun SheetField(value: String, onChange: (String) -> Unit, label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, keyboard: KeyboardType = KeyboardType.Text) {
    TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        leadingIcon = { Icon(icon, null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false),
        shape = RoundedCornerShape(18.dp),
        colors = TextFieldDefaults.colors(
            cursorColor = MaterialTheme.colorScheme.primary,
            focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
            focusedLabelColor = MaterialTheme.colorScheme.primary,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** A station as a big rounded tile: logo on a wash of its own colours, live badge while playing, star to keep it. */
@Composable
internal fun StationTile(s: Station, playing: Boolean, modifier: Modifier = Modifier.width(168.dp)) {
    val logo = s.logo.ifEmpty { null }
    val palette = rememberArtPalette(logo)
    val base = colourFor(s.name)
    val top = palette?.getOrNull(0) ?: base
    val bottom = palette?.getOrNull(2) ?: base.copy(alpha = 0.55f)
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val round = RoundedCornerShape(28.dp)
    Column(modifier.easeIn()) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).pressScale(source, 0.95f)
                .shadow(if (playing) 18.dp else 6.dp, round, ambientColor = top, spotColor = top)
                .clip(round)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(top.copy(alpha = 0.95f), bottom.copy(alpha = 0.7f))))
                .then(if (playing) Modifier.border(2.dp, Lime, round) else Modifier)
                .clickable(interactionSource = source, indication = null) { Playback.playStation(s) },
            contentAlignment = Alignment.Center,
        ) {
            // No logo, or one that won't load: the station's initials instead.
            Text(
                s.name.split(" ").mapNotNull { it.firstOrNull { c -> c.isLetterOrDigit() }?.uppercase() }.take(2).joinToString(""),
                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.04).em),
                color = Color.White.copy(alpha = 0.9f),
            )
            if (logo != null) coil.compose.AsyncImage(
                model = logo, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(0.62f).shadow(14.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)),
            )
            if (playing) {
                Surface(shape = RoundedCornerShape(8.dp), color = Lime, contentColor = Ink, modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
                    Text("LIVE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            val fav = Radio.isFavourite(s)
            Box(
                Modifier.align(Alignment.TopEnd).size(48.dp).clip(CircleShape).clickable(onClickLabel = if (fav) "Remove from your stations" else "Add to your stations") { Radio.toggleFavourite(s) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, if (fav) "One of your stations" else "Not one of your stations", tint = Color.White.copy(alpha = if (fav) 1f else 0.8f), modifier = Modifier.size(22.dp))
            }
        }
        Text(
            s.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 9.dp),
        )
        val sub = s.tags.split(",").firstOrNull().orEmpty().trim().replaceFirstChar { it.uppercase() }.ifEmpty { s.country }
        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun StationRow(s: Station, playing: Boolean) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { Playback.playStation(s) }.padding(start = 20.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Radio, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                if (s.logo.isNotEmpty()) Cover(s.logo, Modifier.size(56.dp), corner = 16.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    s.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = listOf(s.tags, s.country).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotEmpty()) {
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (playing) Icon(Icons.Filled.Equalizer, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            val fav = Radio.isFavourite(s)
            IconButton(onClick = { Radio.toggleFavourite(s) }) {
                Icon(
                    if (fav) Icons.Filled.Star else Icons.Filled.StarBorder,
                    if (fav) "Remove from your stations" else "Add to your stations",
                    tint = if (fav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(Modifier.padding(start = 90.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

// ---------------------------------------------------------------- Equaliser

@Composable
fun EqualizerScreen() {
    ScreenScaffold(title = "Equaliser") {
        if (!AudioFx.available) {
            item { Message("The equaliser isn't available on this phone.") }
            return@ScreenScaffold
        }
        item {
            GroupTitle("SOUND")
            Group {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Equaliser", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(checked = AudioFx.enabled, onCheckedChange = { AudioFx.turnOn(it) })
                }
            }
            GroupFooter("Shapes the sound of music, books, podcasts and radio. Changes apply straight away.")
        }
        if (AudioFx.presets.isNotEmpty()) {
            item {
                GroupTitle("PRESETS")
                ChipRow {
                    item { Chip("Flat", selected = AudioFx.preset < 0 && AudioFx.bands.all { it.level == 0 }) { AudioFx.flat() } }
                    AudioFx.presets.forEachIndexed { i, name ->
                        item { Chip(name, selected = AudioFx.preset == i) { AudioFx.usePreset(i) } }
                    }
                }
            }
        }
        item {
            GroupTitle("BANDS")
            Group {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    val r = AudioFx.range
                    AudioFx.bands.forEachIndexed { i, b ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (b.hz >= 1000) "${b.hz / 1000}k" else "${b.hz}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.width(44.dp),
                            )
                            Slider(
                                value = b.level.toFloat(),
                                onValueChange = { AudioFx.setBand(i, it.toInt()) },
                                valueRange = r.first.toFloat()..r.last.toFloat(),
                                enabled = AudioFx.enabled,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "%+.0f dB".format(b.level / 100f),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(52.dp).padding(start = 6.dp),
                            )
                        }
                    }
                }
            }
        }
        if (AudioFx.bassAvailable) {
            item {
                GroupTitle("BASS BOOST")
                Group {
                    Slider(
                        value = AudioFx.bassStrength.toFloat(),
                        onValueChange = { AudioFx.setBass(it.toInt()) },
                        valueRange = 0f..1000f,
                        enabled = AudioFx.enabled,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(60.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- Find podcasts

@Composable
fun PodcastSearchScreen() {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PodcastResult>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var genre by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }

    LaunchedEffect(query) {
        if (query.isBlank()) { results = null; return@LaunchedEffect }
        delay(450)
        try {
            results = Abs.searchPodcasts(query.trim()); error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Search failed: ${e.message}"
        }
    }

    ScreenScaffold(title = "Find Podcasts") {
        item { SearchField(query, { query = it }, "Search all podcasts") }
        if (query.isBlank()) {
            item {
                ChipRow { items(app.homeplay.data.PodcastCharts.GENRES) { (id, name) -> Chip(name, id == genre) { genre = id } } }
            }
            item {
                Loader("charts-$genre", load = { app.homeplay.data.PodcastCharts.top(genre) }) { list ->
                    Column {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(38.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.TrendingUp, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("UK top ${list.size}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text("Tap Add and new episodes download to your NAS by themselves.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        list.forEachIndexed { i, p -> PodcastResultRow(p, rank = i + 1) }
                        Spacer(Modifier.height(40.dp))
                    }
                }
            }
            return@ScreenScaffold
        }
        error?.let { e -> item { ErrorState(e) { val q = query; query = ""; query = q } } }
        val r = results
        if (r == null && error == null) item { CenteredSpinner() }
        if (r != null && r.isEmpty()) item { Message("Nothing found for \"$query\". Try the show's name, or fewer words.", icon = Icons.Filled.Search, title = "No shows found") }
        r?.forEach { p -> item(key = p.feedUrl) { PodcastResultRow(p) } }
    }
}

/** Shows added during this visit, so every list shows "Added". */
private val addedFeeds = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
private var addingFeed by mutableStateOf<String?>(null)

@Composable
private fun PodcastResultRow(p: PodcastResult, rank: Int = 0) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (rank > 0) {
            Text(
                "$rank",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (rank <= 3) FontWeight.ExtraBold else FontWeight.Medium),
                color = if (rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(32.dp),
            )
        }
        Cover(p.cover, Modifier.size(68.dp), corner = 14.dp, elevation = 6.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(p.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(p.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(p.genres.firstOrNull(), p.episodeCount.takeIf { it > 0 }?.let { "$it episodes" }).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        val done = addedFeeds[p.feedUrl] == true
        Surface(
            onClick = {
                if (done || addingFeed != null) return@Surface
                addingFeed = p.feedUrl
                scope.launch {
                    try {
                        val lib = Prefs.podcastLibraryId.ifEmpty { null } ?: Abs.libraries("podcast").firstOrNull()?.id
                        if (lib == null) {
                            nav.push(Screen.PodcastSetup)
                            return@launch
                        }
                        Abs.subscribe(lib, p.feedUrl, cover = p.cover)
                        addedFeeds[p.feedUrl] = true
                        LoadCache.clear()
                        Toast.makeText(ctx, "Added ${p.title}. Episodes are downloading to your NAS.", Toast.LENGTH_LONG).show()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Toast.makeText(ctx, "Couldn't add: ${e.message}", Toast.LENGTH_LONG).show()
                    } finally {
                        addingFeed = null
                    }
                }
            },
            shape = RoundedCornerShape(50),
            color = if (done) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    done -> Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp))
                    addingFeed == p.feedUrl -> PlayingBars(MaterialTheme.colorScheme.primary, Modifier.size(14.dp), true)
                    else -> Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(5.dp))
                Text(
                    when { done -> "Added"; addingFeed == p.feedUrl -> "Adding"; else -> "Add" },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}
