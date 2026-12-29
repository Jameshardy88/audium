package app.homeplay.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.homeplay.data.Abs
import app.homeplay.data.UpNext

/** The button on each episode: add it to Up Next, or take it off again. */
@Composable
fun UpNextButton(e: UpNext.Entry) {
    val ctx = LocalContext.current
    val inList = UpNext.entries().any { it.episodeId == e.episodeId }
    IconButton(onClick = {
        UpNext.toggle(e)
        if (!inList) Toast.makeText(ctx, "Added to Up Next", Toast.LENGTH_SHORT).show()
    }) {
        Icon(
            if (inList) Icons.AutoMirrored.Filled.PlaylistAddCheck else Icons.AutoMirrored.Filled.PlaylistAdd,
            if (inList) "In Up Next, tap to remove" else "Add to Up Next",
            tint = if (inList) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Episodes lined up to play after the current one. */
@Composable
fun UpNextScreen() {
    ScreenScaffold(title = "Up Next") {
        item { UpNextList() }
    }
}

/** The same list, in the player. */
@Composable
fun UpNextSheet(onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        SheetTitle("Up Next")
        UpNextList(onPlay = onDone)
    }
}

@Composable
private fun UpNextList(onPlay: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = UpNext.entries()
    val lime = MaterialTheme.colorScheme.primary
    Column {
        if (list.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(120.dp).background(Brush.radialGradient(listOf(lime.copy(alpha = 0.22f), Color.Transparent))), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, tint = lime, modifier = Modifier.size(30.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Nothing lined up", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Text(
                    "Tap the list button on any episode and it will play straight after the one you're listening to.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            // Summary card
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .background(Brush.radialGradient(listOf(lime.copy(alpha = 0.12f), Color.Transparent), center = Offset(900f, 0f), radius = 700f))
                    .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(fmtLong(list.sumOf { it.duration }), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em), color = lime)
                    Text("${list.size} episode${if (list.size == 1) "" else "s"} lined up", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PillButton("Clear", { UpNext.clear() }, icon = Icons.Filled.Close)
            }
        }
        list.toList().forEachIndexed { i, e ->
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 2.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(if (i == 0) lime.copy(alpha = 0.08f) else Color.Transparent)
                    .clickable {
                        UpNext.remove(e.episodeId)
                        scope.resume(ctx, e.itemId, e.episodeId)
                        onPlay()
                    }.padding(start = 10.dp, end = 0.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${i + 1}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (i == 0) FontWeight.ExtraBold else FontWeight.Medium),
                    color = if (i == 0) lime else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(26.dp),
                )
                Cover(Abs.coverUrl(e.itemId), Modifier.size(54.dp), corner = 12.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    if (i == 0) Text("NEXT", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.12.em, fontWeight = FontWeight.Bold), color = lime)
                    Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOf(e.show, fmtLong(e.duration)).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column {
                    SmallIcon(Icons.Filled.KeyboardArrowUp, "Move up", i > 0) { UpNext.move(i, i - 1) }
                    SmallIcon(Icons.Filled.KeyboardArrowDown, "Move down", i < list.lastIndex) { UpNext.move(i, i + 1) }
                }
                IconButton(onClick = { UpNext.remove(e.episodeId) }) { Icon(Icons.Filled.Close, "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun SmallIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 40.dp, height = 28.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.85f else 0.2f), modifier = Modifier.size(22.dp))
    }
}
