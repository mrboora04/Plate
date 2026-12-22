package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.FoodRequest
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MealIdeas
import com.mrboora.plate.data.Mix
import com.mrboora.plate.data.MixParser
import com.mrboora.plate.data.Templates
import com.mrboora.plate.ui.components.FoodKind
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.screens.ScanFailedCard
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

/** Board ThreeWays: a food that isn't in the list is made at home, has a label, or is asked for. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ThreeWaysTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val cnf = CanadianFoods(androidx.test.core.app.ApplicationProvider.getApplicationContext())
    private val foods: Map<String, FoodItem> = run {
        val names = (Mix.FRUITS + Mix.EXTRAS + Mix.BASES + Mix.TOPPINGS).map { it.second } + Mix.CRUST_FOODS + Templates.foodNames
        names.mapNotNull { n -> (cnf.byName(n) ?: FoodCatalog.foods.firstOrNull { it.name == n })?.let { n to it } }.toMap() + (Mix.WATER to Mix.water)
    }

    private fun show(dark: Boolean, content: @Composable () -> Unit) {
        rule.setContent { PlateTheme(dark = dark) { Box(Modifier.fillMaxSize().background(Plate.colors.ground)) { content() } } }
        rule.waitForIdle()
    }

    private fun search(text: String, dark: Boolean = false) = show(dark) {
        AddFoodScreen(
            Meal.LUNCH, "Today", emptyList(),
            { emptyList() }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
            { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, {},
            mixIngredients = { foods }, parseMix = { MixParser.parse(it, foods, { q -> cnf.search(q, 1).firstOrNull() }) }, startQuery = text,
        )
    }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(600)
        rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(text: String) =
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun meal(dark: Boolean) {
        search("rice with chicken breast and aloo and gajar", dark)
        waitFor("Is this what's in it?")
        shot("ways_meal" + if (dark) "_dark" else "")
        rule.onNodeWithText("Make it with 5 things").assertExists()
        rule.onNodeWithText("Has a label").assertExists()
        // Untick one: it isn't in the dish that opens.
        rule.onNodeWithText("Gajar (carrot)").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Make it with 4 things").performClick()
        waitFor("HOME-COOKED DISH")
        shot("ways_meal_builder_no_carrot" + if (dark) "_dark" else "")
        assertTrue(rule.onAllNodesWithText("SHAKE BUILDER").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithText("Gajar (carrot):", substring = true).fetchSemanticsNodes().isEmpty())
    }
    @Test fun aHomeMealIsAListToTick() = meal(false)
    @Test fun aHomeMealIsAListToTickDark() = meal(true)

    /** Every ticked thing arrives in the builder. */
    @Test fun allFiveTickedThingsArriveInTheBuilder() {
        search("rice with chicken breast and aloo and gajar", dark = true)
        waitFor("Make it with 5 things")
        rule.onNodeWithText("Make it with 5 things").performClick()
        waitFor("HOME-COOKED DISH")
        shot("ways_meal_builder_all_dark")
        listOf("Rice:", "Chicken breast (chicken):", "Aloo (potato):", "Gajar (carrot):", "Oil:").forEach {
            assertEquals(it, 1, rule.onAllNodesWithText(it, substring = true).fetchSemanticsNodes().size)
        }
    }

    @Test fun nothingFoundShowsTheThreeWays() {
        search("kachri chutney", dark = true)
        waitFor("Not in Plate yet")
        shot("ways_nothing_dark")
        listOf("Made at home", "Has a label", "From a restaurant or shop", "Search packaged foods online").forEach { rule.onNodeWithText(it).assertExists() }
    }

    @Test fun anUnknownBarcode() {
        var asked = false
        show(true) {
            Column(Modifier.padding(16.dp)) {
                ScanFailedCard("627386006206. Copy the label once and it's saved for next time.", "627386006206", {}, {}, { asked = true }, {})
            }
        }
        shot("ways_barcode_dark")
        rule.onNodeWithText("No label on it").performClick()
        assertTrue(asked)
    }

    @Test fun favouritesShowTheirKind() {
        fun kind(name: String) = FoodKind.of(
            MealIdeas.Part(FoodItem(name, kcal100 = 100f, protein100 = 1f, carbs100 = 1f, fat100 = 1f, servingG = 100f, servingLabel = "1"), 100f).let {
                MealIdeas.Idea(name, MealIdeas.Kind.USUAL, listOf(it), listOf(it), true, "")
            },
        )
        assertEquals(
            listOf(FoodKind.BOWL, FoodKind.ROTI, FoodKind.CUP, FoodKind.FRUIT, FoodKind.ROTI, FoodKind.BOWL),
            listOf("Moong Dal", "Roti / chapati", "Masala chai", "Banana", "Banana bread", "Apple pie").map(::kind),
        )
    }

    @Test fun builderSearchPutsCookedFirst() {
        val found = CanadianFoods.cookedFirst(cnf.search("potato", 60), "potato", cnf::groupOf)
        assertTrue(found.first().name, Regex("boiled|cooked|baked").containsMatchIn(found.first().name.lowercase()))
        assertEquals("Banana, raw", CanadianFoods.cookedFirst(cnf.search("banana", 60), "banana", cnf::groupOf).first().name)
    }
}
