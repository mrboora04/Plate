package com.mrboora.plate.ui.screens

import androidx.compose.ui.draw.clip
import androidx.compose.material3.SegmentedButton
import com.mrboora.plate.ui.components.LocalUnits
import com.mrboora.plate.data.Units
import com.mrboora.plate.data.weight
import com.mrboora.plate.data.weightRaw
import com.mrboora.plate.data.weightValue
import com.mrboora.plate.data.num1
import com.mrboora.plate.data.volume
import com.mrboora.plate.data.volumeNumber
import com.mrboora.plate.data.height
import com.mrboora.plate.ui.theme.PosterType
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.toggleable
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Targets
import com.mrboora.plate.ui.components.Eyebrow
import com.mrboora.plate.ui.components.MorphBlob
import com.mrboora.plate.ui.components.PlateCard
import com.mrboora.plate.ui.components.ProgressRing
import com.mrboora.plate.ui.components.PulseDot
import com.mrboora.plate.ui.components.TABULAR
import com.mrboora.plate.ui.theme.Display
import com.mrboora.plate.ui.theme.Plate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val tab = TextStyle(fontFeatureSettings = TABULAR)

/**
 * The profile combines two plates from the Next Design Atlas:
 * "A name that responds" (letters that thicken, a hand-drawn stroke) and
 * "Clinical, but warm" (living shapes and exact numbers in rings).
 */
@Composable
fun ProfileScreen(
    profile: Profile,
    targets: Targets,
    currentKg: Float,
    startKg: Float,
    contentPadding: PaddingValues,
    onEdit: () -> Unit,
    onReset: () -> Unit,
    /** The selfies at the top; none taken yet = Plate's own shapes. */
    photos: ProfilePhotos? = null,
    /** What the Selfies pop-up holds. */
    selfieSettings: (@Composable () -> Unit)? = null,
    /** The log behind the goal's date and the Forecast pop-up. */
    forecast: ForecastInput? = null,
    /** Opens the file picker to delete old Plate….apk installers from Downloads. */
    onCleanInstallers: (() -> Unit)? = null,
    /** Change kg/lb, cm/ft in, ml/fl oz. */
    onUnits: (Units.Prefs) -> Unit = {},
    /** Food requests, newest first, with their pop-ups. */
    requests: List<com.mrboora.plate.data.FoodRequest> = emptyList(),
    requestFood: suspend (com.mrboora.plate.data.FoodRequest) -> com.mrboora.plate.data.FoodItem? = { null },
    onLogRequest: (com.mrboora.plate.data.FoodRequest, com.mrboora.plate.data.FoodItem) -> Unit = { _, _ -> },
    onCheckRequests: suspend () -> Unit = {},
    onDeleteRequest: (Long) -> Unit = {},
    onResendRequest: (com.mrboora.plate.data.FoodRequest) -> Unit = {},
    /** Daily-burn adjustment applied from "your log vs your scale" (1 = none), and its undo. */
    burnFactor: Float = 1f,
    onUndoBurn: () -> Unit = {},
    /** Country for restaurant and packaged-food results ([com.mrboora.plate.data.Country]), and its change. */
    country: String = "",
    onCountry: (String) -> Unit = {},
    phoneCountry: String = country,
    extraCountry: String = "",
    onExtraCountry: (String) -> Unit = {},
    /** The places whose foods are in search ([com.mrboora.plate.data.Packs]), and changing them. */
    packs: com.mrboora.plate.data.Packs.State = com.mrboora.plate.data.Packs.State(),
    onAddPlace: (String) -> Unit = {},
    onRemovePlace: (String) -> Unit = {},
    onCanada: (Boolean) -> Unit = {},
    /** Foods I don't eat (premium); null hides its row. */
    avoid: Set<String>? = null,
    onAvoid: (Set<String>) -> Unit = {},
    /** Regular day and steps (premium, board IrregularDay); null hides the steps card. */
    regular: RegularDay? = null,
) {
    val c = Plate.colors
    val u = LocalUnits.current
    var confirmReset by remember { mutableStateOf(false) }
    var sheet by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Popup?>(null) }
    // One answer for the goal's date: the card, the Forecast pop-up and Progress share it.
    val now = forecast?.let { rememberForecast(profile, currentKg, it) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val side = Modifier.padding(horizontal = 16.dp)

    LazyColumn(contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            if (photos != null && photos.days.isNotEmpty()) Column {
                PhotoPair(photos, profile.goal)
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Eyebrow("Profile")
                    ResponsiveName(profile.name)
                    PenStroke(Modifier.fillMaxWidth(0.7f).height(14.dp))
                    Spacer(Modifier.height(8.dp))
                    GoalLine(profile, targets, u)
                }
            } else Box(Modifier.fillMaxWidth().height(300.dp)) {
                MorphBlob(listOf(c.peach, c.pink, c.lilac), Modifier.size(320.dp).align(Alignment.TopEnd).offset(90.dp, (-40).dp))
                MorphBlob(listOf(c.sky, c.skyDeep), Modifier.size(150.dp).align(Alignment.BottomEnd).offset((-30).dp, 0.dp), periodMs = 12000, seed = 2.3f, reverse = true)
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Eyebrow("Profile")
                    ResponsiveName(profile.name)
                    PenStroke(Modifier.fillMaxWidth(0.7f).height(18.dp))
                    Spacer(Modifier.height(12.dp))
                    GoalLine(profile, targets, u)
                }
            }
        }

        item { GoalCard(profile, currentKg, startKg, now, forecast?.today ?: 0L, u, side) { sheet = Popup.FORECAST } }

        item {
            val litres = u.volume == Units.Volume.ML
            val stats = listOf(
                num1(u.weightValue(currentKg)) to "${u.weight.label} now",
                if (u.height == Units.Height.CM) "${profile.heightCm.roundToInt()}" to "cm" else u.height(profile.heightCm).replace(" ", "") to "tall",
                "%.1f".format(Nutrition.bmi(currentKg, profile.heightCm)) to "BMI",
                if (litres) (((profile.waterGoalMl / 100f).roundToInt() / 10f).clean() to "L water") else (u.volumeNumber(profile.waterGoalMl) to "fl oz water"),
            )
            // Large text: two rows of two, so no number is cut.
            Column(side, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                stats.chunked(if (LocalDensity.current.fontScale > 1.25f) 2 else 4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { (v, l) -> Stat(v, l, Modifier.weight(1f)) { sheet = Popup.NUMBERS } } }
                }
            }
        }

        if (regular != null) item { StepsCard(regular.state, side) { sheet = Popup.REGULAR } }

        item {
            val rows = buildList {
                add(Triple("Daily target", "%,d kcal".format(targets.kcal), Popup.TARGET))
                add(Triple("Your foods", packs.summary, Popup.FOODS))
                if (avoid != null) {
                    add(Triple("Foods I don't eat", dontEatLine(avoid), Popup.AVOID))
                    add(Triple("How food is explained", com.mrboora.plate.data.Explain.level.value?.label ?: "Not picked", Popup.EXPLAIN))
                }
                if (selfieSettings != null) add(Triple("Selfies", (photos?.days?.size ?: 0).let { if (it == 0) "None yet" else "$it photo${if (it == 1) "" else "s"}" }, Popup.SELFIES))
                add(Triple("Units", listOf(u.weight.label, u.height.label, u.volume.label).joinToString(", "), Popup.UNITS))
                if (requests.isNotEmpty()) {
                    val ready = requests.count { it.done && !it.logged }
                    add(Triple("Food requests", if (ready > 0) "$ready ready to log" else "${requests.size} sent", Popup.REQUESTS))
                }
            }
            // The row just changed in its pop-up shows its new value on the same green as "just added" on Today.
            var before by remember { mutableStateOf<Pair<Popup, String>?>(null) }
            var washed by remember { mutableStateOf<Popup?>(null) }
            LaunchedEffect(sheet) {
                washed = null
                val was = before
                if (sheet == null && was != null) {
                    before = null
                    if (rows.any { it.third == was.first && it.second != was.second }) { washed = was.first; delay(WASH_MS); washed = null }
                }
            }
            PlateCard(side, padding = 0.dp) {
                rows.forEachIndexed { i, (label, value, opens) ->
                    OpenRow(label, value, last = i == rows.lastIndex, washed = washed == opens) { before = opens to value; sheet = opens }
                }
            }
        }

        if (com.mrboora.plate.data.Premium.testBuild()) item { PremiumCard(side) }

        item {
            Button(onEdit, side.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Edit profile and goals")
            }
        }

        item { PlateCard(side, padding = 0.dp) { OpenRow("Share, tidy up or erase", last = true) { sheet = Popup.MORE } } }

        item {
            // The installed version, read from the app itself, so it's always the one you have.
            val version = remember {
                runCatching {
                    val info = context.packageManager.getPackageInfo(context.packageName, 0)
                    "Plate ${info.versionName} · build ${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info)}"
                }.getOrNull()
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(version.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall.merge(tab), color = c.muted)
                TextButton({ sheet = Popup.DATA }, contentPadding = PaddingValues(0.dp)) { Text("Where food data comes from") }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }

    val close = { sheet = null }
    when (sheet) {
        null -> {}
        Popup.FORECAST -> if (forecast != null) ProfileSheet("Forecast", close) {
            ForecastBody(profile, currentKg, targets.kcal, forecast)
        }
        Popup.TARGET -> ProfileSheet("Daily target", close) { TargetBody(profile, targets, burnFactor, onUndoBurn, u, regular?.state?.levelName ?: profile.activity.label) }
        Popup.FOODS -> ProfileSheet("Your foods", close) {
            CountryChoice(country, phoneCountry, extraCountry, packs.canada, onCountry, onExtraCountry)
            Spacer(Modifier.height(18.dp))
            YourFoodsChoices(packs, onAddPlace, onRemovePlace, onCanada, setOf(country, extraCountry))
        }
        Popup.AVOID -> if (avoid != null) ProfileSheet("Foods I don't eat", close) { FoodsIDontEatChoices(avoid, onAvoid) }
        Popup.REGULAR -> if (regular != null) ProfileSheet("Your regular day", close) { RegularDayBody(regular) }
        Popup.EXPLAIN -> ProfileSheet("How food is explained", close) {
            ExplainChoices(com.mrboora.plate.data.Explain.level.value) { com.mrboora.plate.data.Explain.set(context, it) }
        }
        Popup.SELFIES -> if (selfieSettings != null) ProfileSheet("Selfies", close) { selfieSettings() }
        Popup.UNITS -> ProfileSheet("Units", close) { UnitsChoices(u, onUnits) }
        Popup.NUMBERS -> ProfileSheet("Your numbers", close) {
            val bmi = Nutrition.bmi(currentKg, profile.heightCm)
            SheetLine("Weight now", u.weight(currentKg))
            SheetLine("Started at", u.weight(startKg))
            SheetLine("Height", u.height(profile.heightCm))
            SheetLine("BMI, ${Nutrition.bmiLabel(bmi).lowercase()}", "%.1f".format(bmi))
            SheetLine("Age and sex", "${profile.age}, ${profile.sex.label.lowercase()}")
            SheetLine("Water a day", u.volume(profile.waterGoalMl))
        }
        Popup.REQUESTS -> if (requests.isNotEmpty()) ProfileSheet("Food requests", close) {
            RequestsList(requests, requestFood, onLogRequest, onCheckRequests, onDeleteRequest, onResendRequest)
        }
        Popup.MORE -> ProfileSheet("Share, tidy up or erase", close) {
            PlateCard(padding = 0.dp) {
                OpenRow("Share Plate with a friend") { close(); shareApp(context) }
                if (onCleanInstallers != null) OpenRow("Clean up old Plate installers") { close(); onCleanInstallers() }
                OpenRow("Erase all data", last = true, labelColor = c.over) { close(); confirmReset = true }
            }
        }
        Popup.DATA -> ProfileSheet("Where food data comes from", close) {
            Text(
                "Built-in foods include information from Health Canada's Canadian Nutrient File, licensed under the Open Government Licence – Canada. Canadian restaurant menus from each chain's own nutrition pages. US restaurant items and some packaged foods from USDA FoodData Central (public domain). Online food data from Open Food Facts, available under the Open Database License.",
                style = MaterialTheme.typography.bodyMedium, color = c.muted,
            )
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Erase everything?") },
            text = { Text("This deletes your profile, food diary, weigh-ins and saved foods from this phone. It can't be undone.") },
            confirmButton = { TextButton({ confirmReset = false; onReset() }) { Text("Erase", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ confirmReset = false }) { Text("Cancel") } },
        )
    }
}

/** Profile's pop-ups, one open at a time. */
private enum class Popup { FORECAST, TARGET, FOODS, AVOID, REGULAR, EXPLAIN, SELFIES, UNITS, NUMBERS, REQUESTS, MORE, DATA }

/** How long a changed row stays lit. */
private const val WASH_MS = 1_400L

@Composable
private fun GoalLine(profile: Profile, targets: Targets, u: Units.Prefs) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PulseDot(Plate.colors.good)
        Spacer(Modifier.width(8.dp))
        Text(goalLine(profile, u), style = MaterialTheme.typography.labelMedium.merge(tab), color = Plate.colors.ink)
    }
}

/** The goal ring's share and what's written in it: how far along, or the weight now when the goal is to stay. */
internal fun goalRing(profile: Profile, startKg: Float, currentKg: Float, u: Units.Prefs): Pair<Float, String> {
    if (profile.goal == Goal.MAINTAIN) return 1f to u.weight(currentKg).substringBefore(' ')
    val share = goalProgress(profile.goal, startKg, currentKg, profile.goalWeightKg)
    return share to "${(share * 100).roundToInt()}%"
}

/** "100 kg by Sep 5" and "at what you eat now": the same words on Profile and Progress. */
internal fun goalWords(profile: Profile, currentKg: Float, now: ForecastNow?, today: Long, u: Units.Prefs): Pair<String, String> {
    val goalKg = u.weight(profile.goalWeightKg)
    val weeks = Nutrition.weeksToGoal(profile, currentKg)
    val day = now?.takeIf { !it.empty }?.result?.goalDay
    return when {
        profile.goal == Goal.MAINTAIN -> "Stay at $goalKg" to (currentKg - profile.goalWeightKg).let { off ->
            if (abs(off) <= 1f) "Holding steady around here" else "${u.weight(abs(off))} ${if (off > 0) "above" else "below"} it now"
        }
        weeks == 0 -> goalKg to "You've reached it"
        day != null -> "$goalKg by ${goalDate(day, today)}" to "at what you eat now"
        now == null -> goalKg to (if (weeks != null) "About $weeks week${if (weeks == 1) "" else "s"} at your pace" else "")
        now.empty -> goalKg to "Log a meal to see your date"
        else -> goalKg to "Not at this rate, going by what you eat now"
    }
}

/** How far you've come, and the one date the log points to. Tap for how it's worked out. */
@Composable
private fun GoalCard(
    profile: Profile, currentKg: Float, startKg: Float, now: ForecastNow?, today: Long, u: Units.Prefs, modifier: Modifier, onOpen: () -> Unit,
) {
    val c = Plate.colors
    val (title, line) = goalWords(profile, currentKg, now, today, u)
    PlateCard(modifier, padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().then(if (now != null) Modifier.clickable(onClickLabel = "See how", onClick = onOpen) else Modifier).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val (progress, inside) = goalRing(profile, startKg, currentKg, u)
            ProgressRing(progress, Modifier.size(88.dp), stroke = 10.dp) {
                Text(inside, style = PosterType.number.copy(fontSize = 24.sp, lineHeight = 24.sp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = PosterType.number)
                val pace = now?.takeIf { !it.empty }?.let { actualPace(profile, currentKg, it.result.goalDay, today, u) }
                if (pace != null && line.startsWith("at ")) Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append("That’s about ")
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = c.ink, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)); append(pace); pop()
                        append("\n$line")
                    },
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
                else if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = c.muted)
                // The same warning as the pop-up, short, where it can't be missed.
                if (now != null && !now.empty && Nutrition.bmi(now.result.in12Weeks, profile.heightCm) < 18.5f)
                    Text("This would take you below a healthy weight", style = MaterialTheme.typography.bodySmall, color = c.over)
                if (now != null) Text("See how ›", style = MaterialTheme.typography.labelLarge, color = c.accent)
            }
        }
    }
}

/** How the daily target is set. */
@Composable
private fun TargetBody(profile: Profile, targets: Targets, burnFactor: Float, onUndoBurn: () -> Unit, u: Units.Prefs, level: String) {
    val c = Plate.colors
    SheetLine("Resting energy", "%,d kcal".format(targets.bmr))
    // Applied by the person from "your log vs your scale"; undo goes back to the formula.
    SheetLine("× ${level.lowercase()}", "%,d kcal".format((targets.tdee / burnFactor).roundToInt()))
    if (burnFactor != 1f) {
        SheetLine("Your log vs your scale (${com.mrboora.plate.data.BurnFactor.percentText(burnFactor)})", "%,d kcal".format(targets.tdee))
        TextButton(onUndoBurn, contentPadding = PaddingValues(0.dp)) { Text("Undo, use Plate's formula") }
    }
    val adj = targets.kcal - targets.tdee
    SheetLine(
        if (Nutrition.atLowest(profile, targets)) "%,d is the lowest Plate will set.".format(Nutrition.lowest(profile)) else if (profile.goal == Goal.MAINTAIN) "No adjustment" else "${profile.goal.label} ${num2(u.weightRaw(profile.paceKgPerWeek))} ${u.weight.label} a week",
        (if (adj > 0) "+" else if (adj < 0) "−" else "") + "%,d kcal".format(abs(adj)),
    )
    SheetLine("Your target", "%,d kcal".format(targets.kcal), c.accent)
    Text(
        "Protein ${targets.proteinG} g · Carbs ${targets.carbsG} g · Fat ${targets.fatG} g",
        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp),
    )
    Text(
        "Resting energy uses Mifflin-St Jeor. These are estimates, not medical advice. Ask a doctor or dietitian before big changes.",
        style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 8.dp),
    )
}

/** The pace that was chosen; the goal card says what the log points to. */
internal fun goalLine(p: Profile, u: Units.Prefs): String = when (p.goal) {
    Goal.MAINTAIN -> "Your goal: stay at ${u.weight(p.goalWeightKg)}"
    else -> "Your goal: ${p.goal.label.lowercase()} ${num2(u.weightRaw(p.paceKgPerWeek))} ${u.weight.label} a week"
}

/** "0.3 kg a week": how fast the goal card's date means, or null when there's no date to go by. */
internal fun actualPace(profile: Profile, currentKg: Float, goalDay: Long?, today: Long, u: Units.Prefs): String? {
    if (profile.goal == Goal.MAINTAIN || goalDay == null || goalDay - today < 7) return null
    val v = u.weightRaw(abs(currentKg - profile.goalWeightKg) * 7f / (goalDay - today))
    return if (v < 0.05f) null else "%.1f".format(v) + " ${u.weight.label} a week"
}

/** Up to two decimals: 0.5 kg, 1.1 lb, 0.25 kg. */
internal fun num2(v: Float): String = ((v * 100f).roundToInt() / 100f).clean()

/** The units on the first-run and edit forms, in a card of their own. */
@Composable
fun UnitsCard(u: Units.Prefs, onUnits: (Units.Prefs) -> Unit, modifier: Modifier = Modifier) {
    PlateCard(modifier) {
        Eyebrow("Units")
        UnitsChoices(u, onUnits)
    }
}

/** kg or lb, cm or ft in, ml or fl oz: each on its own, saved at once. */
@Composable
private fun UnitsChoices(u: Units.Prefs, onUnits: (Units.Prefs) -> Unit) {
    Column {
        Text("Plate keeps kg, cm and ml inside; this only changes what you see and type.", style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
        UnitRow("Body weight", Units.Weight.entries, u.weight, { it.label }) { onUnits(u.copy(weight = it)) }
        UnitRow("Height", Units.Height.entries, u.height, { it.label }) { onUnits(u.copy(height = it)) }
        UnitRow("Drinks", Units.Volume.entries, u.volume, { it.label }) { onUnits(u.copy(volume = it)) }
    }
}

/** Test builds only: see Plate as a premium user or a free one. */
@Composable
fun PremiumCard(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val on by com.mrboora.plate.data.Premium.on
    PlateCard(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Eyebrow("Premium (test builds)")
                Text(
                    if (on) "On: you see the premium features." else "Off: you see Plate as a free user.",
                    style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted,
                )
            }
            androidx.compose.material3.Switch(on, { com.mrboora.plate.data.Premium.set(context, it) })
        }
        var info by remember { mutableStateOf(false) }
        TextButton({ info = true }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text("See what's in it") }
        if (info) PremiumInfo { info = false }
        if (on) {
            ExtraSwitch("Dish pictures", "Small pictures beside dishes that have one", com.mrboora.plate.data.TodayExtras.pictures.value) { com.mrboora.plate.data.TodayExtras.setPictures(context, it) }
            ExtraSwitch("Usual foods", "Offers what you often have about now", com.mrboora.plate.data.TodayExtras.usual.value) { com.mrboora.plate.data.TodayExtras.setUsual(context, it) }
        }
        val hidden by com.mrboora.plate.data.NutrientsShown.hidden
        if (!on && hidden) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Nutrients card on Today", style = MaterialTheme.typography.bodyLarge)
                    Text("Hidden. Turn on to show it again.", style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
                }
                androidx.compose.material3.Switch(false, { com.mrboora.plate.data.NutrientsShown.set(context, !it) })
            }
        }
    }
}

/** A small extra on Today, on or off. */
@Composable
private fun ExtraSwitch(title: String, says: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).toggleable(on, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(says, style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
        }
        androidx.compose.material3.Switch(on, null)
    }
}

/**
 * The person's country, read from the phone, and one more that can be added (board FoodCountry).
 * One chosen by hand in an earlier version stays until they go back to the phone's.
 */
@Composable
private fun CountryChoice(country: String, phone: String, extra: String, canadaOn: Boolean, onCountry: (String) -> Unit, onExtra: (String) -> Unit) {
    val c = Plate.colors
    val name = com.mrboora.plate.data.Country::name
    var picking by remember { mutableStateOf(false) }
    // A place whose foods are already on isn't offered again.
    val offered = com.mrboora.plate.data.Country.ADDABLE.filter { it != country && !(it == com.mrboora.plate.data.Country.CA && canadaOn) }
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Eyebrow("Your country")
        Text(name(country), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleLarge)
        if (country == phone || phone.isEmpty()) Text(if (country.isNotEmpty()) "From your phone" else "Your phone doesn't say" + if (canadaOn) ", so Canada's foods are on" else "", style = MaterialTheme.typography.bodySmall, color = c.muted)
        else Row(verticalAlignment = Alignment.CenterVertically) {
            Text("You chose this. Your phone says ${name(phone)}.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.muted)
            TextButton({ onCountry(phone) }) { Text("Use phone") }
        }
        androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 12.dp), color = c.line)
        if (extra.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Also")
                Text(name(extra), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleLarge)
            }
            TextButton({ onExtra(""); picking = false }) { Text("Remove") }
        } else if (offered.isEmpty()) Unit
        else if (!picking) TextButton({ picking = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("+ Add one more country") }
        else {
            Text("Add one more country", style = MaterialTheme.typography.titleMedium)
            offered.forEach { code ->
                Text(
                    name(code), style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button) { picking = false; onExtra(code) }.padding(vertical = 14.dp),
                )
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun <T> UnitRow(label: String, options: List<T>, chosen: T, name: (T) -> String, onPick: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.width(maxOf(170, options.size * 80).dp)) {
            options.forEachIndexed { i, o ->
                SegmentedButton(
                    chosen == o, { onPick(o) }, androidx.compose.material3.SegmentedButtonDefaults.itemShape(i, options.size),
                    border = com.mrboora.plate.ui.components.chosenRing(chosen == o)
                        ?: androidx.compose.material3.SegmentedButtonDefaults.borderStroke(MaterialTheme.colorScheme.outline),
                    icon = {},
                ) { Text(name(o), maxLines = 1) }
            }
        }
    }
}

fun goalProgress(goal: Goal, start: Float, now: Float, target: Float): Float {
    if (goal == Goal.MAINTAIN) return if (abs(now - target) <= 1f) 1f else 0.5f
    // Past the goal is reached, whichever side the start was on.
    if (if (goal == Goal.LOSE) now <= target else now >= target) return 1f
    val total = target - start
    if (abs(total) < 0.01f) return 1f
    return ((now - start) / total).coerceIn(0f, 1f)
}

/** Each letter thickens in a wave on arrival, and on tap. Sized to fit the width. */
@Composable
private fun ResponsiveName(name: String) {
    val letters = name.ifBlank { "You" }
    val bold = remember(letters) { mutableStateListOf(*Array(letters.length) { false }) }
    LaunchedEffect(letters) {
        delay(300)
        letters.indices.forEach { i ->
            launch {
                delay(i * 140L)
                bold[i] = true
                delay(600)
                bold[i] = false
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().semantics { contentDescription = letters }) {
        val density = LocalDensity.current
        val widthSp = with(density) { maxWidth.toSp().value }
        val size = (widthSp / (letters.length * 0.62f)).coerceIn(34f, 84f).sp
        Row {
            letters.forEachIndexed { i, ch ->
                val w by animateIntAsState(if (bold[i]) 800 else 500, tween(350), label = "w$i")
                val lift by animateDpAsState(if (bold[i]) (-5).dp else 0.dp, tween(350), label = "y$i")
                Text(
                    ch.toString(),
                    style = TextStyle(fontFamily = Display, fontSize = size, lineHeight = size, letterSpacing = (-1.5).sp, fontWeight = FontWeight(w)),
                    color = Plate.colors.ink,
                    modifier = Modifier.offset(y = lift).clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null,
                    ) { bold[i] = !bold[i] },
                )
            }
        }
    }
}

/** A hand-drawn underline that draws itself once. */
@Composable
private fun PenStroke(modifier: Modifier) {
    val c = Plate.colors
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(600); p.animateTo(1f, tween(2200, easing = FastOutSlowInEasing)) }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0.01f * w, 0.6f * h)
            cubicTo(0.15f * w, 0.2f * h, 0.3f * w, 0.93f * h, 0.45f * w, 0.47f * h)
            cubicTo(0.6f * w, 0.1f * h, 0.75f * w, 0.4f * h, 0.99f * w, 0.67f * h)
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val seg = Path()
        measure.getSegment(0f, measure.length * p.value, seg, true)
        drawPath(seg, c.accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** The download page for Plate. */
const val SITE_URL = "https://mrboora04.github.io/Plate/"

/** Opens Android's share sheet with a short message and the download page. */
private fun shareApp(context: android.content.Context) {
    val text = "I’m tracking food with Plate, a free calorie tracker made for Canada (Tim Hortons, A&W and more built in). Get it here: $SITE_URL"
    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_TEXT, text)
    context.startActivity(android.content.Intent.createChooser(send, "Share Plate"))
}

/**
 * The foods you asked for. Tapping one opens a small pop-up with its numbers and one thing to do
 * (Log it, or Check now); confirming updates the row in place. Back or tapping outside changes nothing.
 */
@Composable
private fun RequestsList(
    requests: List<com.mrboora.plate.data.FoodRequest>,
    requestFood: suspend (com.mrboora.plate.data.FoodRequest) -> com.mrboora.plate.data.FoodItem?,
    onLog: (com.mrboora.plate.data.FoodRequest, com.mrboora.plate.data.FoodItem) -> Unit,
    onCheck: suspend () -> Unit,
    onDelete: (Long) -> Unit,
    onResend: (com.mrboora.plate.data.FoodRequest) -> Unit,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Check now keeps the pop-up open and says what it found (Tester, Dec 6: it closed without a word).
    var checking by remember { mutableStateOf(false) }
    var checkedNow by remember { mutableStateOf(false) }
    val c = Plate.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    var open by remember { mutableStateOf<com.mrboora.plate.data.FoodRequest?>(null) }
    var all by remember { mutableStateOf(false) }
    // What needs attention first: waiting, then added (ready to log), then sent by email, then logged.
    val sorted = remember(requests) {
        requests.sortedWith(compareBy<com.mrboora.plate.data.FoodRequest> {
            when { it.logged -> 3; it.done -> 1; it.trackable -> 0; else -> 2 }
        }.thenByDescending { it.createdAt })
    }
    Column {
        (if (all) sorted else sorted.take(5)).forEach { r ->
            Row(
                Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).clickable { open = r }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(r.label.ifBlank { "Request" }, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                val (word, color) = when {
                    r.logged -> "Logged ✓" to c.good
                    r.done -> "Added ✓" to c.accent
                    r.trackable -> "Waiting" to c.muted
                    else -> "Sent" to c.muted
                }
                Text(word, style = MaterialTheme.typography.labelLarge, color = color)
            }
            if (r.done && !r.logged) Text("Search for it now.", style = MaterialTheme.typography.bodySmall, color = c.muted)
            if (!r.done && !r.logged) Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                TextButton({ onResend(r) }, contentPadding = PaddingValues(0.dp)) { Text("Send again") }
                TextButton({ onDelete(r.id) }, contentPadding = PaddingValues(0.dp)) { Text("Delete") }
            }
        }
        if (sorted.size > 5) TextButton({ all = !all }, contentPadding = PaddingValues(0.dp)) { Text(if (all) "Show fewer" else "Show all ${sorted.size}") }
    }
    open?.let { opened ->
        // The latest copy, so a Check now that finds it shows it as added straight away.
        val r = requests.firstOrNull { it.id == opened.id } ?: opened
        val close = { open = null; checkedNow = false; checking = false }
        // The one surface that opens: the food's numbers and its single action.
        val food = androidx.compose.runtime.produceState<com.mrboora.plate.data.FoodItem?>(null, r) { value = requestFood(r) }.value
        val checked = com.mrboora.plate.data.MenuUpdates.lastChecked(context)
        AlertDialog(
            onDismissRequest = close,
            title = { Text(food?.name ?: r.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when {
                        food != null -> {
                            if (food.brand.isNotBlank() && !com.mrboora.plate.data.Sources.platesOwn(food)) Text(food.brand, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                            val (usualLabel, g) = com.mrboora.plate.data.Portions.usual(food)
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("${if (food.isEstimate) "≈" else ""}${"%,d".format(food.kcalFor(com.mrboora.plate.data.Portions.weight(food, g)).roundToInt())}", style = PosterType.number)
                                Text(" KCAL", style = PosterType.index, color = c.muted, modifier = Modifier.padding(bottom = 3.dp))
                            }
                            Text(
                                "P ${food.proteinFor(g).roundToInt()} g · C ${food.carbsFor(g).roundToInt()} g · F ${food.fatFor(g).roundToInt()} g · " +
                                    usualLabel +
                                    if (food.isEstimate) " · estimate" else "",
                                style = MaterialTheme.typography.bodySmall, color = c.muted,
                            )
                            if (r.logged) Text("Logged. You can log it again any time.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                        r.done -> Text("You can make it yourself: in Add food, type “${r.label}”.", style = MaterialTheme.typography.bodyMedium)
                        r.trackable && checkedNow -> Text("Checked just now, still waiting. Plate keeps checking every hour and tells you when it's in.", style = MaterialTheme.typography.bodyMedium)
                        r.trackable -> Text(
                            "Not in Plate yet. Plate checks every hour" +
                                (if (checked > 0) ", last at " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(checked)) else "") +
                                ", and tells you when it's in.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        else -> Text("Sent by email. It'll show up in search once it's added.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                when {
                    food != null -> TextButton({ onLog(r, food); close() }) { Text("Log it") }
                    !r.done && r.trackable -> TextButton(
                        {
                            checking = true
                            scope.launch { onCheck(); checking = false; checkedNow = true }
                        },
                        enabled = !checking,
                    ) { Text(if (checking) "Checking…" else "Check now") }
                    else -> TextButton(close) { Text("OK") }
                }
            },
            // Removes it from this list only; an email already sent stays sent.
            dismissButton = { TextButton({ onDelete(r.id); close() }) { Text("Delete", color = c.muted) } },
        )
    }
}

