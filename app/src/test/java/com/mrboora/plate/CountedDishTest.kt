package com.mrboora.plate

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.CountedDish
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.HomemadeHelp
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Recipe
import com.mrboora.plate.ui.screens.AmountSheet
import com.mrboora.plate.ui.screens.LocalMealPick
import com.mrboora.plate.ui.screens.MealPick
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pizza in slices, sandwiches and shakes by the piece (board CountSlices). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CountedDishTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: Context = ApplicationProvider.getApplicationContext()

    // Saturday's pizza: 8 slices of 97 g were 775 g and 1,888 kcal.
    private val pizza = FoodItem(
        "Party thin crust cheese pizza with paneer & onion & green pepper", "Homemade", 236f, 10.6f, 23.4f, 11.1f, 97f, "1 slice",
        FoodItem.Source.CUSTOM, perItem = true, estimated = "k",
    )
    private val sandwich = FoodItem("Egg sandwich with cheese", "Homemade", 340f, 18f, 32f, 15f, 160f, "1 sandwich", FoodItem.Source.CUSTOM, perItem = true, estimated = "k")
    private val shake = FoodItem("Banana shake with oats", "Homemade", 285f, 12f, 42f, 8f, 350f, "1 glass", FoodItem.Source.CUSTOM, perItem = true, estimated = "k")
    private val saturday = HomemadeHelp(775f, "Saturday dinner", 50f, lastCount = 8f, kcalLeft = 520f, kcalEach = 236f)

    @After fun stop() {
        app.getSharedPreferences("plate_counted", Context.MODE_PRIVATE).edit().clear().commit(); CountedDish.load(app)
        com.mrboora.plate.data.Premium.on.value = false
    }

    // ---- Rules

    @Test fun whatIsCounted() {
        assertTrue(CountedDish.of(pizza)!!.pizza)
        assertEquals("sandwich", CountedDish.of(sandwich)!!.one)
        assertEquals("glass", CountedDish.of(shake)!!.one)
        assertEquals("omelette", CountedDish.of(shake.copy(name = "Omelette with onion", servingLabel = "1 plate"))!!.one)
        // Weighed as before: from a bowl, a pizza saved by the plate, and somebody's menu.
        assertNull(CountedDish.of(shake.copy(name = "Aloo gajar sabji", servingLabel = "1 bowl")))
        assertNull(CountedDish.of(pizza.copy(servingLabel = "1 plate")))
        assertNull(CountedDish.of(pizza.copy(brand = "Pizza Pizza")))
    }

    @Test fun worksOutTheWholePizza() {
        assertEquals(16, CountedDish.guess(pizza))
        assertNull(CountedDish.guess(pizza.copy(name = "Friday pizza")))
        assertEquals(12, CountedDish.guess(pizza.copy(name = "X-Large cheese pizza", servingG = 93f)))
        // A newer one keeps its count; what they say wins.
        val newer = pizza.copy(recipe = Recipe(listOf(Recipe.Ingredient("Paneer", 195f)), 20))
        assertNull(CountedDish.whole(pizza)); assertEquals(20, CountedDish.whole(newer))
        CountedDish.setWhole(app, newer, 24)
        assertEquals(24, CountedDish.whole(newer))
        CountedDish.load(app)
        assertEquals(24, CountedDish.whole(newer))
        assertTrue(CountedDish.decode("{broken").isEmpty())
    }

    // The Pixel 7's pizza: 5,132 kcal in 24 slices, then cut into 16.
    private val party = FoodItem(
        "Party cheese pizza with paneer", "Homemade", 5132f / 24, 10f, 25f, 8.3f, 1940f / 24, "1 slice", FoodItem.Source.CUSTOM,
        perItem = true, estimated = "k", micros = mapOf("iron" to 2f), recipe = Recipe(listOf(Recipe.Ingredient("Paneer", 195f)), 24),
    )

    @Test fun halfAPizzaIsHalfHoweverItIsCut() {
        assertEquals(party, CountedDish.sized(party))
        CountedDish.setWhole(app, party, 16)
        val s = CountedDish.sized(party)
        assertEquals(2566f, s.kcalFor(8f), 1f); assertEquals(15f, s.protein100, 0.01f); assertEquals(3f, s.micros["iron"]!!, 0.01f)
        assertEquals(1940f, s.servingG * 16, 1f); assertEquals(16, s.recipe!!.makes)
        assertEquals(s, CountedDish.sized(s))
        // An older one with no size in its name: that slice stays.
        val friday = pizza.copy(name = "Friday pizza")
        CountedDish.setWhole(app, friday, 12); assertEquals(friday, CountedDish.sized(friday))
    }

    /** Boora's 2.16.16 test: 24 picked on the older pizza read half of it as 2,836 kcal. */
    @Test fun anOlderPizzaIsTheSamePizzaHoweverItIsCut() {
        CountedDish.setWhole(app, pizza, 24)
        val s = CountedDish.sized(pizza)
        assertEquals(pizza.kcalFor(8f), s.kcalFor(12f), 1f); assertEquals(1552f, s.servingG * 24, 1f); assertNull(s.recipe)
        assertEquals(s, CountedDish.sized(s))
        CountedDish.load(app); assertEquals(s, CountedDish.sized(pizza))
        // Back to the worked-out count, from the slice already saved smaller.
        CountedDish.setWhole(app, s, 16)
        assertEquals(236f, CountedDish.sized(s).kcal100, 0.1f); assertEquals(97f, CountedDish.sized(s).servingG, 0.1f)
        // A slice logged before is no longer "of" the pizza as it's cut now.
        CountedDish.setWhole(app, pizza, 24)
        val row = FoodEntry(day = 1, meal = Meal.LUNCH, name = pizza.name, brand = pizza.brand, grams = 8f, unit = "item", kcal = pizza.kcalFor(8f), protein = 0f, carbs = 0f, fat = 0f)
        assertNull(CountedDish.wholeLogged(CountedDish.asLogged(s, row)))
    }

    @Test fun aWeightLoggedInSlicesIsAWholeNumber() {
        assertEquals(8f, CountedDish.countOf(775f, 97f), 0f)
        assertEquals(1.5f, CountedDish.countOf(240f, 160f), 0f)
        assertEquals(1.35f, CountedDish.countOf(216f, 160f), 0.001f)
    }

    @Test fun aLoggedSliceIsOnlyOfTheWholeItCameFrom() {
        CountedDish.setWhole(app, party, 16)
        val s = CountedDish.sized(party)
        fun row(kcal: Float) = FoodEntry(day = 1, meal = Meal.LUNCH, name = party.name, brand = party.brand, grams = 8f, unit = "item", kcal = kcal, protein = 0f, carbs = 0f, fat = 0f)
        assertEquals(16, CountedDish.wholeLogged(CountedDish.asLogged(s, row(s.kcalFor(8f)))))
        assertNull(CountedDish.wholeLogged(CountedDish.asLogged(s, row(party.kcalFor(8f)))))
        CountedDish.setWhole(app, pizza, 16); assertEquals(16, CountedDish.wholeLogged(pizza))
    }

    /** "Allow steps" after two refusals opened a page with no way to allow Plate (2.16.16 test). */
    @Test fun accessOpensPlatesOwnPage() {
        val first = com.mrboora.plate.data.HealthSteps.accessPages(app).first()
        assertEquals("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS", first.action)
        assertEquals(app.packageName, first.getStringExtra(android.content.Intent.EXTRA_PACKAGE_NAME))
    }

    @Test fun fitsWholeSlicesOrNothing() {
        val slices = CountedDish.of(pizza)!!; val pieces = CountedDish.of(sandwich)!!
        assertEquals(2f, CountedDish.fits(slices, 520f, 236f)!!, 0f)
        assertNull(CountedDish.fits(slices, 200f, 236f))
        assertEquals(1.5f, CountedDish.fits(pieces, 520f, 340f)!!, 0f)
        assertEquals(2f, CountedDish.fits(pieces, 3000f, 340f)!!, 0f)
        assertFalse(CountedDish.choices(slices, saturday.copy(kcalLeft = 200f), 16).tiles.any { it.day })
    }

    @Test fun saysAndSteps() {
        val pieces = CountedDish.of(sandwich)!!; val slices = CountedDish.of(pizza)!!
        assertEquals("1½ sandwiches", CountedDish.say(pieces, 1.5f)); assertEquals("½ sandwich", CountedDish.say(pieces, 0.5f)); assertEquals("1.35 sandwiches", CountedDish.say(pieces, 1.35f))
        assertEquals(1.5f, CountedDish.step(pieces, 1.35f, 1, 99f), 0f); assertEquals(1f, CountedDish.step(pieces, 1.35f, -1, 99f), 0f)
        assertEquals(16f, CountedDish.step(slices, 16f, 1, 16f), 0f); assertEquals(1f, CountedDish.step(slices, 1f, -1, 16f), 0f)
        fun row(name: String, n: Float, brand: String = "Homemade", unit: String = "item") = FoodEntry(day = 1, meal = Meal.DINNER, name = name, brand = brand, grams = n, kcal = 1f, protein = 0f, carbs = 0f, fat = 0f, unit = unit).amountText
        assertEquals("8 slices", row(pizza.name, 8f)); assertEquals("1 ×", row("Dal", 1f)); assertEquals("2 ×", row("Cheese pizza", 2f, "Pizza Pizza"))
    }

    @Test fun aPizzaIsOrderedUntilTheySay() {
        assertEquals("Ordered", CountedDish.brand(pizza.name, pizza.brand)); assertEquals("Homemade", CountedDish.brand(sandwich.name, sandwich.brand)); assertEquals("Pizza Pizza", CountedDish.brand("Pizza", "Pizza Pizza"))
        CountedDish.setOrdered(app, pizza, false)
        assertEquals("Homemade", CountedDish.brand(pizza.name, pizza.brand))
    }

    // ---- Screens

    private var logged: Float? = null
    private fun open(food: FoodItem, help: HomemadeHelp, dark: Boolean = true, scale: Float = 1f, initial: Float? = null) {
        if (scale != 1f) org.robolectric.RuntimeEnvironment.setFontScale(scale)
        com.mrboora.plate.data.Premium.on.value = true
        rule.setContent {
            PlateTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalMealPick provides MealPick(Meal.DINNER, "Picked because it's evening.") {}) {
                        AmountSheet(food, initial = initial, onDismiss = {}, homemade = { help }) { _, n -> logged = n }
                    }
                }
            }
        }
        rule.waitForIdle()
    }
    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun tap(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); rule.waitForIdle() }
    private fun press(says: String) { rule.onNodeWithContentDescription(says).performScrollTo().performClick(); rule.waitForIdle() }

    private fun pizza(name: String, dark: Boolean, scale: Float = 1f) {
        open(pizza, saturday, dark, scale)
        rule.onNodeWithText("Looks like 16, from its size and one slice. Plate asks once and remembers it.").assertExists()
        shot("slices_ask$name")
        rule.onNodeWithContentDescription("Slices in the whole pizza").performTextReplacement("500"); rule.waitForIdle()
        rule.onNodeWithText("500 slices in one pizza?").assertExists(); rule.onNodeWithText("Yes, it is 500").assertExists()
        shot("slices_500$name")
        rule.onNodeWithContentDescription("Slices in the whole pizza").performTextReplacement(""); rule.waitForIdle()
        rule.onNodeWithText("Done").assertIsNotEnabled()
        tap("16"); tap("Done")
        rule.onNodeWithText("8 slices of 16").assertExists()
        shot("slices_pizza$name")
        tap("Other amounts"); shot("slices_other$name")
        tap("Whole pizza"); rule.onNodeWithContentDescription("More").assertIsNotEnabled()
        press("Less"); rule.onNodeWithText("15 slices of 16").assertExists()
        tap("Same as last time"); tap("Add to dinner")
        assertEquals(8f, logged!!, 0f)
        assertEquals(16, CountedDish.whole(pizza))
    }
    @Test fun pizzaDark() = pizza("_dark", true)
    @Test fun pizzaLight() = pizza("", false)
    @Test fun pizzaLarge() = pizza("_large", false, 1.5f)

    private fun from(name: String, dark: Boolean, scale: Float = 1f) {
        CountedDish.setWhole(app, pizza, 16)
        open(pizza, saturday, dark, scale)
        rule.onNodeWithText("Ordered · estimate").assertExists(); rule.onNodeWithText("Share this dish").assertDoesNotExist()
        press("Change where it's from"); shot("slices_from$name")
        tap("Made at home")
        rule.onNodeWithText("Homemade · saved by you").assertExists(); rule.onNodeWithText("Share this dish").assertExists()
    }
    @Test fun fromDark() = from("_dark", true)
    @Test fun fromLight() = from("", false)
    @Test fun fromLarge() = from("_large", true, 1.5f)

    private fun six(name: String, dark: Boolean, scale: Float = 1f) {
        open(sandwich, HomemadeHelp(lastWhen = "Friday lunch", lastCount = 5f, kcalLeft = 520f, kcalEach = 340f), dark, scale)
        rule.onNodeWithText("That is a lot for one meal. Check the number before you add it.").assertDoesNotExist()
        press("More"); press("More")
        rule.onNodeWithText("6 sandwiches at once?").performScrollTo(); rule.waitForIdle()
        shot("slices_sandwich$name")
        tap("Add to dinner"); assertEquals(6f, logged!!, 0f)
    }
    @Test fun sixSandwichesDark() = six("_dark", true)
    @Test fun sixSandwichesLight() = six("", false)
    @Test fun sixSandwichesLarge() = six("_large", true, 1.5f)

    @Test fun aShake() {
        open(shake, HomemadeHelp(lastWhen = "today's breakfast", lastCount = 1f, kcalLeft = 600f, kcalEach = 285f), dark = false)
        shot("slices_shake")
        tap("½ glass"); tap("Add to dinner"); assertEquals(0.5f, logged!!, 0f)
    }

    @Test fun aLoggedPizzaKeepsItsAmount() {
        CountedDish.setWhole(app, pizza, 6)
        open(pizza, saturday, initial = 8f)
        tap("Add to dinner"); assertEquals(8f, logged!!, 0f)
    }

    @Test fun cuttingItAnotherWayChangesTheSlice() {
        open(party, HomemadeHelp())
        rule.onNodeWithText("1 slice of 24").assertExists(); rule.onNodeWithText("≈214").assertExists()
        tap("Other amounts"); press("Change the slices in the whole pizza"); tap("16"); tap("Done")
        tap("Half the pizza")
        rule.onNodeWithText("8 slices of 16").assertExists(); rule.onNodeWithText("≈2,566").assertExists()
    }

    /** From Today, where nothing offers "Same as last time": still slices and halves (2.16.16 test). */
    private fun change(food: FoodItem, n: Float, name: String, dark: Boolean, scale: Float = 1f) {
        if (scale != 1f) org.robolectric.RuntimeEnvironment.setFontScale(scale)
        rule.setContent {
            PlateTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    AmountSheet(food, initial = n, onDismiss = {}, editing = com.mrboora.plate.ui.screens.LoggedEdit("Lunch · 11:37 AM", Meal.LUNCH, {}, {}, {})) { _, a -> logged = a }
                }
            }
        }
        rule.waitForIdle(); shot("slices_change$name")
    }
    private fun changePizza(name: String, dark: Boolean, scale: Float = 1f) {
        change(party, 8f, name, dark, scale)
        rule.onNodeWithText("8 slices of 24").assertExists(); rule.onNodeWithText("the whole thing").assertDoesNotExist()
        tap("Other amounts"); rule.onNodeWithContentDescription("Change the slices in the whole pizza").assertDoesNotExist()
        press("Less"); tap("Save changes"); assertEquals(7f, logged!!, 0f)
    }
    @Test fun changeAPizza() = changePizza("", false)
    @Test fun changeAPizzaDark() = changePizza("_dark", true)
    @Test fun changeAPizzaLarge() = changePizza("_large", false, 1.3f)
    @Test fun changeASandwich() {
        change(sandwich, 1f, "_sandwich", false)
        tap("½ sandwich"); tap("Save changes"); assertEquals(0.5f, logged!!, 0f)
    }
}
