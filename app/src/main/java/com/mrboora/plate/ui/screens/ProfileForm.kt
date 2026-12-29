package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.mrboora.plate.ui.theme.PosterType
import kotlinx.coroutines.launch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.ui.components.Eyebrow
import com.mrboora.plate.ui.components.LocalUnits
import com.mrboora.plate.data.Units
import com.mrboora.plate.data.cmFrom
import com.mrboora.plate.data.feetInches
import com.mrboora.plate.data.height
import com.mrboora.plate.data.kgFrom
import com.mrboora.plate.data.mlFrom
import com.mrboora.plate.data.paceSteps
import com.mrboora.plate.data.volume
import com.mrboora.plate.data.volumeValue
import com.mrboora.plate.data.weight
import com.mrboora.plate.data.weightValue
import com.mrboora.plate.data.weightRaw
import kotlin.math.roundToInt
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.components.TABULAR
import com.mrboora.plate.ui.theme.Plate

fun String.toNumber(): Float? = com.mrboora.plate.data.Numbers.parse(this)

/** Up to two decimals, trailing zeros dropped: 80 → "80", 0.25 → "0.25", 79.9 → "79.9". */
fun Float.clean(): String = "%.2f".format(java.util.Locale.US, this).trimEnd('0').trimEnd('.')

/**
 * Shared by onboarding and "Edit profile". Calls [onSave] only with valid values. Weight, height
 * and water are typed in the user's units ([onUnits] changes them right here) and saved metric.
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ProfileForm(initial: Profile?, saveLabel: String, onUnits: (Units.Prefs) -> Unit = {}, targetsFor: ((Profile) -> com.mrboora.plate.data.Targets)? = null, onSave: (Profile) -> Unit) {
    val u = LocalUnits.current
    // The first time (board FirstMeal): nothing is picked for the person, and the page asks only what it needs.
    val setup = initial == null
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var sex by rememberSaveable { mutableStateOf<Sex?>(initial?.sex) }
    var age by rememberSaveable { mutableStateOf(initial?.age?.toString() ?: "") }
    // Height: cm, or feet and inches in two boxes.
    var height by rememberSaveable { mutableStateOf(initial?.heightCm?.roundToInt()?.toString() ?: "") }
    var feet by rememberSaveable { mutableStateOf(initial?.heightCm?.let { feetInches(it).first.toString() } ?: "") }
    var inches by rememberSaveable { mutableStateOf(initial?.heightCm?.let { feetInches(it).second.toString() } ?: "") }
    var weight by rememberSaveable { mutableStateOf(initial?.weightKg?.let { u.weightValue(it).clean() } ?: "") }
    // Under 18 there was no goal: turning 18 asks for one, with nothing picked (board TeenGaps).
    val wasYoung = initial != null && initial.age < Nutrition.ADULT
    var goalWeight by rememberSaveable { mutableStateOf(initial?.goalWeightKg?.takeUnless { wasYoung }?.let { u.weightValue(it).clean() } ?: "") }
    var activity by rememberSaveable { mutableStateOf(initial?.activity ?: Activity.LIGHT) }
    var goal by rememberSaveable { mutableStateOf<Goal?>(initial?.goal?.takeUnless { wasYoung }) }
    var pace by rememberSaveable { mutableStateOf(initial?.paceKgPerWeek?.takeUnless { wasYoung } ?: 0.5f) }
    var water by rememberSaveable { mutableStateOf(u.volumeValue(initial?.waterGoalMl ?: 2000).clean()) }

    // Switching units converts what's already typed, so nothing has to be typed again.
    fun switch(to: Units.Prefs) {
        if (to.weight != u.weight) {
            fun conv(t: String) = t.toNumber()?.let { to.weightValue(u.kgFrom(it)).clean() } ?: t
            weight = conv(weight); goalWeight = conv(goalWeight)
        }
        if (to.volume != u.volume) water = water.toNumber()?.let { to.volumeValue(u.mlFrom(it)).clean() } ?: water
        onUnits(to)
    }

    // A box left as it was keeps its exact saved value: 2,500 ml shows as 84.5 fl oz, which
    // would come back as 2,499 ml.
    fun <T> same(shown: String, metric: T?, show: (T) -> String): T? = metric?.takeIf { shown == show(it) }
    val ageN = age.toNumber()?.takeIf { it % 1f == 0f }?.toInt()
    val heightN = if (u.height == Units.Height.CM) same(height, initial?.heightCm) { it.roundToInt().toString() } ?: height.toNumber()
    else same("$feet $inches", initial?.heightCm) { feetInches(it).let { (f, i) -> "$f $i" } }
        ?: feet.toNumber()?.let { f -> cmFrom(f, inches.toNumber() ?: 0f) }
    val weightN = same(weight, initial?.weightKg) { u.weightValue(it).clean() } ?: weight.toNumber()?.let(u::kgFrom)
    val young = if (wasYoung) ageN == null || ageN < Nutrition.ADULT else ageN != null && ageN in 13 until Nutrition.ADULT
    val grown = wasYoung && !young
    // The first goal, in setup or on turning 18.
    val first = setup || grown
    // Under 18 there is no goal, goal weight, pace or target; the first time those are asked only when the weight is to change.
    val moving = !young && (goal == Goal.LOSE || goal == Goal.GAIN)
    val goalN = if (young || first && !moving || goal == Goal.MAINTAIN && goalWeight.isBlank()) weightN
    else same(goalWeight, initial?.goalWeightKg) { u.weightValue(it).clean() } ?: goalWeight.toNumber()?.let(u::kgFrom)
    val waterN = same(water, initial?.waterGoalMl) { u.volumeValue(it).clean() } ?: water.toNumber()?.let(u::mlFrom)?.let(com.mrboora.plate.data.WaterContainers::roundGoal)

    // The same limits whatever the units, said in the user's units.
    val weightRange = "${u.weight(30f)}–${u.weight(350f)}"
    val errors = buildMap {
        if (name.isBlank()) put("name", "Tell us what to call you")
        if (ageN == null || ageN !in 13..100) put("age", "Age 13–100")
        if (heightN == null || heightN !in 100f..250f) put("height", "${u.height(100f)}–${u.height(250f)}")
        if (weightN == null || weightN !in 30f..350f) put("weight", weightRange)
        if (sex == null) put("sex", "Pick one")
        if (goal == null && !young) put("aim", "Pick one")
        if (young || first && !moving) Unit
        else if (goalN == null || goalN !in 30f..350f) put("goal", weightRange)
        else if (weightN != null && goal == Goal.LOSE && goalN >= weightN) put("goal", "Should be below your current weight")
        else if (weightN != null && goal == Goal.GAIN && goalN <= weightN) put("goal", "Should be above your current weight")
        if (waterN == null || waterN !in 500..6000) put("water", "${u.volume(500)}–${u.volume(6000)}")
    }
    var tried by rememberSaveable { mutableStateOf(false) }
    fun err(k: String) = if (tried) errors[k] else null
    // Save with a field wrong: scroll to the first one (2.16.8 test: the name box was off the top).
    val order = if (setup) listOf("name", "aim", "sex", "age", "height", "weight", "goal", "water") else listOf("name", "age", "height", "weight", "aim", "goal", "water")
    val bring = remember { order.associateWith { androidx.compose.foundation.relocation.BringIntoViewRequester() } }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun at(k: String, m: Modifier = Modifier.fillMaxWidth()) = m.bringIntoViewRequester(bring.getValue(k))

    val preview = if (errors.isEmpty()) Profile(
        name = name.trim(), sex = sex!!, age = ageN!!, heightCm = heightN!!, weightKg = weightN!!,
        goalWeightKg = goalN!!, activity = activity, goal = if (young) Goal.MAINTAIN else goal!!,
        paceKgPerWeek = if (!moving) 0f else pace, waterGoalMl = waterN!!,
    ) else null

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Field("Your name", name, { name = it }, err("name"), KeyboardType.Text, at("name"))

        UnitsCard(u, ::switch)

        if (setup) PickOne("Your goal", Goal.entries, goal, { it.label }, err("aim"), !young, at("aim")) { goal = it }
        PickOne("Sex (for the energy formula)", Sex.entries, sex, { it.label }, err("sex"), true, if (setup) at("sex") else Modifier.fillMaxWidth()) { sex = it }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Age", age, { age = it }, err("age"), KeyboardType.Number, at("age", Modifier.weight(1f)))
            if (u.height == Units.Height.CM) {
                Field("Height (cm)", height, { height = it }, err("height"), KeyboardType.Decimal, at("height", Modifier.weight(1f)))
            } else {
                Field("Feet", feet, { feet = it }, err("height"), KeyboardType.Number, at("height", Modifier.weight(0.5f)))
                Field("Inches", inches, { inches = it }, null, KeyboardType.Decimal, Modifier.weight(0.5f))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Weight (${u.weight.label})", weight, { weight = it }, err("weight"), KeyboardType.Decimal, at("weight", Modifier.weight(1f)))
            if (!first && !young || setup && moving) Field("Goal weight (${u.weight.label})", goalWeight, { goalWeight = it }, err("goal"), KeyboardType.Decimal, at("goal", Modifier.weight(1f)))
        }

        if (grown) FormNote("You\u2019re $ageN, so Plate can plan with you now. Pick a goal.")
        if (!setup) PickOne("Goal", Goal.entries, goal, { it.label }, err("aim"), !young, at("aim")) { goal = it }
        if (grown && moving) Field("Goal weight (${u.weight.label})", goalWeight, { goalWeight = it }, err("goal"), KeyboardType.Decimal, at("goal"))
        if (moving) {
            Eyebrow("Pace per week")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Round steps in the user's unit: ¼ to 1 kg, or ½ to 2 lb, a week.
                val steps = u.paceSteps().map(u::kgFrom)
                // A pace set in the other unit (0.5 kg = 1.1 lb) stays as its own chip, chosen.
                val all = if (steps.none { kotlin.math.abs(it - pace) < 0.01f }) (steps + pace).sorted() else steps
                all.forEach { kg ->
                    val v = ((u.weightRaw(kg) * 100f).roundToInt() / 100f).clean()
                    FilterChip(kotlin.math.abs(pace - kg) < 0.01f, { pace = kg }, label = { Text("$v ${u.weight.label}") })
                }
            }
        }

        if (setup) ActivityLine(activity) { activity = it }
        else {
            Eyebrow("Activity")
            ActivityChoices(activity) { activity = it }
            Field("Daily water goal (${u.volume.label})", water, { water = it }, err("water"), KeyboardType.Number, at("water"))
        }

        if (preview != null && (first || young)) setupNote(preview, goal, Nutrition.targets(preview).kcal)?.let { FormNote(it) }
        if (preview != null && young) PlateCard {
            Text("Your food diary", style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.height(2.dp))
            Text("Log what you eat and see what’s good in it. No calorie target.", style = MaterialTheme.typography.bodyMedium, color = Plate.colors.muted)
        } else if (preview != null && first) {
            val t = Nutrition.targets(preview)
            PlateCard {
                Eyebrow("Your daily target")
                Text("%,d kcal".format(t.kcal), style = MaterialTheme.typography.displayMedium.merge(TextStyle(fontFeatureSettings = TABULAR)))
                Spacer(Modifier.height(4.dp))
                Text(
                    if (preview.sex == Sex.FEMALE) "Not for pregnancy, breastfeeding or a medical condition. Ask your doctor what to eat." else "If you have a medical condition, ask your doctor what to eat.",
                    style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted,
                )
            }
        } else if (preview != null) {
            val burn = com.mrboora.plate.data.BurnFactor.get(androidx.compose.ui.platform.LocalContext.current)
            val t = targetsFor?.invoke(preview) ?: Nutrition.targets(preview, burn)
            PlateCard {
                Eyebrow("Your daily target")
                Text(
                    "%,d kcal".format(t.kcal),
                    style = MaterialTheme.typography.displayMedium.merge(TextStyle(fontFeatureSettings = TABULAR)),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Protein ${t.proteinG} g · Carbs ${t.carbsG} g · Fat ${t.fatG} g",
                    style = MaterialTheme.typography.bodyMedium, color = Plate.colors.muted,
                )
                Text(
                    "Resting ${"%,d".format(t.bmr)} kcal × activity = ${"%,d".format(t.tdee)} kcal to maintain",
                    style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted,
                )
            }
        }

        Button(
            onClick = {
                tried = true
                if (preview != null) onSave(preview)
                else order.firstOrNull { it in errors }?.let { k -> scope.launch { bring.getValue(k).bringIntoView() } }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(saveLabel) }
        if (tried && errors.isNotEmpty()) {
            val first = order.firstOrNull { it in errors }
            val label = mapOf("name" to "your name", "age" to "age", "height" to "height", "weight" to "weight", "aim" to "your goal", "sex" to "sex", "goal" to "goal weight", "water" to "water goal")
            Text("Check ${first?.let(label::get) ?: "the highlighted fields"}: ${first?.let(errors::get) ?: ""}".trimEnd(' ', ':') + ".", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A line the form says by itself, read aloud when it appears. */
@Composable
private fun FormNote(text: String) = Text(
    text, style = MaterialTheme.typography.bodyMedium,
    modifier = Modifier.fillMaxWidth().background(Plate.colors.track, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
)

/** Why the target isn't what was asked for, or null. It never names a weight to aim at (nutrition thread, Dec 29). */
internal fun setupNote(p: Profile, asked: Goal?, kcal: Int): String? = when {
    p.age < Nutrition.ADULT -> "Plate doesn\u2019t plan weight changes under 18. A doctor or parent can help with food and growth."
    asked != Goal.LOSE -> null
    Nutrition.thin(p.weightKg, p.heightCm) -> "Plate won\u2019t set a lower target for you right now, so it stays at ${"%,d".format(kcal)} kcal. A doctor can help with what suits you."
    Nutrition.bmi(p.goalWeightKg, p.heightCm) < Nutrition.LEAST_BMI -> "That goal is lower than Plate can plan for. Try a higher one, or ask a doctor what suits you."
    else -> null
}

/** A row of answers with none picked until the person picks; [error] marks it when Start is tapped too soon. */
@Composable
private fun <T> PickOne(title: String, all: List<T>, chosen: T?, label: (T) -> String, error: String?, enabled: Boolean, modifier: Modifier, onPick: (T) -> Unit) {
    val red = MaterialTheme.colorScheme.error
    Column(modifier) {
        Eyebrow(title)
        Spacer(Modifier.height(14.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f)) {
            all.forEachIndexed { i, x ->
                SegmentedButton(
                    enabled && chosen == x, { onPick(x) }, SegmentedButtonDefaults.itemShape(i, all.size), enabled = enabled,
                    border = if (error != null) SegmentedButtonDefaults.borderStroke(red, 2.dp) else SegmentedButtonDefaults.borderStroke(MaterialTheme.colorScheme.outline),
                ) { Text(label(x)) }
            }
        }
        if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = red, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
    }
}

@Composable
private fun ActivityChoices(activity: Activity, onPick: (Activity) -> Unit) {
    Column {
        Activity.entries.forEach { a ->
            Row(
                Modifier.fillMaxWidth().selectable(activity == a, role = Role.RadioButton) { onPick(a) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(activity == a, null)
                Column(Modifier.padding(start = 8.dp)) {
                    Text(a.label, style = MaterialTheme.typography.titleSmall)
                    Text(a.detail, style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
                }
            }
        }
    }
}

/** The first time: what most people are, and Change. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActivityLine(activity: Activity, onPick: (Activity) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(activity.label, style = MaterialTheme.typography.titleMedium)
            Text(activity.detail, style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
        }
        TextButton({ open = true }, Modifier.semantics { contentDescription = "Change how active you are" }) { Text("Change") }
    }
    if (open) ModalBottomSheet({ open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Plate.colors.card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 18.dp)) {
            Text("HOW ACTIVE ARE YOU?", style = PosterType.section, modifier = Modifier.padding(bottom = 6.dp))
            ActivityChoices(activity) { onPick(it); open = false }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    error: String?,
    type: KeyboardType,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        modifier = modifier,
    )
}
