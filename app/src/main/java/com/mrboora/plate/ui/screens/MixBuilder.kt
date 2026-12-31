package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Mix
import com.mrboora.plate.ui.components.Eyebrow
import com.mrboora.plate.ui.components.MenuLine
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.components.SizeCountPicker
import com.mrboora.plate.data.Portions
import androidx.compose.foundation.layout.PaddingValues
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlin.math.roundToInt

/** Grams for the text fields: no thousands separator, because the field reads "1,5" as 1.5. */
/** [g] for reading only: 1,745. The fields keep plain digits. */
private fun shown(v: Float) = if (v < 1000f) g(v) else "%,d".format(v.roundToInt())
private fun g(v: Float) = if (v < 10f && v > 0f) "%.1f".format(java.util.Locale.ROOT, v) else "${v.roundToInt()}"

/** One editable ingredient row's state. */
private class MixRow(val label: String, food: FoodItem, grams: String, val said: String = "", reasoned: Boolean = false) {
    /** The amount is the app's share of the dish, not one the user set; it's re-shared when ingredients change. */
    var reasoned by mutableStateOf(reasoned)
    /** Onion, tomato or fat at Plate's usual amount for a cup ([com.mrboora.plate.data.HomeDish.base]), until the person sets it. */
    var base by mutableStateOf(false)
    /** Can change kind (an egg: whole or white). */
    var food by mutableStateOf(food)
    var grams by mutableStateOf(grams)
    /** Typing grams instead of Size · How many. */
    var exact by mutableStateOf(false)
    var types by mutableStateOf<List<Pair<String, FoodItem>>?>(null)
    val value get() = grams.toNumber()?.takeIf { it > 0f && it <= 3000f }
}

/**
 * Shake builder: fruit(s) in grams + a base in ml, shown as plain arithmetic, saved as one glass.
 * Everything comes from per-100 g Health Canada numbers; nothing is stored per shake.
 */
/** The fruit chips the person has had before ([Mix.fruitsHad]). */
val LocalFruitsHad = androidx.compose.runtime.staticCompositionLocalOf<suspend () -> Set<String>> { { emptySet() } }

/** The person's countries: their own, one they added, and their food packs'. The shake chips follow them. */
val LocalHomes = androidx.compose.runtime.compositionLocalOf { emptySet<String>() }

/** The soft muted gold of a fruit had before: an edge and a faint glow, no fill. */
/** How often each food is in what the person saved ([Mix.uses]). */
val LocalIngredientUse = androidx.compose.runtime.staticCompositionLocalOf<suspend () -> Map<String, Int>> { { emptyMap() } }

/** Chips on show before "N more" (board MakeBar). */
private const val FIRST_CHIPS = 8

internal val HadGold = androidx.compose.ui.graphics.Color(0xFFC69A55)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShakeBuilder(
    ingredients: suspend () -> Map<String, FoodItem>,
    searchIngredients: suspend (String) -> List<FoodItem>,
    onDismiss: () -> Unit,
    /** The saved food (one glass or one slice) and how many of them to log now. */
    onSave: (FoodItem, Float) -> Unit,
    preview: Map<String, FoodItem>? = null,
    /** What the user typed, already read into ingredients and amounts. */
    draft: com.mrboora.plate.data.MixParser.Draft? = null,
    /** Something was typed, so the page says how it was read; opened from a picture, there is nothing to read. */
    typed: Boolean = true,
    /** Remember (label) or forget (null) the user's own reading of a word, e.g. "milk" → "Milk 3.25%". */
    onRemember: (word: String, label: String?) -> Unit = { _, _ -> },
    foodTypes: suspend (FoodItem) -> List<Pair<String, FoodItem>>? = { null },
    /** A pot made for more than one sitting: one portion, how many portions, how many eaten now (leftovers). */
    onCooked: (FoodItem, Int, Float) -> Unit = { _, _, _ -> },
    /** Where it's added: "Add to lunch". */
    meal: com.mrboora.plate.data.Meal = com.mrboora.plate.data.Meal.forNow(),
) {
    val c = Plate.colors
    val foods = preview ?: produceState<Map<String, FoodItem>?>(null) { value = ingredients() }.value
    val rows = remember { mutableStateListOf<MixRow>() }
    val homes = LocalHomes.current
    val fruitChips = remember(homes) { Mix.fruits(homes) }
    var base by remember { mutableStateOf("Milk 3.25%") }
    var baseMl by remember { mutableStateOf("250") }
    var glasses by remember { mutableStateOf(1) }
    // Dish mode (pizza): its size, how many slices it's cut into, and how many were eaten.
    val dishMode = draft?.dish != null
    // Chai, roti meal, sandwich, eggs or rice bowl.
    val tpl = draft?.template
    // Small / Regular / Big for a whole cup (chai & coffee).
    var cupSize by remember { mutableStateOf(draft?.sizeLabel ?: "Regular") }
    var size by remember { mutableStateOf(draft?.dish?.size ?: Mix.PIZZA_DEFAULT) }
    var slices by remember { mutableStateOf(draft?.dish?.size?.slices ?: 8) }
    var ate by remember { mutableStateOf(1) }
    var crust by remember { mutableStateOf(draft?.dish?.crust ?: Mix.CRUSTS.first()) }
    // Pizza toppings are a rough amount by size; the exact grams stay tucked away unless asked for.
    var showAmounts by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var nameEdited by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var allChips by remember { mutableStateOf(false) }
    var showMath by remember { mutableStateOf(false) }
    /** ✕ with picks in it asks first. */
    var leaving by remember { mutableStateOf(false) }

    // A home-cooked dish: what the person took out of its base stays out ("Oil" stands for either fat).
    val homeCooked = tpl?.id == com.mrboora.plate.data.Templates.DISH.id
    val dropped = remember { mutableStateListOf<String>() }
    var ghee by remember { mutableStateOf(draft?.items?.any { it.label == "Ghee" } == true) }
    val fatName = if (ghee) "Ghee" else "Oil"
    fun isFat(r: MixRow) = r.label == "Oil" || r.label == "Ghee"
    /** The first main ingredient brings the usual base with it, as typing it does, and the cup is shared again. */
    fun rebase() {
        if (!homeCooked || tpl == null) return
        val main = rows.filter { it.label !in com.mrboora.plate.data.HomeDish.BASE }
        // Another fat from the search (butter, olive oil) is the dish's fat, not something that needs one.
        val otherFat = main.filter { it.food.kcal100 > 600f && Portions.teaspoonFood(it.food) }
        if (main.size == otherFat.size) rows.removeAll { it.base }
        else {
            val usual = com.mrboora.plate.data.HomeDish.base(main.map { it.label }, tpl.leads)
            if (otherFat.isNotEmpty()) rows.removeAll { it.base && isFat(it) }
            listOf("Onion", "Tomato", fatName).forEach { label ->
                val slot = if (label == "Ghee") "Oil" else label
                val amount = g(usual.getValue(slot))
                val there = rows.firstOrNull { if (slot == "Oil") isFat(it) else it.label == label }
                if (there != null) { if (there.base) there.grams = amount }
                else if (slot !in dropped && (slot != "Oil" || otherFat.isEmpty()))
                    tpl.chips.firstOrNull { it.first == label }?.let { foods?.get(it.second) }?.let { rows += MixRow(label, it, amount).apply { this.base = true } }
            }
        }
        reshare(rows, tpl)
    }
    /** Oil or ghee by the teaspoon; none takes it out. */
    fun fat(grams: Float, withGhee: Boolean) {
        ghee = withGhee
        rows.removeAll { isFat(it) }
        dropped.remove("Oil")
        if (grams <= 0f) dropped += "Oil"
        else (if (withGhee) "Ghee" else "Oil").let { name ->
            // 13.5, never rounded to 14.
            tpl?.chips?.firstOrNull { it.first == name }?.let { foods?.get(it.second) }?.let { rows += MixRow(name, it, "%.1f".format(java.util.Locale.ROOT, grams)) }
        }
        if (tpl != null) reshare(rows, tpl)
    }

    // Start from what was typed; otherwise the way most shakes start, with one banana.
    var started by remember { mutableStateOf(false) }
    if (!started && draft != null) {
        started = true
        draft.parts.forEach { rows += MixRow(it.label, it.food, g(it.grams), it.said, it.reasoned) }
        if (homeCooked && tpl != null) com.mrboora.plate.data.HomeDish.base(rows.map { it.label }, tpl.leads).let { usual ->
            rows.forEach { r -> if (r.value != null && r.grams == usual[if (r.label == "Ghee") "Oil" else r.label]?.let(::g)) r.base = true }
        }
        draft.base?.let { b ->
            if (Mix.ALL_BASES.any { it.first == b.label }) { base = b.label; baseMl = "${(b.ml ?: 250f).roundToInt()}" }
            else rows += MixRow(b.label, b.food, g(b.grams))
        } ?: run { base = "Water"; baseMl = "0" }
    }
    LaunchedEffect(foods) {
        if (rows.isEmpty() && preview == null && draft == null) foods?.get("Banana, raw")?.let { rows += MixRow("Banana", it, g(it.servingG)) }
    }
    if (preview != null && rows.isEmpty() && draft == null) {
        preview["Banana, raw"]?.let { rows += MixRow("Banana", it, "354") }
        preview[Mix.MIXED_BERRIES]?.let { rows += MixRow("Mixed berries", it, "30") }
    }

    val baseFood = foods?.get(Mix.ALL_BASES.first { it.first == base }.second)
    val ml = baseMl.toNumber()?.takeIf { it in 0f..2000f }
    val parts = buildList {
        rows.forEach { r -> r.value?.let { add(Mix.Part(r.food, it)) } }
        if (baseFood != null && ml != null && ml > 0f) add(Mix.Part(baseFood, Mix.mlToGrams(baseFood, ml)))
    }
    val auto = if (dishMode) {
        val tops = rows.filter { it.food.name !in Mix.CRUST_FOODS }.map { it.label.lowercase() }
        "${size.label} ${if (crust.label == "Regular") "" else crust.label.lowercase() + " crust "}cheese pizza" +
            if (tops.isEmpty()) "" else " with " + tops.joinToString(" & ")
    } else if (tpl?.nameFromParts == true) {
        MixNames.home(draft!!, rows.map { it.label to it.said })
    } else if (tpl != null) {
        val main = if (tpl.id == "chai" && rows.any { it.label == "Coffee" }) "Coffee" else tpl.dishName
        val rest = rows.map { it.label }.filter { it != main && it !in tpl.main }.map { it.lowercase() } +
            (if (tpl.hasBase && (ml ?: 0f) > 0f) listOf(base.lowercase()) else emptyList())
        main + if (rest.isEmpty()) "" else " with " + rest.distinct().joinToString(", ")
    } else Mix.shakeName(rows.map { it.label }.filter { it != Mix.WATER && it != "Sugar" })
    val shownName = if (nameEdited) name else auto
    val t = Mix.totals(parts)
    val n = (if (dishMode) slices else glasses).coerceAtLeast(1)
    val one = when { dishMode -> "slice"; tpl != null -> tpl.unit; else -> "glass" }
    // One save, used by "Looks good" at the top and the button at the bottom.
    val canSave = parts.isNotEmpty() && rows.isNotEmpty() && rows.all { it.value != null } && ml != null
    val count = if (dishMode) ate else 1
    val saveLabel = "$count ${if (count > 1) (if (one.endsWith("ch") || one.endsWith("ss")) "${one}es" else "${one}s") else one} · ≈ %,d kcal".format((t.kcal / ((if (dishMode) slices else glasses).coerceAtLeast(1)) * count).roundToInt())
    fun save() {
        // [parts] has the rows in order, then the base.
        val labels = rows.filter { it.value != null }.map { it.label }
        val eaten = com.mrboora.plate.data.CookingLoss.ways(tpl, parts.mapIndexed { i, p -> (labels.getOrNull(i) ?: base) to p }, draft?.word.orEmpty())
        val made = Mix.build(shownName.ifBlank { auto }, eaten, n, unit = one)
        onSave(made, count.toFloat())
        if (n > 1) onCooked(made, n, count.toFloat())
    }
    // What the page opened with: leaving it as it was loses nothing, unless the person typed it.
    fun signature() = listOf(rows.joinToString { "${it.label} ${it.grams}" }, base, baseMl, "$glasses $slices $ate", size.label, crust.label, cupSize, if (nameEdited) name else "")
    var opened by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(foods != null, rows.isNotEmpty()) {
        // Opened from a draft the rows are already in; a plain shake gets its banana first.
        if (opened == null && foods != null && (draft != null || rows.isNotEmpty())) opened = signature()
    }
    fun close() {
        val said = typed && draft?.items?.isNotEmpty() == true
        if (rows.isNotEmpty() && (said || opened != null && signature() != opened)) leaving = true else onDismiss()
    }
    if (leaving) Pop({ leaving = false }) {
        Text("Leave this dish?", style = PosterType.section)
        val picked = rows.count { !it.base }.coerceAtLeast(1)
        Text(
            "You picked $picked thing${if (picked > 1) "s" else ""}. ${if (picked > 1) "They" else "It"} won't be saved.",
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
        )
        Button({ leaving = false }, Modifier.fillMaxWidth().height(52.dp)) { Text("Keep making it") }
        androidx.compose.material3.OutlinedButton({ leaving = false; onDismiss() }, Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp)) { Text("Leave") }
    }
    // Lines under "How I read it", corrected by tapping.
    val readLabels = remember { androidx.compose.runtime.mutableStateListOf(*(draft?.items?.map { it.label } ?: emptyList()).toTypedArray()) }
    var fixing by remember { mutableStateOf<Int?>(null) }
    fun plural(u: String) = if (u.endsWith("ch") || u.endsWith("ss")) "${u}es" else "${u}s"

    // Tapped a reading line: pick what it should be, and optionally remember it.
    fixing?.let { idx ->
        val item = draft?.items?.getOrNull(idx)
        if (item != null && foods != null) {
            val options = if (item.isBase) Mix.ALL_BASES else tpl?.chips ?: if (dishMode) Mix.TOPPINGS else Mix.ALL_FRUITS + Mix.EXTRAS
            FixDialog(
                word = item.said, current = readLabels[idx], usual = item.usual,
                options = options.filter { foods[it.second] != null }.map { it.first },
                onDismiss = { fixing = null },
                onForget = { onRemember(item.said, null); fixing = null },
            ) { newLabel, keep ->
                val old = readLabels[idx]
                if (item.isBase && Mix.ALL_BASES.any { it.first == newLabel }) base = newLabel
                else {
                    val key = options.firstOrNull { it.first == newLabel }?.second
                    val food = key?.let { foods[it] }
                    val i = rows.indexOfFirst { it.label == old }
                    if (food != null && i >= 0) rows[i] = MixRow(newLabel, food, rows[i].grams)
                }
                readLabels[idx] = newLabel
                if (keep && item.said.isNotBlank()) onRemember(item.said, newLabel)
                fixing = null
            }
        }
    }

    val content = @Composable {
        Column(Modifier.fillMaxSize().background(c.ground).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Takes the first focus, so the page opens at its top and not down at the search field.
                Column(Modifier.weight(1f).focusTarget()) {
                    Text(if (dishMode) "PIZZA BUILDER" else tpl?.title ?: "SHAKE BUILDER", style = PosterType.title)
                    Text(
                        if (dishMode) "Pizza + toppings, worked out from Health Canada numbers"
                        else tpl?.subtitle ?: if ("IN" in homes) "Fruit + base, worked out from food tables" else "Fruit + base, worked out from Health Canada numbers",
                        style = MaterialTheme.typography.bodySmall, color = c.muted,
                    )
                }
                IconButton(::close) { Icon(Icons.Rounded.Close, "Close") }
            }
            Spacer(Modifier.height(12.dp))
            // How the typed text was read, step by step, so it can be checked.
            if (!typed || draft?.items?.isEmpty() == true && draft.unknown.isEmpty()) {
                // Nothing was read.
            } else if (draft?.dish != null) {
                // Pizza: one plain line is enough; no grams to check.
                val tops = draft.parts.filter { it.food.name !in Mix.CRUST_FOODS }.map { it.label.lowercase() }
                PlateCard(padding = 14.dp) {
                    Eyebrow("I read")
                    Text(
                        "${draft.dish.size.label} pizza, ${draft.dish.crust.label.lowercase()} crust" +
                            (if (tops.isEmpty()) "" else " with " + tops.joinToString(" and ")) + ".",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    draft.unknown.forEach { u -> Text("“$u”: not found", style = MaterialTheme.typography.bodySmall, color = c.over) }
                    if (draft.unknown.isEmpty() && canSave) {
                        Button(::save, Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp)) { Text("Looks good · add $saveLabel") }
                    }
                }
                Spacer(Modifier.height(12.dp))
            } else if (draft != null) {
                PlateCard(padding = 14.dp) {
                    Eyebrow("How I read it · tap a line to change it")
                    Spacer(Modifier.height(6.dp))
                    draft.items.forEachIndexed { idx, i ->
                        Text(
                            "${readLabels.getOrElse(idx) { i.label }.let { l ->
                                // In the user's own word, with the food it means: "Aloo (potato)".
                                if (i.said.isNotBlank() && l == i.label && !i.said.equals(l, true) && tpl?.nameFromParts == true) "${i.said.replaceFirstChar { it.uppercase() }} (${l.lowercase()})" else l
                            }}: ${i.how}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Change ${i.label}") { fixing = idx }.padding(vertical = 4.dp),
                        )
                    }
                    // Words that aren't a food Plate knows: said plainly, and left out (not guessed at).
                    if (draft.unknown.isNotEmpty()) Text(
                        "Didn't use: " + draft.unknown.joinToString(", ") { "“$it”" } + ". Not a food Plate knows; add it with the search below if it's in the dish.",
                        style = MaterialTheme.typography.bodyMedium, color = c.over, modifier = Modifier.padding(vertical = 2.dp),
                    )
                    Text("Change any amount below; the math updates.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp))
                    // Right after the reading: when it's right, one tap and done (unknown words are left out).
                    if (canSave) {
                        Button(::save, Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp)) {
                            Text(if (draft.unknown.isEmpty()) "Looks good · add $saveLabel" else "Add without ${if (draft.unknown.size == 1) "it" else "them"} · $saveLabel")
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (foods == null) {
                Text("Loading ingredients…", color = c.muted)
                return@Column
            }

            // 1. Fruit and extras.
            PlateCard(padding = 14.dp) {
                if (dishMode) {
                    // Size: changing it rescales the pizza and its toppings by area.
                    Eyebrow("Size")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Mix.PIZZA_SIZES.forEach { s ->
                            FilterChip(size == s, {
                                val ratio = s.grams / size.grams
                                rows.forEach { r -> r.value?.let { r.grams = g(it * ratio) } }
                                size = s; slices = s.slices; if (ate > s.slices) ate = s.slices
                                rows.firstOrNull { it.food.name in Mix.CRUST_FOODS }?.grams = g(s.grams * crust.weight)
                            }, label = { Text(s.label) })
                        }
                    }
                    Text(size.note, style = MaterialTheme.typography.bodySmall, color = c.muted)
                    Spacer(Modifier.height(10.dp))
                    // The bread: Health Canada's pizza numbers include crust, sauce and cheese.
                    Eyebrow("Crust")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Mix.CRUSTS.forEach { k ->
                            val food = foods[k.food] ?: return@forEach
                            FilterChip(crust == k, {
                                crust = k
                                val i = rows.indexOfFirst { it.food.name in Mix.CRUST_FOODS }
                                val row = MixRow("Pizza", food, g(size.grams * k.weight))
                                if (i >= 0) rows[i] = row else rows.add(0, row)
                            }, label = { Text(k.label) })
                        }
                    }
                    Text(
                        "The pizza's numbers already include the crust (wheat dough), tomato sauce and cheese" +
                            if (crust.weight != 1f) "; thin crust weighs about 35% less." else ".",
                        style = MaterialTheme.typography.bodySmall, color = c.muted,
                    )
                    Spacer(Modifier.height(14.dp))
                }
                if (tpl != null && tpl.sizes.isNotEmpty()) {
                    Eyebrow("Size")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tpl.sizes.forEach { (label, factor) ->
                            FilterChip(cupSize == label, {
                                val old = tpl.sizes.firstOrNull { it.first == cupSize }?.second ?: 1f
                                val ratio = factor / old
                                // The cup grows: tea or coffee and the milk. Sugar and cream stay as set.
                                rows.filter { it.label in tpl.main }.forEach { r -> r.value?.let { r.grams = g(it * ratio) } }
                                // Sugar and cream follow the cup size, like Tim Hortons: 1, 2 or 3.
                                rows.forEach { r -> tpl.perSize[r.label]?.get(label)?.let { r.grams = g(it) } }
                                ml?.let { baseMl = "${(it * ratio).roundToInt()}" }
                                cupSize = label
                            }, label = { Text(label) })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                val fruitsHad = LocalFruitsHad.current
                val ingredientUse = LocalIngredientUse.current
                val use = produceState(emptyMap<String, Int>()) { value = ingredientUse() }.value
                val homeDish = homeCooked
                val shakeHad = produceState(emptySet<String>()) { value = if (dishMode || tpl != null) emptySet() else fruitsHad() }.value
                // A home-cooked dish's chips had before get the same gold edge as a shake's fruit.
                val had = if (homeDish) tpl!!.chips.filter { (use[it.second] ?: 0) > 0 }.map { it.first }.toSet() else shakeHad
                Eyebrow(if (dishMode) "Toppings" else if (tpl != null) "1 · What's in it" else "1 · Fruit and extras")
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val chips = Mix.mostUsed(
                        (if (dishMode) Mix.TOPPINGS else tpl?.chips ?: fruitChips).filter { it.second in foods }, use, had, dish = homeDish,
                    )
                    // The eight used most, and whatever is picked.
                    val first = chips.take(FIRST_CHIPS)
                    val shownChips = if (allChips) chips else first + chips.drop(FIRST_CHIPS).filter { (label, _) -> rows.any { it.label == label } }
                    shownChips.forEach { (label, key) ->
                        val food = foods.getValue(key)
                        val on = rows.any { it.label == label }
                        FilterChip(on, {
                            if (homeDish && (label == "Oil" || label == "Ghee")) fat(if (on) 0f else com.mrboora.plate.data.HomeDish.OIL_G, label == "Ghee")
                            else if (homeDish && label in com.mrboora.plate.data.HomeDish.BASE) {
                                rows.removeAll { it.label == label }; dropped.remove(label)
                                if (on) dropped += label
                                else rows += MixRow(label, food, g(com.mrboora.plate.data.HomeDish.base(rows.map { it.label }, tpl!!.leads).getValue(label))).apply { this.base = rows.any { it.label !in com.mrboora.plate.data.HomeDish.BASE } }
                            } else if (on) rows.removeAll { it.label == label }
                            else rows += MixRow(label, food, g(when {
                                dishMode -> Mix.toppingGrams(label, size)
                                tpl != null -> tpl.usual[label] ?: tpl.starts.firstOrNull { it.first == label }?.second ?: Mix.quickAmounts(food).first().second
                                else -> Mix.quickAmounts(food).first().second
                            }), reasoned = tpl?.reasoned == true && label !in com.mrboora.plate.data.HomeDish.BASE)
                            // A reasoned dish: adding or removing an ingredient re-shares the cup.
                            if (homeDish) rebase() else if (tpl?.reasoned == true) reshare(rows, tpl)
                        }, label = { Text(label) },
                            border = if (label in had) androidx.compose.foundation.BorderStroke(1.5.dp, HadGold)
                            else androidx.compose.material3.FilterChipDefaults.filterChipBorder(enabled = true, selected = on),
                            modifier = if (label !in had) Modifier else Modifier.drawBehind {
                                // The glow: a wider, fainter ring just outside the 32 dp chip.
                                val h = 32.dp.toPx()
                                val out = 2.dp.toPx()
                                drawRoundRect(
                                    HadGold.copy(alpha = 0.35f),
                                    topLeft = androidx.compose.ui.geometry.Offset(-out / 2, (this.size.height - h) / 2 - out / 2),
                                    size = androidx.compose.ui.geometry.Size(this.size.width + out, h + out),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(9.dp.toPx()),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()),
                                )
                            })
                    }
                    if (chips.size > shownChips.size || allChips && chips.size > FIRST_CHIPS) androidx.compose.material3.AssistChip(
                        { allChips = !allChips },
                        { Text(if (allChips) "Fewer" else "${chips.size - shownChips.size} more", color = c.accent) },
                    )
                }
                if (had.isNotEmpty()) Text(
                    "A gold edge means you have had it before.",
                    style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp),
                )
                if (dishMode) {
                    val tops = rows.filter { it.food.name !in Mix.CRUST_FOODS && it.value != null }
                    Text(
                        if (tops.isEmpty()) "Tap the toppings on it. No need to weigh: Plate uses a usual amount for a ${size.label.lowercase()} pizza."
                        else "Rough amounts for a ${size.label.lowercase()} pizza: " + tops.joinToString(", ") { "${it.label.lowercase()} ≈ ${it.grams} g" } + ".",
                        style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp),
                    )
                    TextButton({ showAmounts = !showAmounts }) { Text(if (showAmounts) "Hide amounts" else "Adjust amounts") }
                }
                if (!dishMode || showAmounts) OutlinedTextField(
                    query, { query = it }, singleLine = true, label = { Text("Something else? Search any food") },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
                val results = produceState(emptyList<FoodItem>(), query) {
                    value = if (query.trim().length < 2) emptyList() else searchIngredients(query)
                }.value
                val looked = produceState(false, query) { value = false; kotlinx.coroutines.delay(400); value = query.trim().length >= 2 }.value
                if (looked && results.isEmpty()) Text(
                    "Nothing found. Try another word.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(vertical = 8.dp),
                )
                results.take(5).forEach { f ->
                    Text(
                        "+ ${f.name}", style = MaterialTheme.typography.bodyMedium, color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clickable {
                            val label = f.name.substringBefore(',').trim()
                            if (homeDish && label in com.mrboora.plate.data.HomeDish.BASE) { rows.removeAll { it.label == label }; dropped.remove(label) }
                            rows += MixRow(label, f, g(Mix.quickAmounts(f).first().second)); query = ""
                            rebase()
                        }.padding(vertical = 8.dp),
                    )
                }
                if (!dishMode || showAmounts) rows.filter { !homeDish || it.label !in com.mrboora.plate.data.HomeDish.BASE }.forEach { r ->
                    // The pizza row always follows the size picked above, and says what its grams mean.
                    val isPizza = dishMode && r.food.name in Mix.CRUST_FOODS
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = c.line)
                    // Eggs, roti, a spoon of sugar: Size · How many, the same as in Add food.
                    // Only when the amount really is whole pieces (3 eggs, 2 rotis); a share of a
                    // cup (85 g of potato) is shown in grams.
                    val picks = if (isPizza || tpl?.wholePieces == false) null else Portions.picks(r.food)?.takeIf { ps -> Portions.wholePieces(ps, r.value) }
                    LaunchedEffect(r) { if (r.types == null) r.types = foodTypes(r.food) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isPizza) "Whole ${size.label.lowercase()} pizza (crust, sauce, cheese)" else r.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (picks != null && !r.exact) {
                            Text("${r.value?.let(::g) ?: "–"} g", style = MaterialTheme.typography.titleSmall, color = c.muted)
                        } else OutlinedTextField(
                            r.grams, { r.grams = it; r.reasoned = false }, singleLine = true, suffix = { Text(Mix.unitFor(r.label)) }, isError = r.value == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.width(110.dp),
                        )
                        IconButton({ rows.remove(r); rebase() }) { Icon(Icons.Rounded.Close, "Remove ${r.label}", tint = c.muted) }
                    }
                    if (isPizza) {
                        Text(
                            "The whole pizza before it's cut. How much you ate is set with slices below.",
                            style = MaterialTheme.typography.bodySmall, color = c.muted,
                        )
                    }
                    if (picks != null && !r.exact) {
                        val (si, n) = Portions.nearest(picks, r.value ?: picks[1].each)
                        val types = r.types
                        SizeCountPicker(
                            picks, si, n, onChange = { i, k -> r.grams = g(picks[i].each * k.coerceIn(1, Portions.MAX_COUNT)) },
                            types = types?.map { it.first }, type = types?.indexOfFirst { it.second === r.food }?.coerceAtLeast(0) ?: 0,
                            things = Portions.things(r.food),
                            onType = { t -> types?.get(t)?.second?.let { f -> r.food = f; Portions.picks(f)?.let { r.grams = g(it[si].each * n) } } },
                        )
                        TextButton({ r.exact = true }, contentPadding = PaddingValues(0.dp)) { Text("Exact grams") }
                    } else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Plain words where the template has them: Small · Regular · Big, 1 tsp · 2 tsp.
                        // A sabji's vegetables in parts of a cup.
                        val plain = tpl?.quick?.get(r.label) ?: tpl?.parts?.takeIf { it.isNotEmpty() }
                        val unitWord = Mix.unitFor(r.label)
                        (if (isPizza) listOf("1 pizza" to size.grams, "2 pizzas" to size.grams * 2) else plain ?: Mix.quickAmounts(r.food)).forEach { (label, grams) ->
                            FilterChip(r.value == grams.roundToInt().toFloat() || r.value == grams, { r.grams = g(grams); r.reasoned = false }, label = { Text(if (label.endsWith(" g")) label else "$label · ${g(grams)} $unitWord") })
                        }
                    }
                }
                // The base of a home-cooked dish, after what it's about (board HomeOil).
                val baseRows = if (homeDish) listOf("Onion", "Tomato").mapNotNull { l -> rows.firstOrNull { it.label == l } } else emptyList()
                val fatRow = if (homeDish) rows.firstOrNull(::isFat) else null
                if (homeDish && (fatRow != null || rows.any { it.label !in com.mrboora.plate.data.HomeDish.BASE })) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = c.line)
                    Text("Plate's usual base for a cup. Change it if yours is different.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                baseRows.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Text(r.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            r.grams, { r.grams = it; r.base = false; reshare(rows, tpl!!) }, singleLine = true, suffix = { Text("g") }, isError = r.value == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.width(110.dp),
                        )
                        IconButton({ rows.remove(r); dropped += r.label; rebase() }) { Icon(Icons.Rounded.Close, "Remove ${r.label}", tint = c.muted) }
                    }
                }
                if (homeDish && (fatRow != null || rows.any { it.label !in com.mrboora.plate.data.HomeDish.BASE })) {
                    val tsp = com.mrboora.plate.data.HomeDish.TSP_G
                    val now = fatRow?.value ?: 0f
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fatName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton({ if (fatRow == null) ghee = !ghee else fat(now, !ghee) }) { Text(if (ghee) "Oil instead" else "Ghee instead") }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val spoons = (0..3).map { it * tsp }
                        spoons.forEachIndexed { i, grams -> FilterChip(kotlin.math.abs(now - grams) < 0.05f || g(now) == g(grams), { fat(grams, ghee) }, label = { Text(if (i == 0) "None" else "$i tsp") }) }
                        // Typed as something else, such as 20 g.
                        if (spoons.none { kotlin.math.abs(now - it) < 0.05f || g(now) == g(it) }) FilterChip(true, {}, label = { Text("${g(now)} g") })
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // 2. Base (shakes only; a pizza has no liquid base).
            if (!dishMode && (tpl == null || tpl.hasBase)) PlateCard(padding = 14.dp) {
                Eyebrow("2 · Base")
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // What was read from the text keeps its chip, even when it isn't one of the usual ones there.
                    val bases = Mix.bases(homes).let { b -> if (b.any { it.first == base }) b else Mix.ALL_BASES.filter { it.first == base } + b }
                    bases.forEach { (label, key) -> if (foods[key] != null) FilterChip(base == label, { base = label }, label = { Text(label) }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        baseMl, { baseMl = it }, singleLine = true, suffix = { Text("ml") }, isError = ml == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(120.dp),
                    )
                    (tpl?.mlChips ?: listOf(125, 250, 350)).forEach { v -> FilterChip(ml == v.toFloat(), { baseMl = "$v" }, label = { Text("$v") }) }
                }
            }
            Spacer(Modifier.height(12.dp))

            // How much it makes; the sums wait behind "See the math".
            PlateCard(padding = 14.dp) {
                Eyebrow(if (dishMode) "How much it makes" else "${if (tpl == null || tpl.hasBase) 3 else 2} · How much it makes")
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (dishMode) {
                        Text("Cut into", style = MaterialTheme.typography.titleSmall)
                        Stepper(slices, 1..48) { slices = it; if (ate > it) ate = it }
                        Text("slices", style = MaterialTheme.typography.titleSmall)
                    } else {
                        Text("Makes", style = MaterialTheme.typography.titleSmall)
                        (1..3).forEach { k -> FilterChip(glasses == k, { glasses = k }, label = { Text("$k ${if (k > 1) plural(one) else one}") }) }
                    }
                }
                if (dishMode) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Text("I ate", style = MaterialTheme.typography.titleSmall)
                    Stepper(ate.coerceAtMost(slices), 1..slices) { ate = it }
                    Text("slice${if (ate > 1) "s" else ""} of $slices", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    "≈ One $one: " + listOf('p' to t.protein, 'c' to t.carbs, 'f' to t.fat).joinToString(" · ") { (k, v) -> "${k.uppercase()} " + if (k in t.unknown) "–" else "${(v / n).roundToInt()} g" } + " · homemade, no official label",
                    style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 10.dp),
                )
                TextButton({ showMath = !showMath }, contentPadding = PaddingValues(0.dp)) { Text(if (showMath) "Hide the math" else "See the math") }
                if (showMath) {
                    val num = PosterType.number.copy(fontSize = 20.sp, lineHeight = 20.sp)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        parts.forEach { p ->
                            MenuLine(
                                // The chip's own name ("Sugar"), not Health Canada's ("Sweets, sugars, granulated").
                                (if (p.food.name in Mix.CRUST_FOODS) "Pizza"
                                else rows.firstOrNull { it.food === p.food }?.label ?: if (p.food === baseFood) base else p.food.name.substringBefore(',')) +
                                    " ${shown(p.grams)} g × ${p.food.kcal100.roundToInt()}/100 g",
                                "%,d".format(p.kcal.roundToInt()), unit = "KCAL", nameStyle = MaterialTheme.typography.bodyMedium, numberStyle = num,
                            )
                        }
                        MenuLine("Whole batch, ${shown(t.grams)} g", "%,d".format(t.kcal.roundToInt()), unit = "KCAL", numberStyle = num)
                    }
                    if (rows.any { it.food.name == Mix.MIXED_BERRIES }) {
                        Text("Mixed berries = equal parts blueberry, raspberry and strawberry.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                shownName, { name = it; nameEdited = true }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "It's saved in your foods, so next time it's one tap. The grams are only for building it; you log it by the $one.",
                style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
        // The calories and Save, always in reach (board MakeBar).
        HorizontalDivider(color = c.line)
        Row(
            Modifier.fillMaxWidth().background(c.card).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val eaten = if (dishMode) ate.coerceAtMost(slices) else 1
            Column {
                Text("≈%,d KCAL".format((t.kcal / n * eaten).roundToInt()), style = PosterType.number.copy(fontSize = 26.sp, lineHeight = 28.sp))
                Text("$eaten ${if (eaten > 1) plural(one) else one}, ${shown(t.grams / n * eaten)} g", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            Button(::save, enabled = canSave, modifier = Modifier.weight(1f).height(52.dp)) { Text(if (rows.isEmpty()) "Pick what's in it" else "Add to ${meal.low}") }
        }
        }
    }
    if (preview != null) content()
    else com.mrboora.plate.ui.components.FullScreenDialog(::close) { content() }
}

/** − n + for small whole numbers. */
@Composable
private fun Stepper(value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.FilledTonalIconButton({ onChange((value - 1).coerceIn(range)) }, enabled = value > range.first, modifier = Modifier.size(36.dp)) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Remove, "Fewer", Modifier.size(18.dp))
        }
        Text("$value", style = PosterType.number.copy(fontSize = 22.sp, lineHeight = 22.sp), modifier = Modifier.padding(horizontal = 10.dp))
        androidx.compose.material3.FilledTonalIconButton({ onChange((value + 1).coerceIn(range)) }, enabled = value < range.last, modifier = Modifier.size(36.dp)) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Add, "More", Modifier.size(18.dp))
        }
    }
}

/** Change what a word was read as; "Remember" makes it this user's usual from now on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixDialog(
    word: String,
    current: String,
    usual: Boolean,
    options: List<String>,
    onDismiss: () -> Unit,
    onForget: () -> Unit,
    onPick: (String, Boolean) -> Unit,
) {
    var picked by remember { mutableStateOf(current) }
    var keep by remember { mutableStateOf(true) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (word.isNotBlank()) "\u201c$word\u201d means…" else "Change to…") },
        text = {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { o -> FilterChip(picked == o, { picked = o }, label = { Text(o) }) }
                }
                if (word.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp).clickable { keep = !keep }) {
                        androidx.compose.material3.Checkbox(keep, { keep = it })
                        Text("Remember for next time", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (usual) {
                    TextButton(onForget) { Text("Forget my usual for \u201c$word\u201d") }
                }
            }
        },
        confirmButton = { TextButton({ onPick(picked, keep) }) { Text("Use it") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/**
 * Shares what's left of the cup among the main ingredients whose amount the app worked out (not
 * ones the user set), the same way as when they're typed: stars first, then 100 · 50/50 · 40/30/30.
 */
private fun reshare(rows: MutableList<MixRow>, tpl: com.mrboora.plate.data.Templates.Template) {
    val H = com.mrboora.plate.data.HomeDish
    val open = rows.filter { it.reasoned && it.label !in H.BASE }
    if (open.isEmpty()) return
    val fixed = rows.filter { it !in open }.sumOf { (it.value ?: 0f).toDouble() }.toFloat()
    val room = (H.CUP_G - fixed).coerceAtLeast(H.CUP_G * 0.3f)
    val split = H.split(open.map { it.label }, room, tpl.leads)
    open.forEach { r -> split[r.label]?.let { r.grams = "%.0f".format(java.util.Locale.US, it) } }
}

/** What a home-cooked dish or meal is called, from what's in it. */
internal object MixNames {
    fun home(draft: com.mrboora.plate.data.MixParser.Draft, rows: List<Pair<String, String>>): String {
        val tpl = draft.template
        val parts = rows.filter { it.first !in com.mrboora.plate.data.HomeDish.BASE }.map { (label, said) -> said.ifBlank { label }.lowercase() }
        if (tpl?.id == "meal") {
            // "Rice, chicken breast, aloo & gajar": just what's in it.
            val d = parts.distinct()
            return (if (d.size < 2) d.firstOrNull() ?: "home meal" else d.dropLast(1).joinToString(", ") + " & " + d.last()).replaceFirstChar { it.uppercase() }
        }
        // "Aloo gajar sabji", "Carrot potato stew": what's in it, then the user's own word for it.
        val word = draft.word ?: tpl?.dishName?.lowercase() ?: "dish"
        return (if (word in parts) parts else parts + word).joinToString(" ").replaceFirstChar { it.uppercase() }
    }
}
