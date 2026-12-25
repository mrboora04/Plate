package com.mrboora.plate.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.ui.components.TabBar
import com.mrboora.plate.ui.components.raised
import com.mrboora.plate.ui.components.reduceMotion
import com.mrboora.plate.ui.theme.Plate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val BUTTON = 92.dp
/** Let go past this and the row is removed; past [PEEK] the button stays out. */
private val FAR = 170.dp
private val PEEK = 50.dp

/** A meal row that slides left (board PageMotion): a little shows Remove, a long slide removes it. */
@Composable
internal fun SlideToRemove(name: String, open: Boolean, onOpen: (Boolean) -> Unit, onRemove: () -> Unit, content: @Composable () -> Unit) {
    val c = Plate.colors
    val density = LocalDensity.current
    val still = reduceMotion()
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(0) }
    val button = with(density) { BUTTON.toPx() }
    suspend fun to(target: Float) { if (still) x.snapTo(target) else x.animateTo(target, tween(250, easing = TabBar.EASE)) }
    // Only one row shows its button: another one opening closes this one.
    LaunchedEffect(open) { to(if (open) -button else 0f) }
    Box(
        Modifier.fillMaxWidth().onSizeChanged { width = it.width }.clip(RoundedCornerShape(16.dp))
            .semantics { customActions = listOf(CustomAccessibilityAction("Remove $name") { onRemove(); true }) }
            .draggable(
                rememberDraggableState { by -> scope.launch { x.snapTo((x.value + by).coerceIn(-width.toFloat(), 0f)) } }, Orientation.Horizontal,
                onDragStopped = {
                    when {
                        x.value < with(density) { -FAR.toPx() } -> { to(-width.toFloat()); onRemove() }
                        x.value < with(density) { -PEEK.toPx() } -> { onOpen(true); to(-button) }
                        else -> { onOpen(false); to(0f) }
                    }
                },
            ),
    ) {
        if (x.value < 0f) Box(Modifier.matchParentSize().background(c.over), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.width(BUTTON).fillMaxHeight().clickable(role = Role.Button, onClick = onRemove).semantics { contentDescription = "Remove $name" }, contentAlignment = Alignment.Center) {
                Text("Remove", style = MaterialTheme.typography.labelLarge, color = c.card)
            }
        }
        Box(Modifier.offset { IntOffset(x.value.roundToInt(), 0) }.background(c.card)) { content() }
    }
}

/** What stays of a row just removed: faded, in its place, with a way back for a few seconds. */
@Composable
internal fun RemovedRow(entry: FoodEntry, onKeep: () -> Unit, onChange: () -> Unit, onGone: () -> Unit) {
    val c = Plate.colors
    val still = reduceMotion()
    val access = LocalAccessibilityManager.current
    val seen = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(entry.id) {
        launch { seen.animateTo(1f, tween(250)) }
        delay(access?.calculateRecommendedTimeoutMillis(REMOVED_MS, containsText = true, containsControls = true) ?: REMOVED_MS)
        if (!still) seen.animateTo(0f, tween(600))
        onGone()
    }
    val name: @Composable (Modifier) -> Unit = { m ->
        Column(m.padding(start = 4.dp).alpha(0.6f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(entry.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Removed", style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
    }
    val ways: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Way("Keep it", "Keep ${entry.name}", onKeep)
            Way("Change it", "Change ${entry.name}", onChange)
        }
    }
    val here = Modifier.fillMaxWidth().heightIn(min = 58.dp).graphicsLayer { alpha = seen.value }
    // Large text: the buttons go under the name.
    if (LocalDensity.current.fontScale > 1.3f) Column(here, verticalArrangement = Arrangement.spacedBy(6.dp)) { name(Modifier); ways() }
    else Row(here, verticalAlignment = Alignment.CenterVertically) { name(Modifier.weight(1f)); ways() }
}

internal const val REMOVED_MS = 5_000L

@Composable
private fun Way(text: String, says: String, onClick: () -> Unit) {
    val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        Modifier.heightIn(min = 47.dp).raised(false, RoundedCornerShape(14.dp), touch)
            .clickable(touch, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick).semantics { contentDescription = says }.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
}
