package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.AmountTiles
import com.mrboora.plate.data.CountedDish
import com.mrboora.plate.ui.components.Choice
import com.mrboora.plate.ui.theme.Plate

/**
 * How many slices of a pizza, or how many sandwiches or glasses (board CountSlices): four choices, a
 * counter that says the number itself, and the rest behind "Other amounts". No grams and no katori.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CountPicker(
    kind: CountedDish.Kind,
    choices: AmountTiles.Choices,
    /** The lit choice; another key when the counter was moved off them. */
    picked: String,
    now: Float,
    /** Slices in the whole pizza, when known or worked out. */
    whole: Int?,
    most: Float,
    /** A choice by its key, or a number from the counter. */
    onPick: (key: String?, n: Float) -> Unit,
    /** Null for one already logged: how the pizza was cut is asked when adding. */
    onWhole: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val c = Plate.colors
    var open by remember(kind) { mutableStateOf(false) }
    Column(modifier) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.tiles.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { t -> Choice(t, t.key == picked, Modifier.weight(1f)) { onPick(t.key, t.each ?: 1f) } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.clip(RoundedCornerShape(28.dp)).background(c.ground).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton({ onPick(null, CountedDish.step(kind, now, -1, most)) }, Modifier.size(48.dp), enabled = now > kind.step) { Icon(Icons.Rounded.Remove, "Less") }
                Text(CountedDish.say(kind, now), Modifier.widthIn(min = 100.dp).padding(horizontal = 6.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                FilledTonalIconButton({ onPick(null, CountedDish.step(kind, now, 1, most)) }, Modifier.size(48.dp), enabled = now < most) { Icon(Icons.Rounded.Add, "More") }
            }
            TextButton({ open = !open }, Modifier.align(Alignment.CenterVertically).heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 4.dp)) { Text(if (open) "Show less" else "Other amounts") }
        }
        if (!kind.pizza && now > CountedDish.MANY) CheckNumber("${CountedDish.say(kind, now)} at once?", "That is a lot for one meal. Check the number before you add it.")
        if (open) {
            FlowRow(Modifier.padding(top = 8.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CountedDish.others(kind, whole).forEach { (name, n) -> Pill(name, n == now && choices.tiles.none { it.key == picked }) { onPick(null, n) } }
            }
            if (kind.pizza && onWhole != null) Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (whole != null) "The whole pizza is $whole slices" else "How many slices is the whole pizza?", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.muted)
                TextButton(onWhole, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Change the slices in the whole pizza" }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text(if (whole != null) "Change" else "Set") }
            }
        }
    }
}

/** One of a few short answers. */
@Composable
private fun Pill(name: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Plate.colors
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.heightIn(min = 48.dp).clip(shape).background(if (on) c.track else Color.Transparent).border(if (on) 2.dp else 1.dp, if (on) c.ink else c.line, shape)
            .selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(name, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center) }
}

/** A number that's probably a slip: said once, and it stops nobody. */
@Composable
private fun CheckNumber(title: String, text: String) {
    val c = Plate.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().border(1.5.dp, c.carbs, shape).padding(12.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.WarningAmber, null, Modifier.size(24.dp), tint = c.carbs)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
    }
}

/** How many slices the whole pizza is cut into. Asked once for a pizza saved before Plate kept it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WholePizzaSheet(start: Int?, guessed: Boolean, onDismiss: () -> Unit, onDone: (Int) -> Unit) = Pop(onDismiss) {
    val c = Plate.colors
    var typed by remember { mutableStateOf((start ?: 8).toString()) }
    val n = typed.toIntOrNull() ?: 0
    fun set(v: Int) { typed = v.coerceIn(1, CountedDish.MOST_SLICES).toString() }
    Text("How many slices is the whole pizza?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Text(
        (if (guessed && start != null) "Looks like $start, from its size and one slice. " else "") + "Plate asks once and remembers it.",
        Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted,
    )
    Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CountedDish.USUAL_SLICES.forEach { w -> Pill("$w", w == n, Modifier.weight(1f).fillMaxHeight()) { set(w) } }
    }
    FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Another number", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodyMedium, color = c.muted)
        Row(Modifier.clip(RoundedCornerShape(28.dp)).background(c.ground).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton({ set(n - 1) }, Modifier.size(48.dp), enabled = n > 1) { Icon(Icons.Rounded.Remove, "Fewer slices") }
            BasicTextField(
                typed, { v -> typed = v.filter { it in '0'..'9' }.take(3) }, singleLine = true, cursorBrush = SolidColor(c.accent),
                textStyle = MaterialTheme.typography.titleMedium.copy(color = c.ink, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(92.dp).semantics { contentDescription = "Slices in the whole pizza" },
                decorationBox = { field ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().heightIn(min = 46.dp), contentAlignment = Alignment.Center) { field() }
                        Box(Modifier.fillMaxWidth().height(2.dp).background(c.muted))
                    }
                },
            )
            FilledTonalIconButton({ set(n + 1) }, Modifier.size(48.dp), enabled = n < CountedDish.MOST_SLICES) { Icon(Icons.Rounded.Add, "More slices") }
        }
    }
    val many = n > CountedDish.MANY_SLICES
    if (many) CheckNumber("$n slices in one pizza?", "Most pizzas have 6 to 24. Check the number.")
    Button({ onDone(n) }, Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 52.dp), enabled = n > 0) { Text(if (many) "Yes, it is $n" else "Done", style = MaterialTheme.typography.titleMedium) }
}

/** Ordered or made at home: a word on the label, never a number. */
@Composable
internal fun WhereFromSheet(ordered: Boolean, onDismiss: () -> Unit, onPick: (ordered: Boolean) -> Unit) = Pop(onDismiss) {
    Text("Where is it from?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Text("The calories stay the same. Only the label changes.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = Plate.colors.muted)
    Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Ordered", ordered, Modifier.weight(1f).fillMaxHeight().heightIn(min = 56.dp)) { onPick(true) }
        Pill("Made at home", !ordered, Modifier.weight(1f).fillMaxHeight().heightIn(min = 56.dp)) { onPick(false) }
    }
}
