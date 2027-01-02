package com.mrboora.plate.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.AnnapurnaFoods
import com.mrboora.plate.data.DayAnswers.Answer
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Forecast
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Packs
import com.mrboora.plate.data.Portions
import com.mrboora.plate.data.RestFoods
import com.mrboora.plate.data.UsualMeal
import com.mrboora.plate.data.Yours
import com.mrboora.plate.ui.components.RaisedChip
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** What "Add the rest" needs: a day's meals, its usual meal, a typed line read, and adding it. */
class RestActions(
    val meals: suspend (Long) -> Set<Meal>,
    val usual: suspend (Long, Meal) -> UsualMeal.Estimate?,
    val read: suspend (String, Meal) -> List<RestFoods.Line>,
    val add: (Long, Meal, List<RestFoods.Pick>, UsualMeal.Estimate?) -> Unit,
)

/** "1 bowl · 200 g": with the weight, so an estimate can be checked. */
private fun said(f: FoodItem, a: Float): String = Yours.say(f, a).let {
    if (f.perItem || Regex("""\d (g|ml)\b""").containsMatchIn(it)) it else "$it · ${a.roundToInt()} ${if (Portions.isDrink(f)) "ml" else "g"}"
}

private fun kcalText(v: Float) = "%,d".format(v.roundToInt())

/**
 * "Was that all you ate?" (board ForecastWait, Boora's OK Jan 2): asked only here, in a pop-up the person opened,
 * about the newest day with very little logged. An answered day isn't asked about again; "Change" reopens it.
 */
@Composable
internal fun LowDays(d: ForecastInput, minKcal: Float, onFill: (Long) -> Unit) {
    val c = Plate.colors
    val (ask, told) = remember(d.history, d.today, minKcal) { Forecast.toAsk(d.history, d.today, minKcal) }
    if (ask.isEmpty() && told.isEmpty()) return
    Column(Modifier.padding(top = 14.dp)) {
        ask.firstOrNull()?.let { day ->
            HorizontalDivider(color = c.line)
            Text("${shortDay(day.day)} shows ${kcalText(day.kcal)} kcal. Was that all you ate?", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
            TwoButtons({ d.onAnswer(day.day, Answer.ALL) }, if (d.rest == null) null else ({ onFill(day.day) }))
            TextButton({ d.onAnswer(day.day, Answer.SKIPPED) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Skip this day") }
        }
        told.forEach { day ->
            HorizontalDivider(color = c.line)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    shortDay(day.day) + when (day.answer) {
                        Answer.SKIPPED -> " is skipped."
                        Answer.ADDED -> " is counted, now ≈${kcalText(day.kcal)} kcal."
                        else -> " is counted."
                    },
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.muted,
                )
                TextButton({ d.onAnswer(day.day, Answer.AGAIN) }) { Text("Change") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TwoButtons(onAll: () -> Unit, onRest: (() -> Unit)?) {
    // Side by side, and under each other when large text needs the room.
    FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f) 1 else 2) {
        RaisedChip(false, onAll, { Text("Yes, that’s all") }, Modifier.weight(1f), side = 8.dp, role = androidx.compose.ui.semantics.Role.Button)
        if (onRest != null) RaisedChip(false, onRest, { Text("No, add the rest") }, Modifier.weight(1f), side = 8.dp, role = androidx.compose.ui.semantics.Role.Button)
    }
}

/**
 * "What else did you eat?" for a past day: its usual dinner, or one typed line. Each food found gets a row with − and +;
 * one that could be several asks which and isn't counted until it's picked; one Plate doesn't know stays, uncounted.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddRestSheet(day: Long, soFar: Float, act: RestActions, onClose: () -> Unit) {
    val c = Plate.colors
    val context = LocalContext.current
    var picked by rememberSaveable(day) { mutableStateOf<Meal?>(null) }
    // Opens on the meal that's missing, dinner first.
    val meals by produceState<Set<Meal>?>(null, day) { value = act.meals(day) }
    val meal = picked ?: listOf(Meal.DINNER, Meal.LUNCH, Meal.BREAKFAST).firstOrNull { it !in meals.orEmpty() } ?: Meal.DINNER
    val usual by produceState<UsualMeal.Estimate?>(null, day, meal) { value = null; value = act.usual(day, meal) }
    var useUsual by rememberSaveable(day, meal) { mutableStateOf(false) }
    var text by rememberSaveable(day) { mutableStateOf("") }
    var lines by remember(day) { mutableStateOf(emptyList<RestFoods.Line>()) }
    /** What was changed by hand: the food picked for a typed word ("" asks again), and amounts. */
    var which by rememberSaveable(day) { mutableStateOf(HashMap<String, String>()) }
    var amounts by rememberSaveable(day) { mutableStateOf(HashMap<String, Float>()) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(text, meal) {
        if (text.isBlank()) { lines = emptyList(); return@LaunchedEffect }
        delay(300)
        lines = act.read(text.trim(), meal)
    }
    fun chosen(l: RestFoods.Line): RestFoods.Pick? = when (val w = which[l.typed]) {
        null -> l.sure?.let { l.picks.getOrNull(it) }
        else -> l.picks.firstOrNull { it.food.key == w }
    }
    fun key(l: RestFoods.Line, p: RestFoods.Pick) = l.typed + "|" + p.food.key
    fun amount(l: RestFoods.Line, p: RestFoods.Pick) = amounts[key(l, p)] ?: p.amount
    fun kcal(f: FoodItem, a: Float) = f.kcalFor(Portions.weight(f, a))
    val adding = lines.mapNotNull { l -> chosen(l)?.let { p -> Triple(l, p, amount(l, p)) } }.filter { it.third > 0f }
    val filled = usual?.takeIf { useUsual }
    val sum = adding.sumOf { kcal(it.second.food, it.third).toDouble() }.toFloat() + (filled?.kcal ?: 0f)

    ModalBottomSheet(
        onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).imePadding().navigationBarsPadding().padding(bottom = 20.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("What else did you eat?", style = PosterType.section)
                    Text("${shortDay(day)} · ${kcalText(soFar)} kcal so far", Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
                MealButton(MealPick(meal, "") { picked = it })
            }
            usual?.let { RaisedChip(useUsual, { useUsual = !useUsual }, { Text((if (useUsual) "✓ " else "") + "Usual ${meal.low} ≈ ${kcalText(it.kcal)}") }, Modifier.padding(top = 14.dp)) }
            OutlinedTextField(
                text, { text = it }, Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), shape = RoundedCornerShape(16.dp),
                placeholder = {
                    val eg = if (Packs.state.value.foods.let(AnnapurnaFoods::ready)) "2 roti, dal, chai" else "2 eggs, toast, coffee"
                    Text((if (usual == null) "Type it: " else "Or type it: ") + eg, color = c.muted)
                },
            )
            lines.forEach { l ->
                val p = chosen(l)
                if (p != null && amount(l, p) <= 0f) return@forEach
                HorizontalDivider(color = c.line)
                if (p != null) {
                    val a = amount(l, p)
                    val step = RestFoods.step(p.food)
                    fun set(v: Float) { amounts = HashMap(amounts).apply { put(key(l, p), v.coerceAtLeast(0f)) } }
                    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(p.food.name, style = MaterialTheme.typography.titleMedium)
                            Text(said(p.food, a), style = MaterialTheme.typography.bodySmall, color = c.muted)
                            if (l.change || l.typed in which) TextButton(
                                { which = HashMap(which).apply { put(l.typed, "") } }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                            ) { Text("Change ${l.typed.lowercase()}") }
                        }
                        Text("≈${kcalText(kcal(p.food, a))}", style = PosterType.number.copy(fontSize = 20.sp, lineHeight = 20.sp))
                        Stepper("−", "Less ${p.food.name}", true, raised = true) { set(if (a - step < step * 0.1f) 0f else a - step) }
                        Stepper("+", "More ${p.food.name}", true, raised = true) { set(a + step) }
                    }
                } else if (l.picks.isEmpty()) Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(l.typed.replaceFirstChar(Char::uppercase), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text("Not counted", style = MaterialTheme.typography.bodySmall, color = c.muted)
                } else Column(Modifier.padding(top = 10.dp, bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Which ${l.typed.lowercase()}?", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("Not counted yet", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    FlowRow(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        l.picks.forEach { o -> RaisedChip(false, { which = HashMap(which).apply { put(l.typed, o.food.key) } }, { Text(o.food.name) }, role = androidx.compose.ui.semantics.Role.Button) }
                    }
                }
            }
            if (adding.isNotEmpty()) Text("These are estimates. Check the amounts.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = c.muted)
            Button(
                {
                    if (!done) {
                        done = true
                        // A food picked from several is offered first next time.
                        adding.filter { (l) -> l.change || l.sure == null }.forEach { (l, p) -> AnnapurnaFoods.learn(context, l.typed, p.food) }
                        act.add(day, meal, adding.map { (_, p, a) -> RestFoods.Pick(p.food, a) }, filled)
                        onClose()
                    }
                },
                Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 54.dp), enabled = adding.isNotEmpty() || filled != null,
            ) { Text(if (adding.isEmpty() && filled == null) "Add" else "Add ${kcalText(sum)} kcal", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        }
    }
}
