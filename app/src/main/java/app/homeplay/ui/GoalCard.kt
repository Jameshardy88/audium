package app.homeplay.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.homeplay.data.Goal
import app.homeplay.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.format.TextStyle
import java.util.Locale

/** A ring that fills as you listen, today's minutes, the week as dots and your streak. Tap to change the goal. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GoalCard(preview: Goal.Week? = null) {
    var goal by remember { mutableIntStateOf(Prefs.dailyGoal) }
    var picking by remember { mutableStateOf(false) }
    val week by produceState(preview, goal) {
        if (preview != null) return@produceState
        while (true) {
            value = withContext(Dispatchers.IO) { Goal.week(goal = goal) }
            delay(30_000)
        }
    }
    val lime = MaterialTheme.colorScheme.primary
    val w = week
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), shape)
            .clickable { picking = true }
            .padding(18.dp),
    ) {
        if (goal == 0) {
            Text("Daily goal", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text("Off. Tap to set a daily listening goal.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val today = w?.today ?: 0.0
            val done = today >= goal
            Row(verticalAlignment = Alignment.CenterVertically) {
                GoalRing((today / goal).toFloat(), Modifier.size(104.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (done) Icon(Icons.Filled.Check, null, tint = lime, modifier = Modifier.size(30.dp))
                        else {
                            Text("${today.toInt()}", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em))
                            Text("of $goal min", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text("TODAY'S GOAL", style = MaterialTheme.typography.labelMedium, color = lime, letterSpacing = 0.12.em)
                    Text(
                        if (done) "Goal reached" else "${(goal - today).toInt().coerceAtLeast(1)} min to go",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    val streak = w?.streak ?: 0
                    Text(
                        when { streak >= 2 -> "$streak-day streak"; streak == 1 -> "1 day so far"; else -> "$goal minutes a day" },
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                w?.days?.forEachIndexed { i, (day, mins) ->
                    val met = mins >= goal
                    val isToday = i == 6
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(30.dp).clip(CircleShape)
                                .background(if (met) lime else MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (met) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                            else if (mins > 0 || isToday) GoalRing((mins / goal).toFloat(), Modifier.fillMaxSize(), stroke = if (isToday) 3f else 2.5f) {}
                        }
                        Text(
                            day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.UK),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isToday) lime else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (picking) {
        ModalBottomSheet(onDismissRequest = { picking = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            SheetTitle("Daily goal", "How many minutes a day you'd like to listen. Counts everything played in Audium.")
            FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 15, 20, 30, 45, 60, 90, 120, 0).forEach { m ->
                    Chip(if (m == 0) "Off" else "$m min", goal == m) { goal = m; Prefs.dailyGoal = m; picking = false }
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }
}

/** A lime ring that sweeps round to [fraction] when it first appears. */
@Composable
fun GoalRing(fraction: Float, modifier: Modifier = Modifier, stroke: Float = 9f, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val sweep by animateFloatAsState(if (shown) fraction.coerceIn(0f, 1f) else 0f, tween(1100, easing = FastOutSlowInEasing), label = "ring")
    val lime = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val px = stroke.dp.toPx()
            val inset = px / 2
            val sz = Size(size.width - px, size.height - px)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(px))
            if (sweep > 0f) drawArc(lime, -90f, 360f * sweep, false, Offset(inset, inset), sz, style = Stroke(px, cap = StrokeCap.Round))
        }
        content()
    }
}

