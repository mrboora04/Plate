package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.History
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MissedDays
import com.mrboora.plate.data.NutrientGoals
import com.mrboora.plate.data.NutrientsDay
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.data.WeightEntry
import com.mrboora.plate.ui.screens.ForecastInput
import com.mrboora.plate.ui.screens.ProgressNutrients
import com.mrboora.plate.ui.screens.ProgressScreen
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The calendar card's three slides (board NutriClear): one height, and months that start at the same spot. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1100dp-xxhdpi")
class ProgressSlidesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.now().toEpochDay()
    private val profile = Profile(
        name = "Asha Rao", sex = Sex.MALE, age = 27, heightCm = 178f, weightKg = 110f, goalWeightKg = 100f,
        activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 1f, waterGoalMl = 2500,
    )
    private val targets = Nutrition.targets(profile)
    private val weights = listOf(WeightEntry(today - 21, 110.4f), WeightEntry(today, 109.5f))
    private val goals = NutrientGoals.forPerson(File("src/main/assets/dri_targets.csv").readLines().asSequence().let { NutrientGoals.parse(it) }, Sex.MALE, 27, targets.kcal)

    private val entries = (0L..220L).filter { it != 5L }.map { back ->
        val good = back % 3 == 0L
        FoodEntry(
            day = today - back, meal = Meal.LUNCH, name = "Dal and rice", brand = "", grams = 400f,
            kcal = if (back % 7 == 2L) 2700f else 1900f, protein = 60f, carbs = 200f, fat = 40f, unit = if (back == 4L) MissedDays.UNIT else "g",
            micros = if (back == 6L) "" else "vitD=${if (good) 16 else 2};calcium=${if (back % 2 == 0L) 1100 else 600};iron=${if (good) 7 else 9};fibre=${if (good) 40 else 20}",
        )
    }
    private val history = History.summarise(entries, emptyList(), weights, targets.kcal)

    /** Off in most tests: a dialog with a text field never goes idle here. */
    private var openBox = false
    private var adds = 0
    private val check = com.mrboora.plate.data.BodyCheck.Result(com.mrboora.plate.data.BodyCheck.Outcome.NOT_YET, weeks = 1, mostDaysLogged = true, weeksNeeded = 7, weighIns = 1, weighInsNeeded = 2)

    private fun show(dark: Boolean = false) = rule.setContent {
        PlateTheme(dark = dark) {
            Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                ProgressScreen(
                    profile, targets, weights, history, PaddingValues(top = 24.dp), {}, {},
                    logScaleSays = com.mrboora.plate.ui.screens.logScaleSays(check),
                    logScale = { add -> com.mrboora.plate.ui.screens.LogScaleCard(check, profile, 109.5f, 1f, today, {}, { adds++; if (openBox) add() }) },
                    slides = ProgressNutrients(goals, ForecastInput(emptyList(), 0, emptyList(), weights, today, { _, _, _ -> }, {}, history = history)) { from, to ->
                        NutrientsDay.days(entries.filter { it.day in from..to })
                    },
                )
            }
        }
    }

    private fun save(name: String) {
        rule.waitForIdle(); Thread.sleep(300); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { capture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun walk(name: String) {
        save("${name}_calendar")
        // The weight card under it doesn't move from slide to slide.
        val below = rule.onNodeWithText("Log today’s weight", useUnmergedTree = true)
        val before = runCatching { below.getUnclippedBoundsInRoot().top }.getOrNull()
        rule.onNodeWithText("Nutrients").performClick()
        save("${name}_nutrients")
        rule.onNodeWithText("Last 7 days ›").performClick()
        save("${name}_week")
        assertEquals(before, runCatching { below.getUnclippedBoundsInRoot().top }.getOrNull())
    }

    @Test fun light() { show(); walk("progress_slides") }
    @Test fun dark() { show(dark = true); walk("progress_slides_dark") }
    /** Your log vs your scale: a row on the weight card that opens a pop-up. */
    @Test @Config(qualifiers = "w411dp-h1500dp-xxhdpi") fun logVsScale() {
        show()
        rule.waitForIdle()
        save("progress_two")
        rule.onNodeWithText("1 of 8 weeks ›", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("7 more weeks of logs").assertExists()
        // The pop-up's button opens the weight box.
        rule.onNodeWithText("Add today's weight").performClick()
        rule.waitForIdle()
        assertEquals(1, adds)
    }
    /** TEMP: does the weight box also never go idle when opened the old way? */
    @Test fun zzOldBox() {
        show()
        rule.waitForIdle()
        val r = runCatching { rule.onNodeWithText("Log today’s weight", useUnmergedTree = true).performClick(); rule.waitForIdle() }
        File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review/zz_old_box_${if (r.isSuccess) "ok" else r.exceptionOrNull()!!.javaClass.simpleName}.png").apply { parentFile!!.mkdirs() }.writeBytes(byteArrayOf(1))
    }
    @Test @Config(qualifiers = "w411dp-h1500dp-xxhdpi") fun logVsScaleDark() { show(dark = true); save("progress_two_dark") }

    /** A month that needs six rows fits the same card. */
    @Test fun sixRowMonth() {
        show()
        rule.waitForIdle()
        var m = java.time.YearMonth.now()
        while (m.atDay(1).dayOfWeek.value % 7 + m.lengthOfMonth() <= 35) {
            m = m.minusMonths(1)
            rule.onAllNodesWithContentDescription("Previous month")[0].performClick()
            rule.waitForIdle()
        }
        save("progress_slides_six_rows")
    }
    @Test @Config(qualifiers = "w411dp-h1500dp-xxhdpi") fun largeText() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f); show(); walk("progress_slides_large")
    }
}
