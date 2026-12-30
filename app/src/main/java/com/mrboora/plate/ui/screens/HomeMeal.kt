package com.mrboora.plate.ui.screens

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.produceState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import com.mrboora.plate.ui.components.raised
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
    val piece: Float? = food.servingG.takeIf { p -> (com.mrboora.plate.data.Portions.countUnit(food) != null || (breadOf(food) != null && p > 0f)) && kotlin.math.abs(start / p * 2 - (start / p * 2).roundToInt()) < 0.05f }
    private val each = piece ?: 1f
    /** What one is called beside the number: "roti", "naan", "egg". */
    val one: String? = if (piece == null) null else breadOf(food) ?: com.mrboora.plate.data.Portions.noun(food)?.takeIf { it.length <= 8 }
    /** Chosen on a ready plate; emptying the box to type a new number keeps it there. */
    var on by mutableStateOf(start > 0f)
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
    fun add(by: Float) { text = gramsText((if (offered && grams == 0f && by > 0f) usual else (grams + by).coerceIn(0f, 2000f)) / each); on = grams > 0f }
    /** Its usual amount, or off the plate. */
    fun put(there: Boolean) { text = gramsText((if (there) usual else 0f) / each); on = there }
}

private val BREADS = listOf("roti", "chapati", "naan", "paratha", "kulcha", "puri", "bhatura")

/** The bread a food is, so it's counted and never weighed. */
internal fun breadOf(food: FoodItem): String? = plateName(food).lowercase().let { n -> if (n.contains(" with ")) null else BREADS.firstOrNull { Regex("\\b$it\\b").containsMatchIn(n) } }?.let { if (it == "chapati") "roti" else it }

/** "Naan, garlic" for Health Canada's "Indian, bread, naan, garlic (includes roasted onion)". */
internal fun plateName(food: FoodItem): String {
    val parts = food.name.substringBefore(" (").split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val own = if (parts.any { it.equals("Indian", true) }) parts.filterNot { it.equals("Indian", true) || it.equals("bread", true) }.take(2) else parts.take(1)
    return own.joinToString(", ").ifBlank { food.name }.replaceFirstChar { it.uppercase() }
}

/** Health Canada's naan is a 177 g "1 large"; a counted one is the app's own everyday piece, same numbers per 100 g. */
internal fun usualBread(food: FoodItem): FoodItem =
    if (!food.name.contains("Indian,") || breadOf(food) == null) food
    else com.mrboora.plate.data.FoodCatalog.foods.firstOrNull { it.name.equals(plateName(food), true) } ?: food

/** What was on earlier dhaba plates, for the gold edges: Plate saves a meal's totals, not its foods. */
internal object PlateHad {
    private const val KEY = "foods"
    private fun prefs(context: android.content.Context) = context.getSharedPreferences("dhaba_had", android.content.Context.MODE_PRIVATE)
    fun load(context: android.content.Context): Set<String> = prefs(context).getStringSet(KEY, null).orEmpty().toSet()
    fun add(context: android.content.Context, labels: List<String>) = prefs(context).edit().putStringSet(KEY, load(context) + labels).apply()

    /** Had on a plate before, or logged by itself: "Dal (lentil curry)" is Dal, "Rice pudding" isn't Rice. */
    fun had(label: String, food: FoodItem, plates: Set<String>, logged: Set<String>): Boolean =
        label in plates || logged.any { n -> n.equals(food.name, true) || n.split(',', '&', '(', '/').any { it.trim().equals(label, true) } }
}

/** Names of the foods logged before. */
val LocalFoodsLogged = staticCompositionLocalOf<suspend () -> Set<String>> { { emptySet() } }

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
        // The food pack's one has iron, fibre and vitamins; the built-in dish has none.
        row("Matar paneer", com.mrboora.plate.data.Packs.state.value.foods.firstOrNull { it.id == "matar_paneer" }?.food ?: dish("Matar Paneer"), 200f, "1 cup", true),
        row("Roti", foods["Roti / chapati"], 80f, "2 rotis", true),
        row("Lassi", dish("Meethi lassi"), 250f, "1 glass", false),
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

internal fun raw(food: FoodItem): String = when {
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
        fun macro(name: String, grams: Float?, goal: Int?, colour: Color, modifier: Modifier) = Column(modifier) {
            Row {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.muted)
                Text(if (grams == null) "–" else "${"%,d".format(grams.roundToInt())} g", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            }
            if (goals != null) Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(c.track)) {
                if (goal != null && goal > 0) Box(Modifier.fillMaxWidth(((grams ?: 0f) / goal).coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(colour))
            }
        }
        // Three across, or one under the other when large text wouldn't fit.
        if (LocalDensity.current.fontScale > 1.25f) Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            macro("Protein", t.protein.takeIf { 'p' !in t.unknown }, goals?.proteinG, c.protein, Modifier.fillMaxWidth())
            macro("Carbs", t.carbs.takeIf { 'c' !in t.unknown }, goals?.carbsG, c.carbs, Modifier.fillMaxWidth())
            macro("Fat", t.fat.takeIf { 'f' !in t.unknown }, goals?.fatG, c.fat, Modifier.fillMaxWidth())
        } else Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            macro("Protein", t.protein.takeIf { 'p' !in t.unknown }, goals?.proteinG, c.protein, Modifier.weight(1f))
            macro("Carbs", t.carbs.takeIf { 'c' !in t.unknown }, goals?.carbsG, c.carbs, Modifier.weight(1f))
            macro("Fat", t.fat.takeIf { 'f' !in t.unknown }, goals?.fatG, c.fat, Modifier.weight(1f))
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
    /** What the search on a ready plate finds: dishes as well as ingredients. */
    searchDishes: suspend (String) -> List<FoodItem> = searchIngredients,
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

    val context = androidx.compose.ui.platform.LocalContext.current
    var searching by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    fun save() {
        val used = rows.filter { it.grams > 0f }
        if (ready != null) PlateHad.add(context, used.map { it.label })
        val name = if (ready != null) named.trim().ifBlank { ready.name } else MixNames.home(draft, used.map { it.label to it.said })
        val eaten = com.mrboora.plate.data.CookingLoss.ways(if (ready != null) null else draft.template, used.map { it.label to Mix.Part(it.food, it.grams) }, draft.word.orEmpty())
        onSave(Mix.build(name, eaten, 1, unit = draft.template?.unit ?: "plate"))
    }

    val label: @Composable () -> Unit = {
        HomemadeTotals(t, null, Modifier.padding(top = 12.dp), title = if (ready != null) "Your plate" else "Homemade")
        if (ready == null) Text("Usual amounts. Change any that differ.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 12.dp))
        if (draft.unknown.isNotEmpty()) Text(
            "Plate doesn't know " + draft.unknown.joinToString(", ") { "\u201c$it\u201d" } + ". Add something close if it's in the dish.",
            style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp),
        )
    }

    val list: @Composable () -> Unit = {
        if (ready != null) PlatePicker(rows, searchDishes, searching, { searching = it })
        rows.filter { ready == null || it.on }.forEach { r ->
            AmountRow(r, ready != null)
            HorizontalDivider(color = c.line)
        }
        if (ready == null) TextButton({ adding = true }, contentPadding = PaddingValues(0.dp)) { Text("Add something") }
        else {
            Text("Usual amounts, so an estimate.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 12.dp))
            OutlinedTextField(named, { named = it.take(60) }, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), label = { Text("Name") }, singleLine = true)
        }
    }

    val foot: @Composable () -> Unit = {
        Button(::save, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 56.dp), enabled = t.grams > 0f) {
            Text(if (t.grams > 0f) "Add to ${meal.label.lowercase()}" else "Add something first")
        }
        // While searching, the room above the keyboard is for what was found.
        if (!searching) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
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
                Column(Modifier.weight(1f).verticalScroll(scroll)) { list() }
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

/** One food and how much of it: −, the number, +. [plate] is the raised look of a dhaba plate. */
@Composable
internal fun AmountRow(r: MealRow, plate: Boolean) {
    val c = Plate.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f).alpha(if (r.grams == 0f) 0.6f else 1f)) {
            Text(r.name, style = MaterialTheme.typography.bodyLarge)
            if (!plate || r.one == null) Text(r.note, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        Stepper("\u2212", "Less ${r.name}", r.grams > 0f, raised = plate) { r.add(-r.step) }
        Row(
            Modifier.width(if (plate && r.one != null) (78 * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)).dp else 78.dp).heightIn(min = 44.dp).background(c.card, RoundedCornerShape(12.dp))
                .border(1.dp, c.line, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                r.text, { new -> r.text = new.filter { it.isDigit() || it == '.' || it == ',' }.take(6) }, singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = c.ink, textAlign = TextAlign.End),
                cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).semantics { contentDescription = "${if (r.piece != null) "Number" else "Grams"} of ${r.name}" },
            )
            if (plate && r.one != null) Text(r.one, style = MaterialTheme.typography.labelSmall, color = c.muted, maxLines = 1, modifier = Modifier.padding(start = 3.dp))
            if (r.piece == null) Text("g", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(start = 3.dp))
        }
        Stepper("+", "More ${r.name}", true, raised = plate) { r.add(r.step) }
    }
}

@Composable
internal fun Stepper(sign: String, says: String, enabled: Boolean, raised: Boolean = false, onClick: () -> Unit) {
    val c = Plate.colors
    val touch = remember { MutableInteractionSource() }
    if (raised) Box(
        Modifier.size(44.dp, 47.dp).alpha(if (enabled) 1f else 0.35f).raised(false, CircleShape, touch)
            .clickable(touch, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { Text(sign, style = MaterialTheme.typography.titleLarge, color = c.accent, fontWeight = FontWeight.Bold) }
    else Box(
        Modifier.size(44.dp).alpha(if (enabled) 1f else 0.35f).background(c.track, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { Text(sign, style = MaterialTheme.typography.titleLarge, color = c.accent, fontWeight = FontWeight.Bold) }
}

/**
 * The top of a dhaba plate (board DhabaTop): search in the bar itself, up to three dishes under it,
 * then the usual foods as chips. A chosen one stays pushed in; a gold edge means it was had before.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PlatePicker(rows: MutableList<MealRow>, search: suspend (String) -> List<FoodItem>, open: Boolean, onOpen: (Boolean) -> Unit) {
    val c = Plate.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val logged = LocalFoodsLogged.current
    val offered = remember { rows.toList() }
    val had by produceState(emptySet<String>()) {
        val names = logged()
        val plates = PlateHad.load(context)
        value = offered.filter { PlateHad.had(it.label, it.food, plates, names) }.map { it.label }.toSet()
    }
    var q by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<FoodItem>?>(null) }
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }
    fun close() { q = ""; focus.clearFocus(); onOpen(false) }
    LaunchedEffect(q, open) {
        if (!open) return@LaunchedEffect
        found = if (q.isBlank()) SUGGESTED.mapNotNull { word -> search(word).firstOrNull { plateName(it).contains(word, true) } }.map(::usualBread) else search(q).map(::usualBread)
    }
    PlateCard(Modifier.padding(top = 10.dp), padding = 14.dp) {
        val touch = remember { MutableInteractionSource() }
        val dark = c.ground.luminance() < 0.5f
        Column(
            Modifier.fillMaxWidth().then(
                if (open) RoundedCornerShape(26.dp).let { Modifier.padding(bottom = 3.dp).clip(it).background(if (dark) c.line else c.card).border(2.dp, c.ink, it) }
                else Modifier.raised(false, RoundedCornerShape(32.dp), touch),
            ),
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(touch, null) { field.requestFocus() }.padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(48.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) { Lens(c.onAccent) }
                Column(Modifier.weight(1f)) {
                    val style = MaterialTheme.typography.titleMedium.copy(color = c.ink)
                    BasicTextField(
                        q, { q = it.take(40); onOpen(true) }, singleLine = true, textStyle = style, cursorBrush = SolidColor(c.accent),
                        modifier = Modifier.fillMaxWidth().focusRequester(field).onFocusChanged { if (it.isFocused) onOpen(true) }.semantics { contentDescription = "Search dhaba food" },
                        decorationBox = { inner -> Box { if (q.isEmpty()) Text("Had something else there?", style = style); inner() } },
                    )
                    Text(if (open) "Tap a dish to add it" else "Naan, raita, lassi\u2026", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
            if (open) Column(Modifier.padding(horizontal = 14.dp)) {
                val chosen = rows.filter { it.on }.map { it.food.name }.toSet()
                val shown = found?.filter { it.name !in chosen }?.distinctBy { plateName(it).lowercase() }?.take(3)
                shown?.forEach { f ->
                    HorizontalDivider(color = c.ink.copy(alpha = 0.12f))
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable(role = Role.Button, onClickLabel = "Add") {
                            // One of the chips, or taken off before: the same row again.
                            val row = rows.firstOrNull { it.food.name == f.name }
                            if (row != null) row.put(true) else rows.add(MealRow(plateName(f), "", f, usualOf(f), f.servingLabel + raw(f)))
                            close()
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text(plateName(f), style = MaterialTheme.typography.bodyLarge)
                            Text("${f.servingLabel.ifBlank { "${gramsText(usualOf(f))} g" }}, about ${"%,d".format(f.kcalFor(usualOf(f)).roundToInt())} kcal", style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                        Box(Modifier.size(30.dp).background(c.accent, CircleShape).clearAndSetSemantics {}, contentAlignment = Alignment.Center) { Text("+", style = MaterialTheme.typography.titleMedium, color = c.onAccent) }
                    }
                }
                if (q.isNotBlank() && shown?.isEmpty() == true) Text("Nothing found. Try another word.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(vertical = 8.dp))
                HorizontalDivider(color = c.ink.copy(alpha = 0.12f))
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { close() }, contentAlignment = Alignment.CenterStart) {
                    Text("Close", style = MaterialTheme.typography.labelLarge, color = c.muted)
                }
            }
        }
        if (had.isNotEmpty()) Text("Gold edge: you have had it before", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 10.dp))
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Your usual foods first.
            offered.sortedByDescending { it.label in had }.forEach { r ->
                val press = remember(r) { MutableInteractionSource() }
                Box(
                    Modifier.heightIn(min = 47.dp).raised(r.on, RoundedCornerShape(10.dp), press, ring = if (r.label in had) HadGold else c.line)
                        .toggleable(r.on, press, LocalIndication.current, role = Role.Checkbox) { r.put(it) }.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(if (r.on) "\u2713  ${r.label}" else r.label, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

/** Shown before anything is typed; what's on the plate already is left out. */
private val SUGGESTED = listOf("naan", "raita", "lassi", "paratha", "chai")

private fun usualOf(f: FoodItem): Float = f.servingG.takeIf { it > 0f } ?: 100f

/** The board's own magnifier, drawn with a light on the glass. */
@Composable
internal fun Lens(colour: Color) = androidx.compose.foundation.Canvas(Modifier.size(26.dp)) {
    val u = size.width / 26
    fun line(w: Float) = androidx.compose.ui.graphics.drawscope.Stroke(w * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    fun at(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * u, y * u)
    drawCircle(colour, 7.4f * u, at(11f, 11f), style = line(2.8f))
    drawLine(colour, at(16.6f, 16.6f), at(22f, 22f), 3.8f * u, androidx.compose.ui.graphics.StrokeCap.Round)
    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(7.6f * u, 9.6f * u); cubicTo(8.2f * u, 8f * u, 9.5f * u, 7f * u, 11.1f * u, 6.8f * u) }, colour, style = line(1.8f))
}

/** The ingredient search, over the meal. */
@Composable
internal fun AddSomething(search: suspend (String) -> List<FoodItem>, onDismiss: () -> Unit, onPick: (FoodItem) -> Unit) {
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
