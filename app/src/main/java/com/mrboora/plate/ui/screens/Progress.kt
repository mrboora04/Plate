package com.mrboora.plate.ui.screens

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.rounded.Visibility
import com.mrboora.plate.ui.components.StatusColors
import com.mrboora.plate.ui.components.LocalUnits
import com.mrboora.plate.data.weightValue
import com.mrboora.plate.data.kgFrom
import com.mrboora.plate.data.weight
import com.mrboora.plate.data.volume
import com.mrboora.plate.data.num1
import com.mrboora.plate.ui.components.MenuLine
import androidx.compose.ui.unit.sp
import com.mrboora.plate.ui.theme.PosterType
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.DayStatus
import com.mrboora.plate.data.DayTone
import com.mrboora.plate.data.UnderSteps
import com.mrboora.plate.data.DaySummary
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Targets
import com.mrboora.plate.data.WeightEntry
import com.mrboora.plate.ui.components.Eyebrow
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.components.TABULAR
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

private val tab = TextStyle(fontFeatureSettings = TABULAR)

@Composable
fun ProgressScreen(
    profile: Profile,
    targets: Targets,
    weights: List<WeightEntry>,
    history: List<DaySummary>,
    contentPadding: PaddingValues,
    onLog: (Float) -> Unit,
    onDelete: (WeightEntry) -> Unit,
    onOpenDay: (Long) -> Unit = {},
    /** Selfie compare card; empty to leave it out. */
    selfies: @Composable () -> Unit = {},
    /** Opened from the "Log weight" shortcut: show the weight dialog straight away. */
    startLogging: Boolean = false,
    /** Days with a selfie: their cards show it, blurred until tapped. */
    selfieDays: Set<Long> = emptySet(),
    selfieVersion: Int = 0,
    /** Selfies may be shown (the screen lock was passed, if it's on). */
    selfiesUnlocked: Boolean = false,
    onUnlockSelfies: () -> Unit = {},
    /** Cards whose selfie starts out shown (screenshots). */
    selfiesOpen: Set<Long> = emptySet(),
    /** Where "Your log vs your scale" stands, for its row on the weight card; null leaves the row out. */
    logScaleSays: String? = null,
    /** That row's pop-up, given what opens the weight dialog. */
    logScale: @Composable (onAddWeight: () -> Unit) -> Unit = {},
    /** Premium: the calendar card slides on to nutrients (board NutriClear); null keeps the calendar alone. */
    slides: ProgressNutrients? = null,
    /** The aim a day had, for one that wasn't the regular one; null uses [targets] for every day. */
    aimOn: ((Long) -> Int?)? = null,
) {
    val c = Plate.colors
    var logging by remember { mutableStateOf(startLogging) }
    var comparing by rememberSaveable { mutableStateOf(false) }
    var weightOpen by rememberSaveable { mutableStateOf(false) }
    var shown by rememberSaveable { mutableStateOf(14) }
    val byDay = remember(history) { history.associateBy { it.day } }
    val noTarget = com.mrboora.plate.data.Nutrition.noTarget(profile)
    val current = weights.lastOrNull()?.kg ?: profile.weightKg
    val start = com.mrboora.plate.data.StartWeight.get(androidx.compose.ui.platform.LocalContext.current) ?: weights.firstOrNull()?.kg ?: profile.weightKg
    // Day cards whose selfie was tapped open. They blur again when Plate leaves the screen.
    // A day under half of resting energy is almost always half-logged, unless they chose to count those.
    val minKcal = if (slides?.forecast?.includeLow == true) 0f else com.mrboora.plate.data.Forecast.halfLoggedBelow(profile, current)
    val openSelfies = remember { androidx.compose.runtime.mutableStateListOf<Long>().apply { addAll(selfiesOpen) } }
    com.mrboora.plate.ui.components.SecureWhile(selfiesUnlocked && openSelfies.isNotEmpty())

    LazyColumn(contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                LoggedDays(history)
            }
        }
        item {
            if (slides == null) MonthCalendar(byDay, onOpenDay, noTarget, minKcal, Modifier.padding(horizontal = 16.dp))
            else ProgressSlides(slides, byDay, profile, current, start, minKcal, onOpenDay, Modifier.padding(horizontal = 16.dp))
        }
        item {
            WeightCard(
                current, start, profile.goalWeightKg.takeUnless { noTarget }, weights, weightOpen,
                onToggle = { weightOpen = !weightOpen }, onLog = { logging = true }, onDelete = onDelete,
                modifier = Modifier.padding(horizontal = 16.dp), logScaleSays = logScaleSays.takeUnless { noTarget }, onLogScale = { comparing = true },
            )
        }
        item { selfies() }
        if (history.isEmpty()) {
            item {
                Text(
                    if (noTarget) "Your days will show up here as you log food." else "Your days will show up here as you log food: what you ate, and whether you hit your target.",
                    style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        } else {
            item { Eyebrow("Your days", Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
            items(history.take(shown), key = { it.day }) { d ->
                val hasSelfie = d.day in selfieDays
                DayCard(
                    d, if (noTarget) null else aimOn?.invoke(d.day) ?: targets.kcal, { onOpenDay(d.day) }, Modifier.padding(horizontal = 16.dp), minKcal = minKcal,
                    selfie = if (!hasSelfie) null else SelfieThumb(
                        version = selfieVersion,
                        shown = selfiesUnlocked && d.day in openSelfies,
                        onTap = {
                            // One tap shows it (asking for the screen lock first if it's on); the next blurs it.
                            if (d.day in openSelfies && selfiesUnlocked) openSelfies.remove(d.day)
                            else { if (d.day !in openSelfies) openSelfies.add(d.day); if (!selfiesUnlocked) onUnlockSelfies() }
                        },
                    ),
                )
            }
            if (history.size > shown) {
                item {
                    TextButton({ shown += 14 }, Modifier.padding(horizontal = 12.dp)) { Text("Show earlier days") }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }

    if (comparing && logScaleSays != null) ProfileSheet("Your log vs your scale", { comparing = false }) { logScale { comparing = false; logging = true } }

    if (logging) {
        val u = LocalUnits.current
        var text by remember { mutableStateOf(u.weightValue(current).clean()) }
        val kg = text.toNumber()?.let(u::kgFrom)?.takeIf { it in 30f..350f }
        AlertDialog(
            onDismissRequest = { logging = false },
            title = { Text("Today's weight") },
            text = {
                OutlinedTextField(
                    text, { text = it }, label = { Text("Weight (${u.weight.label})") }, singleLine = true, isError = kg == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            },
            confirmButton = { TextButton({ kg?.let(onLog); logging = false }, enabled = kg != null) { Text("Save") } },
            dismissButton = { TextButton({ logging = false }) { Text("Cancel") } },
        )
    }
}

/** How many days this month have food in them (boards TeenRest, RedLine). Nothing to keep up or lose. */
@Composable
private fun LoggedDays(history: List<DaySummary>) {
    val c = Plate.colors
    val month = YearMonth.now()
    val n = history.count { !it.estimated && YearMonth.from(LocalDate.ofEpochDay(it.day)) == month }
    if (n == 0) {
        Text("YOUR FOOD DIARY", style = PosterType.title)
        Text("Log a food and it shows here.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
    } else Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Text("$n", style = PosterType.hero.copy(fontSize = 60.sp, lineHeight = 60.sp), color = c.accent)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(if (n == 1) "DAY LOGGED" else "DAYS LOGGED", style = PosterType.section.copy(fontSize = 20.sp, lineHeight = 22.sp))
            Text("This month.", style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
    }
}

/** This month as dots: green on target, four reds over, four blues under, an outline for very little logged. [plain]: one colour for a logged day. */
@Composable
private fun MonthCalendar(byDay: Map<Long, DaySummary>, onOpenDay: (Long) -> Unit, plain: Boolean, minKcal: Float, modifier: Modifier) {
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val ym = YearMonth.parse(month)
    PlateCard(modifier) {
        MonthHeader(ym, monthLine(ym, byDay)) { month = it.toString() }
        CalorieGrid(ym, byDay, onOpenDay, minKcal, plain = plain)
        StatusKey(Modifier.padding(top = 10.dp), plain)
    }
}

/** What stands under the month's name. */
internal fun monthLine(ym: YearMonth, byDay: Map<Long, DaySummary>): String =
    if ((1..ym.lengthOfMonth()).none { byDay[ym.atDay(it).toEpochDay()] != null }) "Nothing logged yet" else "Tap a day to see its food"

/** The month's name, a line about it, and the arrows. */
@Composable
internal fun MonthHeader(ym: YearMonth, line: String, lines: Int = 1, onMonth: (YearMonth) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            com.mrboora.plate.ui.components.WholeWordsText(ym.format(DateTimeFormatter.ofPattern("MMMM yyyy")), style = MaterialTheme.typography.titleLarge)
            Text(line, style = MaterialTheme.typography.bodySmall.merge(tab), color = Plate.colors.muted, minLines = lines)
        }
        IconButton({ onMonth(ym.minusMonths(1)) }) { Icon(Icons.Rounded.ChevronLeft, "Previous month") }
        IconButton({ onMonth(ym.plusMonths(1)) }, enabled = ym < YearMonth.now()) { Icon(Icons.Rounded.ChevronRight, "Next month") }
    }
}

/** How a day looks on a month grid; [fill] null leaves it uncoloured. */
internal class DayLook(val fill: Color?, val text: Color, val says: String, val dashed: Boolean = false, val outline: Boolean = false)

/** The month itself. [sixRows] keeps its height the same in every month: five rows sit a little further apart than six. */
@Composable
internal fun MonthGrid(ym: YearMonth, sixRows: Boolean = false, chosen: LocalDate = LocalDate.now(), onDay: (Long) -> Unit, look: (LocalDate) -> DayLook) {
    val c = Plate.colors
    val today = LocalDate.now()
    val lead = ym.atDay(1).dayOfWeek.value % 7 // Sunday first
    val days = ym.lengthOfMonth()
    Row(Modifier.padding(top = if (sixRows) 4.dp else 10.dp)) {
        listOf("S", "M", "T", "W", "T", "F", "S").forEach {
            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = c.muted)
        }
    }
    Column(if (sixRows) Modifier.padding(top = 4.dp).height(210.dp) else Modifier, verticalArrangement = if (sixRows) Arrangement.SpaceBetween else Arrangement.Top) {
      for (row in 0 until (lead + days + 6) / 7) {
        Row(Modifier.padding(top = if (sixRows) 0.dp else 6.dp)) {
            for (col in 0 until 7) {
                val n = row * 7 + col - lead + 1
                Box(if (sixRows) Modifier.weight(1f).height(34.dp) else Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                    if (n in 1..days) {
                        val date = ym.atDay(n)
                        val future = date.isAfter(today)
                        val l = look(date)
                        Box(
                            Modifier.size(34.dp).clip(CircleShape)
                                .background(if (future) Color.Transparent else l.fill ?: Color.Transparent)
                                .let { if (l.dashed) it.dashedBorder(c.muted, 17.dp) else if (l.outline && date != chosen) it.border(1.5.dp, c.muted, CircleShape) else it }
                                .let { if (date == chosen) it.border(2.dp, c.ink, CircleShape) else it }
                                .let { if (!future) it.clickable { onDay(date.toEpochDay()) } else it }
                                .semantics { contentDescription = "${date.format(DateTimeFormatter.ofPattern("MMMM d"))}, ${l.says}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "$n", style = MaterialTheme.typography.labelMedium.merge(tab),
                                color = if (future) c.muted.copy(alpha = 0.5f) else l.text,
                                fontWeight = if (date == today) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
      }
    }
}

/** The calorie month: each day in its status colour. */
@Composable
internal fun CalorieGrid(ym: YearMonth, byDay: Map<Long, DaySummary>, onOpenDay: (Long) -> Unit, minKcal: Float, sixRows: Boolean = false, plain: Boolean = false) {
    val c = Plate.colors
    MonthGrid(ym, sixRows, onDay = onOpenDay) { date ->
        val sum = byDay[date.toEpochDay()]
        // An estimated day: a dashed ring, never a status colour (mockup, Dec 8).
        if (sum == null) DayLook(null, c.muted, "not logged")
        else if (sum.estimated) DayLook(null, c.muted, "estimated", dashed = true)
        else if (plain) DayLook(c.track, c.ink, "logged")
        else {
            // The number stays ink on every colour (board SoftSteps).
            val tone = DayTone.of(sum, LocalDate.now().toEpochDay(), minKcal)
            val fill = when (tone) {
                DayTone.ON_TARGET -> StatusColors.soft(DayStatus.ON_TARGET, c)
                DayTone.OVER -> StatusColors.red(sum.over, c).fill
                DayTone.UNDER -> StatusColors.blue(UnderSteps.of(sum.kcal, sum.goal), c).fill
                DayTone.LITTLE, DayTone.OPEN -> null
            }
            DayLook(fill, c.ink, toneSays(tone, sum.kcal, sum.goal), outline = tone == DayTone.LITTLE)
        }
    }
}

/** "360 over your goal": on a day card, and read out for a day on the calendar. */
private fun toneSays(tone: DayTone, kcal: Float, goal: Int): String = ((if (kcal.isFinite()) kcal.roundToInt() else 0) - goal).let { diff ->
    when (tone) {
        DayTone.ON_TARGET -> "on target"
        DayTone.OVER -> "%,d over your goal".format(diff)
        DayTone.UNDER -> "%,d under your goal".format(-diff)
        DayTone.LITTLE -> "very little logged"
        DayTone.OPEN -> "%,d left".format(-diff)
    }
}

/** What the colours mean: one bar from a lot under to a lot over, as wide as the month (board SoftSteps). */
@Composable
internal fun StatusKey(modifier: Modifier = Modifier, plain: Boolean = false) {
    val c = Plate.colors
    val small = MaterialTheme.typography.labelSmall
    if (plain) Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c.track).border(1.dp, c.muted, CircleShape))
        Text(" Logged", style = small, color = c.muted)
    } else Column(modifier.padding(horizontal = 6.dp)) {
        @Composable fun Part(colors: List<Color>, width: Modifier) = Row(width.height(10.dp).clip(RoundedCornerShape(5.dp))) {
            colors.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Part((4 downTo 1).map { StatusColors.blue(it, c).fill }, Modifier.weight(1f))
            Part(listOf(StatusColors.soft(DayStatus.ON_TARGET, c)), Modifier.width(64.dp))
            Part((1..4).map { StatusColors.red(it, c).fill }, Modifier.weight(1f))
        }
        Row(Modifier.padding(top = 6.dp)) {
            Text("Under", Modifier.weight(1f), style = small, color = c.ink)
            Text("On target", Modifier.weight(1f), textAlign = TextAlign.Center, style = small, color = c.ink)
            Text("Over", Modifier.weight(1f), textAlign = TextAlign.End, style = small, color = c.ink)
        }
        // Always there, so the card keeps its height from month to month.
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.size(13.dp).border(1.5.dp, c.muted, CircleShape))
            Text("Very little logged", style = small, color = c.muted)
        }
    }
}

/** Weight now and the change, with the trend line and weigh-ins one tap away. No [goal]: only the weight and its line. */
@Composable
private fun WeightCard(
    current: Float, start: Float, goal: Float?, weights: List<WeightEntry>, open: Boolean,
    onToggle: () -> Unit, onLog: () -> Unit, onDelete: (WeightEntry) -> Unit, modifier: Modifier,
    logScaleSays: String? = null, onLogScale: () -> Unit = {},
) {
    val c = Plate.colors
    val u = LocalUnits.current
    val change = current - start
    PlateCard(modifier.animateContentSize()) {
        Row(Modifier.clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Eyebrow("Weight")
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(num1(u.weightValue(current)), style = PosterType.number.copy(fontSize = 34.sp, lineHeight = 32.sp))
                    Text(" ${u.weight.label.uppercase()}", style = PosterType.index, color = c.muted, modifier = Modifier.padding(bottom = 3.dp))
                }
            }
            val sign = if (change > 0) "+" else if (change < 0) "−" else "±"
            if (goal == null) Spacer(Modifier.weight(1f)) else Text(
                "$sign${u.weight(abs(change))} since you started\ngoal ${u.weight(goal)}", Modifier.weight(1f).padding(start = 12.dp), textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodySmall.merge(tab), color = c.muted,
            )
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                if (open) "Hide weight trend" else "Show weight trend",
                tint = c.muted,
                modifier = Modifier.padding(start = 8.dp).let { if (open) it.then(Modifier) else it },
            )
        }
        Spacer(Modifier.height(10.dp))
        // Under two weights it's a sentence, not a chart: let it grow with the text size instead of clipping.
        WeightChart(weights, goal, Modifier.fillMaxWidth().let { if (weights.size < 2) it.heightIn(min = 56.dp) else it.height(if (open) 150.dp else 56.dp) })
        Spacer(Modifier.height(10.dp))
        Button(onLog, Modifier.fillMaxWidth()) { Text("Log today’s weight") }
        if (logScaleSays != null) {
            HorizontalDivider(Modifier.padding(top = 12.dp), color = c.line)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onLogScale),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Your log vs your scale", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("$logScaleSays ›", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
        }
        if (open && weights.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            weights.reversed().take(30).forEach { w ->
                HorizontalDivider(color = c.line)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(LocalDate.ofEpochDay(w.day).format(DateTimeFormatter.ofPattern("EEE, MMM d")), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(u.weight(w.kg), style = MaterialTheme.typography.titleSmall.merge(tab))
                    IconButton({ onDelete(w) }) { Icon(Icons.Rounded.Close, "Delete weigh-in", tint = c.muted) }
                }
            }
        }
    }
}

/** A day's selfie on its card: shown sharp or blurred, and what a tap does. */
internal class SelfieThumb(val version: Int, val shown: Boolean, val onTap: () -> Unit)

/** One day: eaten vs target, hit or missed, what was eaten, and the rest of the day's numbers. No [target]: the foods first, on a plain card. */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun DayCard(day: DaySummary, target: Int?, onOpen: () -> Unit, modifier: Modifier, minKcal: Float = 0f, selfie: SelfieThumb? = null) {
    // A broken number (not a number, or infinite) must never close the app: show it as 0.
    fun ok(v: Float) = if (v.isNaN() || v.isInfinite()) 0f else v
    val d = day.copy(kcal = ok(day.kcal), protein = ok(day.protein), carbs = ok(day.carbs), fat = ok(day.fat), foods = day.foods.map { it.first to ok(it.second) })
    val c = Plate.colors
    val u = LocalUnits.current
    val tone = if (target == null || d.status == DayStatus.NOT_LOGGED) null else DayTone.of(d, LocalDate.now().toEpochDay(), minKcal)
    val step = when (tone) {
        DayTone.OVER -> StatusColors.red(d.over, c)
        DayTone.UNDER -> StatusColors.blue(UnderSteps.of(d.kcal, target ?: 0), c)
        else -> null
    }
    val diff = (d.kcal - (target ?: 0)).roundToInt()
    val bar = step?.bar ?: when (tone) { DayTone.ON_TARGET -> c.good; DayTone.OPEN -> c.accent; else -> c.muted }
    val badge = if (target == null) "${d.foods.size} food${if (d.foods.size == 1) "" else "s"}" else when (tone) {
        DayTone.ON_TARGET -> "✓ On target"
        null -> "Not logged"
        else -> toneSays(tone, d.kcal, target).replaceFirstChar(Char::uppercase)
    }
    val date = LocalDate.ofEpochDay(d.day)
    val title = when (d.day) {
        LocalDate.now().toEpochDay() -> "Today"
        LocalDate.now().toEpochDay() - 1 -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
    }
    // The whole card takes the day's colour, lightly; the badge and bar carry it strong.
    PlateCard(modifier.clickable(onClick = onOpen), padding = 16.dp, color = step?.card ?: if (tone == DayTone.ON_TARGET) StatusColors.soft(DayStatus.ON_TARGET, c) else c.card) {
        // With large text the badge goes under the day, so "Yesterday" never breaks in two.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.titleLarge)
            Text(
                badge, style = MaterialTheme.typography.labelLarge, color = if (tone == DayTone.ON_TARGET) c.good else c.ink,
                modifier = Modifier.align(Alignment.CenterVertically).clip(RoundedCornerShape(50)).background(if (step != null || tone == DayTone.ON_TARGET) c.card else c.track)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        val bits = buildList {
            add("P ${d.protein.roundToInt()} g · C ${d.carbs.roundToInt()} g · F ${d.fat.roundToInt()} g")
            if (d.waterMl > 0) add("💧 ${u.volume(d.waterMl)}")
            d.weightKg?.let { add("⚖ ${u.weight(it)}") }
        }
        val foods: @Composable () -> Unit = {
            Spacer(Modifier.height(6.dp))
            val names = d.foods.take(4).joinToString(" · ") { it.first }
            val more = d.foods.size - 4
            Text(
                if (more > 0) "$names  +$more more" else names,
                style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        val numbers: @Composable () -> Unit = if (target == null) {
            {
                if (d.foods.isNotEmpty()) foods()
                Spacer(Modifier.height(6.dp))
                Text("%,d kcal · ".format(d.kcal.roundToInt()) + bits.joinToString("   "), style = MaterialTheme.typography.bodySmall.merge(tab), color = c.muted)
            }
        } else {{
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("%,d".format(d.kcal.roundToInt()), style = PosterType.number.copy(fontSize = 34.sp, lineHeight = 32.sp))
                Text(" / %,d KCAL".format(target), style = PosterType.index, color = c.muted, modifier = Modifier.padding(bottom = 3.dp))
                Spacer(Modifier.weight(1f))
                if (d.status == DayStatus.ON_TARGET && diff < 0) {
                    Text("%,d left".format(-diff), style = MaterialTheme.typography.bodySmall.merge(tab), color = c.muted, modifier = Modifier.padding(bottom = 4.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            // Bar: filled to eaten / target, capped at 125% with the target marked.
            Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(if (step != null || tone == DayTone.ON_TARGET) c.card.copy(alpha = 0.7f) else c.track)) {
                Box(Modifier.fillMaxWidth((d.kcal / (target * 1.25f)).coerceIn(0f, 1f)).height(10.dp).clip(CircleShape).background(bar))
                Box(Modifier.fillMaxWidth(0.8f).height(10.dp)) {
                    Box(Modifier.align(Alignment.CenterEnd).width(2.dp).height(10.dp).background(c.ink.copy(alpha = 0.6f)))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(bits.joinToString("   "), style = MaterialTheme.typography.bodySmall.merge(tab), color = c.muted)
        }}
        if (selfie == null) numbers()
        else Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // That day's selfie, on the left: blurred until tapped, tap again to blur it.
            Box(
                Modifier.width(76.dp).aspectRatio(4f / 5f).clip(RoundedCornerShape(14.dp)).clickable(
                    onClickLabel = if (selfie.shown) "Hide selfie" else "Show selfie", onClick = selfie.onTap,
                ),
                contentAlignment = Alignment.Center,
            ) {
                com.mrboora.plate.ui.components.SelfiePicture(
                    d.day, selfie.version, revealed = selfie.shown, locked = false, onReveal = selfie.onTap,
                    modifier = Modifier.fillMaxSize(), badge = false,
                )
                if (!selfie.shown) Icon(Icons.Rounded.Visibility, null, tint = c.card, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).padding(bottom = 2.dp)) { numbers() }
        }
        if (target != null && d.foods.isNotEmpty()) {
            foods()
            if (d.status == DayStatus.OVER) {
                val (name, kcal) = d.foods.first()
                Text(
                    // The name goes next to the number, never inside the pattern: "Milk 2%" would break it.
                    "Biggest: $name (" + "%,d kcal)".format(kcal.roundToInt()),
                    style = MaterialTheme.typography.bodySmall.merge(tab), color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A thin line that draws itself in, like the ledger chart on the fintech plate. */
@Composable
private fun WeightChart(weights: List<WeightEntry>, goal: Float?, modifier: Modifier) {
    val c = Plate.colors
    val line = if (goal == null) c.muted else c.good
    val draw = remember { Animatable(0f) }
    LaunchedEffect(weights.size) { draw.snapTo(0f); draw.animateTo(1f, tween(1600, easing = FastOutSlowInEasing)) }
    if (weights.size < 2) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("Log your weight on two or more days to see a trend.", style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = TextAlign.Center)
        }
        return
    }
    Canvas(modifier) {
        val values = weights.map { it.kg } + listOfNotNull(goal)
        val lo = values.min() - 0.5f
        val hi = values.max() + 0.5f
        val d0 = weights.first().day
        val span = (weights.last().day - d0).coerceAtLeast(1)
        fun pt(w: WeightEntry) = Offset(
            (w.day - d0).toFloat() / span * size.width,
            size.height - (w.kg - lo) / (hi - lo) * size.height,
        )
        if (goal != null) {
            val gy = size.height - (goal - lo) / (hi - lo) * size.height
            drawLine(c.muted.copy(alpha = 0.5f), Offset(0f, gy), Offset(size.width, gy), 1.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        }
        val path = Path().apply { weights.forEachIndexed { i, w -> pt(w).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
        val measure = PathMeasure().apply { setPath(path, false) }
        val partial = Path()
        measure.getSegment(0f, measure.length * draw.value, partial, true)
        drawPath(partial, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        if (draw.value >= 1f) drawCircle(line, 5.dp.toPx(), pt(weights.last()))
    }
}
