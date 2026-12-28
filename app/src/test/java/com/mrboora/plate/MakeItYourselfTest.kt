package com.mrboora.plate

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Mix
import com.mrboora.plate.data.MixParser
import com.mrboora.plate.data.Templates
import com.mrboora.plate.ui.screens.AddFoodScreen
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

/** The builders behind "Make it yourself" (design's audit, Dec 28). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class MakeItYourselfTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val cnf by lazy { CanadianFoods(ApplicationProvider.getApplicationContext()) }
    private val foods: Map<String, FoodItem> by lazy {
        val names = (Mix.ALL_FRUITS + Mix.EXTRAS + Mix.ALL_BASES + Mix.TOPPINGS).map { it.second } + Mix.CRUST_FOODS + Templates.foodNames
        names.mapNotNull { n -> (cnf.byName(n) ?: FoodCatalog.foods.firstOrNull { it.name == n })?.let { n to it } }.toMap() + (Mix.WATER to Mix.water)
    }
    private fun read(text: String) = MixParser.parse(text, foods, search = { cnf.search(it, 1).firstOrNull() })
    private val saved = mutableListOf<FoodItem>()

    @androidx.compose.runtime.Composable
    private fun AddFood(query: String = "") = PlateTheme(dark = false) {
        Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
            AddFoodScreen(
                Meal.SNACK, "Today", emptyList(),
                { emptyList() }, { Result.success(emptyList()) }, { Result.success(null) },
                { emptyList() }, { emptyList() }, { emptyList() }, { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, {},
                mixIngredients = { foods }, onSaveMix = { f, _ -> saved += f }, parseMix = ::read, startQuery = query,
            )
        }
    }
    private fun settle() { rule.mainClock.advanceTimeBy(800); rule.waitForIdle() }
    private fun count(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size
    private fun waitFor(text: String) = rule.waitUntil(20_000) { count(text) > 0 }
    private fun open(tile: String, title: String) {
        rule.onNodeWithText("Make it yourself").performScrollTo().performClick(); settle()
        rule.onAllNodesWithText(tile).onFirst().performClick(); waitFor(title); settle()
    }

    /** Chai came back as a shake with a banana in it when Android rebuilt the screen. */
    @Test fun aRebuiltScreenNeverOpensAnotherBuilder() {
        val again = StateRestorationTester(rule)
        again.setContent { AddFood() }
        open("Chai", "CHAI & COFFEE")
        again.emulateSavedInstanceStateRestore(); settle()
        assertEquals("a shake nobody asked for", 0, count("SHAKE BUILDER"))
    }
}
