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
internal fun PackSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Plate.colors.card, contentColor = Plate.colors.ink) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 20.dp), content = content)
    }
}

@Composable
internal fun WideButton(text: String, onClick: () -> Unit) =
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
        tap.clip(shape).background(if (on) c.track else Color.Transparent).border(1.5.dp, if (on) c.ink else c.line, shape)
            .heightIn(min = 48.dp).padding(horizontal = 15.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = if (on) FontWeight.SemiBold else null) }
}

/** Profile's "Your foods" pop-up: tap a place to add or remove its foods. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun YourFoodsChoices(packs: Packs.State, onAdd: (String) -> Unit, onRemove: (String) -> Unit, onCanada: (Boolean) -> Unit, countries: Set<String> = Packs.places.map { it.country }.toSet()) {
    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // A place shows with its country, or when it was already added.
        Packs.places.filter { (it.country in countries && it.id in packs.offered) || it in packs.chosen }.forEach { p ->
            val on = p in packs.chosen
            PlaceChip("${if (on) "✓" else "+"} ${p.name}", on) { if (on) onRemove(p.id) else onAdd(p.id) }
        }
        PlaceChip("${if (packs.canada) "✓" else "+"} Canada", packs.canada) { onCanada(!packs.canada) }
    }
    PackLine(packs, pill = false, Modifier.padding(top = 12.dp))
    Text("Tap a place to add or remove it. Foods already in your diary stay.", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = Plate.colors.muted)
}
