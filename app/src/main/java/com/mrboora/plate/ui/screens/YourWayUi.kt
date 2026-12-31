package com.mrboora.plate.ui.screens

import com.mrboora.plate.ui.components.RaisedChip
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Portions
import com.mrboora.plate.data.YourWay
import com.mrboora.plate.ui.components.Eyebrow
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * A dish being changed: what it is ([dish], from assets/dish_parts.txt, or null for a food with no
 * parts list), what it started from ([base]: a restaurant's own numbers for one serving, or null
 * for Plate's usual estimate), and what's picked so far.
 */
data class YourWayDraft(
    val dish: YourWay.Dish?,
    val baseName: String,
    val unit: String,
    val base: YourWay.Nut?,
    val choice: YourWay.Choice,
    /** The food "Change it" was opened on. */
    val from: FoodItem? = null,
) {
    val was: YourWay.Nut get() = base ?: dish?.usual ?: YourWay.Nut.ZERO
    val total: YourWay.Nut get() = YourWay.total(dish, choice, base)
    val changes: List<String> get() = dish?.let { YourWay.changes(it, choice) } ?: choice.added.map { "+ ${it.first}" }

    companion object {
        /** "Change it" on a food in the list: its own numbers for one usual serving are the start. */
        fun of(food: FoodItem, dishes: List<YourWay.Dish>): YourWayDraft {
            val dish = YourWay.dishOf(food, dishes)
            val (label, amount) = Portions.usual(food)
            // "1 sandwich" → sandwich; "100 g" → serving.
            val unit = dish?.unit ?: label.removePrefix("1 ").takeIf { label.startsWith("1 ") && it.firstOrNull()?.isLetter() == true } ?: "serving"
            return YourWayDraft(
                dish, food.name, unit, YourWay.Nut.of(food, amount),
                dish?.let(YourWay::usualChoice) ?: YourWay.Choice(emptyMap(), 0), from = food,
            )
        }
    }
}

private fun kcal(n: YourWay.Nut) = "≈ %,d".format(n.kcal.roundToInt())

/** What was read from "burger lettuce wrap no mayo": the changes as chips, ≈ kcal, Add it and Change it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YourWayCard(draft: YourWayDraft, onAdd: () -> Unit, onChange: () -> Unit, modifier: Modifier = Modifier) {
    val c = Plate.colors
    // Kept small so the foods under it show without scrolling (2.16.12 test: "too big").
    PlateCard(modifier, padding = 12.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${draft.dish?.title ?: draft.baseName}, your way", style = MaterialTheme.typography.titleSmall)
                val from = draft.baseName.takeIf { draft.base != null && draft.dish != null && it != draft.dish.title }
                Text(
                    if (from != null) "1 ${draft.unit} · from $from" else "1 ${draft.unit}",
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
            }
            Text("${kcal(draft.total)} KCAL", style = PosterType.number.copy(fontSize = 24.sp, lineHeight = 24.sp), modifier = Modifier.padding(start = 8.dp))
        }
        val shown = draft.changes.ifEmpty { listOf("As usually made") }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            shown.forEach { AssistChip({ onChange() }, { Text(it) }) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onAdd, Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Add it") }
            FilledTonalButton(onChange, Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Change it") }
        }
    }
}

/**
 * Change it: each part of the dish is one line of two or three big buttons, or for a
 * build-your-own dish the fillings as chips (tap again for extra) and a size. No grams; the
 * running total shows with the old number beside it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChangeItSheet(
    start: YourWayDraft,
    searchIngredients: suspend (String) -> List<FoodItem>,
    onDismiss: () -> Unit,
    onDone: (YourWayDraft) -> Unit,
) {
    val c = Plate.colors
    var draft by remember { mutableStateOf(start) }
    var adding by remember { mutableStateOf(false) }
    fun pick(part: String, i: Int) { draft = draft.copy(choice = draft.choice.copy(picks = draft.choice.picks + (part to i))) }
    val dish = draft.dish

    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.ground, contentColor = c.ink) {
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text((if (dish?.build == true) dish.title else "Change it").uppercase(), style = PosterType.title)
            Text(
                if (dish?.build == true) "What's in yours?" else "${dish?.title ?: draft.baseName} · tap what's different",
                style = MaterialTheme.typography.bodyMedium, color = c.muted,
            )
            if (dish != null && !dish.build && dish.parts.isNotEmpty()) {
                PlateCard(padding = 12.dp) {
                    dish.parts.forEach { p ->
                        val picked = draft.choice.picks[p.name] ?: p.usual
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(p.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            SingleChoiceSegmentedButtonRow {
                                p.options.forEachIndexed { i, o ->
                                    SegmentedButton(picked == i, { pick(p.name, i) }, SegmentedButtonDefaults.itemShape(i, p.options.size), icon = {}) {
                                        Text(o.label, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (dish?.build == true) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    dish.parts.filter { it.fill }.forEach { p ->
                        val i = draft.choice.picks[p.name] ?: p.usual
                        RaisedChip(
                            selected = i > 0,
                            // Off → in → extra → off.
                            onClick = { pick(p.name, (i + 1) % 3) },
                            label = { Text(if (i == 2) "${p.name} ×2" else p.name) },
                            modifier = Modifier.heightIn(min = 44.dp),
                        )
                    }
                }
                Text("Tap again for extra.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                if (dish.sizes.size > 1) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Size", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        SingleChoiceSegmentedButtonRow {
                            dish.sizes.forEachIndexed { i, (label, _) ->
                                SegmentedButton(draft.choice.size == i, { draft = draft.copy(choice = draft.choice.copy(size = i)) }, SegmentedButtonDefaults.itemShape(i, dish.sizes.size), icon = {}) {
                                    Text(label, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            draft.choice.added.forEachIndexed { idx, (label, n) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("+ $label", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(kcal(n), style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    IconButton({ draft = draft.copy(choice = draft.choice.copy(added = draft.choice.added.filterIndexed { j, _ -> j != idx })) }) {
                        Icon(Icons.Rounded.Close, "Take out $label", tint = c.muted)
                    }
                }
            }
            OutlinedButton({ adding = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp), border = BorderStroke(1.dp, c.line)) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add something")
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                Text("was ${kcal(draft.was)}", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.weight(1f))
                Text("${kcal(draft.total)} KCAL", style = PosterType.number)
            }
            Button({ onDone(draft) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Done") }
        }
    }
    if (adding) {
        AddSomethingDialog(searchIngredients, onDismiss = { adding = false }) { food ->
            adding = false
            val (label, amount) = Portions.usual(food)
            draft = draft.copy(choice = draft.choice.copy(added = draft.choice.added + ("${food.name} ($label)" to YourWay.Nut.of(food, amount))))
        }
    }
}

/** "+ Add something": find a food and add its usual serving. */
@Composable
private fun AddSomethingDialog(search: suspend (String) -> List<FoodItem>, onDismiss: () -> Unit, onPick: (FoodItem) -> Unit) {
    val c = Plate.colors
    var q by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    LaunchedEffect(q) {
        delay(150)
        found = if (q.isBlank()) emptyList() else search(q).take(6)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add something") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(q, { q = it }, placeholder = { Text("Cheese, avocado, fries…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                found.forEach { f ->
                    val (label, amount) = Portions.usual(f)
                    TextButton({ onPick(f) }, Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("$label · ${kcal(YourWay.Nut.of(f, amount))} kcal", style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** Keep this version? A short name in the person's words; keep it, or log it just this once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeepVersionSheet(draft: YourWayDraft, onDismiss: () -> Unit, onKeep: (FoodItem) -> Unit, onOnce: (FoodItem) -> Unit) {
    val c = Plate.colors
    var name by remember { mutableStateOf(YourWay.suggestName(draft.dish, draft.baseName, draft.choice)) }
    val dishWord = draft.dish?.title?.lowercase() ?: draft.baseName.lowercase()
    fun food() = YourWay.food(name.ifBlank { YourWay.suggestName(draft.dish, draft.baseName, draft.choice) }, YourWay.brandFor(name, draft.dish), draft.unit, draft.total)
    ModalBottomSheet(onDismiss, containerColor = c.card, contentColor = c.ink) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Keep this version?", style = PosterType.section)
            OutlinedTextField(
                name, { name = it }, label = { Text("Its name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Text(
                "Call it whatever you say out loud: “Nani's $dishWord”, “my usual”. Search finds it by this name and by “$dishWord”.",
                style = MaterialTheme.typography.bodySmall, color = c.muted,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text("1 ${draft.unit}", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.weight(1f))
                Text("${kcal(draft.total)} KCAL", style = PosterType.number)
            }
            Button({ onKeep(food()) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Keep it as mine") }
            TextButton({ onOnce(food()) }, Modifier.fillMaxWidth().height(48.dp)) { Text("Just this once") }
        }
    }
}
