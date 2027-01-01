package app.homeplay.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** How tall the photo at the top of an artist's or author's page is. */
@Composable
fun portraitHeight(): Dp {
    val c = LocalConfiguration.current
    return if (isWide()) (c.screenHeightDp * 0.8f).coerceAtMost(440f).dp
    else minOf(c.screenWidthDp * 1.12f, c.screenHeightDp * 0.56f).coerceAtLeast(260f).dp
}

/** The name starts this far above the bottom of the photo, where it has nearly faded away. */
private val NAME_OVERLAP = 84.dp

/** How far the page scrolls before the name has gone and the slim bar should show it instead. */
@Composable
fun portraitBarAfter(): Dp = portraitHeight() - 60.dp

/**
 * Top of a person's page: their photo from edge to edge, going soft and then melting into the
 * page, with their name over the bottom of it. The photo is a flat card that tilts slowly from side to side, and
 * moves slower than the page as you scroll. Pulling down stretches it. With no photo, their initials take its place.
 */
@Composable
fun PortraitHero(
    photo: String?,
    name: String,
    label: String,
    colors: List<Color>?,
    list: LazyListState,
    content: @Composable ColumnScope.() -> Unit,
) {
    val still = portraitHeight()
    // Pulling the page down stretches the photo, and it springs back when let go.
    val refresh = LocalPageRefresh.current
    val stretch by animateFloatAsState(
        if (motionOn()) (refresh?.pull ?: 0f).coerceIn(0f, 1.5f) else 0f,
        spring(dampingRatio = 0.55f, stiffness = 500f), label = "stretch",
    )
    val height = still + 64.dp * stretch
    val wide = isWide()
    val bg = MaterialTheme.colorScheme.background
    val picture = rememberPortrait(photo)
    val heightPx = with(LocalDensity.current) { still.toPx() }
    val onScreen by remember(list, heightPx) {
        derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < heightPx }
    }
    val sway = rememberSway(onScreen)
    val shown by animateFloatAsState(if (picture is Portrait.Photo) 1f else 0f, tween(450), label = "portrait")

    Box(Modifier.fillMaxWidth()) {
        // A little of the photo's own colour carries on underneath it, so the join can't be seen.
        if (colors != null) {
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(colors[1].copy(alpha = 0.30f), colors[1].copy(alpha = 0.16f), Color.Transparent))))
        }
        val frame = Modifier.align(Alignment.TopEnd).height(height)
            .then(if (wide) Modifier.aspectRatio(1.3f, matchHeightConstraintsFirst = true) else Modifier.fillMaxWidth())
        Box(frame) {
            when (picture) {
                is Portrait.Photo -> {
                    val scroll = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset * 0.35f else 0f }
                    val soft = remember(picture) { CardPhoto(picture.soft) }
                    val sharp = remember(picture) { CardPhoto(picture.sharp) }
                    Box(Modifier.fillMaxSize().melt({ shown }, wide, 0.58f to 1f, 0.82f to 0.36f, 1f to 0f).drawCard(soft, sway, scroll))
                    Box(Modifier.fillMaxSize().melt({ shown }, wide, 0.52f to 1f, 0.80f to 0f).drawCard(sharp, sway, scroll))
                }
                Portrait.None -> Box(
                    Modifier.fillMaxSize().melt({ 1f }, wide, 0.50f to 1f, 0.82f to 0.25f, 1f to 0f),
                    contentAlignment = Alignment.Center,
                ) {
                    val own = colourFor(name)
                    AuroraBackground(listOf(own, own, own.copy(alpha = 0.6f), own), playing = onScreen)
                    Text(
                        initials(name),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 150.sp, lineHeight = 150.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.05).em),
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1,
                        modifier = Modifier.padding(bottom = 40.dp).graphicsLayer {
                            rotationY = swayX(sway.value) * 14f
                            cameraDistance = 10f * density
                        },
                    )
                }
                null -> {}
            }
        }
        // Keeps the clock and battery readable over a busy photo.
        Box(Modifier.fillMaxWidth().height(96.dp).background(Brush.verticalGradient(listOf(bg.copy(alpha = 0.5f), Color.Transparent))))
        Column(Modifier.fillMaxWidth().padding(top = height - NAME_OVERLAP)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.14.em, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Text(
                name,
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 42.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.04).em),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            content()
        }
    }
}

private fun initials(name: String) = name.split(" ").mapNotNull { it.firstOrNull { c -> c.isLetterOrDigit() }?.uppercase() }.take(2).joinToString("")

/** Fades what's inside to nothing towards the bottom (and, on a wide screen, towards the left). */
private fun Modifier.melt(shown: () -> Float, wide: Boolean, vararg stops: Pair<Float, Float>): Modifier {
    val down = Brush.verticalGradient(*stops.map { (at, a) -> at to Color.Black.copy(alpha = a) }.toTypedArray())
    val across = Brush.horizontalGradient(0f to Color.Transparent, 0.45f to Color.Black)
    val layer = androidx.compose.ui.graphics.Paint()
    return clipToBounds().drawWithContent {
        layer.alpha = shown()
        drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), layer) }
        drawContent()
        drawRect(down, blendMode = BlendMode.DstIn)
        if (wide) drawRect(across, blendMode = BlendMode.DstIn)
        drawIntoCanvas { it.restore() }
    }
}

private fun Modifier.drawCard(photo: CardPhoto, sway: State<Float>, scroll: () -> Float) =
    drawWithContent { with(photo) { draw(swayX(sway.value), swayY(sway.value), scroll()) } }

// ---------------------------------------------------------------- the turning

/**
 * Goes round slowly for ever while [moving]. Stays still when the photo is off the screen, to
 * save battery, and when animations are turned off in the phone's settings.
 */
@Composable
private fun rememberSway(moving: Boolean): State<Float> {
    if (!moving) return remember { mutableFloatStateOf(0f) }
    return rememberInfiniteTransition(label = "sway")
        .animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(28_000, easing = LinearEasing)), label = "sway")
}

// Two turns per round, with a slower drift mixed in so it doesn't feel like a pendulum.
private fun swayX(p: Float) = 0.8f * sin(2 * p) + 0.2f * sin(p)
private fun swayY(p: Float) = 0.35f * sin(3 * p)

/**
 * Where the four corners of the photo land, as x and y pairs: top left, top right, bottom right, bottom left.
 * The photo is one flat card, tilted a little and moved a little. Only its corners are worked out,
 * so nothing within the picture, such as a face, can change shape on its own.
 */
internal fun cardCorners(frameW: Float, frameH: Float, photoW: Float, photoH: Float, x: Float, y: Float): FloatArray {
    // Slightly too big for its frame, so moving never shows an edge.
    val scale = max(frameW / photoW, frameH / photoH) * 1.12f
    val w = photoW * scale
    val h = photoH * scale
    // Faces sit in the upper part of a photo, so crop more off the bottom than the top.
    val midX = frameW / 2 + frameW * 0.02f * x
    val midY = (frameH - h) * 0.35f + h / 2 + frameH * 0.008f * y
    val yaw = Math.toRadians(6.0 * x).toFloat()
    val pitch = Math.toRadians(2.0 * y).toFloat()
    val eye = frameW * 3f
    val out = FloatArray(8)
    listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1).forEachIndexed { i, (sx, sy) ->
        val px = sx * w / 2
        val py = sy * h / 2
        val depth = px * sin(yaw) + py * sin(pitch)
        val near = eye / (eye + depth)
        out[i * 2] = midX + px * cos(yaw) * near
        out[i * 2 + 1] = midY + py * cos(pitch) * near
    }
    return out
}

/** Draws a photo as a flat card, moving as one piece. */
private class CardPhoto(private val bmp: Bitmap) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()
    private val own = floatArrayOf(0f, 0f, bmp.width.toFloat(), 0f, bmp.width.toFloat(), bmp.height.toFloat(), 0f, bmp.height.toFloat())

    fun DrawScope.draw(x: Float, y: Float, scroll: Float) {
        matrix.setPolyToPoly(own, 0, cardCorners(size.width, size.height, bmp.width.toFloat(), bmp.height.toFloat(), x, y), 0, 4)
        matrix.postTranslate(0f, scroll)
        drawIntoCanvas { it.nativeCanvas.drawBitmap(bmp, matrix, paint) }
    }
}

// ---------------------------------------------------------------- the photo

private sealed interface Portrait {
    /** The photo, and a small blurred copy for the part that melts away. */
    class Photo(val sharp: Bitmap, val soft: Bitmap) : Portrait
    data object None : Portrait
}

/** Null while it's still loading. */
@Composable
private fun rememberPortrait(url: String?): Portrait? {
    val ctx = LocalContext.current
    val portrait by produceState<Portrait?>(if (url == null) Portrait.None else null, url) {
        if (url == null) { value = Portrait.None; return@produceState }
        val req = ImageRequest.Builder(ctx).data(url).allowHardware(false).size(1200).build()
        val bmp = ctx.imageLoader.execute(req).drawable?.toBitmap()
        value = if (bmp == null) Portrait.None else Portrait.Photo(bmp, withContext(Dispatchers.Default) { soften(bmp) })
    }
    return portrait
}

/** A tiny, blurred copy. Stretched back up it looks like frosted glass, and works on every Android version. */
internal fun soften(src: Bitmap): Bitmap {
    var b = src
    // Halve it step by step, so fine detail is averaged out rather than skipped over.
    while (max(b.width, b.height) > 128) b = Bitmap.createScaledBitmap(b, (b.width / 2).coerceAtLeast(1), (b.height / 2).coerceAtLeast(1), true)
    val w = b.width
    val h = b.height
    var from = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
    var to = IntArray(w * h)
    val r = (max(w, h) / 32).coerceAtLeast(1)
    repeat(3) {
        for (across in listOf(true, false)) {
            for (y in 0 until h) for (x in 0 until w) {
                var a = 0; var red = 0; var green = 0; var blue = 0
                for (d in -r..r) {
                    val c = if (across) from[y * w + (x + d).coerceIn(0, w - 1)] else from[(y + d).coerceIn(0, h - 1) * w + x]
                    a += c ushr 24; red += c shr 16 and 255; green += c shr 8 and 255; blue += c and 255
                }
                val n = 2 * r + 1
                to[y * w + x] = (a / n shl 24) or (red / n shl 16) or (green / n shl 8) or (blue / n)
            }
            val swap = from; from = to; to = swap
        }
    }
    return Bitmap.createBitmap(from, w, h, Bitmap.Config.ARGB_8888)
}
