package app.homeplay.ui

import androidx.compose.animation.core.tween
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.filled.CloudOff
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------- loading

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Err(val message: String) : Load<Nothing>
}

/** Remembers what each page last loaded, so going back is instant. */
object LoadCache {
    private val map = HashMap<String, Any?>()
    fun get(key: String): Any? = synchronized(map) { map[key] }
    fun put(key: String, value: Any?) = synchronized(map) { map[key] = value }
    fun has(key: String) = synchronized(map) { map.containsKey(key) }
    fun clear() = synchronized(map) { map.clear() }
}

/** Lets a page's pull-down refresh reach everything on it that loads. */
@androidx.compose.runtime.Stable
class PageRefresh {
    var tick by mutableIntStateOf(0)
        private set
    var refreshing by mutableStateOf(false)
    /** How many things on the page can be refreshed. With none, pulling down does nothing. */
    var loaders by mutableIntStateOf(0)
    private var busy = 0
    /** How far a finger has pulled the page down: 1 is enough to refresh. Back to 0 as soon as it's let go. */
    var pull by androidx.compose.runtime.mutableFloatStateOf(0f)

    fun start() { refreshing = true; busy = 0; tick++ }
    fun began() { busy++ }
    fun ended() { busy--; if (busy <= 0) refreshing = false }
}

val LocalPageRefresh = androidx.compose.runtime.compositionLocalOf<PageRefresh?> { null }

class Loaded<T>(val state: Load<T>, val retry: () -> Unit)

/** Today's date, checked again whenever you come back to the app. */
@Composable
fun rememberToday(): java.time.LocalDate {
    var today by remember { mutableStateOf(java.time.LocalDate.now()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        today = java.time.LocalDate.now()
        onPauseOrDispose {}
    }
    return today
}

/**
 * Loads data in the background. Gives what was loaded last time straight away (if any),
 * then quietly refreshes it. It loads again when [day] changes, for things that are new every day.
 */
@Composable
fun <T> rememberLoaded(cacheKey: String, refresh: PageRefresh? = LocalPageRefresh.current, day: java.time.LocalDate? = null, load: suspend () -> T): Loaded<T> {
    var attempt by remember { mutableIntStateOf(0) }
    val ctx = LocalContext.current
    if (refresh != null) androidx.compose.runtime.DisposableEffect(refresh) {
        refresh.loaders++
        onDispose { refresh.loaders-- }
    }
    val state by produceState<Load<T>>(
        @Suppress("UNCHECKED_CAST")
        if (LoadCache.has(cacheKey)) Load.Ok(LoadCache.get(cacheKey) as T) else Load.Loading,
        cacheKey, attempt, refresh?.tick ?: 0, day,
    ) {
        val hadCache = value is Load.Ok
        val asked = refresh?.refreshing == true
        if (asked) refresh?.began()
        try {
            val v = load()
            LoadCache.put(cacheKey, v)
            value = Load.Ok(v)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!hadCache) value = Load.Err(e.message ?: e.javaClass.simpleName)
            // Someone pulled down for this, so say that it didn't work rather than quietly showing the old list.
            else if (asked) android.widget.Toast.makeText(ctx, "Couldn't refresh. " + friendlyError(e.message ?: ""), android.widget.Toast.LENGTH_SHORT).show()
        } finally {
            if (asked) refresh?.ended()
        }
    }
    return Loaded(state) { attempt++ }
}

/** Shows [content] once loaded, and a placeholder or a "couldn't load" panel until then. */
@Composable
fun <T> Loader(
    cacheKey: String,
    load: suspend () -> T,
    error: (@Composable (String, () -> Unit) -> Unit)? = null,
    skeleton: Skeleton = Skeleton.ROWS,
    loading: @Composable () -> Unit = { SkeletonPage(skeleton) },
    day: java.time.LocalDate? = null,
    content: @Composable (T) -> Unit,
) {
    val loaded = rememberLoaded(cacheKey, day = day, load = load)
    val state = loaded.state
    val shownStraightAway = remember { state is Load.Ok }
    when (val s = state) {
        is Load.Loading -> loading()
        is Load.Err -> if (error != null) error(s.message, loaded.retry) else ErrorState(s.message, loaded.retry)
        is Load.Ok -> {
            // The first time, the real thing fades in over the placeholder shapes. After that it's instant.
            val wasLoading = remember { !shownStraightAway }
            val fade = remember { androidx.compose.animation.core.Animatable(if (wasLoading) 0f else 1f) }
            if (wasLoading) androidx.compose.runtime.LaunchedEffect(Unit) { fade.animateTo(1f, androidx.compose.animation.core.tween(260)) }
            Column(Modifier.graphicsLayer { alpha = fade.value }) { content(s.value) }
        }
    }
}

/** The same, for long lists that are built row by row as you scroll. */
fun <T> LazyListScope.loaded(l: Loaded<T>, skeleton: Skeleton, content: LazyListScope.(T) -> Unit) {
    when (val s = l.state) {
        is Load.Loading -> item(key = "__loading") { SkeletonPage(skeleton) }
        is Load.Err -> item(key = "__error") { ErrorState(s.message, l.retry) }
        is Load.Ok -> content(s.value)
    }
}

@Composable
fun CenteredSpinner() {
    Box(Modifier.fillMaxWidth().padding(64.dp), contentAlignment = Alignment.Center) {
        PlayingBars(MaterialTheme.colorScheme.primary, Modifier.size(28.dp), true)
    }
}

/** Turns a raw network error into plain words. */
fun friendlyError(raw: String): String {
    val m = raw.lowercase()
    return when {
        "unable to resolve host" in m || "unknownhost" in m || "no address associated" in m || "name or service not known" in m ->
            "Can't find your server. Check Tailscale is switched on."
        "failed to connect" in m || "econnrefused" in m || "timeout" in m || "timed out" in m || "connection reset" in m ->
            "Your server isn't answering. Check Tailscale is on and the NAS is running."
        "401" in m || "unauthorized" in m || "wrong username" in m || "password" in m ->
            "Wrong username or password."
        "not set up" in m || "no server" in m -> "This server isn't set up yet. Add it in Settings."
        else -> raw
    }
}

/** A friendly "couldn't load" panel with the real error in small print and a Try again button. */
@Composable
fun ErrorState(raw: String, onRetry: () -> Unit) {
    val nice = friendlyError(raw)
    Message(
        nice,
        "Try again",
        icon = Icons.Filled.CloudOff,
        title = "Couldn't load this",
        detail = raw.takeIf { it != nice },
        onAction = onRetry,
    )
}

@Composable
fun Message(
    text: String,
    actionLabel: String? = null,
    icon: ImageVector? = null,
    title: String? = null,
    detail: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val lime = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Box(Modifier.size(110.dp).background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(lime.copy(alpha = 0.2f), Color.Transparent))), contentAlignment = Alignment.Center) {
                Box(Modifier.size(60.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = lime, modifier = Modifier.size(28.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (title != null) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
        }
        Text(
            text,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (detail != null) {
            Text(
                detail,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            PillButton(text = actionLabel, onClick = onAction, primary = true)
        }
    }
}

// ---------------------------------------------------------------- page frame

/**
 * A page with a big bold title that shrinks into a slim bar as you scroll (like iOS),
 * plus a back button when there is somewhere to go back to.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    largeTitle: Boolean = true,
    state: LazyListState = rememberLazyListState(),
    refresh: PageRefresh = remember { PageRefresh() },
    /** How far to scroll before the slim bar appears, on a page with a tall picture at the top. */
    barAfter: Dp? = null,
    actions: @Composable RowScope.() -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val nav = LocalNav.current
    val barAfterPx = barAfter?.let { with(androidx.compose.ui.platform.LocalDensity.current) { it.toPx() } }
    val scrolled by remember(largeTitle, barAfterPx) {
        derivedStateOf {
            if (barAfterPx != null) state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > barAfterPx
            else if (largeTitle) state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 90
            else state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 420
        }
    }
    val meter = remember { ScrollMeter() }
    val barAlpha by animateFloatAsState(if (scrolled) 1f else 0f, label = "bar")
    val bg = MaterialTheme.colorScheme.background
    val pageAnim = remember { PageAnim(if (Travel.booked != null) 0L else android.os.SystemClock.uptimeMillis()) }

    androidx.compose.runtime.CompositionLocalProvider(LocalPageAnim provides pageAnim, LocalPageRefresh provides refresh) {
    val pull = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    LaunchedEffect(refresh, pull) {
        // The spinner stays down while refreshing and then slides away. That part isn't the finger, so skip it.
        var spinner = false
        androidx.compose.runtime.snapshotFlow { refresh.refreshing to pull.distanceFraction }.collect { (on, far) ->
            if (on) spinner = true else if (far <= 0f) spinner = false
            refresh.pull = if (spinner) 0f else far
        }
    }
    if (refresh.refreshing) androidx.compose.runtime.LaunchedEffect(refresh.tick) { delay(20_000); refresh.refreshing = false }
    Box(
        Modifier.fillMaxSize().background(bg)
            .pullToRefresh(refresh.refreshing, pull, enabled = refresh.loaders > 0, onRefresh = refresh::start)
            .nestedScroll(meter),
    ) {
        // Pages with a picture at the top bring their own colour. The rest get a soft glow.
        if (largeTitle) MenuGlow(quiet = nav.canPop, scroll = meter)
        LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            if (largeTitle) {
                item(key = "__title") {
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 48.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(title, style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            content()
        }
        overlay()
        androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator(
            pull, refresh.refreshing, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 40.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, color = MaterialTheme.colorScheme.primary,
        )

        // Slim bar on top
        Row(
            Modifier
                .fillMaxWidth()
                .background(bg.copy(alpha = 0.97f * barAlpha))
                .statusBarsPadding()
                .height(48.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(56.dp)) {
                if (nav.canPop) {
                    val chip = if (barAlpha < 0.5f && !largeTitle) Color.Black.copy(alpha = 0.35f) else Color.Transparent
                    IconButton(onClick = nav.pop, modifier = Modifier.clip(CircleShape).background(chip)) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBackIos,
                            contentDescription = "Back",
                            tint = if (barAlpha < 0.5f && !largeTitle) Color.White else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 6.dp).size(20.dp),
                        )
                    }
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).graphicsLayer { alpha = barAlpha },
            )
            Row(Modifier.widthIn(min = 56.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                actions()
            }
        }
        if (barAlpha > 0.5f) {
            HorizontalDivider(
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 48.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
    }
}

// ---------------------------------------------------------------- artwork

@Composable
fun Cover(
    url: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 10.dp,
    shape: Shape = RoundedCornerShape(corner),
    elevation: Dp = 0.dp,
) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, clip = false) else Modifier)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

/** Pulls a rich colour out of the artwork, for tinted backgrounds. */
@Composable
fun rememberArtColor(url: String?): Color? {
    val ctx = LocalContext.current
    val color by produceState<Color?>(null, url) {
        if (url == null) return@produceState
        val req = ImageRequest.Builder(ctx).data(url).allowHardware(false).size(96).build()
        val bmp = (ctx.imageLoader.execute(req).drawable as? BitmapDrawable)?.bitmap ?: return@produceState
        val palette = withContext(Dispatchers.Default) { Palette.from(bmp).generate() }
        val swatch = palette.darkVibrantSwatch ?: palette.vibrantSwatch ?: palette.darkMutedSwatch ?: palette.dominantSwatch
        value = swatch?.let { Color(it.rgb) }
    }
    return color
}

/** A soft, blurred copy of the artwork that fades into the page, used behind page headers. */
@Composable
fun BoxScope.ArtBackdrop(url: String?) {
    val bg = MaterialTheme.colorScheme.background
    val tint = rememberArtColor(url)
    Box(Modifier.matchParentSize()) {
        Box(Modifier.matchParentSize().background((tint ?: bg).copy(alpha = 0.55f)))
        if (Build.VERSION.SDK_INT >= 31) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().blur(70.dp).graphicsLayer { alpha = 0.6f },
            )
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(bg.copy(alpha = 0.15f), bg.copy(alpha = 0.7f), bg))))
    }
}

// ---------------------------------------------------------------- shelves and tiles

@Composable
fun ShelfHeader(title: String, onSeeAll: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (onSeeAll != null) {
            TextButton(onClick = onSeeAll) { Text("See All", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** A titled, sideways-scrolling row. */
fun <T> LazyListScope.shelf(
    key: String,
    title: String,
    list: List<T>,
    onSeeAll: (() -> Unit)? = null,
    tile: @Composable (T) -> Unit,
) {
    if (list.isEmpty()) return
    item(key = "shelf-$key") {
        Column {
            ShelfHeader(title, onSeeAll)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(list) { tile(it) }
            }
        }
    }
}

/** Square artwork with a title and subtitle underneath. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun CoverTile(
    url: String?,
    title: String,
    subtitle: String?,
    width: Dp = 152.dp,
    progress: Float? = null,
    circle: Boolean = false,
    onPlay: (() -> Unit)? = null,
    menu: ((Nav) -> QuickMenu.Sheet)? = null,
    onClick: () -> Unit,
) {
    val nav = LocalNav.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val hold: (() -> Unit)? = menu?.let { m -> {
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        QuickMenu.showing = m(nav)
    } }
    val tile = rememberTravelKey()
    // Round faces open pages with a different layout, so only square covers travel.
    val go = { if (!circle) Travel.book(tile, Travel.HEADER + tile); onClick() }
    Column(Modifier.width(width).easeIn().combinedClickable(onClick = go, onLongClick = hold, onLongClickLabel = if (hold != null) "More options" else null)) {
        Box {
            Cover(
                url,
                Modifier.fillMaxWidth().aspectRatio(1f).then(if (circle) Modifier else Modifier.travelSpot(tile, url, 14.dp)),
                shape = if (circle) CircleShape else RoundedCornerShape(14.dp),
                elevation = if (circle) 0.dp else 6.dp,
            )
            if (onPlay != null) {
                Surface(
                    onClick = onPlay,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
        if (progress != null && progress > 0f) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(3.dp).clip(CircleShape),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = if (subtitle == null) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (circle) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!subtitle.isNullOrEmpty()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (circle) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Lays items out as a grid inside a page's scrolling list. */
fun <T> LazyListScope.grid(key: String, list: List<T>, columns: Int, cell: @Composable (T) -> Unit) {
    val rows = list.chunked(columns)
    items(rows.size, key = { "$key-$it" }) { r ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            rows[r].forEach { Box(Modifier.weight(1f)) { cell(it) } }
            repeat(columns - rows[r].size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
fun gridColumns(): Int = (LocalConfiguration.current.screenWidthDp / 175).coerceIn(2, 6)

/** A row in a "Browse" list: icon, label and a chevron. */
@Composable
fun BrowseRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        }
        HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

/** Rounded pill button. Primary is filled with the accent colour; secondary is soft grey with accent text. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val container = if (primary) Lime else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = if (primary) Ink else MaterialTheme.colorScheme.primary
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = container.copy(alpha = if (enabled) 1f else 0.4f),
        contentColor = contentColor,
        interactionSource = source,
        modifier = modifier.height(50.dp).pressScale(source, 0.95f),
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Small rounded chip, used for genres. */
@Composable
fun Chip(text: String, selected: Boolean = false, onClick: () -> Unit) {
    val bg by androidx.compose.animation.animateColorAsState(if (selected) Lime else MaterialTheme.colorScheme.surfaceContainerHigh, tween(220), label = "chipBg")
    val fg by androidx.compose.animation.animateColorAsState(if (selected) Ink else MaterialTheme.colorScheme.onSurface, tween(220), label = "chipFg")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bg,
        contentColor = fg,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
    }
}

@Composable
fun ChipRow(content: LazyListScope.() -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 6.dp),
        content = content,
    )
}

// ---------------------------------------------------------------- misc

/** A number that goes up every [ms], used to refresh download progress. */
@Composable
fun rememberTicker(ms: Long = 2000): Int {
    var t by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(ms)
            t++
        }
    }
    return t
}

fun fmt(seconds: Double): String {
    val s = seconds.toLong().coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** "11h 20m", "45m" */
/** How long something takes at the speed you play it, with the speed if it isn't the normal one. Matches the player. */
fun timeLeft(seconds: Double, itemId: String, narrator: String? = app.homeplay.data.Abs.details[itemId]?.narrator): String =
    "${fmtLong(seconds / app.homeplay.data.Prefs.speedFor(itemId, narrator))} left"

fun fmtLong(seconds: Double): String {
    val total = (seconds / 60).toLong().coerceAtLeast(0)
    val h = total / 60
    val m = total % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}
