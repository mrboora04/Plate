package com.mrboora.plate.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.AmountTiles
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.MilkKinds
import com.mrboora.plate.data.Portions
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlin.math.roundToInt

/** What's picked: a tile, how many of it, and the typed amount when it's "Exact amount". */
data class TilePick(val key: String, val times: Int = 1, val exact: String = "")

/**
 * Four big choices, one lit at a time, and a counter (boards MilkFix and DalFix). With "Exact
 * amount" picked the counter becomes the ml or grams: − and + move it by 25, or type it.
 */
@Composable
fun AmountTilePicker(
    question: String,
    tiles: List<AmountTiles.Tile>,
    /** The picked choice, which can be one of the folded ones. */
    picked: AmountTiles.Tile,
    pick: TilePick,
    unit: String,
    hint: String,
    onPick: (TilePick) -> Unit,
    onTile: (AmountTiles.Tile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Plate.colors
    val exact = picked.each == null
    Column(modifier) {
        Text(question.uppercase(), style = PosterType.section)
        Column(Modifier.padding(top = 10.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tiles.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { t ->
                        val on = t.key == pick.key
                        val shape = RoundedCornerShape(14.dp)
                        Column(
                            Modifier.weight(1f).fillMaxHeight().heightIn(min = 64.dp).clip(shape)
                                .background(if (on) c.track else Color.Transparent)
                                .border(1.dp, if (on) c.track else c.muted.copy(alpha = 0.35f), shape)
                                .selectable(on, role = Role.RadioButton) { onTile(t) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(t.name, style = MaterialTheme.typography.titleMedium)
                            Text(if (on && t.each == null) "${pick.exact.ifBlank { "0" }} $unit" else t.sub, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (exact) "How much?" else "How many?", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (exact) "${if (unit == "g") "grams" else unit}, in steps of ${AmountTiles.STEP.toInt()}" else hint,
                    style = MaterialTheme.typography.bodyMedium, color = c.muted,
                )
            }
            val now = com.mrboora.plate.data.Numbers.parse(pick.exact) ?: 0f
            fun step(by: Int) {
                if (exact) onPick(pick.copy(exact = (now + by * AmountTiles.STEP).coerceIn(AmountTiles.STEP, 5000f).roundToInt().toString()))
                else onPick(pick.copy(times = (pick.times + by).coerceIn(1, Portions.MAX_COUNT)))
            }
            FilledTonalIconButton({ step(-1) }, Modifier.size(52.dp), enabled = if (exact) now > AmountTiles.STEP else pick.times > 1) { Icon(Icons.Rounded.Remove, "Less") }
            if (exact) BasicTextField(
                pick.exact, { v -> onPick(pick.copy(exact = v.filter { it.isDigit() || it == '.' || it == ',' }.take(6))) },
                singleLine = true, cursorBrush = SolidColor(c.accent),
                textStyle = MaterialTheme.typography.headlineSmall.copy(color = c.ink, textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.widthIn(min = 72.dp, max = 110.dp).semantics { contentDescription = "Exact amount in ${if (unit == "g") "grams" else unit}" },
                decorationBox = { field ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { field(); HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = c.muted) }
                },
            ) else Text("${pick.times}", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 56.dp))
            FilledTonalIconButton({ step(1) }, Modifier.size(52.dp)) { Icon(Icons.Rounded.Add, "More") }
        }
    }
}

/** "Other ways to measure", closed until tapped: spoons and cups, your hand, or other bowls, one row at a time. */
@Composable
fun OtherMeasures(
    bowls: List<AmountTiles.Tile>, kitchen: List<AmountTiles.Tile>, hand: List<AmountTiles.Tile>,
    picked: String, onTile: (AmountTiles.Tile) -> Unit, addBowl: String?, onAddBowl: () -> Unit, modifier: Modifier = Modifier,
) {
    val c = Plate.colors
    var open by remember { mutableStateOf(false) }
    val rows = listOf("Spoons and cups" to kitchen, "Your hand" to hand, "Your bowls" to bowls)
        .filter { it.second.isNotEmpty() || (it.first == "Your bowls" && addBowl != null) }
    var tab by remember { mutableStateOf<String?>(null) }
    // Opens on the row that holds the pick.
    val shown = rows.firstOrNull { it.first == tab } ?: rows.firstOrNull { r -> r.second.any { it.key == picked } } ?: rows.firstOrNull()
    Column(modifier) {
        HorizontalDivider(color = c.line)
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Hide" else "Show") { open = !open }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Other ways to measure", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        }
        if (open && shown != null) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.ground).padding(4.dp)) {
                rows.forEach { r ->
                    Box(
                        Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(if (r.first == shown.first) c.line else c.ground).clickable { tab = r.first },
                        contentAlignment = Alignment.Center,
                    ) { Text(r.first, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
                }
            }
            val cells: List<Pair<String, AmountTiles.Tile?>> = shown.second.map { it.name to it } +
                (if (shown.first == "Your bowls" && addBowl != null) listOf(addBowl to null) else emptyList())
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                cells.chunked(2).forEach { line ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        line.forEach { (name, t) ->
                            val on = t != null && t.key == picked
                            val touch = remember(name) { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            Column(
                                Modifier.weight(1f).fillMaxHeight().heightIn(min = 59.dp).raised(on, RoundedCornerShape(14.dp), touch)
                                    .selectable(on, touch, androidx.compose.foundation.LocalIndication.current) { if (t != null) onTile(t) else onAddBowl() }.padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                            ) {
                                Text(name, style = MaterialTheme.typography.labelLarge, color = c.ink, textAlign = TextAlign.Center)
                                if (t != null) Text(t.sub, style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.Center)
                            }
                        }
                        repeat(2 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** The milk's own name as a button: tap it to switch which milk, your usual first. */
@Composable
fun MilkKindPicker(kinds: List<Pair<String, FoodItem>>, kind: Int, from: String?, onKind: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Plate.colors
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        androidx.compose.foundation.layout.Box {
            OutlinedButton(
                { open = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 8.dp), border = androidx.compose.foundation.BorderStroke(1.dp, c.muted.copy(alpha = 0.35f)),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(kinds[kind].first.removeSuffix(MilkKinds.USUAL), color = c.ink, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Rounded.ExpandMore, "Change the milk", tint = c.ink)
            }
            DropdownMenu(open, { open = false }, shape = RoundedCornerShape(18.dp), containerColor = c.card, border = androidx.compose.foundation.BorderStroke(1.dp, c.line)) {
                // Your usual first, wherever the one you opened sits.
                kinds.indices.sortedByDescending { kinds[it].first.endsWith(MilkKinds.USUAL) }.forEach { i ->
                    val (label, f) = kinds[i]
                    DropdownMenuItem(
                        {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Text(label, fontWeight = if (i == kind) FontWeight.SemiBold else null, modifier = Modifier.weight(1f))
                                Text("${f.kcalFor(Portions.weight(f, 250f)).roundToInt()} kcal a cup", style = MaterialTheme.typography.bodySmall, color = c.muted)
                            }
                        },
                        { open = false; onKind(i) },
                        modifier = Modifier.background(if (i == kind) c.track else Color.Transparent),
                    )
                }
            }
        }
        Text((from?.let { "From $it · " } ?: "") + "tap to change the milk", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp))
    }
}
