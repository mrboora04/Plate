package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.WeekBurn
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Workout
import com.mrboora.plate.data.Workouts
import com.mrboora.plate.ui.components.raised
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Regular day / Irregular day (board IrregularDay, premium): what the chip, the steps card and their pop-ups show and do. */
class RegularDay(
    val state: WeekBurn.DayState,
    val onIrregular: (Boolean) -> Unit,
    /** Turns steps on (asking the phone first) or off. */
    val onSteps: (Boolean) -> Unit,
    /** "Allow steps" and "Check steps" in the Irregular day pop-up. */
    val onAllow: () -> Unit,
    val onCheck: () -> Unit,
    /** A pop-up opened: read the steps again. */
    val onLook: () -> Unit,
    /** "Use my steps" and "Keep 1,790", before steps change the aim (board StepsGoal). */
    val onUse: () -> Unit = {},
    val onKeep: () -> Unit = {},
    /** Minutes are 0 when the calories came from a watch. */
    val onAddWorkout: (kind: String, minutes: Int, kcal: Int) -> Unit = { _, _, _ -> },
    val onRemoveWorkout: (Workout) -> Unit = {},
)

/** The small chip under the date, beside the name. No kcal on it; a dot when the goal moved by itself. */
@Composable
internal fun DayChip(state: WeekBurn.DayState, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Plate.colors
    val shape = RoundedCornerShape(17.dp)
    val lit = state.on || state.nudge
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).minimumInteractiveComponentSize()
            .then(if (state.dot) Modifier.semantics { contentDescription = "${state.chip}, your goal changed" } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.padding(horizontal = 2.dp)) {
        Row(
            Modifier.heightIn(min = 34.dp).clip(shape).background(if (lit) c.card else c.track)
                .border(1.dp, if (lit) c.accent else c.line, shape).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val ink = if (state.nudge) c.accent else c.ink
            Text(state.chip, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 17.sp), fontWeight = if (state.on) FontWeight.SemiBold else FontWeight.Medium, color = ink)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(16.dp), tint = ink)
        }
        if (state.dot) Box(Modifier.align(Alignment.TopEnd).offset(2.dp, (-2).dp).size(14.dp).clip(CircleShape).background(c.card).padding(2.dp).clip(CircleShape).background(c.accent))
        }
    }
}

/** The chip's pop-up: the switch, today's steps, one line on what they do to the aim, and the regular day under it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IrregularDaySheet(d: RegularDay, onDismiss: () -> Unit) {
    val c = Plate.colors
    val s = d.state
    var adding by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { d.onLook() }
    ModalBottomSheet({ d.onKeep(); onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            if (adding && s.on) {
                WorkoutForm(s, onBack = { adding = false }) { kind, minutes, kcal -> d.onAddWorkout(kind, minutes, kcal); adding = false }
                return@Column
            }
            SwitchRow(s.on, d.onIrregular) {
                Text("Irregular day", style = PosterType.section)
                Text(s.sub, style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 4.dp))
            }
            if (s.showsCount) Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Walking()
                Column {
                    Text(WeekBurn.num(s.steps.toInt()), style = PosterType.title)
                    Text("steps today" + s.usual?.let { " \u00b7 usual ${WeekBurn.about(it)}" }.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
            }
            if (s.on) s.workouts.forEach { w ->
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Round(Icons.Rounded.FitnessCenter)
                    Column(Modifier.weight(1f)) {
                        Text(w.kind, style = MaterialTheme.typography.titleMedium)
                        Text(if (w.minutes > 0) "${w.minutes} min \u00b7 \u2248${WeekBurn.num(w.kcal)} kcal" else "${WeekBurn.num(w.kcal)} kcal from your watch", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    }
                    IconButton({ d.onRemoveWorkout(w) }, Modifier.size(48.dp)) { Icon(Icons.Rounded.Close, "Remove ${w.kind}", Modifier.size(20.dp), tint = c.muted) }
                }
            }
            Text(s.line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
            s.small?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp)) }
            if (s.on && s.refused) Link("Allow steps", d.onAllow)
            if (s.none && s.workouts.isEmpty()) Link("Check steps", d.onCheck)
            if (s.on && s.workouts.isEmpty()) Pushed(false, { adding = true }, Modifier.padding(top = 12.dp)) {
                Text("+", color = c.accent, style = MaterialTheme.typography.titleSmall)
                Text("Add workout", style = MaterialTheme.typography.titleSmall)
            }
            HorizontalDivider(Modifier.padding(top = 14.dp), color = c.line)
            // Its own heading, so the steps switch isn't read as a second Irregular day switch.
            Text("Your regular day", Modifier.padding(top = 14.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            RegularPart(d, onDismiss)
        }
    }
}

/** Profile's steps card: today's count and the last active day. */
@Composable
internal fun StepsCard(s: WeekBurn.DayState, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Plate.colors
    val last = if (s.allowed) s.read?.lastActive else null
    val big = LocalDensity.current.fontScale > 1.25f
    @Composable fun lastDay(align: Alignment.Horizontal) = last?.let {
        Column(horizontalAlignment = align) {
            Text(WeekBurn.num(it.steps), style = PosterType.number.copy(fontSize = 18.sp, lineHeight = 20.sp))
            Text("last active day, ${dayName(it.day, s.today)}", style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
    }
    PlateCard(modifier, padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Walking()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (s.allowed) WeekBurn.num(s.steps.toInt()) else "Steps are off", style = PosterType.number)
                Text(if (s.allowed) "steps today" else "Tap to turn them on", style = MaterialTheme.typography.bodySmall, color = c.muted)
                if (big) Box(Modifier.padding(top = 8.dp)) { lastDay(Alignment.Start) }
            }
            if (!big) lastDay(Alignment.End)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = c.accent)
        }
    }
}

/** "Sat" this past week, "Dec 12" before that. */
private fun dayName(day: Long, today: Long): String =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern(if (today - day < 7) "EEE" else "MMM d"))

/** Profile's pop-up: steps on or off, and the one regular aim. */
@Composable
internal fun RegularDayBody(d: RegularDay, onDone: () -> Unit) {
    LaunchedEffect(Unit) { d.onLook() }
    RegularPart(d, onDone)
}

/** The steps switch, the regular aim, and why it is what it is. Turning steps on shows the new aim first. */
@Composable
private fun RegularPart(d: RegularDay, onDone: () -> Unit) {
    val c = Plate.colors
    val s = d.state
    SwitchRow(s.allowed || s.offer != null, d.onSteps) {
        Text("Steps from your phone", style = MaterialTheme.typography.bodyLarge)
        Text(s.stepsLine, style = MaterialTheme.typography.bodySmall, color = c.muted)
    }
    HorizontalDivider(color = c.line)
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("${WeekBurn.num(s.offer?.kcal ?: s.aims.regular.kcal)} kcal", style = PosterType.number)
        Text(s.why, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
    if (s.offer != null) {
        Button({ d.onUse(); onDone() }, Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 52.dp)) { Text("Use my steps") }
        TextButton({ d.onKeep(); onDone() }, Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(min = 48.dp)) { Text("Keep ${WeekBurn.num(s.aims.regular.kcal)}") }
    }
}

@Composable
private fun SwitchRow(on: Boolean, onChange: (Boolean) -> Unit, words: @Composable () -> Unit) {
    val c = Plate.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) { words() }
        // Material's own "off" fades into the card, and read as switched off for good.
        Switch(on, null, colors = SwitchDefaults.colors(uncheckedThumbColor = c.muted, uncheckedTrackColor = c.card, uncheckedBorderColor = c.muted))
    }
}

@Composable
private fun Walking() = Round(Icons.AutoMirrored.Rounded.DirectionsWalk)

@Composable
private fun Round(icon: ImageVector) = Box(Modifier.size(44.dp).clip(CircleShape).background(Plate.colors.track), contentAlignment = Alignment.Center) {
    Icon(icon, null, Modifier.size(24.dp), tint = Plate.colors.ink)
}

@Composable
private fun Link(text: String, onClick: () -> Unit) =
    TextButton(onClick, Modifier.padding(top = 4.dp).heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text(text) }

/** A button with an edge under it, as on the plate builder; the chosen one stays pushed in. */
@Composable
private fun Pushed(on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, words: @Composable () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Row(
        modifier.heightIn(min = 47.dp).raised(on, RoundedCornerShape(24.dp), touch)
            .clickable(touch, LocalIndication.current, role = Role.Button, onClick = onClick).semantics { selected = on }.padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) { words() }
}

private val MINUTES = 5..300
private val WATCH = 10..3_000

/** "Add a workout" (board WorkoutDay), in the same pop-up: what it was, and its minutes or the watch's calories. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutForm(s: WeekBurn.DayState, onBack: () -> Unit, onAdd: (String, Int, Int) -> Unit) {
    val c = Plate.colors
    val losing = s.profile.goal == Goal.LOSE
    var name by rememberSaveable { mutableStateOf("Gym / weights") }
    var minutes by rememberSaveable { mutableStateOf("45") }
    // Null: the minutes count.
    var watch by rememberSaveable { mutableStateOf<String?>(null) }
    val kind = Workouts.kinds.first { it.name == name }
    val range = if (watch != null) WATCH else MINUTES
    val typed = (watch ?: minutes).toIntOrNull()
    val value = typed?.takeIf { it in range }
    val burn = value?.let { if (watch != null) it else Workouts.kcal(kind, it, s.profile.weightKg) }
    fun set(v: String) { if (watch != null) watch = v else minutes = v }
    // Read when it's pressed: a button may still hold the numbers it was drawn with.
    fun step(up: Boolean) {
        val now = (watch ?: minutes).toIntOrNull() ?: 0
        val by = if (watch != null) 10 else 5
        set((if (up) now + by else now - by).coerceIn(if (watch != null) WATCH else MINUTES).toString())
    }
    BackHandler(onBack = onBack)
    Text("Add a workout", Modifier.semantics { heading() }, style = PosterType.section)
    FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Workouts.kinds.forEach { k -> Pushed(k.name == name, { name = k.name }) { Text(k.name, style = MaterialTheme.typography.titleSmall) } }
    }
    val label = if (watch != null) "Active calories" else "Minutes"
    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Stepper("\u2212", "Less", (typed ?: 0) > range.first, raised = true) { step(false) }
        BasicTextField(
            watch ?: minutes, { v -> if (v.length <= 4 && v.all { it in '0'..'9' }) set(v) },
            Modifier.widthIn(min = 70.dp).width(IntrinsicSize.Min).border(2.dp, if (value == null) c.over else c.ink, RoundedCornerShape(12.dp)).padding(horizontal = 6.dp, vertical = 10.dp).semantics { contentDescription = label },
            textStyle = MaterialTheme.typography.titleMedium.copy(color = c.ink, textAlign = TextAlign.Center), singleLine = true,
            cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        )
        Stepper("+", "More", (typed ?: 0) < range.last, raised = true) { step(true) }
    }
    Link(if (watch != null) "Use minutes instead" else "I have the calories from my watch") { watch = if (watch != null) null else ((burn ?: 200) / 10 * 10).coerceIn(WATCH).toString() }
    Text(
        burn?.let { "\u2248${WeekBurn.num(it)} kcal, and ${if (losing) "half" else "all of it"} goes to your goal" } ?: "Pick ${range.first} to ${WeekBurn.num(range.last)}",
        Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleSmall,
    )
    Text(
        when {
            watch != null -> "Use \u201cactive\u201d, not \u201ctotal\u201d. Total also counts resting."
            !s.allowed -> "Only a workout beyond your usual. Your goal already counts the ones you normally do."
            kind.steps -> "Your steps may include this too, so only the larger of the two counts."
            losing -> "Half, because you\u2019re losing weight."
            else -> ""
        },
        Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, minLines = 2,
    )
    Button({ burn?.let { onAdd(name, if (watch != null) 0 else value, it) } }, Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 52.dp), enabled = burn != null) { Text("Add workout") }
    TextButton(onBack, Modifier.padding(top = 2.dp).fillMaxWidth().heightIn(min = 48.dp)) { Text("Back") }
}
