package com.mrboora.plate

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Packs
import com.mrboora.plate.ui.screens.AmountSheet
import com.mrboora.plate.ui.screens.LocalMealPick
import com.mrboora.plate.ui.screens.LocalLastAmount
import com.mrboora.plate.ui.screens.LocalMilkKinds
import com.mrboora.plate.ui.screens.MealPick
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

/** One amount sheet for every food (board AddOne), and the kinds a family offers. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AddOneTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val realFetch = Packs.fetch
    private val cnf by lazy { com.mrboora.plate.data.CanadianFoods(app) }
    private val families by lazy { com.mrboora.plate.data.FoodFamilies.load(app) }
    private fun pack(id: String) = Packs.state.value.foods.first { it.id == id }.food

    @Before fun start() {
        Packs.fetch = { path -> File("../packs", path).readBytes().let { if (path == "manifest.json") it.decodeToString().replace(Regex("\"minApp\": \\d+"), "\"minApp\": 1").toByteArray() else it } }
        app.getSharedPreferences("plate_packs", Context.MODE_PRIVATE).edit().clear().commit()
        com.mrboora.plate.data.WaterContainers.addBowl(app, "Katori", 150)
        Packs.add(app, "IN-HR"); assertTrue(runBlocking { Packs.sync(app) })
    }
    @After fun stop() { Packs.remove(app, "IN-HR"); Packs.remove(app, "IN"); Packs.seen(); Packs.fetch = realFetch; com.mrboora.plate.data.Premium.on.value = false }

    private var logged: Pair<FoodItem, Float>? = null

    private fun open(food: FoodItem, dark: Boolean = false, last: Float? = null, help: com.mrboora.plate.data.HomemadeHelp = com.mrboora.plate.data.HomemadeHelp(), initial: Float? = null, inline: Boolean = false) {
        rule.setContent {
            PlateTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        LocalMealPick provides MealPick(Meal.LUNCH, "Picked because it's lunchtime.") {},
                        LocalLastAmount provides { last },
                        LocalMilkKinds provides { f -> com.mrboora.plate.data.MilkKinds.of(f, emptyList(), cnf::byName) ?: families.of(f, cnf::byName) },
                    ) {
                        AmountSheet(food, initial = initial, onDismiss = {}, homemade = { help }, inline = inline, onConfirmWith = { _, f, g -> logged = f to g }) { f, g -> logged = f to g }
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
    private fun add() { tap("Add to lunch") }

    private fun dal(name: String, dark: Boolean) {
        // Premium sees the vitamins as cards on Indian foods too.
        if (dark) { com.mrboora.plate.data.Premium.on.value = true; com.mrboora.plate.data.Explain.level.value = com.mrboora.plate.data.Explain.Level.SIMPLE }
        open(pack("arhar_dal"), dark, last = 250f)
        shot("one_dal$name")
        if (dark) { rule.onAllNodes(androidx.compose.ui.test.hasText("A good amount", substring = true) or androidx.compose.ui.test.hasText("Some")).onLast().performScrollTo(); rule.waitForIdle(); shot("one_dal_explained") }
        tap("My katori"); rule.onNodeWithContentDescription("More").performScrollTo().performClick()
        add()
        assertEquals(2f * com.mrboora.plate.data.AmountTiles.bowlGrams(pack("arhar_dal"), Packs.find(pack("arhar_dal").key), 150)!!, logged!!.second, 0.01f)
    }
    @Test fun dal() = dal("", false)
    @Test fun dalDark() = dal("_dark", true)
    @Test fun dalLarge() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); dal("_large", false) }

    @Test fun curdOffersItsFamily() {
        open(pack("dahi_plain"))
        shot("one_curd")
        rule.onNodeWithContentDescription("Change the kind", useUnmergedTree = true).performClick()
        rule.waitForIdle(); shot("one_curd_kinds")
        rule.onNodeWithText("Low fat").performClick()
        rule.waitForIdle()
        add()
        assertEquals("Yogourt (yogurt), low fat, 0.5-1.9% M.F., plain", logged!!.first.name)
    }

    private val beer by lazy { com.mrboora.plate.data.BeerList(app).let { b -> b.all().first { com.mrboora.plate.data.BeerList.choices(it.food) != null }.food } }
    private fun beer(name: String, dark: Boolean) {
        com.mrboora.plate.data.Premium.on.value = true
        com.mrboora.plate.data.Explain.level.value = com.mrboora.plate.data.Explain.Level.BASICS
        open(beer, dark)
        shot("one_beer$name")
        rule.onNodeWithContentDescription("More").performScrollTo().performClick()
        add()
        assertEquals(2f * com.mrboora.plate.data.BeerList.startMl(beer)!!, logged!!.second, 0.01f)
    }
    @Test fun beer() = beer("", false)
    @Test fun beerDark() = beer("_dark", true)

    @Test fun aMenuItemIsCounted() {
        open(FoodItem("Big Mac", "McDonald's", 570f, 24f, 46f, 33f, 1f, "1 burger", perItem = true, origin = "menu"))
        shot("one_menu_item")
        tap("Half of it"); rule.onNodeWithContentDescription("More").performScrollTo().performClick()
        rule.onNodeWithText("2 × half").assertExists()
        tap("Exact amount"); rule.onNodeWithContentDescription("More").performScrollTo().performClick()
        add()
        assertEquals(1.5f, logged!!.second, 0f)
    }

    private val sabji = FoodItem("Aloo gajar sabji", "Homemade", 290f, 9f, 30f, 14f, 200f, perItem = true, estimated = "k", source = FoodItem.Source.CUSTOM)
    @Test fun aDishYouMade() {
        open(sabji, help = com.mrboora.plate.data.HomemadeHelp(300f, "yesterday, dinner", 240f))
        shot("one_homemade")
        rule.onNodeWithText("300 g").assertExists()
        tap("✓ Fits your day"); add()
        assertEquals(1.2f, logged!!.second, 0.001f)
    }
    @Test fun aLoggedDishKeepsItsAmount() {
        open(sabji, help = com.mrboora.plate.data.HomemadeHelp(300f, "yesterday, dinner", null), initial = 1.35f)
        add()
        assertEquals(1.35f, logged!!.second, 0.001f)
    }

    @Test fun aFoodYouWeigh() {
        open(FoodItem("Chicken breast, cooked", kcal100 = 165f, protein100 = 31f, carbs100 = 0f, fat100 = 3.6f, servingG = 100f, servingLabel = "100 g", origin = "Health Canada"))
        shot("one_weighed")
        tap("Other ways to measure"); tap("Your hand")
        shot("one_weighed_hand")
        tap("Palm"); add()
        assertEquals(100f, logged!!.second, 0f)
    }

    @Test fun juiceTakesACanOrAGlass() {
        open(FoodItem("Orange juice", kcal100 = 45f, protein100 = 0.7f, carbs100 = 10f, fat100 = 0.2f, servingG = 250f, servingLabel = "250 ml", drink = true, origin = "Health Canada"))
        shot("one_drink")
        add()
        assertEquals(250f, logged!!.second, 0f)
    }

    @Test fun everyFamilyFindsItsFoods() {
        val rows = app.assets.open("families.csv").bufferedReader().readLines().drop(1).map { com.mrboora.plate.data.splitCsv(it) }
        rows.forEach { (_, id) -> assertTrue(id, if (id.startsWith("IN:")) Packs.state.value.foods.any { it.id == id.substringAfter(':') } else cnf.byName(id) != null) }
        assertEquals(rows.size, rows.map { it[1] }.distinct().size)
        val curd = families.of(pack("dahi_plain"), cnf::byName)!!
        assertEquals(listOf("Full fat", "Medium fat", "Low fat", "Fat free", "Greek, 2%"), curd.map { it.first })
        assertNull(families.of(sabji, cnf::byName))
        // Without the India foods only the choices that are on the phone are offered, and one alone isn't a choice.
        val butter = cnf.byName("Butter, regular")!!
        Packs.remove(app, "IN-HR"); Packs.remove(app, "IN")
        assertEquals(listOf("Salted", "Light"), families.of(butter, cnf::byName)!!.map { it.first })
        assertNull(families.of(cnf.byName("Bread, multigrain, commercial")!!, cnf::byName))
    }
}
