package com.mrboora.plate.ui.screens

import com.mrboora.plate.ui.components.LocalUnits
import com.mrboora.plate.data.weightValue
import com.mrboora.plate.data.weightRaw
import com.mrboora.plate.data.weight
import com.mrboora.plate.data.num1
import com.mrboora.plate.data.volumeNumber
import com.mrboora.plate.data.kcalPerWeightUnit
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.Forecast
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.WeightEntry
import com.mrboora.plate.data.Workout
import com.mrboora.plate.data.Workouts
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

private fun signed(v: Float, fmt: String) = (if (v > 0) "+" else if (v < 0) "−" else "±") + fmt.format(abs(v))
private fun date(day: Long) = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("MMM d"))

/** What the forecast is worked out from: the log, the workouts and the scale. */
class ForecastInput(
    val meals: List<FoodEntry>,
    val waterMl: Int,
    val workouts: List<Workout>,
    val weights: List<WeightEntry>,
    val today: Long,
    val onAddWorkout: (kind: String, minutes: Int, kcal: Int) -> Unit,
    val onDeleteWorkout: (Workout) -> Unit,
    /** Every logged day (newest first): the forecast uses their average, not just today. */
    val history: List<com.mrboora.plate.data.DaySummary> = emptyList(),
    /** Workout kcal per day, for the same average. */
    val workoutsByDay: Map<Long, Int> = emptyMap(),
    /**
     * Premium "Burn from your real week": the level for each epoch day (weekday or day off).
     * Null = resting × 1.2 plus logged workouts, as before.
     */
    val levelFor: ((Long) -> Float)? = null,
    /** Week mode only: today is one of the person's days off. */
    val dayOffToday: Boolean = false,
    /** "Count them": half-logged days are in the average too. One answer, so every screen says one date. */
    val includeLow: Boolean = false,
    val onIncludeLow: (Boolean) -> Unit = {},
)

/** The forecast itself, worked out once so the goal card and its pop-up always say the same date. */
internal class ForecastNow(val basis: Forecast.Basis, val result: Forecast.Result, val eatenToday: Float, val minKcal: Float, val empty: Boolean)

/**
 * The average of your fully logged days in the last two weeks (half-logged days left out, and said
 * so), against resting energy × 1.2 for everyday life plus the workouts you log.
 */
@Composable
internal fun rememberForecast(profile: Profile, currentKg: Float, d: ForecastInput): ForecastNow {
    val includeLow = d.includeLow
    val eatenToday = d.meals.sumOf { it.kcal.toDouble() }.toFloat()
    val workoutToday = d.workouts.sumOf { it.kcal }.toFloat()
    val minKcal = Forecast.halfLoggedBelow(profile, currentKg)
    return remember(profile, currentKg, d.history, d.workoutsByDay, d.today, eatenToday, workoutToday, d.levelFor, includeLow, d.meals.isEmpty()) {
        val b = Forecast.basis(d.history, d.workoutsByDay, d.today, eatenToday, workoutToday, minKcal, includeLow)
        val f = if (d.levelFor != null) Forecast.week(profile, currentKg, b.intake, d.today, d.levelFor)
        else Forecast.today(profile, currentKg, b.intake, b.workout, d.today)
        ForecastNow(b, f, eatenToday, minKcal, b.todayOnly && d.meals.isEmpty())
    }
}

/** "Sep 5", with the year once it's far enough away to be unclear. */
internal fun goalDate(day: Long, today: Long): String =
    if (day - today < 330) date(day) else LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("MMM d, yyyy"))

/** The Forecast pop-up (board ProfileV2, Boora's OK Dec 23): four lines first, the rest under "Show the math". */
@Composable
internal fun ForecastBody(
    profile: Profile, currentKg: Float, targetKcal: Int, d: ForecastInput,
) {
    val includeLow = d.includeLow
    val c = Plate.colors
    val u = LocalUnits.current
    fun kg(v: Float) = num1(u.weightValue(v))
    val wu = u.weight.label
    var adding by remember { mutableStateOf(false) }
    var math by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (adding) WorkoutDialog(currentKg, onDismiss = { adding = false }) { k, m, kcal -> d.onAddWorkout(k, m, kcal); adding = false }

    val now = rememberForecast(profile, currentKg, d)
    val b = now.basis
    val f = now.result
    val week = d.levelFor != null
    val scale = remember(d.weights, d.today) { Forecast.scaleTrend(d.weights, d.today) }
    val small = MaterialTheme.typography.bodySmall

    if (now.empty) {
        Text("Log today's meals and the forecast appears here.", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 10.dp))
    } else {
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
            Text(kg(f.in12Weeks), style = PosterType.hero.copy(fontSize = 56.sp, lineHeight = 52.sp), color = c.accent)
            Spacer(Modifier.width(10.dp))
            Text(
                "$wu on ${date(d.today + 84)}\n${kg(f.in4Weeks)} $wu in 4 weeks",
                style = small, color = c.muted, modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Curve(f, profile.goalWeightKg, Modifier.fillMaxWidth().height(56.dp))
        Spacer(Modifier.height(8.dp))
        SheetLine(if (b.todayOnly) "You ate today" else "You eat, on average", "%,d kcal".format(b.intake.roundToInt()))
        SheetLine("You burn", "%,d kcal".format((b.intake - f.balance).roundToInt()))
        SheetLine("Difference a day", signed(f.balance, "%,.0f") + " kcal", if (f.balance < 0) c.good else if (f.balance > 0) c.over else c.ink)
        if (profile.goal != Goal.MAINTAIN && f.goalDay == null && Nutrition.weeksToGoal(profile, currentKg) != 0)
            SheetLine("Reaching ${kg(profile.goalWeightKg)} $wu", "Not at this rate")
        SheetLine("That is, a week", signed(f.balance * 7f / u.kcalPerWeightUnit(), "%.2f") + " $wu")
        val scaleLine = scale?.let {
            val log = signed(u.weightRaw(f.kgPerWeek), "%.2f")
            "Your scale says ${signed(u.weightRaw(it), "%.2f")} $wu a week" + when {
                // The scale is the truth: a much slower loss than the log predicts means food is missing from the log.
                !b.todayOnly && f.kgPerWeek - it < -Forecast.SCALE_GAP -> "; the log says $log. Some food may not be logged."
                !b.todayOnly && f.kgPerWeek - it > Forecast.SCALE_GAP -> "; the log says $log. Check portions or the workouts you've added."
                else -> ", close to your log."
            }
        }
        val weeks = Nutrition.weeksToGoal(profile, currentKg)
        val planLine = if (profile.goal != Goal.MAINTAIN && weeks != null && weeks > 0)
            "To reach ${kg(profile.goalWeightKg)} $wu in about $weeks week${if (weeks == 1) "" else "s"}, eat %,d a day.".format(targetKcal) else null
        listOfNotNull(scaleLine, planLine).joinToString(" ").takeIf { it.isNotEmpty() }?.let {
            Text(it, style = small, color = c.muted, modifier = Modifier.padding(top = 12.dp))
        }
        if (Nutrition.bmi(f.in12Weeks, profile.heightCm) < 18.5f) Text(
            "Every day like today would take you below a healthy weight (BMI 18.5) within 12 weeks. Eat more, " +
                "and talk to a doctor before eating this little.",
            style = small, color = c.over, modifier = Modifier.padding(top = 6.dp),
        )
    }
    if (b.allLow) Text(
        "Every recent day is under %,d kcal, which looks half-logged. The forecast may be too fast.".format(now.minKcal.roundToInt()),
        style = small, color = c.over, modifier = Modifier.padding(top = 6.dp),
    )
    d.workouts.forEach { w ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Text("${w.kind} · ${w.minutes} min · ${w.kcal} kcal", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            IconButton({ d.onDeleteWorkout(w) }) { Icon(Icons.Rounded.Close, "Remove ${w.kind}", Modifier.size(18.dp), tint = c.muted) }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ adding = true }, Modifier.weight(1f)) {
            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add workout")
        }
        OutlinedButton({ math = !math }, Modifier.weight(1f)) { Text(if (math) "Hide the math" else "Show the math") }
    }
    if (!math) return

    Spacer(Modifier.height(8.dp))
    Text(
        if (b.todayOnly) "From today so far. Your average takes over after your first full day."
        else "The average of ${b.days} ${if (b.allLow || includeLow) "" else "full "}day${if (b.days == 1) "" else "s"} in the last 2 weeks. Today counts once it's over.",
        style = small, color = c.muted,
    )
    // Say plainly which days were left out, and let the person count them anyway.
    if ((b.skipped > 0 || includeLow) && !b.allLow) Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (includeLow) "Counting the half-logged days too."
            else "Left out ${b.skipped} half-logged day${if (b.skipped == 1) "" else "s"} (under " + "%,d kcal).".format(now.minKcal.roundToInt()),
            style = small, color = c.muted, modifier = Modifier.weight(1f),
        )
        TextButton({ d.onIncludeLow(!includeLow) }) { Text(if (includeLow) "Leave them out" else if (b.skipped == 1) "Count it" else "Count them") }
    }
    if (!b.todayOnly) SheetLine("Today so far", "%,d kcal".format(now.eatenToday.roundToInt()))
    SheetLine("Water, no calories", "${u.volumeNumber(d.waterMl)} ${u.volume.label}", c.water)
    if (week) Text(
        "Workouts are already counted in your ${if (d.dayOffToday) "day off" else "weekday"} level, so they aren't added on top.",
        style = small, color = c.muted, modifier = Modifier.padding(vertical = 10.dp),
    ) else SheetLine(if (b.todayOnly) "Workouts today" else "Workouts, a day on average", "+%,d kcal".format(b.workout.roundToInt()))
    if (!now.empty) {
        val holdKg = if (profile.goal == Goal.MAINTAIN) currentKg else profile.goalWeightKg
        val weekLevel = d.levelFor?.let { l -> (0L until 7L).map { l(d.today + it) }.average().toFloat() }
        val hold = if (weekLevel != null) Nutrition.bmr(profile.sex, holdKg, profile.heightCm, profile.age) * weekLevel
        else Forecast.dailyLife(profile, holdKg) + b.workout
        SheetLine("To stay at ${kg(holdKg)} $wu, eat", "%,d kcal".format((hold / 10f).roundToInt() * 10))
    }
    Text(
        (if (week) "Burn is your resting energy × how active your weekdays and days off usually are"
        else "Burn is your resting energy × 1.2 for everyday moving, plus the workouts you add") +
            ", at " + "%,d".format(u.kcalPerWeightUnit().roundToInt()) + " kcal per $wu. It slows over time because a lighter body burns a little less.",
        style = small, color = c.muted, modifier = Modifier.padding(top = 10.dp),
    )
}

/** Pick a workout and minutes; or type the calories from a watch. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutDialog(weightKg: Float, onDismiss: () -> Unit, onSave: (String, Int, Int) -> Unit) {
    val u = LocalUnits.current
    var kind by remember { mutableStateOf(Workouts.kinds.first()) }
    var minutes by remember { mutableStateOf("30") }
    var fromWatch by remember { mutableStateOf(false) }
    var watchKcal by remember { mutableStateOf("") }
    val m = minutes.toNumber()?.toInt()?.takeIf { it in 1..600 }
    val kcal = if (fromWatch) watchKcal.toNumber()?.toInt()?.takeIf { it in 1..5000 } else m?.let { Workouts.kcal(kind, it, weightKg) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a workout") },
        text = {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Workouts.kinds.forEach { k -> FilterChip(k == kind, { kind = k }, label = { Text(k.name) }) }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    minutes, { minutes = it }, label = { Text("Minutes") }, singleLine = true, isError = m == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("I have the calories from my watch", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(fromWatch, { fromWatch = it })
                }
                if (fromWatch) {
                    OutlinedTextField(
                        watchKcal, { watchKcal = it }, label = { Text("Active kcal") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (kcal != null) {
                    Text(
                        if (fromWatch) "$kcal kcal from your watch" else "≈ $kcal kcal extra burned (${kind.name}, $m min at ${u.weight(weightKg)})",
                        style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton({ if (m != null && kcal != null) onSave(kind.name, m, kcal) }, enabled = m != null && kcal != null) { Text("Add") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** 12 weeks of forecast as a line, with the goal weight dashed. */
@Composable
private fun Curve(f: Forecast.Result, goalKg: Float, modifier: Modifier) {
    val c = Plate.colors
    val pts = f.curve
    val lo = minOf(pts.min(), goalKg) - 0.5f
    val hi = maxOf(pts.max(), goalKg) + 0.5f
    Canvas(modifier) {
        fun y(v: Float) = size.height * (1f - (v - lo) / (hi - lo))
        val gy = y(goalKg)
        drawLine(c.muted.copy(alpha = 0.5f), Offset(0f, gy), Offset(size.width, gy), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        val path = Path()
        pts.forEachIndexed { i, v ->
            val x = size.width * i / (pts.size - 1)
            if (i == 0) path.moveTo(x, y(v)) else path.lineTo(x, y(v))
        }
        drawPath(path, c.accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(c.accent, 5.dp.toPx(), Offset(size.width, y(pts.last())))
        drawCircle(c.ink, 4.dp.toPx(), Offset(0f, y(pts.first())))
    }
}
