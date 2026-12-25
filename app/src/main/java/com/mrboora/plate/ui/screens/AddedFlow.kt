package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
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

/** Rows added with + on this visit, by food key: when, so ✓ can take exactly that one back. */
internal class AddedRows(val meal: Meal, val since: Map<String, Long>)
internal val LocalAddedRows = androidx.compose.runtime.compositionLocalOf<AddedRows?> { null }

/** The meal on the amount screen: worked out from the time, or picked. */
internal class MealPick(val meal: Meal, val picked: Boolean, val onPick: (Meal) -> Unit)
internal val LocalMealPick = androidx.compose.runtime.compositionLocalOf<MealPick?> { null }

/** "lunch", "snacks". */
internal val Meal.low get() = label.lowercase()

/** Why this meal, said out loud. */
fun whyMeal(picked: Boolean, hour: Int = java.time.LocalTime.now().hour): String = when {
    picked -> "You picked this"
    hour in 4..10 -> "Picked because it's morning"
    hour in 11..15 -> "Picked because it's lunchtime"
    hour == 16 -> "Picked because it's between lunch and dinner"
    hour in 17..21 -> "Picked because it's evening"
    else -> "Picked because it's late. Missed dinner? Change it"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealChips(meal: Meal, onPick: (Meal) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Meal.entries.forEach { m -> FilterChip(m == meal, { onPick(m) }, label = { Text(m.label) }) }
    }
}

/** "For Lunch · Picked because it's lunchtime · Change". */
@Composable
internal fun MealRow(pick: MealPick, modifier: Modifier = Modifier) {
    val c = Plate.colors
    var open by remember { mutableStateOf(false) }
    // A dashed line over it, as on a receipt: it's about the whole thing, not one more choice (board AddOne).
    Column(modifier.fillMaxWidth().drawBehind {
        drawLine(c.line, Offset.Zero, Offset(size.width, 0f), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text("For ${pick.meal.label}", style = MaterialTheme.typography.titleSmall)
                Text(
                    // Opened before the hour changed over, or for a set meal: the time isn't the reason.
                    if (!pick.picked && pick.meal != Meal.forNow()) "Not right? Change it" else whyMeal(pick.picked),
                    style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            TextButton({ open = !open }) { Text(if (open) "Done" else "Change") }
        }
        if (open) MealChips(pick.meal, { pick.onPick(it); open = false })
    }
}

/** Just back from adding: rows logged since [since] are lit for a few seconds. */
class Landed(val since: Long, val onRemove: (FoodEntry) -> Unit, val onPutBack: (FoodEntry) -> Unit, val onDone: () -> Unit)

/** After Remove, in the row's place: "Dal removed. Put it back". */
@Composable
internal fun RemovedLine(name: String, onPutBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$name removed.", style = MaterialTheme.typography.bodyMedium, color = Plate.colors.muted, modifier = Modifier.weight(1f))
        TextButton(onPutBack) { Text("Put it back") }
    }
}

/** Under a row that was just added: "✓ Added to lunch · Change · Remove". */
@Composable
internal fun JustAddedLine(meal: Meal, onChange: () -> Unit, onRemove: () -> Unit) {
    val c = Plate.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), tint = c.good)
        Text("Added to ${meal.low}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
        TextButton(onChange) { Text("Change") }
        TextButton(onRemove) { Text("Remove") }
    }
}

/** "Which meal was it?" for a row that was just added. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhichMealSheet(name: String, time: String, meal: Meal, onPick: (Meal) -> Unit, onDismiss: () -> Unit) {
    val c = Plate.colors
    ModalBottomSheet(onDismiss, containerColor = c.card) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text("Added at $time. Which meal was it?", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
            MealChips(meal, onPick)
            Button(onDismiss, Modifier.fillMaxWidth().padding(top = 14.dp).height(56.dp)) { Text("Done") }
        }
    }
}
