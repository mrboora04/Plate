package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.PackFood
import com.mrboora.plate.data.Packs
import com.mrboora.plate.data.Portions
import com.mrboora.plate.data.Spelling
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * Food packs as pop-ups over the screens that were already there (board "Food packs", Boora's OK
 * Dec 22): which foods are yours, one food with its amount, and the places on Profile.
 */

private val Plum = Color(0xFF6E1E42)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PackSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Plate.colors.card, contentColor = Plate.colors.ink) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 20.dp), content = content)
    }
}

@Composable
private fun WideButton(text: String, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 54.dp)) { Text(text, style = MaterialTheme.typography.titleMedium) }

/** "Getting Haryana foods…": what the download is doing. That it's done is said for a few seconds, once. */
@Composable
internal fun PackLine(packs: Packs.State, pill: Boolean, modifier: Modifier = Modifier) {
    val line = packs.line ?: return
    val c = Plate.colors
    LaunchedEffect(packs.waiting, packs.arrived) { if (packs.waiting == null) { delay(8_000); Packs.seen() } }
    Text(
        line, style = MaterialTheme.typography.bodyMedium, color = if (pill) c.ink else c.muted,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
            .then(if (pill) Modifier.clip(RoundedCornerShape(16.dp)).background(c.track).padding(horizontal = 14.dp, vertical = 6.dp) else Modifier),
    )
}

/** The first open in India: which foods are yours. "Another state" swaps the same pop-up for a name to type. */
@Composable
internal fun WhichFoodsSheet(place: Packs.Place, onPick: () -> Unit, onCommon: () -> Unit, onAskFor: (String) -> Unit) {
    var other by rememberSaveable { mutableStateOf(false) }
    PackSheet(onCommon) { if (other) YourState(place, onPick, onCommon, onAskFor) else WhichFoods(place, onPick, { other = true }, onCommon) }
}

@Composable
private fun WhichFoods(place: Packs.Place, onPick: () -> Unit, onOther: () -> Unit, onCommon: () -> Unit) {
    val c = Plate.colors
    Text("WHICH FOODS ARE YOURS?", style = PosterType.section)
    @Composable fun Big(modifier: Modifier) = Column(
        modifier.clip(RoundedCornerShape(28.dp, 28.dp, 28.dp, 6.dp)).background(Plum).clickable(role = Role.Button, onClick = onPick).heightIn(min = 168.dp).padding(18.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(place.name.uppercase(), style = PosterType.section, color = Color.White)
        Text(place.sample, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = Color.White)
    }
    @Composable fun Small(text: String, modifier: Modifier, onClick: () -> Unit) = Box(
        modifier.clip(RoundedCornerShape(22.dp)).background(c.track).clickable(role = Role.Button, onClick = onClick).heightIn(min = 76.dp).padding(14.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, style = MaterialTheme.typography.titleMedium) }
    if (LocalDensity.current.fontScale > 1.25f) Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Big(Modifier.fillMaxWidth())
        Small("Another state", Modifier.fillMaxWidth(), onOther)
        Small("Just common foods", Modifier.fillMaxWidth(), onCommon)
    } else Row(Modifier.padding(top = 16.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Big(Modifier.weight(1.25f).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Small("Another state", Modifier.weight(1f).fillMaxWidth(), onOther)
            Small("Just common foods", Modifier.weight(1f).fillMaxWidth(), onCommon)
        }
    }
    Text("Your phone says India. Change this any time in Profile.", Modifier.padding(top = 14.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted)
}

@Composable
private fun ColumnScope.YourState(place: Packs.Place, onPick: () -> Unit, onCommon: () -> Unit, onAskFor: (String) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val here = typed.trim().length >= 4 && Spelling.close(typed.trim().lowercase(), place.name.lowercase())
    Text("YOUR STATE", style = PosterType.section)
    OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth().padding(top = 14.dp), placeholder = { Text("Type your state") }, singleLine = true)
    Text(
        "Only ${place.name} has its own foods so far. Common foods work now.",
        Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = Plate.colors.muted,
    )
    if (here) WideButton("Use ${place.name} foods", onPick) else WideButton("Use common foods", onCommon)
    if (!here) TextButton({ onAskFor(typed.trim()) }, Modifier.align(Alignment.CenterHorizontally), enabled = typed.isNotBlank()) { Text("Ask for my state") }
}

/** One food from a pack: its numbers, how much in its own serving, and ghee on top where that's eaten. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PackFoodSheet(
    food: PackFood, addOn: PackFood?, meal: Meal,
    /** The amount to start from, when it was opened from a row that says one; null is one serving. */
    startAmount: Float? = null,
    onDismiss: () -> Unit,
    /** What to log, and how much in its own unit (g, or ml for a drink). */
    onAdd: (FoodItem, Float) -> Unit,
) {
    val c = Plate.colors
    val perUnit = Portions.gramsPerMl(food.food)
    var servings by rememberSaveable(food.id) {
        mutableFloatStateOf(startAmount?.let { (it * perUnit / food.servingG * 2).roundToInt() / 2f }?.coerceIn(0.5f, 9f) ?: 1f)
    }
    var spoons by rememberSaveable(food.id) { mutableIntStateOf(0) }
    var added by remember { mutableStateOf(false) }
    val grams = food.servingG * servings
    val extra = if (addOn != null) addOn.servingG * spoons else 0f
    fun sum(of: FoodItem.(Float) -> Float) = (food.food.of(grams) + (addOn?.food?.of(extra) ?: 0f)).roundToInt()

    PackSheet(onDismiss) {
        Text(food.food.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(listOf(food.hindi, food.english).filter { it.isNotBlank() }.joinToString(", "), style = MaterialTheme.typography.bodyMedium, color = c.muted)

        @Composable fun Numbers(modifier: Modifier) = Column(
            modifier.border(1.5.dp, c.ink, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Row {
                Text("≈${sum { kcalFor(it) }}", Modifier.alignByBaseline(), style = PosterType.title)
                Text("kcal", Modifier.alignByBaseline().padding(start = 6.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
            HorizontalDivider(Modifier.padding(top = 6.dp), 4.dp, c.ink)
            MacroLine("Protein", sum { proteinFor(it) }, c.protein)
            MacroLine("Carbs", sum { carbsFor(it) }, c.carbs)
            MacroLine("Fat", sum { fatFor(it) }, c.fat)
        }
        @Composable fun Amount(modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(food.amountText(servings), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text("${grams.roundToInt()} ${if (food.drink) "ml" else "g"}", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        }
        @Composable fun Step(sign: String, name: String, enabled: Boolean, by: Float) = IconButton(
            { servings = (servings + by).coerceIn(0.5f, 9f) }, Modifier.size(52.dp), enabled,
            colors = IconButtonDefaults.iconButtonColors(containerColor = c.card, contentColor = c.accent, disabledContainerColor = c.card.copy(alpha = 0.4f), disabledContentColor = c.accent.copy(alpha = 0.4f)),
        ) { Text(sign, Modifier.semantics { contentDescription = name }, style = MaterialTheme.typography.headlineSmall) }

        if (LocalDensity.current.fontScale > 1.25f) Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Numbers(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(40.dp)).background(c.track).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Step("−", "Less", servings > 0.5f, -0.5f)
                Amount(Modifier.weight(1f))
                Step("+", "More", servings < 9f, 0.5f)
            }
        } else Row(Modifier.padding(top = 14.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Numbers(Modifier.weight(1f).fillMaxHeight())
            Column(
                Modifier.width(104.dp).fillMaxHeight().clip(RoundedCornerShape(40.dp)).background(c.track).padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Step("+", "More", servings < 9f, 0.5f)
                Amount(Modifier.padding(vertical = 4.dp))
                Step("−", "Less", servings > 0.5f, -0.5f)
            }
        }
        if (addOn != null) {
            Text("${addOn.food.name} on top", Modifier.padding(top = 14.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..3).forEach { n -> PlaceChip(if (n == 0) "None" else addOn.amountText(n.toFloat()), spoons == n, Role.RadioButton) { spoons = n } }
            }
        }
        Text(com.mrboora.plate.data.Sources.numbersLine(food.food).orEmpty(), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted)
        WideButton("Add to ${meal.low}") {
            // The pop-up is still there while it slides away; a second tap must not add it twice.
            if (!added) {
                added = true
                val logged = if (addOn != null && spoons > 0) Packs.with(food, grams, addOn, extra) else food.food
                onAdd(logged, (grams + extra) / Portions.gramsPerMl(logged))
            }
        }
    }
}

@Composable
private fun MacroLine(name: String, grams: Int, color: Color) {
    Row(Modifier.padding(top = 8.dp).height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(color))
        Text(name, Modifier.weight(1f).padding(start = 9.dp, top = 3.dp, bottom = 3.dp), style = MaterialTheme.typography.bodyLarge)
        Text("$grams g", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PlaceChip(text: String, on: Boolean, role: Role = Role.Checkbox, onClick: (() -> Unit)?) {
    val c = Plate.colors
    val shape = RoundedCornerShape(24.dp)
    val tap = when {
        onClick == null -> Modifier
        role == Role.RadioButton -> Modifier.clip(shape).selectable(on, role = role, onClick = onClick)
        else -> Modifier.clip(shape).toggleable(on, role = role) { onClick() }
    }
    Box(
        tap.clip(shape).background(if (on) c.track else Color.Transparent).border(1.5.dp, if (on) c.accent else c.line, shape)
            .heightIn(min = 48.dp).padding(horizontal = 15.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = if (on) FontWeight.SemiBold else null) }
}

/** Profile's card: the places whose foods are in search, and the pop-up to change them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun YourFoodsCard(
    packs: Packs.State, onAdd: (String) -> Unit, onRemove: (String) -> Unit, onCanada: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Plate.colors
    var open by rememberSaveable { mutableStateOf(false) }
    PlateCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Your foods", style = MaterialTheme.typography.titleMedium)
                Text(packs.summary, style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
            TextButton({ open = true }) { Text("Change") }
        }
    }
    if (open) PackSheet({ open = false }) {
        Text("YOUR FOODS", style = PosterType.section)
        FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaceChip("Common, always here", true, onClick = null)
            Packs.places.forEach { p ->
                val on = p in packs.chosen
                PlaceChip("${if (on) "✓" else "+"} ${p.name}", on) { if (on) onRemove(p.id) else onAdd(p.id) }
            }
            PlaceChip("${if (packs.canada) "✓" else "+"} Canada", packs.canada) { onCanada(!packs.canada) }
        }
        PackLine(packs, pill = false, Modifier.padding(top = 12.dp))
        Text("Tap a place to add or remove it. Foods already in your diary stay.", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted)
        WideButton("Done") { open = false }
    }
}
