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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.AmountTiles
import com.mrboora.plate.data.Breads
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MealIdeas
import com.mrboora.plate.data.Mix
import com.mrboora.plate.data.MixParser
import com.mrboora.plate.data.Targets
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlin.math.roundToInt

/*
 * What was on your plate, at home or at a dhaba (board NextPlate, Boora's OK Dec 25): the totals stay
 * on top, a search for anything else, the foods you have most as chips, and each one's amount.
 */

/** One food on the plate. [usual] is where it started; [usualName] what that amount is called. */
internal class MealRow(val label: String, val said: String, val food: FoodItem, val usual: Float, private val usualName: String, start: Float = usual) {
    /** What one is called beside the number, for food you count: "roti", "egg". A "piece" says too little, so that's weighed. */
    val one: String? = (Breads.of(food) ?: com.mrboora.plate.data.Portions.countUnit(food)?.let { com.mrboora.plate.data.Portions.noun(food) }?.takeIf { it.length <= 8 && it != "piece" })
        // So is a typed weight that isn't near a whole or half one.
        ?.takeIf { food.servingG > 0f && kotlin.math.abs(start / food.servingG * 2 - (start / food.servingG * 2).roundToInt()) < 0.05f }
    /** Grams in one of them; null is weighed in grams. */
    val piece: Float? = if (one != null) food.servingG else null
    private val each = piece ?: 1f
    /** Chosen on a ready plate; emptying the box to type a new number keeps it there. */
    var on by mutableStateOf(start > 0f)
    /** What's in the box: a number of pieces, or grams. */
    var text by mutableStateOf(gramsText(start / each))
    /** Starts off the plate: + puts its usual amount on. */
    private val offered = start == 0f
    val grams: Float get() = text.replace(',', '.').toFloatOrNull()?.times(each)?.coerceIn(0f, 2000f) ?: 0f
    val name: String get() = said.ifBlank { label }.replaceFirstChar { it.uppercase() }
    /** What the amount is called: "1½ bowls", "2 eggs"; null when it's only grams, or beside the number already. */
    val note: String?
        get() {
            if (one != null) return null
            val (word, times) = AmountTiles.counted(usualName) ?: return usualName.takeIf { it.isNotBlank() && gramsText(grams) == gramsText(usual) }
            val quarters = grams / (usual / times) * 4
            return if (quarters >= 1f && kotlin.math.abs(quarters - quarters.roundToInt()) < 0.05f) MealIdeas.frac(quarters / 4).let { "$it ${AmountTiles.many(word, quarters / 4)}" } + usualName.substringAfter(',', "").let { if (it.isEmpty()) "" else ",$it" } else null
        }
    /** A quarter of the usual amount, to the nearest 5 g; half for spoons of oil and ghee. */
    val step: Float = piece ?: if (label == "Oil" || label == "Ghee") (usual / 2).coerceAtLeast(2.5f) else ((usual / 20).roundToInt() * 5f).coerceAtLeast(5f)
    fun add(by: Float) { text = gramsText((if (offered && grams == 0f && by > 0f) usual else (grams + by).coerceIn(0f, 2000f)) / each); on = grams > 0f }
    /** Its usual amount, or off the plate. */
    fun put(there: Boolean) { text = gramsText((if (there) usual else 0f) / each); on = there }
}

/** Health Canada's naan is a 177 g "1 large"; a counted one is the app's own everyday piece, same numbers per 100 g. */
internal fun usualBread(food: FoodItem): FoodItem =
    if (!food.name.contains("Indian,") || Breads.of(food) == null) food
    else com.mrboora.plate.data.FoodCatalog.foods.firstOrNull { it.name.equals(Breads.plainName(food), true) } ?: food

/** What was on earlier plates and how often, for the gold edges: Plate saves a meal's totals, not its foods. */
internal object PlateHad {
    private const val TIMES = "times:"
    /** Before the counts were kept (2.16.14): just the names. */
    private const val OLD = "foods"
    private fun prefs(context: android.content.Context) = context.getSharedPreferences("dhaba_had", android.content.Context.MODE_PRIVATE)
    fun load(context: android.content.Context): Map<String, Int> = prefs(context).let { p ->
        p.getStringSet(OLD, null).orEmpty().associateWith { 1 } + p.all.filterKeys { it.startsWith(TIMES) }.map { (k, v) -> k.removePrefix(TIMES) to v as Int }
    }
    fun add(context: android.content.Context, labels: List<String>) {
        val had = load(context)
        prefs(context).edit().apply { labels.distinct().forEach { putInt(TIMES + it, (had[it] ?: 0) + 1) } }.apply()
    }

    /** Times it was on a plate or logged by itself: "Dal (lentil curry)" is Dal, "Rice pudding" isn't Rice. */
    fun times(label: String, food: FoodItem, plates: Map<String, Int>, logged: Map<String, Int>): Int =
        (plates[label] ?: 0) + logged.entries.sumOf { (n, times) -> if (n.equals(food.name, true) || n.split(',', '&', '(', '/').any { it.trim().equals(label, true) }) times else 0 }
}

/** Names of the foods logged before, and how often. */
val LocalFoodsLogged = staticCompositionLocalOf<suspend () -> Map<String, Int>> { { emptyMap() } }

/** What the page opens with: the foods on the plate, and the usual ones one tap away. [name] can be changed there; null names it from its foods. */
internal class ReadyMeal(val name: String?, val rows: List<MealRow>)

/** Only the word itself, or "dhaba food": "chicken thali" is a dish to read. */
internal fun isPlateWord(query: String): Boolean =
    Regex("""(?:dhaba|dhabha|dabha|thali|thaali)(?: (?:meal|food|khana|plate))?""").matches(query.trim().lowercase())

/** The foods most plates are made of, at their usual amounts; only the ones in [on] start on it. */
private suspend fun usualFoods(foods: Map<String, FoodItem>, dish: suspend (String) -> FoodItem?, on: Set<String>): List<MealRow> {
    fun row(label: String, food: FoodItem?, grams: Float, amount: String) =
        food?.let { MealRow(label, "", it, grams, amount, if (label in on) grams else 0f) }
    suspend fun own(label: String) = dish(label)?.let { row(label, it, it.servingG, it.servingLabel) }
    return listOfNotNull(
        row("Dal", foods["Dal (lentil curry)"], 200f, "1 bowl"),
        row("Matar paneer", dish("Matar Paneer"), 200f, "1 cup"),
        row("Roti", foods["Roti / chapati"], 80f, "2 rotis"),
        row("Rice", foods["Basmati rice, cooked"], 160f, "1 cup"),
        row("Curd", foods["Curd / dahi"], 125f, "½ cup"),
        own("Moong dal"),
        own("Aloo paratha"),
        row("Mix veg", dish("Mix Veg Sabji"), 200f, "1 cup"),
        row("Salad", foods["Mixed salad"], 100f, "1 bowl"),
        row("Naan", foods["Naan"], 90f, "1 naan"),
        row("Lassi", dish("Meethi lassi"), 250f, "1 glass"),
        row("Ghee", foods["Ghee"], 5f, "1 tsp"),
    )
}

/** A usual dhaba plate: dal, a paneer sabji and two rotis; the rest is one tap away. */
internal suspend fun dhabaPlate(foods: Map<String, FoodItem>, dish: suspend (String) -> FoodItem?): ReadyMeal =
    ReadyMeal("Dhaba meal", usualFoods(foods, dish, setOf("Dal", "Matar paneer", "Roti")))

/** A typed home meal: what was typed is on the plate. */
internal suspend fun homePlate(draft: MixParser.Draft, foods: Map<String, FoodItem>, dish: suspend (String) -> FoodItem?): ReadyMeal {
    val typed = mealRows(draft)
    val there = typed.flatMap { listOf(it.label.lowercase(), it.food.name.lowercase()) }.toSet()
    return ReadyMeal(null, typed + usualFoods(foods, dish, emptySet()).filter { it.label.lowercase() !in there && it.food.name.lowercase() !in there })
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
    plate: ReadyMeal,
    draft: MixParser.Draft,
    meal: Meal,
    /** What the search finds: dishes as well as ingredients. */
    search: suspend (String) -> List<FoodItem>,
    onDismiss: () -> Unit,
    onSave: (FoodItem) -> Unit,
    /** Tests and screenshots: draw in place, without the dialog window. */
    inline: Boolean = false,
) {
    val c = Plate.colors
    val rows = remember(plate) { mutableStateListOf<MealRow>().apply { addAll(plate.rows) } }
    var named by remember(plate) { mutableStateOf(plate.name.orEmpty()) }
    val on = rows.filter { it.on }
    val t = mealTotals(on)
    // With very large text the totals and the button would leave the list no room: scroll it all together.
    val big = LocalDensity.current.fontScale >= 1.5f
    val context = androidx.compose.ui.platform.LocalContext.current
    var searching by remember { mutableStateOf(false) }

    fun save() {
        val used = on.filter { it.grams > 0f }
        PlateHad.add(context, used.map { it.label })
        val name = if (plate.name != null) named.trim().ifBlank { plate.name } else MixNames.home(draft, used.map { it.label to it.said })
        onSave(Mix.build(name, used.map { Mix.Part(it.food, it.grams) }, 1, unit = draft.template?.unit ?: "plate"))
    }

    val soFar: @Composable () -> Unit = {
        PlateCard(Modifier.padding(top = 2.dp), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("So far", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text("\u2248%,d".format(t.kcal.roundToInt()), Modifier.alignByBaseline(), style = PosterType.number)
                Text("kcal", Modifier.alignByBaseline().padding(start = 4.dp), style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            MacroBars(t.protein, t.carbs, t.fat, Modifier.padding(top = 12.dp))
        }
    }

    val list: @Composable () -> Unit = {
        if (draft.unknown.isNotEmpty()) Text(
            "Plate doesn't know " + draft.unknown.joinToString(", ") { "\u201c$it\u201d" } + ". Add something close if it's in the dish.",
            style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 10.dp),
        )
        PlatePicker(rows, search, searching, { searching = it })
        Column(Modifier.padding(top = 8.dp)) {
            on.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = c.line)
                PlateRow(r)
            }
        }
        if (plate.name != null) OutlinedTextField(named, { named = it.take(60) }, Modifier.fillMaxWidth().padding(vertical = 8.dp), label = { Text("Name") }, singleLine = true)
    }

    val foot: @Composable () -> Unit = {
        Button(::save, Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 56.dp), enabled = t.grams > 0f) {
            Text(if (t.grams > 0f) "Add to ${meal.label.lowercase()}" else "Add something first", style = MaterialTheme.typography.titleMedium)
        }
    }

    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize().background(c.ground).statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                // Takes the first focus, so the keyboard doesn't open on a number.
                Text("YOUR PLATE", Modifier.padding(start = 4.dp).focusTarget(), style = PosterType.section)
            }
            if (big) Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { soFar(); list(); foot() }
            else {
                soFar()
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { list() }
                foot()
            }
        }
    }
    if (inline) content()
    else com.mrboora.plate.ui.components.FullScreenDialog(onDismiss) { content() }
}

/** One food on the plate: what the amount is and its calories, then − amount +. The amount can be typed. */
@Composable
private fun PlateRow(r: MealRow) {
    val c = Plate.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(r.name, style = MaterialTheme.typography.titleSmall)
            Text(listOfNotNull(r.note, "${r.food.kcalFor(r.grams).roundToInt()} kcal").joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        Stepper("\u2212", "Less ${r.name}", r.grams > 0f) { r.add(-r.step) }
        val number = MaterialTheme.typography.titleMedium.copy(color = c.ink, textAlign = TextAlign.End)
        // As wide as the number, so the unit sits right after it.
        val wide = with(LocalDensity.current) { rememberTextMeasurer().measure(r.text, number, maxLines = 1).size.width.toDp() }
        Row(Modifier.widthIn(min = 76.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            BasicTextField(
                r.text, { new -> r.text = new.filter { it.isDigit() || it == '.' || it == ',' }.take(6) }, singleLine = true,
                textStyle = number,
                cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width((wide + 3.dp).coerceAtLeast(14.dp)).semantics { contentDescription = "${if (r.piece != null) "Number" else "Grams"} of ${r.name}" },
            )
            Text(if (r.one != null) AmountTiles.many(r.one, r.grams / r.piece!!) else if (r.piece == null) "g" else "", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
        Stepper("+", "More ${r.name}", true) { r.add(r.step) }
    }
}

@Composable
private fun Stepper(sign: String, says: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Plate.colors
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier.size(44.dp, 47.dp).alpha(if (enabled) 1f else 0.35f).raised(false, CircleShape, touch)
            .clickable(touch, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { Text(sign, style = MaterialTheme.typography.titleLarge, color = c.accent, fontWeight = FontWeight.Bold) }
}

/**
 * Search in the bar itself, up to three dishes under it, then the usual foods as chips, the ones you
 * have most first. A chosen one stays pushed in; a gold edge means it was had before.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PlatePicker(rows: MutableList<MealRow>, search: suspend (String) -> List<FoodItem>, open: Boolean, onOpen: (Boolean) -> Unit) {
    val c = Plate.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val logged = LocalFoodsLogged.current
    val offered = remember { rows.toList() }
    val had by produceState(emptyMap<String, Int>()) {
        val names = logged()
        val plates = PlateHad.load(context)
        value = offered.associate { it.label to PlateHad.times(it.label, it.food, plates, names) }.filterValues { it > 0 }
    }
    var q by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<FoodItem>?>(null) }
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }
    fun close() { q = ""; focus.clearFocus(); onOpen(false) }
    LaunchedEffect(q, open) {
        if (!open) return@LaunchedEffect
        found = if (q.isBlank()) SUGGESTED.mapNotNull { word -> search(word).firstOrNull { Breads.plainName(it).contains(word, true) } }.map(::usualBread) else search(q).map(::usualBread)
    }
    Column(Modifier.padding(top = 10.dp)) {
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
                    val style = MaterialTheme.typography.bodyLarge.copy(color = c.ink)
                    BasicTextField(
                        q, { q = it.take(40); onOpen(true) }, singleLine = true, textStyle = style, cursorBrush = SolidColor(c.accent),
                        modifier = Modifier.fillMaxWidth().focusRequester(field).onFocusChanged { if (it.isFocused) onOpen(true) }.semantics { contentDescription = "Search food for your plate" },
                        decorationBox = { inner -> Box { if (q.isEmpty()) Text("Had something else there?", style = style, color = c.muted); inner() } },
                    )
                    if (open) Text("Tap a dish to add it", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
            if (open) Column(Modifier.padding(horizontal = 14.dp)) {
                val chosen = rows.filter { it.on }.map { it.food.name }.toSet()
                val shown = found?.filter { it.name !in chosen }?.distinctBy { Breads.plainName(it).lowercase() }?.take(3)
                shown?.forEach { f ->
                    HorizontalDivider(color = c.ink.copy(alpha = 0.12f))
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable(role = Role.Button, onClickLabel = "Add") {
                            // One of the chips, or taken off before: the same row again.
                            val row = rows.firstOrNull { it.food.name == f.name }
                            if (row != null) row.put(true) else rows.add(MealRow(Breads.plainName(f), "", f, usualOf(f), f.servingLabel + raw(f)))
                            close()
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text(Breads.plainName(f), style = MaterialTheme.typography.bodyLarge)
                            Text("${f.servingLabel.ifBlank { "${gramsText(usualOf(f))} g" }}, about ${f.kcalFor(usualOf(f)).roundToInt()} kcal", style = MaterialTheme.typography.bodySmall, color = c.muted)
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
            offered.sortedByDescending { had[it.label] ?: 0 }.forEach { r ->
                val press = remember(r) { MutableInteractionSource() }
                Box(
                    Modifier.heightIn(min = 47.dp).raised(r.on, RoundedCornerShape(10.dp), press, ring = if (r.label in had) HadGold else c.line)
                        .toggleable(r.on, press, LocalIndication.current, role = Role.Checkbox) { r.put(it) }.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(if (r.on) "\u2713  ${r.name}" else r.name, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

/** Shown before anything is typed; what's on the plate already is left out. */
private val SUGGESTED = listOf("naan", "raita", "lassi", "paratha", "chai")

private fun usualOf(f: FoodItem): Float = f.servingG.takeIf { it > 0f } ?: 100f

/** The board's own magnifier, drawn with a light on the glass. */
@Composable
private fun Lens(colour: Color) = androidx.compose.foundation.Canvas(Modifier.size(26.dp)) {
    val u = size.width / 26
    fun line(w: Float) = androidx.compose.ui.graphics.drawscope.Stroke(w * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    fun at(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * u, y * u)
    drawCircle(colour, 7.4f * u, at(11f, 11f), style = line(2.8f))
    drawLine(colour, at(16.6f, 16.6f), at(22f, 22f), 3.8f * u, androidx.compose.ui.graphics.StrokeCap.Round)
    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(7.6f * u, 9.6f * u); cubicTo(8.2f * u, 8f * u, 9.5f * u, 7f * u, 11.1f * u, 6.8f * u) }, colour, style = line(1.8f))
}
