package com.mrboora.plate

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.DishPack
import com.mrboora.plate.data.EatOut
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.FoodsIDontEat
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Packs
import com.mrboora.plate.data.Recipe
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.screens.EatOutSheet
import com.mrboora.plate.ui.screens.LocalAvoids
import com.mrboora.plate.ui.screens.PremiumCard
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Board HasDairy: search still finds everything, with a quiet line; "Ate out" suggests other dishes. And board MainAll. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class DairyLineTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val realFetch = Packs.fetch
    private val foods get() = Packs.state.value.foods
    private val cnf = CanadianFoods(app)
    private val tags = FoodsIDontEat.parse(File("src/main/assets/foods_i_dont_eat.csv").readLines().asSequence())
    private val dishes = DishPack.parse(
        File("src/main/assets/dishes/dishes_pack1.csv").readLines().drop(1), File("src/main/assets/dishes/dish_lines_pack1.csv").readLines().drop(1),
    )

    @Before fun start() {
        Packs.fetch = { path -> File("../packs", path).readBytes().let { if (path == "manifest.json") it.decodeToString().replace(Regex("\"minApp\": \\d+"), "\"minApp\": 1").toByteArray() else it } }
        app.getSharedPreferences("plate_packs", Context.MODE_PRIVATE).edit().clear().commit()
        Packs.add(app, "IN-HR"); assertTrue(runBlocking { Packs.sync(app) })
    }
    @After fun stop() { Packs.remove(app, "IN-HR"); Packs.remove(app, "IN"); Packs.seen(); Packs.fetch = realFetch }

    private fun avoids(vararg chosen: String, milkAllergy: Boolean = false): FoodsIDontEat.Avoids {
        val on = FoodsIDontEat.expand(chosen.toSet(), tags)
        val f = FoodsIDontEat.Filter(on, cnf::groupOf, { n -> dishes.firstOrNull { it.name == n } }, { foods })
        return FoodsIDontEat.Avoids(f::dairyLine, FoodsIDontEat.allergic(chosen.toSet(), milkAllergy), on.map { it.tag }.toSet())
    }
    private fun named(name: String, brand: String = "") = FoodItem(name, brand, 200f, 8f, 20f, 9f, 150f)
    private fun pack(name: String) = foods.first { it.food.name == name }.food
    private fun own(name: String, vararg parts: String) = named(name, "Homemade").copy(recipe = Recipe(parts.map { Recipe.Ingredient(it, 50f) }, 1))

    @Test fun whatHasDairy() {
        val line = avoids("allergy_milk").line
        listOf("Matar paneer", "Palak paneer", "Dal makhani", "Chaach").forEach { assertEquals(it, "Usually has dairy", line(pack(it))) }
        listOf("Gehu ki roti", "Chana masala", "Aloo gobhi", "Jalebi").forEach { assertNull(it, line(pack(it))) }
        assertEquals("Usually has dairy", line(dishes.first { d -> d.lines.any { it.plateFood.startsWith("Yogourt") } }.portion()))
        assertEquals("Has dairy", line(own("My bhurji", "Onions, raw", "Cheese, cheddar")))
        assertNull(line(own("My salad", "Onions, raw", "Tomatoes, red, ripe, raw")))
        // A restaurant or a scanned product only when its name says it.
        listOf("Paneer wrap", "Iced Latte", "McFlurry Oreo", "Vanilla Milkshake", "Cheeseburger").forEach { assertEquals(it, "Has dairy", line(named(it, "A place"))) }
        listOf("Garden salad", "Black coffee").forEach { assertNull(it, line(named(it, "A place"))) }
        assertNull(avoids("no_beef").line(named("Milk")))
    }

    @Test fun whatOnlySoundsLikeDairy() {
        val line = avoids("allergy_milk").line
        listOf(
            "Peanut butter, smooth", "Almond butter", "Almond milk", "Oat milk", "Soy milk, vanilla", "Coconut milk", "Coconut cream", "Cocoa butter", "Oat drink",
            "Oat Milk Latte", "Butter beans", "Butternut squash", "Vegan cheese pizza", "Dairy-free ice cream", "Burger, no cheese", "Eggplant", "Corn, cream style",
        ).forEach { assertNull(it, line(named(it, "A place"))) }
        listOf("Butter", "Butter chicken", "Peanut butter milkshake", "Almond milk chocolate", "Buttermilk pancakes", "Milk chocolate with almonds", "Latte with coconut syrup", "Cheese and peanut butter").forEach { assertEquals(it, "Has dairy", line(named(it, "A place"))) }
        // The same rule decides what is suggested.
        val milk = FoodsIDontEat.expand(setOf("allergy_milk"), tags)
        assertFalse(FoodsIDontEat.hidesFood("Peanut butter toast", emptyList(), null, milk))
        assertTrue(FoodsIDontEat.hidesFood("Butter toast", emptyList(), null, milk))
    }

    @Test fun anAllergySaysReadTheLabel() {
        assertFalse(avoids("allergy_milk").allergy)
        assertTrue(avoids("allergy_milk", milkAllergy = true).allergy)
        assertTrue(avoids("allergy_peanut").allergy)
        assertFalse(avoids("vegetarian", "allergy_egg").allergy)
        assertFalse(avoids("no_beef", milkAllergy = true).allergy)
        FoodsIDontEat.setMilkAllergy(app); FoodsIDontEat.save(app, setOf("allergy_milk", "no_beef"))
        assertTrue(FoodsIDontEat.milkAllergy(app))
        FoodsIDontEat.save(app, setOf("no_beef")); assertFalse(FoodsIDontEat.milkAllergy(app))
        FoodsIDontEat.save(app, emptySet())
    }

    @Test fun ateOutSuggestsOtherDishes() {
        val no = avoids("allergy_milk")
        EatOut.Place.entries.forEach { p ->
            val d = EatOut.usual(p, foods, no::leavesOut)
            assertTrue("${p.label}: ${d.map { it.name }}", d.size >= 4 && d.none { "allergy_milk" in it.pack.has.orEmpty() })
            assertEquals(d.size, d.map { it.key }.toSet().size)
        }
        assertEquals(listOf("Roti", "Chana masala", "Rajma masala", "Bhindi masala"), EatOut.usual(EatOut.Place.RESTAURANT, foods, no::leavesOut).take(4).map { it.name })
        // Nothing to leave out: the usual dishes, in their order.
        assertEquals(EatOut.usual(EatOut.Place.DHABA, foods).map { it.key }, EatOut.usual(EatOut.Place.DHABA, foods, avoids("no_beef")::leavesOut).map { it.key })
    }

    // ---- Screens ----

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun search(name: String, dark: Boolean = false, milkAllergy: Boolean = false, scale: Float = 1f) {
        val rows = listOf(pack("Matar paneer"), pack("Palak paneer"), pack("Chana masala"), named("Paneer wrap", "A restaurant"))
        rule.setContent {
            PlateTheme(dark = dark) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                        AddFoodScreen(
                            Meal.LUNCH, "Today", emptyList(),
                            { rows }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
                            { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, {}, startQuery = "paneer",
                            searchMine = { listOf(own("Paneer bhurji", "Paneer")) }, avoids = avoids("allergy_milk", milkAllergy = milkAllergy),
                        )
                    }
                }
            }
        }
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Has dairy", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(if (milkAllergy) 1 else 0, rule.onAllNodesWithText(FoodsIDontEat.READ_LABEL).fetchSemanticsNodes().size)
        shot(name)
    }

    @Test fun searchLight() = search("dairy_search")
    @Test fun searchDark() = search("dairy_search_dark", dark = true)
    @Test fun searchAllergy() = search("dairy_allergy", milkAllergy = true)
    @Test fun searchAllergyLarge() = search("dairy_allergy_large", milkAllergy = true, scale = 2f)

    private fun ateOut(name: String, dark: Boolean) {
        rule.setContent {
            PlateTheme(dark = dark) {
                CompositionLocalProvider(LocalAvoids provides avoids("allergy_milk")) { EatOutSheet(foods, Meal.LUNCH, {}, { _, _ -> }) {} }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText(FoodsIDontEat.LEFT_OUT).assertExists()
        rule.onNodeWithText("Dal makhani").assertDoesNotExist()
        shot(name)
    }

    @Test fun ateOutLight() = ateOut("dairy_ate_out", false)
    @Test fun ateOutDark() = ateOut("dairy_ate_out_dark", true)

    /** Board MainAll: the main app never says the word Premium. */
    private fun mainApp(name: String, dark: Boolean) {
        com.mrboora.plate.data.Premium.load(app, test = false)
        rule.setContent { PlateTheme(dark = dark) { Box(Modifier.fillMaxSize().background(Plate.colors.ground).padding(16.dp)) { PremiumCard(test = false) } } }
        rule.onNodeWithText("Everything is on, and free for now.").assertExists()
        rule.onNodeWithText("Dish pictures").assertExists()
        shot("main_card$name")
        rule.onNodeWithText("See the full list").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("WHAT PLATE CAN DO").assertExists()
        rule.onNodeWithText("Fill in an old dish").assertExists()
        assertEquals(0, rule.onAllNodesWithText("premium", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        shot("main_list$name")
    }

    @Test fun mainAppLight() = mainApp("", false)
    @Test fun mainAppDark() = mainApp("_dark", true)
}
