package com.mrboora.plate.ui.screens

import com.mrboora.plate.ui.components.LocalUnits
import com.mrboora.plate.data.weightValue
import com.mrboora.plate.data.weightRaw
import com.mrboora.plate.data.weight
import com.mrboora.plate.data.num1
import com.mrboora.plate.data.volumeNumber
import com.mrboora.plate.data.kcalPerWeightUnit
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
    /** Every logged day (newest first): the forecast uses their average, not just today. */
    val history: List<com.mrboora.plate.data.DaySummary> = emptyList(),
    /**
     * Premium: the regular day's level ([com.mrboora.plate.data.WeekBurn]), by epoch day.
     * Null (free): the activity picked in the profile, the same the goal is made of.
     */
    val levelFor: ((Long) -> Float)? = null,
    /** "Was that all you ate?" answered for a day. */
    val onAnswer: (Long, com.mrboora.plate.data.DayAnswers.Answer) -> Unit = { _, _ -> },
    /** "No, add the rest"; null hides it. */
    val rest: RestActions? = null,
) {
    fun levelOf(p: Profile): (Long) -> Float = levelFor ?: { p.activity.factor }
}

/** The forecast itself, worked out once so the goal card and its pop-up always say the same date. */
internal class ForecastNow(val basis: Forecast.Basis, val result: Forecast.Result, val eatenToday: Float, val minKcal: Float, val state: Forecast.State) {
    val ready: Boolean get() = state == Forecast.State.READY
    /** Full days still to log before there's a date. */
    val daysLeft: Int get() = (Forecast.MIN_DAYS - basis.full).coerceAtLeast(0)
}

/**
 * The average of your fully logged days in the last two weeks (half-logged days left out, and asked about),
 * against resting energy × how active you usually are. Workouts are in that level already. No date or coming
 * weights until there are three such days, nor from an average too low or too fast to promise one on.
 */
@Composable
internal fun rememberForecast(profile: Profile, currentKg: Float, d: ForecastInput): ForecastNow {
    val eatenToday = d.meals.sumOf { it.kcal.toDouble() }.toFloat()
    val minKcal = Forecast.halfLoggedBelow(profile, currentKg)
    return remember(profile, currentKg, d.history, d.today, eatenToday, d.levelFor) {
        val b = Forecast.basis(d.history, d.today, minKcal)
        val f = Forecast.week(profile, currentKg, b.intake, d.today, d.levelOf(profile))
        ForecastNow(b, f, eatenToday, minKcal, Forecast.state(profile, b, f))
    }
}

/** "about 80 kg in 4 weeks, 76.7 kg in 12 weeks", never past the goal. */
internal fun aheadWords(p: Profile, currentKg: Float, r: Forecast.Result, u: com.mrboora.plate.data.Units.Prefs): String {
    val (four, twelve) = listOf(r.in4Weeks, r.in12Weeks).map { u.weight(Forecast.toGoal(p, currentKg, it)) }
    return if (four == twelve) "about $four in 4 weeks" else "about $four in 4 weeks, $twelve in 12 weeks"
}

/** "Sep 5", with the year once it's far enough away to be unclear. */
internal fun goalDate(day: Long, today: Long): String =
    if (day - today < 330) date(day) else LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("MMM d, yyyy"))

/** The Forecast pop-up (board ProfileV2, Boora's OK Dec 23): four lines first, the rest under "Show the math". */
@Composable
internal fun ForecastBody(
    profile: Profile, currentKg: Float, targetKcal: Int, d: ForecastInput,
    /** "No, add the rest" for a day. */
    onFill: (Long) -> Unit = {},
) {
    val c = Plate.colors
    val u = LocalUnits.current
    fun kg(v: Float) = num1(u.weightValue(v))
    val wu = u.weight.label
    var math by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    val now = rememberForecast(profile, currentKg, d)
    val b = now.basis
    val f = now.result
    val scale = remember(d.weights, d.today) { Forecast.scaleTrend(d.weights, d.today) }
    val small = MaterialTheme.typography.bodySmall

    if (!now.ready) {
        val goal = "${kg(profile.goalWeightKg)} $wu"
        Text(
            when (now.state) {
                Forecast.State.WAIT -> "Log every meal for ${Forecast.MIN_DAYS} days and Plate can estimate " +
                    (if (profile.goal == Goal.MAINTAIN) "where your weight is heading" else "when you’ll reach $goal") + ". You have ${b.full} so far. Today is added tomorrow."
                Forecast.State.TOO_LITTLE -> "Your log shows about %,d kcal a day. If meals are missing, add them.".format((b.intake / 10f).roundToInt() * 10)
                else -> "Your log points to more than ${if (u.weight == com.mrboora.plate.data.Units.Weight.KG) "1 kg" else "2.2 lb"} a week. That’s too fast to give a fair date."
            },
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp),
        )
        LowDays(d, now.minKcal, onFill)
        if (now.state == Forecast.State.TOO_LITTLE) Text(
            "If that’s all you ate, it’s less than Plate plans for, so there’s no date. If this keeps happening, talk to a doctor.",
            style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 10.dp),
        )
        return
    }
    val in4 = Forecast.toGoal(profile, currentKg, f.in4Weeks)
    val in12 = Forecast.toGoal(profile, currentKg, f.in12Weeks)
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
        Text(kg(in12), style = PosterType.hero.copy(fontSize = 56.sp, lineHeight = 52.sp), color = c.accent)
        Spacer(Modifier.width(10.dp))
        Text(
            "$wu on ${date(d.today + 84)}\n${kg(in4)} $wu in 4 weeks",
            style = small, color = c.muted, modifier = Modifier.padding(bottom = 4.dp),
        )
    }
    Spacer(Modifier.height(10.dp))
    Curve(f.curve.map { Forecast.toGoal(profile, currentKg, it) }, profile.goalWeightKg, Modifier.fillMaxWidth().height(56.dp))
    Spacer(Modifier.height(8.dp))
    SheetLine("You eat, on average", "%,d kcal".format(b.intake.roundToInt()))
    SheetLine("You burn", "%,d kcal".format((b.intake - f.balance).roundToInt()))
    SheetLine("Difference a day", signed(f.balance, "%,.0f") + " kcal", if (f.balance < 0) c.good else if (f.balance > 0) c.over else c.ink)
    if (profile.goal != Goal.MAINTAIN && f.goalDay == null && Nutrition.weeksToGoal(profile, currentKg) != 0)
        SheetLine("Reaching ${kg(profile.goalWeightKg)} $wu", "Not at this rate")
    SheetLine("That is, a week", signed(f.balance * 7f / u.kcalPerWeightUnit(), "%.2f") + " $wu")
    val scaleLine = scale?.let {
        val log = signed(u.weightRaw(f.kgPerWeek), "%.2f")
        "Your scale says ${signed(u.weightRaw(it), "%.2f")} $wu a week" + when {
            // The scale is the truth: a much slower loss than the log predicts means food is missing from the log.
            f.kgPerWeek - it < -Forecast.SCALE_GAP -> "; the log says $log. Some food may not be logged."
            f.kgPerWeek - it > Forecast.SCALE_GAP -> "; the log says $log. Check portions or the workouts you've added."
            else -> ", close to your log."
        }
    }
    val weeks = Nutrition.weeksToGoal(profile, currentKg)
    // At the lowest goal Plate sets, the real pace is slower than the weeks would promise.
    val planLine = if (profile.goal != Goal.MAINTAIN && weeks != null && weeks > 0 && targetKcal > Nutrition.lowest(profile))
        "To reach ${kg(profile.goalWeightKg)} $wu in about $weeks week${if (weeks == 1) "" else "s"}, eat %,d a day.".format(targetKcal) else null
    listOfNotNull(scaleLine, planLine).joinToString(" ").takeIf { it.isNotEmpty() }?.let {
        Text(it, style = small, color = c.muted, modifier = Modifier.padding(top = 12.dp))
    }
    if (Nutrition.bmi(f.in12Weeks, profile.heightCm) < 18.5f) Text(
        "Every day like today would take you below a healthy weight (BMI 18.5) within 12 weeks. Eat more, " +
            "and talk to a doctor before eating this little.",
        style = small, color = c.over, modifier = Modifier.padding(top = 6.dp),
    )
    LowDays(d, now.minKcal, onFill)
    OutlinedButton({ math = !math }, Modifier.fillMaxWidth().padding(top = 14.dp)) { Text(if (math) "Hide the math" else "Show the math") }
    if (!math) return

    Spacer(Modifier.height(8.dp))
    Text(
        "The average of ${b.days} days in the last 2 weeks. Today counts once it’s over." +
            if (b.skipped > 0) " Left out ${b.skipped} day${if (b.skipped == 1) "" else "s"} with very little logged or skipped." else "",
        style = small, color = c.muted,
    )
    SheetLine("Today so far", "%,d kcal".format(now.eatenToday.roundToInt()))
    SheetLine("Water, no calories", "${u.volumeNumber(d.waterMl)} ${u.volume.label}", c.water)
    Text(
        "Workouts are already counted in how active you usually are, so they aren't added on top.",
        style = small, color = c.muted, modifier = Modifier.padding(vertical = 10.dp),
    )
    val holdKg = if (profile.goal == Goal.MAINTAIN) currentKg else profile.goalWeightKg
    val level = d.levelOf(profile).let { l -> (0L until 7L).map { l(d.today + it) }.average().toFloat() }
    val hold = Nutrition.bmr(profile.sex, holdKg, profile.heightCm, profile.age) * level
    SheetLine("To stay at ${kg(holdKg)} $wu, eat", "%,d kcal".format((hold / 10f).roundToInt() * 10))
    Text(
        "Burn is your resting energy × how active you usually are" +
            ", at " + "%,d".format(u.kcalPerWeightUnit().roundToInt()) + " kcal per $wu. It slows over time because a lighter body burns a little less.",
        style = small, color = c.muted, modifier = Modifier.padding(top = 10.dp),
    )
}

/** 12 weeks of forecast as a line, with the goal weight dashed. */
@Composable
private fun Curve(pts: List<Float>, goalKg: Float, modifier: Modifier) {
    val c = Plate.colors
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
