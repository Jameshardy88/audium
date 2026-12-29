package app.homeplay.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize

/**
 * Covers that travel: tap an album and its cover glides to its place on the next page, and back
 * again when you leave. The mini player's cover grows into the full player the same way.
 *
 * Every cover that can travel is a "spot" that keeps a note of where it is on screen. A trip is
 * booked just before the page changes and starts once the destination has been laid out. If the
 * destination never turns up, the trip is dropped and the page simply fades in.
 */
object Travel {
    class Spot(val url: String?, val corner: Float, private val slot: Rect, private val scale: () -> Float = { 1f }) {
        /** Where the picture really is, allowing for one drawn smaller than its slot. */
        val rect: Rect get() {
            val s = scale()
            return Rect(slot.center.x - slot.width * s / 2, slot.center.y - slot.height * s / 2, slot.center.x + slot.width * s / 2, slot.center.y + slot.height * s / 2)
        }
    }
    class Trip(val from: Spot, val fromKey: String, val toKey: String)

    const val MINI = "player:mini"
    const val FULL = "player:full"

    private val spots = HashMap<String, Spot>()

    /** Booked, waiting for the destination to appear. */
    var booked by mutableStateOf<Trip?>(null)
        private set

    /** In the air. */
    var flying by mutableStateOf<Trip?>(null)
        private set

    /** Where the trip in the air is heading. Follows the destination if it moves. */
    var target by mutableStateOf<Spot?>(null)
        private set

    /** The page header on screen now, which a cover can travel back from. */
    private var header: String? = null

    /** While a cover is travelling, neither end shows its own copy. */
    fun hides(key: String): Boolean =
        booked?.let { it.fromKey == key || it.toKey == key } == true || flying?.let { it.fromKey == key || it.toKey == key } == true

    fun moved(key: String, spot: Spot) {
        spots[key] = spot
        val b = booked
        if (b != null && b.toKey == key && spot.rect.width > 0f) {
            target = spot
            flying = b
            booked = null
        } else if (flying?.toKey == key) target = spot
    }

    fun gone(key: String) {
        spots.remove(key)
        if (header == key) header = null
    }

    fun arrivedHeader(key: String) { header = key }

    /** Books a trip. False if the starting cover isn't on screen, so there's nothing to move. */
    fun book(from: String, to: String): Boolean {
        val spot = spots[from]
        if (spot == null || spot.url == null || spot.rect.bottom < 40f || spot.rect.width <= 0f) { cancel(); return false }
        flying = null
        booked = Trip(spot, from, to)
        return true
    }

    /** Going back: the page's cover returns to the tile it came from. */
    fun bookReturn(): Boolean {
        // Only pages opened from a cover have somewhere to go back to.
        val h = header?.takeIf { it.startsWith(HEADER) } ?: return false
        return book(h, h.removePrefix(HEADER))
    }

    fun land(trip: Trip) { if (flying === trip) { flying = null; target = null } }
    fun cancel() { booked = null; flying = null; target = null }

    const val HEADER = "header:"
}

/** Marks a cover that can travel, and hides it while its copy is in the air. */
fun Modifier.travelSpot(key: String, url: String?, corner: Dp, scale: () -> Float = { 1f }): Modifier = composed {
    val radius = with(LocalDensity.current) { corner.toPx() }
    DisposableEffect(key) { onDispose { Travel.gone(key) } }
    this
        .onGloballyPositioned { c -> Travel.moved(key, Travel.Spot(url, radius, Rect(c.positionInRoot(), c.size.toSize()), scale)) }
        .graphicsLayer { alpha = if (Travel.hides(key)) 0f else 1f }
}

/** A name for one tile that survives leaving the page and coming back. */
@Composable
fun rememberTravelKey(): String = rememberSaveable { java.util.UUID.randomUUID().toString() }

/** The name for a page's header cover, linked to whichever tile opened the page. */
@Composable
fun rememberHeaderKey(): String {
    val key = rememberSaveable { Travel.booked?.toKey?.takeIf { it.startsWith(Travel.HEADER) } ?: ("page:" + java.util.UUID.randomUUID()) }
    DisposableEffect(key) {
        Travel.arrivedHeader(key)
        onDispose { }
    }
    return key
}

private val Glide = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

/** Draws the cover in the air, above everything else. */
@Composable
fun TravelOverlay() {
    val booked = Travel.booked
    if (booked != null) LaunchedEffect(booked) {
        // The destination didn't appear in time, so carry on without it.
        kotlinx.coroutines.delay(300)
        if (Travel.booked === booked) Travel.cancel()
    }
    // Until the destination is ready, the cover waits where it was, so it never blinks.
    val trip = Travel.flying ?: booked ?: return
    val progress = remember(trip) { Animatable(0f) }
    if (Travel.flying === trip) LaunchedEffect(trip) {
        progress.animateTo(1f, tween(380, easing = Glide))
        Travel.land(trip)
    }
    val from = trip.from
    val to = Travel.target?.takeIf { Travel.flying === trip } ?: from
    // Drawn once at the larger size and scaled, so the picture stays sharp and nothing is laid out again.
    val full = Size(maxOf(from.rect.width, to.rect.width), maxOf(from.rect.height, to.rect.height))
    val d = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        Cover(
            from.url,
            Modifier
                .graphicsLayer {
                    val t = progress.value
                    val at = androidx.compose.ui.geometry.lerp(from.rect.topLeft, to.rect.topLeft, t)
                    val w = from.rect.width + (to.rect.width - from.rect.width) * t
                    val scale = w / full.width
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = at.x; translationY = at.y
                    scaleX = scale; scaleY = scale
                    shape = RoundedCornerShape((from.corner + (to.corner - from.corner) * t) / scale)
                    clip = true
                    shadowElevation = 24.dp.toPx() * 4 * t * (1 - t)
                }
                .size(with(d) { full.width.toDp() }, with(d) { full.height.toDp() }),
            corner = 0.dp,
        )
    }
}
