package com.mrboora.plate

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.BodyCheck
import com.mrboora.plate.data.DayAnswers
import com.mrboora.plate.data.DayAnswers.Answer
import com.mrboora.plate.data.DayTone
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Forecast
import com.mrboora.plate.data.Forecast.State
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.History
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MissedDays
import com.mrboora.plate.data.NutrientGoals
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Packs
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.RestFoods
import com.mrboora.plate.data.Sex
import com.mrboora.plate.data.Units
import com.mrboora.plate.data.UsualAmount
import com.mrboora.plate.data.UsualMeal
import com.mrboora.plate.data.WeightEntry
import com.mrboora.plate.ui.screens.ForecastInput
import com.mrboora.plate.ui.screens.ProfileScreen
import com.mrboora.plate.ui.screens.ProgressNutrients
import com.mrboora.plate.ui.screens.ProgressScreen
import com.mrboora.plate.ui.screens.RestActions
import com.mrboora.plate.ui.screens.aheadWords
import com.mrboora.plate.ui.screens.shortDay
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Board ForecastWait (Boora's OK Jan 2): no date before three full days, and "Was that all you ate?". */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1100dp-xxhdpi")
class ForecastWaitTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now().toEpochDay()
    private val p = Profile(
        name = "Asha Rao", sex = Sex.MALE, age = 30, heightCm = 178f, weightKg = 84f, goalWeightKg = 75f,
        activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 0.5f, waterGoalMl = 2500,
    )
    private val min = Forecast.halfLoggedBelow(p, 84f)
    private val realFetch = Packs.fetch

    private fun e(back: Long, kcal: Float, meal: Meal = Meal.LUNCH, name: String = "Rajma chawal") =
        FoodEntry(day = today - back, meal = meal, name = name, brand = "", grams = 350f, kcal = kcal, protein = 20f, carbs = 60f, fat = 12f)
    private fun days(entries: List<FoodEntry>, said: Map<Long, Answer> = emptyMap()) =
        History.summarise(entries, emptyList(), emptyList(), 2000).map { it.copy(answer = said[it.day]) }
    private fun state(entries: List<FoodEntry>, said: Map<Long, Answer> = emptyMap(), who: Profile = p): State {
        val b = Forecast.basis(days(entries, said), today, min)
        return Forecast.state(who, b, Forecast.week(who, 84f, b.intake, today) { who.activity.factor })
    }

    @After fun clean() {
        app.getSharedPreferences(DayAnswers.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        Packs.fetch = realFetch; Packs.remove(app, "IN"); Packs.seen()
    }

    // ---- When there's a date ----

    @Test fun threeFullDaysFirst() {
        assertEquals(State.WAIT, state(emptyList()))
        // Today and a half-logged day aren't full days; nor is one from three weeks ago.
        val two = listOf(e(0, 2000f), e(1, 2000f), e(2, 2000f), e(3, 500f), e(21, 2000f))
        assertEquals(State.WAIT, state(two))
        assertEquals(State.READY, state(two + e(4, 2000f)))
        assertEquals(State.READY, state(two, mapOf(today - 3 to Answer.ALL)))
        assertEquals(State.WAIT, state(two, mapOf(today - 3 to Answer.SKIPPED)))
        // A whole day filled in isn't one of the three.
        val filled = MissedDays.entry(today - 5, MissedDays.Estimate(2000f, 90f, 200f, 60f, false))
        assertEquals(State.WAIT, state(two + filled))
        // A skipped day stays out even once it has enough in it.
        assertEquals(State.WAIT, state(two + e(4, 2000f), mapOf(today - 4 to Answer.SKIPPED)))
    }

    @Test fun noDateWhenTooLittleOrTooFast() {
        fun at(kcal: Float, who: Profile = p) = state((1L..4L).map { e(it, kcal) }, who = who)
        assertEquals(State.TOO_LITTLE, at(1499f)); assertEquals(State.TOO_LITTLE, at(1050f))
        assertEquals(State.READY, at(1500f))
        // Enough food, but so far under what a big body burns that it's over 1 kg a week.
        val big = p.copy(weightKg = 130f, heightCm = 190f, age = 22)
        val b = Forecast.basis(days((1L..4L).map { e(it, 1700f) }), today, 0f)
        assertEquals(State.TOO_FAST, Forecast.state(big, b, Forecast.week(big, 130f, 1700f, today) { 1.375f }))
        assertEquals(State.READY, at(1300f, p.copy(sex = Sex.FEMALE)))
        assertEquals(State.TOO_LITTLE, at(1199f, p.copy(sex = Sex.FEMALE)))
    }

    /** "Difference a day", "That is, a week" and the curve tell one story when weekend days burn more. */
    @Test fun theLinesAgreeWhateverDayItIs() {
        for (start in today until today + 7) {
            val r = Forecast.week(p, 84f, 1900f, start) { d -> if (d % 7 >= 5) 1.6f else 1.2f }
            assertEquals(r.balance * 7f / 7700f, r.kgPerWeek, 0.03f)
        }
    }

    @Test fun weightsStopAtTheGoal() {
        val close = p.copy(goalWeightKg = 82f)
        val r = Forecast.week(close, 84f, 1900f, today) { 1.375f }
        assertTrue(r.in12Weeks < 82f)
        assertTrue(aheadWords(close, 84f, r, Units.Prefs()).endsWith("82 kg in 12 weeks") || aheadWords(close, 84f, r, Units.Prefs()) == "about 82 kg in 4 weeks")
        assertEquals(85f, Forecast.toGoal(close, 84f, 85f), 0f)
        assertEquals(90f, Forecast.toGoal(p.copy(goal = Goal.GAIN, goalWeightKg = 90f), 84f, 92f), 0f)
    }

    // ---- The question ----

    @Test fun askedAboutTheNewestUntilAnswered() {
        val all = listOf(e(0, 200f), e(1, 2000f), e(2, 500f), e(5, 400f), e(20, 300f))
        assertEquals(listOf(today - 2, today - 5), Forecast.toAsk(days(all), today, min).first.map { it.day })
        val said = mapOf(today - 2 to Answer.ALL)
        val (ask, told) = Forecast.toAsk(days(all, said), today, min)
        assertEquals(listOf(today - 5), ask.map { it.day }); assertEquals(listOf(today - 2), told.map { it.day })
        // "Change" asks again, also once it has enough in it.
        assertEquals(today - 1, Forecast.toAsk(days(all, mapOf(today - 1 to Answer.AGAIN)), today, min).first.first().day)
        // On the calendar: an outline until the person says that was all, then blue.
        fun tone(said: Map<Long, Answer>) = DayTone.of(days(all, said).first { it.day == today - 2 }, today, min)
        assertEquals(DayTone.LITTLE, tone(emptyMap())); assertEquals(DayTone.UNDER, tone(said)); assertEquals(DayTone.LITTLE, tone(mapOf(today - 2 to Answer.SKIPPED)))
    }

    @Test fun answersAreKept() {
        DayAnswers.save(app, today - 70, Answer.ALL, today - 70)
        DayAnswers.save(app, today - 2, Answer.SKIPPED, today)
        DayAnswers.save(app, today - 2, Answer.ADDED, today)
        assertEquals(mapOf(today - 2 to Answer.ADDED), DayAnswers.load(app))
    }

    // ---- Usual dinner ----

    @Test fun usualDinnerIsTheMiddleOfTheLastFourteen() {
        val dinners = (3L..9L).map { e(it, 600f + it * 10f, Meal.DINNER) }
        assertNull(UsualMeal.of(dinners.drop(1), today - 2, Meal.DINNER, today))
        val u = UsualMeal.of(dinners + e(2, 500f), today - 2, Meal.DINNER, today)!!
        assertEquals(660f, u.kcal, 0.01f)
        // Not when that day has a dinner, and never for snacks.
        assertNull(UsualMeal.of(dinners + e(2, 300f, Meal.DINNER), today - 2, Meal.DINNER, today))
        assertNull(UsualMeal.of(dinners.map { it.copy(meal = Meal.SNACK) }, today - 2, Meal.SNACK, today))
        // In the day with ≈, in the forecast, but not in "your log vs your scale" nor an estimate to learn from.
        val filled = UsualMeal.entry(today - 2, u, 0L)
        val day = days(listOf(e(2, 900f), filled)).single()
        assertTrue(day.partly && !day.estimated && day.logged)
        assertEquals(1, Forecast.basis(listOf(day), today, min).full)
        // On its own it isn't a logged day.
        assertEquals(0, Forecast.basis(days(listOf(filled.copy(kcal = 1500f))), today, min).full)
        assertEquals(1, BodyCheck.check(p, days(listOf(e(2, 900f), filled, e(3, 2000f))), emptyList(), emptyMap(), today).loggedDays)
        assertNull(UsualMeal.of((3L..9L).map { UsualMeal.entry(today - it, u, 0L) }, today - 2, Meal.DINNER, today))
    }

    // ---- Typed line ----

    private fun food(name: String, kcal: Float = 200f) = FoodItem(name, "", kcal100 = kcal, protein100 = 8f, carbs100 = 20f, fat100 = 5f, servingG = 50f, servingLabel = "1 large")
    private fun read(text: String, had: List<FoodEntry> = emptyList(), find: (String) -> List<FoodItem>) =
        runBlocking { RestFoods.read(app, text, Packs.state.value.foods, UsualAmount(had, Meal.DINNER)) { find(it) } }

    @Test fun outsideIndiaTheNormalSearchReadsIt() {
        val foods = listOf(food("Egg, boiled"), food("Egg, fried"), food("Toast"), food("Banana"))
        fun find(q: String) = foods.filter { f -> q.split(' ').any { f.name.lowercase().contains(it.removeSuffix("s")) } }
        val (egg, toast, odd) = read("2 eggs, toast and zorblax", find = ::find)
        // Two kinds of egg: asked, not counted. Toast is clear. An unknown word keeps its row.
        assertNull(egg.sure); assertEquals(2, egg.picks.size); assertEquals(100f, egg.picks[0].amount, 0.01f)
        assertEquals(0, toast.sure); assertTrue(odd.picks.isEmpty())
        // One had before comes first, already picked, with "Change".
        val had = FoodEntry(day = today - 9, meal = Meal.DINNER, name = "Egg, fried", brand = "", grams = 50f, kcal = 100f, protein = 6f, carbs = 0f, fat = 8f)
        read("2 eggs", listOf(had), ::find).single().let { assertEquals("Egg, fried", it.picks[it.sure!!].food.name); assertTrue(it.change) }
    }

    // ---- Screens ----

    private val rest = (6L..14L).map { e(it, 620f, Meal.DINNER, "Dal roti") }
    private fun india() {
        Packs.fetch = { path ->
            File("../packs", path).readBytes().let { if (path == "manifest.json") it.decodeToString().replace(Regex("\"minApp\": \\d+"), "\"minApp\": 1").toByteArray() else it }
        }
        app.getSharedPreferences("plate_packs", Context.MODE_PRIVATE).edit().clear().commit()
        Packs.add(app, "IN"); assertTrue(runBlocking { Packs.sync(app) }); Packs.seen()
    }

    private var added: Triple<Meal, List<RestFoods.Pick>, UsualMeal.Estimate?>? = null
    private fun show(entries: List<FoodEntry>, progress: Boolean = false, dark: Boolean = false, usual: Boolean = false, who: Profile = p) = rule.setContent {
        var said by remember { mutableStateOf(mapOf<Long, Answer>()) }
        var log by remember { mutableStateOf(entries) }
        val act = RestActions(
            { d -> log.filter { it.day == d }.map { it.meal }.toSet() },
            { d, m -> if (usual) UsualMeal.of(log + rest, d, m, today) else null },
            { t, m -> RestFoods.read(app, t, Packs.state.value.foods, UsualAmount(emptyList(), m)) { emptyList() } },
        ) { d, m, f, u ->
            added = Triple(m, f, u)
            log = log + f.map { e(today - d, it.food.kcalFor(it.amount), m, it.food.name) } + listOfNotNull(u?.let { UsualMeal.entry(d, it, 0L) })
            said = said + (d to Answer.ADDED)
        }
        val h = days(log, said)
        val f = ForecastInput(emptyList(), 0, emptyList(), listOf(WeightEntry(today, 84f)), today, history = h, onAnswer = { d, a -> said = said + (d to a) }, rest = act)
        PlateTheme(dark = dark) {
            Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                val pad = PaddingValues(top = 24.dp_, bottom = 16.dp_)
                if (progress) ProgressScreen(who, Nutrition.targets(who), listOf(WeightEntry(today, 84f)), h, pad, {}, {}, slides = ProgressNutrients(NutrientGoals.LABEL, f) { _, _ -> emptyMap() })
                else ProfileScreen(who, Nutrition.targets(who), 84f, 84f, pad, {}, {}, forecast = f)
            }
        }
    }
    private val Int.dp_ get() = androidx.compose.ui.unit.Dp(toFloat())
    private fun settle() { rule.waitForIdle(); Thread.sleep(600); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
    private fun shot(name: String) {
        settle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun tap(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); settle() }
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private val oneDay = listOf(e(1, 1900f), e(2, 812f))

    @Test fun progressWaits() { show(oneDay, progress = true); settle(); assertTrue(has("Log every meal for 2 more days to see your estimated date")); shot("wait_progress") }
    @Test fun progressWaitsLarge() { RuntimeEnvironment.setFontScale(1.5f); show(oneDay, progress = true); shot("wait_progress_large") }
    @Test fun progressReady() { show((1L..4L).map { e(it, 2000f) }, progress = true, dark = true); settle(); assertTrue(has("At this pace: about")); shot("wait_progress_ready_dark") }
    @Test fun progressTooLittle() { show((1L..4L).map { e(it, 1050f) }, progress = true); settle(); assertTrue(has("No date yet. Any meals missing?")); shot("wait_progress_low") }

    @Test fun theQuestion() {
        show(oneDay)
        tap("See how ›")
        assertTrue(has("You have 1 so far. Today is added tomorrow.")); assertTrue(has("${shortDay(today - 2)} shows 812 kcal. Was that all you ate?"))
        shot("wait_popup")
        tap("Yes, that’s all")
        assertTrue(has("You have 2 so far")); assertTrue(has("${shortDay(today - 2)} is counted."))
        shot("wait_popup_counted")
        tap("Change"); tap("Skip this day")
        assertTrue(has("You have 1 so far")); assertTrue(has("is skipped."))
    }
    @Test fun theQuestionDark() { show(oneDay, dark = true); tap("See how ›"); shot("wait_popup_dark") }
    @Test fun theQuestionLarge() { RuntimeEnvironment.setFontScale(1.8f); show(oneDay); tap("See how ›"); shot("wait_popup_large") }
    @Test fun tooLittle() { show((1L..4L).map { e(it, 1050f) }); tap("See how ›"); assertTrue(has("Your log shows about 1,050 kcal a day")); assertTrue(has("talk to a doctor")); shot("wait_popup_low") }
    @Test fun ready() { show((1L..4L).map { e(it, 2000f) } + e(5, 700f)); shot("wait_profile_ready"); tap("See how ›"); assertTrue(has("Was that all you ate?")); shot("wait_popup_ready") }

    private fun addRest(dark: Boolean, name: String, scale: Float = 1f) {
        india()
        if (scale != 1f) RuntimeEnvironment.setFontScale(scale)
        show(oneDay, dark = dark, usual = true)
        tap("See how ›"); tap("No, add the rest")
        assertTrue(has("What else did you eat?")); assertTrue(has("Usual dinner ≈ 620"))
        shot(name)
        rule.onNode(hasSetTextAction()).performTextInput("2 roti dal chai")
        settle(); settle()
        assertTrue(has("Which dal?")); assertTrue(has("Not counted yet"))
        shot("${name}_typed")
    }
    /** Boora's line, Jan 2: both said "Not counted" with nothing to tap. */
    @Test fun anUnknownRotiOffersTheCloseOnes() { closeOnes(false, "rest_close") }
    @Test fun anUnknownRotiOffersTheCloseOnesDark() { closeOnes(true, "rest_close_dark") }
    private fun closeOnes(dark: Boolean, name: String) {
        india(); show(oneDay, dark = dark)
        tap("See how ›"); tap("No, add the rest")
        rule.onNode(hasSetTextAction()).performTextInput("mittar ki roti with daal ki khadai"); settle(); settle()
        assertTrue(has("Mittar ki roti")); assertTrue(has("Not counted yet")); assertTrue(has("Gehu ki roti")); assertTrue(has("Arhar dal"))
        rule.onNodeWithText("Add").assertExists() // nothing counts yet
        shot(name)
        tap("Gehu ki roti"); assertTrue(has("Add 122 kcal")); assertTrue(has("Change mittar ki roti"))
        shot("${name}_picked")
    }

    @Test fun addTheRest() {
        addRest(false, "rest")
        val sure = rule.onAllNodesWithText("Add ", substring = true).fetchSemanticsNodes().size
        assertTrue(sure > 0)
        val dal = Packs.state.value.foods.first { it.food.name.contains("dal", true) && has(it.food.name) }.food.name
        tap(dal)
        assertTrue(has("Change dal"))
        shot("rest_picked")
        rule.onNode(hasText("Add ", substring = true).and(hasText(" kcal", substring = true))).performScrollTo().performClick()
        settle()
        assertEquals(Meal.DINNER, added!!.first); assertEquals(3, added!!.second.size); assertNull(added!!.third)
        assertTrue(has("is counted, now ≈"))
        shot("wait_popup_added")
    }
    @Test fun addTheRestDark() = addRest(true, "rest_dark")
    @Test fun addTheRestLarge() = addRest(false, "rest_large", 1.5f)
    @Test fun usualDinnerAdds() {
        show(oneDay, usual = true)
        tap("See how ›"); tap("No, add the rest"); tap("Usual dinner ≈ 620")
        rule.onNodeWithContentDescription("Meal: Dinner. Change it").assertExists()
        tap("Add 620 kcal")
        assertEquals(620f, added!!.third!!.kcal, 0.01f); assertTrue(added!!.second.isEmpty())
    }
}
