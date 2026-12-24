package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Mix
import com.mrboora.plate.data.MixParser
import com.mrboora.plate.data.Targets
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlin.math.roundToInt

/*
 * A typed home meal on one screen (board "Not in the list, version 2", Boora's OK Dec 22): a small
 * card with the totals, then every food with its usual amount, which can be changed.
 */

/** One food on the plate. [usual] is where it started; [usualName] what that amount is called. */
internal class MealRow(val label: String, val said: String, val food: FoodItem, val usual: Float, private val usualName: String, start: Float = usual) {
    /** Grams in one roti, slice or egg, for food you count; null is weighed in grams. So is a typed weight that isn't near a whole or half piece. */
    val piece: Float? = food.servingG.takeIf { p -> com.mrboora.plate.data.Portions.countUnit(food) != null && kotlin.math.abs(start / p * 2 - (start / p * 2).roundToInt()) < 0.05f }
    private val each = piece ?: 1f
    /** What's in the box: a number of pieces, or grams. */
    var text by mutableStateOf(gramsText(start / each))
    /** Starts off the plate: + puts its usual amount on. */
    private val offered = start == 0f
    val grams: Float get() = text.replace(',', '.').toFloatOrNull()?.times(each)?.coerceIn(0f, 2000f) ?: 0f
    val name: String get() = said.ifBlank { label }.replaceFirstChar { it.uppercase() }
    val note: String
        get() = when {
            grams == 0f -> "Left out"
            piece != null -> gramsText(grams / each) + " " + com.mrboora.plate.data.Portions.noun(food).orEmpty().let { n -> if (grams <= each || n.endsWith("s")) n else if (n.endsWith("y")) n.dropLast(1) + "ies" else n + "s" }
            gramsText(grams) != gramsText(usual) -> "Your amount"
            else -> usualName
        }
    /** A quarter of the usual amount, to the nearest 5 g; half for spoons of oil and ghee. */
    val step: Float = piece ?: if (label == "Oil" || label == "Ghee") (usual / 2).coerceAtLeast(2.5f) else ((usual / 20).roundToInt() * 5f).coerceAtLeast(5f)
    fun add(by: Float) { text = gramsText((if (offered && grams == 0f && by > 0f) usual else (grams + by).coerceIn(0f, 2000f)) / each) }
}

/** A plate the page opens with, and the name it starts with, which can be changed. */
internal class ReadyMeal(val name: String, val rows: List<MealRow>)

/** Only the word itself, or "dhaba food": "chicken thali" is a dish to read. */
internal fun isPlateWord(query: String): Boolean =
    Regex("""(?:dhaba|dhabha|dabha|thali|thaali)(?: (?:meal|food|khana|plate))?""").matches(query.trim().lowercase())

/** A usual dhaba plate: dal, a paneer sabji and two rotis; the rest is listed at none, one tap away. */
internal suspend fun dhabaPlate(foods: Map<String, FoodItem>, dish: suspend (String) -> FoodItem?): ReadyMeal {
    fun row(label: String, food: FoodItem?, grams: Float, amount: String, on: Boolean) =
        food?.let { MealRow(label, "", it, grams, amount, if (on) grams else 0f) }
    return ReadyMeal("Dhaba meal", listOfNotNull(
        row("Dal", foods["Dal (lentil curry)"], 200f, "1 bowl", true),
        row("Matar paneer", dish("Matar Paneer"), 200f, "1 cup", true),
        row("Roti", foods["Roti / chapati"], 80f, "2 rotis", true),
        row("Mix veg", dish("Mix Veg Sabji"), 200f, "1 cup", false),
        row("Rice", foods["Basmati rice, cooked"], 160f, "1 cup", false),
        row("Curd", foods["Curd / dahi"], 125f, "½ cup", false),
        row("Ghee", foods["Ghee"], 5f, "1 tsp", false),
        row("Salad", foods["Mixed salad"], 100f, "1 bowl", false),
    ))
}

/** The one row "dhaba" or "thali" finds. */
@Composable
internal fun DhabaRow(onOpen: () -> Unit) {
    val c = Plate.colors
    PlateCard(Modifier.padding(top = 12.dp).clickable(role = Role.Button, onClick = onOpen), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Dhaba meal", style = MaterialTheme.typography.titleMedium)
                Text("Dal, sabji, roti and more", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            Text("\u203a", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge, color = c.accent)
        }
    }
}

private fun gramsText(g: Float): String = ((g * 10).roundToInt() / 10f).let { if (it % 1f == 0f) "${it.toInt()}" else "$it" }

private fun raw(food: FoodItem): String = when {
    Regex("\\bcooked\\b|\\bboiled\\b", RegexOption.IGNORE_CASE).containsMatchIn(food.name) -> ", cooked"
    Regex("\\braw\\b", RegexOption.IGNORE_CASE).containsMatchIn(food.name) -> ", raw"
    else -> ""
}

internal fun mealRows(draft: MixParser.Draft): List<MealRow> = draft.items.map { i ->
    val called = draft.template?.takeIf { !it.reasoned }?.quick?.get(i.label)?.getOrNull(1)?.takeIf { it.second == i.grams }?.first
    MealRow(i.label, i.said, i.food, i.grams, when {
        called != null -> called + raw(i.food)
        i.reasoned -> "Usual share" + raw(i.food)
        else -> "As you typed it"
    })
}

/** The totals of what's on the plate now. */
internal fun mealTotals(rows: List<MealRow>): Mix.Totals = Mix.totals(rows.filter { it.grams > 0f }.map { Mix.Part(it.food, it.grams) })

/** The day's protein, carbs and fat, so a meal's bars mean what Today's do. */
internal val LocalDayGoals = staticCompositionLocalOf<Targets?> { null }

/**
 * What a home meal comes to, on one small card (board "small card", Boora's OK Dec 22). The bars are
 * its share of the day's goal, as on Today. With [onOpen] the whole card is the button.
 */
@Composable
internal fun HomemadeTotals(t: Mix.Totals, names: String?, modifier: Modifier = Modifier, title: String = "Homemade", onOpen: (() -> Unit)? = null) {
    val c = Plate.colors
    val goals = LocalDayGoals.current
    PlateCard(modifier.then(if (onOpen != null) Modifier.clickable(role = Role.Button, onClickLabel = "See amounts", onClick = onOpen) else Modifier), padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (names != null) Text(names, style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
            Row {
                Text("\u2248%,d".format(t.kcal.roundToInt()), Modifier.alignByBaseline(), style = PosterType.number)
                Text("kcal", Modifier.alignByBaseline().padding(start = 4.dp), style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            if (onOpen != null) Text("\u203a", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge, color = c.accent)
        }
        @Composable
        fun macro(name: String, grams: Float, goal: Int?, colour: Color, modifier: Modifier) = Column(modifier) {
            Row {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.muted)
                Text("${grams.roundToInt()} g", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(c.track)) {
                if (goal != null && goal > 0) Box(Modifier.fillMaxWidth((grams / goal).coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(colour))
            }
        }
        // Three across, or one under the other when large text wouldn't fit.
        if (LocalDensity.current.fontScale > 1.25f) Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            macro("Protein", t.protein, goals?.proteinG, c.protein, Modifier.fillMaxWidth())
            macro("Carbs", t.carbs, goals?.carbsG, c.carbs, Modifier.fillMaxWidth())
            macro("Fat", t.fat, goals?.fatG, c.fat, Modifier.fillMaxWidth())
        } else Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            macro("Protein", t.protein, goals?.proteinG, c.protein, Modifier.weight(1f))
            macro("Carbs", t.carbs, goals?.carbsG, c.carbs, Modifier.weight(1f))
            macro("Fat", t.fat, goals?.fatG, c.fat, Modifier.weight(1f))
        }
    }
}

@Composable
internal fun HomeMealScreen(
    typed: String,
    draft: MixParser.Draft,
    meal: Meal,
    searchIngredients: suspend (String) -> List<FoodItem>,
    onDismiss: () -> Unit,
    onSave: (FoodItem) -> Unit,
    onLabel: () -> Unit,
    onRequest: () -> Unit,
    /** Opens with this plate instead of what was typed. */
    ready: ReadyMeal? = null,
    /** Tests and screenshots: draw in place, without the dialog window. */
    inline: Boolean = false,
) {
    val c = Plate.colors
    val rows = remember(draft, ready) { mutableStateListOf<MealRow>().apply { addAll(ready?.rows ?: mealRows(draft)) } }
    var named by remember(ready) { mutableStateOf(ready?.name.orEmpty()) }
    var adding by remember { mutableStateOf(false) }
    val t = mealTotals(rows)
    // With very large text the label and buttons would leave the list no room: scroll it all together.
    val big = LocalDensity.current.fontScale >= 1.5f

    fun save() {
        val used = rows.filter { it.grams > 0f }
        val name = if (ready != null) named.trim().ifBlank { ready.name } else MixNames.home(draft, used.map { it.label to it.said })
        onSave(Mix.build(name, used.map { Mix.Part(it.food, it.grams) }, 1, unit = draft.template?.unit ?: "plate"))
    }

    val label: @Composable () -> Unit = {
        if (ready != null) OutlinedTextField(named, { named = it.take(60) }, Modifier.fillMaxWidth().padding(top = 12.dp), label = { Text("Name") }, singleLine = true)
        HomemadeTotals(t, null, Modifier.padding(top = 12.dp), title = if (ready != null) "Your plate" else "Homemade")
        Text(if (ready != null) "Usual amounts, so an estimate. Change what was on your plate." else "Usual amounts. Change any that differ.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 12.dp))
        if (draft.unknown.isNotEmpty()) Text(
            "Plate doesn't know " + draft.unknown.joinToString(", ") { "\u201c$it\u201d" } + ". Add something close if it's in the dish.",
            style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp),
        )
    }

    val list: @Composable () -> Unit = {
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).alpha(if (r.grams == 0f) 0.6f else 1f)) {
                    Text(r.name, style = MaterialTheme.typography.bodyLarge)
                    Text(r.note, style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                Stepper("\u2212", "Less ${r.name}", r.grams > 0f) { r.add(-r.step) }
                Row(
                    Modifier.width(78.dp).heightIn(min = 44.dp).background(c.card, RoundedCornerShape(12.dp))
                        .border(1.dp, c.line, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        r.text, { new -> r.text = new.filter { it.isDigit() || it == '.' || it == ',' }.take(6) }, singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium.copy(color = c.ink, textAlign = TextAlign.End),
                        cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).semantics { contentDescription = "${if (r.piece != null) "Number" else "Grams"} of ${r.name}" },
                    )
                    if (r.piece == null) Text("g", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(start = 3.dp))
                }
                Stepper("+", "More ${r.name}", true) { r.add(r.step) }
            }
            HorizontalDivider(color = c.line)
        }
        TextButton({ adding = true }, contentPadding = PaddingValues(0.dp)) { Text("Add something") }
    }

    val foot: @Composable () -> Unit = {
        Button(::save, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 56.dp), enabled = t.grams > 0f) {
            Text(if (t.grams > 0f) "Add to ${meal.label.lowercase()}" else "Add something first")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onLabel) { Text("Scan a label") }
            TextButton(onRequest) { Text("Ask us to add it") }
        }
    }

    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize().background(c.ground).statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                // Takes the first focus, so the keyboard doesn't open on the name.
                Text(typed, Modifier.focusTarget(), style = MaterialTheme.typography.bodyLarge, color = c.muted, maxLines = 2)
            }
            HorizontalDivider(color = c.line)
            if (big) Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { label(); list(); foot() }
            else {
                label()
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { list() }
                foot()
            }
        }
        if (adding) AddSomething(searchIngredients, onDismiss = { adding = false }) { food ->
            rows.add(MealRow(food.name.substringBefore(',').trim(), "", food, food.servingG.takeIf { it > 0f } ?: 100f, food.servingLabel + raw(food)))
            adding = false
        }
    }
    if (inline) content()
    else com.mrboora.plate.ui.components.FullScreenDialog(onDismiss) { content() }
}

@Composable
private fun Stepper(sign: String, says: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Plate.colors
    Box(
        Modifier.size(44.dp).alpha(if (enabled) 1f else 0.35f).background(c.track, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { Text(sign, style = MaterialTheme.typography.titleLarge, color = c.accent, fontWeight = FontWeight.Bold) }
}

/** The ingredient search, over the meal. */
@Composable
private fun AddSomething(search: suspend (String) -> List<FoodItem>, onDismiss: () -> Unit, onPick: (FoodItem) -> Unit) {
    val c = Plate.colors
    var q by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    LaunchedEffect(q) { found = if (q.isBlank()) emptyList() else search(q) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add something") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, label = { Text("Food") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    found.take(12).forEach { f ->
                        Text(f.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(f) }.padding(vertical = 12.dp))
                        HorizontalDivider(color = c.line)
                    }
                    if (q.isNotBlank() && found.isEmpty()) Text("Nothing found. Try another word.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
