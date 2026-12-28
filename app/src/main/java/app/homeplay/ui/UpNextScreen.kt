package app.homeplay.ui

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
        Text("Up Next", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        UpNextList(onPlay = onDone)
    }
}

@Composable
private fun UpNextList(onPlay: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = UpNext.entries()
    Column {
        if (list.isEmpty()) {
            Message("Nothing lined up. Tap the list button on any episode to add it here, and it will play straight after the one you're listening to.")
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${list.size} episode${if (list.size == 1) "" else "s"} · ${fmtLong(list.sumOf { it.duration })}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { UpNext.clear() }) { Text("Clear") }
            }
        }
        list.toList().forEachIndexed { i, e ->
            Row(
                Modifier.fillMaxWidth().clickable {
                    UpNext.remove(e.episodeId)
                    scope.resume(ctx, e.itemId, e.episodeId)
                    onPlay()
                }.padding(start = 20.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(Abs.coverUrl(e.itemId), Modifier.size(52.dp), corner = 8.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOf(e.show, fmtLong(e.duration)).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { UpNext.move(i, i - 1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                IconButton(onClick = { UpNext.move(i, i + 1) }, enabled = i < list.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                IconButton(onClick = { UpNext.remove(e.episodeId) }) { Icon(Icons.Filled.Close, "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            HorizontalDivider(Modifier.padding(start = 86.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
        Spacer(Modifier.height(40.dp))
    }
}
