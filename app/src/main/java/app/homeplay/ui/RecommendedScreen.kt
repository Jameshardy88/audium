package app.homeplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.homeplay.data.AbsAuthor
import app.homeplay.data.AbsItem
import app.homeplay.data.AuthorBooks
import app.homeplay.data.BookPicks
import app.homeplay.data.Prefs
import app.homeplay.data.ShopBook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun audibleError(e: Throwable) = e.message?.takeIf { it.startsWith("Audible") } ?: friendlyError(e.message ?: "")

private fun picksKey(libraryId: String) = "picks-${Prefs.absUser}-$libraryId"

/** Books you don't have, picked from what you're listening to and finished lately. */
@Composable
fun RecommendedScreen(libraryId: String) {
    val refresh = remember { PageRefresh() }
    val links = LocalUriHandler.current
    // Pulling down works them out afresh; otherwise only when what you're listening to has changed.
    val loaded = rememberLoaded(picksKey(libraryId), refresh) {
        try { BookPicks.check(libraryId, force = refresh.refreshing) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { BookPicks.saved(libraryId)?.takeIf { !refresh.refreshing } ?: throw e }
    }
    val hidden = BookPicks.hidden()
    ScreenScaffold(title = "Recommended", refresh = refresh) {
        item {
            Text(
                "Books you don't have yet, picked from what you're listening to and have finished lately.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        loaded(loaded, Skeleton.ROWS) { r ->
            val shown = r.picks.filter { it.book.key !in hidden }
            when {
                r.from.isEmpty() -> item { Message("Start or finish a book, then come back for ideas.", icon = Icons.Filled.AutoAwesome) }
                shown.isEmpty() -> item { Message("No ideas right now. This changes as you listen.", icon = Icons.Filled.AutoAwesome) }
            }
            val (known, fresh) = shown.partition { it.knownAuthor }
            val (series, single) = fresh.partition { it.book.series.isNotEmpty() }
            for ((label, some) in listOf("SERIES TO START" to series, "SINGLE BOOKS" to single, "FROM AUTHORS YOU KNOW" to known)) {
                if (some.isEmpty()) continue
                item(key = label) { SmallHeading(label) }
                items(some, key = { it.book.key }) { p -> PickCard(p, { links.open(p.book) }) { BookPicks.hide(p) } }
            }
            item(key = "foot") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Text("From Audible's public catalogue. Pull down to look again.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (hidden.isNotEmpty()) TextButton(onClick = { BookPicks.unhideAll() }) { Text("Bring back the ${hidden.size} marked not for me") }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }
}

private fun UriHandler.open(b: ShopBook) { runCatching { openUri(b.link) } }

@Composable
private fun PickCard(p: BookPicks.Pick, onOpen: () -> Unit, onNotForMe: () -> Unit) {
    val b = p.book
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 7.dp).fillMaxWidth().easeIn().clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClickLabel = "Open on Audible", onClick = onOpen).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(b.cover.ifEmpty { null }, Modifier.size(92.dp), corner = 14.dp, elevation = 6.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(b.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(b.author, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (b.series.isNotEmpty()) Text(
                    b.series + if (b.number.isNotEmpty()) ", book ${b.number}" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val facts = listOfNotNull(
                    fmtLong(b.minutes * 60.0).takeIf { b.minutes > 0 },
                    "%.1f out of 5".format(Locale.UK, b.rating).takeIf { b.ratings >= 10 },
                )
                if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        Text(
            (if (p.listening) "Because you're listening to " else "Because you finished ") + p.because,
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TrialButton("See on Audible", Icons.AutoMirrored.Filled.OpenInNew, true, onOpen, Modifier.weight(1f))
            TrialButton("Not for me", Icons.Filled.ThumbDown, false, onNotForMe, Modifier.weight(1f))
        }
    }
}

/** On the Books tab, once you've opened Recommended for the first time. Keeps itself up to date. */
@Composable
internal fun BooksToGetShelf(libraryId: String) {
    val nav = LocalNav.current
    val links = LocalUriHandler.current
    var r by remember(libraryId) { mutableStateOf(BookPicks.saved(libraryId)) }
    LaunchedEffect(libraryId) {
        if (r != null) try { r = BookPicks.check(libraryId) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }
    val hidden = BookPicks.hidden()
    val picks = r?.picks.orEmpty().filter { it.book.key !in hidden }
    if (picks.isEmpty()) return
    ShelfHeader("Books to Get") { nav.push(Screen.Recommended(libraryId)) }
    TileRow(picks.take(12)) { ShopTile(it.book) { links.open(it.book) } }
}

@Composable
private fun ShopTile(b: ShopBook, sub: String = b.author, onClick: () -> Unit) =
    CoverTile(b.cover.ifEmpty { null }, b.title, sub, width = 140.dp, onClick = onClick)

/** Under an author's books: what else they've written. Fetched only when asked, then remembered. */
@Composable
internal fun MissingByAuthor(author: AbsAuthor, owned: List<AbsItem>) {
    val scope = rememberCoroutineScope()
    val links = LocalUriHandler.current
    var found by remember(author.id) { mutableStateOf(AuthorBooks.saved(author.id)) }
    var busy by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf<String?>(null) }
    fun check() {
        if (busy) return
        busy = true; trouble = null
        scope.launch {
            try { found = AuthorBooks.check(author, owned) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { trouble = audibleError(e) }
            finally { busy = false }
        }
    }
    val r = found
    val groups = remember(r, owned) { AuthorBooks.groups(AuthorBooks.stillMissing(r?.books.orEmpty(), owned)) }
    Column(Modifier.fillMaxWidth().padding(top = 26.dp)) {
        Text("More by ${author.name}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), modifier = Modifier.padding(horizontal = 20.dp))
        val said = when {
            trouble != null -> trouble!!
            busy -> "Checking Audible…"
            r == null -> "See what else they've written that you don't have, and what's on the way."
            groups.isEmpty() -> "You have everything of theirs that Audible lists."
            else -> "Not in your library. Tap a book to see it on Audible."
        }
        Text(said, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        groups.forEach { (name, books) ->
            SmallHeading(name.uppercase())
            TileRow(books) { b ->
                Box {
                    ShopTile(b, if (b.notOutYet) outOn(b.release) else b.release.take(4)) { links.open(b) }
                    if (b.number.isNotEmpty()) Surface(shape = RoundedCornerShape(50), color = Ink.copy(alpha = 0.8f), contentColor = Lime, modifier = Modifier.padding(8.dp)) {
                        Text("#${b.number}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
            }
        }
        PillButton(
            if (busy) "Checking…" else if (r == null) "Find more books" else "Check again",
            onClick = { check() }, icon = Icons.Filled.Search, modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
        )
    }
}

private fun outOn(date: String) = runCatching { "Out " + LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)) }.getOrDefault("Coming soon")
