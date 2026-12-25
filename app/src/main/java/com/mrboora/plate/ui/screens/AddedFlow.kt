package com.mrboora.plate.ui.screens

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    /** A pack's food with ghee on it: the plain food to keep, and the row to log. */
    val addWith: (plain: FoodItem, logged: FoodItem, amount: Float, Meal) -> Unit = { _, logged, amount, meal -> add(logged, amount, meal) },
)

val LocalAddFlow = androidx.compose.runtime.compositionLocalOf<AddFlow?> { null }

/** Add food sits above the tab bar. */
val LocalAddTabs = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Rows added with + on this visit, by food key: when, so ✓ can take exactly that one back. */
internal class AddedRows(val meal: Meal, val since: Map<String, Long>)
internal val LocalAddedRows = androidx.compose.runtime.compositionLocalOf<AddedRows?> { null }

/** The meal on the amount pop-up; [onPick] is null when it can't be changed there. */
internal class MealPick(val meal: Meal, val onPick: ((Meal) -> Unit)?)
internal val LocalMealPick = androidx.compose.runtime.compositionLocalOf<MealPick?> { null }

/** "lunch", "snacks". */
internal val Meal.low get() = label.lowercase()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealChips(meal: Meal, onPick: (Meal) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Meal.entries.forEach { m -> FilterChip(m == meal, { onPick(m) }, label = { Text(m.label) }) }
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
