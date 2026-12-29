package com.mrboora.plate.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodsIDontEat
import com.mrboora.plate.data.Micro
import com.mrboora.plate.data.Multivitamin
import com.mrboora.plate.data.NutrientGoals
import com.mrboora.plate.data.NutrientsDay
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType

/** What the Nutrients card needs from the app. */
class NutrientHooks(
    val range: suspend (Int, NutrientGoals) -> NutrientsDay.Range,
    val tip: suspend (Micro, NutrientsDay.Today, Float, NutrientGoals) -> NutrientsDay.Tip?,
    val onAddTip: (NutrientsDay.Tip) -> Unit,
    /** Takes back a tip added since the given time. */
    val onUndoTip: (NutrientsDay.Tip, Long) -> Unit = { _, _ -> },
    /** What the multivitamin adds on the day shown (empty when not added or not yet counting). */
    val multiToday: Map<String, Float> = emptyMap(),
    val multiOn: Boolean = false,
    val onMulti: (Boolean) -> Unit = {},
    /** What's on the bottle, whether the person changed it, and saving a change (board OwnVitamin). */
    val bottle: Map<String, Float> = emptyMap(),
    val ownBottle: Boolean = false,
    val onBottle: (Map<String, Float>) -> Unit = {},
    val age: Int = 30,
    val avoid: Set<String> = emptySet(),
    val hour: () -> Int = { java.time.LocalTime.now().hour },
)

/** True when Today's Nutrients tab has something to say: the blue dot. */
fun nutrientsLow(entries: List<FoodEntry>, isToday: Boolean, goals: NutrientGoals, hooks: NutrientHooks): Boolean {
    val t = NutrientsDay.today(entries, hooks.multiToday)
    return isToday && NutrientsDay.state(t, true, hooks.hour()) == NutrientsDay.State.NORMAL && NutrientsDay.lowest(t, goals, isVeg(hooks.avoid)).isNotEmpty()
}

private fun isVeg(avoid: Set<String>) = "vegetarian" in avoid || "vegan" in avoid

/** A tip added from the card: what it was, and when. */
private class AddedTip(val tip: NutrientsDay.Tip, val at: Long)

/**
 * Nutrients on Today, in its own tab beside Meals (board NutriClear, Boora's OK Dec 23; premium).
 * The lowest up to three as tabs; for the one picked, how much so far, a bar with what the tip
 * would add in stripes, and one tap to add it. Salt, sugar or saturated fat only when near a day's
 * worth. Early in the day (before 2 meals and 6 PM) gaps wait; under 60% known, gaps and tips wait.
 * Everything else is in the "All" pop-up. Foods I don't eat is set in Profile.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NutrientsCard(
    entries: List<FoodEntry>, isToday: Boolean, kcalLeft: Float, goals: NutrientGoals, hooks: NutrientHooks,
    modifier: Modifier = Modifier,
) {
    val c = Plate.colors
    val t = remember(entries, hooks.multiToday) { NutrientsDay.today(entries, hooks.multiToday) }
    val hour = remember(entries) { hooks.hour() }
    val state = NutrientsDay.state(t, isToday, hour)
    val normal = state == NutrientsDay.State.NORMAL
    // Kept while the card is open, so adding a food doesn't shuffle the tabs under your finger.
    val lows = remember(normal, isToday, entries.firstOrNull()?.day, goals) { if (normal) NutrientsDay.lowest(t, goals, isVeg(hooks.avoid)) else emptyList() }
    var picked by remember(lows) { mutableStateOf(lows.firstOrNull()) }
    val added = remember(lows) { androidx.compose.runtime.mutableStateMapOf<String, AddedTip>() }
    var all by rememberSaveable { mutableStateOf(false) }
    // A food added for one nutrient counts for every tab it helps.
    val done = picked?.let { m -> added.values.firstOrNull { (it.tip.food.micros[m.key] ?: 0f) > 0f } }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card)
            .border(2.dp, if (lows.isEmpty()) c.line else c.accent, RoundedCornerShape(24.dp))
            .padding(16.dp),
    ) {
        Header(
            when {
                lows.isEmpty() -> "Nutrients"
                done != null -> "Added"
                isToday -> "Running low"
                else -> "Lowest that day"
            },
        )
        picked?.let { m ->
            if (isToday) Text("Pick one. See what would fill it.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                lows.forEach { l ->
                    val on = l == m
                    Text(
                        NutrientsDay.name(l), maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge, color = if (on) c.card else c.ink,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (on) c.ink else c.card).border(1.dp, if (on) c.ink else c.line, RoundedCornerShape(14.dp))
                            .selectable(on, role = Role.Tab) { picked = l }.padding(horizontal = 8.dp).wrapContentHeight(),
                    )
                }
            }
            PickedNutrient(m, t, isToday, kcalLeft, goals, hooks, done, onAdded = { tip -> added[tip.food.key] = AddedTip(tip, System.currentTimeMillis()); hooks.onAddTip(tip) }) {
                added.remove(it.tip.food.key); hooks.onUndoTip(it.tip, it.at)
            }
        }
        if (normal && lows.isEmpty()) Text(
            if (NutrientsDay.SHOWN.all { t.knownShare(it) >= NutrientsDay.MIN_NUTRIENT_KNOWN }) "Nothing is running low today."
            else "Not enough info yet to pick your lowest. The full list has what's known.",
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp),
        )
        if (normal) NutrientsDay.nearLimits(t, goals).forEach { (m, p) ->
            Column(Modifier.padding(top = 10.dp).semantics(mergeDescendants = true) {}) {
                Text(NutrientsDay.name(m), style = MaterialTheme.typography.titleMedium)
                Text(NutrientsDay.worth(p) + if (isToday) " so far" else "", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
        }
        NutrientsDay.message(state)?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 10.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                NutrientsDay.coverage(t, isToday, early = state == NutrientsDay.State.EARLY).orEmpty(),
                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.muted,
            )
            TextButton({ all = true }, Modifier.heightIn(min = 48.dp)) { Text("All ${NutrientsDay.SHOWN.size + NutrientsDay.LIMITS.size}") }
        }
    }
    if (all) ProfileSheet("All ${NutrientsDay.SHOWN.size + NutrientsDay.LIMITS.size} nutrients", { all = false }) {
        AllNutrients(t, entries.size, isToday, goals, hooks)
    }
}

/** The picked nutrient: how much so far, the bar, and the food that would help most. */
@Composable
private fun PickedNutrient(
    m: Micro, t: NutrientsDay.Today, isToday: Boolean, kcalLeft: Float, goals: NutrientGoals, hooks: NutrientHooks,
    done: AddedTip?, onAdded: (NutrientsDay.Tip) -> Unit, onUndo: (AddedTip) -> Unit,
) {
    val c = Plate.colors
    val still = com.mrboora.plate.ui.components.reduceMotion()
    val have = t.totals[m.key] ?: 0f
    val goal = goals.target(m)
    val found = produceState<NutrientsDay.Tip?>(null, m, isToday, have, hooks.avoid, done == null) {
        value = null
        value = if (isToday && done == null) hooks.tip(m, t, kcalLeft, goals) else null
    }.value
    val tip = done?.tip ?: found
    val adds = tip?.let { Micro.forAmount(it.food, it.amount)[m.key] } ?: 0f
    Row(Modifier.padding(top = 12.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(NutrientsDay.number(have), style = PosterType.hero.copy(fontSize = 44.sp, lineHeight = 44.sp))
        Text(
            "of ${NutrientsDay.number(goal)} ${m.unit} " + (if (m == Micro.VIT_D) "from food only" else if (isToday) "today" else "that day"),
            Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodyLarge, color = c.muted,
        )
    }
    // The blue part grows over the stripes once it's added.
    val part by animateFloatAsState((have / goal).coerceIn(0f, 1f), tween(if (still) 0 else 500), label = "nutrient")
    val stripes = if (done == null) (adds / goal).coerceAtLeast(0f) else 0f
    androidx.compose.foundation.Canvas(Modifier.padding(top = 8.dp).fillMaxWidth().height(22.dp).clip(RoundedCornerShape(11.dp)).background(c.track)) {
        val x = part * size.width
        val w = (stripes * size.width).coerceAtMost(size.width - x)
        if (w > 0f) {
            drawRect(c.water.copy(alpha = 0.3f), Offset(x, 0f), Size(w, size.height))
            clipRect(x, 0f, x + w, size.height) {
                val gap = 10.dp.toPx()
                var s = x - size.height
                while (s < x + w) { drawLine(c.water, Offset(s, size.height), Offset(s + size.height, 0f), 4.dp.toPx()); s += gap }
            }
        }
        drawRect(c.water, Offset.Zero, Size(x, size.height))
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (have >= goal) "Enough for ${if (isToday) "today" else "that day"}" else "Still to go: ${NutrientsDay.number(goal - have)} ${m.unit}",
            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.muted,
        )
        if (stripes > 0f) Text("Striped: what this adds", style = MaterialTheme.typography.bodySmall, color = c.muted)
    }
    if (tip == null) return
    Text(if (done == null) "Try ${tip.label}" else tip.label.replaceFirstChar { it.uppercase() } + " added", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
    val kcal = tip.food.kcalFor(com.mrboora.plate.data.Portions.weight(tip.food, tip.amount)).roundToInt()
    val size = if (tip.food.perItem) "" else "${tip.amount.roundToInt()} ${if (com.mrboora.plate.data.Portions.isDrink(tip.food)) "ml" else "g"}, "
    Text("$size$kcal kcal" + if (hooks.age < com.mrboora.plate.data.Nutrition.ADULT) "" else ", fits your day", style = MaterialTheme.typography.bodyMedium, color = c.muted)
    val turn by animateFloatAsState(if (done != null) 1f else 0f, tween(if (still) 0 else 320), label = "tick")
    val fill by androidx.compose.animation.animateColorAsState(if (done != null) c.good else c.accent, tween(if (still) 0 else 220), label = "fill")
    androidx.compose.material3.Button(
        { if (done != null) onUndo(done) else onAdded(tip) },
        Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 52.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = fill, contentColor = if (done != null) c.card else c.onAccent),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, null, Modifier.graphicsLayer { alpha = (1f - turn * 2f).coerceAtLeast(0f); rotationZ = 90f * turn })
            Icon(Icons.Rounded.Check, null, Modifier.graphicsLayer { val k = (turn * 2f - 1f).coerceAtLeast(0f); alpha = k; scaleX = 0.5f + 0.5f * k; scaleY = 0.5f + 0.5f * k })
        }
        Spacer(Modifier.width(8.dp))
        Text(if (done != null) "Added. Undo" else "Add, +${NutrientsDay.number(adds)} ${m.unit}")
    }
}

/** The "All" pop-up: today, 7 or 30 days for every nutrient, and the multivitamin. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AllNutrients(t: NutrientsDay.Today, rows: Int, isToday: Boolean, goals: NutrientGoals, hooks: NutrientHooks) {
    val c = Plate.colors
    var range by rememberSaveable { mutableStateOf(0) }
    var bottle by rememberSaveable { mutableStateOf(false) }
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(if (isToday) "Today" else "This day", "7 days", "30 days").forEachIndexed { i, label ->
            FilterChip(range == i, { range = i }, { Text(label) }, Modifier.heightIn(min = 48.dp))
        }
    }
    val days = listOf(0, 7, 30)[range]
    val r = produceState<NutrientsDay.Range?>(null, range, rows, goals, hooks.multiToday) {
        value = if (days == 0) null else hooks.range(days, goals)
    }.value
    if (range > 0) Text(
        listOf("", "From your food this week", "From your food this month")[range],
        style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 4.dp),
    )
    when {
        days > 0 && r == null -> Spacer(Modifier.heightIn(min = 48.dp))
        days > 0 && r != null && r.days < NutrientsDay.MIN_RANGE_DAYS ->
            Text(NutrientsDay.FEW_DAYS, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 10.dp))
        else -> {
            fun known(m: Micro) = if (days == 0) m.key in t.known else (r?.daysFor(m) ?: 0) > 0
            fun needWords(m: Micro) = if (days == 0) NutrientsDay.valueAll(m, t, goals)
                else r?.let { "Enough on ${NutrientsDay.ofDays(it.enough[m] ?: 0, it.daysFor(m))}" } ?: ""
            fun limitWords(m: Micro) = if (days == 0) NutrientsDay.value(m, t, goals)
                else r?.let { "More than a day's worth on ${NutrientsDay.ofDays(it.over[m] ?: 0, it.daysFor(m))}" } ?: ""
            Section("Get enough")
            NutrientsDay.SHOWN.filter(::known).forEach { m -> Line(NutrientsDay.name(m), goals.targetLine(m), needWords(m)) }
            val limits = NutrientsDay.LIMITS.filter(::known)
            if (limits.isNotEmpty()) Section("Keep under")
            limits.forEach { m -> Line(NutrientsDay.name(m), goals.targetLine(m), limitWords(m)) }
            NutrientsDay.noInfoLine((NutrientsDay.SHOWN + NutrientsDay.LIMITS).filterNot(::known))?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    Option("Multivitamin", if (hooks.multiOn) Multivitamin.onLine(hooks.ownBottle) else Multivitamin.ADD_LINE, if (hooks.multiOn) "Remove" else "Add") {
        hooks.onMulti(!hooks.multiOn)
    }
    if (hooks.multiOn && hooks.bottle.isNotEmpty()) TextButton({ bottle = true }, Modifier.heightIn(min = 48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
        Text(if (hooks.ownBottle) "Change your bottle" else "Not your bottle?")
    }
    Text(
        NutrientsDay.footer(if (days == 0) 0 else r?.estimated ?: 0, goals),
        style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp),
    )
    if (bottle) ProfileSheet("Your multivitamin", { bottle = false }) {
        BottleForm(hooks.bottle, hooks.age) { hooks.onBottle(it); bottle = false }
    }
}

/** What's on the person's own bottle (board OwnVitamin): amounts as printed, folic acid included. */
@Composable
internal fun BottleForm(start: Map<String, Float>, age: Int, onSave: (Map<String, Float>) -> Unit) {
    val c = Plate.colors
    val texts = remember { androidx.compose.runtime.mutableStateMapOf(*Multivitamin.FIELDS.map { it to Multivitamin.printed(it, start[it.key] ?: 0f).tidy() }.toTypedArray()) }
    fun amount(m: Micro) = (texts[m]?.toNumber() ?: 0f).coerceIn(0f, 100_000f)
    Text("We've filled in a common adult one. Change what's different on your bottle. If something isn't listed on it, set it to 0.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().border(2.dp, c.ink, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 4.dp)) {
        Multivitamin.FIELDS.forEachIndexed { i, m ->
            if (i > 0) androidx.compose.material3.HorizontalDivider(color = c.line)
            val name = Multivitamin.label(m)
            val step = Multivitamin.step(m)
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodyLarge)
                    if (m == Micro.VIT_D) Text("%,d IU".format((amount(m) * 40).roundToInt()), style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                androidx.compose.material3.FilledTonalIconButton({ texts[m] = (amount(m) - step).coerceAtLeast(0f).tidy() }, Modifier.size(48.dp)) { Icon(Icons.Rounded.Remove, "Less $name") }
                androidx.compose.foundation.text.BasicTextField(
                    texts[m].orEmpty(), { v -> texts[m] = v.filter { it.isDigit() || it == '.' || it == ',' }.take(7) },
                    Modifier.padding(horizontal = 6.dp).width(64.dp).border(1.dp, c.muted, RoundedCornerShape(10.dp)).padding(vertical = 11.dp)
                        .semantics { contentDescription = "$name, ${m.unit}" },
                    singleLine = true, cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                )
                Text(m.unit, Modifier.width(26.dp), style = MaterialTheme.typography.bodySmall, color = c.muted)
                androidx.compose.material3.FilledTonalIconButton({ texts[m] = (amount(m) + step).tidy() }, Modifier.size(48.dp)) { Icon(Icons.Rounded.Add, "More $name") }
            }
        }
    }
    Multivitamin.warning(Multivitamin.FIELDS.associateWith(::amount), age)?.let {
        Text(it, Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.track).padding(14.dp), style = MaterialTheme.typography.bodyMedium)
    }
    androidx.compose.material3.Button(
        { onSave(start + Multivitamin.FIELDS.associate { it.key to Multivitamin.stored(it, amount(it)) }) },
        Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 52.dp),
    ) { Text("Save my multivitamin") }
    Text("Counts from today until you remove it. Earlier days stay as they were.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 10.dp))
}

/** 22.5, 600: one decimal only when it has one. */
private fun Float.tidy(): String = ((this * 10f).roundToInt() / 10f).toString().removeSuffix(".0")

/** Premium off (board NutriLite): what the card would show, with no free tip (Boora's pick). */
@Composable
fun NutrientsTeaser(onSee: () -> Unit, onHide: () -> Unit, modifier: Modifier = Modifier) {
    val c = Plate.colors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.card)
            .border(1.dp, c.muted.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Header()
        Text(
            "With Premium, this card shows vitamins, minerals, fibre, salt and sugar from what you log.",
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp),
        )
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onSee, Modifier.heightIn(min = 48.dp)) { Text("What's in Premium") }
            Spacer(Modifier.width(8.dp))
            TextButton(onHide, Modifier.heightIn(min = 48.dp)) { Text("Hide") }
        }
    }
}

/** After Hide: one quiet line with Undo, no pop-up. */
@Composable
fun NutrientsHiddenLine(onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Nutrients hidden. You can bring it back in Profile.", style = MaterialTheme.typography.bodyMedium, color = Plate.colors.muted, modifier = Modifier.weight(1f))
        TextButton(onUndo, Modifier.heightIn(min = 48.dp)) { Text("Undo") }
    }
}

@Composable
private fun Header(title: String = "Nutrients") {
    val c = Plate.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title.uppercase(), style = PosterType.section)
        Spacer(Modifier.width(8.dp))
        Text(
            "Premium", style = MaterialTheme.typography.labelSmall, color = c.ink,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.peach).padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

internal fun otherLabel(tag: String) = when (tag) {
    "allergy_peanut" -> "Peanuts"
    "allergy_treenut" -> "Tree nuts"
    "allergy_sesame" -> "Sesame"
    "allergy_egg" -> "Eggs"
    "allergy_fish" -> "Fish"
    "allergy_shellfish" -> "Shellfish"
    "allergy_soy" -> "Soy"
    "allergy_wheat" -> "Wheat and gluten"
    "allergy_mustard" -> "Mustard"
    else -> tag
}

/** "No beef, No pork", or "None set": what Profile's row says. */
internal fun dontEatLine(avoid: Set<String>): String =
    (FoodsIDontEat.CHIPS.filter { ch -> ch.tags.isNotEmpty() && ch.tags.all { it in avoid } }.map { it.label } +
        (FoodsIDontEat.oneNut(avoid) + FoodsIDontEat.OTHER.filter { it in avoid }).map { otherLabel(it) }).joinToString(", ").ifEmpty { "None set" }

/** The choices in Profile's "Foods I don't eat" pop-up (Boora, Dec 23: moved off the Nutrients card on Today). Premium. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoodsIDontEatChoices(avoid: Set<String>, onAvoid: (Set<String>) -> Unit) {
    val c = Plate.colors
    var otherOpen by rememberSaveable { mutableStateOf(false) }
    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FoodsIDontEat.CHIPS.forEach { ch ->
            val on = if (ch.tags.isEmpty()) otherOpen || FoodsIDontEat.OTHER.any { it in avoid } else ch.tags.all { it in avoid }
            FilterChip(on, {
                if (ch.tags.isEmpty()) otherOpen = !otherOpen
                else onAvoid(if (on) avoid - ch.tags.toSet() else avoid + ch.tags)
            }, { Text(ch.label) }, Modifier.heightIn(min = 48.dp), border = com.mrboora.plate.ui.components.chosenRing(on) ?: androidx.compose.material3.FilterChipDefaults.filterChipBorder(true, on))
        }
    }
    val nut = FoodsIDontEat.oneNut(avoid)
    if (otherOpen || nut.isNotEmpty() || FoodsIDontEat.OTHER.any { it in avoid }) {
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (nut + FoodsIDontEat.OTHER).forEach { tag ->
                val on = tag in avoid
                FilterChip(on, { onAvoid(if (on) avoid - tag else avoid + tag) }, { Text(otherLabel(tag)) }, Modifier.heightIn(min = 48.dp),
                    border = com.mrboora.plate.ui.components.chosenRing(on) ?: androidx.compose.material3.FilterChipDefaults.filterChipBorder(true, on))
            }
        }
    }
    Text("Meal ideas and tips skip these. Search still finds them.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
    if (avoid.any { it.startsWith("allergy_") && it != "allergy_milk" }) {
        Text(FoodsIDontEat.ALLERGY_NOTE, style = MaterialTheme.typography.bodySmall, color = c.ink, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = Plate.colors.muted, modifier = Modifier.padding(top = 12.dp))
}

/** Name with the person's target under it, and the words. Big text puts the words under the name. */
@Composable
private fun Line(name: String, target: String, words: String) {
    val c = Plate.colors
    val big = LocalDensity.current.fontScale >= 1.3f
    val nameBlock = @Composable { m: Modifier ->
        Column(m) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text(target, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
    }
    if (big) {
        Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
            nameBlock(Modifier)
            Text(words, style = MaterialTheme.typography.bodyMedium, color = c.ink, modifier = Modifier.padding(top = 2.dp))
        }
    } else {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 6.dp).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            nameBlock(Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(words, style = MaterialTheme.typography.bodyMedium, color = c.ink, modifier = Modifier.fillMaxWidth(0.5f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

/** Multivitamin / Foods I don't eat: a name, one muted line, and a 48 dp text button. */
@Composable
private fun Option(title: String, line: String, action: String, expanded: Boolean? = null, onClick: () -> Unit) {
    val c = Plate.colors
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(line, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        TextButton(onClick, Modifier.heightIn(min = 48.dp).semantics {
            if (expanded != null) stateDescription = if (expanded) "Open" else "Closed"
        }) { Text(action) }
    }
}
