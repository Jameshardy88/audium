package app.homeplay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Explore
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.material3.LocalContentColor
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Info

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
import androidx.compose.foundation.layout.heightIn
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


// ---------------------------------------------------------------- the main list

private data class Section(val id: String, val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val summary: () -> String)

private val sections = listOf(
    Section("servers", "Servers", Icons.Filled.Dns) {
        listOf(
            "Audiobookshelf" to Prefs.absConfigured,
            "Navidrome" to Prefs.ndConfigured,
        ).joinToString(" · ") { (n, ok) -> if (ok) "$n ✓" else "$n not set" }
    },
    Section("people", "People", Icons.Filled.People) {
        app.homeplay.data.People.all().let { all -> if (all.size == 1) "Share this phone with the family" else all.joinToString(", ") { it.name } }
    },
    Section("appearance", "Appearance", Icons.Filled.Palette) { Appearance.labels[Appearance.mode.coerceIn(0, 2)] },
    Section("playback", "Playback", Icons.Filled.PlayCircle) { "Rewind, shuffle, lyrics" },
    Section("discover", "Discover", Icons.Filled.Explore) {
        when {
            !Prefs.lidarrConfigured -> "Needs Lidarr, in Servers"
            !Prefs.discoverReady -> "Choose folders to finish"
            else -> "${Prefs.discoverTarget} trial songs at a time"
        }
    },
    Section("sound", "Sound", Icons.Filled.GraphicEq) { (if (AudioFx.enabled) "Equaliser on" else "Equaliser") + ", voice boost, volume" },
    Section("sleep", "Sleep timer", Icons.Filled.Bedtime) { if (Prefs.bedtimeTimer) "Starts at night (${Prefs.bedtimeMinutes} min)" else "Fade out, shake for more" },
    Section("car", "Car and headphones", Icons.Filled.DirectionsCar) { if (Prefs.autoResume) "Carries on when reconnected" else "Android Auto, reconnecting" },
    Section("offline", "Downloads and offline", Icons.Filled.DownloadForOffline) { "Overnight downloads, no-signal, data use" },
    Section("cast", "Casting", Icons.Filled.Cast) { if (Prefs.castAbsUrl.isNotEmpty() || Prefs.castNdUrl.isNotEmpty()) "Home addresses set" else "Not set up" },
    Section("backup", "Backup and updates", Icons.Filled.SettingsBackupRestore) { "Version ${app.homeplay.BuildConfig.VERSION_NAME}" },
    Section("about", "About", Icons.Filled.Info) { "Report a problem, syncing, play history" },
)

@Composable
fun SettingsScreen() {
    val nav = LocalNav.current
    val sections = if (app.homeplay.data.People.kidsMode) sections.filter { it.id in KID_SETTINGS } else sections
    ScreenScaffold(title = "Settings") {
        item {
            Spacer(Modifier.height(8.dp))
            Group {
                sections.forEachIndexed { i, sec ->
                    Row(
                        Modifier.fillMaxWidth().easeIn().clickable { nav.push(Screen.SettingsPage(sec.id)) }.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.size(40.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(sec.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp)) }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(sec.title, style = MaterialTheme.typography.titleSmall)
                            Text(sec.summary(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (i < sections.lastIndex) HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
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

/** One settings page. */
@Composable
fun SettingsPageScreen(id: String) {
    val sec = sections.firstOrNull { it.id == id } ?: sections.first()
    ScreenScaffold(title = sec.title) {
        item {
            when (sec.id) {
                "servers" -> ServersPage()
                "people" -> PeoplePage()
                "appearance" -> AppearancePage()
                "playback" -> PlaybackPage()
                "discover" -> DiscoverSettingsPage()
                "sound" -> SoundPage()
                "sleep" -> SleepPage()
                "car" -> CarPage()
                "offline" -> OfflinePage()
                "cast" -> CastPage()
                "backup" -> { UpdatesGroup(); BackupGroup() }
                "about" -> AboutPage()
            }
            Spacer(Modifier.height(100.dp))
        }
    }
}

// ---------------------------------------------------------------- pages

@Composable
private fun ServersPage() {
    val scope = rememberCoroutineScope()
    Column {
        GroupFooter("Use each server's Tailscale address so they work anywhere, for example http://my-nas:13378")
        var url by remember { mutableStateOf(Prefs.absUrl) }
        var user by remember { mutableStateOf(Prefs.absUser) }
        var pass by remember { mutableStateOf(Prefs.absPass) }
        var status by remember { mutableStateOf("") }
        LaunchedEffect(Unit) {
            if (Prefs.absConfigured && status.isEmpty()) { status = "Checking…"; status = try { Abs.test(); "Connected ✓" } catch (e: Exception) { "Couldn't connect: ${e.message}" } }
        }
        ServerGroup(
            title = "AUDIOBOOKSHELF · BOOKS AND PODCASTS",
            name = "Audiobookshelf", what = "Books and podcasts", icon = Icons.AutoMirrored.Filled.MenuBook,
            url = url, onUrl = { url = it }, urlHint = "http://my-nas:13378",
            user = user, onUser = { user = it },
            pass = pass, onPass = { pass = it },
            status = status,
            onSave = {
                Prefs.absUrl = url; Prefs.absUser = user; Prefs.absPass = pass; Prefs.absToken = ""
                url = Prefs.absUrl
                status = "Checking…"
                scope.launch { status = try { Abs.test(); "Connected ✓" } catch (e: Exception) { "Couldn't connect: ${e.message}" } }
            },
        )
        var nUrl by remember { mutableStateOf(Prefs.ndUrl) }
        var nUser by remember { mutableStateOf(Prefs.ndUser) }
        var nPass by remember { mutableStateOf(Prefs.ndPass) }
        var nStatus by remember { mutableStateOf("") }
        LaunchedEffect(Unit) {
            if (Prefs.ndConfigured && nStatus.isEmpty()) { nStatus = "Checking…"; nStatus = try { Navidrome.test(); "Connected ✓" } catch (e: Exception) { "Couldn't connect: ${e.message}" } }
        }
        ServerGroup(
            title = "NAVIDROME · MUSIC",
            name = "Navidrome", what = "Music", icon = Icons.Filled.MusicNote,
            url = nUrl, onUrl = { nUrl = it }, urlHint = "http://my-nas:4533",
            user = nUser, onUser = { nUser = it },
            pass = nPass, onPass = { nPass = it },
            status = nStatus,
            onSave = {
                Prefs.ndUrl = nUrl; Prefs.ndUser = nUser; Prefs.ndPass = nPass
                nUrl = Prefs.ndUrl
                nStatus = "Checking…"
                scope.launch { nStatus = try { Navidrome.test(); "Connected ✓" } catch (e: Exception) { "Couldn't connect: ${e.message}" } }
            },
        )
        var lUrl by remember { mutableStateOf(Prefs.lidarrUrl) }
        var lKey by remember { mutableStateOf(Prefs.lidarrKey) }
        var lStatus by remember { mutableStateOf("") }
        LaunchedEffect(Unit) {
            if (Prefs.lidarrConfigured && lStatus.isEmpty()) { lStatus = "Checking…"; lStatus = try { app.homeplay.data.Lidarr.test(); "Connected ✓" } catch (e: Exception) { "Couldn't connect: ${e.message}" } }
        }
        ServerGroup(
            title = "LIDARR · DISCOVER (OPTIONAL)",
            name = "Lidarr", what = "Fetches trial songs for Discover", icon = Icons.Filled.Explore,
            url = lUrl, onUrl = { lUrl = it }, urlHint = "http://my-nas:8686",
            user = "", onUser = {}, showUser = false,
            pass = lKey, onPass = { lKey = it }, passLabel = "API key",
            status = lStatus,
            onSave = {
                Prefs.lidarrUrl = lUrl; Prefs.lidarrKey = lKey
                lUrl = Prefs.lidarrUrl
                lStatus = "Checking…"
                scope.launch { lStatus = try { app.homeplay.data.Lidarr.test(); "Connected ✓" } catch (e: Exception) { "Couldn't connect: ${e.message}" } }
            },
        )
        GroupFooter("The API key is on Lidarr's website, under Settings, then General.")
    }
}

@Composable
private fun PlaybackPage() {
    var rewind by remember { mutableStateOf(Prefs.smartRewind) }
    var smart by remember { mutableStateOf(Prefs.smartShuffle) }
    var lyrics by remember { mutableStateOf(Prefs.onlineLyrics) }
    Column {
        GroupTitle("BACKGROUND PLAYBACK")
        Group {
            var first = true
            BackgroundRows { label, value, onClick ->
                if (!first) Divider()
                first = false
                NavRow(label, value, onClick = onClick)
            }
        }
        GroupFooter("If audio cuts out when the screen is off, switch battery saving off for both Audium and Tailscale.")
        GroupTitle("BOOKS AND PODCASTS")
        Group {
            SwitchRow("Rewind a little after a pause", rewind, info = "Goes back 5 seconds if paused over a minute, 15 seconds over 10 minutes, or 30 seconds over an hour, so you don't lose the thread.") { rewind = it; Prefs.smartRewind = it }
        }
        GroupFooter("Each book remembers its own speed. New books by the same narrator start at that speed too.")
        GroupTitle("MUSIC")
        Group {
            SwitchRow("Smart shuffle", smart, info = "Avoids playing the same artist twice in a row and spreads artists through the queue.") { smart = it; Prefs.smartShuffle = it }
            Divider()
            SwitchRow("Find lyrics online", lyrics, info = "Lyrics come from your music files first. If a song has none, Audium looks it up on lrclib.net, a free lyrics library.") { lyrics = it; Prefs.onlineLyrics = it }
        }
    }
}

@Composable
private fun SoundPage() {
    val nav = LocalNav.current
    var silence by remember { mutableStateOf(Prefs.skipSilence) }
    var voice by remember { mutableStateOf(Prefs.voiceBoost) }
    var level by remember { mutableStateOf(Prefs.volumeLevelling) }
    var smooth by remember { mutableStateOf(Prefs.smoothTransitions) }
    Column {
        Spacer(Modifier.height(8.dp))
        Group {
            NavRow("Equaliser", if (AudioFx.enabled) "On" else "Off") { nav.push(Screen.Equalizer) }
        }
        GroupTitle("BOOKS AND PODCASTS")
        Group {
            SwitchRow("Skip silence", silence, info = "Trims the pauses, so you get through a book faster without speeding up the voice.") { silence = it; Prefs.skipSilence = it }
            Divider()
            SwitchRow("Voice boost", voice, info = "Makes quiet narrators louder and clearer. Handy in the car.") { voice = it; Prefs.voiceBoost = it }
        }
        GroupTitle("MUSIC")
        Group {
            SwitchRow("Even out volume", level, info = "Uses the volume information in your music files, so quiet and loud albums play at a similar level.") { level = it; Prefs.volumeLevelling = it }
            Divider()
            SwitchRow("Fade between songs", smooth, info = "Gently fades each song out and the next one in. Songs within an album still run straight on with no gap.") { smooth = it; Prefs.smoothTransitions = it }
        }
    }
}

@Composable
private fun SleepPage() {
    var bedtime by remember { mutableStateOf(Prefs.bedtimeTimer) }
    var mins by remember { mutableIntStateOf(Prefs.bedtimeMinutes) }
    Column {
        Spacer(Modifier.height(8.dp))
        Group {
            SwitchRow("Start automatically at night", bedtime, info = "Pressing play between 10pm and 5am starts the sleep timer for you.") { bedtime = it; Prefs.bedtimeTimer = it }
            if (bedtime) {
                Divider()
                SliderRow("Length", "$mins minutes", mins.toFloat(), 10f..90f) { mins = (it / 5).roundToInt() * 5; Prefs.bedtimeMinutes = mins }
            }
        }
        GroupFooter("The timer fades out over the last 30 seconds. While it's running, shake the phone to add 10 minutes.")
    }
}

@Composable
private fun CarPage() {
    var resume by remember { mutableStateOf(Prefs.autoResume) }
    Column {
        Spacer(Modifier.height(8.dp))
        Group {
            SwitchRow("Carry on when the car reconnects", resume, info = "Playback always pauses the moment the car, Bluetooth or headphones disconnect, and never carries on through the phone speaker. With this on, it picks up again when they reconnect (within 12 hours).") { resume = it; Prefs.autoResume = it }
        }
        GroupTitle("ANDROID AUTO")
        Group {
            InfoText(
                "Audium shows in Android Auto with Continue Listening, playlists, new music, loved songs and radio.",
                more = "Because Audium isn't from the Play Store, Android Auto hides it until you allow it once:\n1. Open Android Auto's settings.\n2. Tap Version repeatedly until developer settings unlock.\n3. In the menu at the top, choose Developer settings.\n4. Turn on Unknown sources.",
            )
        }
    }
}

@Composable
private fun AppearancePage() {
    GroupTitle("THEME")
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Appearance.labels.forEachIndexed { i, label -> ThemeTile(i, label, Appearance.mode == i, Modifier.weight(1f)) { Appearance.set(i) } }
    }
    GroupFooter("Follow phone switches between light and dark with your phone's own setting. The player always uses the colours of what's playing.")
    var home by remember { mutableStateOf(Prefs.startOnHome) }
    GroupTitle("WHEN AUDIUM OPENS")
    Group {
        SwitchRow("Open on Home", home, info = "Off: Audium opens on whichever tab you used last.") { home = it; Prefs.startOnHome = it }
    }
}

/** A small picture of the app in that theme, with a lime ring when chosen. */
@Composable
private fun ThemeTile(mode: Int, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ring by androidx.compose.animation.animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, label = "ring")
    Column(modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(18.dp))
                .border(if (selected) 2.5.dp else 1.dp, ring, RoundedCornerShape(18.dp)),
        ) {
            @Composable fun Mock(bg: Color, card: Color, text: Color, m: Modifier) {
                Column(m.background(bg).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth(0.6f).height(8.dp).clip(CircleShape).background(text))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(card))
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(card))
                    }
                    Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(CircleShape).background(text.copy(alpha = 0.5f)))
                    Box(Modifier.fillMaxWidth(0.5f).height(5.dp).clip(CircleShape).background(text.copy(alpha = 0.3f)))
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(Lime))
                }
            }
            when (mode) {
                1 -> Mock(Ink, Color(0xFF292A30), Paper, Modifier.fillMaxSize())
                2 -> Mock(Paper, Color(0xFFE5E5EA), Ink, Modifier.fillMaxSize())
                else -> Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) { Mock(Paper, Color(0xFFE5E5EA), Ink, Modifier.requiredWidth(120.dp).fillMaxHeight()) }
                    Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) { Mock(Ink, Color(0xFF292A30), Paper, Modifier.requiredWidth(120.dp).fillMaxHeight().offset(x = (-60).dp)) }
                }
            }
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(vertical = 8.dp))
    }
}

@Composable
private fun OfflinePage() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var overnight by remember { mutableStateOf(Prefs.overnightDownloads) }
    var delEp by remember { mutableStateOf(Prefs.autoDeleteEpisodes) }
    var delBook by remember { mutableStateOf(Prefs.autoDeleteBooks) }
    var ahead by remember { mutableIntStateOf(Prefs.prefetchCount) }
    var mobile by remember { mutableStateOf(Prefs.pinOnMobile) }
    var quality by remember { mutableIntStateOf(Prefs.mobileBitrate) }
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var last by remember { mutableStateOf(Prefs.lastSnapshot) }
    val nav = LocalNav.current
    val used by androidx.compose.runtime.produceState("") {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            android.text.format.Formatter.formatShortFileSize(ctx, scanStorage(ctx).total)
        }
    }
    Column {
        GroupTitle("DOWNLOADS")
        Group {
            NavRow("Manage downloads", used) { nav.push(Screen.Downloads) }
            Divider()
            SwitchRow("Download overnight", overnight, info = "When the phone is charging on Wi-Fi, Audium saves the books you're listening to, the next in a series once you're three-quarters through, and your 5 newest unplayed episodes.") {
                overnight = it; Prefs.overnightDownloads = it
                app.homeplay.data.OvernightDownloads.schedule(ctx)
            }
            Divider()
            SwitchRow("Remove played episodes", delEp, info = "Removed from the phone once played, even if you finished them in another Audiobookshelf app. They stay on your NAS.") { delEp = it; Prefs.autoDeleteEpisodes = it }
            Divider()
            SwitchRow("Remove finished books", delBook, info = "Removed from the phone once finished. They stay on your NAS.") { delBook = it; Prefs.autoDeleteBooks = it }
        }
        GroupTitle("NO SIGNAL")
        Group {
            SliderRow("Songs to save ahead", "$ahead", ahead.toFloat(), 1f..20f, steps = 18, info = "While you have signal, the next songs in your queue are saved to the phone so music keeps playing through dead zones.") {
                ahead = it.roundToInt(); Prefs.prefetchCount = ahead
            }
            Divider()
            NavRow(
                if (running) "Saving library…" else "Save library for offline",
                when {
                    running && status.isNotEmpty() -> status
                    last > 0 -> java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.UK).format(java.util.Date(last))
                    else -> "Never"
                },
                info = "Copies your library lists (not the music, so it's small) so you can browse and search with no signal. It also happens overnight.",
                busy = running,
            ) {
                if (running) return@NavRow
                running = true
                scope.launch {
                    app.homeplay.data.LibrarySnapshot.run(ctx) { status = it }
                    running = false
                    last = Prefs.lastSnapshot
                }
            }
        }
        GroupTitle("MOBILE DATA")
        Group {
            var menu by remember { mutableStateOf(false) }
            Box {
                NavRow("Music quality", app.homeplay.playback.MobileQuality.OPTIONS.firstOrNull { it.first == quality }?.second.orEmpty(), info = "Streams music at this quality on mobile data to save your allowance. Songs saved on the phone always play at full quality.") { menu = true }
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    app.homeplay.playback.MobileQuality.OPTIONS.forEach { (kbps, label) ->
                        androidx.compose.material3.DropdownMenuItem(text = { Text(label) }, onClick = { quality = kbps; Prefs.mobileBitrate = kbps; menu = false })
                    }
                }
            }
            Divider()
            SwitchRow("Download kept music on mobile data", mobile, info = "Playlists and albums you keep on the phone normally download on Wi-Fi only.") { mobile = it; Prefs.pinOnMobile = it }
        }
    }
}

@Composable
private fun CastPage() {
    var abs by remember { mutableStateOf(Prefs.castAbsUrl) }
    var nd by remember { mutableStateOf(Prefs.castNdUrl) }
    Column {
        GroupFooter("Tap the Cast button at the top of the player to play on a Chromecast, Google speaker or TV. Works at home only.")
        GroupTitle("HOME ADDRESSES")
        Group {
            GroupField("Audiobookshelf", abs, { abs = it; Prefs.castAbsUrl = it }, placeholder = "http://192.168.1.20:13378", keyboard = KeyboardType.Uri)
            Divider()
            GroupField("Navidrome", nd, { nd = it; Prefs.castNdUrl = it }, placeholder = "http://192.168.1.20:4533", keyboard = KeyboardType.Uri)
        }
        Group2Info("Speakers aren't on Tailscale, so they need your NAS's home Wi-Fi address: the same as your server addresses, but with the NAS's home IP in place of its name. Your router's app or the NAS's network settings show the IP.")
    }
}

@Composable
private fun AboutPage() {
    val nav = LocalNav.current
    Column {
        GroupTitle("HELP")
        Group {
            NavRow("Report a problem", "") { nav.push(Screen.ReportProblem) }
        }
        GroupTitle("SYNCING")
        Group {
            InfoText("Your place in every book and podcast is saved to Audiobookshelf as you listen, so you can carry on in any app.")
        }
        GroupTitle("PLAY HISTORY")
        Group {
            InfoText(
                "Songs you play are reported to Navidrome, for Recently Played and Most Played.",
                more = "To also send them to Last.fm or ListenBrainz, link your account once on Navidrome's website, under your profile's Personal settings.",
            )
        }
    }
}

// ---------------------------------------------------------------- building blocks

@Composable
internal fun Divider() = HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

/** A small ⓘ that shows a longer explanation when tapped. */
@Composable
private fun InfoButton(open: Boolean, onToggle: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onToggle, modifier = Modifier.size(36.dp)) {
        Icon(
            Icons.Outlined.Info, if (open) "Hide details" else "What's this?",
            tint = if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun Details(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    )
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, info: String? = null, onChange: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
                if (info != null) InfoButton(open) { open = !open }
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = checked, onCheckedChange = onChange)
        }
        androidx.compose.animation.AnimatedVisibility(open && info != null, enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()) { Details(info.orEmpty()) }
    }
}

@Composable
internal fun NavRow(label: String, value: String, info: String? = null, busy: Boolean = false, onClick: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
                if (info != null) InfoButton(open) { open = !open }
            }
            Spacer(Modifier.width(8.dp))
            if (busy) PlayingBars(MaterialTheme.colorScheme.primary, Modifier.size(18.dp), true)
            else Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.animation.AnimatedVisibility(open && info != null, enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()) { Details(info.orEmpty()) }
    }
}

@Composable
private fun SliderRow(label: String, value: String, current: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, info: String? = null, onChange: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (info != null) InfoButton(open) { open = !open }
            Spacer(Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open && info != null) Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
        Slider(
            value = current, onValueChange = onChange, valueRange = range, steps = steps,
            colors = androidx.compose.material3.SliderDefaults.colors(activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        )
    }
}

/** Plain explanation inside a group, with an optional "More" that expands. */
@Composable
private fun InfoText(text: String, more: String? = null) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(16.dp)) {
        Text(text, style = MaterialTheme.typography.bodyMedium)
        if (more != null) {
            if (open) Text(more, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            Text(
                if (open) "Less" else "How to set it up",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp).clickable { open = !open },
            )
        }
    }
}

/** A collapsed "Where do I find this?" note under a group. */
@Composable
private fun Group2Info(text: String) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(start = 36.dp, end = 28.dp, top = 8.dp)) {
        Text(
            if (open) "Hide" else "Where do I find this?",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { open = !open },
        )
        if (open) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
internal fun GroupTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(0.12f, androidx.compose.ui.unit.TextUnitType.Em), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 36.dp, end = 20.dp, top = 30.dp, bottom = 8.dp),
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
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) { Column(Modifier.padding(vertical = 4.dp)) { content() } }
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
    name: String, what: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    url: String, onUrl: (String) -> Unit, urlHint: String,
    user: String, onUser: (String) -> Unit,
    pass: String, onPass: (String) -> Unit,
    status: String,
    onSave: () -> Unit,
    passLabel: String = "Password",
    showUser: Boolean = true,
) {
    val lime = MaterialTheme.colorScheme.primary
    GroupTitle(title)
    // Header card: which server, and whether it's reachable right now.
    Row(
        Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(lime.copy(alpha = if (status.startsWith("Connected")) 0.14f else 0f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(900f, 0f), radius = 600f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = lime, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text(what, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val (label, on) = when {
            url.isBlank() -> "Not set up" to false
            status.startsWith("Connected") -> "Connected" to true
            status.startsWith("Checking") -> "Checking" to false
            status.isNotEmpty() -> "Not connected" to false
            else -> "Saved" to false
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = if (on) lime.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = if (on) lime else if (label == "Not connected") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (label == "Checking") PlayingBars(MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(12.dp), true)
                else Box(Modifier.size(8.dp).clip(CircleShape).background(LocalContentColor.current))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
            }
        }
    }
    Group {
        GroupField("Server address", url, onUrl, urlHint, keyboard = KeyboardType.Uri)
        HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        if (showUser) {
            GroupField("Username", user, onUser)
            HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
        GroupField(passLabel, pass, onPass, password = true, keyboard = KeyboardType.Password)
    }
    Spacer(Modifier.height(10.dp))
    PillButton("Save and Test", onClick = onSave, primary = true, icon = Icons.Filled.Sync, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
    if (status.startsWith("Couldn't")) {
        val raw = status.removePrefix("Couldn't connect: ")
        val nice = friendlyError(raw)
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)).padding(14.dp),
        ) {
            Icon(Icons.Filled.CloudOff, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(nice, style = MaterialTheme.typography.bodyMedium)
                if (nice != raw) Text(raw, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
    } else if (status.startsWith("Connected")) {
        GroupFooter("Connected. Everything's working.")
    }
}

