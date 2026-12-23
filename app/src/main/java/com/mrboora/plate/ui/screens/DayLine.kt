package com.mrboora.plate.ui.screens

import androidx.compose.foundation.Canvas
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

/** What was logged today, on today's date: the only foods whose time is known. */
internal fun loggedToday(entries: List<FoodEntry>, today: LocalDate = LocalDate.now()): List<Pair<Float, FoodEntry>> =
    entries.filter { it.unit != MissedDays.UNIT }.mapNotNull { e ->
        val at = Instant.ofEpochMilli(e.createdAt).atZone(ZoneId.systemDefault())
        if (at.toLocalDate() == today) at.hour + at.minute / 60f to e else null
    }.sortedBy { it.first }

/** Foods logged within [TOGETHER] of each other are one dot, so none hides under another. */
internal fun dayDots(foods: List<Pair<Float, FoodEntry>>): List<Pair<Float, List<FoodEntry>>> {
    val dots = mutableListOf<Pair<Float, MutableList<FoodEntry>>>()
    foods.forEach { (hour, e) -> dots.lastOrNull()?.takeIf { hour - it.first < TOGETHER }?.second?.add(e) ?: dots.add(hour to mutableListOf(e)) }
    return dots
}
private const val TOGETHER = 1f / 3

/**
 * Today as a thin line above the date (board DayLine): a wave up to now, a dot for each food at the
 * time it was logged. Drag to look along the day; tap a dot to see what it was.
 */
@Composable
internal fun DayLine(entries: List<FoodEntry>, modifier: Modifier = Modifier, now: LocalTime = LocalTime.now()) {
    val c = Plate.colors
    val density = LocalDensity.current
    val at = now.hour + now.minute / 60f
    val foods = remember(entries) { loggedToday(entries) }
    val dots = remember(foods) { dayDots(foods) }
    // The day starts at 6, or earlier when something was logged earlier (or it's earlier now).
    val start = minOf(6f, at, foods.firstOrNull()?.first ?: 6f).toInt().toFloat()
    var moved by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableFloatStateOf(0f) }
    var picked by remember { mutableStateOf<Long?>(null) }
    val centre = (moved ?: at).coerceIn(start, 24f)
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = c.muted, fontSize = 11.sp)
    // Large text: every second hour, when two names wouldn't fit side by side.
    val everyHours = if (measurer.measure("12 PM", labelStyle).size.width / density.density > HOUR_DP * 0.7f) 2 else 1
    val high = 34.dp + with(density) { 14.sp.toDp() }
    Box(modifier.fillMaxWidth().zIndex(1f)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(high).clipToBounds().semantics { contentDescription = "Your day so far, ${foods.size} food${if (foods.size == 1) "" else "s"} logged" }
                .draggable(
                    rememberDraggableState { px -> moved = ((moved ?: at) - px / density.density / HOUR_DP).coerceIn(start, 24f) },
                    Orientation.Horizontal, onDragStarted = { dragging = 1f; picked = null }, onDragStopped = { dragging = 0f },
                ),
        ) {
            val mid = maxWidth.value / 2
            fun x(h: Float) = mid + (h - centre) * HOUR_DP
            Canvas(Modifier.fillMaxSize()) {
                val d = density.density
                var h = start
                while (h <= 24f) {
                    val px = x(h) * d
                    if (px in -40f * d..size.width + 40f * d) {
                        val whole = h % 1f == 0f
                        drawLine(c.line, Offset(px, (if (whole) 26 else 28) * d), Offset(px, 30 * d), 1.5f * d)
                        if (whole && h.toInt() % everyHours == 0) {
                            val t = measurer.measure(hourText(h.toInt()), labelStyle)
                            drawText(t, topLeft = Offset(px - t.size.width / 2f, 32 * d))
                        }
                    }
                    h += 0.5f
                }
                val line = 3.5f * d
                val nowX = x(at) * d
                if (nowX < size.width) drawLine(c.track, Offset(nowX.coerceAtLeast(0f), 17 * d), Offset((x(24f) * d).coerceAtMost(size.width), 17 * d), line, StrokeCap.Round)
                val from = (x(start) * d).coerceAtLeast(-10 * d)
                if (nowX > from) {
                    val wave = Path()
                    var px = from
                    // Counted from the day's start, so the wave travels with the drag.
                    fun y(p: Float) = (17f + 3f * sin((p / d - x(start)) / 5f)) * d
                    wave.moveTo(px, y(px))
                    val end = nowX.coerceAtMost(size.width + 10 * d)
                    while (px < end) { px = (px + 2 * d).coerceAtMost(end); wave.lineTo(px, y(px)) }
                    drawPath(wave, c.accent, style = Stroke(line, cap = StrokeCap.Round))
                }
                drawRoundRect(c.accent, Offset(nowX - 2 * d, 6 * d), Size(4 * d, 22 * d), CornerRadius(2 * d))
            }
            dots.forEach { (hour, had) ->
                val e = had.first()
                val px = x(hour)
                if (px in -10f..maxWidth.value + 10f) {
                    val on = picked == e.id
                    Box(
                        Modifier.offset(x = (px - 22).dp).size(44.dp, 34.dp)
                            .clickable(role = Role.Button) { picked = if (on) null else e.id }
                            .semantics { contentDescription = e.name + (if (had.size > 1) " and ${had.size - 1} more" else "") + ", ${timeText(e)}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(if (on) 16.dp else 12.dp).clip(CircleShape).background(if (on) c.accent else c.card)
                                .border(3.dp, if (on) c.track else c.accent, CircleShape),
                        )
                    }
                }
            }
        }
        val shown = dots.firstOrNull { it.second.first().id == picked }?.second
        if (shown != null) Text(
            shown.first().let { e ->
                (if (shown.size == 1) "${e.name}  ${e.amountText}" else shown.joinToString(", ") { it.name.substringBefore(" (").substringBefore(',') }) +
                    ", ${timeText(e)}, " + "%,d".format(shown.sumOf { it.kcal.toDouble() }.roundToInt()) + " kcal"
            },
            Modifier.align(Alignment.TopCenter).offset(y = high + 2.dp).padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(c.ink)
                .clickable { picked = null }.padding(horizontal = 14.dp, vertical = 7.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall, color = c.ground, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        else if (moved?.let { abs(it - at) > 0.1f } == true) Text(
            "Now",
            Modifier.align(Alignment.TopEnd).offset(y = high + 2.dp).padding(end = 8.dp).clip(RoundedCornerShape(16.dp)).background(c.track)
                .clickable(role = Role.Button) { moved = null }.padding(horizontal = 14.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelLarge, color = c.accent,
        )
    }
}

private fun hourText(h: Int) = when (h) { 0, 24 -> "12 AM"; 12 -> "12 PM"; else -> if (h < 12) "$h AM" else "${h - 12} PM" }
private fun timeText(e: FoodEntry): String =
    Instant.ofEpochMilli(e.createdAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH))
