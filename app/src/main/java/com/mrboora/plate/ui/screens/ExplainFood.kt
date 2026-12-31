package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.Explain
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.NutrientGoals
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateColors
import com.mrboora.plate.ui.theme.PosterType

/** The person's own daily targets, for a food's vitamins. */
val LocalNutrientGoals = compositionLocalOf { NutrientGoals.LABEL }

/** The three tints, from colours the app already has. */
private fun tints(c: PlateColors) = listOf(c.good, c.carbs, c.water)

/** What's good in this much of a food, said the way the person picked once; Profile changes it (board Explain). */
@Composable
internal fun FoodExplained(food: FoodItem, amount: Float, modifier: Modifier = Modifier) {
    val c = Plate.colors
    val context = LocalContext.current
    val goals = LocalNutrientGoals.current
    val items = remember(food, amount, goals) { Explain.top(food, amount, goals) }
    if (items.isEmpty()) return
    val picked by Explain.level
    var asking by remember(food.key) { mutableStateOf(false) }
    if (asking) AskHowToExplain(onDismiss = { asking = false }) { Explain.set(context, it); asking = false }
    val level = picked ?: Explain.Level.BASICS
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEachIndexed { i, it -> ItemCard(it, level, tints(c)[i % 3]) }
        // Names and percentages until it's answered, without a pop-up over the first food (board FirstMeal). Then Profile has it.
        if (picked == null) TextButton({ asking = true }) { Text("Say it simpler, or in numbers") }
    }
}

@Composable
private fun ItemCard(item: Explain.Item, level: Explain.Level, tint: Color) {
    val c = Plate.colors
    val simple = level == Explain.Level.SIMPLE
    // With large text, "A good amount" beside the words squeezes them into a thin column.
    val under = simple && LocalDensity.current.fontScale > 1.15f
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(lerp(c.card, tint, 0.16f)).padding(horizontal = 14.dp, vertical = 11.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                (if (simple) Explain.does(item.micro) else null) ?: item.micro.label, Modifier.weight(1f).alignByBaseline(),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            )
            if (!under) Text(if (simple) item.much else "${item.pct}%", Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.End)
        }
        if (under) Text(item.much, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))
        Text(
            when (level) {
                Explain.Level.SIMPLE -> item.micro.label
                Explain.Level.BASICS -> "of a day's worth"
                Explain.Level.NUMBERS -> item.numbers
            },
            style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 2.dp),
        )
        if (!simple) Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(c.track)) {
            Box(Modifier.fillMaxWidth((item.pct / 100f).coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(tint))
        }
    }
}

/** "How should Plate explain food?", from the link under a food until it's answered. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AskHowToExplain(onDismiss: () -> Unit, onPick: (Explain.Level) -> Unit) {
    val c = Plate.colors
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 18.dp)) {
            Text("How should Plate explain food?", style = PosterType.section, modifier = Modifier.padding(bottom = 6.dp))
            ExplainChoices(Explain.Level.BASICS, onPick)
            Text("Change it any time in Profile.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

/** The three answers, each in its own shape and tint. Also Profile's pop-up, where [chosen] has a ring. */
@Composable
internal fun ExplainChoices(chosen: Explain.Level?, onPick: (Explain.Level) -> Unit) {
    val c = Plate.colors
    val shapes = listOf(RoundedCornerShape(28.dp, 28.dp, 28.dp, 6.dp), RoundedCornerShape(20.dp), RoundedCornerShape(10.dp))
    Explain.Level.entries.forEachIndexed { i, l ->
        val pick = if (l == chosen) Modifier.border(2.dp, c.ink, shapes[i]) else Modifier
        Column(
            Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 72.dp).clip(shapes[i]).background(lerp(c.card, tints(c)[i], 0.2f)).then(pick)
                .selectable(l == chosen, role = Role.RadioButton) { onPick(l) }.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(l.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(l.detail, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 3.dp))
        }
    }
}
