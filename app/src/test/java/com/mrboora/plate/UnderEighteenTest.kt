package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.Explain
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.History
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Micro
import com.mrboora.plate.data.NutrientGoals
import com.mrboora.plate.data.NutrientsDay
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.data.WeightEntry
import com.mrboora.plate.ui.screens.ForecastInput
import com.mrboora.plate.ui.screens.ProfileForm
import com.mrboora.plate.ui.screens.ProfileScreen
import com.mrboora.plate.ui.screens.ProgressNutrients
import com.mrboora.plate.ui.screens.ProgressScreen
import com.mrboora.plate.ui.screens.TodayScreen
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Under 18 there's no calorie target, and no screen shows one or anything worked out from it (boards TodayTeen, TeenRest). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1100dp-xxhdpi")
class UnderEighteenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.now().toEpochDay()
    // Saved before this rule, with a goal: it's ignored.
    private val teen = Profile(
        name = "Asha", sex = Sex.FEMALE, age = 16, heightCm = 163f, weightKg = 54.2f, goalWeightKg = 50f,
        activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 0.5f, waterGoalMl = 2000,
    )
    private fun food(name: String, kcal: Float, p: Float, c: Float, f: Float, day: Long = today, micros: String = "") =
        FoodEntry(day = day, meal = Meal.LUNCH, name = name, brand = "", grams = 200f, kcal = kcal, protein = p, carbs = c, fat = f, micros = micros)
    private val meals = listOf(
        food("Poha", 260f, 5f, 46f, 6f, micros = "iron=5;fibre=3;sodium=900"),
        food("Dal (lentil curry)", 235f, 13f, 34f, 5f, micros = "fibre=14;folate=190;iron=2"),
        food("Roti / chapati", 242f, 4f, 33f, 10f, micros = "fibre=5;calcium=20"),
    )
    private val weights = listOf(WeightEntry(today - 21, 53.8f), WeightEntry(today - 9, 54.4f), WeightEntry(today, 54.2f))

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent { PlateTheme(dark = dark) { Box(Modifier.fillMaxSize().background(Plate.colors.ground)) { content() } } }
        rule.waitForIdle()
    }
    private fun shot(name: String) {
        rule.waitForIdle(); Thread.sleep(300); rule.mainClock.advanceTimeBy(1800); rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { capture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun noTarget() = listOf("kcal left", "kcal over", "on target", "over by", "under by", "goal", "since you started", "in 4 weeks", "Daily target", "Biggest", "/ 1,", "/ 2,3")
        .forEach { assertFalse(it, has(it)) }

    private fun today(foods: List<FoodEntry>, dark: Boolean = false, day: Long = today) = show(dark) {
        TodayScreen(teen, Nutrition.targets(teen), day, foods, 750, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, {}, {}, {})
    }

    @Test fun todayCountsFoodsAndSaysWhatsGoodInIt() {
        today(meals); noTarget()
        assertTrue(has("foods today")); assertTrue(has("Good in it")); assertTrue(has("Folate")); assertTrue(has("22 g"))
        shot("teen_today")
    }
    @Test fun nothingYet() { today(emptyList()); noTarget(); assertTrue(has("Add your first food to see.")); shot("teen_today_empty") }
    /** A big day looks like any other: never red, nothing over. */
    @Test fun aBigDay() { today(meals + food("Pizza", 2600f, 90f, 300f, 110f), dark = true); noTarget(); shot("teen_today_big_dark") }
    @Test fun todayInHugeText() { RuntimeEnvironment.setFontScale(1.8f); today(meals); noTarget(); shot("teen_today_huge") }
    @Test fun anotherDay() { today(meals.take(1).map { it.copy(day = today - 3) }, day = today - 3); assertFalse(has("food today")); assertTrue(has("food")) }

    private val entries = meals + (1L..40L).filter { it % 4 != 0L }.flatMap { d -> listOf("Poha", "Dal", "Roti", "Paneer", "Curd").take(1 + (d % 5).toInt()).map { food(it, if (d == 1L) 900f else 300f, 12f, 40f, 9f, today - d) } }
    private fun progress(all: List<FoodEntry>, slides: Boolean, dark: Boolean = false) = show(dark) {
        val t = Nutrition.targets(teen)
        val history = History.summarise(all, emptyList(), weights.filter { w -> all.any { it.day == w.day } }, t.kcal)
        ProgressScreen(
            teen, t, weights, history, PaddingValues(top = 24.dp), {}, {}, logScaleSays = "1 of 8 weeks",
            slides = if (!slides) null else ProgressNutrients(NutrientGoals.LABEL, ForecastInput(emptyList(), 0, emptyList(), weights, today, { _, _, _ -> }, {}, history = history)) { a, b -> NutrientsDay.days(all.filter { it.day in a..b }) },
        )
    }
    @Test fun progressShowsDaysLogged() {
        progress(entries, slides = false); noTarget()
        assertTrue(has("LOGGED")); assertTrue(has("Tap a day to see its food")); assertTrue(has("3 foods")); assertFalse(has("Your log vs your scale"))
        shot("teen_progress")
    }
    @Test fun progressWithNutrients() { progress(entries, slides = true, dark = true); noTarget(); assertFalse(has("Not at this rate")); assertTrue(has("What you ate, day by day")); shot("teen_progress_slides_dark") }
    /** The strip above the month is as tall as on the Nutrients side, so the month doesn't jump (board TeenGaps). */
    @Test fun theMonthsFoodWasGoodIn() {
        progress(entries.map { it.copy(micros = "fibre=9;iron=3;folate=60;sodium=700") }, slides = true); noTarget()
        assertTrue(has("Good in your food this month")); assertTrue(has("Fibre, Iron, Folate")); shot("teen_progress_slides")
        val month = java.time.YearMonth.now().format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy"))
        fun tops() = rule.onAllNodesWithText(month).fetchSemanticsNodes().map { it.positionInRoot.y }.distinct()
        assertEquals(1, tops().size)
        rule.onNodeWithText("Nutrients").performClick(); rule.waitForIdle(); shot("teen_progress_slides_nutrients")
    }
    @Test fun progressBeforeAnyFood() { progress(emptyList(), slides = false); noTarget(); assertTrue(has("YOUR FOOD DIARY")); assertTrue(has("Your days will show up here as you log food.")); shot("teen_progress_empty") }

    @Test fun profileHasNoGoal() {
        show {
            ProfileScreen(teen, Nutrition.targets(teen), 54.2f, 53.8f, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {},
                forecast = ForecastInput(emptyList(), 0, emptyList(), weights, today, { _, _, _ -> }, {}))
        }
        assertTrue(has("years")); assertTrue(has("Edit profile"))
        listOf("Your goal", "Daily target", "See how", "kcal", "BMI", "and goals").forEach { assertFalse(it, has(it)) }
        shot("teen_profile")
    }

    @Test fun editingShowsNoTargetEither() {
        var saved: Profile? = null
        show { Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) { ProfileForm(teen, "Save changes") { saved = it } } }
        assertFalse(has("Goal weight")); assertFalse(has("Pace per week")); assertFalse(has("Your daily target")); assertTrue(has("No calorie target."))
        rule.onNodeWithText("Lose").assertIsNotEnabled()
        rule.onNodeWithText("Save changes").performScrollTo(); shot("teen_edit")
        assertEquals(null, saved)
    }

    /** No target appears by itself at 18: the goal is asked, like in setup (board TeenGaps). */
    @Test fun turningEighteenAsksForAGoal() {
        var saved: Profile? = null
        show { Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) { ProfileForm(teen, "Save changes") { saved = it } } }
        rule.onNodeWithText("Age").performScrollTo().performTextReplacement("1"); rule.waitForIdle()
        assertFalse(has("Pick a goal")); assertFalse(has("Goal weight"))
        rule.onNodeWithText("Age").performTextReplacement("18"); rule.waitForIdle()
        assertTrue(has("You\u2019re 18, so Plate can plan with you now. Pick a goal."))
        listOf("Lose", "Maintain", "Gain").forEach { rule.onNodeWithText(it).assertIsNotSelected() }
        assertFalse(has("Your daily target")); assertFalse(has("No calorie target."))
        rule.onNodeWithText("Save changes").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(null, saved); assertTrue(has("Pick one"))
        rule.onNodeWithText("Maintain").performScrollTo(); shot("teen_eighteen")
        rule.onNodeWithText("Lose").performClick(); rule.waitForIdle()
        assertTrue(has("Pace per week"))
        rule.onNodeWithText("Goal weight (kg)").performScrollTo().performTextReplacement("52"); rule.waitForIdle()
        assertTrue(has("Your daily target")); shot("teen_eighteen_lose")
        rule.onNodeWithText("Maintain").performScrollTo().performClick(); rule.waitForIdle(); assertFalse(has("Goal weight"))
        rule.onNodeWithText("Save changes").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(teen.copy(age = 18, goal = Goal.MAINTAIN, goalWeightKg = 54.2f, paceKgPerWeek = 0f), saved)
    }

    @Test fun aMultivitaminIsNotFood() {
        val day = NutrientsDay.days(meals) { mapOf("vitC" to 500f) }.values
        assertFalse(Micro.VIT_C in NutrientsDay.goodInMonth(day, NutrientGoals.LABEL))
        assertEquals(Micro.FIBRE, NutrientsDay.goodInMonth(day, NutrientGoals.LABEL).first())
        assertEquals(emptyList<Micro>(), NutrientsDay.goodInMonth(emptyList(), NutrientGoals.LABEL))
    }

    @Test fun goodInAddsUpTheDay() {
        assertEquals(listOf(Micro.FIBRE, Micro.FOLATE, Micro.IRON), Explain.goodIn(meals, NutrientGoals.LABEL))
        // Salt is never "good in it", and a food with no info adds nothing.
        assertEquals(emptyList<Micro>(), Explain.goodIn(listOf(food("Chips", 200f, 1f, 1f, 1f, micros = "sodium=2000"), food("Tea", 5f, 0f, 0f, 0f)), NutrientGoals.LABEL))
        // About 6% of a day's iron isn't "good in it"; a third of the fibre is.
        assertEquals(listOf(Micro.FIBRE), Explain.goodIn(listOf(food("Oats", 200f, 5f, 30f, 3f, micros = "fibre=9;iron=1")), NutrientGoals.LABEL))
        assertTrue(Nutrition.noTarget(teen)); assertFalse(Nutrition.noTarget(teen.copy(age = 18)))
    }
}
