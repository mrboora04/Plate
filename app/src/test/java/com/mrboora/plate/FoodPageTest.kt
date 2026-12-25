package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Portions
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.screens.clean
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

/** Tapping a food row grows it into the food page; Back returns to the list; logging is unchanged. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class FoodPageTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val banana = FoodCatalog.foods.first { it.name == "Banana" }
    private var added: Pair<FoodItem, Float>? = null

    private fun open() {
        rule.setContent {
            PlateTheme {
                AddFoodScreen(
                    Meal.SNACK, "Today", listOf(banana),
                    { emptyList() }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
                    { null }, { _, _, _ -> }, {}, {}, { f, g -> added = f to g }, {},
                )
            }
        }
    }

    private fun frame(name: String) {
        val bmp = capture(rule.activity)
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun rowGrowsIntoThePageAndLoggingIsUnchanged() {
        open()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Banana").performClick()
        // Halfway through the 300 ms: the row is on its way to becoming the page.
        rule.mainClock.advanceTimeBy(150)
        frame("food_page_mid")
        rule.mainClock.advanceTimeBy(400)
        frame("food_page_open")
        rule.mainClock.autoAdvance = true
        // The page has the amount and the same Add button; adding logs exactly as before.
        rule.onNodeWithText("Add to", substring = true).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(banana.name, added?.first?.name)
        assertTrue((added?.second ?: 0f) > 0f)
    }

    @Test fun backReturnsToTheList() {
        open()
        rule.onNodeWithText("Banana").performClick()
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("Add to", substring = true).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        // The list is back (the search box), and nothing was logged.
        assertTrue(rule.onAllNodesWithText("Yours · ", substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty())
        assertEquals(null, added)
    }

    /** The + on a row adds exactly what the row shows (a tablespoon of peanut butter, not the 270 g "cup" serving). */
    @Test fun plusAddsTheAmountTheRowShows() {
        val pb = FoodItem("Peanut butter, reduced sugar", kcal100 = 650f, protein100 = 25f, carbs100 = 20f, fat100 = 50f, servingG = 270f, servingLabel = "250 ml")
        rule.setContent {
            PlateTheme {
                AddFoodScreen(
                    Meal.SNACK, "Today", listOf(pb),
                    { emptyList() }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
                    { null }, { _, _, _ -> }, {}, {}, { f, g -> added = f to g }, {},
                )
            }
        }
        rule.onNodeWithContentDescription("Add Peanut butter, reduced sugar").performClick()
        rule.waitForIdle()
        assertEquals(com.mrboora.plate.data.Portions.usual(pb).second, added!!.second, 0.01f)
        assertTrue(added!!.second < 30f)
    }

    /** Typed grams are what's logged; a size picked after them starts from one of that size. */
    @Test fun typedGramsAreWhatIsLogged() {
        open()
        rule.onNodeWithText("Banana").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Exact amount").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Exact amount in grams").performTextReplacement("200")
        rule.waitForIdle()
        rule.onNodeWithText("200 g").assertExists()
        rule.onNodeWithText("Large").performClick()
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("1 × large").fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithText("Exact amount").performClick()
        rule.onNodeWithContentDescription("Exact amount in grams").performTextReplacement("200")
        rule.onNodeWithText("Add to", substring = true).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(200f, added!!.second, 0.01f)
    }
}
