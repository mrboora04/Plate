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
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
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
import com.mrboora.plate.data.HealthSteps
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
import com.mrboora.plate.ui.screens.RegularDay
import com.mrboora.plate.ui.screens.Rebuild
import com.mrboora.plate.ui.screens.RebuildDishScreen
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

/** Boards Explain, Feel, RebuildMix and PremiumInfo (Boora's OKs, Dec 25) and IrregularDay (Dec 27). */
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
        // The food is there first, by name and share of the day; the question is a link under it.
        gone("How should Plate explain food?")
        rule.onAllNodesWithText("of a day's worth").onFirst().assertExists()
        rule.onNodeWithText("Say it simpler, or in numbers").performScrollTo(); shot("explain_link")
        tap("Say it simpler, or in numbers"); shot("explain_ask")
        tap("Keep it simple")
        gone("Say it simpler, or in numbers")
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
        food(); rule.onNodeWithText("Say it simpler, or in numbers").performScrollTo(); tap("Say it simpler, or in numbers")
        val dismiss = androidx.compose.ui.semantics.SemanticsActions.Dismiss
        rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(dismiss)).onLast().performSemanticsAction(dismiss); settle()
        gone("How should Plate explain food?")
        assertEquals(null, Explain.level.value)
    }
    @Test fun explainDark() { Explain.level.value = Explain.Level.SIMPLE; food(true); rule.onNodeWithText("Vitamin B6").performScrollTo(); shot("explain_simple_dark") }
    @Test fun explainAskDark() { food(true); rule.onNodeWithText("Say it simpler, or in numbers").performScrollTo(); tap("Say it simpler, or in numbers"); shot("explain_ask_dark") }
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

    // ---- Regular day / Irregular day

    private val me = Profile(name = "Vishal", sex = Sex.MALE, age = 28, heightCm = 180f, weightKg = 107f, goalWeightKg = 100f, activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 1f)
    private val now = LocalDate.now().toEpochDay()
    private var setup by mutableStateOf(WeekBurn.Setup(stepsOn = true))
    private var read by mutableStateOf<HealthSteps.Read?>(null)
    private var who by mutableStateOf(me)
    private var allows = 0
    private var checks = 0
    private fun steps(n: Long, usual: Int? = 8_000, last: WeekBurn.Active? = WeekBurn.Active(now - 2, 17_400)) { read = HealthSteps.Read(now, usual, n, last) }
    private fun state() = WeekBurn.DayState(setup, read, WeekBurn.aims(who, 1f, setup, read, now, workouts = workouts), who, now, offer, was, was != null && !looked, workouts)
    private var workouts by mutableStateOf<List<com.mrboora.plate.data.Workout>>(emptyList())
    private var offer by mutableStateOf<WeekBurn.Offer?>(null)
    private var was by mutableStateOf<Int?>(null)
    private var looked by mutableStateOf(false)
    private fun regular() = RegularDay(
        state(), { setup = setup.copy(irregular = if (it) now else null) }, { setup = setup.copy(stepsOn = it) },
        { allows++ }, { checks++ }, { looked = true },
        { steps(6_400); setup = setup.copy(stepsOn = true); offer = null }, { offer = null },
        { k, m, kcal -> workouts = workouts + com.mrboora.plate.data.Workout(1, now, k, m, kcal) }, { w -> workouts = workouts - w },
    )
    private fun entry(meal: Meal, name: String, kcal: Float, i: Int) = FoodEntry(i.toLong(), today.toEpochDay(), meal, name, "", 200f, kcal, 12f, 40f, 9f, createdAt = System.currentTimeMillis() + i)
    private fun todayPage(dark: Boolean = false) = show(dark) {
        val r = regular()
        TodayScreen(
            who, r.state.aims.today, today.toEpochDay(),
            listOf(entry(Meal.BREAKFAST, "Poha", 260f, 1), entry(Meal.LUNCH, "Dal and rice", 449f, 2), entry(Meal.SNACK, "Banana", 107f, 3), entry(Meal.DINNER, "Sarson ka saag, roti", 469f, 4)),
            1250, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, {}, {}, {}, regular = r,
        )
    }
    private fun large() = org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
    private fun has(text: String) = rule.onNodeWithText(text, substring = true).assertExists()

    @Test fun theChipTurnsTheDayIrregular() {
        steps(1_200); todayPage(); shot("irregular_regular")
        tap("Regular day"); has("Off \u00b7 today is a regular day"); has("until midnight"); shot("irregular_sheet_off")
        rule.onNodeWithText("Off \u00b7", substring = true).performClick(); settle()
        assertEquals(now, setup.irregular); has("once you pass your usual steps"); shot("irregular_sheet_morning")
        val before = state().aims.today
        steps(17_400); settle()
        has("17,400"); has("usual 8,000"); has("already includes the extra steps (estimate)"); has("lifting or carrying"); shot("irregular_sheet_extra")
        val after = state().aims.today
        assertTrue(after.kcal > before.kcal); assertEquals(before.proteinG, after.proteinG)
        rule.onNodeWithText("On until midnight").performClick(); settle()
        assertNull(setup.irregular); has("You are past your usual steps")
        shot("irregular_sheet_past")
    }
    @Test fun chipIrregular() { setup = setup.copy(irregular = now); steps(17_400); todayPage(); has("Irregular day"); shot("irregular_on") }
    @Test fun chipIrregularDark() { setup = setup.copy(irregular = now); steps(17_400); todayPage(true); shot("irregular_on_dark"); tap("Irregular day"); shot("irregular_sheet_extra_dark") }
    @Test fun chipAsks() { steps(14_200); todayPage(); has("Irregular day?"); shot("irregular_ask") }
    @Test fun chipAsksDark() { steps(14_200); todayPage(true); shot("irregular_ask_dark"); tap("Irregular day?"); shot("irregular_sheet_past_dark") }
    @Test fun stepsRefused() {
        setup = WeekBurn.Setup(irregular = now); todayPage(); shot("irregular_refused")
        tap("Irregular, no steps"); has("Turn on steps, or add a workout"); shot("irregular_sheet_refused")
    }
    @Test fun stepsTakenBackInHealthConnect() {
        setup = setup.copy(irregular = now); read = HealthSteps.Read(now, allowed = false); todayPage()
        tap("Irregular, no steps"); has("so your aim stays at"); tap("Allow steps"); assertEquals(1, allows)
    }
    @Test fun addAWorkout() {
        setup = setup.copy(irregular = now); steps(14_000); todayPage()
        tap("Irregular day"); shot("workout_none"); val before = state().aims.today.kcal
        tap("Add workout"); has("Add a workout"); has("321 kcal, and half goes to your goal"); has("Half, because"); shot("workout_form")
        tap("Run"); has("only the larger of the two counts"); shot("workout_form_run")
        tap("I have the calories from my watch"); has("Total also counts resting"); shot("workout_form_watch")
        tap("Use minutes instead"); tap("Gym / weights"); shot("workout_form_back")
        rule.onNodeWithContentDescription("Less").performClick(); settle(); shot("workout_form_less"); has("285 kcal")
        rule.onNodeWithContentDescription("Less").performClick(); settle(); has("250 kcal")
        rule.onNodeWithContentDescription("More").performClick(); settle()
        rule.onNodeWithContentDescription("More").performClick(); settle(); tap("Add workout")
        has("45 min"); has("includes both"); shot("workout_added")
        rule.onAllNodes(hasText("lifting or carrying", substring = true)).assertCountEquals(0)
        assertTrue(state().aims.today.kcal > before)
        rule.onNodeWithContentDescription("Remove Gym / weights").performClick(); settle()
        assertEquals(before, state().aims.today.kcal); has("Add workout")
    }
    @Test fun addAWorkoutWithoutSteps() {
        setup = WeekBurn.Setup(irregular = now); todayPage(true)
        tap("Irregular, no steps"); tap("Add workout"); has("Only a workout beyond your usual"); shot("workout_form_off_dark")
        tap("Add workout"); has("includes it"); shot("workout_added_off_dark")
    }
    @Test fun addAWorkoutLarge() { large(); setup = setup.copy(irregular = now); steps(14_000); todayPage(); tap("Irregular day"); rule.onNodeWithText("Add workout").performScrollTo(); tap("Add workout"); shot("workout_form_large") }
    @Test fun noStepsFound() {
        setup = setup.copy(irregular = now); steps(0); todayPage(); has("Irregular, no steps"); shot("irregular_none")
        tap("Irregular, no steps"); has("No steps found today"); shot("irregular_sheet_none")
        tap("Check steps"); assertEquals(1, checks)
    }
    @Test fun lowestAim() {
        who = me.copy(age = 60, heightCm = 165f, weightKg = 85f, goalWeightKg = 75f); setup = setup.copy(irregular = now); steps(8_600, usual = 7_900); todayPage()
        assertEquals(1500, state().aims.today.kcal)
        tap("Irregular day"); has("the lowest Plate goes"); shot("irregular_sheet_lowest")
    }
    @Test fun irregularLarge() {
        large(); setup = setup.copy(irregular = now); steps(0); todayPage(); shot("irregular_none_large")
        tap("Irregular, no steps"); shot("irregular_sheet_none_large")
    }
    @Test fun irregularExtraLarge() { large(); setup = setup.copy(irregular = now); steps(17_400); todayPage(); shot("irregular_on_large"); tap("Irregular day"); shot("irregular_sheet_extra_large") }

    private fun profile(dark: Boolean = false) = show(dark) { val r = regular(); ProfileScreen(who, r.state.aims.regular, 107f, 109f, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, avoid = emptySet(), regular = r) }
    private fun card(text: String) = rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(text))

    @Test fun stepsCardAndRegularDay() {
        steps(6_400); profile(); card("steps today"); has("last active day"); gone("Your real week"); shot("regular_card")
        tap("steps today"); has("about 8,000 a day, from the last 28 days"); has("You usually walk about 8,000 steps."); gone("No more weekday"); gone("Most days you are"); shot("regular_sheet_on")
        rule.onNodeWithText("Steps from your phone").performClick(); settle()
        assertFalse(setup.stepsOn)
        has("From \u201cLightly active\u201d in your profile."); gone("Most days you are"); shot("regular_sheet_off")
    }
    @Test fun stepsCardDark() { steps(6_400); profile(true); card("steps today"); shot("regular_card_dark"); tap("steps today"); shot("regular_sheet_on_dark") }
    @Test fun stepsCardNoActiveDay() { steps(6_400, last = null); profile(); card("steps today"); assertTrue(rule.onAllNodesWithText("last active day", substring = true).fetchSemanticsNodes().isEmpty()); shot("regular_card_no_active") }
    @Test fun stepsCardOff() { setup = WeekBurn.Setup(); profile(); card("Steps are off"); has("Tap to turn them on"); shot("regular_card_off") }
    @Test fun stepsCardLarge() { large(); steps(6_400); profile(); card("steps today"); shot("regular_card_large"); tap("steps today"); shot("regular_sheet_on_large") }
    @Test fun fewDaysOfSteps() { steps(6_400, usual = null, last = null); profile(); card("steps today"); tap("steps today"); has("needs 4 days of steps, so your profile"); gone("Most days you are"); shot("regular_sheet_few") }

    /** Board StepsGoal: the new number is seen before steps change the aim. */
    private fun asked(dark: Boolean = false, inProfile: Boolean = false) {
        setup = WeekBurn.Setup(); read = null
        offer = WeekBurn.offer(who, 1f, state().aims, HealthSteps.Read(now, 8_000, 6_400))
        if (inProfile) { profile(dark); card("Steps are off"); tap("Steps are off") } else { todayPage(dark); tap("Regular day") }
    }
    @Test fun stepsAskBeforeTheGoalChanges() {
        asked(); val old = state().aims.regular.kcal; val new = offer!!.kcal
        assertTrue(new > old)
        has("Now %,d. Higher because you usually walk about 8,000 steps.".format(old)); has("%,d kcal".format(new))
        rule.onNodeWithText("Use my steps").performScrollTo(); shot("steps_ask")
        tap("Use my steps"); gone("Your regular day"); assertTrue(setup.stepsOn); assertEquals(new, state().aims.regular.kcal)
    }
    @Test fun keepLeavesStepsOff() {
        asked(inProfile = true); shot("steps_ask_profile")
        rule.onNodeWithText("Keep", substring = true).performScrollTo().performClick(); settle()
        assertFalse(setup.stepsOn); assertNull(offer); gone("Use my steps")
    }
    @Test fun stepsAskDark() { asked(true); rule.onNodeWithText("Use my steps").performScrollTo(); shot("steps_ask_dark") }
    @Test fun stepsAskLarge() { large(); asked(); rule.onNodeWithText("Keep", substring = true).performScrollTo(); shot("steps_ask_large") }
    @Test fun fewStepsLowerIt() {
        who = me.copy(activity = Activity.VERY); setup = WeekBurn.Setup(); read = null
        offer = WeekBurn.offer(who, 1f, state().aims, HealthSteps.Read(now, 3_000)); assertTrue(state().why.contains("Lower because you usually walk about 3,000 steps."))
        assertNull(WeekBurn.offer(who, 1f, state().aims, HealthSteps.Read(now, null)))
    }
    @Test fun aDotSaysTheGoalMoved() {
        steps(6_400); was = 1_790; todayPage(); shot("steps_dot")
        rule.onNodeWithContentDescription("Regular day, your goal changed").performClick(); settle()
        has("Was 1,790. You usually walk about 8,000 steps."); shot("steps_dot_sheet")
        assertTrue(looked); assertTrue(rule.onAllNodesWithContentDescription("Regular day, your goal changed").fetchSemanticsNodes().isEmpty())
    }
    @Test fun aDotDark() { steps(6_400); was = 1_790; todayPage(true); shot("steps_dot_dark") }
    @Test fun aDotLarge() { large(); steps(6_400); was = 1_790; todayPage(); shot("steps_dot_large") }
    @Test fun aLongNameMakesRoom() { who = me.copy(name = "Venkatanarasimharajuvaripeta"); steps(0, usual = 7_900); setup = setup.copy(irregular = now); todayPage(); shot("steps_long_name"); has("Irregular, no steps") }
    @Test fun twoNamesFit() { who = me.copy(name = "Vishal Boora"); steps(6_400); todayPage(); shot("steps_two_names") }

    @Test fun howFoodIsExplainedIsInProfile() {
        profile()
        card("How food is explained"); tap("How food is explained"); shot("explain_profile")
        tap("Keep it simple")
        assertEquals(Explain.Level.SIMPLE, Explain.level.value)
    }

    @Test fun savedOnThePhone() {
        val s = WeekBurn.Setup(true, now)
        WeekBurn.save(app, s); assertEquals(s, WeekBurn.load(app))
        // Up to 2.16.15: a normal weekday was most days, so that answer carries over.
        app.getSharedPreferences("plate_week_burn", Context.MODE_PRIVATE).edit().clear().putFloat("workday", 1.4f).putFloat("dayOff", 1.8f).putBoolean("steps", true).putLong("swapped", now).commit()
        assertEquals(WeekBurn.Setup(true, null), WeekBurn.load(app))
        WeekBurn.save(app, WeekBurn.Setup()); assertEquals(WeekBurn.Setup(), WeekBurn.load(app))
        WeekBurn.saveExtras(app, mapOf(now to 200, now - 1 to 90)); assertEquals(mapOf(now to 200, now - 1 to 90), WeekBurn.extras(app))
        WeekBurn.saveStepsLevel(app, 1.8f); assertEquals(1.8f, WeekBurn.stepsLevel(app)!!, 0f)
        WeekBurn.saveStepsLevel(app, null); assertNull(WeekBurn.stepsLevel(app))
    }

    // ---- What's in Premium

    @Test @Config(qualifiers = "w411dp-h1700dp-xxhdpi") fun premiumPage() { show { PremiumInfo {} }; shot("premium_page"); gone("Coming later") }
    @Test fun premiumPageDark() { show(true) { PremiumInfo {} }; shot("premium_page_dark") }
}
