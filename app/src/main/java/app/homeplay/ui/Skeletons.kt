package app.homeplay.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The shape of a page while it loads, so the real thing drops into place instead of jumping in. */
enum class Skeleton { SHELVES, ROWS, GRID, CARDS }

@Composable
fun SkeletonPage(kind: Skeleton) {
    val breathe = rememberInfiniteTransition(label = "skeleton")
    val a by breathe.animateFloat(1f, 0.45f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "breathe")
    Column(Modifier.fillMaxWidth().semantics { contentDescription = "Loading" }.graphicsLayer { alpha = a }) {
        when (kind) {
            Skeleton.SHELVES -> {
                Spacer(Modifier.height(20.dp))
                Blank(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(212.dp), 28.dp)
                repeat(2) { BlankShelf() }
            }
            Skeleton.ROWS -> repeat(8) { i -> BlankRow(i) }
            Skeleton.GRID -> {
                val cols = gridColumns()
                repeat(4) { r ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        repeat(cols) { c -> Column(Modifier.weight(1f)) { BlankTile(r + c) } }
                    }
                }
            }
            Skeleton.CARDS -> listOf(150.dp, 280.dp, 200.dp).forEach {
                Blank(Modifier.padding(horizontal = 16.dp, vertical = 7.dp).fillMaxWidth().height(it), 24.dp)
            }
        }
    }
}

@Composable
private fun Blank(modifier: Modifier, corner: Dp) {
    Box(modifier.clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.surfaceContainerHigh))
}

/** Line lengths vary a little, like real titles do. */
private val lengths = listOf(0.72f, 0.55f, 0.8f, 0.62f)

@Composable
private fun BlankTile(i: Int) {
    Blank(Modifier.fillMaxWidth().aspectRatio(1f), 14.dp)
    Blank(Modifier.padding(top = 10.dp).fillMaxWidth(lengths[i % 4]).height(12.dp), 6.dp)
    Blank(Modifier.padding(top = 7.dp).fillMaxWidth(0.4f).height(10.dp), 5.dp)
}

@Composable
private fun BlankShelf() {
    Blank(Modifier.padding(start = 20.dp, top = 32.dp, bottom = 16.dp).size(150.dp, 18.dp), 9.dp)
    Row(Modifier.padding(start = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(gridColumns()) { i -> Column(Modifier.weight(1f)) { BlankTile(i) } }
    }
}

@Composable
private fun BlankRow(i: Int) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Blank(Modifier.size(48.dp), 12.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Blank(Modifier.fillMaxWidth(lengths[i % 4]).height(13.dp), 6.dp)
            Blank(Modifier.padding(top = 8.dp).fillMaxWidth(0.35f).height(10.dp), 5.dp)
        }
        Box(Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh))
    }
}
