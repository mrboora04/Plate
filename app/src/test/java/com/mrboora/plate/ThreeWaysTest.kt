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
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
        val names = (Mix.ALL_FRUITS + Mix.EXTRAS + Mix.ALL_BASES + Mix.TOPPINGS).map { it.second } + Mix.CRUST_FOODS + Templates.foodNames
        names.mapNotNull { n -> (cnf.byName(n) ?: FoodCatalog.foods.firstOrNull { it.name == n })?.let { n to it } }.toMap() + (Mix.WATER to Mix.water)
    }

    private fun show(dark: Boolean, content: @Composable () -> Unit) {
        rule.setContent { PlateTheme(dark = dark) { Box(Modifier.fillMaxSize().background(Plate.colors.ground)) { content() } } }
        rule.waitForIdle()
    }

    private var saved: FoodItem? = null

    private fun search(text: String, dark: Boolean = false, mine: List<FoodItem> = emptyList()) = show(dark) {
        AddFoodScreen(
            Meal.LUNCH, "Today", emptyList(),
            { emptyList() }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
            { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, {},
            mixIngredients = { foods }, onSaveMix = { f, _ -> saved = f }, searchIngredients = { cnf.search(it, 12) }, parseMix = { MixParser.parse(it, foods, { q -> cnf.search(q, 1).firstOrNull() }) }, startQuery = text,
            targets = com.mrboora.plate.data.Targets(2000, 115, 227, 59, 1500, 2000),
            searchMine = { mine },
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

    private fun openMeal(dark: Boolean, card: String = if (dark) "_dark" else "") {
        search("rice with chicken breast and aloo and gajar", dark)
        waitFor("Homemade")
        rule.onNodeWithText("\u2248626", substring = true).assertExists()
        shot("v2_card$card")
        rule.onNodeWithText("Homemade", substring = true).performClick()
        waitFor("So far")
    }

    private fun meal(dark: Boolean) {
        openMeal(dark)
        shot("v2_meal" + if (dark) "_dark" else "")
        listOf("Rice", "Chicken breast", "Aloo", "Oil", "Gajar").forEach {
            rule.onNodeWithText(it).assertExists()
        }
        // On the card in search and on the meal itself.
        assertEquals(2, rule.onAllNodesWithText("\u2248626").fetchSemanticsNodes().size)
    }
    private fun madeByYou(dark: Boolean) {
        val shakes = listOf(
            FoodItem("Banana shake", kcal100 = 83f, protein100 = 3f, carbs100 = 13.5f, fat100 = 2.3f, servingG = 400f, servingLabel = "1 glass", source = FoodItem.Source.CUSTOM),
            FoodItem("Banana peanut shake", kcal100 = 118f, protein100 = 4.8f, carbs100 = 14.5f, fat100 = 5f, servingG = 400f, servingLabel = "1 glass", source = FoodItem.Source.CUSTOM),
            FoodItem("Mango banana shake", kcal100 = 86f, protein100 = 2.8f, carbs100 = 15f, fat100 = 2f, servingG = 400f, servingLabel = "1 glass", source = FoodItem.Source.CUSTOM),
            FoodItem("Banana oats shake", kcal100 = 105f, protein100 = 4f, carbs100 = 17.5f, fat100 = 2.5f, servingG = 400f, servingLabel = "1 glass", source = FoodItem.Source.CUSTOM)
        )
        search("banana shake", dark, shakes)
        waitFor("Banana peanut shake")
        shot("meal_cards" + if (dark) "_dark" else "")
    }
    @Test fun yourOwnMealsSitSideBySide() = madeByYou(false)
    @Test fun yourOwnMealsSitSideBySideDark() = madeByYou(true)

    @Test fun aHomeMealIsOneScreen() = meal(false)
    @Test fun aHomeMealIsOneScreenDark() = meal(true)

    /** Taking a food to 0 g leaves it out of the dish that is logged. */
    @Test fun aFoodAtZeroIsLeftOut() {
        openMeal(dark = true)
        while (rule.onAllNodesWithContentDescription("Less Gajar").fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithContentDescription("Less Gajar").performClick(); rule.waitForIdle()
        }
        rule.onNodeWithText("Gajar").assertExists()
        shot("v2_meal_left_out_dark")
        rule.onNodeWithText("Add to lunch").performClick()
        rule.waitForIdle()
        assertEquals("Rice, chicken breast & aloo", saved!!.name)
    }

    /** As typed, everything on the list is logged at the total shown. */
    @Test fun addingLogsTheWholePlate() {
        openMeal(dark = false)
        rule.onNodeWithText("Add to lunch").performClick()
        rule.waitForIdle()
        assertEquals(626f, saved!!.kcal100, 1f)
        assertEquals("Rice, chicken breast, aloo & gajar", saved!!.name)
    }

    /** Very large text: the page scrolls as one, and the button can still be reached. */
    @Test fun aHomeMealInLargeText() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        openMeal(dark = false, card = "_large_text")
        shot("v2_meal_large_text")
        rule.onNodeWithText("Add to lunch").performScrollTo().assertIsDisplayed()
        shot("v2_meal_large_text_end")
    }

    /**
     * A pop-up with a text field never settles in Robolectric, so the test rule can't wait for it:
     * run a fixed amount of work, then draw what's there.
     */
    private fun shotOfTextPopup(name: String) {
        val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        repeat(20) {
            rule.mainClock.advanceTimeBy(50)
            repeat(20) { looper.runOneTask() }
        }
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A usual food that wasn't typed is one tap away, at its usual amount. */
    @Test fun addAUsualFoodToTheMeal() {
        openMeal(dark = false)
        rule.onNodeWithText("Curd").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("More Curd").assertExists()
        rule.onNodeWithText("Add to lunch").performClick()
        rule.waitForIdle()
        assertEquals("Rice, chicken breast, aloo, gajar & curd", saved!!.name)
    }

    @Test fun askUsToAddIt() {
        search("kachri chutney")
        waitFor("Not in Plate yet")
        rule.onNodeWithText("Restaurant or shop").performClick()
        shotOfTextPopup("v2_request")
    }

    @Test fun aMealMadeBeforeIsFoundHoweverItsWorded() {
        val parse = { text: String -> MixParser.parse(text, foods, { q -> cnf.search(q, 1).firstOrNull() }) }
        fun saved(name: String) = com.mrboora.plate.data.SavedFood(name, name, "", 100f, 3f, 15f, 4f, 250f, true, 1)
        val before = saved("Rice, chicken, carrot & potato")
        val found = com.mrboora.plate.data.MyFoods.sameMeal(
            "rice with chicken breast and aloo and gajar", listOf(before, saved("Rice & chicken"), saved("Masala chai")), parse,
        )
        org.junit.Assert.assertEquals(listOf(before), found)
    }

    @Test fun nothingFoundShowsTheThreeWays() {
        search("kachri chutney", dark = true)
        waitFor("Not in Plate yet")
        shot("ways_nothing_dark")
        listOf("Made at home", "Has a label", "Restaurant or shop", "Search packaged foods online").forEach { rule.onNodeWithText(it).assertExists() }
    }

    @Test fun anUnknownBarcode() {
        var asked = false
        show(true) {
            Column(Modifier.padding(16.dp)) {
                ScanFailedCard("627386006206. Copy the label once and it's saved for next time.", "627386006206", {}, {}, { asked = true }, {})
            }
        }
        shot("ways_barcode_dark")
        rule.onNodeWithText("Ask us to add it").performClick()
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
