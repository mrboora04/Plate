package com.mrboora.plate.ui.screens

import com.mrboora.plate.ui.components.RaisedChip
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.heightIn

import androidx.compose.ui.semantics.contentDescription

import androidx.compose.ui.semantics.semantics

import com.mrboora.plate.ui.components.LocalUnits
import com.mrboora.plate.data.volume
import com.mrboora.plate.data.volumeNumber
import com.mrboora.plate.data.mlFrom
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Targets
import com.mrboora.plate.ui.components.Eyebrow
import com.mrboora.plate.ui.components.MorphBlob
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.components.ProgressRing
import com.mrboora.plate.ui.components.TABULAR
import com.mrboora.plate.ui.components.IndexLabel
import com.mrboora.plate.ui.components.OneLineText
import com.mrboora.plate.ui.components.MenuLine
import com.mrboora.plate.ui.theme.PosterType
import com.mrboora.plate.ui.theme.Plate
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

private val tab = TextStyle(fontFeatureSettings = TABULAR)

/**
 * The date row's two lines (board "Date row", Boora's research, Dec 15): "Today" over "Tue, Dec 15";
 * on other days the date over "Yesterday" or "3 days ago". Third: what TalkBack reads.
 */
fun dayLines(day: Long, today: Long = LocalDate.now().toEpochDay()): Triple<String, String, String> {
    val d = LocalDate.ofEpochDay(day)
    val date = d.format(DateTimeFormatter.ofPattern("EEE, MMM d", java.util.Locale.ENGLISH))
    val ago = when (val n = today - day) { 0L -> "Today"; 1L -> "Yesterday"; else -> "$n days ago" }
    val spoken = d.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", java.util.Locale.ENGLISH)) + if (day == today) ", today" else ", ${ago.lowercase()}"
    return if (day == today) Triple("Today", date, spoken) else Triple(date, ago, spoken)
}

fun dayLabel(day: Long): String {
    val today = LocalDate.now().toEpochDay()
    return when (day) {
        today -> "Today"
        today - 1 -> "Yesterday"
        else -> LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEE, MMM d"))
    }
}

@Composable
fun TodayScreen(
    profile: Profile,
    targets: Targets,
    day: Long,
    entries: List<FoodEntry>,
    waterMl: Int,
    contentPadding: PaddingValues,
    onShiftDay: (Long) -> Unit,
    onToday: () -> Unit,
    onAdd: () -> Unit,
    onDelete: (FoodEntry) -> Unit,
    onWater: (Int) -> Unit,
    banner: @Composable () -> Unit = {},
    onAddPortion: (FoodEntry) -> Unit = {},
    onSetAmount: (FoodEntry, Float) -> Unit = { _, _ -> },
    /** Version name of an available update; shows a badge in the header that reopens the update card. */
    updateVersion: String? = null,
    onUpdateTap: () -> Unit = {},
    /** Selfie of the day card for this day; empty to leave it out. */
    selfie: @Composable () -> Unit = {},
    /** The bottles, glasses and cups this person drinks from. */
    waterContainers: List<com.mrboora.plate.data.WaterContainers.Container> = com.mrboora.plate.data.WaterContainers.defaults,
    onSaveContainers: (List<com.mrboora.plate.data.WaterContainers.Container>) -> Unit = {},
    /** "Edit number" on an estimated day ([com.mrboora.plate.data.MissedDays]). */
    onSetEstimate: (FoodEntry, Float) -> Unit = { _, _ -> },
    /** The food behind a logged row, for the How much sheet; null keeps the plain amount box. */
    foodFor: (suspend (FoodEntry) -> com.mrboora.plate.data.FoodItem)? = null,
    onMove: (FoodEntry, Meal) -> Unit = { _, _ -> },
    /** "Add another" on a logged food: the same food and amount again. */
    onDuplicate: (FoodEntry) -> Unit = {},
    /** Under the meals: the Nutrients teaser when premium is off; empty to leave it out. */
    nutrients: @Composable () -> Unit = {},
    /** Premium: the Nutrients tab beside Meals (board NutriClear); null leaves the meals on their own. */
    nutrientsTab: (@Composable () -> Unit)? = null,
    /** Something is low today: a blue dot on the Nutrients tab. */
    nutrientsLow: Boolean = false,
    /** Just back from adding a food: its row is lit, with Change and Remove (board AddedFlow). */
    landed: Landed? = null,
    /** Premium: the thin line of today's foods above the date (board DayLine). On another day only when it was opened from the line (board LineOpens). */
    dayLine: Boolean = false,
    /** The last days' foods, for the line when it's dragged back past midnight (board DayLoop). */
    lately: List<FoodEntry> = emptyList(),
    /** Premium: small pictures beside the dishes that have one (board PhotoSticker). */
    pictures: Boolean = false,
    /** "Keep it" on a food just removed: the same row again. */
    onPutBack: (FoodEntry) -> Unit = {},
    /** Premium: today is regular or irregular, on a small chip under the date (boards IrregularDay, StepsGoal); null leaves it out. */
    regular: RegularDay? = null,
    /** [entries] with the vitamins Plate could fill in, for "Good in it" (under 18). */
    nutrientEntries: List<FoodEntry> = entries,
    /** Premium: "When did you eat?" for a logged food (board AteAt); null asks only for its meal. */
    whenAte: WhenAte? = null,
) {
    val c = Plate.colors
    val eaten = entries.sumOf { it.kcal.toDouble() }.toFloat()
    val isToday = day == LocalDate.now().toEpochDay()

    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    // The new row can take a moment to reach the diary; then bring the meals up.
    val arrived = landed != null && entries.any(landed::lights)
    var onNutrients by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // A food added on Add food is lit in the meals: show them.
    androidx.compose.runtime.LaunchedEffect(landed?.since) { if (landed != null) onNutrients = false }
    androidx.compose.runtime.LaunchedEffect(landed?.since, arrived) { if (arrived) list.animateScrollToItem(MEALS_ITEM) }
    // The day line's pop-up covers the date while it's open; a tap anywhere else closes it.
    val island = remember { DayIsland() }
    androidx.compose.runtime.LaunchedEffect(day) { if (island.opened != day) island.opened = null }
    val lined = dayLine && (isToday || island.opened == day)
    if (!lined) androidx.compose.runtime.SideEffect { island.picked = null; island.away = false }
    val dateSeen by androidx.compose.animation.core.animateFloatAsState(if (island.picked == null && !island.away) 1f else 0f, androidx.compose.animation.core.tween(350), label = "date")
    LazyColumn(
        Modifier.pointerInput(island) {
            awaitEachGesture {
                awaitFirstDown(false, androidx.compose.ui.input.pointer.PointerEventPass.Final)
                if (!island.onLine) island.picked = null
                island.onLine = false
            }
        },
        state = list, contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { banner() }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (lined) DayLine(
                remember(entries, lately, day) { (lately.filter { it.day != day } + entries).distinctBy { it.id } }, island = island, shown = day,
                onOpen = { to -> island.opened = to; onShiftDay(to - day) },
            )
            Column {
                if (updateVersion != null) androidx.compose.material3.FilledTonalButton(
                    onClick = onUpdateTap,
                    colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(containerColor = c.accent, contentColor = c.onAccent),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.align(Alignment.End).padding(end = 16.dp),
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Update $updateVersion", style = MaterialTheme.typography.labelLarge)
                }
                // Two tight rows (board HeaderTight): the greeting with the day beside it, then the name.
                val hidden = Modifier.graphicsLayer { alpha = dateSeen }
                    // Hidden buttons don't take the tap that closes the pop-up.
                    .then(if (island.picked == null && !island.away) Modifier else Modifier.pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() } }
                    })
                val hello = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, lineHeight = 28.sp)
                if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f) Column(hidden.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) { DaySwitch(day, isToday, onShiftDay, onToday) }
                    Text(greeting() + ",", Modifier.padding(horizontal = 20.dp), style = hello, color = c.muted)
                } else Row(hidden.fillMaxWidth().padding(start = 20.dp, end = if (isToday) 4.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.mrboora.plate.ui.components.OneLineText(greeting() + ",", Modifier.weight(1f), style = hello, color = c.muted)
                    DaySwitch(day, isToday, onShiftDay, onToday)
                }
                // The day chip under the date (board StepsGoal); a long name makes room, and large text gives it its own row.
                val chip = regular.takeIf { isToday && !com.mrboora.plate.data.Nutrition.noTarget(profile) }
                var asking by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                val name = profile.name.uppercase()
                if (chip == null) FittedName(name, Modifier.fillMaxWidth().padding(horizontal = 20.dp))
                else if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f) {
                    FittedName(name, Modifier.fillMaxWidth().padding(horizontal = 20.dp))
                    DayChip(chip.state, Modifier.padding(horizontal = 18.dp)) { asking = true }
                } else Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    FittedName(name, Modifier.weight(1f))
                    DayChip(chip.state, Modifier.padding(start = 8.dp)) { asking = true }
                }
                if (asking && chip != null) IrregularDaySheet(chip) { asking = false }
            }
            }
        }
        item {
            if (com.mrboora.plate.data.Nutrition.noTarget(profile)) {
                val goals = LocalNutrientGoals.current
                TeenHero(entries, remember(nutrientEntries, goals) { com.mrboora.plate.data.Explain.goodIn(nutrientEntries, goals) }, isToday, Modifier.padding(horizontal = 16.dp))
                return@item
            }
            Hero(eaten, targets, entries, Modifier.padding(horizontal = 16.dp), estimated = entries.any { it.unit == com.mrboora.plate.data.MissedDays.UNIT })
        }
        item { WaterCard(waterMl, profile.waterGoalMl, onWater, waterContainers, onSaveContainers, Modifier.padding(horizontal = 16.dp)) }
        item(key = "selfie") { selfie() }
        item(key = "meals") {
            val meals = @Composable {
                MealsCard(entries, { onAdd() }, onDelete, onAddPortion, onSetAmount, Modifier.padding(horizontal = 16.dp), onSetEstimate, foodFor, onMove, onDuplicate, landed, pictures, day, onPutBack, whenAte)
            }
            if (nutrientsTab == null) meals() else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                MealsOrNutrients(onNutrients, nutrientsLow, Modifier.padding(horizontal = 16.dp)) { onNutrients = it }
                val still = com.mrboora.plate.ui.components.reduceMotion()
                val slide = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.roundToPx() }
                androidx.compose.animation.AnimatedContent(
                    onNutrients, label = "meals or nutrients",
                    transitionSpec = {
                        val way = if (targetState) 1 else -1
                        if (still) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                        else (slideInHorizontally(tween(300)) { way * slide } + fadeIn(tween(300))) togetherWith
                            (slideOutHorizontally(tween(300)) { -way * slide } + fadeOut(tween(300)))
                    },
                ) { if (it) Box(Modifier.padding(horizontal = 16.dp)) { nutrientsTab() } else meals() }
            }
        }
        item(key = "nutrients") { nutrients() }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

/** Meals | Nutrients, above the meals. The switch stays still; what's under it slides. */
@Composable
private fun MealsOrNutrients(nutrients: Boolean, low: Boolean, modifier: Modifier, onPick: (Boolean) -> Unit) {
    val c = Plate.colors
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.track).padding(4.dp)) {
        listOf("Meals", "Nutrients").forEachIndexed { i, label ->
            val on = nutrients == (i == 1)
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(22.dp)).background(if (on) c.card else Color.Transparent)
                    .selectable(on, role = androidx.compose.ui.semantics.Role.Tab) { onPick(i == 1) }
                    .semantics(mergeDescendants = true) { if (i == 1 && low) contentDescription = "Nutrients, something is low" },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                if (i == 1 && low) Box(Modifier.padding(start = 8.dp).size(9.dp).clip(CircleShape).background(c.water))
            }
        }
    }
}

/** ‹ the day ›. Older is always to the left; "Today >" shows the way back from a past day. */
@Composable
private fun DaySwitch(day: Long, isToday: Boolean, onShiftDay: (Long) -> Unit, onToday: () -> Unit) {
    val c = Plate.colors
    IconButton({ onShiftDay(-1) }, Modifier.size(48.dp)) { Icon(Icons.Rounded.ChevronLeft, "Previous day") }
    val (top, under, spoken) = dayLines(day)
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Text(top, style = MaterialTheme.typography.titleMedium, color = c.ink, maxLines = 1)
        Text(under, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
    }
    if (isToday) IconButton({}, Modifier.size(48.dp), enabled = false) { Icon(Icons.Rounded.ChevronRight, "Next day") }
    else {
        Spacer(Modifier.width(6.dp))
        androidx.compose.material3.FilledTonalButton(
            onClick = onToday,
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Go to today" },
            contentPadding = PaddingValues(start = 14.dp, end = 8.dp),
        ) {
            Text("Today", style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp))
        }
    }
}

/** The name on one line: a long one gets smaller, then only the first name shows, then it ends with dots. */
@Composable
private fun FittedName(name: String, modifier: Modifier) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val max = constraints.maxWidth
        fun style(size: Int) = PosterType.hero.copy(fontSize = size.sp, lineHeight = 52.sp)
        val (text, size) = remember(name, max, androidx.compose.ui.platform.LocalDensity.current) {
            fun fit(t: String) = (NAME_BIG downTo NAME_SMALL).firstOrNull { measurer.measure(t, style(it), softWrap = false).size.width <= max }
            val first = name.trim().substringBefore(' ')
            fit(name)?.let { name to it } ?: (first to (fit(first) ?: NAME_SMALL))
        }
        Text(text, style = style(size), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { contentDescription = name })
    }
}
private const val NAME_BIG = 50
private const val NAME_SMALL = 34

/** Where the meals card sits in the list above. */
private const val MEALS_ITEM = 5

private fun greeting(): String = when (LocalTime.now().hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

@Composable
private fun Hero(eaten: Float, t: Targets, entries: List<FoodEntry>, modifier: Modifier, estimated: Boolean = false) {
    val c = Plate.colors
    val left = t.kcal - eaten.roundToInt()
    val over = left < 0
    // The ring gets redder in four steps, and only the last one (more than the body burns) turns the
    // whole card red (board RedLine). Under isn't shown here: the day isn't over yet.
    val step = com.mrboora.plate.data.OverSteps.of(eaten, t)
    val lot = step == 4
    val fill = if (lot) com.mrboora.plate.ui.components.StatusColors.soft(com.mrboora.plate.data.DayStatus.OVER, c) else c.card
    HeroCard(fill, modifier) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing(
                        progress = if (t.kcal > 0) eaten / t.kcal else 0f,
                        modifier = Modifier.size(156.dp),
                        stroke = 16.dp,
                        color = if (step > 0) com.mrboora.plate.ui.components.StatusColors.red(step, c).bar else c.accent,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("%,d".format(abs(left)), style = PosterType.title.merge(tab), color = if (lot) c.over else c.ink)
                            Text(if (lot) "kcal over" else if (over) "over your goal" else "kcal left", style = MaterialTheme.typography.labelMedium, color = c.muted)
                        }
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("Eaten", (if (estimated) "≈ " else "") + "%,d".format(eaten.roundToInt()))
                        Stat("Goal", "%,d".format(t.kcal))
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Macro("Protein", entries.sumOf { it.protein.toDouble() }.toFloat(), t.proteinG, c.protein, Modifier.weight(1f))
                    Macro("Carbs", entries.sumOf { it.carbs.toDouble() }.toFloat(), t.carbsG, c.carbs, Modifier.weight(1f))
                    Macro("Fat", entries.sumOf { it.fat.toDouble() }.toFloat(), t.fatG, c.fat, Modifier.weight(1f))
                }
    }
}

/** Today's card under 18 (board TodayTeen): what was eaten and what's good in it. No target, no bars, never red. */
@Composable
private fun TeenHero(entries: List<FoodEntry>, good: List<com.mrboora.plate.data.Micro>, isToday: Boolean, modifier: Modifier) {
    val c = Plate.colors
    val foods = entries.filter { it.unit != com.mrboora.plate.data.MissedDays.UNIT }.distinctBy { it.name }.size
    HeroCard(c.card, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(progress = 0f, modifier = Modifier.size(156.dp), stroke = 16.dp, color = c.accent) {
                Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$foods", style = PosterType.title.merge(tab))
                    Text(
                        (if (foods == 1) "food" else "foods") + if (isToday) " today" else "",
                        // Large text goes on two lines, inside the ring.
                        Modifier.widthIn(max = 108.dp), style = MaterialTheme.typography.labelMedium, color = c.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.width(18.dp))
            // Foods that list no vitamins have nothing to name here.
            if (foods == 0 || good.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Eyebrow("Good in it")
                if (foods == 0) Text(if (isToday) "Add your first food to see." else "Nothing logged.", Modifier.widthIn(max = 110.dp), style = MaterialTheme.typography.bodyMedium)
                else good.forEach { Text(com.mrboora.plate.data.NutrientsDay.name(it), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Protein" to entries.sumOf { it.protein.toDouble() }, "Carbs" to entries.sumOf { it.carbs.toDouble() }, "Fat" to entries.sumOf { it.fat.toDouble() }).forEach { (name, g) ->
                Column(Modifier.weight(1f)) {
                    Eyebrow(name)
                    OneLineText("${g.roundToInt()} g", style = MaterialTheme.typography.titleMedium.merge(tab).copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), color = c.ink)
                }
            }
        }
    }
}

/** The card at the top of Today, with its living shapes. */
@Composable
private fun HeroCard(fill: Color, modifier: Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val c = Plate.colors
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(fill)) {
        // Big text reaches the right edge: keep the shapes out from under the numbers.
        val bigText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f
        if (bigText) MorphBlob(listOf(c.peach, c.pink, c.lilac), Modifier.size(90.dp).align(Alignment.TopEnd).offset(56.dp, (-56).dp).alpha(0.8f))
        else MorphBlob(listOf(c.peach, c.pink, c.lilac), Modifier.size(190.dp).align(Alignment.TopEnd).offset(95.dp, (-70).dp).alpha(0.8f))
        if (!bigText) MorphBlob(listOf(c.sky, c.skyDeep), Modifier.size(90.dp).align(Alignment.CenterEnd).offset(50.dp, (-10).dp).alpha(0.7f), periodMs = 12000, seed = 1.7f, reverse = true)
        Column(Modifier.padding(20.dp), content = content)
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Eyebrow(label)
        Text(value, style = PosterType.number)
    }
}

@Composable
private fun Macro(label: String, g: Float, goal: Int, color: Color, modifier: Modifier) {
    val c = Plate.colors
    Column(modifier) {
        Eyebrow(label)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(c.track)) {
            Box(
                Modifier.fillMaxWidth(if (goal > 0) (g / goal).coerceIn(0f, 1f) else 0f).height(8.dp)
                    .clip(CircleShape).background(color).animateContentSize(),
            )
        }
        Spacer(Modifier.height(6.dp))
        // One line, shrunk to fit at the biggest text sizes: never "36 / 131" with the "g" below.
        OneLineText("${g.roundToInt()} / $goal g", style = MaterialTheme.typography.bodySmall.merge(tab), color = c.muted)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun WaterCard(
    ml: Int,
    goal: Int,
    onWater: (Int) -> Unit,
    containers: List<com.mrboora.plate.data.WaterContainers.Container>,
    onSaveContainers: (List<com.mrboora.plate.data.WaterContainers.Container>) -> Unit,
    modifier: Modifier,
) {
    val c = Plate.colors
    val u = LocalUnits.current
    // Same drops as the home-screen widgets.
    val cups = com.mrboora.plate.data.WaterContainers.drops(goal)
    val filled = com.mrboora.plate.data.WaterContainers.filledDrops(ml)
    // − takes off exactly what was last added (a whole bottle, a glass…).
    var last by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(containers.firstOrNull()?.ml ?: 250) }
    var editing by remember { mutableStateOf(false) }
    if (editing) ContainersDialog(containers, onDismiss = { editing = false }) { onSaveContainers(it); editing = false }
    fun add(amount: Int) { last = amount; onWater(amount) }
    PlateCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Water")
                // At the biggest text the goal goes under the amount, so neither is cut off.
                androidx.compose.foundation.layout.FlowRow(verticalArrangement = Arrangement.Bottom) {
                    Text(u.volumeNumber(ml), style = PosterType.number, maxLines = 1, softWrap = false)
                    Text(" / ${u.volume(goal).uppercase()}", style = PosterType.index, color = c.muted, maxLines = 1, softWrap = false, modifier = Modifier.align(Alignment.Bottom).padding(bottom = 2.dp))
                }
            }
            // Before any water it shows the glass it would take back (greyed out), not "−0 ml".
            TextButton({ onWater(-minOf(last, ml)) }, enabled = ml > 0) { Text("−${u.volume((if (ml > 0) minOf(last, ml) else last).coerceAtLeast(0))}") }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(cups) { i ->
                com.mrboora.plate.ui.components.FillingDrop(i < filled, Modifier.weight(1f).height(28.dp).clickable { ((i + 1) * 250 - ml).let { more -> if (more > 0) add(more) else onWater(more) } })
            }
        }
        Spacer(Modifier.height(10.dp))
        // One tap per container: your bottle, your glass…
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // The same buttons as the home-screen widgets: one list, saved once (WaterContainers.buttons).
            com.mrboora.plate.data.WaterContainers.buttons(containers, u).forEach { b ->
                if (b.whole) {
                    androidx.compose.material3.FilledTonalButton({ add(b.ml) }, contentPadding = PaddingValues(horizontal = 14.dp)) { Text(b.label) }
                } else {
                    androidx.compose.material3.OutlinedButton({ add(b.ml) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(b.label) }
                }
            }
            TextButton({ editing = true }) { Text("Edit") }
        }
    }
}

/** Set the bottles, glasses and cups you drink from (up to four). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ContainersDialog(
    current: List<com.mrboora.plate.data.WaterContainers.Container>,
    onDismiss: () -> Unit,
    onSave: (List<com.mrboora.plate.data.WaterContainers.Container>) -> Unit,
) {
    val W = com.mrboora.plate.data.WaterContainers
    val u = LocalUnits.current
    // Read fresh: a bowl may have been added from the How much sheet since Today loaded.
    val context = androidx.compose.ui.platform.LocalContext.current
    val list = remember { androidx.compose.runtime.mutableStateListOf(*(W.drinks(current) + W.bowls(W.load(context))).toTypedArray()) }
    var name by remember { mutableStateOf("") }
    var size by remember { mutableStateOf("") }
    /** Adding a bowl (katori) instead of something to drink from. */
    var bowl by remember { mutableStateOf(false) }
    val sizeMl = size.toNumber()?.let(u::mlFrom)?.takeIf { it in 20..3000 }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What do you drink from?") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Text("Each one becomes a button on Today. One tap adds its amount. Bowls are offered on dal, sabji, rice and curd.", style = MaterialTheme.typography.bodySmall)
                list.forEach { k ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${k.name} · ${u.volume(k.ml)}${if (k.bowl) " · bowl" else ""}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        IconButton({ list.remove(k) }, enabled = k.bowl || W.drinks(list).size > 1) { Icon(Icons.Rounded.Close, "Remove ${k.name}") }
                    }
                }
                if (list.count { it.bowl == bowl } < W.MAX || list.count { it.bowl != bowl } < W.MAX) {
                    Spacer(Modifier.height(6.dp))
                    Eyebrow("Add one")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RaisedChip(!bowl, { bowl = false; name = ""; size = "" }, { Text("To drink from") })
                        RaisedChip(bowl, { bowl = true; name = "Katori"; size = "" }, { Text("A bowl") })
                    }
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (bowl) W.bowlPresets.forEach { p ->
                            androidx.compose.material3.AssistChip({ size = u.volumeNumber(p.ml).replace(",", "") }, { Text("${p.name} · ${u.volume(p.ml)}") })
                        } else W.presets.forEach { p ->
                            androidx.compose.material3.AssistChip({ name = p.name; size = u.volumeNumber(p.ml).replace(",", "") }, { Text("${p.name} ${u.volumeNumber(p.ml)}") })
                        }
                    }
                    if (bowl) Text("Not sure? Fill it with water and weigh it: 1 g of water is 1 ml.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.OutlinedTextField(name, { name = it.take(14) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
                        androidx.compose.material3.OutlinedTextField(
                            size, { size = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6) }, label = { Text(u.volume.label) }, singleLine = true, modifier = Modifier.width(90.dp),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        )
                    }
                    TextButton(
                        { list += com.mrboora.plate.data.WaterContainers.Container(name.trim(), sizeMl!!, bowl); name = if (bowl) "Katori" else ""; size = "" },
                        enabled = name.isNotBlank() && sizeMl != null && list.count { it.bowl == bowl } < W.MAX,
                    ) { Text("Add") }
                }
            }
        },
        confirmButton = { TextButton({ onSave(list.toList()) }, enabled = W.drinks(list).isNotEmpty()) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

private const val LIT_MS = 5_000L

/** The faint colour behind a meal's rows. */
private fun com.mrboora.plate.ui.theme.PlateColors.of(meal: Meal): Color = when (meal) {
    Meal.BREAKFAST -> breakfast
    Meal.LUNCH -> lunch
    Meal.DINNER -> dinner
    Meal.SNACK -> snack
}

/** "1:12 PM", when it was logged. */
private fun clock(e: FoodEntry): String =
    java.time.Instant.ofEpochMilli(e.createdAt).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a"))

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MealsCard(
    items: List<FoodEntry>,
    onAdd: () -> Unit,
    onDelete: (FoodEntry) -> Unit,
    onAddPortion: (FoodEntry) -> Unit,
    onSetAmount: (FoodEntry, Float) -> Unit,
    modifier: Modifier,
    onSetEstimate: (FoodEntry, Float) -> Unit = { _, _ -> },
    foodFor: (suspend (FoodEntry) -> com.mrboora.plate.data.FoodItem)? = null,
    onMove: (FoodEntry, Meal) -> Unit = { _, _ -> },
    onDuplicate: (FoodEntry) -> Unit = {},
    landed: Landed? = null,
    pictures: Boolean = false,
    day: Long = 0L,
    onPutBack: (FoodEntry) -> Unit = {},
    whenAte: WhenAte? = null,
) {
    val c = Plate.colors
    /** Rows removed a moment ago: they stay, faded, in their place for a few seconds. */
    val gone = remember(day) { androidx.compose.runtime.mutableStateListOf<FoodEntry>() }
    /** The row slid open, with its Remove showing. */
    var slid by remember(day) { mutableStateOf<Long?>(null) }
    fun cut(e: FoodEntry) { slid = null; if (gone.none { it.id == e.id }) { gone += e; onDelete(e) } }
    val pics = if (pictures) items.associate { it.id to com.mrboora.plate.ui.components.DishPicture.of(it.name) }.filterValues { it != null } else emptyMap()
    /** Which meal was it? for a row that was just added. */
    var asking by remember(landed?.since) { mutableStateOf<Long?>(null) }
    var removed by remember(landed?.since) { mutableStateOf<FoodEntry?>(null) }
    val lit = if (landed == null) emptyList() else items.filter { landed.lights(it) && it.unit != com.mrboora.plate.data.MissedDays.UNIT }
    val access = androidx.compose.ui.platform.LocalAccessibilityManager.current
    // Fades after about 5 s, longer when the phone asks for more time to act; it waits while a meal is being picked.
    androidx.compose.runtime.LaunchedEffect(landed?.since, lit.isNotEmpty(), asking, removed) {
        if (landed == null || asking != null || (lit.isEmpty() && removed == null)) return@LaunchedEffect
        kotlinx.coroutines.delay(access?.calculateRecommendedTimeoutMillis(LIT_MS, containsIcons = true, containsText = true, containsControls = true) ?: LIT_MS)
        landed.onDone()
    }
    items.firstOrNull { it.id == asking }?.let { e ->
        if (whenAte == null) WhichMealSheet(e.name, clock(e), e.meal, onPick = { onMove(e, it) }, onDismiss = { asking = null })
        // Saved: the row has said what it had to say.
        else AteAtSheet(e, justAdded = true, items, WhenAte({ row, m, at -> whenAte.save(row, m, at); landed?.onDone?.invoke() }, whenAte.usual), onDismiss = { asking = null })
    }
    var editing by remember { mutableStateOf<FoodEntry?>(null) }
    var retiming by remember { mutableStateOf(false) }
    editing?.let { opened ->
        // Its meal or time may have been changed from here since it was opened.
        val e = items.firstOrNull { it.id == opened.id } ?: opened
        if (e.unit == com.mrboora.plate.data.MissedDays.UNIT) EstimateDialog(e, onDismiss = { editing = null }) { onSetEstimate(e, it); editing = null }
        else if (foodFor != null) {
            // The same How much sheet as when it was logged, set to the logged amount ("Change a food you logged", Dec 10).
            val food by androidx.compose.runtime.produceState<com.mrboora.plate.data.FoodItem?>(null, opened) { value = foodFor(opened) }
            food?.let { f ->
                val time = java.time.Instant.ofEpochMilli(e.createdAt).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a"))
                AmountSheet(
                    f, initial = e.grams, onDismiss = { editing = null },
                    editing = LoggedEdit(
                        "${e.meal.label} · $time", e.meal,
                        onMove = { m -> onMove(e, m); editing = null },
                        onRemove = { cut(e); editing = null },
                        onAnother = { onDuplicate(e); editing = null },
                        onWhen = whenAte?.let { { retiming = true } },
                        whenText = e.meal.label + (com.mrboora.plate.data.WhenEaten.minuteOf(e)?.let { ", ${com.mrboora.plate.data.WhenEaten.text(it)}" } ?: ""),
                    ),
                ) { _, amount -> onSetAmount(e, amount); editing = null }
                if (retiming && whenAte != null) AteAtSheet(e, justAdded = false, items, whenAte, onDismiss = { retiming = false })
            }
        }
        else AmountDialog(e, onDismiss = { editing = null }) { onSetAmount(e, it); editing = null }
    }
    PlateCard(modifier.animateContentSize(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("MEALS", style = PosterType.section)
                Text(
                    if (items.isEmpty()) "Nothing yet" else "%,d kcal · tap to change, slide left to remove".format(items.sumOf { it.kcal.toDouble() }.roundToInt()),
                    style = MaterialTheme.typography.bodySmall.merge(tab), color = c.muted,
                )
            }
            FilledTonalIconButton(onAdd) { Icon(Icons.Rounded.Add, "Add food") }
        }
        if (items.isNotEmpty() || gone.isNotEmpty()) HorizontalDivider(Modifier.padding(top = 8.dp), color = c.line)
        // A row on its way out is still in the list until the diary has let go of it.
        val here = items.filter { e -> gone.none { it.id == e.id } }
        (here + gone).sortedBy { it.createdAt }.forEach { e -> androidx.compose.runtime.key(e.id) {
            val i = here.indexOf(e)
            Spacer(Modifier.height(6.dp))
            if (i < 0) {
                fun back() { gone.remove(e); onPutBack(e) }
                RemovedRow(e, onKeep = ::back, onChange = { back(); editing = e }, onGone = { gone.remove(e) })
            } else if (e.unit == com.mrboora.plate.data.MissedDays.UNIT) {
                EstimateRow(e, onEdit = { editing = e }, onLogReal = onAdd)
            } else {
                val isLit = lit.any { it.id == e.id }
                val glow by androidx.compose.animation.animateColorAsState(if (isLit) c.good.copy(alpha = 0.14f) else c.good.copy(alpha = 0f), androidx.compose.animation.core.tween(400), label = "just added")
                val tint = c.of(e.meal)
                val into = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                androidx.compose.runtime.LaunchedEffect(isLit) { if (isLit) { kotlinx.coroutines.delay(500); into.bringIntoView() } }
                SlideToRemove(e.name, slid == e.id, { slid = if (it) e.id else slid.takeIf { s -> s != e.id } }, { cut(e) }) {
                Column(Modifier.bringIntoViewRequester(into).clip(RoundedCornerShape(16.dp)).background(tint).background(glow).padding(horizontal = 10.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                // A picture takes the number's place; with one in the list, every name starts at the same edge.
                if (pics.isEmpty()) IndexLabel(i + 1, Modifier.padding(end = 10.dp).widthIn(min = 20.dp))
                else Box(Modifier.padding(end = 8.dp).width(40.dp), contentAlignment = Alignment.Center) {
                    val pic = pics[e.id]
                    if (pic != null) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(pic), null, Modifier.size(38.dp))
                    else IndexLabel(i + 1)
                }
                Column(Modifier.weight(1f).clickable { if (slid != null) slid = null else editing = e }) {
                    MenuLine(
                        com.mrboora.plate.data.MilkKinds.rowName(e.name, e.brand), "%,d".format(e.kcal.roundToInt()), numberStyle = PosterType.number.copy(fontSize = 24.sp, lineHeight = 24.sp),
                        background = glow.compositeOver(tint),
                    )
                    val brand = if (e.brand.isNotBlank() && e.brand != com.mrboora.plate.data.Sources.PLATE_LIST) "${com.mrboora.plate.data.CountedDish.brand(e.name, e.brand)} · " else ""
                    val time = java.time.Instant.ofEpochMilli(e.createdAt).atZone(java.time.ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("h:mm a"))
                    Text(
                        "$time · $brand${e.amountText} · ${e.macrosText}",
                        style = MaterialTheme.typography.bodySmall.merge(tab), color = c.muted, overflow = TextOverflow.Ellipsis,
                        // Large text: carbs and fat go to the next line instead of being cut.
                        maxLines = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f) 3 else 1,
                    )
                }
                // No + or × on the row: tap the food to change, move or remove it (Dec 10).
                if (foodFor == null) {
                    Spacer(Modifier.width(8.dp))
                    FilledTonalIconButton({ onAddPortion(e) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Add, "Add another ${e.name}", modifier = Modifier.size(20.dp))
                    }
                    IconButton({ cut(e) }) { Icon(Icons.Rounded.Close, "Remove ${e.name}", tint = c.muted) }
                }
                }
                if (isLit && landed != null) JustAddedLine(e.meal, com.mrboora.plate.data.WhenEaten.minuteOf(e)?.let(com.mrboora.plate.data.WhenEaten::text), onChange = { asking = e.id }, onRemove = { removed = e; landed.onRemove(e) })
                }
                }
            }
        } }
        removed?.let { r ->
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = c.line)
            RemovedLine(r.name) { removed = null; landed?.onPutBack?.invoke(r) }
        }
    }
}

/** A dashed outline: an estimate, never passed off as a real log. */
internal fun Modifier.dashedBorder(color: Color, radius: androidx.compose.ui.unit.Dp) = this.drawBehind {
    val r = radius.toPx()
    drawRoundRect(
        color, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
        style = androidx.compose.ui.graphics.drawscope.Stroke(
            width = 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        ),
    )
}

/** An estimated day's one entry (mockup "An estimated day"): marked ≈ and dashed, editable, replaced by real food. */
@Composable
private fun EstimateRow(e: FoodEntry, onEdit: () -> Unit, onLogReal: () -> Unit) {
    val c = Plate.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().dashedBorder(c.muted.copy(alpha = 0.6f), 14.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("≈", style = MaterialTheme.typography.titleLarge, color = c.muted, modifier = Modifier.padding(end = 10.dp))
            Column(Modifier.weight(1f)) {
                Text(e.name, style = MaterialTheme.typography.titleSmall)
                Text("Not real food: counts in your forecast only", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            Text("%,d".format(e.kcal.roundToInt()), style = PosterType.number.copy(fontSize = 24.sp, lineHeight = 24.sp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.Button(
                onEdit, Modifier.weight(1f).height(42.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = c.track, contentColor = c.ink),
            ) { Text("Edit number") }
            androidx.compose.material3.Button(
                onLogReal, Modifier.weight(1f).height(42.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
            ) { Text("+ Log real food") }
        }
        Text("Logging real food for this day replaces the estimate.", style = MaterialTheme.typography.bodySmall, color = c.muted)
    }
}

/** "Edit number": the estimated day's kcal. */
@Composable
private fun EstimateDialog(entry: FoodEntry, onDismiss: () -> Unit, onSave: (Float) -> Unit) {
    var text by remember { mutableStateOf(entry.kcal.roundToInt().toString()) }
    val kcal = text.toNumber()?.takeIf { it in 0f..10_000f }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.name) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                text, { text = it }, singleLine = true, label = { Text("kcal") }, isError = kcal == null,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            )
        },
        confirmButton = { TextButton({ kcal?.let(onSave) }, enabled = kcal != null) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** Exact amount for a logged food, with − and + one portion. */
@Composable
private fun AmountDialog(entry: FoodEntry, onDismiss: () -> Unit, onSave: (Float) -> Unit) {
    val unit = if (entry.unit == "item") "×" else "g / ml"
    var text by remember { mutableStateOf(entry.grams.clean()) }
    val amount = text.toNumber()?.takeIf { it > 0f && it <= 10_000f }
    fun bump(by: Float) { text = maxOf(entry.step, (amount ?: entry.grams) + by).clean() }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton({ bump(-entry.step) }) { Icon(Icons.Rounded.Remove, "Less") }
                    androidx.compose.material3.OutlinedTextField(
                        text, { text = it }, singleLine = true, label = { Text(unit) }, isError = amount == null,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    FilledTonalIconButton({ bump(entry.step) }) { Icon(Icons.Rounded.Add, "More") }
                }
                val preview = amount?.let { entry.withAmount(it) }
                if (preview != null) {
                    Text(
                        "%,d kcal".format(preview.kcal.roundToInt()),
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton({ amount?.let(onSave) }, enabled = amount != null) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
