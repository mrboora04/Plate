package com.mrboora.plate.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.mrboora.plate.ui.theme.PosterType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.produceState
import androidx.compose.foundation.Canvas
import kotlin.math.floor
import kotlin.math.ceil
import java.util.Locale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.MissedDays
import com.mrboora.plate.ui.theme.Plate
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private const val HOUR_DP = 60f

/** How far the line can be dragged from today, each way. */
internal const val LINE_DAYS = 7

/**
 * Foods by hour from today's midnight (yesterday's are below 0). Only those logged on the day they
 * are for: the others' time isn't known.
 */
internal fun loggedAround(entries: List<FoodEntry>, today: LocalDate = LocalDate.now()): List<Pair<Float, FoodEntry>> =
    entries.filter { it.unit != MissedDays.UNIT }.mapNotNull { e ->
        val at = Instant.ofEpochMilli(e.createdAt).atZone(ZoneId.systemDefault())
        if (at.toLocalDate().toEpochDay() == e.day) (e.day - today.toEpochDay()) * 24f + at.hour + at.minute / 60f to e else null
    }.sortedBy { it.first }

/** Foods logged within [TOGETHER] of each other are one dot, so none hides under another. */
internal fun dayDots(foods: List<Pair<Float, FoodEntry>>): List<Pair<Float, List<FoodEntry>>> {
    val dots = mutableListOf<Pair<Float, MutableList<FoodEntry>>>()
    foods.forEach { (hour, e) -> dots.lastOrNull()?.takeIf { hour - it.first < TOGETHER }?.second?.add(e) ?: dots.add(hour to mutableListOf(e)) }
    return dots
}
private const val TOGETHER = 1f / 3

/** Which dot's pop-up is open, by its first food. Today closes it on a tap anywhere else. */
internal class DayIsland {
    var picked by mutableStateOf<Long?>(null)
    /** The finger went down on the line itself, which looks after its own taps. */
    var onLine = false
    /** The line was dragged away from now: it names the day it's on, where the date was. */
    var away by mutableStateOf(false)
    /** The past day that was opened from the line, so the line stays with it (board LineOpens). */
    var opened by mutableStateOf<Long?>(null)
}

private val IslandEase = CubicBezierEasing(.45f, .05f, .25f, 1f)
private const val OPEN_MS = 640
private const val CLOSE_MS = 550
private const val SLIDE_MS = 430

/**
 * The days as one thin line above the date (boards DayLine and DayLoop): a wave up to now, a dot for
 * each food at the time it was logged. It carries on past midnight both ways. Drag to look along it;
 * tap a dot to see what it was. [shown] is the diary's day; the pill's name opens another one with [onOpen].
 */
@Composable
internal fun DayLine(entries: List<FoodEntry>, modifier: Modifier = Modifier, now: LocalTime? = null, island: DayIsland = remember { DayIsland() }, shown: Long = LocalDate.now().toEpochDay(), onOpen: (Long) -> Unit = {}) {
    val c = Plate.colors
    val density = LocalDensity.current
    // The time is written under the line, so it keeps up while Today is open.
    val clock by produceState(LocalTime.now()) {
        while (true) { delay(60_000L - System.currentTimeMillis() % 60_000L + 50L); value = LocalTime.now() }
    }
    val time = now ?: clock
    val at = time.hour + time.minute / 60f
    val today = LocalDate.now()
    val foods = remember(entries, today) { loggedAround(entries, today) }
    val dots = remember(foods) { dayDots(foods) }
    val first = -24f * LINE_DAYS
    val last = 24f * (LINE_DAYS + 1)
    var moved by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableFloatStateOf(0f) }
    var picked by island::picked
    val scope = rememberCoroutineScope()
    val centre = (moved ?: at).coerceIn(first, last)
    val onDay = floor(centre / 24f).toInt()
    val shownDay = (shown - today.toEpochDay()).toInt()
    // On an opened day the line rests anywhere in that day; on today, at the time now.
    val away = if (shownDay == 0) abs(centre - at) > 0.1f else onDay != shownDay
    fun toNow() { scope.launch { animate(centre, at, animationSpec = tween(SLIDE_MS, easing = IslandEase)) { v, _ -> moved = v }; moved = null } }
    // Back on today by its own button: the line goes back too.
    var before by remember { mutableStateOf(shownDay) }
    LaunchedEffect(shownDay) { if (before != 0 && shownDay == 0 && moved != null) toNow(); before = shownDay }
    SideEffect { island.away = away }
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = c.muted, fontSize = 11.sp)
    val dayStyle = labelStyle.copy(color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    // Large text: every second hour, when two names wouldn't fit side by side.
    val everyHours = if (measurer.measure("12 PM", labelStyle).size.width / density.density > HOUR_DP * 0.7f) 2 else 1
    val had = foods.count { it.first >= 0f }
    val high = 34.dp + with(density) { 14.sp.toDp() }
    Box(modifier.fillMaxWidth().zIndex(1f)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(high).semantics { contentDescription = "Your day so far, $had food${if (had == 1) "" else "s"} logged" }
                .pointerInput(island) { awaitEachGesture { awaitFirstDown(false, PointerEventPass.Initial); island.onLine = true } }
                .pointerInput(island) { detectTapGestures { island.picked = null } }
                .draggable(
                    rememberDraggableState { px -> moved = ((moved ?: at) - px / density.density / HOUR_DP).coerceIn(first, last) },
                    Orientation.Horizontal, onDragStarted = { dragging = 1f; picked = null }, onDragStopped = { dragging = 0f },
                ),
        ) {
            val mid = maxWidth.value / 2
            fun x(h: Float) = mid + (h - centre) * HOUR_DP
            Canvas(Modifier.fillMaxSize().clipToBounds()) {
                val d = density.density
                val half = size.width / 2 / d / HOUR_DP + 1
                val nowX = x(at) * d
                val nowText = measurer.measure(time.format(CLOCK), dayStyle.copy(color = c.muted))
                // An hour that would run into the time now isn't written.
                fun clear(px: Float, t: androidx.compose.ui.text.TextLayoutResult) = abs(px - nowX) > (t.size.width + nowText.size.width) / 2f + 5 * d
                drawText(nowText, topLeft = Offset(nowX - nowText.size.width / 2f, 32 * d))
                for (n in floor((centre - half) * 2).toInt()..ceil((centre + half) * 2).toInt()) {
                    val px = x(n / 2f) * d
                    val hour = Math.floorMod(n / 2, 24)
                    when {
                        n % 2 != 0 -> drawLine(c.line, Offset(px, 28 * d), Offset(px, 30 * d), 1.5f * d)
                        hour == 0 -> {
                            // Midnight says which day begins.
                            drawLine(c.muted, Offset(px, 8 * d), Offset(px, 30 * d), 2 * d)
                            val t = measurer.measure(today.plusDays(Math.floorDiv(n, 48).toLong()).format(MIDNIGHT), dayStyle)
                            if (clear(px, t)) drawText(t, topLeft = Offset(px - t.size.width / 2f, 32 * d))
                        }
                        else -> {
                            drawLine(c.line, Offset(px, 26 * d), Offset(px, 30 * d), 1.5f * d)
                            if (hour % everyHours == 0) {
                                val t = measurer.measure(hourText(hour), labelStyle)
                                if (clear(px, t)) drawText(t, topLeft = Offset(px - t.size.width / 2f, 32 * d))
                            }
                        }
                    }
                }
                val line = 3.5f * d
                val off = 10 * d
                if (nowX < size.width) drawLine(c.track, Offset(nowX.coerceAtLeast(-off), 17 * d), Offset(size.width + off, 17 * d), line, StrokeCap.Round)
                if (nowX > -off) {
                    val wave = Path()
                    var px = -off
                    // Counted from now, so the wave travels with the drag.
                    fun y(p: Float) = (17f + 3f * sin((p - nowX) / d / 5f)) * d
                    wave.moveTo(px, y(px))
                    val end = nowX.coerceAtMost(size.width + off)
                    while (px < end) { px = (px + 2 * d).coerceAtMost(end); wave.lineTo(px, y(px)) }
                    drawPath(wave, c.accent, style = Stroke(line, cap = StrokeCap.Round))
                }
                drawRoundRect(c.accent, Offset(nowX - 2 * d, 6 * d), Size(4 * d, 22 * d), CornerRadius(2 * d))
            }
            // Over the line, under the dots, so it grows out of the dot that was tapped.
            dots.firstOrNull { it.second.first().id == picked }.let { dot -> Island(dot?.let { x(it.first) }, dot?.second, maxWidth.value) }
            dots.forEach { (hour, had) ->
                val e = had.first()
                val px = x(hour)
                if (px in -10f..maxWidth.value + 10f) {
                    val on = picked == e.id
                    Box(
                        Modifier.offset(x = (px - 22).dp).size(44.dp, 34.dp)
                            .clickable(role = Role.Button) {
                                picked = if (on) null else e.id
                                // A dot at the very edge comes in a little, so the pop-up can reach it.
                                val wide = maxWidth.value
                                if (!on && (px < EDGE || px > wide - EDGE)) scope.launch {
                                    animate(centre, (centre + (px - px.coerceIn(EDGE, wide - EDGE)) / HOUR_DP).coerceIn(first, last), animationSpec = tween(SLIDE_MS, easing = IslandEase)) { v, _ -> moved = v }
                                }
                            }
                            .semantics { contentDescription = e.name + (if (had.size > 1) " and ${had.size - 1} more" else "") + ", ${timeText(e)}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(12.dp).clip(CircleShape).background(c.card).border(3.dp, c.accent, CircleShape),
                        )
                    }
                }
            }
        }
        if (picked == null && away) Row(
            Modifier.align(Alignment.TopCenter).wrapContentHeight(Alignment.Top, unbounded = true).offset(y = high + 6.dp)
                .clip(RoundedCornerShape(26.dp)).background(c.card).border(1.dp, c.line, RoundedCornerShape(26.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // A day that hasn't come has nothing to open.
            val opens = onDay <= 0 && onDay != shownDay
            Row(
                (if (opens) Modifier.clickable(role = Role.Button, onClickLabel = "Open this day") { onOpen(today.toEpochDay() + onDay) } else Modifier)
                    .heightIn(min = 48.dp).padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(awayText(onDay, today), style = MaterialTheme.typography.labelLarge, color = c.ink, maxLines = 1)
                if (opens) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = c.accent)
            }
            Box(
                Modifier.padding(start = 2.dp).clickable(role = Role.Button) {
                    if (shownDay != 0) onOpen(today.toEpochDay()) else toNow()
                }.heightIn(min = 48.dp).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Now", Modifier.clip(RoundedCornerShape(16.dp)).background(c.track).padding(horizontal = 14.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelLarge, color = c.accent,
                )
            }
        }
    }
}

private val CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val MIDNIGHT = DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH)

/** The day the line was dragged to: "Tomorrow, Fri Dec 25". */
internal fun awayText(days: Int, today: LocalDate): String {
    val date = today.plusDays(days.toLong()).format(DateTimeFormatter.ofPattern("EEE MMM d", Locale.ENGLISH))
    return when (days) { 0 -> "Today, $date"; 1 -> "Tomorrow, $date"; -1 -> "Yesterday, $date"; else -> date }
}

/** Nearer the screen's edge than this, the pop-up's neck can't reach a dot. */
private const val EDGE = 54f

/**
 * What a dot was (board DayIsland): a small island that grows out of the dot, with the time, the
 * calories and the food. Another dot keeps the island where it is; only its neck slides across.
 */
@Composable
private fun Island(dotX: Float?, foods: List<FoodEntry>?, screen: Float) {
    val c = Plate.colors
    val open = dotX != null && foods != null
    // Kept while it closes.
    var last by remember { mutableStateOf<Pair<Float, List<FoodEntry>>?>(null) }
    if (open) last = dotX!! to foods!!
    val t = remember { Animatable(0f) }
    LaunchedEffect(open) {
        if (open) t.animateTo(1f, tween(OPEN_MS, easing = LinearEasing))
        else if (t.value > 0f) { t.animateTo(0f, tween(CLOSE_MS, easing = LinearEasing)); last = null }
    }
    val (at, had) = last ?: return
    val wide = (232 * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)).coerceAtMost(screen - 32f)
    val leftTo = if (at > 16f + wide - 38f) (at + 38f - wide).coerceAtMost(screen - 16f - wide) else 16f
    // The first dot's place is where it starts; only a change of dot slides.
    val key = had.first().id
    val slide = remember { Animatable(1f) }
    var from by remember { mutableStateOf(at to leftTo) }
    var shownKey by remember { mutableStateOf(key) }
    var to by remember { mutableStateOf(at to leftTo) }
    val f = IslandEase.transform(slide.value)
    if (shownKey != key) { from = (from.first + (to.first - from.first) * f) to (from.second + (to.second - from.second) * f); shownKey = key }
    to = at to leftTo
    var slidKey by remember { mutableStateOf(key) }
    LaunchedEffect(key) { if (slidKey != key) { slidKey = key; slide.snapTo(0f); slide.animateTo(1f, tween(SLIDE_MS, easing = LinearEasing)) } }
    val k = if (slidKey != key) 0f else f
    val neck = from.first + (to.first - from.first) * k
    val left = from.second + (to.second - from.second) * k

    val gone = 1f - t.value
    val scale = if (open) .06f + .94f * IslandEase.transform(t.value) else 1f - .94f * IslandEase.transform(gone)
    val seen = if (open) t.value / .15f else (1f - gone) / .15f
    val words = if (open) (t.value * OPEN_MS - 340f) / 300f else 1f - gone * CLOSE_MS / 170f
    Box(
        Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset(left.dp, 9.dp).width(wide.dp)
            .graphicsLayer {
                transformOrigin = TransformOrigin((neck - left).dp.toPx() / size.width, 8.dp.toPx() / size.height)
                scaleX = scale; scaleY = scale; alpha = seen.coerceIn(0f, 1f)
            }
            .drawBehind {
                val top = 19.dp.toPx()
                drawRoundRect(c.ink, Offset(0f, top), Size(size.width, size.height - top), CornerRadius(20.dp.toPx()))
                // The neck: a round end behind the dot, flaring into the island.
                val x = (neck - left - 22f).dp.toPx()
                drawCircle(c.ink, 8.dp.toPx(), Offset(x + 22.dp.toPx(), 8.dp.toPx()))
                fun px(v: Float) = x + v.dp.toPx()
                fun py(v: Float) = (8 + v).dp.toPx()
                drawPath(Path().apply {
                    moveTo(px(14f), py(0f)); cubicTo(px(15f), py(7f), px(8f), py(11f), px(0f), py(12f))
                    lineTo(px(44f), py(12f)); cubicTo(px(36f), py(11f), px(29f), py(7f), px(30f), py(0f)); close()
                }, c.ink)
            }
            .padding(top = 19.dp).padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 10.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        AnimatedContent(
            had, Modifier.fillMaxWidth().graphicsLayer { alpha = words.coerceIn(0f, 1f) }, contentKey = { it.first().id }, label = "what it was",
            // The island grows or shrinks downward when the next dot has more or fewer foods.
            transitionSpec = { fadeIn(tween(260, 190)) togetherWith fadeOut(tween(170)) using SizeTransform(clip = false) { _, _ -> tween(SLIDE_MS, easing = IslandEase) } },
        ) { l ->
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(timeText(l.first()), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall, color = c.ground.copy(alpha = .75f))
                    Row(Modifier.alignByBaseline()) {
                        Text("%,d".format(l.sumOf { it.kcal.toDouble() }.roundToInt()), Modifier.alignByBaseline(), style = PosterType.number.copy(fontSize = 21.sp, lineHeight = 23.sp), color = c.ground)
                        Text(" kcal", Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall, color = c.ground)
                    }
                }
                islandLines(l).forEach {
                    Text(it, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = c.ground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** How many foods the island lists before the rest become "+2 more". */
private const val ISLAND_FOODS = 5

/** "Masala chai · 1 cup" for one food; for more, one bulleted line each (Boora, Dec 25). */
internal fun islandLines(foods: List<FoodEntry>): List<String> =
    if (foods.size == 1) listOf(foods[0].let { "${it.name} · ${it.amountText}" })
    else foods.take(ISLAND_FOODS).map { "\u2022 " + it.name.substringBefore(" (").substringBefore(',').substringBefore(" / ") } +
        listOfNotNull("+${foods.size - ISLAND_FOODS} more".takeIf { foods.size > ISLAND_FOODS })

internal fun hourText(h: Int): String = when (h) { 0, 24 -> "12 AM"; 12 -> "12 PM"; else -> if (h < 12) "$h AM" else "${h - 12} PM" }
internal fun timeText(e: FoodEntry): String =
    Instant.ofEpochMilli(e.createdAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH))
