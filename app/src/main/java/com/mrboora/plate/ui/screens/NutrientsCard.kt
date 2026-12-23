package com.mrboora.plate.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.ui.components.Eyebrow
import com.mrboora.plate.ui.components.PlateCard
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
    /** What the multivitamin adds on the day shown (empty when not added or not yet counting). */
    val multiToday: Map<String, Float> = emptyMap(),
    val multiOn: Boolean = false,
    val onMulti: (Boolean) -> Unit = {},
    val avoid: Set<String> = emptySet(),
    val hour: () -> Int = { java.time.LocalTime.now().hour },
)

/**
 * Nutrients, lighter (board NutriLite, Boora's OK Dec 16, with the audit update; premium). Under
 * the meals so logging stays first. Closed: the one with least so far against the person's own
 * target, one tip from their own food, salt, sugar or saturated fat only when near a day's worth,
 * and coverage by calories. Early in the day (before 2 meals and 6 PM) gaps wait; under 60%
 * known, gaps, tips and "See all" wait. "See all nutrients" opens in place with Today / 7 / 30
 * days and Multivitamin. Foods I don't eat is set in Profile.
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
    val veg = "vegetarian" in hooks.avoid || "vegan" in hooks.avoid
    // The gap uses the same rule as the short list: lowest of the 8, with 60% info, under target.
    val least = if (normal) NutrientsDay.lowest(t, goals, veg).firstOrNull() else null
    var open by rememberSaveable { mutableStateOf(false) }
    var range by rememberSaveable { mutableStateOf(0) }
    var added by rememberSaveable { mutableStateOf<String?>(null) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val early = state == NutrientsDay.State.EARLY
    // Picked when the card opens, so the list doesn't reshuffle while it's open.
    val shortNeeds = remember(open) { if (early) NutrientsDay.EARLY_SET else NutrientsDay.lowest(t, goals, veg) }
    val shortLimit = remember(open) { NutrientsDay.topLimit(t, goals) }
    val canOpen = state == NutrientsDay.State.NORMAL || state == NutrientsDay.State.EARLY
    val tip = produceState<NutrientsDay.Tip?>(null, least, isToday, t.totals[least?.key], hooks.avoid) {
        value = if (isToday && least != null) hooks.tip(least, t, kcalLeft, goals) else null
    }.value
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.card)
            .border(1.dp, c.muted.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Header()
        val at = if (state == NutrientsDay.State.EARLY) " · " + clock(hour) else ""
        Text("From your food ${if (isToday) "today" else "this day"}$at", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        least?.let { m ->
            Column(Modifier.padding(top = 10.dp).semantics(mergeDescendants = true) {}) {
                FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(NutrientsDay.name(m), style = MaterialTheme.typography.titleMedium)
                    if (m == Micro.VIT_D) Text("from food only", style = MaterialTheme.typography.bodySmall, color = c.muted,
                        modifier = Modifier.align(Alignment.CenterVertically))
                }
                Text(NutrientsDay.value(m, t, goals) + if (isToday) " so far" else "", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
        }
        tip?.let { tp ->
            val done = added == tp.food.key
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.ground)
                    .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Try ${tp.label}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (done) "added to your day" else "adds about ${tp.adds}% · fits your day",
                        style = MaterialTheme.typography.bodyMedium, color = c.muted,
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    { if (!done) { added = tp.food.key; hooks.onAddTip(tp) } },
                    Modifier.heightIn(min = 48.dp).semantics { if (done) stateDescription = "Added" },
                    enabled = !done,
                ) { Text(if (done) "Added" else "Add") }
            }
        }
        if (normal) NutrientsDay.nearLimits(t, goals).forEach { (m, p) ->
            Column(Modifier.padding(top = 10.dp).semantics(mergeDescendants = true) {}) {
                Text(NutrientsDay.name(m), style = MaterialTheme.typography.titleMedium)
                Text(NutrientsDay.worth(p) + if (isToday) " so far" else "", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
        }
        NutrientsDay.message(state)?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 10.dp))
        }
        NutrientsDay.coverage(t, isToday, early = state == NutrientsDay.State.EARLY)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 10.dp))
        }
        if (open && canOpen) {
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Today", "7 days", "30 days").forEachIndexed { i, label ->
                    FilterChip(range == i, { range = i }, { Text(label) }, Modifier.heightIn(min = 48.dp))
                }
            }
            val days = listOf(0, 7, 30)[range]
            val r = produceState<NutrientsDay.Range?>(null, range, entries.size, goals, hooks.multiOn) {
                value = if (days == 0) null else hooks.range(days, goals)
            }.value
            // Today: the card title already says it. Only the 7 and 30 day views need the line.
            if (range > 0) Text(
                listOf("", "From your food this week", "From your food this month")[range],
                style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 4.dp),
            )
            val few = days > 0 && r != null && r.days < NutrientsDay.MIN_RANGE_DAYS
            if (days > 0 && r == null) {
                Spacer(Modifier.heightIn(min = 48.dp))
            } else if (few) {
                Text(NutrientsDay.FEW_DAYS, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 10.dp))
            } else {
                fun known(m: Micro) = if (days == 0) m.key in t.known else (r?.daysFor(m) ?: 0) > 0
                fun needWords(m: Micro) = if (days == 0) (if (showAll) NutrientsDay.valueAll(m, t, goals) else NutrientsDay.value(m, t, goals))
                    else r?.let { if (it.daysFor(m) == 0) NutrientsDay.NO_INFO else "Enough on ${NutrientsDay.ofDays(it.enough[m] ?: 0, it.daysFor(m))}" } ?: ""
                fun limitWords(m: Micro) = if (days == 0) NutrientsDay.value(m, t, goals)
                    else r?.let { if (it.daysFor(m) == 0) NutrientsDay.NO_INFO else "More than a day's worth on ${NutrientsDay.ofDays(it.over[m] ?: 0, it.daysFor(m))}" } ?: ""
                if (!showAll) {
                    // Short view (Boora's OK, Dec 17): up to 3 lowest, and one limit only when near it.
                    if (shortNeeds.isNotEmpty()) Section(if (days == 7) "This week" else if (days == 30) "This month" else if (early) "So far today" else "Lowest today")
                    shortNeeds.forEach { m -> Line(NutrientsDay.name(m), goals.targetLine(m), needWords(m)) }
                    if (shortNeeds.isEmpty()) Text(
                        "Not enough info yet to pick your lowest. Show all has what's known.",
                        style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 6.dp),
                    )
                    shortLimit?.let { m ->
                        Section("Keep under")
                        Line(NutrientsDay.name(m), goals.targetLine(m), limitWords(m))
                    }
                } else {
                    Section("Getting enough")
                    NutrientsDay.SHOWN.filter(::known).forEach { m -> Line(NutrientsDay.name(m), goals.targetLine(m), needWords(m)) }
                    val limits = NutrientsDay.LIMITS.filter(::known)
                    if (limits.isNotEmpty()) Section("Keep under")
                    limits.forEach { m -> Line(NutrientsDay.name(m), goals.targetLine(m), limitWords(m)) }
                    NutrientsDay.noInfoLine((NutrientsDay.SHOWN + NutrientsDay.LIMITS).filterNot(::known))?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                TextButton({ showAll = !showAll }, Modifier.heightIn(min = 48.dp).semantics { stateDescription = if (showAll) "Open" else "Closed" }) {
                    Text(if (showAll) "Show less" else "Show all ${NutrientsDay.SHOWN.size + NutrientsDay.LIMITS.size} nutrients")
                }
            }
            Option("Multivitamin", if (hooks.multiOn) Multivitamin.ON_LINE else Multivitamin.ADD_LINE, if (hooks.multiOn) "Remove" else "Add") {
                hooks.onMulti(!hooks.multiOn)
            }
            Text(
                NutrientsDay.footer(if (days == 0) 0 else r?.estimated ?: 0, goals),
                style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (canOpen) TextButton({ open = !open; if (!open) showAll = false }, Modifier.heightIn(min = 48.dp).semantics { stateDescription = if (open) "Open" else "Closed" }) {
            Text(if (open) "Close" else "See nutrients")
        }
    }
}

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
            "See vitamins and minerals from your own food, with one tip a day from what you already eat.",
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp),
        )
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onSee, Modifier.heightIn(min = 48.dp)) { Text("See what's in it") }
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
private fun Header() {
    val c = Plate.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("NUTRIENTS", style = PosterType.section)
        Spacer(Modifier.width(8.dp))
        Text(
            "Premium", style = MaterialTheme.typography.labelSmall, color = c.ink,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.peach).padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

private fun clock(hour: Int): String = when {
    hour == 0 -> "12 AM"
    hour < 12 -> "$hour AM"
    hour == 12 -> "12 PM"
    else -> "${hour - 12} PM"
}

private fun otherLabel(tag: String) = when (tag) {
    "allergy_sesame" -> "Sesame"
    "allergy_egg" -> "Eggs"
    "allergy_fish" -> "Fish"
    "allergy_shellfish" -> "Shellfish"
    "allergy_soy" -> "Soy"
    "allergy_wheat" -> "Wheat and gluten"
    "allergy_mustard" -> "Mustard"
    else -> tag
}

/** Profile's "Nutrient preferences" (Boora, Dec 23: moved off the Nutrients card on Today). Premium. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NutrientPreferencesCard(avoid: Set<String>, onAvoid: (Set<String>) -> Unit, modifier: Modifier = Modifier) {
    val c = Plate.colors
    var avoidOpen by rememberSaveable { mutableStateOf(false) }
    var otherOpen by rememberSaveable { mutableStateOf(false) }
    PlateCard(modifier) {
        Eyebrow("Nutrient preferences")
        val chosen = FoodsIDontEat.CHIPS.filter { ch -> ch.tags.isNotEmpty() && ch.tags.all { it in avoid } }.map { it.label } +
            FoodsIDontEat.OTHER.filter { it in avoid }.map { otherLabel(it) }
        Option("Foods I don't eat", if (chosen.isEmpty()) "None set" else chosen.joinToString(", "), if (avoidOpen) "Done" else "Set", expanded = avoidOpen) {
            avoidOpen = !avoidOpen
        }
        if (avoidOpen) {
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FoodsIDontEat.CHIPS.forEach { ch ->
                    val on = if (ch.tags.isEmpty()) otherOpen || FoodsIDontEat.OTHER.any { it in avoid } else ch.tags.all { it in avoid }
                    FilterChip(on, {
                        if (ch.tags.isEmpty()) otherOpen = !otherOpen
                        else onAvoid(if (on) avoid - ch.tags.toSet() else avoid + ch.tags)
                    }, { Text(ch.label) }, Modifier.heightIn(min = 48.dp))
                }
            }
            if (otherOpen) {
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FoodsIDontEat.OTHER.forEach { tag ->
                        val on = tag in avoid
                        FilterChip(on, { onAvoid(if (on) avoid - tag else avoid + tag) }, { Text(otherLabel(tag)) }, Modifier.heightIn(min = 48.dp))
                    }
                }
            }
            Text(FoodsIDontEat.TIPS_NOTE, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp))
            if (avoid.any { it.startsWith("allergy_") && it != "allergy_milk" }) {
                Text(FoodsIDontEat.ALLERGY_NOTE, style = MaterialTheme.typography.bodySmall, color = c.ink, modifier = Modifier.padding(top = 4.dp))
            }
        }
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
