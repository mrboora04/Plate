package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MilkKinds
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.data.WaterContainers
import com.mrboora.plate.data.Yours
import com.mrboora.plate.ui.screens.AddFlow
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.screens.Landed
import com.mrboora.plate.ui.screens.TodayScreen
import com.mrboora.plate.ui.screens.whyMeal
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.Assert.assertEquals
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

/** Adding food (boards AddHome, MilkFix, DalFix, AddedFlow): what is logged, where you land, and review screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AddedFlowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val cnf by lazy { CanadianFoods(ApplicationProvider.getApplicationContext()) }
    private val sabji = FoodItem("Aloo gajar matar sabji with paneer", "Homemade", 290f, 9f, 30f, 14f, 200f, perItem = true, estimated = "k", source = FoodItem.Source.CUSTOM)
    private val dal by lazy {
        File("src/main/assets/canada_restaurants.csv").readLines().mapNotNull { com.mrboora.plate.data.RestaurantFoods.parseCanadianLine(it) }.first { it.name == "Moong Dal" }
    }
    private val milk by lazy { cnf.byName("Milk, fluid, whole, pasteurized, homogenized, 3.25% M.F.")!! }
    private fun plain(name: String) = FoodCatalog.foods.first { it.name == name }

    private val added = ArrayList<Triple<String, Float, Meal>>()
    private val takenBack = ArrayList<String>()
    private var landings = 0

    @Composable private fun Screen() = AddFoodScreen(
        Meal.LUNCH, "Today", emptyList(),
        { emptyList() }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
        { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, {},
        flow = AddFlow({ f, g, m -> added += Triple(f.name, g, m) }, { landings++ }, { f, _ -> takenBack += f.name }),
        yours = {
            listOf(Yours.row(sabji, 2.7f), Yours.row(dal, 250f), Yours.row(milk, 250f)) +
                listOf("Roti / chapati", "Banana", "Paneer", "Curd / dahi").map { Yours.row(plain(it)) }
        },
        lastAmount = { if (it.name == "Moong Dal") 330f else null },
        milkKinds = { MilkKinds.of(it, listOf(milk), cnf::byName) },
    )

    private fun open(dark: Boolean = false, content: @Composable () -> Unit = { Screen() }) {
        rule.setContent { PlateTheme(dark = dark) { Box(Modifier.fillMaxSize().background(Plate.colors.ground)) { content() } } }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(600)
        rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun plusStaysAndItsTickTakesItBack() {
        open(); shot("add_home")
        rule.onNodeWithContentDescription("Add Moong Dal").performClick()
        rule.waitForIdle(); shot("add_home_added")
        assertEquals(listOf(Triple("Moong Dal", 250f, Meal.LUNCH)), added)
        assertTrue(has("Added to lunch"))
        assertEquals(0, landings)
        rule.onNodeWithContentDescription("Added. Take back Moong Dal").performClick()
        rule.waitForIdle()
        assertEquals(listOf("Moong Dal"), takenBack)
        assertTrue(!has("Added to lunch"))
    }

    @Test fun homeInDark() { open(dark = true); shot("add_home_dark") }

    @Test fun homeInHugeText() { RuntimeEnvironment.setFontScale(2f); open(); shot("add_home_huge") }

    @Test fun dalStartsAtLastTimeAndLandsOnToday() {
        WaterContainers.addBowl(ApplicationProvider.getApplicationContext(), "Katori", 175)
        open()
        rule.onNodeWithText("Moong Dal").performClick()
        rule.waitForIdle()
        // The row said 250 g; the plain serving, so the page opens on last time.
        rule.onNodeWithText("Same as last time").performClick()
        rule.waitForIdle(); shot("dal_amount")
        rule.onNodeWithText("Other ways to measure").performScrollTo().performClick()
        rule.waitForIdle(); shot("dal_amount_other_ways")
        rule.onNodeWithText("Your hand").performScrollTo().performClick()
        rule.waitForIdle(); shot("dal_amount_your_hand")
        assertTrue(has("Fist"))
        assertTrue(!has("Palm"))
        rule.onNodeWithText("My katori").performScrollTo().performClick()
        rule.onNodeWithContentDescription("More").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Change").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Dinner").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(has("You picked this"))
        rule.onNodeWithText("Add 2 katoris to dinner").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, added.size)
        assertEquals(Meal.DINNER, added[0].third)
        assertEquals(1, landings)
    }

    @Test fun milkSwitchesKindAndTakesExactMl() {
        open()
        rule.onNodeWithText("Milk · 3.25%").performClick()
        rule.waitForIdle(); shot("milk_amount")
        rule.onNodeWithContentDescription("Change the milk", useUnmergedTree = true).performClick()
        rule.waitForIdle(); shot("milk_kinds")
        rule.onNodeWithText("Skim").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Exact amount").performClick()
        rule.onNodeWithContentDescription("More").performScrollTo().performClick()
        rule.waitForIdle(); shot("milk_amount_exact")
        rule.onNodeWithText("Add 275 ml to lunch").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf(Triple("Milk, fluid, skim, 0.1% M.F.", 275f, Meal.LUNCH)), added)
    }

    @Test fun milkInDark() {
        open(dark = true)
        rule.onNodeWithText("Milk · 3.25%").performClick()
        rule.waitForIdle(); shot("milk_amount_dark")
    }

    @Test fun dalInDarkAndHugeText() {
        RuntimeEnvironment.setFontScale(2f)
        open(dark = true)
        rule.onNodeWithText("Moong Dal").performClick()
        rule.waitForIdle(); shot("dal_amount_dark_huge")
    }

    private val profile = Profile(
        name = "Vishal", sex = Sex.MALE, age = 27, heightCm = 175f, weightKg = 82f, goalWeightKg = 74f,
        activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 0.5f, waterGoalMl = 2500,
    )
    private val today = LocalDate.now().toEpochDay()
    private fun row(id: Long, meal: Meal, f: FoodItem, g: Float, at: Long) =
        FoodEntry(id, today, meal, f.name, f.brand, g, f.kcalFor(g), f.proteinFor(g), f.carbsFor(g), f.fatFor(g), createdAt = at)

    @Test fun theNewRowIsLitWithChangeAndRemove() {
        val now = System.currentTimeMillis()
        val old = row(1, Meal.BREAKFAST, plain("Banana"), 120f, now - 9_000_000)
        val new = row(2, Meal.LUNCH, plain("Dal (lentil curry)"), 220f, now)
        val rows = mutableStateOf(listOf(old, new))
        val landed = mutableStateOf<Landed?>(null)
        landed.value = Landed(now, onRemove = { e -> rows.value = rows.value - e }, onPutBack = { e -> rows.value = rows.value + e }, onDone = { landed.value = null })
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PlateTheme {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    TodayScreen(
                        profile, Nutrition.targets(profile), today, rows.value, 1250, PaddingValues(top = 32.dp, bottom = 16.dp), {}, {}, {}, {}, {},
                        foodFor = { plain("Banana") }, landed = landed.value,
                        onMove = { e, m -> rows.value = rows.value.map { if (it.id == e.id) it.copy(meal = m) else it } },
                    )
                }
            }
        }
        rule.mainClock.advanceTimeBy(1500)
        assertEquals(1, rule.onAllNodesWithText("Added to lunch").fetchSemanticsNodes().size)
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "today_added.png").outputStream().use { capture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
        rule.onNodeWithText("Remove").performClick()
        rule.mainClock.advanceTimeBy(300)
        assertEquals(listOf(old), rows.value)
        rule.onNodeWithText("Put it back").performClick()
        rule.mainClock.advanceTimeBy(300)
        assertEquals(2, rows.value.size)
        assertTrue(has("Added to lunch"))
        // Fades by itself, and the row stays.
        rule.mainClock.advanceTimeBy(8000)
        assertTrue(!has("Added to lunch"))
        assertEquals(2, rows.value.size)
    }

    /** For the design review: a logged food being changed, with "Move to another meal" open. */
    private fun editSheet(dark: Boolean) {
        open(dark) {
            com.mrboora.plate.ui.screens.AmountSheet(
                plain("Banana"), initial = 118f, onDismiss = {}, inline = true,
                editing = com.mrboora.plate.ui.screens.LoggedEdit("Breakfast · 8:10 AM", Meal.BREAKFAST, onMove = {}, onRemove = {}, onAnother = {}),
            ) { _, _ -> }
        }
        // 118 g is none of the sizes: it says so instead of lighting "Regular 120 g".
        rule.onNodeWithText("118 g").assertExists()
        rule.onNodeWithText("Move to another meal").performClick()
        rule.waitForIdle(); shot("edit_sheet_move" + if (dark) "_dark" else "")
    }
    @Test fun editSheetLight() = editSheet(false)
    @Test fun editSheetDark() = editSheet(true)

    @Test fun theReasonFitsTheMealItPicked() {
        (0..23).forEach { h ->
            val word = when (Meal.forNow(h)) { Meal.BREAKFAST -> "morning"; Meal.LUNCH -> "lunchtime"; Meal.DINNER -> "evening"; Meal.SNACK -> if (h == 16) "between" else "late" }
            assertTrue("$h", word in whyMeal(false, h))
        }
    }
}
