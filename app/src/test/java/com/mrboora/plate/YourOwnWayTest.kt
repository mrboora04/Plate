package com.mrboora.plate

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.DishRebuild
import com.mrboora.plate.data.Explain
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.HomemadeHelp
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Micro
import com.mrboora.plate.data.MicroFill
import com.mrboora.plate.data.Mix
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.NutrientGoals
import com.mrboora.plate.data.Premium
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.data.WeekBurn
import com.mrboora.plate.ui.screens.AmountSheet
import com.mrboora.plate.ui.screens.LocalNutrientGoals
import com.mrboora.plate.ui.screens.LocalRebuild
import com.mrboora.plate.ui.screens.MealRow
import com.mrboora.plate.ui.screens.PremiumInfo
import com.mrboora.plate.ui.screens.ProfileScreen
import com.mrboora.plate.ui.screens.RealWeek
import com.mrboora.plate.ui.screens.Rebuild
import com.mrboora.plate.ui.screens.RebuildDishScreen
import com.mrboora.plate.ui.screens.StepsAsk
import com.mrboora.plate.ui.screens.TodayAim
import com.mrboora.plate.ui.screens.TodayScreen
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Boards Explain, Feel, RebuildMix, RealWeek and PremiumInfo (Boora's OKs, Dec 25). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class YourOwnWayTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now()

    private val banana = FoodItem("Banana", kcal100 = 89f, protein100 = 1.1f, carbs100 = 22.8f, fat100 = 0.3f, servingG = 120f, servingLabel = "1 medium",
        micros = mapOf("vitB6" to 0.367f, "potassium" to 358f, "vitC" to 8.7f, "sodium" to 1f, "iron" to 0.26f))
    private val goals by lazy {
        NutrientGoals.forPerson(app.assets.open("dri_targets.csv").bufferedReader().useLines { NutrientGoals.parse(it) }, Sex.MALE, 28, 2000)
    }

    @Before fun start() { Premium.on.value = true; Explain.level.value = null }
    @After fun stop() { Premium.on.value = false; Explain.level.value = null }

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent { PlateTheme(dark = dark) { Box(Modifier.fillMaxSize().background(Plate.colors.ground)) { content() } } }
        settle()
    }
    private fun settle() { rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
    private fun shot(name: String) {
        settle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun tap(text: String) { rule.onNodeWithText(text).performClick(); settle() }
    private fun gone(text: String) = assertTrue(rule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty())

    // ---- Vitamins, said your way

    @Test fun onlyWhatTheFoodListsIsSaid() {
        val top = Explain.top(banana, 120f, goals)
        assertEquals(Micro.VIT_B6, top.first().micro)
        assertTrue(top.size <= 3)
        assertTrue(top.none { it.micro.limit || it.pct < Explain.LEAST })
        // Blank is unknown, not zero: no line for it.
        assertTrue(Explain.top(banana.copy(micros = emptyMap()), 120f, goals).isEmpty())
        // Per-item food isn't divided by 100.
        assertEquals(50, Explain.top(FoodItem("Bar", kcal100 = 200f, protein100 = 1f, carbs100 = 1f, fat100 = 1f, perItem = true, micros = mapOf("iron" to 9f)), 1f, NutrientGoals.LABEL).single().pct)
        Micro.entries.forEach { assertEquals(it.limit, Explain.does(it) == null) }
    }

    @Test fun fifteenPercentIsAGoodAmount() {
        fun said(mg: Float) = Explain.top(FoodItem("X", kcal100 = 1f, protein100 = 0f, carbs100 = 0f, fat100 = 0f, micros = mapOf("iron" to mg)), 100f, NutrientGoals.LABEL).firstOrNull()?.much
        assertEquals("A good amount", said(2.7f)); assertEquals("Some", said(2.5f)); assertNull(said(0.5f))
    }

    private fun food(dark: Boolean = false) = show(dark) {
        CompositionLocalProvider(LocalNutrientGoals provides goals) { AmountSheet(banana, onDismiss = {}, meal = Meal.SNACK) { _, _ -> } }
    }

    @Test fun askedOnceAndNoSwitchOnTheFood() {
        food()
        shot("explain_ask")
        tap("Keep it simple")
        gone("How should Plate explain food?")
        rule.onNodeWithText("Vitamin B6").performScrollTo(); shot("explain_simple")
        // One way at a time: the other two are picked in Profile, not on the food.
        gone("Basics"); gone("Numbers")
        rule.runOnUiThread { Explain.set(app, Explain.Level.BASICS) }; settle(); shot("explain_basics")
        rule.onAllNodesWithText("of a day's worth").onFirst().assertExists()
        rule.runOnUiThread { Explain.set(app, Explain.Level.NUMBERS) }; settle(); shot("explain_numbers")
        Explain.level.value = null
        Explain.load(app)
        assertEquals(Explain.Level.NUMBERS, Explain.level.value)
    }
    @Test fun closingTheQuestionIsNotAnAnswer() {
        food()
        val dismiss = androidx.compose.ui.semantics.SemanticsActions.Dismiss
        rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(dismiss)).onLast().performSemanticsAction(dismiss); settle()
        gone("How should Plate explain food?")
        assertEquals(null, Explain.level.value)
    }
    @Test fun explainDark() { Explain.level.value = Explain.Level.SIMPLE; food(true); rule.onNodeWithText("Vitamin B6").performScrollTo(); shot("explain_simple_dark") }
    @Test fun explainAskDark() { food(true); shot("explain_ask_dark") }
    @Test fun explainLarge() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        Explain.level.value = Explain.Level.SIMPLE; food(); rule.onNodeWithText("Vitamin B6").performScrollTo(); shot("explain_simple_large")
    }
    @Test fun withoutPremiumTheLineStays() {
        Premium.on.value = false
        food()
        gone("How should Plate explain food?"); gone("Numbers")
        rule.onNodeWithText("of a day's worth", substring = true).assertExists()
    }

    // ---- Old homemade mix

    private val old = FoodItem("Rice lentils sabji", "Homemade", 610f, 20f, 95f, 15f, 450f, "1 plate", source = FoodItem.Source.CUSTOM, perItem = true, estimated = "k")
    private fun raw(name: String, kcal: Float, vararg m: Pair<String, Float>) = FoodItem(name, kcal100 = kcal, protein100 = 8f, carbs100 = 60f, fat100 = 1f, servingG = 100f, servingLabel = "100 g", micros = mapOf(*m))
    private val rice = raw("Rice, raw", 360f, "iron" to 0.8f, "potassium" to 115f)
    private val dal = raw("Lentils, raw", 352f, "iron" to 6.5f, "potassium" to 677f)

    @Test fun oldRowsFindTheNewNumbers() {
        assertTrue(DishRebuild.needs(old))
        val parts = listOf(Mix.Part(rice, 185f), Mix.Part(dal, 200f))
        val pot = Mix.totals(parts).kcal
        assertEquals(2, DishRebuild.servings(old, pot))
        val new = DishRebuild.build(old, parts, 2)
        assertEquals(old.key, new.key); assertEquals(450f, new.servingG, 0f); assertEquals("1 plate", new.servingLabel)
        assertEquals(pot / 2, new.kcal100, 0.1f)
        assertEquals(2, new.recipe!!.makes)
        assertFalse(DishRebuild.needs(new))
        // A row logged last month, with the calories it had then.
        val row = FoodEntry(1, 1L, Meal.DINNER, old.name, old.brand, 1f, 610f, 20f, 95f, 15f, unit = "item")
        val filled = MicroFill.fill(row) { new }
        assertEquals(610f, filled.kcal, 0f)
        assertEquals(new.micros.getValue("iron") * 610f / new.kcal100, filled.microsMap.getValue("iron"), 0.05f)
    }

    private fun oldDish(dark: Boolean, saved: (FoodItem) -> Unit = {}) = show(dark) {
        CompositionLocalProvider(LocalRebuild provides Rebuild({ q -> listOf(rice, dal).filter { it.name.contains(q, true) } }, saved)) {
            AmountSheet(old, onDismiss = {}, homemade = { HomemadeHelp(450f, "Tuesday dinner") }, meal = Meal.LUNCH) { _, _ -> }
        }
    }
    @Test fun anOldDishOffersItsIngredients() {
        oldDish(false)
        rule.onNodeWithText("Add its ingredients").performScrollTo(); shot("old_dish")
        tap("Add its ingredients"); shot("old_dish_empty")
        rule.onNodeWithText("What went into the pot?", substring = true).assertExists()
    }
    @Test fun anOldDishDark() { oldDish(true); rule.onNodeWithText("Add its ingredients").performScrollTo(); shot("old_dish_dark") }
    @Test fun aDishWithItsRecipeIsNotAsked() {
        show { CompositionLocalProvider(LocalRebuild provides Rebuild({ emptyList() }, {})) {
            AmountSheet(DishRebuild.build(old, listOf(Mix.Part(rice, 100f)), 1), onDismiss = {}, homemade = { HomemadeHelp() }) { _, _ -> }
        } }
        gone("Add its ingredients")
    }
    private fun pot(dark: Boolean, name: String) {
        var made: FoodItem? = null
        show(dark) { RebuildDishScreen(old, { emptyList() }, {}, start = listOf(MealRow("Rice", "", rice, 185f, "1 cup dry"), MealRow("Masoor dal", "", dal, 200f, "1 cup dry"))) { made = it } }
        shot(name)
        rule.onNodeWithContentDescription("More servings").performScrollTo().performClick(); settle()
        tap("Save ingredients")
        assertNotNull(made); assertEquals(3, made!!.recipe!!.makes)
    }
    @Test fun potOfIngredients() = pot(false, "old_dish_pot")
    @Test fun potOfIngredientsDark() = pot(true, "old_dish_pot_dark")

    // ---- Burn from your real week

    private val me = Profile(name = "Vishal", sex = Sex.MALE, age = 28, heightCm = 175f, weightKg = 80f, goalWeightKg = 75f, activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 0.5f)
    private var setup by mutableStateOf(WeekBurn.Setup())
    private var asked = 0
    private fun aim(f: Float?) = Nutrition.targets(me, 1f, f ?: me.activity.factor).kcal
    private fun week() = RealWeek(setup, aim(setup.workdayFactor), aim(setup.dayOffFactor), null, { setup = it }, { setup = setup.copy(stepsOn = it) }, { asked++ })
    private fun profile(dark: Boolean = false) = show(dark) { ProfileScreen(me, Nutrition.targets(me), 80f, 84f, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, avoid = emptySet(), week = week()) }
    private fun row(text: String) { rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(text)); tap(text) }

    @Test fun theWeekIsSetInProfile() {
        profile()
        row("Your real week"); shot("week_setup")
        rule.onAllNodesWithText("Mostly sitting").onFirst().performScrollTo().performClick(); settle()
        rule.onAllNodesWithText("Active work")[1].performScrollTo().performClick(); settle()
        assertEquals(1.2f, setup.workdayFactor!!, 0f); assertEquals(1.6f, setup.dayOffFactor!!, 0f)
        rule.onNodeWithText("Not now").performScrollTo().performClick(); settle()
        assertEquals(1, asked); gone("Use steps from your phone?")
        shot("week_setup_done")
        rule.onNodeWithContentDescription("Close").performClick(); settle()
        shot("week_profile")
        row("Your real week"); shot("week_set")
        tap("Steps from your phone"); assertTrue(setup.stepsOn)
        rule.onNodeWithText("needs 4 of each kind of day", substring = true).assertExists()
    }
    @Test fun theWeekDark() { setup = WeekBurn.Setup(workdayFactor = 1.2f, dayOffFactor = 1.6f); profile(true); row("Your real week"); shot("week_set_dark") }
    @Test fun howFoodIsExplainedIsInProfile() {
        profile()
        row("How food is explained"); shot("explain_profile")
        tap("Keep it simple")
        assertEquals(Explain.Level.SIMPLE, Explain.level.value)
    }
    @Test fun stepsAsk() { show { StepsAsk({}, {}, {}) }; shot("week_steps_ask") }

    @Test fun todayIsSwappedForOneDayOnly() {
        val monday = LocalDate.of(2026, 12, 21)
        val s = WeekBurn.Setup(workdayFactor = 1.2f, dayOffFactor = 1.6f, swapped = monday.toEpochDay())
        assertEquals(1.6f, WeekBurn.factorFor(monday, s, 1.4f), 0f)
        assertEquals(1.2f, WeekBurn.factorFor(monday.plusDays(1), s, 1.4f), 0f)
        assertEquals(1.2f, WeekBurn.factorFor(monday.plusDays(7), s, 1.4f), 0f)
        WeekBurn.save(app, s); assertEquals(s, WeekBurn.load(app))
        WeekBurn.save(app, WeekBurn.Setup()); assertEquals(WeekBurn.Setup(), WeekBurn.load(app))
    }

    private fun entry(meal: Meal, name: String, kcal: Float, i: Int) = FoodEntry(i.toLong(), today.toEpochDay(), meal, name, "", 200f, kcal, 12f, 40f, 9f, createdAt = System.currentTimeMillis() + i)
    private fun day(dark: Boolean, name: String) {
        setup = WeekBurn.Setup(workdayFactor = 1.2f, dayOffFactor = 1.6f)
        show(dark) {
            val off = setup.isDayOff(today)
            val t = Nutrition.targets(me, 1f, if (off) 1.6f else 1.2f)
            TodayScreen(
                me, t, today.toEpochDay(),
                listOf(entry(Meal.BREAKFAST, "Poha", 260f, 1), entry(Meal.LUNCH, "Dal and rice", 449f, 2), entry(Meal.SNACK, "Banana", 107f, 3), entry(Meal.DINNER, "Sarson ka saag, roti", 469f, 4)),
                1250, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, {}, {}, {},
                dayAim = { TodayAim(week(), t.kcal, today, Modifier.padding(horizontal = 16.dp)) },
            )
        }
        shot(name)
    }
    @Test @Config(qualifiers = "w411dp-h1500dp-xxhdpi") fun todayWithItsAim() {
        day(false, "today_new")
        val off = setup.isDayOff(today)
        tap(if (off) "Weekday" else "Day off"); shot("today_new_swapped")
        assertEquals(!off, setup.isDayOff(today))
        rule.onNodeWithText("Just for today.", substring = true).assertExists()
        tap(if (off) "Day off" else "Weekday")
        assertNull(setup.swapped)
    }
    @Test @Config(qualifiers = "w411dp-h1500dp-xxhdpi") fun todayGrey() = day(true, "today_new_dark")
    @Test fun todayLarge() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); show { TodayAim(week(), 2100, today) }; shot("today_aim_large") }

    // ---- What's in Premium

    @Test @Config(qualifiers = "w411dp-h1700dp-xxhdpi") fun premiumPage() { show { PremiumInfo {} }; shot("premium_page"); gone("Coming later") }
    @Test fun premiumPageDark() { show(true) { PremiumInfo {} }; shot("premium_page_dark") }
}
