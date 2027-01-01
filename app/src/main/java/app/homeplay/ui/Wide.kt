package app.homeplay.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** A phone on its side or a tablet: room for the tabs down the left and covers beside their details. */
@Composable
fun isWide(): Boolean = LocalConfiguration.current.screenWidthDp >= 600

/** Wider than it is tall, so the player puts the cover on one side and the controls on the other. */
@Composable
fun isSideways(): Boolean = LocalConfiguration.current.let { it.screenWidthDp >= 600 && it.screenWidthDp > it.screenHeightDp }

/** The tabs as a strip down the left, for wide screens. The same sliding pill as the bottom bar. */
@Composable
fun SideTabs(tabs: List<TabSpec>, selected: Int, onSelect: (Int) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val haptic = LocalHapticFeedback.current
    // Fits all the tabs on a phone held sideways, and relaxes on a tablet.
    val h = if (LocalConfiguration.current.screenHeightDp < 480) 60.dp else 74.dp
    val y by animateDpAsState(h * selected, spring(dampingRatio = 0.7f, stiffness = 500f), label = "sidePill")
    Box(
        Modifier.width(84.dp).fillMaxHeight().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.height(h * tabs.size)) {
            Box(Modifier.offset(y = y).fillMaxWidth().height(h).padding(horizontal = 8.dp, vertical = 3.dp).clip(RoundedCornerShape(20.dp)).background(primary.copy(alpha = 0.16f)))
            Column {
                tabs.forEachIndexed { i, t ->
                    val col = if (i == selected) primary else MaterialTheme.colorScheme.onSurfaceVariant
                    val source = remember { MutableInteractionSource() }
                    Column(
                        Modifier.fillMaxWidth().height(h).clickable(interactionSource = source, indication = null, role = Role.Tab) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSelect(i)
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(if (i == selected) t.chosenIcon else t.icon, null, tint = col)
                        Text(t.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Medium), color = col, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
}
