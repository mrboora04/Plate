package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.BodyCheck
import com.mrboora.plate.data.BurnFactor
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Units
import com.mrboora.plate.data.weightValue
import com.mrboora.plate.ui.components.Eyebrow
import com.mrboora.plate.ui.components.LocalUnits
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/** "−1.6 kg" / "+0.4 lb". */
private fun Units.Prefs.change(kg: Float): String {
    val v = weightValue(abs(kg))
    return (if (kg < 0f) "−" else "+") + "%.1f %s".format(v, weight.label)
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Check(done: Boolean, text: String) {
    val c = Plate.colors
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (done) "✓" else "○", color = if (done) c.accent else c.muted, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * "Your log vs your scale" on Progress (UI/UX mockup, approved Dec 8; premium, shown in test builds
 * until premium is set up). Four states from [BodyCheck]. It only ever suggests: targets change
 * only on Apply, which Profile can undo. A logging gap shows no factor at all.
 */
/** The comparison in a few words, for its row on the weight card. */
internal fun logScaleSays(r: BodyCheck.Result): String = when (r.outcome) {
    BodyCheck.Outcome.NOT_YET -> "${r.weeks.coerceAtMost(BodyCheck.MIN_WEEKS)} of ${BodyCheck.MIN_WEEKS} weeks"
    BodyCheck.Outcome.WITHIN_ERROR -> "They agree"
    BodyCheck.Outcome.DIFFERS -> if (r.factor < 1f) "You burn a bit less" else "You burn a bit more"
    BodyCheck.Outcome.LOG_GAP -> "Food may be missing"
}

/** What the row's pop-up holds. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScaleCard(
    r: BodyCheck.Result,
    profile: Profile,
    currentKg: Float,
    /** The adjustment in use now ([BurnFactor]), 1 if none. */
    applied: Float,
    today: Long,
    onApply: (Float) -> Unit,
    onAddWeight: () -> Unit,
    modifier: Modifier = Modifier,
    /** The activity level behind the goal, so Now and Suggested are the goal as it is and would be. */
    level: Float = profile.activity.factor,
) {
    val c = Plate.colors
    val u = LocalUnits.current
    var sheet by rememberSaveable { mutableStateOf(false) }
    val lastWeeks = "Last ${r.weeks} weeks"
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (r.outcome) {
                BodyCheck.Outcome.NOT_YET -> {
                    Eyebrow("Not ready yet")
                    val weeks = r.weeks.coerceAtMost(BodyCheck.MIN_WEEKS)
                    Text("$weeks of ${BodyCheck.MIN_WEEKS} weeks".uppercase(), style = PosterType.section)
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.track)) {
                        Box(Modifier.fillMaxWidth(weeks / BodyCheck.MIN_WEEKS.toFloat()).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.accent))
                    }
                    Text("To compare fairly, Plate needs a bit more:", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    Check(r.mostDaysLogged, "Most days fully logged")
                    Check(r.weeksNeeded == 0, if (r.weeksNeeded == 0) "${BodyCheck.MIN_WEEKS} weeks of logs" else "${r.weeksNeeded} more ${if (r.weeksNeeded == 1) "week" else "weeks"} of logs")
                    Check(
                        r.weighInsNeeded == 0,
                        if (r.weighInsNeeded == 0) "${BodyCheck.MIN_WEIGH_INS} weigh-ins, at least ${BodyCheck.MIN_WEIGH_IN_GAP} days apart"
                        else "${r.weighInsNeeded} more ${if (r.weighInsNeeded == 1) "weigh-in" else "weigh-ins"}, at least ${BodyCheck.MIN_WEIGH_IN_GAP} days apart (${r.weighIns} of ${BodyCheck.MIN_WEIGH_INS})",
                    )
                    Button(
                        onAddWeight, Modifier.fillMaxWidth().height(42.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    ) { Text("Add today's weight") }
                    r.earliest?.takeIf { it > today }?.let {
                        Text(
                            "Earliest check: about " + LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("MMM d")),
                            style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.fillMaxWidth(),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
                BodyCheck.Outcome.WITHIN_ERROR -> {
                    Eyebrow(lastWeeks)
                    Text("THEY AGREE", style = PosterType.section)
                    Text("Your weight changed about the way your log says it should.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    Line("Your log expected", u.change(r.expectedKg ?: 0f))
                    Line("Your scale showed", u.change(r.scaleKg ?: 0f))
                    Line("Gap per day", "≈ %,d kcal".format(abs(r.gapKcal ?: 0f).roundToInt()))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.ground).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Nothing to change", style = MaterialTheme.typography.titleSmall)
                        Text("Anything under about 300 kcal a day is normal noise from water, salt and label rounding.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                BodyCheck.Outcome.DIFFERS -> {
                    val less = r.factor < 1f
                    Eyebrow(lastWeeks)
                    Text(if (less) "YOU BURN A BIT LESS" else "YOU BURN A BIT MORE", style = PosterType.section)
                    Line("Your log expected", u.change(r.expectedKg ?: 0f))
                    Line("Your scale showed", u.change(r.scaleKg ?: 0f))
                    if (applied != 1f && abs(applied - r.factor) < 0.03f) {
                        Text("Plate uses your adjusted daily burn (${BurnFactor.percentText(applied)}). You can undo it in Profile.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    } else {
                        Button(
                            { sheet = true }, Modifier.fillMaxWidth().height(42.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        ) { Text("Update your daily burn?") }
                    }
                }
                BodyCheck.Outcome.LOG_GAP -> {
                    Eyebrow(lastWeeks)
                    Text("SOME FOOD MAY BE MISSING", style = PosterType.section)
                    val upWhileDown = (r.scaleKg ?: 0f) > (r.expectedKg ?: 0f)
                    Text(
                        if (upWhileDown) "Your weight went up while your log says it should have gone down. That usually means a few things didn't get logged, so Plate won't guess at your daily burn."
                        else "Your weight and your log are too far apart for a body to explain, so Plate won't guess at your daily burn.",
                        style = MaterialTheme.typography.bodyMedium, color = c.muted,
                    )
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.ground).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Easy to miss", style = MaterialTheme.typography.titleSmall)
                        Text("Oil and ghee in cooking · drinks and chai · snacks between meals · weekends", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    Text("Plate will check again in 4 weeks.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
        }
    }

    if (sheet && r.outcome == BodyCheck.Outcome.DIFFERS) {
        val p = profile.copy(weightKg = currentKg)
        val now = Nutrition.targets(p, applied, level)
        val next = Nutrition.targets(p, r.factor, level)
        val less = r.factor < 1f
        val fell = (r.expectedKg ?: 0f) < 0f
        ModalBottomSheet({ sheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Update your daily burn?", style = PosterType.section)
                Text(
                    "Your logs and weigh-ins look steady, and your weight " +
                        when {
                            less && fell -> "fell more slowly than"
                            less -> "came out higher than"
                            fell -> "fell faster than"
                            else -> "came out lower than"
                        } +
                        " your log predicted. Your body likely uses a little ${if (less) "less" else "more"} than Plate assumed.",
                    style = MaterialTheme.typography.bodyMedium, color = c.muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f).border(1.dp, c.track, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Eyebrow("Now")
                        Text("%,d".format(now.tdee), style = PosterType.number)
                    }
                    Column(Modifier.weight(1f).border(2.dp, c.accent, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Eyebrow("Suggested", color = c.accent)
                        Text("%,d".format(next.tdee), style = PosterType.number)
                    }
                }
                Text("Your daily target would move from %,d to %,d kcal.".format(now.kcal, next.kcal), style = MaterialTheme.typography.bodySmall, color = c.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        { sheet = false }, Modifier.weight(1f).height(42.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.track, contentColor = c.ink),
                    ) { Text("Not now") }
                    Button(
                        { onApply(r.factor); sheet = false }, Modifier.weight(1.3f).height(42.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    ) { Text("Apply") }
                }
            }
        }
    }
}
