package com.mrboora.plate

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.PlateDatabase
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.ui.PlateApp
import com.mrboora.plate.ui.screens.TodayScreen
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** "Page shift and animations" (board PageMotion): pages follow the finger, meals slide away, water pours in. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PageMotionTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.now().toEpochDay()
    private val profile = Profile(
        name = "Test", sex = Sex.MALE, age = 27, heightCm = 175f, weightKg = 80f, goalWeightKg = 74f,
        activity = Activity.entries.first(), goal = Goal.LOSE, paceKgPerWeek = 0.5f,
    )

    private fun shot(name: String) {
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ---- A meal slides away

    private fun food(id: Long, name: String, kcal: Float) = FoodEntry(id = id, day = today, meal = Meal.LUNCH, name = name, brand = "", grams = 100f, kcal = kcal, protein = 5f, carbs = 10f, fat = 2f, createdAt = 1_000L * id)
    private val rows = mutableStateOf(listOf(food(1, "Roti", 240f), food(2, "Dal", 232f), food(3, "Curd", 60f)))
    private val water = mutableStateOf(500)

    private fun openToday(dark: Boolean = false) {
        rule.setContent {
            PlateTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    TodayScreen(
                        profile, Nutrition.targets(profile), today, rows.value, water.value, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, {},
                        onDelete = { e -> rows.value = rows.value - e }, onWater = { water.value += it },
                        foodFor = { e -> FoodItem(e.name, kcal100 = e.kcal, protein100 = 5f, carbs100 = 10f, fat100 = 2f) },
                        onPutBack = { e -> rows.value = rows.value + e },
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    /** Slides [name]'s row left by [dp] and lets go. */
    private fun slide(name: String, dp: Int) {
        rule.onNodeWithText(name, substring = true).performTouchInput {
            val end = right - 4f
            down(Offset(end, centerY)); repeat(10) { moveBy(Offset(-dp * density / 10f, 0f)); advanceEventTime(40) }; advanceEventTime(200); up()
        }
    }

    @Test fun aLittleShowsRemove() {
        openToday()
        rule.onNodeWithText("Curd", substring = true).performScrollTo()
        slide("Dal", 90)
        rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        assertEquals(3, rows.value.size)
        shot("meal_slid")
        rule.onNodeWithContentDescription("Remove Dal").performClick()
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeBy(400)
        assertEquals(listOf("Roti", "Curd"), rows.value.map { it.name })
    }

    private fun longSlide(dark: Boolean) {
        openToday(dark)
        rule.onNodeWithText("Curd", substring = true).performScrollTo()
        rule.mainClock.autoAdvance = false
        slide("Dal", 220)
        rule.mainClock.advanceTimeBy(900)
        assertEquals(listOf("Roti", "Curd"), rows.value.map { it.name })
        rule.onNodeWithText("Removed").assertExists()
    }

    @Test fun aLongSlideRemovesAndKeepItBringsItBack() {
        longSlide(false)
        shot("meal_removed")
        rule.onNodeWithContentDescription("Keep Dal").performClick()
        rule.mainClock.advanceTimeBy(600)
        assertEquals(3, rows.value.size)
        assertTrue(rule.onAllNodesWithText("Removed").fetchSemanticsNodes().isEmpty())
    }

    @Test fun changeItOpensTheAmount() {
        longSlide(true)
        shot("meal_removed_dark")
        rule.onNodeWithContentDescription("Change Dal").performClick()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(3, rows.value.size)
        shot("meal_change")
    }

    @Test fun theFadedRowGoesByItself() {
        longSlide(false)
        rule.mainClock.advanceTimeBy(20_000)
        assertTrue(rule.onAllNodesWithText("Removed").fetchSemanticsNodes().isEmpty())
        assertEquals(2, rows.value.size)
    }

    @Test fun waterPoursIn() {
        openToday()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { water.value = 1250; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        rule.mainClock.advanceTimeBy(220)
        shot("water_filling")
        rule.mainClock.advanceTimeBy(2_500)
        shot("water_filled")
    }

    // ---- The pages, in the whole app

    private fun tab(name: String) = rule.onNode(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun openApp() {
        PlateDatabase.resetForTests()
        runBlocking { PlateDatabase.get(ApplicationProvider.getApplicationContext<Application>()).dao().saveProfile(profile) }
        rule.setContent { PlateTheme { PlateApp() } }
        rule.waitUntil(20_000) { rule.onAllNodesWithText("MEALS").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aDragChangesThePage() {
        openApp()
        tab("Today").assertIsSelected()
        rule.mainClock.autoAdvance = false
        rule.onRoot().performTouchInput {
            down(Offset(width * 0.85f, height * 0.22f)); repeat(8) { moveBy(Offset(-width * 0.06f, 0f)); advanceEventTime(30) }
        }
        rule.mainClock.advanceTimeBy(64)
        // Under the finger both pages show, and Today is still the tab until it's let go.
        tab("Today").assertIsSelected()
        shot("page_dragged")
        rule.onRoot().performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        tab("Add food").assertIsSelected()
        shot("page_after_drag")
    }

    @Test fun aTapSlidesThereAndBackReturns() {
        openApp()
        tab("Progress").performClick(); rule.waitForIdle()
        tab("Progress").assertIsSelected()
        tab("Add food").performClick(); rule.waitForIdle()
        tab("Add food").assertIsSelected()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle()
        tab("Progress").assertIsSelected()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle()
        tab("Today").assertIsSelected()
    }
}
