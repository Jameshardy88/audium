package app.homeplay.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.homeplay.data.EventLog
import app.homeplay.data.Prefs
import kotlinx.coroutines.delay

/** Battery saving can stop Audium (or Tailscale) in the background, which makes audio cut out. */
object BatteryHelp {
    const val TAILSCALE = "com.tailscale.ipn"

    fun audiumFree(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

    @SuppressLint("BatteryLife")
    fun askForAudium(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
        }.onFailure { openAppInfo(ctx, ctx.packageName) }
    }

    fun tailscaleInstalled(ctx: Context): Boolean =
        runCatching { ctx.packageManager.getPackageInfo(TAILSCALE, 0); true }.getOrDefault(false)

    fun openAppInfo(ctx: Context, pkg: String) {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))) }
    }
}

/** Rechecks every couple of seconds while shown, so the card updates after you come back from Settings. */
@Composable
private fun rememberAudiumFree(): Boolean {
    val ctx = LocalContext.current
    var free by remember { mutableStateOf(BatteryHelp.audiumFree(ctx)) }
    LaunchedEffect(Unit) { while (true) { delay(2_000); free = BatteryHelp.audiumFree(ctx) } }
    return free
}

/** On Home: a one-off card asking to keep Audium (and then Tailscale) awake in the background. */
@Composable
fun BackgroundCard(preview: Boolean = false) {
    val ctx = LocalContext.current
    val free = if (preview) false else rememberAudiumFree()
    var done by remember { mutableStateOf(Prefs.batteryCardDone) }
    if (done && !preview) return
    val tailscale = remember { preview || BatteryHelp.tailscaleInstalled(ctx) }
    if (free && !tailscale) { Prefs.batteryCardDone = true; return }
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), shape)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.BatteryChargingFull, null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (!free) "Keep playing in the background" else "One more: Tailscale", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(if (!free) "Step 1 of 2" else "Step 2 of 2", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (!free) "Battery saving can put Audium to sleep when the screen is off, which makes audio cut out. Tap Allow, then choose Allow on the next screen."
            else "Tailscale needs to stay awake too, or the connection to your NAS drops. Tap Open Tailscale, then Battery, then choose Unrestricted. Come back and tap Done.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!free) {
                PillButton("Allow", { BatteryHelp.askForAudium(ctx) }, primary = true)
                PillButton("Not now", { done = true; Prefs.batteryCardDone = true })
            } else {
                PillButton("Open Tailscale", { BatteryHelp.openAppInfo(ctx, BatteryHelp.TAILSCALE) }, primary = true)
                PillButton("Done", { done = true; Prefs.batteryCardDone = true })
            }
        }
    }
}

/** Settings rows: whether battery saving is on for Audium, and a shortcut to Tailscale's settings. */
@Composable
fun BackgroundRows(row: @Composable (label: String, value: String, onClick: () -> Unit) -> Unit) {
    val ctx = LocalContext.current
    val free = rememberAudiumFree()
    row("Battery saving for Audium", if (free) "Off" else "On, tap to fix") { if (!free) BatteryHelp.askForAudium(ctx) else BatteryHelp.openAppInfo(ctx, ctx.packageName) }
    if (remember { BatteryHelp.tailscaleInstalled(ctx) }) {
        row("Battery saving for Tailscale", "Open") { BatteryHelp.openAppInfo(ctx, BatteryHelp.TAILSCALE) }
    }
}

/** Shows the playback diary, with buttons to copy or share it. */
@Composable
fun ReportProblemScreen() {
    val ctx = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val lines = remember(refresh) { EventLog.lines().takeLast(150).reversed() }
    ScreenScaffold(title = "Report a Problem") {
        item {
            Text(
                "Audium keeps a short diary of what playback does: when audio stalls, the connection drops, it reconnects or something crashes. It stays on your phone. Server addresses and passwords are removed.\n\nIf something goes wrong, tap Share and send it over, along with roughly what time it happened.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Share", {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, EventLog.report(ctx))
                    ctx.startActivity(Intent.createChooser(send, "Share Audium report"))
                }, icon = Icons.Filled.Share, primary = true)
                PillButton("Copy", {
                    val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("Audium report", EventLog.report(ctx)))
                    android.widget.Toast.makeText(ctx, "Copied. Paste it into your message.", android.widget.Toast.LENGTH_SHORT).show()
                }, icon = Icons.Filled.ContentCopy)
                PillButton("Clear", { EventLog.clear(); refresh++ })
            }
            Text("RECENT, NEWEST FIRST", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, letterSpacing = 0.12.em, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 6.dp))
            if (lines.isEmpty()) {
                Text("Nothing yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))
            } else {
                SelectionContainer {
                    Column(
                        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer).horizontalScroll(rememberScrollState()).padding(12.dp),
                    ) {
                        lines.forEach { l ->
                            val bad = l.contains("CRASH") || l.contains("stopped") || l.contains("Gave up")
                            Text(
                                l, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, lineHeight = 16.sp, softWrap = false,
                                color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}
