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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MissedWords
import com.mrboora.plate.data.MissedWords.Word
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.screens.MissedList
import com.mrboora.plate.ui.screens.ProfileScreen
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import java.io.File
import org.junit.After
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

/** "Words Plate missed" (board WordsMissed, Boora's OK Jan 2). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1100dp-xxhdpi")
class MissedWordsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val now = System.currentTimeMillis()
    private val day = 24 * 3_600_000L
    private val four = listOf(
        Word("kadhi pakode wali", 1, false, now), Word("gobhi manchurian dry", 3, false, now),
        Word("toast", 1, true, now - day), Word("amrood chutney", 1, false, now - 4 * day),
    )
    @After fun clean() { app.getSharedPreferences(MissedWords.PREFS, Context.MODE_PRIVATE).edit().clear().commit() }

    @Test fun keptCountedAndCut() {
        var w = MissedWords.with(emptyList(), listOf("amrood chutney", "ab", "me@home.com", "x".repeat(60), "42"), false, now)
        assertEquals(listOf("amrood chutney"), w.map { it.typed })
        // Coming straight back isn't a second miss; an hour later is.
        w = MissedWords.with(w, listOf("Amrood  Chutney"), false, now + 60_000); assertEquals(1, w.single().times)
        w = MissedWords.with(w, listOf("toast"), true, now + 1); w = MissedWords.with(w, listOf("amrood chutney"), false, now + day)
        assertEquals(listOf("amrood chutney", "toast"), w.map { it.typed }); assertEquals(2, w[0].times); assertTrue(w[1].none)
        MissedWords.save(app, w); assertEquals(w, MissedWords.load(app))
        val many = (1..60).fold(emptyList<Word>()) { all, i -> MissedWords.with(all, listOf("food number $i"), false, now + i) }
        assertEquals(50, many.size); assertEquals("food number 60", many[0].typed)
        assertEquals("Plate couldn't find these:\n\namrood chutney\ntoast", MissedWords.email(w))
    }

    // ---- Noted on leaving Add food ----

    private val noted = mutableListOf<Pair<List<String>, Boolean>>()
    private var open by mutableStateOf(true)
    private fun add(text: String, found: List<FoodItem> = emptyList()) {
        rule.setContent {
            PlateTheme {
                if (open) AddFoodScreen(
                    Meal.LUNCH, "Today", emptyList(), { found }, { Result.success(emptyList()) }, { Result.success(null) },
                    { emptyList() }, { emptyList() }, { emptyList() }, { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, {},
                    startQuery = text, onMissed = { w, none -> noted += w to none },
                )
            }
        }
    }
    private fun leaveAfter(ms: Long) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle(); open = false; rule.waitForIdle() }

    @Test fun notFoundIsNotedOnLeaving() { add("2 amrood chutney"); leaveAfter(4000); assertEquals(listOf(listOf("amrood chutney") to false), noted) }
    @Test fun halfTypedIsNot() {
        rule.mainClock.autoAdvance = false
        add("amrood chut"); rule.mainClock.advanceTimeBy(600); open = false; rule.mainClock.advanceTimeBy(200)
        assertTrue("$noted", noted.isEmpty())
    }
    @Test fun foundIsNot() { add("amrood chutney", listOf(FoodItem("Amrood chutney", "", 90f, 1f, 20f, 1f))); leaveAfter(4000); assertTrue("$noted", noted.isEmpty()) }

    // ---- The pop-up ----

    private var words by mutableStateOf(four)
    private val said = mutableListOf<Pair<String, List<Word>?>>()
    private var mailed: List<Word>? = null
    private val who = Profile(
        name = "Asha Rao", sex = Sex.FEMALE, age = 30, heightCm = 165f, weightKg = 68f, goalWeightKg = 60f,
        activity = Activity.LIGHT, goal = Goal.LOSE, paceKgPerWeek = 0.5f, waterGoalMl = 2500,
    )
    private fun profile(dark: Boolean = false) = rule.setContent {
        PlateTheme(dark = dark) {
            Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                ProfileScreen(
                    who, Nutrition.targets(who), 68f, 68f, PaddingValues(), {}, {},
                    missed = MissedList(words, { words = it }, { mailed = it; true }) { t, u -> said += t to u },
                )
            }
        }
    }
    private fun settle() { rule.waitForIdle(); Thread.sleep(600); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
    private fun shot(name: String) {
        settle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun tap(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); settle() }
    private fun count(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size
    private fun openList() { rule.onNode(androidx.compose.ui.test.hasScrollToNodeAction()).performScrollToNode(androidx.compose.ui.test.hasText("Words Plate missed")); tap("Words Plate missed") }

    @Test fun listSendAndKeep() {
        profile(); openList(); shot("missed_list")
        assertEquals(1, count("You tapped “None of these”, yesterday")); assertEquals(1, count("Not found, 3 times"))
        rule.onNodeWithContentDescription("Remove toast").performClick(); rule.waitForIdle()
        assertEquals(3, words.size); tap("Undo"); assertEquals(four, words)
        tap("Send these 4"); shot("missed_send")
        tap("Write the email"); assertEquals(four, mailed)
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED); rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle(); shot("missed_sent")
        tap("Not yet, keep them"); assertEquals(four, words)
        tap("Clear the list"); assertTrue(words.isEmpty()); assertEquals("List cleared" to four, said.single())
        assertEquals("the row goes with the list", 0, count("Words Plate missed"))
    }
    @Test fun dark() { profile(dark = true); openList(); shot("missed_list_dark"); tap("Send these 4"); shot("missed_send_dark") }
    @Test fun largeText() { RuntimeEnvironment.setFontScale(1.5f); profile(); openList(); shot("missed_list_large"); tap("Send these 4"); shot("missed_send_large") }
    @Test fun nothingMissedNoRow() { words = emptyList(); profile(); assertFalse(count("Words Plate missed") > 0) }
}
