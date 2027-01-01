package app.homeplay.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import app.homeplay.playback.Playback
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Turn this up or down to change how strong the glow behind the menus is. */
private const val STRENGTH = 0.47f

/** One clock for every page, so the glow carries on from where it was when you change tab. */
internal object GlowClock {
    /** Seconds of drifting so far. */
    var time by mutableFloatStateOf(4f)
    /** 1 while drifting at full speed, easing to 0 when paused. */
    var energy = 0f
}

/** How far a page has been scrolled in all, for things that move at their own speed behind it. */
class ScrollMeter : NestedScrollConnection {
    var far by mutableFloatStateOf(0f)
        private set

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        far -= consumed.y
        return Offset.Zero
    }
}

/**
 * One patch of light. [x] and [y] are where it wanders around, as a share of the screen. [scroll]
 * is how fast it follows the page (1 would be stuck to it), and [pace] how fast it wanders.
 */
private class Patch(val colour: Int, val x: Float, val y: Float, val radius: Float, val alpha: Float, val scroll: Float, val pace: Float, val start: Float)

private val patches = listOf(
    Patch(0, 0.50f, 0.08f, 0.66f, 0.50f, 0.16f, 0.52f, 0.0f),
    Patch(1, 0.55f, 0.34f, 0.52f, 0.31f, 0.30f, 0.43f, 2.1f),
    Patch(2, 0.45f, 0.60f, 0.72f, 0.66f, 0.20f, 0.37f, 4.0f),
    Patch(0, 0.50f, 0.88f, 0.60f, 0.37f, 0.36f, 0.47f, 5.2f),
    Patch(1, 0.50f, 1.16f, 0.50f, 0.25f, 0.26f, 0.41f, 1.2f),
)

// Audium's green, darker than the buttons so it doesn't shout across a whole screen.
private val greens = listOf(Color(0xFF6F9412), Color(0xFFA9DD1C), Color(0xFF3D6A1C))

/**
 * Soft patches of Audium green behind the menus. On a tab's own page they wander while something
 * plays and settle when it's paused. On pages for reading, such as Settings, they're [quiet]:
 * fainter and still. They follow the page slower than it scrolls, so it seems to float above them.
 */
@Composable
fun BoxScope.MenuGlow(quiet: Boolean, scroll: ScrollMeter) {
    if (!quiet) Drift()
    val bg = MaterialTheme.colorScheme.background
    val strength = STRENGTH * (if (quiet) 0.42f else 1f) * (if (bg.luminance() > 0.5f) 0.8f else 1f)
    Canvas(Modifier.matchParentSize().clipToBounds()) {
        val t = GlowClock.time
        // Sized to suit a phone, and kept in check on a screen that's wider than it's tall.
        val unit = minOf(size.width, size.height * 0.9f)
        val top = -unit * 0.4f
        val round = size.height * 1.35f + unit * 0.8f
        for (p in patches) {
            val r = unit * p.radius * (1f + 0.14f * sin(t * p.pace * 1.3f + p.start))
            // One that scrolls off the top comes back at the bottom, fading so it never pops in.
            val y = (size.height * (p.y + 0.12f * cos(t * p.pace * 0.8f + p.start * 1.7f)) - scroll.far * p.scroll - top).mod(round) + top
            val edge = (minOf(y - top, top + round - y) / (unit * 0.25f)).coerceIn(0f, 1f)
            val at = Offset(size.width * (p.x + 0.46f * sin(t * p.pace + p.start)), y)
            val c = greens[p.colour]
            val a = p.alpha * strength * edge
            drawCircle(Brush.radialGradient(0f to c.copy(alpha = a), 0.45f to c.copy(alpha = a * 0.42f), 1f to c.copy(alpha = 0f), center = at, radius = r), r, at)
        }
        // Gone by the time it meets the player and tabs, so there's no line.
        val end = 56.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg), size.height - end, size.height), Offset(0f, size.height - end))
    }
}

/** Moves the clock on while something plays. Stops altogether when paused, or when the app isn't showing. */
@Composable
internal fun Drift(player: Player? = Playback.controller) {
    if (!remember { motionOn() }) return
    val playing by produceState(player?.playWhenReady == true, player) {
        while (player != null) { value = player.playWhenReady; delay(500) }
        value = false
    }
    LaunchedEffect(playing) {
        var last = withFrameNanos { it }
        while (playing || GlowClock.energy > 0.01f) {
            // It's slow and blurry, so 30 pictures a second look the same as 120 and use less battery.
            delay(30)
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceAtMost(0.1f)
            last = now
            val want = if (playing) 1f else 0f
            GlowClock.energy += (want - GlowClock.energy) * (1f - exp(-dt * 2.6f))
            GlowClock.time += dt * GlowClock.energy
        }
    }
}
