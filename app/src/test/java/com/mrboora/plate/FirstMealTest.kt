package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.FoodsIDontEat
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MealIdeas
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Premium
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.ui.screens.IdeaHooks
import com.mrboora.plate.ui.screens.LocalIdeas
import com.mrboora.plate.ui.screens.MealIdeasCard
import com.mrboora.plate.ui.screens.OnboardingScreen
import com.mrboora.plate.ui.screens.dontEatLine
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** From the first page to the first idea (board FirstMeal). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class FirstMealTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = RuntimeEnvironment.getApplication()
    private fun clean() { app.getSharedPreferences("plate_nutrients", 0).edit().clear().commit(); Premium.on.value = false }
    @Before fun start() = clean()
    @After fun stop() = clean()

    // ---- The target

    private val asha = Profile(name = "Asha", sex = Sex.FEMALE, age = 31, heightCm = 163f, weightKg = 72f, goalWeightKg = 64f, activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 0.5f)
    private fun kept(p: Profile) = Nutrition.targets(p.copy(goal = Goal.MAINTAIN, paceKgPerWeek = 0f)).kcal

    @Test fun noLowerTargetUnder18OrUnderweight() {
        assertTrue(Nutrition.targets(asha).kcal < kept(asha))
        listOf(Goal.LOSE, Goal.GAIN).forEach { g -> assertEquals(kept(asha.copy(age = 17)), Nutrition.targets(asha.copy(age = 17, goal = g)).kcal) }
        val thin = asha.copy(weightKg = 46f, goalWeightKg = 43f)
        assertEquals(kept(thin), Nutrition.targets(thin).kcal)
        assertNull(Nutrition.weeksToGoal(thin, 46f))
        // Gaining is still theirs to choose.
        assertTrue(Nutrition.targets(thin.copy(goal = Goal.GAIN, goalWeightKg = 52f)).kcal > kept(thin))
        // A goal under the healthy range: lower on the way, then it stops there (49.15 kg at 163 cm).
        val low = asha.copy(goalWeightKg = 45f)
        assertTrue(Nutrition.targets(low.copy(weightKg = 50f)).kcal < kept(low.copy(weightKg = 50f)))
        assertEquals(kept(low.copy(weightKg = 49f)), Nutrition.targets(low.copy(weightKg = 49f)).kcal)
        assertNull(Nutrition.weeksToGoal(low, 49f))
        // The lowest targets stay.
        assertEquals(1200, Nutrition.targets(asha.copy(weightKg = 55f, activity = Activity.SEDENTARY, paceKgPerWeek = 1f)).kcal)
        assertEquals(1500, Nutrition.targets(asha.copy(sex = Sex.MALE, weightKg = 62f, activity = Activity.SEDENTARY, paceKgPerWeek = 1f)).kcal)
    }

    // ---- Setup

    private var saved: Profile? = null
    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun setup(dark: Boolean = false) { rule.setContent { PlateTheme(dark = dark) { Box(Modifier.fillMaxSize().background(Plate.colors.ground)) { OnboardingScreen { saved = it } } } }; rule.waitForIdle() }
    private fun type(vararg what: Pair<String, String>) { what.forEach { (box, v) -> rule.onNodeWithText(box).performScrollTo().performTextReplacement(v) }; rule.waitForIdle() }
    private fun tap(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); rule.waitForIdle() }
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun fill(age: String = "31", weight: String = "72", goal: String? = "64", aim: String = "Lose") {
        type("Your name" to "Asha", "Age" to age, "Height (cm)" to "163", "Weight (kg)" to weight)
        tap("Female")
        if (goal != null) { tap(aim); type("Goal weight (kg)" to goal) }
    }

    @Test fun nothingIsPickedAndStartTooSoonMarksIt() {
        setup()
        listOf("Lose", "Maintain", "Gain", "Female", "Male").forEach { rule.onNodeWithText(it).assertIsNotSelected() }
        assertFalse(has("Goal weight")); assertFalse(has("Pace per week")); assertFalse(has("Daily water goal"))
        shot("first_open")
        tap("Start tracking")
        assertEquals(2, rule.onAllNodesWithText("Pick one").fetchSemanticsNodes().size)
        rule.onNodeWithText("Your name").performScrollTo(); shot("first_too_soon")
        assertNull(saved)
    }

    @Test fun filledInAndStarted() {
        setup(); fill()
        assertTrue(has("Not for pregnancy, breastfeeding or a medical condition."))
        rule.onNodeWithText("Start tracking").performScrollTo(); shot("first_filled")
        rule.onNodeWithContentDescription("Change how active you are").performScrollTo().performClick(); rule.waitForIdle(); shot("first_activity")
        tap("Moderately active")
        assertFalse(has("HOW ACTIVE ARE YOU?")); assertTrue(has("Moderately active"))
        // The pregnancy line is for Female only.
        tap("Male"); assertFalse(has("pregnancy")); assertTrue(has("If you have a medical condition, ask your doctor what to eat."))
        tap("Start tracking")
        assertEquals(asha.copy(sex = Sex.MALE, activity = Activity.MODERATE), saved)
    }

    @Test fun aGoalTooLowAndAlreadyUnderweight() {
        setup(dark = true); fill(goal = "45")
        assertTrue(has("That goal is lower than Plate can plan for. Try a higher one, or ask a doctor what suits you."))
        rule.onNodeWithText("Start tracking").performScrollTo(); shot("first_goal_low_dark")
        type("Weight (kg)" to "46", "Goal weight (kg)" to "43")
        assertTrue(has("Plate won\u2019t set a lower target for you right now, so it stays at ${"%,d".format(kept(asha.copy(weightKg = 46f)))} kcal."))
        rule.onNodeWithText("Start tracking").performScrollTo(); shot("first_underweight_dark")
    }

    @Test fun sixteen() {
        setup(); fill(age = "16", goal = null)
        // No goal, goal weight or pace; the diary works the same.
        listOf("Lose", "Maintain", "Gain").forEach { rule.onNodeWithText(it).assertIsNotEnabled() }
        assertFalse(has("Goal weight")); assertFalse(has("Pace per week")); assertTrue(has("Plate doesn\u2019t plan weight changes under 18."))
        assertTrue(has("Your food diary")); assertTrue(has("No calorie target.")); assertFalse(has("Your daily target")); assertFalse(has("kcal"))
        rule.onNodeWithText("Start tracking").performScrollTo(); shot("first_sixteen")
        tap("Start tracking")
        saved!!.let { assertEquals(Goal.MAINTAIN, it.goal); assertEquals(0f, it.paceKgPerWeek, 0f); assertEquals(72f, it.goalWeightKg, 0f) }
    }

    @Test fun stayingTheSameAsksNoGoalWeight() {
        setup(); fill(goal = null); tap("Maintain")
        rule.onNodeWithText("Maintain").assertIsSelected()
        assertFalse(has("Goal weight")); tap("Start tracking")
        assertEquals(asha.copy(goal = Goal.MAINTAIN, goalWeightKg = 72f, paceKgPerWeek = 0f), saved)
    }

    // ---- Before the first idea

    private val dal = FoodItem("Masoor dal", "", 115f, 7f, 18f, 2f, 200f, servingLabel = "1 bowl")
    private val paneer = FoodItem("Palak paneer", "", 150f, 8f, 6f, 10f, 200f, servingLabel = "1 bowl")
    private var avoid: Set<String>? = null
    private fun ideas(dark: Boolean = false) {
        Premium.on.value = true
        fun idea(f: FoodItem) = listOf(MealIdeas.Part(f, 200f)).let { MealIdeas.Idea(f.name, MealIdeas.Kind.START, it, it, true, "a home recipe") }
        val hooks = IdeaHooks(ideas = { if (avoid.orEmpty().contains("allergy_milk")) listOf(idea(dal)) else listOf(idea(paneer), idea(dal)) }, onAdd = { _, _, _ -> }, onCooked = { _, _, _ -> },
            onAvoid = { avoid = it; FoodsIDontEat.save(app, it) })
        rule.setContent { PlateTheme(dark = dark) { CompositionLocalProvider(LocalIdeas provides hooks) { Box(Modifier.fillMaxSize().background(Plate.colors.ground).padding(16.dp)) { MealIdeasCard(Meal.LUNCH) { _, _ -> } } } } }
        rule.waitForIdle()
    }
    private fun press(text: String) { rule.onNodeWithText(text).performClick(); rule.waitForIdle() }

    @Test fun askedOnceWhereTheFirstIdeaWouldBe() {
        ideas()
        assertTrue(has("I eat everything")); assertFalse(has("Palak paneer"))
        shot("first_ask")
        press("Vegetarian"); press("Milk"); press("Peanuts"); press("More")
        assertTrue(has(FoodsIDontEat.ALLERGY_NOTE)); shot("first_ask_picked")
        press("Show ideas")
        assertEquals(setOf("vegetarian", "allergy_egg", "allergy_milk", "allergy_peanut"), avoid)
        assertFalse(has("Palak paneer")); assertTrue(has("Masoor dal")); assertFalse(has("Anything you don"))
        assertTrue(has("Ideas skip: Vegetarian, No dairy, Peanuts, Eggs. Change it in Profile."))
        shot("first_ideas")
        assertTrue(FoodsIDontEat.asked(app))
    }

    @Test fun eatingEverythingIsAnAnswerToo() {
        ideas(dark = true); shot("first_ask_dark"); press("I eat everything")
        assertTrue(has("Palak paneer")); assertEquals(emptySet<String>(), avoid); assertTrue(FoodsIDontEat.asked(app))
    }

    @Test fun theTwoVegetariansTakeEachOthersPlace() {
        val (veg, egg) = FoodsIDontEat.FIRST
        val a = FoodsIDontEat.first(emptySet(), veg)
        assertTrue(FoodsIDontEat.firstOn(a, veg)); assertFalse(FoodsIDontEat.firstOn(a, egg))
        val b = FoodsIDontEat.first(a, egg)
        assertEquals(setOf("vegetarian"), b); assertTrue(FoodsIDontEat.firstOn(b, egg)); assertFalse(FoodsIDontEat.firstOn(b, veg))
        assertEquals(emptySet<String>(), FoodsIDontEat.first(b, egg)); assertEquals(a, FoodsIDontEat.first(b, veg))
        // Profile names one nut on its own, and both together as before.
        assertEquals("Peanuts", dontEatLine(setOf("allergy_peanut"))); assertEquals("Nut allergy", dontEatLine(setOf("allergy_peanut", "allergy_treenut")))
    }
}
