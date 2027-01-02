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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.mrboora.plate.data.DayStatus
import com.mrboora.plate.data.DaySummary
import com.mrboora.plate.data.FoodRequest
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Selfies
import com.mrboora.plate.data.Sex
import com.mrboora.plate.data.WeightEntry
import com.mrboora.plate.ui.components.SelfieSettings
import com.mrboora.plate.ui.screens.ForecastInput
import com.mrboora.plate.ui.screens.ProfilePhotos
import com.mrboora.plate.ui.screens.ProfileScreen
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.After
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

/** Profile version 2 (board ProfileV2): photos on top, one goal date, rows that open pop-ups. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ProfileV2Test {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now().toEpochDay()
    private val profile = Profile(
        name = "Asha Rao", sex = Sex.MALE, age = 27, heightCm = 178f, weightKg = 110f, goalWeightKg = 100f,
        activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 1f, waterGoalMl = 2500,
    )
    private val history = (1L..13L).map { DaySummary(today - it, if (it == 4L) 500f else 2100f, 0f, 0f, 0f, 0, null, emptyList(), DayStatus.ON_TARGET) }
    private val weights = listOf(WeightEntry(today - 21, 110.4f), WeightEntry(today - 10, 110f), WeightEntry(today, 109.5f))

    @After fun clean() = Selfies.deleteAll(app)

    private fun selfie(day: Long, color: Int) {
        val b = Bitmap.createBitmap(600, 750, Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(b)
        cv.drawColor(color)
        cv.drawCircle(300f, 300f, 150f, android.graphics.Paint().apply { this.color = 0xFF8A5A44.toInt() })
        Selfies.file(app, day).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    private var unlocks = 0
    private fun show(days: List<Long>, dark: Boolean = true, goal: Goal = Goal.LOSE, home: String = "CA", now: Float = 109.5f, kg: Float = 110f) {
        days.forEachIndexed { i, d -> selfie(d, if (i == 0) 0xFFB7A3D9.toInt() else 0xFFF3C6B4.toInt()) }
        val p = profile.copy(goal = goal, weightKg = kg)
        rule.setContent {
            var unlocked by androidx.compose.runtime.remember { mutableStateOf(false) }
            var extra by androidx.compose.runtime.remember { mutableStateOf("") }
            var said by androidx.compose.runtime.remember { mutableStateOf(mapOf<Long, com.mrboora.plate.data.DayAnswers.Answer>()) }
            var avoid by androidx.compose.runtime.remember { mutableStateOf(setOf<String>()) }
            PlateTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    ProfileScreen(
                        p, Nutrition.targets(p), now, 110.4f, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {},
                        photos = ProfilePhotos(days, 0, unlocked, false) { unlocks++; unlocked = true },
                        selfieSettings = { SelfieSettings(days.size, false, true, false, 9, {}, { _, _ -> }, {}) },
                        forecast = ForecastInput(emptyList(), 0, emptyList(), weights, today, history = history.map { it.copy(answer = said[it.day]) }, onAnswer = { d, a -> said = said + (d to a) }),
                        country = home, phoneCountry = home, extraCountry = extra, onExtraCountry = { extra = it },
                        avoid = avoid, onAvoid = { avoid = it }, onCleanInstallers = {},
                        requests = listOf(FoodRequest(1, "Osmow's", "mango lassi", 2, false)),
                    )
                }
            }
        }
        settle()
    }

    private fun settle() { rule.waitForIdle(); Thread.sleep(500); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
    private fun save(name: String) { settle(); saveNow(name) }
    private fun saveNow(name: String) {
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun list() = rule.onAllNodes(hasScrollToNodeAction()).onFirst()
    private fun openRow(text: String) { list().performScrollToNode(hasText(text)); rule.onNodeWithText(text).performClick(); settle() }
    private fun gone(text: String) = assertTrue(rule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty())

    /** Blurred until tapped, then hidden again by a second tap. */
    @Test fun photosStayBlurredUntilTapped() {
        show(listOf(today - 9, today))
        save("profile_v2")
        rule.onNodeWithText("Tap to see").assertExists()
        rule.onNodeWithContentDescription("Your first and latest photos").performClick()
        settle()
        gone("Tap to see")
        assertEquals(1, unlocks)
        val secure = android.view.WindowManager.LayoutParams.FLAG_SECURE
        assertEquals(secure, rule.activity.window.attributes.flags and secure)
        save("profile_v2_shown")
        rule.onNodeWithContentDescription("Your first and latest photos").performClick()
        settle()
        rule.onNodeWithText("Tap to see").assertExists()
        assertEquals(0, rule.activity.window.attributes.flags and secure)
    }

    @Test fun onePhotoStandsAlone() { show(listOf(today - 3), goal = Goal.GAIN); rule.onNodeWithContentDescription("Your first photo").assertExists(); save("profile_v2_one_photo") }
    @Test fun noPhotosLight() { show(emptyList(), dark = false); gone("Tap to see"); save("profile_v2_no_photos_light") }
    @Test fun inLargeText() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); show(listOf(today - 9, today)); save("profile_v2_large_text") }

    @Test fun theRest() {
        show(listOf(today - 9, today))
        list().performScrollToNode(hasText("Where food data comes from"))
        save("profile_v2_bottom")
    }

    /** The goal card and the pop-up say one date; counting the half-logged day changes both. */
    @Test fun forecastPopup() {
        show(listOf(today - 9, today))
        openRow("See how ›")
        rule.onNodeWithText("You eat, on average").assertExists()
        save("profile_v2_forecast")
        rule.onNodeWithText("Show the math").performScrollTo().performClick()
        settle()
        rule.onNodeWithText("The average of 12 days", substring = true).assertExists()
        rule.onNodeWithText("Yes, that’s all").performScrollTo().performClick()
        settle()
        rule.onNodeWithText("The average of 13 days", substring = true).assertExists()
        rule.onNodeWithText("is counted.", substring = true).assertExists()
        save("profile_v2_forecast_math")
    }

    @Test fun targetPopup() { show(listOf(today)); openRow("Daily target"); rule.onNodeWithText("Your target").assertExists(); save("profile_v2_target") }
    /** 70 kg and 1 kg a week would ask for less than Plate gives, so the line says that, not the pace. */
    @Test fun targetPopupAtTheLowest() {
        show(listOf(today), kg = 70f); openRow("Daily target")
        rule.onNodeWithText("1,500 is the lowest Plate will set.").assertExists()
        save("profile_v2_target_lowest")
    }
    @Test fun selfiesPopup() { show(listOf(today - 9, today)); openRow("Selfies"); rule.onNodeWithText("Compare two days").assertExists(); save("profile_v2_selfies") }
    @Test fun foodsPopup() {
        show(listOf(today)); openRow("Your foods")
        rule.onNodeWithText("+ United States").assertExists()
        save("profile_v2_foods_pick")
        rule.onNodeWithText("+ India").performClick(); settle()
        rule.onNodeWithText("+ Haryana foods").assertExists()
        rule.onNodeWithContentDescription("Remove India").assertExists()
        save("profile_v2_foods")
    }
    /** No country from the phone: Canada comes as the added one, and there's no country of one's own to show. */
    @Test fun foodsPopupWithoutACountry() {
        show(listOf(today), home = ""); openRow("Your foods")
        rule.onNodeWithText("+ Canada").assertExists()
        save("profile_v2_foods_no_country")
    }
    @Test fun ringWhenGaining() { show(listOf(today - 9, today), goal = Goal.GAIN); rule.onNodeWithText("100%").assertExists(); save("profile_v2_gain") }
    @Test fun ringWhenStaying() { show(listOf(today - 9, today), goal = Goal.MAINTAIN); rule.onNodeWithText("9.5 kg above it now").assertExists(); save("profile_v2_maintain") }
    @Test fun goalReached() { show(listOf(today - 9, today), dark = false, now = 99.5f); rule.onNodeWithText("100%").assertExists(); save("profile_v2_reached") }
    @Test fun unitsPopup() { show(listOf(today)); openRow("Units"); rule.onNodeWithText("Body weight").assertExists(); save("profile_v2_units") }
    /** The old address answered 404 once the repository was renamed (Profile audit, Dec 28). */
    @Test fun sharedLinkIsTheLiveSite() = assertEquals("https://mrboora04.github.io/Plate/", com.mrboora.plate.ui.screens.SITE_URL)
    @Test fun numbersPopup() { show(listOf(today)); openRow("BMI"); rule.onNodeWithText("Since then").assertExists(); rule.onNodeWithText("Weight now").assertDoesNotExist(); save("profile_v2_numbers") }
    @Test fun moreAsksBeforeErasing() {
        show(listOf(today)); openRow("Share, tidy up or erase"); save("profile_v2_more")
        rule.onNodeWithText("Erase all data").performClick(); settle()
        rule.onNodeWithText("Erase everything?").assertExists()
    }
    @Test fun dontEatPopup() {
        show(listOf(today)); openRow("Foods I don't eat")
        rule.onNodeWithText("No beef").performClick(); settle()
        save("profile_v2_dont_eat")
        rule.onNodeWithContentDescription("Close").performClick()
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(600)
        saveNow("profile_v2_row_changed")
        settle()
        assertTrue(rule.onAllNodesWithText("No beef").fetchSemanticsNodes().size == 1)
    }
}
