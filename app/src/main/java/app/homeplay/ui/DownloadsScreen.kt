package app.homeplay.ui

import android.os.StatFs
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SignalCellularConnectedNoInternet0Bar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.homeplay.data.Abs
import app.homeplay.data.AbsItem
import app.homeplay.data.Downloads
import app.homeplay.data.PinnedMusic
import app.homeplay.data.Prefs
import app.homeplay.playback.AppCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything saved on the phone, how much space it takes, and buttons to clear it. */
data class StorageReport(
    val books: List<Triple<AbsItem, Int, Long>>,
    val shows: List<Triple<AbsItem, Int, Long>>,
    val keptSongs: Int,
    val keptBytes: Long,
    val aheadBytes: Long,
    val freeBytes: Long,
) {
    val bookBytes get() = books.sumOf { it.third }
    val showBytes get() = shows.sumOf { it.third }
    val total get() = bookBytes + showBytes + keptBytes + aheadBytes
}

fun scanStorage(ctx: android.content.Context): StorageReport {
    val all = Downloads.onPhone(ctx).sortedByDescending { it.third }
    val free = runCatching { StatFs((ctx.getExternalFilesDir(null) ?: ctx.filesDir).path).availableBytes }.getOrDefault(0L)
    val (songs, kept) = PinnedMusic.usage(ctx)
    return StorageReport(all.filterNot { it.first.isPodcast }, all.filter { it.first.isPodcast }, songs, kept, AppCache.usedBytes(ctx), free)
}

@Composable
fun DownloadsScreen(preview: StorageReport? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    val report by produceState(preview, refresh) {
        if (preview == null) value = withContext(Dispatchers.IO) { scanStorage(ctx) }
    }
    var confirmMusic by remember { mutableStateOf(false) }
    fun size(b: Long) = Formatter.formatShortFileSize(ctx, b)
    fun run(block: () -> Unit) {
        scope.launch { withContext(Dispatchers.IO) { block() }; if (preview == null) refresh++ }
    }

    ScreenScaffold(title = "Downloads") {
        val r = report
        if (r == null) { item { CenteredSpinner() }; return@ScreenScaffold }
        item { StorageHero(r, ::size) }
        if (r.total == 0L) {
            item {
                Message(
                    "Books, episodes and music you save to the phone show up here, so you can see what's taking space.",
                    icon = Icons.Filled.DownloadDone, title = "Nothing saved yet",
                )
            }
            return@ScreenScaffold
        }
        if (r.books.isNotEmpty()) {
            item { SectionLabel("Books", size(r.bookBytes)) }
            r.books.forEach { (b, _, bytes) ->
                item(key = "b" + b.id) {
                    RemovableRow(Abs.coverUrl(b.id), b.title, "${b.author.ifBlank { "Audiobook" }} · ${size(bytes)}") {
                        run { Downloads.deleteItem(ctx, b.id) }
                        Toast.makeText(ctx, "Removed ${b.title} from the phone. It's still on your NAS.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        if (r.shows.isNotEmpty()) {
            item { SectionLabel("Podcasts", size(r.showBytes)) }
            r.shows.forEach { (p, n, bytes) ->
                item(key = "p" + p.id) {
                    RemovableRow(Abs.coverUrl(p.id), p.title, "$n episode${if (n == 1) "" else "s"} · ${size(bytes)}") {
                        run { Downloads.deleteItem(ctx, p.id) }
                        Toast.makeText(ctx, "Removed ${p.title} episodes from the phone.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        item {
            SectionLabel("Music", size(r.keptBytes + r.aheadBytes))
            Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                ActionRow(
                    Icons.Filled.MusicNote, "Kept on phone",
                    when {
                        r.keptSongs == 0 -> "Nothing kept"
                        Prefs.pins.isEmpty() -> "${r.keptSongs} songs · ${size(r.keptBytes)}"
                        else -> "${Prefs.pins.size} playlist${if (Prefs.pins.size == 1) "" else "s"} and albums · ${r.keptSongs} songs · ${size(r.keptBytes)}"
                    },
                    "Stop keeping", enabled = r.keptBytes > 0,
                ) { confirmMusic = true }
                ActionRow(
                    Icons.Filled.SignalCellularConnectedNoInternet0Bar, "Saved ahead",
                    "${size(r.aheadBytes)} · songs and book parts saved for dead zones. Refills as you play.",
                    "Clear", enabled = r.aheadBytes > 0,
                ) { run { AppCache.clear(ctx) } }
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }

    if (confirmMusic) {
        AlertDialog(
            onDismissRequest = { confirmMusic = false },
            title = { Text("Stop keeping music?") },
            text = { Text("Every kept playlist and album is removed from the phone and switched off. You can switch them back on from each playlist.") },
            confirmButton = { TextButton(onClick = { confirmMusic = false; run { PinnedMusic.removeAll(ctx) } }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmMusic = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StorageHero(r: StorageReport, size: (Long) -> String) {
    val lime = MaterialTheme.colorScheme.primary
    val white = MaterialTheme.colorScheme.onSurface
    val parts = listOf(
        Triple("Books", r.bookBytes, lime),
        Triple("Podcasts", r.showBytes, lime.copy(alpha = 0.5f)),
        Triple("Kept music", r.keptBytes, white.copy(alpha = 0.75f)),
        Triple("Saved ahead", r.aheadBytes, white.copy(alpha = 0.3f)),
    )
    var shown by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
    val grow by animateFloatAsState(if (shown) 1f else 0f, tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "grow")
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(26.dp))
            .padding(20.dp),
    ) {
        Text("ON THIS PHONE", style = MaterialTheme.typography.labelMedium, color = lime, letterSpacing = 0.12.em)
        Text(size(r.total), style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em))
        Text("${size(r.freeBytes)} free on your phone", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        // One bar split by what's using the space.
        Row(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            if (r.total > 0) parts.filter { it.second > 0 }.forEach { (_, b, c) ->
                Box(Modifier.weight((b.toFloat() / r.total * grow).coerceAtLeast(0.0001f)).fillMaxHeight().background(c))
            }
            if (grow < 1f || r.total == 0L) Box(Modifier.weight((1f - grow).coerceAtLeast(0.0001f)).fillMaxHeight())
        }
        Spacer(Modifier.height(14.dp))
        parts.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                pair.forEach { (label, b, c) ->
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(c))
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text(size(b), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String, sub: String) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
        Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A saved book or show; the bin removes it from the phone and the row folds away. */
@Composable
private fun RemovableRow(art: String?, title: String, sub: String, onRemove: () -> Unit) {
    var gone by remember { mutableStateOf(false) }
    AnimatedVisibility(!gone, exit = shrinkVertically(tween(260)) + fadeOut(tween(200))) {
        Row(Modifier.fillMaxWidth().easeIn().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(art, Modifier.size(54.dp), corner = 12.dp, elevation = 4.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { gone = true; onRemove() }) {
                Icon(Icons.Filled.DeleteOutline, "Remove from phone", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, sub: String, action: String, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        PillButton(action, onClick, enabled = enabled)
    }
}
