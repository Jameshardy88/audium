package app.homeplay.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- swipe a row

class SwipeSide(val label: String, val icon: ImageVector, val color: Color, val onColor: Color, val go: () -> Unit)

/** A row you can nudge sideways: right does one thing, left another, then it springs back. */
@Composable
fun SwipeRow(right: SwipeSide, left: SwipeSide, content: @Composable () -> Unit) {
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val r by rememberUpdatedState(right)
    val l by rememberUpdatedState(left)
    var width by remember { mutableIntStateOf(1) }
    var armed by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().onSizeChanged { width = it.width }.pointerInput(Unit) {
            fun settle() { armed = false; scope.launch { x.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f)) } }
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (armed) (if (x.value > 0) r else l).go()
                    settle()
                },
                onDragCancel = { settle() },
            ) { change, dx ->
                change.consume()
                val limit = size.width * 0.24f
                // It gets heavier past the point where letting go does something.
                val heavy = kotlin.math.abs(x.value) > limit && dx * x.value > 0
                val next = (x.value + if (heavy) dx * 0.35f else dx).coerceIn(-size.width * 0.45f, size.width * 0.45f)
                scope.launch { x.snapTo(next) }
                val now = kotlin.math.abs(next) >= limit
                if (now != armed) {
                    armed = now
                    if (now) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
        },
    ) {
        if (x.value != 0f) {
            val side = if (x.value > 0) right else left
            val start = x.value > 0
            Row(
                Modifier.matchParentSize().padding(horizontal = 8.dp, vertical = 1.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (armed) side.color else MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 20.dp),
                horizontalArrangement = if (start) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = if (armed) side.onColor else MaterialTheme.colorScheme.onSurfaceVariant
                if (start) { Icon(side.icon, null, tint = tint); Spacer(Modifier.width(10.dp)) }
                Text(side.label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = tint, maxLines = 1)
                if (!start) { Spacer(Modifier.width(10.dp)); Icon(side.icon, null, tint = tint) }
            }
        }
        Box(
            Modifier.offset { IntOffset(x.value.toInt(), 0) }
                .then(if (x.value != 0f) Modifier.background(MaterialTheme.colorScheme.background) else Modifier),
        ) { content() }
    }
}

// ---------------------------------------------------------------- drag to reorder

/** Glides to its new place when the list around it changes order. */
private fun Modifier.glideIntoPlace(on: Boolean): Modifier = composed {
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf(IntOffset.Zero) }
    var anim by remember { mutableStateOf<Animatable<IntOffset, AnimationVector2D>?>(null) }
    this
        .onPlaced { target = it.positionInParent().round() }
        .offset {
            val a = anim ?: Animatable(target, IntOffset.VectorConverter).also { anim = it }
            if (a.targetValue != target) scope.launch { if (on) a.animateTo(target, spring(stiffness = 500f)) else a.snapTo(target) }
            if (on) (anim?.value ?: target) - target else IntOffset.Zero
        }
}

/**
 * A list you put in order by dragging the handle on each row. [row] is given the modifier for its
 * handle. Screen readers get "Move up" and "Move down" on the handle instead.
 */
@Composable
fun <T> ReorderList(items: List<T>, id: (T) -> Any, onMove: (Int, Int) -> Unit, row: @Composable (Int, T, @Composable () -> Unit) -> Unit) {
    val haptic = LocalHapticFeedback.current
    var held by remember { mutableStateOf<Any?>(null) }
    var dy by remember { mutableFloatStateOf(0f) }
    val heights = remember { HashMap<Any, Int>() }
    // The list as it was at the last swap. A quick finger waits for the new order before swapping again.
    val swappedFrom = remember { arrayOfNulls<Any>(1) }
    val now by rememberUpdatedState(items)
    val move by rememberUpdatedState(onMove)
    Column {
        items.forEachIndexed { i, item ->
            val me = id(item)
            key(me) {
                val lifted = held == me
                val index by rememberUpdatedState(i)
                Box(
                    Modifier.zIndex(if (lifted) 1f else 0f).onSizeChanged { heights[me] = it.height }
                        .glideIntoPlace(!lifted)
                        .graphicsLayer { translationY = if (lifted) dy else 0f; val s = if (lifted) 1.02f else 1f; scaleX = s; scaleY = s }
                        .then(if (lifted) Modifier.shadow(16.dp, RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(18.dp)) else Modifier),
                ) {
                    row(i, item) {
                        Box(
                            Modifier.size(48.dp)
                                .semantics {
                                    contentDescription = "Drag to reorder"
                                    customActions = listOfNotNull(
                                        if (index > 0) CustomAccessibilityAction("Move up") { move(index, index - 1); true } else null,
                                        if (index < now.lastIndex) CustomAccessibilityAction("Move down") { move(index, index + 1); true } else null,
                                    )
                                }
                                .pointerInput(me) {
                                    detectDragGestures(
                                        onDragStart = { held = me; dy = 0f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                                        onDragEnd = { held = null; dy = 0f },
                                        onDragCancel = { held = null; dy = 0f },
                                    ) { change, d ->
                                        change.consume()
                                        dy += d.y
                                        // Swap once it's halfway over its neighbour.
                                        val at = now.indexOfFirst { id(it) == me }
                                        val to = if (dy > 0) at + 1 else at - 1
                                        val other = now.getOrNull(to)?.let { heights[id(it)] }
                                        if (at >= 0 && other != null && now !== swappedFrom[0] && kotlin.math.abs(dy) > other / 2f) {
                                            swappedFrom[0] = now
                                            move(at, to)
                                            dy -= if (dy > 0) other else -other
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.DragHandle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- A to Z strip

private val articles = listOf("the ", "a ", "an ")
private fun letterOf(name: String): Char {
    val c = java.text.Normalizer.normalize(name.trim().take(1), java.text.Normalizer.Form.NFD).firstOrNull()?.uppercaseChar() ?: '#'
    return if (c in 'A'..'Z') c else '#'
}

/**
 * Where each letter starts in a list that's already in order. Servers differ on whether "The Beatles"
 * belongs under T or B, so this follows whichever reading matches the order the list came in.
 */
internal fun letterStarts(names: List<String>): List<Pair<Char, Int>> {
    fun strip(n: String): String { val t = n.trim(); val a = articles.firstOrNull { t.startsWith(it, ignoreCase = true) }; return if (a == null) t else t.substring(a.length) }
    val plain = names.map(::letterOf)
    val stripped = names.map { letterOf(strip(it)) }
    fun jumps(l: List<Char>) = l.zipWithNext().count { (a, b) -> a != b }
    val best = if (jumps(stripped) < jumps(plain)) stripped else plain
    val seen = LinkedHashMap<Char, Int>()
    best.forEachIndexed { i, c -> if (c !in seen) seen[c] = i }
    return seen.toList()
}

/** Run a finger down the edge of a long list to jump to a letter. [itemFor] turns a place in the list into a row number. */
@Composable
fun BoxScope.LetterStrip(names: List<String>, state: LazyListState, itemFor: (Int) -> Int) {
    if (names.size < 30) return
    val starts = remember(names) { letterStarts(names) }
    if (starts.size < 5) return
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val jump by rememberUpdatedState(itemFor)
    var touching by remember { mutableIntStateOf(-1) }
    // Short screens get tighter letters, so the whole strip still fits.
    val step = ((androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp - 260) / starts.size).coerceIn(8, 18)
    Box(Modifier.align(Alignment.CenterEnd).padding(top = 48.dp)) {
        Column(
            Modifier.width(22.dp).systemGestureExclusion().semantics { contentDescription = "Jump to a letter" }
                .pointerInput(starts) {
                    awaitEachGesture {
                        fun pick(y: Float) {
                            val i = (y / size.height * starts.size).toInt().coerceIn(0, starts.lastIndex)
                            if (i != touching) {
                                touching = i
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                // Leaves room for the bar at the top.
                                scope.launch { state.scrollToItem(jump(starts[i].second), -76.dp.roundToPx()) }
                            }
                        }
                        val down = awaitFirstDown()
                        down.consume()
                        pick(down.position.y)
                        while (true) {
                            val e = awaitPointerEvent()
                            val c = e.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            pick(c.position.y)
                        }
                        touching = -1
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            starts.forEachIndexed { i, (c, _) ->
                Box(Modifier.height(step.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "$c",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { (step * 0.62f).dp.toSp() }, lineHeight = with(androidx.compose.ui.platform.LocalDensity.current) { step.dp.toSp() }),
                        color = if (i == touching) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (touching >= 0) Box(
            Modifier.offset { IntOffset(-76.dp.roundToPx(), (touching * step + step / 2 - 28).dp.roundToPx()) }.size(56.dp)
                .shadow(12.dp, RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("${starts[touching.coerceAtMost(starts.lastIndex)].first}", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold), color = MaterialTheme.colorScheme.primary)
        }
    }
}
