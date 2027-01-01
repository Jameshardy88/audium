package app.homeplay.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp

/** False when animations are turned off in the phone's settings. */
fun motionOn(): Boolean = ValueAnimator.areAnimatorsEnabled()

/** Where a finger is pressing a cover, from -1 to 1 each way. Zero, or springing back to it, when let go. */
class Tilt(private val smooth: State<Offset>, internal val follow: (Offset) -> Unit) {
    val at: Offset get() = smooth.value
}

@Composable
fun rememberTilt(): Tilt {
    var finger by remember { mutableStateOf(Offset.Zero) }
    val smooth = animateOffsetAsState(finger, spring(dampingRatio = 0.5f, stiffness = 260f), label = "tilt")
    return remember { Tilt(smooth) { finger = it } }
}

/** Follows the finger. It only watches, so swiping to skip and pulling down to close still work. */
fun Modifier.tiltTouch(tilt: Tilt): Modifier = pointerInput(tilt) {
    if (!motionOn()) return@pointerInput
    fun place(p: Offset) = tilt.follow(Offset((p.x / size.width * 2 - 1).coerceIn(-1f, 1f), (p.y / size.height * 2 - 1).coerceIn(-1f, 1f)))
    awaitEachGesture {
        try {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            place(first.position)
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == first.id } ?: break
                if (!change.pressed) break
                place(change.position)
            }
        } finally {
            tilt.follow(Offset.Zero)
        }
    }
}

/** Sinks the side being pressed, like a record sleeve held in the hand, with light sliding across it. */
fun Modifier.tilted(tilt: Tilt, corner: Dp): Modifier = graphicsLayer {
    rotationY = tilt.at.x * 11f
    rotationX = -tilt.at.y * 11f
    cameraDistance = 9f * density
}.drawWithContent {
    drawContent()
    val at = tilt.at
    val strength = at.getDistance().coerceAtMost(1f)
    if (strength > 0.01f) {
        // A band of light, corner to corner, that moves against the finger.
        val mid = Offset(size.width * (0.5f - at.x * 0.45f), size.height * (0.5f - at.y * 0.45f))
        val reach = Offset(size.width * 0.38f, size.height * 0.38f)
        drawRoundRect(
            Brush.linearGradient(
                0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.30f * strength), 1f to Color.Transparent,
                start = mid - reach, end = mid + reach,
            ),
            cornerRadius = CornerRadius(corner.toPx()),
        )
    }
}
