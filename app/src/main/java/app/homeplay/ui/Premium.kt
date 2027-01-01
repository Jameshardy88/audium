package app.homeplay.ui

import androidx.compose.ui.composed
import androidx.compose.foundation.layout.size
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Four colours pulled from the artwork: deep, vivid, soft and bright. */
@Composable
fun rememberArtPalette(url: String?): List<Color>? {
    val ctx = LocalContext.current
    val colors by produceState<List<Color>?>(null, url) {
        if (url == null) return@produceState
        val req = ImageRequest.Builder(ctx).data(url).allowHardware(false).size(128).build()
        val bmp = (ctx.imageLoader.execute(req).drawable as? BitmapDrawable)?.bitmap ?: return@produceState
        val p = withContext(Dispatchers.Default) { Palette.from(bmp).maximumColorCount(16).generate() }
        val dom = p.dominantSwatch?.rgb
        fun c(vararg s: Int?) = s.firstOrNull { it != null }?.let { Color(it) }
        val deep = c(p.darkVibrantSwatch?.rgb, p.darkMutedSwatch?.rgb, dom) ?: return@produceState
        value = listOf(
            deep,
            c(p.vibrantSwatch?.rgb, dom) ?: deep,
            c(p.mutedSwatch?.rgb, p.darkMutedSwatch?.rgb, dom) ?: deep,
            c(p.lightVibrantSwatch?.rgb, p.lightMutedSwatch?.rgb, p.vibrantSwatch?.rgb) ?: deep,
        )
    }
    return colors
}

private fun Color.darken(f: Float) = Color(red * f, green * f, blue * f, alpha)

/**
 * The living background: soft pools of the artwork's colours drifting slowly behind everything,
 * like light through stained glass. Drifts while playing, settles when paused.
 */
@Composable
fun AuroraBackground(colors: List<Color>, playing: Boolean, modifier: Modifier = Modifier.fillMaxSize()) {
    val t = rememberInfiniteTransition(label = "aurora")
    val phase by t.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(26_000, easing = LinearEasing)), label = "phase")
    val breathe by t.animateFloat(0.92f, 1.08f, infiniteRepeatable(tween(7_000), RepeatMode.Reverse), label = "breathe")
    val energy by animateFloatAsState(if (playing) 1f else 0.35f, tween(1200), label = "energy")
    val base = colors[0].darken(0.35f)
    Canvas(modifier.clipToBounds()) {
        drawRect(base)
        val w = size.width
        val h = size.height
        val r = maxOf(w, h)
        val spots = listOf(
            Triple(colors[1], Offset(0.25f, 0.18f), 0.75f),
            Triple(colors[2], Offset(0.85f, 0.42f), 0.7f),
            Triple(colors[3], Offset(0.15f, 0.72f), 0.55f),
            Triple(colors[0], Offset(0.75f, 0.95f), 0.8f),
        )
        spots.forEachIndexed { i, (col, at, rad) ->
            val a = phase * (if (i % 2 == 0) 1f else -1f) + i * 1.7f
            val drift = 0.09f * energy
            val c = Offset(w * (at.x + drift * cos(a)), h * (at.y + drift * sin(a * 0.8f)))
            val radius = r * rad * (if (i == 0) breathe else 2f - breathe)
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.55f), col.copy(alpha = 0f)), c, radius), radius, c)
        }
        // Darken towards the bottom so controls stay readable.
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.6f))))
    }
}

/** A soft coloured halo behind the artwork that breathes with the music. */
@Composable
fun ArtGlow(color: Color, playing: Boolean, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "glow")
    val pulse by t.animateFloat(0.85f, 1f, infiniteRepeatable(tween(2_400), RepeatMode.Reverse), label = "pulse")
    val strength by animateFloatAsState(if (playing) 1f else 0.4f, tween(800), label = "strength")
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height * 0.55f)
        val radius = size.minDimension * 0.62f * (if (playing) pulse else 0.9f)
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.75f * strength), color.copy(alpha = 0f)), c, radius), radius, c)
    }
}

/**
 * Progress drawn as a waveform-style row of bars. The shape is a pattern made from the song
 * (every song gets its own), not the actual sound. Bars swell while you drag.
 */
@Composable
fun WaveScrubber(value: Float, seed: String, active: Boolean, onChange: (Float) -> Unit, onDone: () -> Unit) {
    var width by remember { androidx.compose.runtime.mutableIntStateOf(1) }
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val haptic = LocalHapticFeedback.current
    val swell by animateFloatAsState(if (active) 1.35f else 1f, spring(dampingRatio = 0.5f), label = "swell")
    val bars = remember(seed) {
        val rnd = java.util.Random(seed.hashCode().toLong())
        var level = 0.5f
        List(48) { i ->
            // Sections of louder and quieter passages, like verses and choruses.
            if (i % 6 == 0) level = 0.35f + rnd.nextFloat() * 0.65f
            val shape = 0.55f + 0.45f * sin(Math.PI * (i / 47.0)).toFloat()
            (level * shape * (0.55f + rnd.nextFloat() * 0.45f)).coerceIn(0.1f, 1f)
        }
    }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { change((it.x / width).coerceIn(0f, 1f)); done() }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); change((it.x / width).coerceIn(0f, 1f)) },
                    onDragEnd = { done() },
                    onDragCancel = { done() },
                ) { ch, _ -> change((ch.position.x / width).coerceIn(0f, 1f)) }
            },
    ) {
        val n = bars.size
        val gap = size.width / n
        val bw = gap * 0.56f
        val mid = size.height / 2
        bars.forEachIndexed { i, b ->
            val x = i * gap + (gap - bw) / 2
            val f = (i + 0.5f) / n
            val played = f <= value
            val near = 1f - (abs(f - value) * 10f).coerceIn(0f, 1f) // bars near the playhead lift a little
            val hgt = size.height * 0.82f * b * (if (active) swell else 1f) * (1f + 0.15f * near)
            val col = if (played) Color.White else Color.White.copy(alpha = 0.28f)
            drawRoundRect(col, Offset(x, mid - hgt / 2), Size(bw, hgt.coerceAtMost(size.height)), CornerRadius(bw / 2))
        }
    }
}

/** Squashes slightly while pressed and springs back. Pass the same source to the clickable. */
fun Modifier.pressScale(source: MutableInteractionSource, amount: Float = 0.9f): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) amount else 1f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Mix two colours. */
fun blend(a: Color, b: Color, f: Float) = lerp(a, b, f)

/** "Good morning / afternoon / evening". */
fun greeting(): String = when (java.time.LocalTime.now().hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

/** One tab in the bottom bar, with the solid icon it switches to when chosen. */
data class TabSpec(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val chosenIcon: androidx.compose.ui.graphics.vector.ImageVector,
)

/**
 * The bottom tab bar: a translucent strip where the chosen tab sits in a soft glowing pill
 * that slides between tabs. Icons pop slightly when chosen.
 */
@Composable
fun GlassTabBar(tabs: List<TabSpec>, selected: Int, onSelect: (Int) -> Unit) {
    val primary = androidx.compose.material3.MaterialTheme.colorScheme.primary
    val bg = androidx.compose.material3.MaterialTheme.colorScheme.background
    val muted = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
    val haptic = LocalHapticFeedback.current
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(bg.copy(alpha = 0.94f), bg)))
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(58.dp)) {
            val w = maxWidth / tabs.size
            val x by androidx.compose.animation.core.animateDpAsState(w * selected, spring(dampingRatio = 0.7f, stiffness = 500f), label = "pill")
            androidx.compose.foundation.layout.Box(
                Modifier.offset(x = x).width(w).height(58.dp).padding(horizontal = 6.dp, vertical = 2.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(primary.copy(alpha = 0.16f)),
            )
            androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                tabs.forEachIndexed { i, t ->
                    val on = i == selected
                    val pop by animateFloatAsState(if (on) 1.12f else 1f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "pop")
                    val col by androidx.compose.animation.animateColorAsState(if (on) primary else muted, label = "tabcol")
                    val source = remember { MutableInteractionSource() }
                    androidx.compose.foundation.layout.Column(
                        Modifier.weight(1f).fillMaxSize()
                            .clickable(interactionSource = source, indication = null) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSelect(i) },
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    ) {
                        androidx.compose.material3.Icon(if (on) t.chosenIcon else t.icon, t.label, tint = col, modifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop })
                        androidx.compose.material3.Text(
                            t.label,
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall.copy(fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium),
                            color = col,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** A pleasant colour picked from a name, for things with no artwork. */
fun colourFor(name: String): Color {
    // Audium's own shades (not artwork), so stations without a logo stay on-brand.
    val hues = listOf(0xFF5F7A0F, 0xFF2A2B31, 0xFF3D4F0C, 0xFF3A3B42, 0xFF779918)
    return Color(hues[(name.hashCode() and 0x7fffffff) % hues.size])
}

/** Three little bars bouncing to show what's playing. */
@Composable
fun PlayingBars(color: Color, modifier: Modifier = Modifier, playing: Boolean = true) {
    val t = rememberInfiniteTransition(label = "bars")
    val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(1f, 0.25f, infiniteRepeatable(tween(560), RepeatMode.Reverse), label = "b")
    val c by t.animateFloat(0.45f, 0.95f, infiniteRepeatable(tween(350), RepeatMode.Reverse), label = "c")
    Canvas(modifier) {
        val levels = if (playing) listOf(a, b, c) else listOf(0.35f, 0.6f, 0.45f)
        val bw = size.width / 5
        levels.forEachIndexed { i, l ->
            val h = size.height * l
            drawRoundRect(color, Offset(i * bw * 2, size.height - h), Size(bw, h), CornerRadius(bw / 2))
        }
    }
}

// ---------------------------------------------------------------- gentle entrances

/** When the current page opened, and how many items have eased in so far (for a small stagger). */
class PageAnim(val opened: Long) { var count = 0 }
val LocalPageAnim = androidx.compose.runtime.compositionLocalOf<PageAnim?> { null }

/**
 * Items on screen when a page opens fade in and rise a few pixels, one after another.
 * Items reached later by scrolling simply appear, so it never feels busy.
 */
fun Modifier.easeIn(): Modifier = composed(factory = {
    val page = LocalPageAnim.current
    val order = androidx.compose.runtime.remember {
        if (page != null && android.os.SystemClock.uptimeMillis() - page.opened < 500) page.count++ else -1
    }
    if (order < 0) return@composed this
    val a = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(order.coerceAtMost(10) * 30L)
        a.animateTo(1f, tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 12.dp.toPx() }
})

/** Play and pause icons that swap with a small spring, rather than a plain fade. */
@Composable
fun PlayPauseIcon(playing: Boolean, iconSize: androidx.compose.ui.unit.Dp) {
    androidx.compose.animation.AnimatedContent(
        playing,
        transitionSpec = {
            (androidx.compose.animation.scaleIn(spring(dampingRatio = 0.55f, stiffness = 700f), initialScale = 0.5f) + androidx.compose.animation.fadeIn(tween(120))) togetherWith
                (androidx.compose.animation.scaleOut(tween(110), targetScale = 0.5f) + androidx.compose.animation.fadeOut(tween(90)))
        },
        label = "playPause",
    ) { p ->
        androidx.compose.material3.Icon(
            if (p) androidx.compose.material.icons.Icons.Filled.Pause else androidx.compose.material.icons.Icons.Filled.PlayArrow,
            contentDescription = if (p) "Pause" else "Play",
            modifier = Modifier.size(iconSize),
        )
    }
}
