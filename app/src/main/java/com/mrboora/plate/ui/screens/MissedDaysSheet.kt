package com.mrboora.plate.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.DaySummary
import com.mrboora.plate.data.MissedDays
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** "Tue, Dec 1". */
internal fun shortDay(day: Long): String = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEE, MMM d"))

/** "Tue", for "usual Tue". */
private fun weekdayShort(day: Long): String = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEE"))

/**
 * Days with nothing logged in the last week (UI/UX mockup "Missed a day?", approved Dec 8): each
 * day chooses on its own, Skip or Use ≈ its usual day, with the number shown before choosing.
 * Before 7 full days only Skip is offered, with how close they are. Nothing is filled in until
 * they choose.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissedDaysSheet(
    missed: List<Long>,
    history: List<DaySummary>,
    /** What counts as a fully logged day ([com.mrboora.plate.data.Forecast.halfLoggedBelow]). */
    minKcal: Float,
    onSkip: (Long) -> Unit,
    onUse: (Long, MissedDays.Estimate) -> Unit,
    onLogNow: (Long) -> Unit,
    onLater: () -> Unit,
) {
    val c = Plate.colors
    val days = missed.sorted()
    val one = days.size == 1
    val realDays = history.count { !it.estimated && !it.partly && it.kcal >= minKcal }
    val early = realDays < MissedDays.MIN_REAL_DAYS
    ModalBottomSheet(onLater, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (one) "${shortDay(days.first())} not logged" else "${days.size} days not logged", style = PosterType.section)
            if (early) {
                Text(
                    (if (one) "It will" else "They will") + " be left out of your forecast. Once you've logged 7 full days, Plate can fill a gap with your usual day instead.",
                    style = MaterialTheme.typography.bodyMedium, color = c.muted,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text("Full days logged", style = MaterialTheme.typography.labelMedium, color = c.muted, modifier = Modifier.weight(1f))
                        Text("$realDays of ${MissedDays.MIN_REAL_DAYS}", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    }
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.track)) {
                        Box(Modifier.fillMaxWidth(realDays / MissedDays.MIN_REAL_DAYS.toFloat()).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.accent))
                    }
                }
                Button(
                    { days.forEach(onSkip) }, Modifier.fillMaxWidth().height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                ) { Text(if (one) "OK, skip it" else "OK, skip them") }
                TextButton({ onLogNow(days.last()) }, Modifier.fillMaxWidth()) { Text("Log it now", color = c.muted) }
            } else {
                Text(
                    if (one) "Your forecast can count it as a usual day, or leave it out." else "Your forecast can count them as a usual day, or leave them out.",
                    style = MaterialTheme.typography.bodyMedium, color = c.muted,
                )
                days.forEach { day ->
                    val est = MissedDays.estimate(history, day, minKcal)
                    Column(
                        Modifier.fillMaxWidth().border(1.dp, c.track, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(shortDay(day), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(
                                if (est == null) "Log it, or skip it"
                                else "usual ${if (est.sameWeekday) weekdayShort(day) else "day"} ≈ %,d kcal".format(est.kcal.roundToInt()),
                                style = MaterialTheme.typography.labelMedium, color = c.muted,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                { onSkip(day) }, Modifier.weight(1f).height(44.dp),
                                border = BorderStroke(1.dp, c.accent), colors = ButtonDefaults.outlinedButtonColors(contentColor = c.accent),
                            ) { Text("Skip") }
                            Button(
                                { if (est != null) onUse(day, est) else onLogNow(day) }, Modifier.weight(1.4f).height(44.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            ) { Text(if (est != null) "Use ≈ %,d".format(est.kcal.roundToInt()) else "Log it now") }
                        }
                    }
                }
                TextButton(onLater, Modifier.fillMaxWidth()) { Text("Decide later", color = c.muted) }
            }
        }
    }
}
