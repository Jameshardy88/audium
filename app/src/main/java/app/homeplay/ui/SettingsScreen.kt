package app.homeplay.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import app.homeplay.playback.AudioFx
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.homeplay.data.Abs
import app.homeplay.data.Navidrome
import app.homeplay.data.Prefs
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen() {
    val scope = rememberCoroutineScope()
    ScreenScaffold(title = "Settings") {
        item {
            Text(
                "Use each server's Tailscale address so they work anywhere, for example http://my-nas:13378",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        item {
            var url by remember { mutableStateOf(Prefs.absUrl) }
            var user by remember { mutableStateOf(Prefs.absUser) }
            var pass by remember { mutableStateOf(Prefs.absPass) }
            var status by remember { mutableStateOf("") }
            ServerGroup(
                title = "AUDIOBOOKSHELF · BOOKS AND PODCASTS",
                url = url, onUrl = { url = it }, urlHint = "http://my-nas:13378",
                user = user, onUser = { user = it },
                pass = pass, onPass = { pass = it },
                status = status,
                onSave = {
                    Prefs.absUrl = url; Prefs.absUser = user; Prefs.absPass = pass; Prefs.absToken = ""
                    url = Prefs.absUrl
                    status = "Checking…"
                    scope.launch {
                        status = try { Abs.test(); "Connected ✓" } catch (e: Exception) { "Couldn't connect: ${e.message}" }
                    }
                },
            )
        }
        item {
            var url by remember { mutableStateOf(Prefs.ndUrl) }
            var user by remember { mutableStateOf(Prefs.ndUser) }
            var pass by remember { mutableStateOf(Prefs.ndPass) }
            var status by remember { mutableStateOf("") }
            ServerGroup(
                title = "NAVIDROME · MUSIC",
                url = url, onUrl = { url = it }, urlHint = "http://my-nas:4533",
                user = user, onUser = { user = it },
                pass = pass, onPass = { pass = it },
                status = status,
                onSave = {
                    Prefs.ndUrl = url; Prefs.ndUser = user; Prefs.ndPass = pass
                    url = Prefs.ndUrl
                    status = "Checking…"
                    scope.launch {
                        status = try { Navidrome.test(); "Connected ✓" } catch (e: Exception) { "Couldn't connect: ${e.message}" }
                    }
                },
            )
        }
        item {
            var ahead by remember { mutableIntStateOf(Prefs.prefetchCount) }
            GroupTitle("DEAD ZONES")
            Group {
                Column(Modifier.padding(16.dp)) {
                    Text("Songs to save ahead: $ahead", style = MaterialTheme.typography.bodyLarge)
                    Slider(
                        value = ahead.toFloat(),
                        onValueChange = { ahead = it.roundToInt(); Prefs.prefetchCount = ahead },
                        valueRange = 1f..20f,
                        steps = 18,
                        colors = androidx.compose.material3.SliderDefaults.colors(
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent,
                        ),
                    )
                }
            }
            GroupFooter("While you have signal, the next $ahead songs in your queue are saved to the phone so music keeps playing with no signal. Old ones are cleared out automatically.")
        }
        item { OfflineLibraryGroup() }
        item { SoundGroup() }
        item { SleepGroup() }
        item {
            val nav = LocalNav.current
            var lyricsOnline by remember { mutableStateOf(Prefs.onlineLyrics) }
            var mobile by remember { mutableStateOf(Prefs.pinOnMobile) }
            GroupTitle("PLAYBACK")
            Group {
                Row(
                    Modifier.fillMaxWidth().clickable { nav.push(Screen.Equalizer) }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Equaliser", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(if (AudioFx.enabled) "On" else "Off", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow("Find lyrics online", lyricsOnline) { lyricsOnline = it; Prefs.onlineLyrics = it }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow("Keep music using mobile data", mobile) { mobile = it; Prefs.pinOnMobile = it }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                var smart by remember { mutableStateOf(Prefs.smartShuffle) }
                SwitchRow("Smart shuffle", smart) { smart = it; Prefs.smartShuffle = it }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                var rewind by remember { mutableStateOf(Prefs.smartRewind) }
                SwitchRow("Rewind a little after a pause", rewind) { rewind = it; Prefs.smartRewind = it }
            }
            GroupFooter("Lyrics come from your music files first. If a song has none, Audium looks it up on lrclib.net, a free lyrics library. Playlists and albums you keep on the phone download over Wi-Fi only unless mobile data is switched on. Smart shuffle avoids the same artist twice in a row. After a pause, books and podcasts go back 5 seconds (paused over a minute), 15 seconds (over 10 minutes) or 30 seconds (over an hour). Each book remembers its own speed, and new books by the same narrator start at that speed too.")
        }
        item {
            GroupTitle("PLAY HISTORY")
            Group {
                Text(
                    "Every song you listen to is reported to Navidrome, which keeps your Recently Played and Most Played lists up to date. To also send them to Last.fm or ListenBrainz, link your account once in Navidrome's website, under your profile's Personal settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        item {
            GroupTitle("ANDROID AUTO")
            Group {
                Text(
                    "Audium shows in Android Auto with Continue Listening, your playlists, new music, loved songs and saved radio stations. Because Audium isn't from the Play Store, Android Auto hides it until you allow it once: open Android Auto's settings, tap Version repeatedly until developer settings unlock, then in the menu at the top choose Developer settings and turn on Unknown sources.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        item {
            var resume by remember { mutableStateOf(Prefs.autoResume) }
            GroupTitle("CAR AND HEADPHONES")
            Group {
                SwitchRow("Carry on when the car reconnects", resume) { resume = it; Prefs.autoResume = it }
            }
            GroupFooter("Playback always pauses the moment Bluetooth, headphones or the car disconnect, and never carries on through the phone speaker. With this on, it picks up again when Bluetooth reconnects (within 12 hours). If Android has closed Audium, pressing play in the car starts your last book, episode or playlist where you left off.")
        }
        item {
            var delEp by remember { mutableStateOf(Prefs.autoDeleteEpisodes) }
            var delBook by remember { mutableStateOf(Prefs.autoDeleteBooks) }
            GroupTitle("STORAGE")
            Group {
                SwitchRow("Remove played episodes", delEp) { delEp = it; Prefs.autoDeleteEpisodes = it }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow("Remove finished books", delBook) { delBook = it; Prefs.autoDeleteBooks = it }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                val ctx = androidx.compose.ui.platform.LocalContext.current
                var overnight by remember { mutableStateOf(Prefs.overnightDownloads) }
                SwitchRow("Download overnight", overnight) {
                    overnight = it; Prefs.overnightDownloads = it
                    app.homeplay.data.OvernightDownloads.schedule(ctx)
                }
            }
            GroupFooter("When the phone is charging on Wi-Fi (usually overnight), Audium saves the books you're listening to, the next book in a series once you're three-quarters through, and your 5 newest unplayed episodes. Downloads are removed from the phone once played or finished, including ones you finish in another Audiobookshelf app. They stay on your NAS.")
        }
        item {
            CastingGroup()
        }
        item {
            UpdatesGroup()
        }
        item {
            BackupGroup()
        }
        item {
            GroupTitle("SYNC")
            Group {
                Text(
                    "Your place in every book and podcast is saved to Audiobookshelf as you listen, so you can carry on in any other app. If you listened somewhere else since, pressing play here jumps to that newer point.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
            Text(
                "Audium ${app.homeplay.BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(100.dp))
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
internal fun GroupTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 36.dp, end = 20.dp, top = 28.dp, bottom = 6.dp),
    )
}

@Composable
internal fun GroupFooter(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 36.dp, end = 28.dp, top = 6.dp),
    )
}

@Composable
internal fun Group(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    ) { Column { content() } }
}

@Composable
private fun GroupField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
    password: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    var visible by remember { mutableStateOf(false) }
    TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            autoCorrectEnabled = false,
            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
        ),
        trailingIcon = if (password) {
            {
                androidx.compose.material3.IconButton(onClick = { visible = !visible }) {
                    androidx.compose.material3.Icon(
                        if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (visible) "Hide password" else "Show password",
                    )
                }
            }
        } else null,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ServerGroup(
    title: String,
    url: String, onUrl: (String) -> Unit, urlHint: String,
    user: String, onUser: (String) -> Unit,
    pass: String, onPass: (String) -> Unit,
    status: String,
    onSave: () -> Unit,
) {
    GroupTitle(title)
    Group {
        GroupField("Server address", url, onUrl, urlHint, keyboard = KeyboardType.Uri)
        HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        GroupField("Username", user, onUser)
        HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        GroupField("Password", pass, onPass, password = true, keyboard = KeyboardType.Password)
    }
    Spacer(Modifier.height(10.dp))
    PillButton("Save and Test", onClick = onSave, primary = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
    if (status.isNotEmpty()) GroupFooter(status)
}

@Composable
internal fun CastingGroup() {
    var abs by remember { mutableStateOf(Prefs.castAbsUrl) }
    var nd by remember { mutableStateOf(Prefs.castNdUrl) }
    GroupTitle("CASTING")
    Group {
        GroupField("Audiobookshelf home address", abs, { abs = it; Prefs.castAbsUrl = it }, placeholder = "http://192.168.1.20:13378", keyboard = KeyboardType.Uri)
        HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        GroupField("Navidrome home address", nd, { nd = it; Prefs.castNdUrl = it }, placeholder = "http://192.168.1.20:4533", keyboard = KeyboardType.Uri)
    }
    GroupFooter("To cast, tap the Cast button at the top of the player and pick a speaker or TV. Chromecasts and Google speakers aren't on Tailscale, so they reach your NAS by its address on your home Wi-Fi: the same as the Tailscale addresses above, but with the NAS's home IP (find it in your router or the NAS's network settings). Casting works at home only.")
}

@Composable
private fun OfflineLibraryGroup() {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var status by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf(Prefs.lastSnapshot) }
    var quality by remember { mutableIntStateOf(Prefs.mobileBitrate) }
    var menu by remember { mutableStateOf(false) }
    GroupTitle("NO SIGNAL")
    Group {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = !running) {
                running = true
                scope.launch {
                    app.homeplay.data.LibrarySnapshot.run(ctx) { status = it }
                    running = false
                    last = Prefs.lastSnapshot
                }
            }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(if (running) "Saving library…" else "Save library for offline", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                val sub = when {
                    running && status.isNotEmpty() -> status
                    last > 0 -> "Last saved " + java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.UK).format(java.util.Date(last))
                    else -> "Not saved yet"
                }
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (running) androidx.compose.material3.CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        }
        HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Box {
            Row(Modifier.fillMaxWidth().clickable { menu = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Music on mobile data", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(app.homeplay.playback.MobileQuality.OPTIONS.firstOrNull { it.first == quality }?.second.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                app.homeplay.playback.MobileQuality.OPTIONS.forEach { (kbps, label) ->
                    androidx.compose.material3.DropdownMenuItem(text = { Text(label) }, onClick = { quality = kbps; Prefs.mobileBitrate = kbps; menu = false })
                }
            }
        }
    }
    GroupFooter("Audium keeps a copy of every list you open, so you can browse and search with no signal. Save library copies everything at once (just the lists, not the music, so it's small). It also happens overnight with the downloads. On mobile data, music streams at the quality you choose here to save data. Songs already saved on the phone always play at full quality.")
}

@Composable
private fun SoundGroup() {
    var silence by remember { mutableStateOf(Prefs.skipSilence) }
    var voice by remember { mutableStateOf(Prefs.voiceBoost) }
    var level by remember { mutableStateOf(Prefs.volumeLevelling) }
    var smooth by remember { mutableStateOf(Prefs.smoothTransitions) }
    GroupTitle("SOUND")
    Group {
        SwitchRow("Skip silence (books and podcasts)", silence) { silence = it; Prefs.skipSilence = it }
        HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        SwitchRow("Voice boost (books and podcasts)", voice) { voice = it; Prefs.voiceBoost = it }
        HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        SwitchRow("Even out music volume", level) { level = it; Prefs.volumeLevelling = it }
        HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        SwitchRow("Fade between songs", smooth) { smooth = it; Prefs.smoothTransitions = it }
    }
    GroupFooter("Skip silence trims the pauses, so you get through a book faster without speeding up the voice. Voice boost makes quiet narrators louder, handy in the car. Even out music volume uses the volume information in your music files so quiet and loud albums play at a similar level. Fade between songs gently fades each song out and the next one in, except within an album, where songs run straight on with no gap.")
}

@Composable
private fun SleepGroup() {
    var bedtime by remember { mutableStateOf(Prefs.bedtimeTimer) }
    var mins by remember { mutableIntStateOf(Prefs.bedtimeMinutes) }
    GroupTitle("SLEEP TIMER")
    Group {
        SwitchRow("Start automatically at night", bedtime) { bedtime = it; Prefs.bedtimeTimer = it }
        if (bedtime) {
            HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(16.dp)) {
                Text("Length: $mins minutes", style = MaterialTheme.typography.bodyLarge)
                Slider(
                    value = mins.toFloat(),
                    onValueChange = { mins = (it / 5).roundToInt() * 5; Prefs.bedtimeMinutes = mins },
                    valueRange = 10f..90f,
                )
            }
        }
    }
    GroupFooter("The sleep timer now fades out over the last 30 seconds instead of stopping dead. While it's running, shake the phone to add 10 more minutes (it buzzes to confirm). With automatic start on, pressing play between 10pm and 5am starts the timer for you.")
}
