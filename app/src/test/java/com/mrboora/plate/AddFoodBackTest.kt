package com.mrboora.plate

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.Meal
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Back out of a food group or restaurant shelf on Add food. Used to crash (NullPointerException in
 * AddFood.kt) when Back cleared the shelf while the shelf list was still on screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AddFoodBackTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var leftScreen = 0

    private fun open() {
        rule.setContent {
            PlateTheme {
                AddFoodScreen(
                    Meal.SNACK, "Today", listOf(FoodCatalog.foods.first { it.name == "Banana" }),
                    { emptyList() }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
                    { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, { leftScreen++ },
                )
            }
        }
    }

    private fun systemBack() = rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }

    private fun frames(n: Int) = repeat(n) { rule.mainClock.advanceTimeByFrame() }

    private fun listIsBack() =
        rule.onAllNodesWithText("Add something new", substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun systemBackOutOfAFoodGroupFrameByFrame() {
        open()
        rule.onNodeWithText("Browse foods").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Drinks").performClick()
        rule.waitForIdle()
        // Step through every frame after Back, where the stale shelf list used to be laid out.
        rule.mainClock.autoAdvance = false
        systemBack()
        frames(40)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertTrue(listIsBack())
        assertEquals(0, leftScreen)
    }

    @Test fun backArrowOutOfRestaurantsAndAChain() {
        open()
        rule.onNodeWithText("Restaurants").performClick()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription("Back").performClick()
        frames(40)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertTrue(listIsBack())
        assertEquals(0, leftScreen)
    }

    @Test fun backPressedTwiceQuicklyLeavesTheScreenOnce() {
        open()
        rule.onNodeWithText("Browse foods").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Drinks").performClick()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        systemBack()
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithContentDescription("Back").performClick()
        frames(40)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(1, leftScreen)
    }
}
