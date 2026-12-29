package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.DayStatus
import com.mrboora.plate.data.DaySummary
import com.mrboora.plate.data.Micro
import com.mrboora.plate.data.NutrientGoals
import com.mrboora.plate.data.NutrientsDay
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.weight
import com.mrboora.plate.ui.components.LocalUnits
import com.mrboora.plate.ui.components.OneLineText
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.components.ProgressRing
import com.mrboora.plate.ui.components.StatusColors
import com.mrboora.plate.ui.components.reduceMotion
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** What the slides on Progress need: the person's targets, the forecast and each day's nutrients. */
class ProgressNutrients(
    val goals: NutrientGoals,
    val forecast: ForecastInput,
    val days: suspend (from: Long, to: Long) -> Map<Long, NutrientsDay.DayInfo>,
)

/**
 * The calendar card with nutrients behind it (board NutriClear, Boora's OK Dec 23; premium): the
 * calorie month, one nutrient's month, and the last 7 days. The card is as tall as its tallest
 * slide on all of them, and both months start at the same spot, so nothing jumps.
 */
@Composable
internal fun ProgressSlides(
    p: ProgressNutrients, byDay: Map<Long, DaySummary>, profile: Profile, currentKg: Float, startKg: Float,
    onOpenDay: (Long) -> Unit, modifier: Modifier = Modifier,
) {
    val c = Plate.colors
    val today = LocalDate.now()
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var nutrient by rememberSaveable { mutableStateOf(NutrientsDay.PROGRESS.first()) }
    var chosen by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    val ym = YearMonth.parse(month)
    val first = ym.atDay(1).toEpochDay()
    val days = produceState(emptyMap<Long, NutrientsDay.DayInfo>(), month, byDay) { value = p.days(first, ym.atEndOfMonth().toEpochDay()) }.value
    val week = produceState(emptyMap<Long, NutrientsDay.DayInfo>(), byDay) { value = p.days(today.toEpochDay() - 6, today.toEpochDay()) }.value
    fun pickMonth(to: YearMonth) {
        month = to.toString()
        chosen = if (to == YearMonth.from(today)) today.toEpochDay() else to.atEndOfMonth().toEpochDay()
    }

    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    val still = reduceMotion()
    fun go(page: Int) { scope.launch { if (still) pager.scrollToPage(page) else pager.animateScrollToPage(page) } }
    // The part above each month is as tall on both slides, so the months line up.
    val top = Modifier.fillMaxWidth().height(LocalDensity.current.fontScale.let { if (it > 1.15f) 96.dp * it else 74.dp })
    PlateCard(modifier, padding = 0.dp) {
        Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Calendar", "Nutrients").forEachIndexed { i, label ->
                val on = (pager.targetPage > 0) == (i == 1)
                Text(
                    label, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (on) c.track else Color.Transparent)
                        .selectable(on, role = Role.Tab) { go(i) }.padding(horizontal = 16.dp).wrapContentHeight(),
                )
            }
        }
        // All three stay laid out: the pager is then as tall as the tallest.
        HorizontalPager(pager, beyondViewportPageCount = 2, verticalAlignment = Alignment.Top) { page ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                when (page) {
                    0 -> CalorieSlide(p, days, byDay, profile, currentKg, startKg, ym, ::pickMonth, onOpenDay, top)
                    1 -> NutrientSlide(p.goals, days, nutrient, { nutrient = it }, ym, ::pickMonth, chosen, { chosen = it }, onOpenDay, { go(2) }, top)
                    else -> WeekSlide(p.goals, week, today) { go(1) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            repeat(3) { i ->
                val on = pager.targetPage == i
                Box(Modifier.width(if (on) 20.dp else 7.dp).height(7.dp).clip(CircleShape).background(if (on) c.accent else c.track))
            }
        }
    }
}

@Composable
private fun ColumnScope.CalorieSlide(
    p: ProgressNutrients, days: Map<Long, NutrientsDay.DayInfo>, byDay: Map<Long, DaySummary>, profile: Profile, currentKg: Float, startKg: Float,
    ym: YearMonth, onMonth: (YearMonth) -> Unit, onOpenDay: (Long) -> Unit, top: Modifier,
) {
    val c = Plate.colors
    val u = LocalUnits.current
    // Under 18 there's no goal or forecast above the month: what was good in its food, at the same height.
    val plain = com.mrboora.plate.data.Nutrition.noTarget(profile)
    if (plain) {
        val good = NutrientsDay.goodInMonth(days.values, p.goals)
        Column(top, verticalArrangement = Arrangement.Center) {
            Text(
                if (good.isEmpty()) "YOUR FOOD DIARY" else good.joinToString(", ") { NutrientsDay.name(it) }.uppercase(),
                style = PosterType.number.copy(fontSize = 22.sp, lineHeight = 24.sp),
            )
            Text(
                if (good.isEmpty()) "What you ate, day by day" else "Good in your food ${if (ym == YearMonth.now()) "this" else "that"} month",
                style = MaterialTheme.typography.bodySmall, color = c.muted,
            )
        }
    } else {
    val now = rememberForecast(profile, currentKg, p.forecast)
    val (title, line) = goalWords(profile, currentKg, now, p.forecast.today, u)
    Row(top, verticalAlignment = Alignment.CenterVertically) {
        val (progress, inside) = goalRing(profile, startKg, currentKg, u)
        ProgressRing(progress, Modifier.size(54.dp), stroke = 6.dp) {
            Text(inside, style = PosterType.number.copy(fontSize = 14.sp, lineHeight = 15.sp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = PosterType.number.copy(fontSize = 22.sp, lineHeight = 24.sp))
            // Both forecasts and the date, in one place.
            val ahead = if (now.empty) "" else "${u.weight(now.result.in4Weeks)} in 4 weeks, ${u.weight(now.result.in12Weeks)} in 12 weeks"
            Text(
                if (ahead.isEmpty() || line.isEmpty()) ahead + line else if (line.startsWith("at ")) "$ahead, $line" else "$ahead. $line",
                style = MaterialTheme.typography.bodySmall, color = c.muted,
            )
        }
    }
    }
    MonthHeader(ym, onTargetLine(ym, byDay, plain), headerLines(), onMonth)
    CalorieGrid(ym, byDay, onOpenDay, sixRows = true, plain = plain)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        StatusKey(Modifier.weight(1f), plain)
        if (!plain) Text("Tap a day", style = MaterialTheme.typography.labelSmall, color = c.muted)
    }
}

@Composable
private fun NutrientSlide(
    goals: NutrientGoals, days: Map<Long, NutrientsDay.DayInfo>, m: Micro, onNutrient: (Micro) -> Unit,
    ym: YearMonth, onMonth: (YearMonth) -> Unit, chosen: Long, onChoose: (Long) -> Unit, onOpenDay: (Long) -> Unit, onWeek: () -> Unit, top: Modifier,
) {
    val c = Plate.colors
    fun known(n: Micro) = days.values.count { it.mark(n, goals).let { k -> k == NutrientsDay.Mark.ENOUGH || k == NutrientsDay.Mark.UNDER } }
    fun enough(n: Micro) = days.values.count { it.mark(n, goals) == NutrientsDay.Mark.ENOUGH }
    Row(top, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        NutrientsDay.PROGRESS.forEach { n ->
            val k = known(n)
            val e = enough(n)
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (n == m) c.track else Color.Transparent)
                    .selectable(n == m, role = Role.Tab) { onNutrient(n) }.padding(vertical = 4.dp, horizontal = 2.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "${NutrientsDay.name(n)}, enough on $e of $k days" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ProgressRing(if (k == 0) 0f else e.toFloat() / k, Modifier.size(42.dp), stroke = 5.dp, color = c.good, track = StatusColors.soft(DayStatus.UNDER, c)) {
                    Text(if (k == 0) "–" else "$e", style = PosterType.number.copy(fontSize = 15.sp, lineHeight = 16.sp))
                }
                OneLineText(NutrientsDay.name(n), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    val said = nutrientWord(m)
    MonthHeader(ym, if (known(m) == 0) "Not enough info on $said yet" else "Enough on ${NutrientsDay.ofDays(enough(m), known(m))} of $said", headerLines(), onMonth)
    MonthGrid(ym, sixRows = true, chosen = LocalDate.ofEpochDay(chosen), onDay = onChoose) { date ->
        when (days[date.toEpochDay()]?.mark(m, goals) ?: NutrientsDay.Mark.NOT_LOGGED) {
            NutrientsDay.Mark.ENOUGH -> DayLook(StatusColors.soft(DayStatus.ON_TARGET, c), c.good, "enough")
            NutrientsDay.Mark.UNDER -> DayLook(StatusColors.soft(DayStatus.UNDER, c), c.water, "under")
            NutrientsDay.Mark.ESTIMATED -> DayLook(null, c.muted, "estimated", dashed = true)
            NutrientsDay.Mark.UNKNOWN -> DayLook(null, c.muted, "not enough info")
            NutrientsDay.Mark.NOT_LOGGED -> DayLook(null, c.muted, "not logged")
        }
    }
    val info = days[chosen]
    val day = LocalDate.ofEpochDay(chosen).format(DateTimeFormatter.ofPattern("MMM d"))
    val words = when (info?.mark(m, goals)) {
        null, NutrientsDay.Mark.NOT_LOGGED -> "nothing logged"
        NutrientsDay.Mark.ESTIMATED -> "an estimated day"
        NutrientsDay.Mark.UNKNOWN -> "not enough info"
        else -> "${NutrientsDay.number(info.today.totals[m.key] ?: 0f)} of ${NutrientsDay.number(goals.target(m))} ${m.unit}"
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$day: ${words.substringBeforeLast(' ')}\u00A0${words.substringAfterLast(' ')}\u00A0›", style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClickLabel = "Open this day") { onOpenDay(chosen) }.wrapContentHeight(),
        )
        TextButton(onWeek, Modifier.heightIn(min = 48.dp)) { Text("Last 7 days ›") }
    }
}

@Composable
private fun WeekSlide(goals: NutrientGoals, week: Map<Long, NutrientsDay.DayInfo>, today: LocalDate, onMonth: () -> Unit) {
    val c = Plate.colors
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Last 7 days", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        TextButton(onMonth, Modifier.heightIn(min = 48.dp)) { Text("‹ Month") }
    }
    NutrientsDay.PROGRESS.forEachIndexed { i, m ->
        val marks = (6 downTo 0).map { back -> today.minusDays(back.toLong()).let { it to (week[it.toEpochDay()]?.mark(m, goals) ?: NutrientsDay.Mark.NOT_LOGGED) } }
        val enough = marks.count { it.second == NutrientsDay.Mark.ENOUGH }
        val known = enough + marks.count { it.second == NutrientsDay.Mark.UNDER }
        if (i > 0) HorizontalDivider(color = c.line)
        Column(
            Modifier.fillMaxWidth().padding(vertical = 9.dp).clearAndSetSemantics {
                contentDescription = NutrientsDay.name(m) + ", enough on " + NutrientsDay.ofDays(enough, known)
            },
        ) {
            Row {
                Text(NutrientsDay.name(m), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(if (known == 0) NutrientsDay.NO_INFO else "$enough of $known", style = MaterialTheme.typography.titleSmall)
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                marks.forEach { (date, mark) ->
                    val shape = RoundedCornerShape(14.dp)
                    Box(
                        // Today's outline sits just outside, so every day stays the same size.
                        Modifier.weight(1f).drawBehind {
                            if (date == today) {
                                val out = 2.dp.toPx()
                                drawRoundRect(
                                    c.ink, Offset(-out, -out), Size(size.width + 2 * out, size.height + 2 * out), CornerRadius(16.dp.toPx()),
                                    style = Stroke(1.5.dp.toPx()),
                                )
                            }
                        }.clip(shape)
                            .background(
                                when (mark) {
                                    NutrientsDay.Mark.ENOUGH -> StatusColors.soft(DayStatus.ON_TARGET, c)
                                    NutrientsDay.Mark.UNDER -> StatusColors.soft(DayStatus.UNDER, c)
                                    else -> Color.Transparent
                                },
                            )
                            .let {
                                when {
                                    mark == NutrientsDay.Mark.UNDER -> it.border(1.5.dp, c.water, shape)
                                    mark == NutrientsDay.Mark.ESTIMATED -> it.dashedBorder(c.muted, 14.dp)
                                    else -> it
                                }
                            }.padding(vertical = 7.dp, horizontal = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        OneLineText(
                            date.format(DateTimeFormatter.ofPattern("EEE", java.util.Locale.ENGLISH)), style = MaterialTheme.typography.labelMedium,
                            color = when (mark) { NutrientsDay.Mark.ENOUGH -> c.good; NutrientsDay.Mark.UNDER -> c.water; else -> c.muted },
                        )
                    }
                }
            }
        }
    }
    Text("Green: enough. Blue: under. Dashed: estimated. Plain: no info.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp))
}

/** With large text the line under the month wraps: both months keep room for it, so they start at one height. */
@Composable
private fun headerLines() = LocalDensity.current.fontScale.let { if (it > 1.7f) 3 else if (it > 1.15f) 2 else 1 }

/** "vitamin D", "iron": the name inside a sentence. */
private fun nutrientWord(m: Micro) = NutrientsDay.name(m).replaceFirstChar { it.lowercase() }
