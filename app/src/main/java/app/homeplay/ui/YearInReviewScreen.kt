package app.homeplay.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import kotlin.math.roundToInt
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.border
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.homeplay.data.Abs
import app.homeplay.data.Navidrome
import app.homeplay.data.Stats
import app.homeplay.data.YearReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Locale

private class ReviewCard(val colors: List<Color>, val content: @Composable () -> Unit)

/** Year in Review: swipeable cards, each one shareable as a picture. */
@Composable
fun YearInReviewScreen(preview: Stats.Data? = null, year: Int = YearReview.defaultYear(), shareable: Boolean = true) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    Box(Modifier.fillMaxSize().background(Ink)) {
        Loader("year-review-$year", load = { YearReview.build(preview ?: Stats.load(ctx), year) }) { r ->
            val cards = remember(r) { cardsFor(r) }
            val pager = rememberPagerState { cards.size }
            val layer = rememberGraphicsLayer()
            val scope = rememberCoroutineScope()
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                // Progress dashes, like stories
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(cards.size) { i ->
                        Box(
                            Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp))
                                .background(if (i <= pager.currentPage) Lime else Color.White.copy(alpha = 0.18f))
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = nav.pop) { Icon(Icons.AutoMirrored.Filled.ArrowBackIos, "Back", tint = Color.White, modifier = Modifier.size(20.dp)) }
                    Text("$year in Review", color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    IconButton(onClick = {
                        scope.launch {
                            val bmp = layer.toImageBitmap().asAndroidBitmap()
                            val uri = withContext(Dispatchers.IO) {
                                val dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "shared").apply { mkdirs() }
                                val f = File(dir, "audium-$year-${pager.currentPage + 1}.png")
                                f.outputStream().use { bmp.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.PNG, 100, it) }
                                FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                            }
                            val send = Intent(Intent.ACTION_SEND).setType("image/png")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            ctx.startActivity(Intent.createChooser(send, "Share"))
                        }
                    }) { Icon(Icons.Filled.Share, "Share this card", tint = Color.White) }
                }
                HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), pageSpacing = 12.dp) { page ->
                    val card = cards[page]
                    val m = Modifier.fillMaxWidth().aspectRatio(9f / 15f).clip(RoundedCornerShape(32.dp))
                        .background(Brush.linearGradient(card.colors))
                        .border(1.dp, Brush.verticalGradient(listOf(Lime.copy(alpha = 0.35f), Color.White.copy(alpha = 0.04f))), RoundedCornerShape(32.dp))
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(
                            if (shareable && page == pager.currentPage) m.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) } else m,
                        ) {
                            ReviewGlow(page)
                            Box(Modifier.fillMaxSize().padding(28.dp)) {
                                card.content()
                                Text("AUDIUM", color = Lime, style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.2.em, fontWeight = FontWeight.Black), modifier = Modifier.align(Alignment.BottomStart))
                            }
                        }
                    }
                }
                Text("Swipe for more", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth().padding(12.dp), textAlign = TextAlign.Center)
            }
        }
    }
}

private fun hrs(seconds: Double): String {
    val h = seconds / 3600
    return if (h >= 10) "%,d".format(Locale.UK, h.toInt()) else "%.1f".format(Locale.UK, h)
}

@Composable
private fun Kicker(text: String) = Text(text.uppercase(), color = Lime, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)

@Composable
private fun Big(text: String, size: Int = 64) {
    // Whole numbers count up from zero when the card appears.
    val target = text.toIntOrNull()
    val shown = if (target != null && target > 0) {
        val n = remember(text) { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(text) { n.animateTo(target.toFloat(), androidx.compose.animation.core.tween(1200, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
        n.value.roundToInt().toString()
    } else text
    Text(shown, color = Lime, fontSize = size.sp, lineHeight = (size * 1.05).sp, fontWeight = FontWeight.Black, letterSpacing = (-0.04).em)
}

/** Soft lime light drifting across each card, placed differently on every card. */
@Composable
private fun BoxScope.ReviewGlow(page: Int) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "reviewGlow")
    val phase by t.animateFloat(0f, (2 * Math.PI).toFloat(), androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(18_000, easing = androidx.compose.animation.core.LinearEasing)), label = "p")
    androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
        val spots = listOf(androidx.compose.ui.geometry.Offset(0.85f, 0.12f), androidx.compose.ui.geometry.Offset(0.1f, 0.85f), androidx.compose.ui.geometry.Offset(0.2f, 0.2f), androidx.compose.ui.geometry.Offset(0.9f, 0.8f))
        val a = spots[page % spots.size]
        val b = spots[(page + 2) % spots.size]
        val r = size.maxDimension * 0.75f
        val ca = androidx.compose.ui.geometry.Offset(size.width * (a.x + 0.06f * kotlin.math.cos(phase)), size.height * (a.y + 0.04f * kotlin.math.sin(phase)))
        val cb = androidx.compose.ui.geometry.Offset(size.width * (b.x - 0.05f * kotlin.math.sin(phase)), size.height * (b.y + 0.05f * kotlin.math.cos(phase)))
        drawCircle(Brush.radialGradient(listOf(Lime.copy(alpha = 0.28f), Color.Transparent), ca, r), r, ca)
        drawCircle(Brush.radialGradient(listOf(Lime.copy(alpha = 0.10f), Color.Transparent), cb, r * 0.8f), r * 0.8f, cb)
    }
}

@Composable
private fun Body(text: String) = Text(text, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.titleMedium)

@Composable
private fun Art(url: String?) {
    Cover(url, Modifier.fillMaxWidth(0.62f).aspectRatio(1f), corner = 14.dp, elevation = 18.dp)
}

private val grad = listOf(
    listOf(Color(0xFF2E3D07), Ink),
    listOf(Color(0xFF2A2B31), Ink),
    listOf(Color(0xFF34470B), Color(0xFF14160F)),
    listOf(Color(0xFF1E1F24), Ink),
    listOf(Color(0xFF5F7A0F), Color(0xFF1A2205)),
    listOf(Color(0xFF34353B), Ink),
    listOf(Color(0xFF4A600C), Ink),
)

private fun cardsFor(r: YearReview): List<ReviewCard> {
    val cards = mutableListOf<ReviewCard>()
    fun add(content: @Composable () -> Unit) { cards += ReviewCard(grad[cards.size % grad.size], content) }

    add {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Kicker("Your ${r.year} in Review")
            Spacer(Modifier.height(14.dp))
            Big(hrs(r.totalSeconds), 88)
            Body("hours of listening")
            Spacer(Modifier.height(20.dp))
            Body("Across ${r.daysListened} days. That's about ${hrs(r.totalSeconds / maxOf(1, r.daysListened))} hours on a day you listened.")
        }
    }
    val parts = listOf("book" to "Books", "podcast" to "Podcasts", "music" to "Music", "radio" to "Radio").filter { (r.byKind[it.first] ?: 0.0) > 0 }
    if (parts.size > 1) add {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Kicker("Where your time went")
            Spacer(Modifier.height(18.dp))
            parts.forEach { (k, label) ->
                val s = r.byKind[k] ?: 0.0
                Text(label, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.titleMedium)
                Text("${hrs(s)} hrs · ${(100 * s / r.totalSeconds).toInt()}%", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(12.dp))
            }
        }
    }
    r.topBook?.let { b ->
        add {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Kicker("Your top book")
                Spacer(Modifier.height(18.dp))
                Art(Abs.coverUrl(b.itemId))
                Spacer(Modifier.height(18.dp))
                Text(b.name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Body(b.sub)
                Body("${hrs(b.seconds)} hours together")
            }
        }
    }
    if (r.booksFinished.isNotEmpty() || r.topAuthor != null) add {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Kicker("Books finished")
            Big("${r.booksFinished.size}", 96)
            r.booksFinished.take(6).forEach { Text(it, color = Color.White, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (r.booksFinished.size > 6) Text("and ${r.booksFinished.size - 6} more", color = Color.White.copy(alpha = 0.7f))
            r.topAuthor?.let { a ->
                Spacer(Modifier.height(20.dp))
                Kicker("Top author")
                Text(a.name, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                Body("${hrs(a.seconds)} hours · ${a.sub}")
            }
        }
    }
    r.topArtist?.let { a ->
        add {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Kicker("Your top artist")
                Spacer(Modifier.height(10.dp))
                Big(a.name, 52)
                Body("${a.count} plays · ${hrs(a.seconds)} hours")
                r.topSong?.let { s ->
                    Spacer(Modifier.height(28.dp))
                    Kicker("Song of the year")
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Cover(Navidrome.coverUrl(s.itemId, 300), Modifier.size(72.dp), corner = 10.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(s.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Body("${s.sub} · ${s.count} plays")
                        }
                    }
                }
                Spacer(Modifier.height(28.dp))
                Body("${r.songCount} different songs from ${r.artistCount} artists.")
            }
        }
    }
    if (r.topShow != null || r.topStation != null) add {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            r.topShow?.let { p ->
                Kicker("Top podcast")
                Spacer(Modifier.height(12.dp))
                Cover(Abs.coverUrl(p.itemId), Modifier.size(120.dp), corner = 14.dp)
                Spacer(Modifier.height(12.dp))
                Text(p.name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                Body("${p.sub} · ${hrs(p.seconds)} hours")
                Spacer(Modifier.height(28.dp))
            }
            r.topStation?.let { st ->
                Kicker("Top radio station")
                Text(st.name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                Body("${hrs(st.seconds)} hours tuned in")
            }
        }
    }
    add {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            r.biggestDay?.let { (d, s) ->
                Kicker("Your biggest day")
                Text(d.format(DateTimeFormatter.ofPattern("d MMMM", Locale.UK)), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Black)
                Body("${hrs(s)} hours in one day")
                Spacer(Modifier.height(28.dp))
            }
            Kicker("Longest streak")
            Text("${r.longestStreak} days", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Black)
            Body("in a row with something playing")
        }
    }
    add {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Kicker("Your listening personality")
            Spacer(Modifier.height(20.dp))
            Box(Modifier.size(120.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Text(r.personality.title.split(" ").joinToString("") { it.take(1) }, color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(20.dp))
            Big(r.personality.title, 44)
            Spacer(Modifier.height(8.dp))
            Text(r.personality.detail, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }
    return cards
}
