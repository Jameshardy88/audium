package app.homeplay.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.homeplay.data.Abs
import app.homeplay.data.AbsItem
import app.homeplay.data.Prefs
import kotlinx.coroutines.delay

/** The moment after a book ends. Kept in storage too, as most books finish with the phone in a pocket. */
object Finished {
    private var now by mutableStateOf<String?>(null)
    val book: String get() = now ?: Prefs.finishedBook

    fun show(bookId: String) { Prefs.finishedBook = bookId; now = bookId }
    fun done() { Prefs.finishedBook = ""; now = "" }
}

/** What's shown: the book, and the next one in its series if you have it. */
internal class FinishedBook(val book: AbsItem, val next: AbsItem?)

@Composable
fun FinishedHost() {
    val id = Finished.book
    if (id.isEmpty()) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val shown by produceState<FinishedBook?>(null, id) {
        value = null
        // With no signal the next book can't always be worked out, but the one just finished is known.
        val book = runCatching { Abs.detail(ctx, id).item }.getOrNull()
        if (book == null) Finished.done()
        else value = FinishedBook(book, runCatching { Abs.nextInSeries(ctx, id) }.getOrNull())
    }
    shown?.let { f ->
        BackHandler { Finished.done() }
        FinishedPage(f, onPlay = { scope.resume(ctx.applicationContext, it.id); Finished.done() }, onDone = Finished::done)
    }
}

@Composable
internal fun FinishedPage(f: FinishedBook, onPlay: (AbsItem) -> Unit, onDone: () -> Unit) {
    val cover = Abs.coverUrl(f.book.id)
    val colors = rememberArtPalette(cover)
    val haptic = LocalHapticFeedback.current
    val still = remember { !motionOn() }
    // The stamp falls from above the cover and lands with a bump.
    val stamp = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(f.book.id) {
        if (still) return@LaunchedEffect
        delay(450)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        stamp.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 420f))
    }
    // Takes every touch, so nothing underneath is pressed by accident.
    Box(Modifier.fillMaxSize().background(Ink).clickable(interactionSource = null, indication = null) {}) {
        if (colors != null) AuroraBackground(colors, playing = !still)
        Box(Modifier.fillMaxSize().background(Ink.copy(alpha = 0.45f)))
        // At least as tall as the screen, so the cover's glow isn't cut off where the scrolling part begins.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) { Column(
            Modifier.align(Alignment.Center).widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (colors != null) ArtGlow(colors[1], playing = !still, modifier = Modifier.matchParentSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f })
                Cover(cover, Modifier.size(if (isWide()) 150.dp else 230.dp), corner = 20.dp, elevation = 30.dp)
                Text(
                    "FINISHED",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black, letterSpacing = 0.1.em),
                    color = Ink,
                    modifier = Modifier.graphicsLayer {
                        val s = 2.4f - 1.4f * stamp.value
                        scaleX = s; scaleY = s; rotationZ = -11f
                        alpha = (stamp.value * 3f).coerceIn(0f, 1f)
                    }.clip(RoundedCornerShape(10.dp)).background(Lime).padding(4.dp).border(2.dp, Ink, RoundedCornerShape(7.dp)).padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            Spacer(Modifier.height(30.dp))
            Text(f.book.title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em), color = Color.White, textAlign = TextAlign.Center)
            Text(
                listOfNotNull(f.book.author.ifEmpty { null }, f.book.duration.takeIf { it > 0 }?.let { fmtLong(it) }).joinToString(" · "),
                style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(28.dp))
            f.next?.let { n ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.10f)).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Cover(Abs.coverUrl(n.id), Modifier.size(72.dp), corner = 14.dp, elevation = 8.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f).heightIn(min = 72.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                            Text("NEXT IN THE SERIES", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.12.em, fontWeight = FontWeight.Bold), color = Lime)
                            Text(n.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(n.series.ifEmpty { null }, n.duration.takeIf { it > 0 }?.let { fmtLong(it) }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    PillButton("Start listening", onClick = { onPlay(n) }, icon = Icons.Filled.PlayArrow, primary = true, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
                }
            }
            TextButton(onClick = onDone, modifier = Modifier.padding(top = 10.dp)) { Text(if (f.next != null) "Not now" else "Done", color = Color.White, style = MaterialTheme.typography.titleSmall) }
        } }
    }
}
