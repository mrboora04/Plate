package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MissedDays
import com.mrboora.plate.data.StartMeal
import com.mrboora.plate.data.UsualAmount
import com.mrboora.plate.data.Yours
import com.mrboora.plate.ui.screens.AddFlow
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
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
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** One meal for everything added, and one usual amount everywhere (board MealTop). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class MealTopTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    // ---- The meal it opens on

    private val zone = ZoneId.of("America/Toronto")
    private val date = LocalDate.of(2026, 12, 29)
    private val today = date.toEpochDay()
    private fun at(h: Int, m: Int = 0, day: Long = today): ZonedDateTime = LocalDate.ofEpochDay(day).atTime(h, m).atZone(zone)
    private fun log(meal: Meal, at: ZonedDateTime, day: Long = at.toLocalDate().toEpochDay(), unit: String = "g") =
        FoodEntry(day = day, meal = meal, name = "x", brand = "", grams = 100f, kcal = 1f, protein = 0f, carbs = 0f, fat = 0f, createdAt = at.toInstant().toEpochMilli(), unit = unit)

    @Test fun theClockAndItsReasonAgree() {
        (0..23).forEach { h ->
            listOf(true, false).forEach { india ->
                val s = StartMeal.of(emptyList(), today, at(h), india)
                val word = when (s.meal) { Meal.BREAKFAST -> "morning"; Meal.LUNCH -> "lunchtime"; Meal.DINNER -> "evening"; Meal.SNACK -> if (h in 16..18) "between" else "late" }
                assertTrue("$h $india ${s.why}", word in s.why)
                if (!india) assertEquals(Meal.forNow(h), s.meal)
            }
        }
        assertEquals(listOf(Meal.SNACK, Meal.BREAKFAST, Meal.LUNCH, Meal.LUNCH, Meal.SNACK, Meal.SNACK, Meal.DINNER, Meal.DINNER, Meal.SNACK),
            listOf(5, 6, 11, 15, 16, 18, 19, 23, 0).map { StartMeal.clock(it, true) })
    }

    @Test fun aHabitGoesBeforeTheClock() {
        val now = at(16, 20)
        val late = (1L..3L).map { log(Meal.LUNCH, at(15, 40, today - it)) }
        assertEquals(StartMeal.Start(Meal.LUNCH, "Picked because you often have lunch around now."), StartMeal.of(late, today, now, true))
        // Two days aren't a habit, nor three lunches on one day.
        assertEquals(Meal.SNACK, StartMeal.of(late.take(2) + late.take(2), today, now, true).meal)
        // Over an hour away, over 14 days ago, filled in on a later day, or an estimate: not counted.
        assertEquals(Meal.SNACK, StartMeal.of((1L..3L).map { log(Meal.LUNCH, at(15, 10, today - it)) }, today, now, true).meal)
        assertEquals(Meal.SNACK, StartMeal.of((15L..17L).map { log(Meal.LUNCH, at(16, 0, today - it)) }, today, now, true).meal)
        assertEquals(Meal.SNACK, StartMeal.of((1L..3L).map { log(Meal.LUNCH, at(16, 0, today - it), day = today - it - 1) }, today, now, true).meal)
        assertEquals(Meal.SNACK, StartMeal.of((1L..3L).map { log(Meal.LUNCH, at(16, 0, today - it), unit = MissedDays.UNIT) }, today, now, true).meal)
        // As often one as the other: the clock's.
        assertEquals(Meal.SNACK, StartMeal.of(late + (1L..3L).map { log(Meal.SNACK, at(16, 0, today - it)) }, today, now, true).meal)
    }

    @Test fun aPastDayOpensOnItsFirstEmptyMeal() {
        val y = today - 1
        val eaten = listOf(log(Meal.BREAKFAST, at(9, 0, y)), log(Meal.LUNCH, at(13, 0, y)))
        assertEquals(StartMeal.Start(Meal.DINNER, "Picked because yesterday has no dinner yet."), StartMeal.of(eaten, y, at(9), true))
        assertEquals("Picked because Dec 26 has no breakfast yet.", StartMeal.of(eaten, today - 3, at(9), true).why)
        val full = StartMeal.of(eaten + log(Meal.DINNER, at(20, 0, y)), y, at(9), true)
        assertEquals(Meal.SNACK, full.meal)
        assertTrue(full.why, "yesterday" in full.why)
    }

    // ---- The amount

    private val rajma = FoodItem("Rajma", "", 115f, 7f, 18f, 2f, 200f, servingLabel = "1 bowl")
    private val dish = FoodItem("Aloo gobhi", "Homemade", 220f, 5f, 25f, 10f, 250f, perItem = true, source = FoodItem.Source.CUSTOM)
    private var n = 0L
    private fun had(f: FoodItem, meal: Meal, amount: Float, unit: String = if (f.perItem) "item" else "g") =
        FoodEntry(day = 1, meal = meal, name = f.name, brand = f.brand, grams = amount, kcal = 1f, protein = 0f, carbs = 0f, fat = 0f, createdAt = ++n, unit = unit)

    @Test fun threeOfTheLastFiveElseLastTime() {
        val h = listOf(200f, 200f, 100f, 200f, 300f).map { had(rajma, Meal.LUNCH, it) } + had(rajma, Meal.DINNER, 100f)
        val lunch = UsualAmount(h, Meal.LUNCH)
        assertEquals(UsualAmount.Had(200f, true), lunch.of(rajma))
        assertEquals("Your usual at lunch · 1 bowl · 200 g", lunch.say(rajma, lunch.of(rajma)!!))
        val dinner = UsualAmount(h, Meal.DINNER)
        assertEquals(UsualAmount.Had(100f, false), dinner.of(rajma))
        assertEquals("Same as last time · ½ bowl · 100 g", dinner.say(rajma, dinner.of(rajma)!!))
        // Never at this meal: last time's at any.
        assertEquals(UsualAmount.Had(100f, false), UsualAmount(h, Meal.BREAKFAST).of(rajma))
        // An old habit gives way once it's not in the last five.
        val changed = List(3) { had(dish, Meal.LUNCH, 1f) } + listOf(1.2f, 1.5f, 2f).map { had(dish, Meal.LUNCH, it) }
        assertEquals(UsualAmount.Had(2f, false), UsualAmount(changed, Meal.LUNCH).of(dish))
        assertNull(UsualAmount(emptyList(), Meal.LUNCH).of(rajma))
        // Logged in another unit than it's measured in now.
        assertNull(UsualAmount(listOf(had(dish, Meal.LUNCH, 250f, "g")), Meal.LUNCH).of(dish))
        assertEquals("Your usual for snacks · 250 g", UsualAmount(List(3) { had(dish, Meal.SNACK, 1f) }, Meal.SNACK).let { it.say(dish, it.of(dish)!!) })
    }

    // ---- The screen

    private val chawal = FoodItem("Rajma chawal", "", 123f, 4f, 21f, 2f, 350f, servingLabel = "1 plate")
    private val meal = mutableStateOf(Meal.LUNCH)
    private val why = mutableStateOf("Picked because it's lunchtime.")
    private val added = ArrayList<Triple<String, Float, Meal>>()
    private val history by lazy {
        List(3) { had(rajma, Meal.LUNCH, 200f) } + List(3) { had(rajma, Meal.DINNER, 100f) } + List(3) { had(dish, Meal.DINNER, 1f) } +
            listOf("Roti / chapati" to 80f, "Curd / dahi" to 100f).flatMap { (f, g) -> FoodCatalog.foods.first { it.name == f }.let { r -> List(3) { had(r, Meal.LUNCH, g) } } }
    }

    private fun open(dark: Boolean = false, day: String = "Today") {
        val saved = listOf(rajma, dish) + FoodCatalog.foods.filter { it.name == "Roti / chapati" || it.name == "Curd / dahi" }
        rule.setContent {
            PlateTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    AddFoodScreen(
                        meal.value, day, emptyList(),
                        { q -> listOf(rajma, chawal).filter { q.isNotBlank() && it.name.contains(q, true) } }, { Result.success(emptyList()) }, { Result.success(null) },
                        { emptyList() }, { emptyList() }, { emptyList() }, { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, {},
                        flow = AddFlow({ f, g, m -> added += Triple(f.name, g, m) }, {}, { _, _ -> }),
                        yours = { Yours.rows(saved, history, it) },
                        mealWhy = why.value, onMeal = { meal.value = it; why.value = StartMeal.PICKED },
                        usualAmounts = { UsualAmount(history, it) },
                    )
                }
            }
        }
        rule.waitForIdle()
    }
    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun button(m: Meal) = rule.onNodeWithContentDescription("Meal: ${m.label}. Change it")
    private fun pick(from: Meal, to: Meal, shot: String? = null) {
        button(from).performClick(); rule.waitForIdle()
        rule.onNodeWithText(from.label).assertIsSelected()
        shot?.let(::shot)
        assertTrue(!has("WHICH MEAL IS IT?"))
        listOf("Breakfast", "Lunch", "Snacks", "Dinner").map { rule.onNodeWithText(it).fetchSemanticsNode().boundsInWindow.top }.let { assertEquals(it.sorted(), it) }
        rule.onNodeWithText(to.label).performClick(); rule.waitForIdle()
    }

    @Test fun rowsAndAddsFollowTheMeal() {
        open(); shot("meal_top")
        rule.onNodeWithContentDescription("Add Rajma").performClick(); rule.waitForIdle()
        assertTrue(has("Added to lunch"))
        pick(Meal.LUNCH, Meal.DINNER, "meal_top_sheet")
        button(Meal.DINNER).assertExists()
        assertTrue(has("usual around dinner"))
        // The row already added keeps its meal and its calories.
        assertTrue(has("Added to lunch")); assertTrue(has("230"))
        rule.onNodeWithContentDescription("Add Aloo gobhi").performClick(); rule.waitForIdle()
        assertTrue(has("Added to dinner"))
        shot("meal_top_dinner")
        assertEquals(listOf(Triple("Rajma", 200f, Meal.LUNCH), Triple("Aloo gobhi", 1f, Meal.DINNER)), added)
    }

    @Test fun theSameMealOnlyClosesTheMenu() {
        open(); button(Meal.LUNCH).performClick(); rule.waitForIdle()
        assertTrue(has("Picked because it's lunchtime.")); assertTrue(has("Snacks"))
        rule.onNodeWithText("Lunch").performClick(); rule.waitForIdle()
        assertTrue(!has("Snacks")); assertEquals("Picked because it's lunchtime.", why.value)
    }

    @Test fun searchAddsYourUsualAndTheAmountPageAgrees() {
        open()
        rule.onNode(hasSetTextAction()).performTextInput("rajma"); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        assertTrue(has("Your usual at lunch · 1 bowl · 200 g"))
        assertTrue(has("A gold edge means"))
        shot("meal_top_search")
        pick(Meal.LUNCH, Meal.DINNER)
        shot("meal_top_search_dinner")
        assertTrue(has("Your usual at dinner · ½ bowl · 100 g"))
        rule.onNodeWithText("Rajma").performClick(); rule.waitForIdle()
        shot("meal_top_amount")
        assertTrue(has("For Dinner")); assertTrue(has("You picked this."))
        rule.onNodeWithText("Add to dinner").performClick(); rule.waitForIdle()
        assertEquals(listOf(Triple("Rajma", 100f, Meal.DINNER)), added)
    }

    @Test fun searchInDark() {
        open(dark = true); shot("meal_top_dark")
        rule.onNode(hasSetTextAction()).performTextInput("rajma"); rule.waitForIdle(); shot("meal_top_search_dark")
        button(Meal.LUNCH).performClick(); rule.waitForIdle(); shot("meal_top_sheet_dark")
    }

    @Test fun yesterdayInHugeText() {
        RuntimeEnvironment.setFontScale(2f)
        meal.value = Meal.BREAKFAST; why.value = "Picked because yesterday has no breakfast yet."
        open(day = "Yesterday"); shot("meal_top_huge")
        button(Meal.BREAKFAST).performClick(); rule.waitForIdle(); shot("meal_top_sheet_huge")
    }
}
