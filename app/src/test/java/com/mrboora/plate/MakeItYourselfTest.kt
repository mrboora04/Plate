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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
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
    private fun AddFood(query: String = "", build: Boolean = false) = PlateTheme(dark = false) {
        Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
            AddFoodScreen(
                Meal.SNACK, "Today", emptyList(),
                { emptyList() }, { Result.success(emptyList()) }, { Result.success(null) },
                { emptyList() }, { emptyList() }, { emptyList() }, { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, {},
                mixIngredients = { foods }, onSaveMix = { f, _ -> saved += f }, parseMix = ::read, startQuery = query, startBuild = build,
            )
        }
    }
    private fun settle() { rule.mainClock.advanceTimeBy(800); rule.waitForIdle() }
    private fun count(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().size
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

    /** Turning the phone or going dark must not rebuild the screen at all, so the picks stay. */
    @Test fun turningOrGoingDarkKeepsTheScreen() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val handled = app.packageManager.getActivityInfo(android.content.ComponentName(app, MainActivity::class.java), PackageManager.GET_META_DATA).configChanges
        listOf(ActivityInfo.CONFIG_ORIENTATION, ActivityInfo.CONFIG_SCREEN_SIZE, ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE, ActivityInfo.CONFIG_SCREEN_LAYOUT, ActivityInfo.CONFIG_UI_MODE)
            .forEach { assertTrue("$it", handled and it != 0) }
    }

    @Test fun homemadeStartsEmpty() {
        rule.setContent { AddFood() }
        open("Homemade", "HOME-COOKED DISH")
        assertEquals("nothing was typed", 0, count("How I read it")); assertEquals(0, count("Looks good"))
        assertEquals("only the chip, no potato row", 1, count("Potato"))
        shot("make_homemade")
        rule.onNodeWithText("Carrot").performScrollTo().performClick(); settle()
        assertEquals(1, count("Potato")); assertTrue(count("Carrot") > 1)
        shot("make_homemade_carrot")
    }

    /** Board HomeOil: tapping counts the same onion, tomato and oil as typing. */
    @Test fun tappedDishBringsItsBase() {
        rule.setContent { AddFood() }
        open("Homemade", "HOME-COOKED DISH")
        fun chip(name: String) { rule.onAllNodesWithText(name).onFirst().performScrollTo().performClick(); settle() }
        fun x(name: String) { rule.onNodeWithContentDescription("Remove $name").performScrollTo().performClick(); settle() }
        assertEquals("nothing picked, no base", 0, count("Plate's usual base"))
        chip("Carrot")
        val typed = read("carrot sabji")!!.items
        val kcal = typed.sumOf { it.food.kcalFor(it.grams).toDouble() }
        assertEquals(156.0, kcal, 1.0)
        assertEquals("the same as typing it", 1, count("\u2248%,d KCAL".format(Math.round(kcal))))
        assertEquals(1, count("Plate's usual base")); assertTrue(count("171") > 0)
        shot("home_base_carrot")
        // Taken out stays out, also with another vegetable; the chip puts it back.
        x("Onion"); chip("Cauliflower")
        rule.onAllNodesWithContentDescription("Remove Onion").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Remove Tomato").assertCountEquals(1)
        chip("Onion"); rule.onAllNodesWithContentDescription("Remove Onion").assertCountEquals(1)
        shot("home_base_two")
        // Ghee swaps with oil, never both; None takes it out for good.
        chip("Ghee instead"); assertEquals(1, count("Oil instead")); shot("home_base_ghee")
        chip("Oil instead"); chip("3 tsp"); chip("None"); chip("Potato"); assertEquals(1, count("Ghee instead"))
        shot("home_base_no_oil")
        // The last main ingredient takes the base with it.
        x("Carrot"); x("Cauliflower"); x("Potato")
        assertEquals(0, count("Plate's usual base"))
    }

    @Test fun meatGetsMoreGravy() {
        rule.setContent { AddFood() }
        open("Homemade", "HOME-COOKED DISH")
        rule.onNodeWithText("23 more").performScrollTo().performClick(); settle()
        rule.onAllNodesWithText("Chicken").onFirst().performScrollTo().performClick(); settle()
        val kcal = read("chicken curry")!!.items.sumOf { it.food.kcalFor(it.grams).toDouble() }
        assertEquals(1, count("\u2248%,d KCAL".format(Math.round(kcal))))
        shot("home_base_chicken")
    }

    private fun close() { rule.onNodeWithContentDescription("Close").performScrollTo().performClick(); settle() }

    /** Board MakeBar: eight chips, the sums closed, Save always there, and ✕ asks before dropping picks. */
    @Test fun saveStaysAndLeavingAsks() {
        rule.setContent { AddFood() }
        open("Homemade", "HOME-COOKED DISH")
        rule.onNodeWithText("Pick what's in it").assertIsDisplayed()
        assertEquals("behind \u201cmore\u201d", 0, count("Mustard greens"))
        close(); assertEquals("nothing picked, nothing to ask", 0, count("HOME-COOKED DISH"))
        open("Homemade", "HOME-COOKED DISH")
        rule.onNodeWithText("Carrot").performScrollTo().performClick(); settle()
        rule.onNodeWithText("Add to snacks").assertIsDisplayed()
        assertEquals(0, count("Whole batch"))
        rule.onNodeWithText("See the math").performScrollTo().performClick(); settle(); assertTrue(count("Whole batch") > 0)
        shot("make_bar_math")
        close(); assertTrue(count("Leave this dish?") > 0); shot("make_bar_leave")
        rule.onNodeWithText("Keep making it").performClick(); settle(); assertTrue(count("HOME-COOKED DISH") > 0)
        close(); rule.onNodeWithText("Leave").performClick(); settle(); assertEquals(0, count("HOME-COOKED DISH"))
    }

    /** A builder left as it opened has nothing the person picked. */
    @Test fun anUntouchedBuilderJustCloses() {
        rule.setContent { AddFood() }
        open("Chai", "CHAI & COFFEE")
        close(); assertEquals(0, count("Leave this dish?")); assertEquals(0, count("CHAI & COFFEE"))
    }

    @Test fun theMostUsedComeFirst() {
        val chips = Templates.DISH.chips
        assertEquals(listOf("Potato", "Onion", "Cauliflower", "Paneer", "Okra", "Tomato", "Carrot", "Oil"), Mix.mostUsed(chips, emptyMap(), dish = true).take(8).map { it.first })
        val okra = chips.first { it.first == "Okra" }.second
        val greens = chips.first { it.first == "Mustard greens" }.second
        val dish = com.mrboora.plate.data.Recipe(listOf(com.mrboora.plate.data.Recipe.Ingredient(greens, 100f), com.mrboora.plate.data.Recipe.Ingredient(okra, 50f)), 1).encode()
        val use = Mix.uses(listOf("Saag" to dish, greens to ""))
        assertEquals(listOf("Mustard greens", "Okra", "Potato"), Mix.mostUsed(chips, use, dish = true).take(3).map { it.first })
    }

    @Test fun chaiFromItsPicture() {
        rule.setContent { AddFood() }
        open("Chai", "CHAI & COFFEE")
        assertEquals(0, count("How I read it"))
        assertTrue(count("Regular · 120 ml") > 0)
        shot("make_chai")
    }

    @Test fun pizzaFromItsPicture() {
        rule.setContent { AddFood() }
        open("Pizza", "PIZZA BUILDER")
        assertEquals(0, count("I read")); shot("make_pizza")
    }

    @Test fun typedWordsStillSayHowTheyWereRead() {
        rule.setContent { AddFood("chai with 2 spoons sugar") }
        waitFor("Make it yourself: chai")
        shot("make_typed_card")
        rule.onAllNodesWithText("Make it yourself ·", substring = true).onFirst().performScrollTo().performClick()
        waitFor("How I read it"); settle(); shot("make_typed_chai")
    }

    /** The card said 8 g of sugar, the box 8.5 g; tea was grams in one place and ml in the other. */
    @Test fun oneAmountForSugarAndTea() {
        val items = read("chai with 2 spoons sugar")!!.items
        val sugar = items.first { it.label == "Sugar" }
        assertTrue(sugar.how, sugar.how.endsWith(Mix.shownAmount("Sugar", sugar.grams)))
        assertTrue(items.first { it.label == "Tea" }.how, "120 ml" in items.first { it.label == "Tea" }.how)
        assertEquals("8.5 g", Mix.shownAmount("Sugar", 8.5f)); assertEquals("5 g", Mix.shownAmount("Ghee", 5f)); assertEquals("1,250 g", Mix.shownAmount("Rice", 1250f))
    }

    @Test fun twoBowls() {
        val dal = foods.getValue("Dal (lentil curry)")
        assertEquals(listOf("1 bowl", "2 bowls", "3 bowls"), Mix.quickAmounts(dal).map { it.first })
    }

    /** "Make it yourself" on an order row opens the builder, named as on the order. */
    @Test fun anOrderRowOpensItsBuilder() {
        rule.setContent { AddFood("Garden side", build = true) }
        waitFor("HOME-COOKED DISH"); settle()
        assertTrue(count("Garden side") > 0); assertEquals(1, count("Potato"))
        shot("make_from_order")
        listOf("cress", "emu").forEach { assertEquals(it, 0, count("($it)")) }
    }

    private fun shot(name: String) {
        settle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A cooked dish kept every bit of its raw vitamin C and folate (nutrition's audit, Dec 28). */
    @Test fun cookingTakesSomeVitaminCAndFolate() {
        val L = com.mrboora.plate.data.CookingLoss
        fun part(label: String) = label to Mix.Part(foods.getValue(Templates.DISH.chips.first { it.first == label }.second), 100f)
        fun left(label: String, template: Templates.Template?, vararg with: String): Pair<Float, Float> {
            val raw = part(label); val now = L.ways(template, listOf(raw) + with.map(::part), "")[0]
            fun share(k: String) = now.food.micros.getValue(k) / raw.second.food.micros.getValue(k)
            return share("vitC") to share("folate")
        }
        fun same(c: Float, f: Float, got: Pair<Float, Float>) { assertEquals(c, got.first, 0.001f); assertEquals(f, got.second, 0.001f) }
        same(0.85f, 0.80f, left("Okra", Templates.DISH)); same(0.85f, 0.85f, left("Okra", Templates.DISH, "Mutton"))
        same(0.85f, 0.80f, left("Bottle gourd", Templates.DISH)); same(0.85f, 0.80f, left("Peas", Templates.DISH))
        same(0.70f, 0.75f, left("Spinach", Templates.DISH)); same(0.75f, 0.80f, left("Potato", Templates.DISH)); same(0.95f, 0.70f, left("Tomato", Templates.DISH))
        // A side of tomato is raw, and so is what goes in a sandwich.
        same(1f, 1f, left("Tomato", Templates.MEAL)); same(1f, 1f, left("Tomato", Templates.SANDWICH)); same(0.75f, 0.80f, left("Carrot", Templates.MEAL))
        // Meat, fish and egg keep theirs, and nothing else changes.
        listOf("Chicken", "Mutton", "Fish", "Prawns", "Egg", "Mince").forEach { assertEquals(it, part(it).second.food.micros, L.ways(Templates.DISH, listOf(part(it)), "")[0].food.micros) }
        val okra = part("Okra").second.food.micros - "vitC" - "folate"
        assertEquals(okra, L.ways(Templates.DISH, listOf(part("Okra")), "")[0].food.micros - "vitC" - "folate")
    }

    /** Mutton is goat (Boora); lamb stays lamb. */
    @Test fun muttonIsGoat() {
        assertEquals("Game meat, goat, raw", read("mutton curry")!!.items.first { it.label == "Mutton" }.food.name)
        assertEquals("Lamb, Canadian, composite cuts, lean, raw", read("lamb curry")!!.items.first { it.label == "Lamb" }.food.name)
    }
}
