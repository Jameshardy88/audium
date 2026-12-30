package app.homeplay.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.homeplay.data.Abs
import app.homeplay.data.AbsCollection
import app.homeplay.data.AbsItem
import kotlinx.coroutines.launch

/** Collections (shared by everyone on Audiobookshelf) and your own playlists of books. */
@Composable
fun CollectionsScreen(libraryId: String) {
    val cols = gridColumns()
    val nav = LocalNav.current
    val refresh = remember { PageRefresh() }
    val lists = rememberLoaded("collections-$libraryId", refresh) { Abs.collections(libraryId) }
    ScreenScaffold(title = "Collections", refresh = refresh) {
        loaded(lists, Skeleton.GRID) { all ->
            if (all.isEmpty()) item { Message("No collections yet. Press and hold any book and choose Add to a collection to start one.") }
            for ((label, some) in listOf("Shared Collections" to all.filter { !it.isPlaylist }, "Your Playlists" to all.filter { it.isPlaylist })) {
                if (some.isEmpty()) continue
                item { ShelfHeader(label) }
                items(some.chunked(cols)) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { c ->
                            val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            Column(
                                Modifier.weight(1f).pressScale(source, 0.96f).clickable(interactionSource = source, indication = null) { nav.push(Screen.CollectionPage(libraryId, c.key, c.name)) },
                            ) {
                                FannedCovers(c.books.take(3).map { Abs.coverUrl(it.id) }, Modifier.fillMaxWidth().aspectRatio(1f))
                                Spacer(Modifier.height(8.dp))
                                Text(c.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (c.books.size == 1) "1 book" else "${c.books.size} books", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
fun CollectionScreen(s: Screen.CollectionPage) {
    val cols = gridColumns()
    val refresh = remember { PageRefresh() }
    val lists = rememberLoaded("collections-${s.libraryId}", refresh) { Abs.collections(s.libraryId) }
    val c = (lists.state as? Load.Ok)?.value?.firstOrNull { it.key == s.key }
    ScreenScaffold(title = s.name, largeTitle = false, refresh = refresh) {
        item {
            if (c == null) CollectionBanner(s.name, emptyList(), null)
            else CollectionBanner(c.name, c.books.take(3).map { Abs.coverUrl(it.id) }, "${c.books.size} ${if (c.books.size == 1) "book" else "books"} · ${fmtLong(c.books.sumOf { it.duration })}")
        }
        loaded(lists, Skeleton.GRID) {
            if (c == null || c.books.isEmpty()) item { Message("There are no books in this one.") }
            else {
                if (c.description.isNotBlank()) item {
                    Text(c.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                items(c.books.chunked(cols)) { row -> BookGridRow(row, cols) }
            }
        }
    }
}

/** Choosing which collections a book belongs in. Opened from a book's menu or page. */
object CollectionPicker {
    var book by mutableStateOf<AbsItem?>(null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionPickerHost() {
    val book = CollectionPicker.book ?: return
    ModalBottomSheet(
        onDismissRequest = { CollectionPicker.book = null },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
        },
    ) { CollectionPickerBody(book) }
}

@Composable
internal fun CollectionPickerBody(book: AbsItem) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lib = book.libraryId
    val key = "collections-$lib"
    @Suppress("UNCHECKED_CAST")
    var lists by remember { mutableStateOf(LoadCache.get(key) as? List<AbsCollection>) }
    var trouble by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }

    suspend fun reload() {
        runCatching { Abs.collections(lib) }.onSuccess { lists = it; LoadCache.put(key, it) }.onFailure { trouble = friendlyError(it.message ?: "") }
    }
    /** Runs a change on the server, then shows how things stand. */
    fun change(what: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { what() }.onFailure {
                val m = it.message.orEmpty()
                val why = if (m.contains("403") || m.contains("Forbidden", true)) "Your Audiobookshelf login isn't allowed to change shared collections. Use Just me instead." else friendlyError(m)
                Toast.makeText(ctx, why, Toast.LENGTH_LONG).show()
            }
            reload()
            busy = false
        }
    }
    androidx.compose.runtime.LaunchedEffect(lib) { reload() }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(bottom = 20.dp)) {
        SheetTitle("Add to a Collection", book.title)
        val all = lists
        if (all == null) Text(trouble ?: "Loading…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
        all.orEmpty().forEach { c ->
            val inside = c.books.any { it.id == book.id }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp))
                    .clickable { change { Abs.setInCollection(c, book.id, !inside) } }.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (inside) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, if (inside) "In this one" else "Not in this one",
                    tint = if (inside) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(c.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text((if (c.isPlaylist) "Just you" else "Shared") + " · ${c.books.size} ${if (c.books.size == 1) "book" else "books"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Start a new one", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
        Column(Modifier.padding(horizontal = 20.dp)) {
            SheetField(name, { name = it }, "Name", Icons.AutoMirrored.Filled.PlaylistAdd)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                fun make(mine: Boolean) {
                    val n = name.trim()
                    if (n.isEmpty()) Toast.makeText(ctx, "Give it a name first", Toast.LENGTH_SHORT).show()
                    else change { Abs.newCollection(lib, n, book.id, mine); name = "" }
                }
                PillButton("Just me", onClick = { make(true) }, primary = true, modifier = Modifier.weight(1f))
                PillButton("Shared", onClick = { make(false) }, modifier = Modifier.weight(1f))
            }
            Text(
                "Shared ones can be seen by everyone who uses your Audiobookshelf.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, start = 4.dp),
            )
        }
    }
}
