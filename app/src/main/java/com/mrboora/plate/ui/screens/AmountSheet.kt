package com.mrboora.plate.ui.screens

import com.mrboora.plate.ui.components.RaisedChip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.AmountTiles
import com.mrboora.plate.data.CountedDish
import com.mrboora.plate.data.DishRebuild
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.HomemadeAmount
import com.mrboora.plate.data.HomemadeHelp
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MilkKinds
import com.mrboora.plate.data.Packs
import com.mrboora.plate.data.Portions
import com.mrboora.plate.data.Premium
import com.mrboora.plate.data.Sources
import com.mrboora.plate.data.WaterContainers
import com.mrboora.plate.ui.components.AmountTilePicker
import com.mrboora.plate.ui.components.KindPicker
import com.mrboora.plate.ui.components.LabelBox
import com.mrboora.plate.ui.components.TilePick
import com.mrboora.plate.ui.theme.Plate
import kotlin.math.roundToInt

/** The pick's key when the counter isn't on one of the choices. */
private const val COUNT = "count"

/** A logged food being changed: "Breakfast · 8:10 AM", its meal, and Move / Remove. */
class LoggedEdit(val subtitle: String, val meal: Meal, val onMove: (Meal) -> Unit, val onRemove: () -> Unit, val onAnother: (() -> Unit)? = null,
    /** "When did you eat?" (board AteAt), and what it says now; null keeps "Move to another meal". */
    val onWhen: (() -> Unit)? = null, val whenText: String = "")

/**
 * How much you had, for every food (board AddOne, Boora's OK Dec 25): what it is and which kind, its
 * numbers as on a label, four ways to say the amount with a counter, the meal, and Add. Only the four
 * choices differ between a dal, a glass of milk, a beer, an egg, a menu item or a dish you made.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AmountSheet(
    opened: FoodItem,
    initial: Float? = null,
    onDismiss: () -> Unit,
    foodTypes: suspend (FoodItem) -> List<Pair<String, FoodItem>>? = { null },
    /** The sheet's content in place, without the sheet window: on the food page, and in screenshots. */
    inline: Boolean = false,
    /** Changing a food already logged: its meal and time, Move and Remove (board "Change a food you logged"). */
    editing: LoggedEdit? = null,
    /** A saved homemade dish: the last amount and what fits the day. */
    homemade: (suspend (FoodItem) -> HomemadeHelp)? = LocalHomemade.current,
    /** The meal it's for when that can't be changed here, said on the button. */
    meal: Meal? = null,
    /** With something on top (ghee on saag): the plain food, what to log, and how much of that. */
    onConfirmWith: ((plain: FoodItem, logged: FoodItem, amount: Float) -> Unit)? = null,
    onConfirm: (FoodItem, Float) -> Unit,
) {
    val c = Plate.colors
    val context = LocalContext.current
    /** An old dish that was just given its ingredients here (board RebuildMix), or the food as it was opened. */
    var rebuilt by remember(opened) { mutableStateOf<FoodItem?>(null) }
    val remembered = CountedDish.state.value
    // A pizza cut another way than it was saved: the slice follows. One already logged keeps its numbers.
    val food = remember(rebuilt, opened, remembered) { (rebuilt ?: opened).let { if (editing == null) CountedDish.sized(it) else it } }

    // ---- Which kind
    val kindsOf = LocalMilkKinds.current
    val milk = remember(food) { MilkKinds.isMilk(food) }
    var kinds by remember(food) { mutableStateOf<List<Pair<String, FoodItem>>?>(null) }
    // An egg's whole or white is a pair of chips; a family (milk, curd, roti) is a menu.
    var parts by remember(food) { mutableStateOf(false) }
    LaunchedEffect(food) {
        // A logged food keeps its name: only its amount changes here.
        if (editing != null) return@LaunchedEffect
        val family = kindsOf?.invoke(food)
        parts = family == null
        kinds = family ?: if (milk) null else foodTypes(food)
    }
    var kind by remember(food) { mutableIntStateOf(0) }
    val chosen = kinds?.getOrNull(kind)?.second ?: food

    // ---- The choices
    // Pack drinks other than milk keep their own glass; a milk is a milk wherever it's from.
    val pack = remember(chosen) { if (MilkKinds.isMilk(chosen)) null else Packs.find(chosen.key) }
    val home = homemade != null && HomemadeAmount.isHomemade(food)
    // A dish you made is asked about in grams and logged in servings.
    // A pizza is counted in slices, a sandwich or a shake by the piece (board CountSlices): as it's logged.
    // Also when it's changed after logging, where there's no [homemade] (2.16.16 test).
    val counted = remember(food) { CountedDish.of(food) }
    val known = remember(food, counted, remembered) { if (counted?.pizza != true) null else if (editing != null) CountedDish.wholeLogged(food) else CountedDish.whole(food) }
    // An older pizza: worked out from its name and one slice, until they say.
    val whole = known ?: remember(food, counted) { if (counted?.pizza == true && editing == null) CountedDish.guess(food) else null }
    val ordered = counted != null && CountedDish.ordered(food.name, food.brand)
    val per = if (home && counted == null) food.servingG else 1f
    val help by produceState(HomemadeHelp(), food) { if (home) value = homemade!!(food) }
    val lastAmount = LocalLastAmount.current
    val last by produceState<Float?>(null, food) { if (editing == null) value = lastAmount?.invoke(food) }
    var containers by remember { mutableStateOf(WaterContainers.load(context)) }
    val choices = remember(chosen, last, help, containers, whole) { if (counted != null) CountedDish.choices(counted, help, whole) else AmountTiles.choices(chosen, containers, last, pack, isBeerSheet(chosen), if (home) help else null) }
    var pick by remember(opened) { mutableStateOf(TilePick(choices.start)) }
    var touched by remember(opened) { mutableStateOf(false) }
    // The amount in g, ml or items: what's lit, or what was typed.
    fun amountOf(p: TilePick): Float? = choices.all.firstOrNull { it.key == p.key }.let { t -> if (t?.each != null) t.each * p.times else p.exact.toNumber() }
    var amount by remember(opened) { mutableStateOf(initial?.times(per) ?: amountOf(pick)) }
    fun choose(p: TilePick) { pick = p; amount = amountOf(p) }
    fun light(a: Float) {
        if (counted != null) return choose(choices.tiles.firstOrNull { it.each == a }?.let { TilePick(it.key) } ?: TilePick(COUNT, 1, a.clean()))
        val at = AmountTiles.match(choices.all, a, if (choices.way == AmountTiles.Way.COUNTED) Portions.MAX_COUNT else 12)
        choose(if (at != null) TilePick(at.first, at.second) else TilePick(AmountTiles.EXACT, 1, a.clean()))
    }
    LaunchedEffect(choices) {
        val a = amount
        when {
            // The choices changed under a pick (another kind, a new bowl): the same choice, else the same amount.
            touched -> if (choices.all.any { it.key == pick.key }) choose(pick) else if (a != null) light(a)
            initial != null -> light(initial * per)
            else -> choose(TilePick(choices.start))
        }
        // The whole pizza was changed to fewer slices than were picked.
        if (counted != null && initial == null && whole != null) amount?.let { if (it > whole) light(whole.toFloat()) }
    }
    // Slices eaten can't go over the whole pizza; one already logged keeps its amount.
    val most = maxOf(if (counted?.pizza == true) (whole ?: 48).toFloat() else 99f, initial ?: 0f)
    val tile = choices.all.firstOrNull { it.key == pick.key } ?: choices.tiles.last()
    val g = amount?.takeIf { it > 0f && it <= when (choices.way) { AmountTiles.Way.ITEM -> 50f; AmountTiles.Way.COUNT -> most; else -> 5000f } }

    var addingBowl by remember { mutableStateOf(false) }
    if (addingBowl) MyBowlDialog(onDismiss = { addingBowl = false }) { name, ml ->
        addingBowl = false
        // Picked straight away: the effect above lights the choice with this weight.
        AmountTiles.bowlGrams(chosen, pack, ml)?.let { touched = true; amount = it; pick = TilePick("new bowl") }
        containers = WaterContainers.addBowl(context, name, ml)
    }

    // ---- Something on top
    val addOn = remember(chosen) { if (editing == null && onConfirmWith != null) pack?.let(Packs::addOnFor) else null }
    var spoons by remember(food) { mutableIntStateOf(0) }
    val extra = if (addOn != null) addOn.servingG * spoons else 0f

    // ---- The numbers. Drinks: typed ml to the weight the per-100 g values are for (250 ml milk = 258 g).
    val logged = (g ?: 0f) / per
    val weight = Portions.weight(chosen, logged)
    fun sum(of: FoodItem.(Float) -> Float) = chosen.of(weight) + (addOn?.food?.of(extra) ?: 0f)
    fun macro(v: Float, key: Char) = if (key in chosen.unknown) "–" else (if (key in chosen.estimated) "≈" else "") + "${if (v < 10f) "%.1f".format(java.util.Locale.US, v).removeSuffix(".0") else v.roundToInt().toString()} g"
    val said = when {
        g == null -> "–"
        counted != null -> CountedDish.say(counted, g) + (whole?.let { " of $it" } ?: "")
        choices.way != AmountTiles.Way.ITEM -> "${g.clean()} ${choices.unit}"
        g == 1f -> chosen.servingLabel.ifBlank { "1 serving" }
        else -> "${g.clean()} × ${chosen.servingLabel.removePrefix("1 ").ifBlank { "serving" }}"
    } + if (addOn != null && spoons > 0) " + ${addOn.amountText(spoons.toFloat())}" else ""

    val mealPick = LocalMealPick.current?.takeIf { editing == null }
    var done by remember(food) { mutableStateOf(false) }
    // Asked once, when the pizza is opened to add; after that it's behind "Other amounts".
    var askWhole by remember(food, counted) { mutableStateOf(counted?.pizza == true && known == null && editing == null) }
    var askFrom by remember(food) { mutableStateOf(false) }
    val body: @Composable ColumnScope.() -> Unit = {
        Text(if (milk && kinds != null) "Milk" else chosen.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        sourceLine(chosen, pack?.let { listOf(it.hindi, it.english).filter(String::isNotBlank).joinToString(", ") }).takeIf { it.isNotBlank() }?.let {
            if (counted == null || editing != null) Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted)
            else Row(verticalAlignment = Alignment.CenterVertically) {
                Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.weight(1f, fill = false))
                TextButton({ askFrom = true }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Change where it's from" }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Change") }
            }
        }
        if (editing != null) Text(editing.subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted)
        kinds?.takeIf { it.size > 1 }?.let { all ->
            fun switch(i: Int) { kind = i; touched = true }
            if (parts) FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                all.forEachIndexed { i, (label, _) -> RaisedChip(kind == i, { switch(i) }, label = { Text(label) }) }
            } else KindPicker(all, kind, null, ::switch, Modifier.padding(top = 8.dp), what = if (milk) "milk" else "kind")
        }
        LabelBox(
            said, (if (chosen.isEstimate || pack != null) "≈" else "") + "%,d".format(sum { kcalFor(it) }.roundToInt()),
            listOf(
                Triple("Protein", macro(sum { proteinFor(it) }, 'p'), c.protein),
                Triple("Carbs", macro(sum { carbsFor(it) }, 'c'), c.carbs),
                Triple("Fat", macro(sum { fatFor(it) }, 'f'), c.fat),
            ),
            Modifier.padding(top = 10.dp),
        )
        if (chosen.quality == com.mrboora.plate.data.NutritionCheck.REJECTED || chosen.quality in 0..49) Text(
            "Check the label: this listing's calories don't match its protein, carbs and fat, so one of them was probably typed in wrong.",
            style = MaterialTheme.typography.bodySmall, color = c.carbs, modifier = Modifier.padding(top = 8.dp),
        )
        if (counted != null) CountPicker(
            counted, choices, pick.key, g ?: 0f, whole, most,
            onPick = { key, n -> touched = true; if (key != null) choose(TilePick(key)) else light(n) },
            onWhole = if (editing == null) ({ askWhole = true }) else null,
            modifier = Modifier.padding(top = 10.dp),
        )
        else AmountTilePicker(
            choices, tile, pick,
            onPick = { touched = true; choose(it) },
            // "Exact amount" starts from what was picked.
            onTile = { t -> touched = true; choose(TilePick(t.key, 1, if (t.each == null) (amount?.clean() ?: "") else "")) },
            onAddBowl = if (AmountTiles.bowlGrams(chosen, pack, 250) != null && !home && WaterContainers.bowls(containers).size < WaterContainers.MAX) ({ addingBowl = true }) else null,
            modifier = Modifier.padding(top = 10.dp),
        )
        val rebuild = LocalRebuild.current
        if (rebuild != null && editing == null && Premium.on.value) {
            if (rebuilt != null) QuietBox("\u2713") { Text("Ingredients saved. From now on, Nutrients counts this dish. Calories now come from the ingredients.", style = MaterialTheme.typography.bodyMedium) }
            else if (DishRebuild.needs(opened)) {
                var building by remember { mutableStateOf(false) }
                QuietBox("i") {
                    Text("Plate knows the calories for this dish, but not what's in it, so vitamins and minerals show \u201cNo info\u201d.", style = MaterialTheme.typography.bodyMedium)
                    TextButton({ building = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) { Text("Add its ingredients") }
                }
                if (building) RebuildDishScreen(opened, rebuild.search, onDismiss = { building = false }) { made -> building = false; rebuild.save(made); rebuilt = made }
            }
        }
        if (addOn != null) {
            Text("${addOn.food.name} on top", Modifier.padding(top = 10.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..3).forEach { n -> RaisedChip(spoons == n, { spoons = n }, label = { Text(if (n == 0) "None" else addOn.amountText(n.toFloat())) }) }
            }
        }
        if (mealPick != null) MealRow(mealPick, Modifier.padding(top = 8.dp))
        editing?.onWhen?.let { WhenRow(editing.whenText, it, Modifier.padding(top = 18.dp)) }
        Button(
            {
                // The sheet is still there while it slides away; a second tap must not add it twice.
                if (g != null && !done) {
                    done = !inline
                    if (addOn != null && spoons > 0) Packs.with(pack!!, weight, addOn, extra).let { onConfirmWith!!(chosen, it, (weight + extra) / Portions.gramsPerMl(it)) }
                    else onConfirm(chosen, logged)
                }
            },
            enabled = g != null, modifier = Modifier.padding(top = if (mealPick != null) 4.dp else 14.dp).fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(if (editing != null) "Save changes" else "Add" + ((mealPick?.meal ?: meal)?.let { " to ${it.low}" } ?: ""), style = MaterialTheme.typography.titleMedium) }

        // A dish you made can go to someone else (board ShareDish).
        if (home && !ordered && editing == null && food.source == FoodItem.Source.CUSTOM && Premium.on.value) {
            var sharing by remember { mutableStateOf(false) }
            OutlinedButton({ sharing = true }, Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 48.dp)) { Text("Share this dish") }
            if (sharing) ShareDishSheet(food) { sharing = false }
        }
        if (editing != null) EditLogged(editing)
        Notes(chosen, weight, ordered)
        // On its page a food says where it's from underneath; a drink, and a sheet, say it here on tap.
        if (editing == null && (!inline || choices.unit == "ml")) Sources.numbersLine(chosen)?.let { line ->
            var whereFrom by remember(food) { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Text(line, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.weight(1f, fill = false))
                if (pack == null) TextButton({ whereFrom = !whereFrom }) { Text(if (whereFrom) "Hide" else "Where from?") }
            }
            if (whereFrom) WhereFrom(chosen, Modifier.padding(top = 4.dp))
        }
    }
    if (inline) Column(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp).imePadding().padding(bottom = 14.dp), content = body)
    else ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().imePadding().padding(bottom = 14.dp), content = body)
    }
    // After the sheet, so they open on top of it.
    if (askWhole) WholePizzaSheet(whole, guessed = known == null, onDismiss = { askWhole = false }) { CountedDish.setWhole(context, food, it); askWhole = false }
    if (askFrom) WhereFromSheet(ordered, onDismiss = { askFrom = false }) { CountedDish.setOrdered(context, food, it); askFrom = false }
}

/** Under the name: a pack food's Hindi and English names, a brand, a beer's strength, or who measured it. */
private fun sourceLine(food: FoodItem, packNames: String?): String = when {
    packNames != null -> packNames
    CountedDish.ordered(food.name, food.brand) -> "Ordered \u00b7 estimate"
    HomemadeAmount.isHomemade(food) && food.source == FoodItem.Source.CUSTOM -> if (!food.recipe?.parts.isNullOrEmpty()) "Homemade \u00b7 your recipe" else "Homemade \u00b7 saved by you"
    isBeerSheet(food) -> com.mrboora.plate.data.BeerList.abvOf(food)?.let { "${com.mrboora.plate.data.BeerList.abvText(it)} beer" }.orEmpty()
    food.brand.isNotBlank() && !Sources.platesOwn(food) -> food.brand
    else -> Sources.measuredBy(food).orEmpty()
}

/** A quiet note between the amount and Add: no red, no warning. */
@Composable
private fun QuietBox(mark: String, content: @Composable ColumnScope.() -> Unit) {
    val c = Plate.colors
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.ground).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(mark, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium, color = c.muted)
        Column(Modifier.weight(1f), content = content)
    }
}

/** What the ≈ and the – mean, and the vitamins worth knowing: small print, under the button. */
@Composable
private fun Notes(food: FoodItem, weight: Float, ordered: Boolean = false) {
    @Composable fun note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted, modifier = Modifier.padding(top = 8.dp))
    when {
        ordered && CountedDish.of(food)?.pizza == true -> note("≈ Estimated from the size, crust and toppings you picked.")
        food.isEstimate && food.source == FoodItem.Source.CUSTOM -> note("≈ Worked out from your recipe.")
        food.isEstimate && food.brand == com.mrboora.plate.data.RestaurantFoods.BOWL_DISHES -> note("≈ = estimated from the dish and a typical cup.")
        food.isEstimate && food.origin == Sources.MENU && !Sources.platesOwn(food) -> note("≈ = estimated from the dish and serving size; this restaurant doesn't publish nutrition info.")
        food.isEstimate && food.origin != Sources.PACK -> note("≈ = an estimate.")
        food.estimated.isNotEmpty() && food.origin != Sources.PACK -> note("≈ = not published by the restaurant; worked out from its calories, protein and fat.")
    }
    // Premium says it your way (board Explain); everyone else keeps the one line.
    if (Premium.on.value) FoodExplained(food, weight, Modifier.padding(top = 12.dp)) else MicroLine(food, weight)
    if (food.unknown.isNotEmpty()) note("– = not published${if (food.source == FoodItem.Source.ONLINE || food.source == FoodItem.Source.SAVED) "" else " by the restaurant"}; counted as 0 in your totals.")
}

/** A logged food: another one, another meal, or out. */
@Composable
private fun EditLogged(editing: LoggedEdit) {
    val c = Plate.colors
    // The meal list opens here, under Save, instead of over it (board SmallFixes).
    var moving by remember { mutableStateOf(false) }
    if (!moving) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val half = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
            // The same food again, same amount (Design 1.2 audit, Dec 15).
            editing.onAnother?.let { another ->
                OutlinedButton(another, half, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+ Add another", color = c.ink, textAlign = TextAlign.Center) }
            }
            if (editing.onWhen == null) OutlinedButton({ moving = true }, half, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Move to another meal", color = c.ink, textAlign = TextAlign.Center) }
        }
        TextButton(editing.onRemove, Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp)) {
            Text("Remove from ${editing.meal.label.lowercase()}", color = c.over)
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Move to", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton({ moving = false }) { Text("Cancel") }
        }
        Meal.entries.filter { it != editing.meal }.forEach { m ->
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { moving = false; editing.onMove(m) }.padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
                Text(m.label, style = MaterialTheme.typography.bodyLarge)
            }
            HorizontalDivider(color = c.line)
        }
    }
}

/** The vitamins and minerals this amount gives most of, as % of a day's worth ("Vitamin C 35%"). */
@Composable
private fun MicroLine(food: FoodItem, grams: Float) {
    if (food.micros.isEmpty()) return
    val factor = if (food.perItem) grams else grams / 100f
    val top = food.micros.mapNotNull { (k, v) ->
        val m = com.mrboora.plate.data.Micro.byKey(k) ?: return@mapNotNull null
        if (m.limit) null else m to (v * factor / m.dv * 100f)
    }.filter { it.second >= 5f }.sortedByDescending { it.second }.take(4)
    if (top.isEmpty()) return
    Text(
        top.joinToString(" · ") { (m, pct) -> "${m.label} ${pct.roundToInt()}%" } + " of a day's worth",
        style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted, modifier = Modifier.padding(top = 8.dp),
    )
}
