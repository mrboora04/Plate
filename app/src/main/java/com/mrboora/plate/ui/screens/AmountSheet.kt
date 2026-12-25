package com.mrboora.plate.ui.screens

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.AmountTiles
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.HomemadeAmount
import com.mrboora.plate.data.HomemadeHelp
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Micro
import com.mrboora.plate.data.MilkKinds
import com.mrboora.plate.data.NutritionCheck
import com.mrboora.plate.data.PackFood
import com.mrboora.plate.data.Packs
import com.mrboora.plate.data.Portions
import com.mrboora.plate.data.RestaurantFoods
import com.mrboora.plate.data.Sources
import com.mrboora.plate.data.WaterContainers
import com.mrboora.plate.ui.components.MilkKindPicker
import com.mrboora.plate.ui.components.OtherMeasures
import com.mrboora.plate.ui.components.raised
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * How much of a food: one pop-up for every food (board NextAmount, Boora's OK Dec 25). The calories
 * with − and + beside the amount, the share of the day's protein, carbs and fat, four usual amounts,
 * and what's left of the day after it.
 */

/** Calories left today before this food; null leaves the line out. */
val LocalDayLeft = compositionLocalOf<Float?> { null }

/** A logged food being changed: "Breakfast · 8:10 AM", its meal, and Move / Remove. */
class LoggedEdit(val subtitle: String, val meal: Meal, val onMove: (Meal) -> Unit, val onRemove: () -> Unit, val onAnother: (() -> Unit)? = null)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AmountSheet(
    food: FoodItem,
    /** The amount to start from, in the food's own unit; null is the usual one. */
    initial: Float? = null,
    onDismiss: () -> Unit,
    foodTypes: suspend (FoodItem) -> List<Pair<String, FoodItem>>? = { null },
    /** Screenshots: draw the content in place, without the sheet window. */
    inline: Boolean = false,
    /** Changing a food already logged: its meal and time, Move and Remove (board "Change a food you logged"). */
    editing: LoggedEdit? = null,
    /** A saved homemade dish: the last amount and what fits the day. */
    homemade: (suspend (FoodItem) -> HomemadeHelp)? = LocalHomemade.current,
    /** Goes on top of it by the spoon: ghee on a roti. */
    addOn: PackFood? = null,
    /** "Change what's in it", for a dish with parts. */
    onChange: (() -> Unit)? = null,
    onConfirm: (FoodItem, Float) -> Unit,
) {
    val c = Plate.colors
    val context = LocalContext.current
    val milk = remember(food) { MilkKinds.isMilk(food) }
    val milkKinds = LocalMilkKinds.current
    // Some foods come in kinds: which milk; an egg, whole or white.
    val types by produceState<List<Pair<String, FoodItem>>?>(null, food) { value = if (milk) milkKinds?.invoke(food) else foodTypes(food) }
    var type by remember(food) { mutableIntStateOf(0) }
    val chosen = types?.getOrNull(type)?.second ?: food

    val isHomemade = remember(food) { homemade != null && HomemadeAmount.isHomemade(food) }
    /** A homemade dish is logged in servings and shown in grams; everything else is shown as logged. */
    val per = if (isHomemade) food.servingG else 1f
    val help by produceState<HomemadeHelp?>(null, food) { value = if (isHomemade) homemade!!(food) else null }
    val lastAmount = LocalLastAmount.current
    val last by produceState<Float?>(null, food) {
        value = if (editing == null && !food.perItem && Portions.bowl(food) != null) lastAmount?.invoke(food)?.takeIf { it > 0f } else null
    }

    var bowlsSaved by remember { mutableIntStateOf(0) }
    val mine = remember(bowlsSaved) { WaterContainers.load(context) }
    // The size that's nearest the amount it opens with: a large egg opens as large.
    var size by remember(food) {
        mutableIntStateOf(Portions.picks(food)?.takeIf { !Portions.spoonFood(food) }?.let { ps ->
            val at = initial ?: Portions.usual(food).second
            ps.indices.firstOrNull { abs(ps[it].each - at) < 0.5f } ?: Portions.nearest(ps, at).first
        } ?: 1)
    }
    val choices = remember(chosen, size, mine, help) { AmountTiles.of(chosen, size, mine, help) }
    val start = initial?.times(per) ?: help?.lastGrams ?: last ?: remember(food) { usualAmount(food, choices, isHomemade) }
    /** What's in the box: grams, ml, or how many. Null until it's changed here. */
    var typed by remember(food) { mutableStateOf<String?>(null) }
    val inBox = if (choices.counted) choices.one!! else 1f
    val text = typed ?: (start / inBox).clean()
    val amount = (text.toNumber() ?: 0f) * inBox
    val most = if (food.perItem && !isHomemade) 50f else 5000f
    val ok = amount > 0f && amount <= most
    fun set(to: Float) { typed = (to.coerceIn(0f, most) / inBox).clean() }

    var addingBowl by remember { mutableStateOf(false) }
    if (addingBowl) MyBowlDialog(onDismiss = { addingBowl = false }) { name, ml ->
        val saved = WaterContainers.addBowl(context, name, ml)
        bowlsSaved++
        addingBowl = false
        // Picked straight away.
        Portions.myBowls(chosen, saved).firstOrNull { it.name == name }?.let { set(it.grams) }
    }

    var spoons by remember(food) { mutableIntStateOf(0) }
    val extra = if (addOn != null) addOn.servingG * spoons else 0f
    // Drinks: typed ml → the weight the per-100 g values are for (250 ml milk = 258 g).
    val weight = Portions.weight(chosen, (if (ok) amount else 0f) / per)
    fun sum(of: FoodItem.(Float) -> Float) = chosen.of(weight) + (addOn?.food?.of(extra) ?: 0f)
    val kcal = sum { kcalFor(it) }
    var sent by remember(food) { mutableStateOf(false) }
    fun confirm() {
        // The pop-up is still there while it slides away; a second tap must not add it twice.
        if (sent || !ok) return
        sent = true
        val pack = Packs.find(chosen.key)
        if (addOn != null && pack != null && spoons > 0) {
            val both = Packs.with(pack, weight, addOn, extra)
            onConfirm(both, (weight + extra) / Portions.gramsPerMl(both))
        } else onConfirm(chosen, amount / per)
    }

    val big = LocalDensity.current.fontScale > 1.25f
    val content: @Composable () -> Unit = {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().imePadding().padding(bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    // Takes the first focus, so the keyboard doesn't open by itself.
                    Text(if (milk && types != null) "Milk" else chosen.name, Modifier.focusTarget(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val brand = food.brand.takeIf { it.isNotBlank() && !milk && !isHomemade && food.origin != Sources.PACK && !Sources.platesOwn(food) }
                    Text(
                        if (!ok) "Pick an amount" else listOfNotNull(brand, choices.sayAll(amount)).joinToString(" · ") + if (typed == null && last != null && last == start) ", same as last time" else "",
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = c.muted,
                    )
                    // What a local name means: "सरसों का साग, Mustard greens".
                    if (!milk) Packs.find(chosen.key)?.let { p -> listOf(p.hindi, p.english).filter { it.isNotBlank() && !it.equals(chosen.name, true) }.joinToString(", ") }?.ifEmpty { null }
                        ?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted) }
                    if (editing != null) Text(editing.subtitle, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(c.ground).clickable(role = Role.Button, onClick = onDismiss).semantics { contentDescription = "Close" },
                    contentAlignment = Alignment.Center,
                ) { Text("\u00d7", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge, color = c.muted) }
            }
            if (milk && types != null) MilkKindPicker(
                types!!, type, if (chosen.source == FoodItem.Source.CUSTOM) "the label" else Sources.measuredBy(chosen), onKind = { type = it }, modifier = Modifier.padding(top = 8.dp),
            )

            Column(Modifier.padding(top = 12.dp).fillMaxWidth().border(2.dp, c.ink, RoundedCornerShape(20.dp)).padding(14.dp)) {
                val number: @Composable (Modifier) -> Unit = { m ->
                    Row(m) {
                        Text("${if (chosen.isEstimate) "≈" else ""}${"%,d".format(kcal.roundToInt())}", Modifier.alignByBaseline(), style = PosterType.title, maxLines = 1)
                        Text("kcal", Modifier.alignByBaseline().padding(start = 4.dp), style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                val stepper: @Composable () -> Unit = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StepButton("−", amount > 0f) { set(amount - choices.step) }
                        AmountBox(text, if (choices.counted) AmountTiles.many(choices.word!!, amount / inBox) else choices.unit.ifEmpty { "×" }, wrong = typed != null && !ok) { typed = it }
                        StepButton("+", amount < most) { set(amount + choices.step) }
                    }
                }
                if (big) { number(Modifier); Spacer(Modifier.height(10.dp)); stepper() }
                else Row(verticalAlignment = Alignment.CenterVertically) { number(Modifier.weight(1f)); stepper() }
                MacroBars(sum { proteinFor(it) }, sum { carbsFor(it) }, sum { fatFor(it) }, Modifier.padding(top = 14.dp), chosen.unknown, chosen.estimated)
            }

            // One lit choice, even when two weigh the same.
            val lit = choices.tiles.indexOfFirst { abs(it.each - amount) < 0.05f }
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val across = if (big) 2 else if (choices.tiles.size == 5 || choices.tiles.size == 6) 3 else 4
                choices.tiles.withIndex().chunked(across).forEach { line ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEach { (i, t) -> AmountChip(t.name, t.sub, i == lit, Modifier.weight(1f)) { set(t.each) } }
                        repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            // Changing the size or the kind keeps how many there are.
            if (choices.sizes.isNotEmpty()) Switch(choices.sizes.map { it.label }, size) { i ->
                val many = amount / choices.one!!
                size = i
                typed = (if (choices.counted) many else many * choices.sizes[i].each).clean()
            }
            if (!milk) types?.takeIf { it.size > 1 }?.let { ts ->
                Switch(ts.map { it.first }, type) { i ->
                    val many = choices.one?.let { amount / it }
                    type = i
                    AmountTiles.of(ts[i].second, size, mine).let { new -> if (many != null && new.one != null) typed = (if (new.counted) many else many * new.one).clean() }
                }
            }
            if (addOn != null) {
                Text("${addOn.food.name} on top", Modifier.padding(top = 14.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (0..3).forEach { n -> PlaceChip(if (n == 0) "None" else addOn.amountText(n.toFloat()), spoons == n, Role.RadioButton) { spoons = n } }
                }
            }
            // Foods you scoop or weigh: spoons, your hand and your other bowls, folded away.
            if (!food.perItem && !Portions.isDrink(chosen) && Portions.picks(chosen) == null) {
                val (bowls, kitchen, hand) = remember(chosen, choices, mine) { AmountTiles.others(chosen, choices.tiles, mine) }
                OtherMeasures(
                    bowls, kitchen, hand, amount, { set(it.each) },
                    addBowl = if (Portions.bowl(chosen) != null && WaterContainers.bowls(mine).size < WaterContainers.MAX) "+ My bowl" else null,
                    onAddBowl = { addingBowl = true }, modifier = Modifier.padding(top = 12.dp),
                )
            }
            if (food.quality == NutritionCheck.REJECTED || food.quality in 0..49) Text(
                "Check the label: this listing's calories don't match its protein, carbs and fat, so one of them was probably typed in wrong.",
                style = MaterialTheme.typography.bodySmall, color = c.carbs, modifier = Modifier.padding(top = 8.dp),
            )

            val pick = LocalMealPick.current?.takeIf { editing == null }
            val left = LocalDayLeft.current?.let { (it - kcal).roundToInt() }
            if (left != null || pick?.onPick != null) Row(Modifier.padding(top = 10.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (left == null) "" else if (left >= 0) "%,d kcal left after this".format(left) else "%,d kcal over after this".format(-left),
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.muted,
                )
                pick?.onPick?.let { change ->
                    val touch = remember { MutableInteractionSource() }
                    Box(
                        Modifier.heightIn(min = 47.dp).raised(false, RoundedCornerShape(14.dp), touch)
                            .clickable(touch, LocalIndication.current, onClickLabel = "Change the meal", role = Role.Button) { change(Meal.entries[(pick.meal.ordinal + 1) % Meal.entries.size]) }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("${pick.meal.label} \u21c5", Modifier.semantics { contentDescription = pick.meal.label }, style = MaterialTheme.typography.titleSmall) }
                }
            }
            Button(::confirm, Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 56.dp), enabled = ok) {
                Text(if (editing != null) "Save changes" else if (pick != null) "Add to ${pick.meal.low}" else "Add", style = MaterialTheme.typography.titleMedium)
            }
            if (editing != null) EditActions(editing)
            WhereNumbers(chosen, weight, isHomemade)
            if (onChange != null) TextButton(onChange, Modifier.fillMaxWidth()) { Text("Change what's in it") }
        }
    }
    if (inline) Column(Modifier.background(c.card).padding(top = 16.dp)) { content() }
    else ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink, dragHandle = null) { Column(Modifier.padding(top = 18.dp)) { content() } }
}

/** What it opens on: what the row said, else the usual serving. */
private fun usualAmount(food: FoodItem, choices: AmountTiles.Choices, homemade: Boolean): Float = when {
    homemade -> food.servingG
    food.perItem -> 1f
    Portions.picks(food) != null -> Portions.usual(food).second
    Portions.isDrink(food) && food.origin != Sources.PACK -> Portions.pack(food)?.second ?: choices.one ?: 250f
    food.origin != Sources.PACK && Portions.bowl(food) != null -> choices.one ?: Portions.servingAmount(food)
    else -> Portions.servingAmount(food)
}

/** Protein, carbs and fat: a bar for the share of the day's goal, the grams under it. */
@Composable
internal fun MacroBars(protein: Float, carbs: Float, fat: Float, modifier: Modifier = Modifier, unknown: String = "", estimated: String = "") {
    val c = Plate.colors
    val goals = LocalDayGoals.current
    @Composable
    fun bar(name: String, key: Char, grams: Float, goal: Int?, colour: Color, m: Modifier) = Column(m) {
        Text(name, style = MaterialTheme.typography.bodySmall)
        Box(Modifier.padding(top = 5.dp, bottom = 4.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(c.track)) {
            if (key !in unknown && goal != null && goal > 0) Box(Modifier.fillMaxWidth((grams / goal).coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(colour))
        }
        Text(if (key in unknown) "Not published" else "${if (key in estimated) "≈" else ""}${if (grams in 0.05f..9.95f) "%.1f".format(java.util.Locale.US, grams).removeSuffix(".0") else "${grams.roundToInt()}"} g", style = MaterialTheme.typography.bodySmall, color = c.muted)
    }
    // Three across, or one under the other when large text wouldn't fit.
    if (LocalDensity.current.fontScale > 1.25f) Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        bar("Protein", 'p', protein, goals?.proteinG, c.protein, Modifier.fillMaxWidth())
        bar("Carbs", 'c', carbs, goals?.carbsG, c.carbs, Modifier.fillMaxWidth())
        bar("Fat", 'f', fat, goals?.fatG, c.fat, Modifier.fillMaxWidth())
    } else Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        bar("Protein", 'p', protein, goals?.proteinG, c.protein, Modifier.weight(1f))
        bar("Carbs", 'c', carbs, goals?.carbsG, c.carbs, Modifier.weight(1f))
        bar("Fat", 'f', fat, goals?.fatG, c.fat, Modifier.weight(1f))
    }
}

/** The number itself, tapped to type it, with its unit. */
@Composable
private fun AmountBox(text: String, unit: String, wrong: Boolean, onText: (String) -> Unit) {
    val c = Plate.colors
    Row(
        Modifier.heightIn(min = 46.dp).border(2.dp, if (wrong) c.over else c.ink, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicTextField(
            text, { v -> onText(v.filter { it.isDigit() || it == '.' || it == ',' }.take(6)) }, singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(color = c.ink, textAlign = TextAlign.End),
            cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.width((46 * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)).dp).semantics {
                contentDescription = when (unit) { "g" -> "Amount in grams"; "ml" -> "Amount in ml"; else -> "How many" }
            },
        )
        Text(unit, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
    }
}

@Composable
private fun StepButton(sign: String, enabled: Boolean, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier.size(46.dp, 49.dp).alpha(if (enabled) 1f else 0.35f).raised(false, CircleShape, touch)
            .clickable(touch, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (sign == "+") "More" else "Less" },
        contentAlignment = Alignment.Center,
    ) { Text(sign, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge, color = Plate.colors.accent, fontWeight = FontWeight.Bold) }
}

@Composable
private fun AmountChip(name: String, sub: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val touch = remember(name) { MutableInteractionSource() }
    Column(
        modifier.fillMaxHeight().heightIn(min = 57.dp).raised(on, RoundedCornerShape(14.dp), touch)
            .selectable(on, touch, LocalIndication.current, role = Role.RadioButton, onClick = onClick).padding(horizontal = 3.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(name, style = MaterialTheme.typography.labelLarge, color = Plate.colors.ink, textAlign = TextAlign.Center)
        if (sub != name) Text(sub, style = MaterialTheme.typography.labelSmall, color = Plate.colors.muted, textAlign = TextAlign.Center)
    }
}

/** Small, Regular, Large; Whole, White. */
@Composable
private fun Switch(names: List<String>, at: Int, onPick: (Int) -> Unit) {
    val c = Plate.colors
    Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.ground).padding(4.dp)) {
        names.forEachIndexed { i, n ->
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(if (i == at) c.line else c.ground).selectable(i == at, role = Role.RadioButton) { onPick(i) },
                contentAlignment = Alignment.Center,
            ) { Text(n, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
        }
    }
}

/** One line on where the numbers come from; tapped, the rest of it and the vitamins. */
@Composable
private fun WhereNumbers(food: FoodItem, weight: Float, homemade: Boolean) {
    val c = Plate.colors
    var open by remember(food) { mutableStateOf(false) }
    val line = if (homemade) "Worked out from your recipe." else Sources.numbersLine(food) ?: "Where the numbers come from"
    Box(
        Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 44.dp).clickable(onClickLabel = if (open) "Hide" else "Show more", role = Role.Button) { open = !open },
        contentAlignment = Alignment.Center,
    ) { Text("$line ${if (open) "\u2304" else "\u203a"}", Modifier.semantics { contentDescription = line }, style = MaterialTheme.typography.bodySmall, color = c.muted, textAlign = TextAlign.Center) }
    if (!open) return
    @Composable fun note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp))
    if (!homemade) WhereFrom(food)
    if (food.isEstimate && food.origin == Sources.PACK) note("Yours may differ. It changes from home to home.")
    else if (food.isEstimate && food.source != FoodItem.Source.CUSTOM) note(
        if (food.brand == RestaurantFoods.BOWL_DISHES) "≈ = estimated from the dish and a typical cup."
        else "≈ = estimated from the dish and serving size; this restaurant doesn't publish nutrition info.",
    ) else if (!food.isEstimate && food.estimated.isNotEmpty()) note("≈ = not published by the restaurant; worked out from its calories, protein and fat.")
    if (food.unknown.isNotEmpty()) note("Anything not published${if (food.source == FoodItem.Source.ONLINE) "" else " by the restaurant"} counts as 0 in your totals.")
    MicroLine(food, weight)
}

/** The vitamins and minerals this amount gives most of, as % of a day's worth ("Vitamin C 35%"). */
@Composable
private fun MicroLine(food: FoodItem, grams: Float) {
    if (food.micros.isEmpty()) return
    val factor = if (food.perItem) grams else grams / 100f
    val top = food.micros.mapNotNull { (k, v) ->
        val m = Micro.byKey(k) ?: return@mapNotNull null
        if (m.limit) null else m to (v * factor / m.dv * 100f)
    }.filter { it.second >= 5f }.sortedByDescending { it.second }.take(4)
    if (top.isEmpty()) return
    Text(
        (if (food.origin == Sources.PACK) "Rough estimate: " else "") + top.joinToString(" · ") { (m, pct) -> "${m.label} ${pct.roundToInt()}%" } + " of a day's worth",
        style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted, modifier = Modifier.padding(top = 6.dp),
    )
}

/** Under Save, for a food already logged: another, another meal, or off the day. */
@Composable
private fun EditActions(editing: LoggedEdit) {
    val c = Plate.colors
    // The meal list opens here, under Save, instead of over it (board SmallFixes).
    var moving by remember { mutableStateOf(false) }
    if (!moving) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val half = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
            // The same food again, same amount (Design 1.2 audit, Dec 15).
            editing.onAnother?.let { another -> OutlinedButton(another, half, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+ Add another", color = c.ink, textAlign = TextAlign.Center) } }
            OutlinedButton({ moving = true }, half, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Move to another meal", color = c.ink, textAlign = TextAlign.Center) }
        }
        TextButton(editing.onRemove, Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp)) { Text("Remove from ${editing.meal.label.lowercase()}", color = c.over) }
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
