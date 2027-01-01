package app.homeplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import app.homeplay.data.Abs
import app.homeplay.data.AbsEpisodeRef
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The app's usual sheet from the bottom of the screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudiumSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 0.dp,
    scrimColor = Color.Black.copy(alpha = 0.55f),
    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    dragHandle = {
        Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
    },
) { Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(bottom = 20.dp)) { content() } }

/** A few lines about someone, opening out when tapped. */
@Composable
internal fun Bio(html: String) {
    val text = remember(html) { HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim() }
    if (text.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    // Only offer More when there is more.
    var long by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable(enabled = long || open) { open = !open }.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (open) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!open) long = it.hasVisualOverflow },
        )
        if (long || open) Text(if (open) "Less" else "More", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
    }
}

// ---------------------------------------------------------------- what an episode is about

/** The start of an episode's notes as plain words. Long shows list hundreds, so only the beginning is worked out. */
internal fun notesPreview(notes: String): String {
    val start = notes.take(700).replace(Regex("<[^>]*>?"), " ")
    return HtmlCompat.fromHtml(start, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().replace(Regex("\\s+"), " ").trim()
}

/** Tidies notes for showing: gaps between paragraphs, dots on lists, and line breaks kept in plain ones. */
internal fun notesHtml(notes: String): String =
    if (Regex("<(p|br|div|ul|ol)\\b", RegexOption.IGNORE_CASE).containsMatchIn(notes))
        notes.trim().replace(Regex("</(p|ul|ol)>\\s*(?=\\S)", RegexOption.IGNORE_CASE)) { it.value.trim() + "<br>" }
            .replace(Regex("<li\\b[^>]*>", RegexOption.IGNORE_CASE)) { it.value + "• " }
    else notes.trim().replace("\r", "").replace("\n", "<br>")

object EpisodeNotes {
    var showing by mutableStateOf<AbsEpisodeRef?>(null)
}

/** Two lines of an episode's notes in a list. Tap for the rest. */
@Composable
internal fun NotesPreview(ref: AbsEpisodeRef, modifier: Modifier = Modifier) {
    val text = remember(ref.episode.id, ref.episode.notes) { notesPreview(ref.episode.notes) }
    if (text.isEmpty()) return
    Text(
        text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Read the episode notes") { EpisodeNotes.showing = ref }.padding(vertical = 5.dp),
    )
}

@Composable
fun EpisodeNotesHost() {
    val ref = EpisodeNotes.showing ?: return
    AudiumSheet({ EpisodeNotes.showing = null }) { EpisodeNotesBody(ref) { EpisodeNotes.showing = null } }
}

@Composable
internal fun EpisodeNotesBody(ref: AbsEpisodeRef, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lime = MaterialTheme.colorScheme.primary
    // The player only knows an episode's name, so its notes may still need fetching. Null while that happens.
    val episode by produceState(ref.episode.takeIf { it.notes.isNotEmpty() }, ref) {
        if (value == null) value = runCatching { Abs.detail(ctx, ref.item.id).episodes.firstOrNull { it.id == ref.episode.id } }.getOrNull() ?: ref.episode
    }
    val e = episode ?: ref.episode
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(Abs.coverUrl(ref.item.id), Modifier.size(64.dp), corner = 14.dp, elevation = 8.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            val facts = listOfNotNull(
                ref.item.title,
                e.publishedAt.takeIf { it > 0 }?.let { SimpleDateFormat("d MMM yyyy", Locale.UK).format(Date(it)) },
                e.duration.takeIf { it > 0 }?.let { fmtLong(it) },
            )
            Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    PillButton("Play", onClick = { scope.resume(ctx.applicationContext, ref.item.id, ref.episode.id); onDone() }, icon = Icons.Filled.PlayArrow, primary = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
    val words = remember(e.notes, lime) {
        AnnotatedString.fromHtml(notesHtml(e.notes), TextLinkStyles(SpanStyle(color = lime)))
    }
    Text(
        when {
            episode == null -> AnnotatedString("Loading…")
            words.isBlank() -> AnnotatedString("This episode came without any notes.")
            else -> words
        },
        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
    )
}
