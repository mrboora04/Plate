package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.WeekBurn
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import java.time.LocalDate

/** "Burn from your real week" (board RealWeek, premium): what's set, the two aims, and changing them. */
class RealWeek(
    val setup: WeekBurn.Setup,
    val weekdayAim: Int,
    val dayOffAim: Int,
    /** The average steps for each kind of day, once there are enough days; null when steps are off or can't be read. */
    val steps: WeekBurn.StepAverages?,
    val onChange: (WeekBurn.Setup) -> Unit,
    /** Turns steps on (asking the phone first) or off. */
    val onSteps: (Boolean) -> Unit,
    /** "Not now", so it isn't asked again for two weeks. */
    val onNotNow: () -> Unit,
) {
    val aims: String get() = "Weekday ${kcal(weekdayAim)} \u00b7 Day off ${kcal(dayOffAim)}"
    val stepsLine: String get() = when {
        !setup.stepsOn -> "Off \u00b7 Plate uses your day types only"
        steps?.workday != null && steps.dayOff != null -> "On \u00b7 about ${kcal(steps.workday)} on a weekday, ${kcal(steps.dayOff)} on a day off"
        else -> "On \u00b7 needs ${WeekBurn.MIN_STEP_DAYS} of each kind of day, so your answers count for now"
    }
}

private fun kcal(v: Int) = "%,d".format(v)

/** Profile's pop-up: the setup the first time, then what's set. */
@Composable
internal fun RealWeekBody(w: RealWeek) {
    val c = Plate.colors
    // Stays the setup page while it's being answered.
    val first = remember { !w.setup.answered }
    var said by remember { mutableStateOf(false) }
    if (first) {
        Text("Work days and days off often burn differently. Two taps and Plate's daily aim follows your week.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        Levels("A normal weekday for you", w.setup.workdayFactor) { w.onChange(w.setup.copy(workdayFactor = it)) }
        Levels("A normal day off", w.setup.dayOffFactor) { w.onChange(w.setup.copy(dayOffFactor = it)) }
        if (!said || w.setup.stepsOn) Column(Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.ground).padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text("Use steps from your phone?", style = MaterialTheme.typography.titleSmall)
            Text("Only the daily step count, read on this phone. Nothing leaves it.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button({ w.onSteps(true) }, Modifier.heightIn(min = 52.dp), enabled = !w.setup.stepsOn) { Text(if (w.setup.stepsOn) "\u2713 Allowed" else "Allow") }
                if (!w.setup.stepsOn) TextButton({ said = true; w.onNotNow() }, Modifier.heightIn(min = 48.dp)) { Text("Not now", color = c.muted) }
            }
        }
        if (w.setup.answered) Text("Daily aim now: ${w.aims} kcal", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 14.dp))
        Text("You can change these any time in Profile.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp))
    } else {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(w.setup.stepsOn, role = Role.Switch) { w.onSteps(it) }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Steps from your phone", style = MaterialTheme.typography.bodyLarge)
                Text(w.stepsLine, style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            // Material's own "off" fades into the card, and read as switched off for good.
            Switch(w.setup.stepsOn, null, colors = SwitchDefaults.colors(uncheckedThumbColor = c.muted, uncheckedTrackColor = c.card, uncheckedBorderColor = c.muted))
        }
        HorizontalDivider(color = c.line)
        Levels("A normal weekday", w.setup.workdayFactor) { w.onChange(w.setup.copy(workdayFactor = it)) }
        Levels("A normal day off", w.setup.dayOffFactor) { w.onChange(w.setup.copy(dayOffFactor = it)) }
        Text("Daily aim now: ${w.aims} kcal", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun Levels(question: String, factor: Float?, onPick: (Float) -> Unit) {
    Text(question, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
    WeekBurn.Level.entries.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { l -> FilterChip(factor == l.factor, { onPick(l.factor) }, label = { Text(l.label, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }, modifier = Modifier.weight(1f)) }
        }
    }
}

/** Under today's ring: which kind of day it is, and one tap to swap it, just for today. */
@Composable
internal fun TodayAim(w: RealWeek, aim: Int, today: LocalDate, modifier: Modifier = Modifier) {
    val c = Plate.colors
    val off = w.setup.isDayOff(today)
    val swapped = w.setup.swapped == today.toEpochDay()
    fun pick(dayOff: Boolean) { if (dayOff != off) w.onChange(w.setup.copy(swapped = if (swapped) null else today.toEpochDay())) }
    PlateCard(modifier, padding = 16.dp) {
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append("Aim today ")
                pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold)); append("${kcal(aim)} kcal"); pop()
                append(if (off) ", a day off" else ", a weekday")
            },
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(w.aims, style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 2.dp))
        DayKind(off) { pick(it) } // not ::pick: a reference to a local function compares equal after the state it captured changes
        Text(
            if (swapped) "Just for today. Tomorrow goes back to your normal week."
            else if (off) "Working today? One tap to swap, just for today." else "Off work or on a shift today? One tap to swap, just for today.",
            style = MaterialTheme.typography.bodySmall, color = c.muted,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayKind(off: Boolean, onPick: (Boolean) -> Unit) = FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("Today is a", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodyMedium, color = Plate.colors.muted)
    FilterChip(!off, { onPick(false) }, label = { Text("Weekday") })
    FilterChip(off, { onPick(true) }, label = { Text("Day off") })
}

/** Asked on Progress when the week is set but steps are off: at most once in two weeks. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun StepsAsk(onAllow: () -> Unit, onNotNow: () -> Unit, onNever: () -> Unit) {
    val c = Plate.colors
    ModalBottomSheet(onNotNow, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("Steps would help here", style = PosterType.section)
            Text("\u201cYour real week\u201d can use your daily steps to tell a busy Saturday from a quiet one. Only the step count, read on this phone.", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
            FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onAllow, Modifier.heightIn(min = 52.dp)) { Text("Allow") }
                OutlinedButton(onNotNow, Modifier.heightIn(min = 52.dp)) { Text("Not now") }
            }
            TextButton(onNever, Modifier.heightIn(min = 48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("Don't ask again", color = c.muted) }
        }
    }
}
