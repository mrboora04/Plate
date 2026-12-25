package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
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

/** Tapping a food row opens its amount over the list; Close goes back; logging is unchanged. */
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
        rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theAmountOpensOverTheListAndLogsIt() {
        open()
        rule.onNodeWithText("Banana").performClick()
        rule.waitForIdle()
        frame("amount_banana")
        rule.onNodeWithText("Add to snacks").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(banana.name, added?.first?.name)
        assertEquals(120f, added!!.second, 0.01f)
    }

    @Test fun closeReturnsToTheList() {
        open()
        rule.onNodeWithText("Banana").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Close").performClick()
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("Add to snacks").fetchSemanticsNodes().isEmpty())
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

    /** The grams can be typed; another size keeps how many there are. */
    @Test fun typedGramsAndSizes() {
        open()
        rule.onNodeWithText("Banana").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("2 bananas").performClick()
        rule.onNodeWithText("Large").performScrollTo().performClick()
        rule.waitForIdle()
        val large = Portions.picks(banana)!![2].each * 2
        rule.onNodeWithText("2 bananas · ${large.clean()} g").assertExists()
        rule.onNodeWithContentDescription("Amount in grams").performTextReplacement("200")
        rule.waitForIdle()
        rule.onNodeWithText("Add to snacks").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(200f, added!!.second, 0.01f)
    }
}
