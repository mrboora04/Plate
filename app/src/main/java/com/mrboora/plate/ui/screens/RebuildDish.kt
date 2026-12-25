package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.DishRebuild
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Mix
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlin.math.roundToInt

/** Finding ingredients for an old dish, and saving it with them. */
class Rebuild(val search: suspend (String) -> List<FoodItem>, val save: (FoodItem) -> Unit)

/** Null where a dish can't be changed (a food that's already logged). */
val LocalRebuild = compositionLocalOf<Rebuild?> { null }

/** "Your dish": what went into a dish saved before Plate kept its ingredients (board RebuildMix). */
@Composable
internal fun RebuildDishScreen(
    food: FoodItem,
    search: suspend (String) -> List<FoodItem>,
    onDismiss: () -> Unit,
    /** Tests: what's in the pot already. */
    start: List<MealRow> = emptyList(),
    onSave: (FoodItem) -> Unit,
) = com.mrboora.plate.ui.components.FullScreenDialog(onDismiss) {
    val c = Plate.colors
    val rows = remember { mutableStateListOf<MealRow>().apply { addAll(start) } }
    var adding by remember { mutableStateOf(false) }
    /** Set by hand; until then it follows the calories. */
    var servings by remember { mutableStateOf<Int?>(null) }
    val used = rows.filter { it.grams > 0f }
    val pot = mealTotals(rows)
    val makes = servings ?: DishRebuild.servings(food, pot.kcal)
    Column(Modifier.fillMaxSize().background(c.ground).statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
            IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text("YOUR DISH", style = PosterType.section)
        }
        Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(c.card).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 18.dp)) {
            Text(food.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("What went into the pot? Add what you remember. Your name stays the same.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
            rows.forEach { r ->
                AmountRow(r, false)
                HorizontalDivider(color = c.line)
            }
            Box(
                Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).dashedBorder(c.muted.copy(alpha = 0.6f), 14.dp)
                    .clickable(role = Role.Button) { adding = true },
                contentAlignment = Alignment.Center,
            ) { Text("+ Add an ingredient", style = MaterialTheme.typography.titleSmall, color = c.accent) }
            if (used.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("The pot makes", style = MaterialTheme.typography.bodyLarge)
                    Text("servings of ${food.servingG.roundToInt()} g, as before", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                Stepper("\u2212", "Fewer servings", makes > 1) { servings = makes - 1 }
                Text("$makes", Modifier.widthIn(min = 32.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Stepper("+", "More servings", makes < DishRebuild.MOST) { servings = makes + 1 }
            }
            Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.ground).padding(horizontal = 14.dp, vertical = 12.dp)) {
                fun kcal(v: Float) = "\u2248%,d".format(v.roundToInt())
                if (used.isNotEmpty()) Text("Whole pot ${kcal(pot.kcal)} kcal from ${used.size} ingredient${if (used.size == 1) "" else "s"}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (used.isEmpty()) "Before: ${kcal(food.kcal100)} kcal a serving" else "One serving ${kcal(pot.kcal / makes)} kcal \u00b7 before: ${kcal(food.kcal100)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Button(
            { onSave(DishRebuild.build(food, used.map { Mix.Part(it.food, it.grams) }, makes)) },
            Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 56.dp), enabled = used.isNotEmpty() && pot.kcal > 0f,
        ) { Text("Save ingredients", style = MaterialTheme.typography.titleMedium) }
    }
    if (adding) AddSomething(search, onDismiss = { adding = false }) { f ->
        rows.add(MealRow(plateName(f), "", f, f.servingG.takeIf { it > 0f } ?: 100f, f.servingLabel + raw(f)))
        adding = false
    }
}
