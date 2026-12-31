package com.mrboora.plate

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.FoodRequest
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.ui.screens.ProfileScreen
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Profile → Your requests: tap one → a pop-up with its numbers and one action; confirming updates the row in place. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // As on a phone: without it, taps inside a sheet land in the wrong place.
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class RequestsPopupTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val skin = FoodItem("Banana Skin", brand = "Ingredients", kcal100 = 70f, protein100 = 1.3f, carbs100 = 18.7f, fat100 = 0.3f,
        servingG = 30f, servingLabel = "1 skin (medium)")
    private val profile = Profile(name = "V", sex = Sex.MALE, age = 27, heightCm = 175f, weightKg = 80f, goalWeightKg = 74f,
        activity = com.mrboora.plate.data.Activity.LIGHT, goal = com.mrboora.plate.data.Goal.LOSE, paceKgPerWeek = 0.5f)

    /** The rows sit in a sheet that slides up: wait until it stands still before tapping in it. */
    private fun settle() { rule.waitForIdle(); Thread.sleep(500); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }

    @Test fun addedRequestLogsFromItsPopupAndTheRowUpdates() {
        var list by mutableStateOf(listOf(
            FoodRequest(1, "", "banana skin", 1, true, addedAs = "Ingredients\tBanana Skin"),
            FoodRequest(2, "Osmow's", "mango lassi", 2, false),
        ))
        var logged: Pair<FoodRequest, FoodItem>? = null
        rule.setContent {
            PlateTheme {
                ProfileScreen(
                    profile, Nutrition.targets(profile), 80f, 80f, PaddingValues(), {}, {},
                    requests = list, requestFood = { r -> if (r.addedAs.isNotBlank()) skin else null },
                    onLogRequest = { r, f -> logged = r to f; list = list.map { if (it.id == r.id) it.copy(logged = true) else it } },
                )
            }
        }
        // Profile version 2: requests open from their row.
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Food requests"))
        rule.onNodeWithText("Food requests").performClick()
        settle()
        rule.onNodeWithText("Added ✓").performScrollTo()
        rule.onNodeWithText("Waiting").assertExists()
        // Tap the added one: its numbers and one action.
        rule.onNodeWithText("banana skin").performClick()
        settle()
        assertTrue(
            "No pop-up. On screen: " + rule.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().map { it.config.toString().take(80) },
            rule.onAllNodesWithText("KCAL", substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
        rule.onNodeWithText("Log it").performClick()
        rule.waitForIdle()
        // Logged one serving of the food it became; the pop-up closed; the row changed in place.
        assertEquals("Banana Skin", logged?.second?.name)
        assertTrue(rule.onAllNodesWithText("Log it").fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText("Logged ✓").assertExists()
    }

    private fun openAdded(r: FoodRequest) {
        rule.setContent { PlateTheme { ProfileScreen(profile, Nutrition.targets(profile), 80f, 80f, PaddingValues(), {}, {}, requests = listOf(r), requestFood = { null }) } }
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Food requests"))
        rule.onNodeWithText("Food requests").performClick(); settle()
        rule.onNodeWithText(r.label).performScrollTo().performClick(); settle()
    }
    private fun says(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** A menu item is never "make it yourself", even when its row can't be found. */
    @Test fun aMenuItemIsSearchedFor() {
        openAdded(FoodRequest(1, "Domino's", "Lava Cake Flight", 1, true, addedAs = "Domino's\tLava Cake Flight"))
        assertTrue(says("in Plate now. Search for")); assertTrue(!says("make it yourself"))
    }
    @Test fun aShakeIsMadeAtHome() {
        openAdded(FoodRequest(1, "", "banana shake", 1, true))
        assertTrue(says("make it yourself"))
    }

    @Test fun dismissingChangesNothing() {
        var logged = false
        rule.setContent {
            PlateTheme {
                ProfileScreen(
                    profile, Nutrition.targets(profile), 80f, 80f, PaddingValues(), {}, {},
                    requests = listOf(FoodRequest(1, "", "banana skin", 1, true, addedAs = "Ingredients\tBanana Skin")),
                    requestFood = { skin }, onLogRequest = { _, _ -> logged = true },
                )
            }
        }
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Food requests"))
        rule.onNodeWithText("Food requests").performClick()
        settle()
        rule.onNodeWithText("banana skin").performScrollTo().performClick()
        settle()
        // Back, pressed on the pop-up itself.
        rule.runOnUiThread { @Suppress("DEPRECATION") org.robolectric.shadows.ShadowDialog.getLatestDialog().onBackPressed() }
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("Log it").fetchSemanticsNodes().isEmpty())
        assertEquals(false, logged)
        rule.onNodeWithText("Added ✓").assertExists()
    }
}
