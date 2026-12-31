package com.mrboora.plate.ui.screens

import com.mrboora.plate.ui.components.RaisedChip
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.ui.components.raised
import com.mrboora.plate.ui.theme.Plate

/**
 * What happens after Add (board AddedFlow). From an amount screen you land back on Today with the
 * new row lit; the + on a row stays put and says "Added to lunch", and tapping its ✓ takes it back.
 */
class AddFlow(
    val add: (FoodItem, Float, Meal) -> Unit,
    /** Back to Today; everything logged since that time is lit. */
    val landed: (since: Long) -> Unit,
    val takeBack: (FoodItem, since: Long) -> Unit,
    /** A food logged with something on it (saag with ghee): the plain one is the one kept in your foods. */
    val addWith: ((plain: FoodItem, logged: FoodItem, amount: Float, meal: Meal) -> Unit)? = null,
)

val LocalAddFlow = androidx.compose.runtime.compositionLocalOf<AddFlow?> { null }

/** Set when Add food sits above the tab bar; told when a food's page wants the whole screen. */
val LocalAddTabs = androidx.compose.runtime.compositionLocalOf<((Boolean) -> Unit)?> { null }

/** A row added with + on this visit: when, so ✓ can take exactly that one back, to which meal, and how much. */
internal class Plussed(val since: Long, val meal: Meal, val amount: Float)

/** The rows added, by food key. Each keeps its meal and amount, also when the meal at the top is changed. */
internal val LocalAddedRows = androidx.compose.runtime.compositionLocalOf<Map<String, Plussed>?> { null }

/** The meal everything on Add food goes to, and why it's this one; the same on the amount screen. */
internal class MealPick(val meal: Meal, val why: String, val onPick: (Meal) -> Unit)
internal val LocalMealPick = androidx.compose.runtime.compositionLocalOf<MealPick?> { null }
/** The same, for the button at the top of Add food. */
internal val LocalTopMeal = androidx.compose.runtime.compositionLocalOf<MealPick?> { null }

/** "lunch", "snacks". */
internal val Meal.low get() = label.lowercase()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealChips(meal: Meal, onPick: (Meal) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Meal.entries.forEach { m -> RaisedChip(m == meal, { onPick(m) }, label = { Text(m.label) }) }
    }
}

internal fun Modifier.dashedTop(color: Color): Modifier = drawBehind {
    drawLine(color, Offset.Zero, Offset(size.width, 0f), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
}

/** "For Lunch · Picked because it's lunchtime · Change". */
@Composable
internal fun MealRow(pick: MealPick, modifier: Modifier = Modifier) {
    val c = Plate.colors
    var open by remember { mutableStateOf(false) }
    // A dashed line over it, as on a receipt: it's about the whole thing, not one more choice (board AddOne).
    Column(modifier.fillMaxWidth().dashedTop(c.line)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text("For ${pick.meal.label}", style = MaterialTheme.typography.titleSmall)
                if (pick.why.isNotBlank()) Text(pick.why, style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            TextButton({ open = !open }) { Text(if (open) "Done" else "Change") }
        }
        if (open) MealChips(pick.meal, { pick.onPick(it); open = false })
    }
}

/** Drawn, not from the icon set: round ends, a little heavier (board MealAll). */
private fun stroke(name: String, width: Float, draw: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) =
    androidx.compose.ui.graphics.vector.ImageVector.Builder(name, 20.dp, 20.dp, 24f, 24f).addPath(
        androidx.compose.ui.graphics.vector.PathData(draw), stroke = androidx.compose.ui.graphics.SolidColor(Color.Black), strokeLineWidth = width,
        strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round, strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
    ).build()
internal val ArrowDown by lazy { stroke("ArrowDown", 2.4f) { moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f) } }
internal val Tick by lazy { stroke("Tick", 2.6f) { moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f) } }

/** The meal and its menu, the same everywhere (board MealAll): a soft pink pill, and a card of the four meals under its right edge. */
@Composable
internal fun MealButton(pick: MealPick, modifier: Modifier = Modifier) {
    val c = Plate.colors
    val density = androidx.compose.ui.platform.LocalDensity.current
    var open by remember { mutableStateOf(false) }
    var button by remember { mutableStateOf(0) }
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, androidx.compose.animation.core.tween(180), label = "arrow")
    // The box is what the menu hangs from; taller than the pill, so it's easy to hit.
    Box(modifier.onSizeChanged { button = it.width }) {
        Box(
            Modifier.clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) { open = true }
                .clearAndSetSemantics { contentDescription = "Meal: ${pick.meal.label}. Change it"; role = Role.Button; onClick { open = true; true } }.heightIn(min = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.background(c.track, RoundedCornerShape(20.dp)).heightIn(min = 40.dp).padding(start = 16.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                com.mrboora.plate.ui.components.CappedText(1.3f) { Text(pick.meal.label, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = c.ink, maxLines = 1) }
                Icon(ArrowDown, null, Modifier.size(20.dp).graphicsLayer { rotationZ = turn }, tint = c.accent)
            }
        }
        // On dark the menu is a step lighter than the cards under it, and the chosen meal a step darker.
        val dark = c.card.luminance() < 0.5f
        val wide = 196.dp * density.fontScale.coerceIn(1f, 1.3f)
        DropdownMenu(
            open, { open = false }, Modifier.width(wide).semantics { paneTitle = "Which meal is it?" }, offset = DpOffset(with(density) { button.toDp() } - wide, 0.dp),
            shape = RoundedCornerShape(20.dp), containerColor = if (dark) c.track else c.card, tonalElevation = 0.dp, shadowElevation = 10.dp,
            border = BorderStroke(1.dp, c.line),
        ) {
            Column(Modifier.padding(horizontal = 5.dp).selectableGroup()) {
                MEALS_IN_ORDER.forEach { m ->
                    val on = m == pick.meal
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(if (!on) Color.Transparent else if (dark) c.ground else c.track)
                            .selectable(on, role = Role.RadioButton) { open = false; if (!on) pick.onPick(m) }
                            .heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(m.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = c.ink, maxLines = 1)
                        if (on) Icon(Tick, null, Modifier.size(20.dp), tint = c.accent)
                    }
                }
            }
        }
    }
}

/** Just back from adding: rows logged since [since], and [ids] (an order's, logged at the time it was ordered), are lit for a few seconds. */
class Landed(val since: Long, val onRemove: (FoodEntry) -> Unit, val onPutBack: (FoodEntry) -> Unit, val onDone: () -> Unit, val ids: Set<Long> = emptySet()) {
    fun lights(e: FoodEntry) = e.createdAt >= since || e.id in ids
}

/** After Remove, in the row's place: "Dal removed. Put it back". */
@Composable
internal fun RemovedLine(name: String, onPutBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$name removed.", style = MaterialTheme.typography.bodyMedium, color = Plate.colors.muted, modifier = Modifier.weight(1f))
        TextButton(onPutBack) { Text("Put it back") }
    }
}

/** Under a row that was just added: "✓ Added to lunch, at 5:02 PM · Change · Remove". [at] null: the time isn't known. */
@Composable
internal fun JustAddedLine(meal: Meal, at: String?, onChange: () -> Unit, onRemove: () -> Unit) {
    val c = Plate.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), tint = c.good)
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Text("Added to ${meal.low}", style = MaterialTheme.typography.bodyMedium)
            if (at != null) Text("at $at", style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        TextButton(onChange) { Text("Change") }
        TextButton(onRemove) { Text("Remove") }
    }
}

/** "Which meal was it?" for a row that was just added. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhichMealSheet(name: String, time: String, meal: Meal, onPick: (Meal) -> Unit, onDismiss: () -> Unit) {
    val c = Plate.colors
    ModalBottomSheet(onDismiss, containerColor = c.card, contentColor = c.ink) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text("Added at $time. Which meal was it?", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
            MealChips(meal, onPick)
            Button(onDismiss, Modifier.fillMaxWidth().padding(top = 14.dp).height(56.dp)) { Text("Done") }
        }
    }
}
