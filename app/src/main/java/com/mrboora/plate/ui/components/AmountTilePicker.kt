package com.mrboora.plate.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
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

/** The numbers of what's picked, as on a food label: the amount and its calories over a thick rule, then the three macros. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabelBox(amount: String, kcal: String, macros: List<Triple<String, String, Color>>, modifier: Modifier = Modifier) {
    val c = Plate.colors
    Column(modifier.fillMaxWidth().border(1.5.dp, c.ink, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(amount, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(Modifier.alignByBaseline()) {
                Text(kcal, Modifier.alignByBaseline(), style = PosterType.title)
                Text(" kcal", Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp, bottom = 8.dp), 4.dp, c.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            macros.forEach { (name, value, color) ->
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodySmall, color = c.muted)
                    Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(color))
                }
            }
        }
    }
}

/**
 * Four big choices, one lit at a time, then a counter with "Other ways to measure" beside it (board
 * AddOne). With "Exact amount" picked the counter is the amount itself: − and + move it, or type it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AmountTilePicker(
    choices: AmountTiles.Choices,
    /** The picked choice, which can be one of the folded ones. */
    picked: AmountTiles.Tile,
    pick: TilePick,
    onPick: (TilePick) -> Unit,
    onTile: (AmountTiles.Tile) -> Unit,
    /** "+ My bowl" under Your bowls; null when this food isn't eaten from one, or there are enough. */
    onAddBowl: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val c = Plate.colors
    val exact = picked.each == null
    val unit = choices.unit
    val rows = choices.others + (if (onAddBowl != null && choices.others.none { it.first == AmountTiles.BOWLS }) listOf(AmountTiles.BOWLS to emptyList<AmountTiles.Tile>()) else emptyList())
    // Opened on a folded choice (a logged cup of dal), the fold is open.
    var open by remember(choices.way) { mutableStateOf(false) }
    val unfolded = open || choices.tiles.none { it.key == picked.key }
    Column(modifier) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.tiles.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { t -> Choice(t, t.key == pick.key, Modifier.weight(1f)) { onTile(t) } }
                }
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.clip(RoundedCornerShape(28.dp)).background(c.ground).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                val now = com.mrboora.plate.data.Numbers.parse(pick.exact) ?: 0f
                fun step(by: Int) {
                    if (exact) onPick(pick.copy(exact = "%.1f".format(java.util.Locale.US, AmountTiles.step(choices.way, now, by)).removeSuffix(".0")))
                    else onPick(pick.copy(times = (pick.times + by).coerceIn(1, Portions.MAX_COUNT)))
                }
                FilledTonalIconButton({ step(-1) }, Modifier.size(48.dp), enabled = if (exact) now > (if (choices.way == AmountTiles.Way.ITEM) 0.5f else 1f) else pick.times > 1) { Icon(Icons.Rounded.Remove, "Less") }
                if (exact) Row(Modifier.widthIn(min = 100.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    val said = when (unit) { "g" -> "Exact amount in grams"; "ml" -> "Exact amount in ml"; else -> "Exact amount" }
                    BasicTextField(
                        pick.exact, { v -> onPick(pick.copy(exact = v.filter { it.isDigit() || it == '.' || it == ',' }.take(6))) },
                        singleLine = true, cursorBrush = SolidColor(c.accent),
                        textStyle = MaterialTheme.typography.titleMedium.copy(color = c.ink, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.width(IntrinsicSize.Min).widthIn(min = 56.dp).semantics { contentDescription = said },
                        // An edge, so it reads as something to type in (board AmountCompact).
                        decorationBox = { field -> Box(Modifier.heightIn(min = 44.dp).border(1.5.dp, c.ink, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) { field() } },
                    )
                    if (unit.isNotEmpty()) Text(" $unit", style = MaterialTheme.typography.titleMedium)
                } else Text(
                    AmountTiles.counter(picked, pick.times, unit), Modifier.widthIn(min = 100.dp).padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                )
                FilledTonalIconButton({ step(1) }, Modifier.size(48.dp)) { Icon(Icons.Rounded.Add, "More") }
            }
            if (rows.isNotEmpty() && choices.tiles.any { it.key == picked.key }) TextButton({ open = !open }, Modifier.align(Alignment.CenterVertically).heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(if (unfolded) "Fewer ways" else if (rows.size == 1 && rows[0].first.startsWith("Other")) rows[0].first else "Other ways to measure")
            }
        }
        if (unfolded && rows.isNotEmpty()) OtherMeasures(rows, picked.key, onTile, onAddBowl, Modifier.padding(top = 8.dp))
    }
}

/** One choice, the same in the four and in the folded rows: the look of a chosen one is SelectRing's. */
@Composable
internal fun Choice(t: AmountTiles.Tile, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Plate.colors
    val shape = RoundedCornerShape(16.dp)
    val touch = remember(t.key) { MutableInteractionSource() }
    Column(
        modifier.fillMaxHeight().heightIn(min = 60.dp).raised(on, shape, touch)
            // "Fits your day" keeps its own colour.
            .background(if (t.day) c.dayOn else Color.Transparent)
            .selectable(on, touch, LocalIndication.current, role = Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(t.name, style = MaterialTheme.typography.titleSmall, color = if (t.day) c.onDay else c.ink)
        if (t.sub.isNotBlank()) Text(t.sub, style = MaterialTheme.typography.bodySmall, color = if (t.day) c.onDay else c.muted)
    }
}

/** The folded choices: spoons and cups, your hand, your bowls or other sizes, one row at a time. */
@Composable
private fun OtherMeasures(
    rows: List<Pair<String, List<AmountTiles.Tile>>>, picked: String, onTile: (AmountTiles.Tile) -> Unit, onAddBowl: (() -> Unit)?, modifier: Modifier = Modifier,
) {
    val c = Plate.colors
    var tab by remember { mutableStateOf<String?>(null) }
    // Opens on the row that holds the pick.
    val shown = rows.firstOrNull { it.first == tab } ?: rows.firstOrNull { r -> r.second.any { it.key == picked } } ?: rows.first()
    Column(modifier) {
        if (rows.size > 1) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(16.dp)).background(c.ground).padding(4.dp)) {
            rows.forEach { r ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(if (r.first == shown.first) c.line else c.ground).clickable { tab = r.first },
                    contentAlignment = Alignment.Center,
                ) { Text(r.first, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
            }
        }
        val cells: List<AmountTiles.Tile?> = shown.second + (if (shown.first == AmountTiles.BOWLS && onAddBowl != null) listOf(null) else emptyList())
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            cells.chunked(2).forEach { line ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { t ->
                        if (t != null) Choice(t, t.key == picked, Modifier.weight(1f)) { onTile(t) }
                        else Choice(AmountTiles.Tile("+", "+ My bowl", "", null), false, Modifier.weight(1f)) { onAddBowl?.invoke() }
                    }
                    repeat(2 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Which kind it is, as a button (3.25% milk, low fat curd): tap it to switch, your usual first. */
@Composable
fun KindPicker(kinds: List<Pair<String, FoodItem>>, kind: Int, from: String?, onKind: (Int) -> Unit, modifier: Modifier = Modifier, what: String = "kind") {
    val c = Plate.colors
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        androidx.compose.foundation.layout.Box {
            OutlinedButton(
                { open = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 8.dp), border = androidx.compose.foundation.BorderStroke(1.dp, c.muted.copy(alpha = 0.35f)),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(kinds[kind].first.removeSuffix(MilkKinds.USUAL), color = c.ink, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Rounded.ExpandMore, "Change the $what", tint = c.ink)
            }
            DropdownMenu(open, { open = false }, shape = RoundedCornerShape(18.dp), containerColor = c.card, border = androidx.compose.foundation.BorderStroke(1.dp, c.line)) {
                // Your usual first, wherever the one you opened sits.
                kinds.indices.sortedByDescending { kinds[it].first.endsWith(MilkKinds.USUAL) }.forEach { i ->
                    val (label, f) = kinds[i]
                    DropdownMenuItem(
                        {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Text(label, fontWeight = if (i == kind) FontWeight.SemiBold else null, modifier = Modifier.weight(1f))
                                Text(if (Portions.isDrink(f)) "${f.kcalFor(Portions.weight(f, 250f)).roundToInt()} kcal a cup" else "${f.kcalFor(100f).roundToInt()} kcal in 100 g", style = MaterialTheme.typography.bodySmall, color = c.muted)
                            }
                        },
                        { open = false; onKind(i) },
                        modifier = Modifier.background(if (i == kind) c.track else Color.Transparent),
                    )
                }
            }
        }
        Text((from?.let { "From $it · " } ?: "") + "tap to change the $what", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp))
    }
}
