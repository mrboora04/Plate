package com.mrboora.plate.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MissedDays
import com.mrboora.plate.data.WhenEaten
import com.mrboora.plate.ui.components.CappedText
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sin

/** Changing the meal and the time of a logged food (board AteAt, premium). [save] gets the new createdAt. */
class WhenAte(val save: (FoodEntry, Meal, Long) -> Unit, val usual: suspend (Meal) -> Int?)

/** The day's meals in the order they're eaten. */
internal val MEALS_IN_ORDER = listOf(Meal.BREAKFAST, Meal.LUNCH, Meal.SNACK, Meal.DINNER)

/**
 * "When did you eat?": the meal in one row, the time in big, and the day line under a dot that stays put.
 * [start] null: it was only just added, so it opens on the usual time of that meal when there is one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AteAtSheet(e: FoodEntry, justAdded: Boolean, others: List<FoodEntry>, w: WhenAte, onDismiss: () -> Unit, clock: LocalTime = LocalTime.now()) {
    val c = Plate.colors
    val today = remember { LocalDate.now() }
    val isToday = e.day == today.toEpochDay()
    val now = remember { clock.hour * 60 + clock.minute }
    val last = if (isToday) now else WhenEaten.LAST
    var meal by remember { mutableStateOf(e.meal) }
    val own = remember { WhenEaten.minuteOf(e)?.coerceAtMost(last) }
    var pick by remember { mutableStateOf(own ?: if (isToday) now else 12 * 60) }
    var touched by remember { mutableStateOf(false) }
    var usual by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(meal) {
        val u = w.usual(meal)?.takeIf { it <= last }
        usual = u
        if (!touched) pick = WhenEaten.opensOn(own, u, justAdded) ?: if (isToday) now else 12 * 60
    }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 20.dp)) {
            Text("When did you eat?", Modifier.padding(horizontal = 18.dp).semantics { heading() }, style = PosterType.section)
            Text("${e.name}, ${e.amountText}", Modifier.padding(horizontal = 18.dp).padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted)
            MealSwitch(meal, { meal = it }, Modifier.padding(horizontal = 18.dp).padding(top = 18.dp))
            Column(Modifier.fillMaxWidth().padding(top = 18.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(WhenEaten.text(pick), style = PosterType.hero.copy(fontSize = 44.sp, lineHeight = 46.sp))
                Text(if (isToday) WhenEaten.ago(now - pick) else awayText((e.day - today.toEpochDay()).toInt(), today), Modifier.padding(top = 5.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
            TimeLine(pick, last, isToday, remember(others, e.id) { others.filter { it.id != e.id && it.unit != MissedDays.UNIT }.mapNotNull { WhenEaten.minuteOf(it) } }, Modifier.padding(top = 10.dp)) { touched = true; pick = it }
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                val u = usual
                if (u != null && u != pick) TextButton({ touched = true; pick = u }) { Text("My usual, ${WhenEaten.text(u)}") }
                else if (isToday && pick != now) TextButton({ touched = true; pick = now }) { Text("I just ate it") }
            }
            Button(
                { w.save(e, meal, if (pick == own) e.createdAt else WhenEaten.millis(e.day, pick)); onDismiss() },
                Modifier.padding(horizontal = 18.dp).padding(top = 6.dp).fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("Save", style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** The four meals in one row. */
@Composable
internal fun MealSwitch(meal: Meal, onPick: (Meal) -> Unit, modifier: Modifier = Modifier) {
    val c = Plate.colors
    val dark = c.ground.luminance() < 0.5f
    // Two rows when the names wouldn't fit beside each other.
    val rows = if (LocalDensity.current.fontScale > 1.25f) MEALS_IN_ORDER.chunked(2) else listOf(MEALS_IN_ORDER)
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.ground).padding(4.dp).selectableGroup()) {
        rows.forEach { row ->
            Row {
                row.forEach { m ->
                    val on = m == meal
                    Box(
                        Modifier.weight(1f).then(if (on && !dark) Modifier.shadow(3.dp, RoundedCornerShape(13.dp)) else Modifier).clip(RoundedCornerShape(13.dp))
                            .background(if (!on) Color.Transparent else if (dark) c.track else c.card)
                            .selectable(on, role = Role.RadioButton) { onPick(m) }.heightIn(min = 48.dp).padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) { CappedText(1.5f) { Text(m.label, style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1) } }
                }
            }
        }
    }
}

private const val MINUTE_DP = 1f
/** Ticks closer than this run together into a buzz. */
private const val TICK_MS = 45L

/** The day line as a slider: the dot stays in the middle, a minute is a dp, and it moves in steps of five. */
@Composable
private fun TimeLine(pick: Int, last: Int, isToday: Boolean, others: List<Int>, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val c = Plate.colors
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val set by rememberUpdatedState(onPick)
    val picked by rememberUpdatedState(pick)
    /** What's under the dot: the finger's own place while dragging, else the picked time. */
    var centre by remember { mutableFloatStateOf(pick.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var ticked by remember { mutableStateOf(0L) }
    var sliding by remember { mutableStateOf<Job?>(null) }
    fun glide(to: Float) { sliding?.cancel(); sliding = scope.launch { animate(centre, to, animationSpec = tween(220)) { v, _ -> centre = v } } }
    fun to(minute: Float) {
        val m = WhenEaten.snap(minute, last)
        if (m == picked) return
        // Follows the phone's touch-feedback setting by itself.
        val at = System.currentTimeMillis()
        if (isToday && m == last) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        else if (at - ticked >= TICK_MS) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); ticked = at }
        set(m)
    }
    LaunchedEffect(pick, dragging) { if (!dragging && abs(centre - pick) > 0.01f) glide(pick.toFloat()) }
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.copy(color = c.muted, fontSize = 12.sp)
    val nowText = remember(measurer, label, c) { measurer.measure("Now", label.copy(color = c.ink, fontWeight = FontWeight.Bold)) }
    val every = if (measurer.measure("12 PM", label).size.width / density.density > 46f) 2 else 1
    Canvas(
        modifier.fillMaxWidth().height(58.dp + with(density) { 18.sp.toDp() }).clipToBounds()
            .semantics {
                contentDescription = "Time you ate"
                stateDescription = WhenEaten.text(pick)
                progressBarRangeInfo = ProgressBarRangeInfo(pick.toFloat(), 0f..last.toFloat(), (last / WhenEaten.STEP - 1).coerceAtLeast(0))
                setProgress { v -> val m = WhenEaten.snap(v, last); if (m == picked) false else { to(v); true } }
            }
            .pointerInput(last) { detectTapGestures { at -> to(centre + (at.x - size.width / 2f) / density.density / MINUTE_DP) } }
            .draggable(
                rememberDraggableState { px -> centre = (centre - px / density.density / MINUTE_DP).coerceIn(0f, last.toFloat()); to(centre) },
                Orientation.Horizontal, onDragStarted = { sliding?.cancel(); dragging = true }, onDragStopped = { dragging = false },
            ),
    ) {
        val d = density.density
        val mid = size.width / 2f
        fun x(m: Float) = mid + (m - centre) * MINUTE_DP * d
        val y = 30 * d
        val stroke = 3.5f * d
        val end = if (isToday) x(last.toFloat()) else size.width + 10 * d
        if (end < size.width) drawLine(c.track, Offset(end.coerceAtLeast(0f), y), Offset(size.width, y), stroke)
        val wave = Path()
        var px = -10 * d
        val stop = end.coerceAtMost(size.width + 10 * d)
        fun up(p: Float) = y + 3 * d * sin((p - x(last.toFloat())) / d / 5f)
        wave.moveTo(px, up(px))
        while (px < stop) { px = (px + 2 * d).coerceAtMost(stop); wave.lineTo(px, up(px)) }
        drawPath(wave, c.accent, style = Stroke(stroke, cap = StrokeCap.Round))
        if (isToday) drawRoundRect(c.accent, Offset(end - 2 * d, 19 * d), Size(4 * d, 22 * d), CornerRadius(2 * d))
        others.forEach { m -> dot(x(m.toFloat()), y, 4.8f * d, 3 * d, c.card, c.accent) }
        drawCircle(c.accent.copy(alpha = 0.16f), 21 * d, Offset(mid, y))
        dot(mid, y, 11 * d, 5 * d, c.card, c.accent)
        val span = mid / d / MINUTE_DP + 30
        for (h in ceil((centre - span) / 60).toInt()..floor((centre + span) / 60).toInt()) {
            // An hour that would run into "Now" isn't written.
            if (h % every != 0 || isToday && abs(h * 60 - last) < 45) continue
            val t = measurer.measure(hourText(Math.floorMod(h, 24)), label)
            drawText(t, topLeft = Offset(x(h * 60f) - t.size.width / 2f, 57 * d))
        }
        if (isToday) drawText(nowText, topLeft = Offset(end - nowText.size.width / 2f, 57 * d))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.dot(x: Float, y: Float, r: Float, edge: Float, fill: Color, ring: Color) {
    drawCircle(fill, r, Offset(x, y))
    drawCircle(ring, r, Offset(x, y), style = Stroke(edge))
}

/** On a logged food's own page: "Lunch, 5:02 PM", and Change. */
@Composable
internal fun WhenRow(title: String, onChange: () -> Unit, modifier: Modifier = Modifier) {
    val c = Plate.colors
    Row(modifier.fillMaxWidth().dashedTop(c.line).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text("When you ate it", style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        TextButton(onChange, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Change when you ate it" }) { Text("Change") }
    }
}
