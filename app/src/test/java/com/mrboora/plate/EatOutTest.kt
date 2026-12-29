package com.mrboora.plate

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.EatOut
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Packs
import com.mrboora.plate.ui.screens.AddFoodScreen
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

/** "I ate out" in India (board EatOut): dishes by place, a likely range, and a menu's own number. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class EatOutTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val realFetch = Packs.fetch
    private val foods get() = Packs.state.value.foods

    @Before fun start() {
        Packs.fetch = { path -> File("../packs", path).readBytes().let { if (path == "manifest.json") it.decodeToString().replace(Regex("\"minApp\": \\d+"), "\"minApp\": 1").toByteArray() else it } }
        app.getSharedPreferences("plate_packs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("eat_out_menu", Context.MODE_PRIVATE).edit().clear().commit()
        Packs.add(app, "IN-HR"); assertTrue(runBlocking { Packs.sync(app) })
    }
    @After fun stop() { Packs.remove(app, "IN-HR"); Packs.remove(app, "IN"); Packs.seen(); Packs.fetch = realFetch }

    private fun dish(name: String) = EatOut.search(name, foods).dishes.first()
    private fun pick(name: String, n: Float = 1f) = dish(name).let { EatOut.Pick(it.name, it, n) }

    @Test fun everyPlaceHasItsDishes() {
        EatOut.Place.entries.forEach { assertEquals(it.label, it.ids.size, EatOut.usual(it, foods).size) }
        val by = EatOut.Place.entries.flatMap { EatOut.usual(it, foods) }.associateBy { it.name }
        assertEquals("2 naan", by.getValue("Butter naan").amount(2f))
        assertEquals("1½ bowls, 330 g", by.getValue("Dal makhani").amount(1.5f))
        assertEquals("½ plate of 6, 75 g", by.getValue("Golgappe").amount(0.5f))
        assertEquals("2 gulab jamun, 120 g", by.getValue("Gulab jamun").amount(2f))
        assertEquals("1 glass, 250 ml", by.getValue("Sweet lassi").amount(1f))
    }

    @Test fun butterNaanIsNaanAndButter() {
        assertEquals("Butter naan", dish("butter naan").name)
        assertEquals(dish("naan").kcal(1f) + 36f, dish("butter naan").kcal(1f), 1f)
        val two = EatOut.search("2 butter nan", foods)
        assertEquals(2f to "Butter naan", two.n to two.dishes.first().name)
    }

    @Test fun theRangeIsAroundTheEstimateOnly() {
        val picks = listOf(pick("butter naan", 2f), pick("dal makhani"))
        val t = EatOut.total(picks, false)
        assertEquals(890, t.kcal)
        assertEquals(760 to 1160, t.low to t.high)
        // Butter only on food that takes it, and only when it's said.
        assertEquals(t.kcal + 107.5f, EatOut.total(picks, true).kcal.toFloat(), 1.5f)
        assertEquals(EatOut.total(listOf(pick("sweet lassi")), false).kcal, EatOut.total(listOf(pick("sweet lassi")), true).kcal)
        // A number from the menu has no range.
        val typed = listOf(pick("dal makhani").copy(menu = 400))
        assertNull(EatOut.total(typed, true).low)
        assertEquals(400, EatOut.total(typed, true).kcal)
    }

    @Test fun oneRowIsLogged() {
        val f = EatOut.food(listOf(pick("butter naan", 2f), pick("dal makhani")), false)
        assertEquals("2 butter naan & dal makhani", f.name)
        assertEquals(889f, f.kcalFor(1f), 1f)
        assertTrue(f.isEstimate)
        assertTrue(f.micros.isNotEmpty())
        val typed = EatOut.food(listOf(EatOut.Pick("Veg handi", null, 1f, 520)), false)
        assertEquals(520f, typed.kcalFor(1f), 0.5f)
        assertEquals("pcf", typed.unknown)
        assertFalse(typed.isEstimate)
        // One menu number: the meal's protein, carbs and fat aren't known (nutrition's audit, Dec 28).
        val mixed = EatOut.food(listOf(EatOut.Pick("Veg handi", null, 1f, 520), pick("naan")), false)
        assertEquals("pcf", mixed.unknown); assertTrue(mixed.isEstimate)
        // A teaspoon of butter doesn't hide the naan's vitamins.
        val naan = EatOut.food(listOf(pick("butter naan")), false)
        assertTrue(naan.micros.keys.toString(), naan.micros.keys.containsAll(listOf("iron", "calcium", "fibre")))
        assertEquals("Naan, dal makhani & 2 more", EatOut.names(listOf(pick("naan"), pick("dal makhani"), pick("chaach"), pick("jalebi"))))
    }

    @Test fun aDishWeDontHaveIsLikeAnother() {
        val f = EatOut.search("paneer lababdar", foods)
        assertTrue(f.closest)
        assertTrue(f.dishes.map { it.name }.toString(), f.dishes.any { "paneer" in it.name.lowercase() })
        assertTrue(f.dishes.map { it.kcal(1f) }.toString(), f.dishes.all { it.kcal(1f) > 50 })
        assertTrue(EatOut.search("zzqx", foods).dishes.isEmpty())
    }

    // ---- The sheet

    private var logged: Pair<FoodItem, Float>? = null
    private var asked: String? = null

    private fun open(dark: Boolean = false) {
        rule.setContent {
            PlateTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    AddFoodScreen(
                        Meal.DINNER, "Today", emptyList(),
                        { emptyList() }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
                        { null }, { _, item, _ -> asked = item }, {}, {}, { f, g -> logged = f to g }, {},
                    )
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

    private fun flow(name: String, dark: Boolean) {
        open(dark)
        shot("eat_out_home$name")
        rule.onNodeWithText("Ate out").performScrollTo().performClick()
        rule.waitForIdle()
        shot("eat_out_empty$name")
        rule.onNodeWithText("Butter naan").performScrollTo().performClick()
        rule.onNodeWithText("Dal makhani").performScrollTo().performClick()
        rule.onNodeWithContentDescription("More Butter naan").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Likely 760 to 1,160", substring = true).assertExists()
        shot("eat_out$name")
        rule.onNodeWithText("2 naan", substring = true).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("is from our usual recipe", substring = true).assertExists()
        shot("eat_out_why$name")
        rule.onNodeWithText("Add to dinner").performScrollTo2().performClick()
        rule.waitForIdle()
        assertEquals("2 butter naan & dal makhani" to 1f, logged!!.first.name to logged!!.second)
        assertEquals("Ate out", logged!!.first.brand)
    }
    /** Only the large-text layout scrolls the button. */
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performScrollTo2() = apply { runCatching { performScrollTo() } }
    @Test fun ateOut() = flow("", false)
    @Test fun ateOutDark() = flow("_dark", true)
    @Test fun ateOutLarge() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); flow("_large", false) }

    @Test fun searchAndTheMenusNumber() {
        open()
        rule.onNodeWithText("Ate out").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("What did you have?").performTextReplacement("biryani")
        rule.waitForIdle()
        rule.onNodeWithText("Tap to add it").assertExists()
        shot("eat_out_search")
        rule.onNodeWithContentDescription("What did you have?").performTextReplacement("paneer lababdar")
        rule.waitForIdle()
        rule.onNodeWithText("Not in our list yet. Is it like one of these?").assertExists()
        shot("eat_out_like")
        rule.onNodeWithText("Ask us to add it").performClick()
        assertEquals("Paneer lababdar", asked)
        rule.onNodeWithContentDescription("Calories on the menu").performTextReplacement("520")
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Add with my number").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Your numbers", substring = true).assertExists()
        shot("eat_out_own")
        rule.onNodeWithText("Add to dinner").performClick()
        rule.waitForIdle()
        assertEquals(520f, logged!!.first.kcalFor(1f), 0.5f)
        // Kept for next time.
        assertEquals(mapOf("Paneer lababdar" to 520), EatOut.typed(app))
    }

    @Test fun notShownWithoutIndiasFoods() {
        Packs.remove(app, "IN-HR"); Packs.remove(app, "IN")
        open()
        rule.onNodeWithText("Ate out").performScrollTo().performClick()
        rule.waitForIdle()
        // Straight to the menus: there are no dishes to pick from.
        assertTrue(rule.onAllNodesWithText("Where did you eat?").fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText("RESTAURANTS").assertExists()
    }
}
