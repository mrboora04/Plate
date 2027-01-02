package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.DayStatus
import com.mrboora.plate.data.DayTone
import com.mrboora.plate.data.UnderSteps
import com.mrboora.plate.data.Forecast
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.performClick
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.History
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.OverSteps
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.data.Targets
import com.mrboora.plate.ui.screens.ProgressScreen
import com.mrboora.plate.ui.screens.TodayScreen
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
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

/** Board RedLine: "days logged" instead of a streak, and red that gets stronger in four steps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class RedLineTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun fourSteps() {
        // Nutrition's example (Dec 31): goal 1,790, burn 2,290.
        assertEquals(listOf(1880, 2054, 2229, 2405), OverSteps.limits(1790, 2290))
        listOf(1790 to 0, 1880 to 0, 1881 to 1, 2054 to 1, 2055 to 2, 2229 to 2, 2230 to 3, 2405 to 3, 2406 to 4, 5000 to 4, 0 to 0)
            .forEach { (kcal, step) -> assertEquals("$kcal", step, OverSteps.of(kcal.toFloat(), 1790, 2290)) }
        // Keeping or gaining weight: the goal is the burn or more, so the darkest starts at goal × 1.20.
        assertEquals(listOf(2100, 2200, 2300, 2400), OverSteps.limits(2000, 2000))
        assertEquals(3360, OverSteps.limits(2800, 2300).last())
        // No goal (under 18), or a broken number: never red.
        assertEquals(0, OverSteps.of(4000f, 0, 0)); assertEquals(0, OverSteps.of(Float.NaN, 2000, 2000))
    }

    /** Board SoftSteps: 70, 62.5, 55 and 47.5% of that day's goal. */
    @Test fun fourBlues() {
        listOf(1400 to 0, 1399 to 1, 1250 to 1, 1249 to 2, 1100 to 2, 1099 to 3, 950 to 3, 949 to 4, 0 to 0)
            .forEach { (kcal, step) -> assertEquals("$kcal", step, UnderSteps.of(kcal.toFloat(), 2000)) }
        assertEquals(0, UnderSteps.of(900f, 0)); assertEquals(0, UnderSteps.of(Float.NaN, 2000))
    }

    @Test fun todayAndHalfLoggedDaysAreNeverBlue() {
        val half = Forecast.halfLoggedBelow(me, me.weightKg)
        fun tone(day: Long, kcal: Float, min: Float = half) = DayTone.of(History.summarise(listOf(e(day, kcal)), emptyList(), emptyList(), t.kcal, { t.tdee }).single(), today, min)
        assertEquals(DayTone.OPEN, tone(today, 300f)); assertEquals(DayTone.OPEN, tone(today, 1100f))
        assertEquals(DayTone.ON_TARGET, tone(today, 1700f)); assertEquals(DayTone.OVER, tone(today, 2510f))
        assertEquals(DayTone.LITTLE, tone(today - 1, half - 1)); assertEquals(DayTone.UNDER, tone(today - 1, half + 1))
        // "Count them" in the forecast.
        assertEquals(DayTone.UNDER, tone(today - 1, 300f, 0f))
    }

    private val today = LocalDate.now().toEpochDay()
    private fun e(day: Long, kcal: Float, name: String = "Rajma chawal") = FoodEntry(day = day, meal = Meal.LUNCH, name = name, brand = "", grams = 350f, kcal = kcal, protein = 20f, carbs = 60f, fat = 12f)

    @Test fun aDayKeepsItsOwnGoalAndBurn() {
        val h = History.summarise(listOf(e(today, 2150f), e(today - 1, 2150f), e(today - 2, 1300f)), emptyList(), emptyList(), 1790, { if (it == today) 2290 else 2560 }) { if (it == today) 1790 else 2060 }
        assertEquals(listOf(2, 0, 0), h.map { it.over })
        assertEquals(listOf(DayStatus.OVER, DayStatus.ON_TARGET, DayStatus.UNDER), h.map { it.status })
        assertEquals(listOf(1790, 2060, 2060), h.map { it.goal })
    }

    // ---- Screens ----

    private val me = Profile(name = "Asha", sex = Sex.FEMALE, age = 30, heightCm = 168f, weightKg = 78f, goalWeightKg = 68f, activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 0.45f, waterGoalMl = 2500)
    private val t = Targets(1790, 109, 223, 56, 1600, 2290)

    private fun show(dark: Boolean, scale: Float = 1f, content: @Composable () -> Unit) {
        rule.setContent {
            PlateTheme(dark = dark) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) { Box(Modifier.fillMaxSize().background(Plate.colors.ground)) { content() } }
            }
        }
        rule.waitForIdle()
    }
    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(2000); rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun progress(name: String, dark: Boolean, scale: Float = 1f, under: Boolean = false) {
        // Every kind of day, newest first.
        val kcals = (if (under) listOf(600f, 1200f, 1100f, 900f, 800f, 500f) else listOf(1940f, 2150f, 2510f, 1700f, 2300f, 1100f)) + List(20) { listOf(1750f, 2450f, 1200f, 2300f, 1050f, 2150f, 900f, 1940f, 790f, 400f)[it % 10] }
        val history = History.summarise(kcals.mapIndexed { i, k -> e(today - i, k) }, emptyList(), emptyList(), t.kcal, { t.tdee })
        show(dark, scale) { ProgressScreen(me, t, emptyList(), history, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}) }
        assertEquals(0, rule.onAllNodesWithText("target to start", substring = true).fetchSemanticsNodes().size)
        rule.onNodeWithText("This month.", substring = true).assertExists()
        assertTrue(rule.onAllNodesWithText("Very little logged", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        fun says(words: String) = rule.onAllNodes(hasContentDescription(words, substring = true)).fetchSemanticsNodes().isNotEmpty()
        // Today says what's left, never that it's under.
        if (under) { assertTrue(says("1,190 left")); assertFalse(says("1,190 under your goal")) } else assertTrue(says("150 over your goal"))
        shot(name)
        // A whole month with every colour, whatever today's date is.
        if (under) { rule.onNode(hasContentDescription("Previous month")).performClick(); shot("${name}_month") }
    }
    @Test @Config(sdk = [34], qualifiers = "w411dp-h1700dp-xxhdpi") fun progressLight() = progress("red_progress", false)
    @Test @Config(sdk = [34], qualifiers = "w411dp-h1700dp-xxhdpi") fun progressDark() = progress("red_progress_dark", true)
    @Test @Config(sdk = [34], qualifiers = "w411dp-h1700dp-xxhdpi") fun progressLarge() = progress("red_progress_large", false, 2f)
    @Test @Config(sdk = [34], qualifiers = "w411dp-h1700dp-xxhdpi") fun underLight() = progress("blue_progress", false, under = true)
    @Test @Config(sdk = [34], qualifiers = "w411dp-h1700dp-xxhdpi") fun underDark() = progress("blue_progress_dark", true, under = true)

    private fun todayAt(kcal: Float, name: String, dark: Boolean, words: String) {
        show(dark) { TodayScreen(me, t, today, listOf(e(today, kcal)), 1250, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, {}, {}, {}) }
        rule.onNodeWithText(words, substring = true).assertExists()
        shot(name)
    }
    @Test fun todayBitOver() = todayAt(1940f, "red_today_1", false, "over your goal")
    @Test fun todayMore() = todayAt(2150f, "red_today_2", false, "over your goal")
    @Test fun todayEvenMore() = todayAt(2320f, "red_today_3_dark", true, "over your goal")
    @Test fun todayWayOver() = todayAt(2510f, "red_today_4", false, "kcal over")
    @Test fun todayWayOverDark() = todayAt(2510f, "red_today_4_dark", true, "kcal over")
}
