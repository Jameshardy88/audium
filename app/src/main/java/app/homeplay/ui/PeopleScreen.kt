package app.homeplay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.homeplay.data.People
import app.homeplay.data.Person
import kotlinx.coroutines.launch

/** One colour each, in the order people were added, so two people never look the same until there are more than six. */
private val shades = listOf(0xFF5F7A0F, 0xFF8A4B9E, 0xFF1F7A8C, 0xFFB3541E, 0xFF3F5FB0, 0xFFA83A5B).map { Color(it) }

/** A coloured circle with someone's initial. */
@Composable
private fun Avatar(p: Person, size: Dp, all: List<Person>) {
    Box(Modifier.size(size).clip(CircleShape).background(shades[all.indexOfFirst { it.id == p.id }.coerceAtLeast(0) % shades.size]), contentAlignment = Alignment.Center) {
        Text(p.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold,
            style = if (size < 36.dp) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium)
    }
}

/** On Home: who is using Audium. Tap to switch. Only there once the phone is shared. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonButton() {
    val all = remember { People.all() }
    if (all.size < 2) return
    val me = remember { People.active() }
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = "${me.name} is listening. Switch person" }) { Avatar(me, 30.dp, all) }
    if (open) ModalBottomSheet(
        onDismissRequest = { open = false },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        SheetTitle("Who's listening?")
        PeopleRows(all)
        Spacer(Modifier.navigationBarsPadding().height(20.dp))
    }
}

/** Everyone on this phone. Tapping someone switches to them. */
@Composable
internal fun PeopleRows(all: List<Person>, onRemove: ((Person) -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var going by remember { mutableStateOf<String?>(null) }
    Column {
        all.forEachIndexed { i, p ->
            val here = p.id == People.activeId
            Row(
                Modifier.fillMaxWidth().clickable(enabled = going == null && !here) {
                    going = p.id
                    scope.launch { People.switchTo(ctx, p) }
                }.padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(p, 42.dp, all)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val note = when { going == p.id -> "Switching…"; here -> "Listening now"; else -> null }
                    if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (here) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp))
                else if (onRemove != null && p.id.isNotEmpty()) IconButton(onClick = { onRemove(p) }, enabled = going == null) {
                    Icon(Icons.Filled.Close, "Remove ${p.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (i < all.lastIndex) HorizontalDivider(Modifier.padding(start = 76.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

/** Settings, People: switch, add someone, or take someone off this phone. */
@Composable
internal fun PeoplePage() {
    var all by remember { mutableStateOf(People.all()) }
    var removing by remember { mutableStateOf<Person?>(null) }
    Column {
        Spacer(Modifier.height(8.dp))
        Group { PeopleRows(all) { removing = it } }
        GroupFooter("Tap someone to switch. Audium restarts for a second. Everyone has their own books, music, downloads and settings on this phone, and no password is needed to switch.")
        AddPerson { all = People.all() }
    }
    removing?.let { p ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${p.name} from this phone?") },
            text = { Text("Deletes ${p.name}'s downloads and settings here. Their accounts and their places in books stay on the servers, so they can be added again.") },
            confirmButton = { TextButton(onClick = { People.remove(p); all = People.all(); removing = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AddPerson(onAdded: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    GroupTitle("ADD SOMEONE")
    Group {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Username") }, singleLine = true, enabled = !busy,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, singleLine = true, enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
            if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(12.dp))
            PillButton(if (busy) "Checking…" else "Add", onClick = {
                val user = name.trim()
                if (People.all().any { it.name.equals(user, ignoreCase = true) }) { note = "$user is already on this phone."; return@PillButton }
                busy = true; note = ""
                scope.launch {
                    val c = People.check(user, pass.trim())
                    if (c.ok) {
                        val p = People.add(user, pass, c)
                        note = listOfNotNull(
                            "${p.name} is ready.",
                            c.books?.takeIf { it.isNotEmpty() }?.let { "Books aren't set up: $it." },
                            c.music?.takeIf { it.isNotEmpty() }?.let { "Music isn't set up: $it." },
                        ).joinToString(" ")
                        name = ""; pass = ""
                        onAdded()
                    } else note = when {
                        c.books == null && c.music == null -> "Set up your own servers first, in Settings, under Servers."
                        else -> "Couldn't sign in. ${(c.books ?: c.music).orEmpty()}."
                    }
                    busy = false
                }
            }, icon = Icons.Filled.PersonAdd, primary = true, enabled = !busy && name.isNotBlank() && pass.isNotBlank(), modifier = Modifier.fillMaxWidth())
        }
    }
    GroupFooter("They need an account on your servers first, with the same name and password for books and music. You only type it once.")
}
