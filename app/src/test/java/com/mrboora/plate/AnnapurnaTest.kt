package com.mrboora.plate

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.Annapurna
import com.mrboora.plate.data.AnnapurnaFoods
import com.mrboora.plate.data.AnnapurnaFoods.Kind
import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Mix
import com.mrboora.plate.data.MixParser
import com.mrboora.plate.data.Packs
import com.mrboora.plate.data.Spelling
import com.mrboora.plate.data.Templates
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Annapurna in Add food (board Annapurna, Boora's OK Dec 28). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AnnapurnaTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val realFetch = Packs.fetch
    private fun served(path: String): ByteArray = File("../packs", path).readBytes().let {
        if (path == "manifest.json") it.decodeToString().replace(Regex("\"minApp\": \\d+"), "\"minApp\": 1").toByteArray() else it
    }
    private fun clear() {
        listOf("plate_annapurna", "plate_packs").forEach { app.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
        Packs.remove(app, "IN-HR"); Packs.remove(app, "IN"); Packs.seen()
    }
    @Before fun start() {
        clear()
        Packs.fetch = ::served
        app.getSharedPreferences("plate_packs", Context.MODE_PRIVATE).edit().clear().commit()
        Packs.add(app, "IN-HR"); assertTrue(runBlocking { Packs.sync(app) }); Packs.seen()
    }
    @After fun stop() { clear(); Packs.fetch = realFetch }

    // ---- The model ----

    /** Every line the Python model was asked, answered the same. */
    @Test fun answersLikeTheModel() {
        val model = Annapurna { f -> app.assets.open("annapurna/$f").bufferedReader().use { it.readText() } }
        fun JSONArray?.list() = this?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        val rows = JSONArray(javaClass.getResource("/annapurna/parity.json")!!.readText())
        val wrong = (0 until rows.length()).mapNotNull { i ->
            val r = rows.getJSONObject(i)
            val want = r.getJSONArray("output").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.map {
                listOf(it.getString("answer"), it.optJSONArray("foods").list(), it.getDouble("count"), it.has("question"), it.optJSONArray("build").list())
            }
            val got = model.meal(r.getString("input")).map {
                val answer = when (it.answer) { Annapurna.Answer.SURE -> "sure"; Annapurna.Answer.CHOOSE -> "choose"; Annapurna.Answer.MISSING -> "not in the list" }
                listOf(answer, it.foods, it.count.toDouble(), it.isItLike, it.build)
            }
            "${r.getString("input")}: $want, got $got".takeIf { want != got }
        }
        assertEquals(wrong.take(5).joinToString("\n"), 0, wrong.size)
    }

    private fun read(text: String, other: suspend (String) -> List<FoodItem> = { emptyList() }) =
        runBlocking { AnnapurnaFoods.read(app, text, Packs.state.value.foods) { other(it) } }

    @Test fun amountsAreInTheFoodsOwnServing() {
        fun n(serving: String, g: Float, count: Float?, unit: String = "") = AnnapurnaFoods.servings(serving, g, count, unit)
        assertEquals(1f, n("1 bowl", 200f, null), 0f)
        assertEquals(2f, n("1 roti", 40f, 2f), 0f)
        assertEquals(2f, n("2 poori", 60f, 4f), 0f)
        assertEquals(0.5f, n("2 poori", 60f, 1f), 0f)
        assertEquals(2f, n("6 pieces", 90f, 2f, "plate"), 0f)
        assertEquals(0.5f, n("6 pieces", 90f, 3f, "pieces"), 0f)
        assertEquals(2f, n("1 tsp", 5f, 2f, "spoon"), 0f)
        assertEquals(3f, n("1 tsp", 5f, 1f, "tbsp"), 0f)
        assertEquals(1f, n("2 tbsp", 30f, 2f, "chammach"), 0f)
        // Two spoons of dal aren't two bowls.
        assertEquals(0.15f, n("1 bowl", 200f, 2f, "spoon"), 0.001f)
        // "Chicken 65" is a name.
        assertEquals(1f, n("1 plate", 200f, 65f), 0f)
    }

    @Test fun oneLineSeveralFoods() {
        val lines = read("2 roti aur dal makhani").lines
        assertEquals(2, lines.size)
        assertEquals(Kind.SURE, lines[0].kind)
        assertEquals(lines[0].rows[0].food.servingG * 2, lines[0].rows[0].amount, 0.01f)
        assertTrue(lines[0].rows[0].label, lines[0].rows[0].label.startsWith("2 "))
    }

    @Test fun gheeWithNoAmountAsks() {
        fun ghee(text: String) = read(text).lines.flatMap { it.rows }.first { it.food.name.contains("ghee", true) }
        assertTrue(ghee("ghee").ask)
        assertTrue(!ghee("2 spoon ghee").ask)
    }

    /** Only the packs are hers: the rest of Plate's lists are looked in before "Not in Plate yet". */
    @Test fun otherFoodsFirst() {
        val sushi = FoodItem("Sushi", "", kcal100 = 150f, protein100 = 5f, carbs100 = 30f, fat100 = 1f)
        assertEquals(Kind.REQUEST, read("sushi").lines.single().kind)
        assertEquals(Kind.OTHER, read("sushi") { listOf(sushi) }.lines.single().kind)
        // Almond milk is the plant drink; badam milk is still the Indian one.
        assertEquals(Kind.OTHER, read("almond milk") { listOf(sushi.copy(name = "Almond beverage")) }.lines.single().kind)
        assertTrue(read("badam milk").lines.single().rows.single().food.name.contains("Badam"))
    }

    @Test fun weighedFoodAndNoPackAreLeftAlone() {
        assertTrue(read("1 banana with 30 g berries and 400 ml milk").lines.isEmpty())
        assertTrue(runBlocking { AnnapurnaFoods.read(app, "khadai paneer", emptyList()) { emptyList() } }.lines.isEmpty())
    }

    @Test fun aPickIsRememberedAndForgotten() {
        val asked = read("pakoda").lines.single()
        assertEquals(Kind.CHOOSE, asked.kind)
        val pick = asked.rows.last().food
        AnnapurnaFoods.learn(app, "Pakoda", pick)
        read("pakoda").lines.single().let { assertEquals(Kind.PICKED, it.kind); assertEquals(pick.name, it.rows[0].food.name) }
        AnnapurnaFoods.unlearn(app, "pakoda", pick)
        assertEquals(Kind.CHOOSE, read("pakoda").lines.single().kind)
        AnnapurnaFoods.learn(app, "pakoda", pick); AnnapurnaFoods.forget(app, "pakoda")
        assertEquals(Kind.CHOOSE, read("pakoda").lines.single().kind)
    }

    // ---- The screens ----

    private val cnf by lazy { CanadianFoods(app) }
    private val foods: Map<String, FoodItem> by lazy {
        val names = (Mix.ALL_FRUITS + Mix.EXTRAS + Mix.ALL_BASES + Mix.TOPPINGS).map { it.second } + Mix.CRUST_FOODS + Templates.foodNames
        names.mapNotNull { n -> (cnf.byName(n) ?: FoodCatalog.foods.firstOrNull { it.name == n })?.let { n to it } }.toMap() + (Mix.WATER to Mix.water)
    }
    private val logged = mutableListOf<Pair<FoodItem, Float>>()

    private fun count(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size
    private fun waitFor(text: String) = try { rule.waitUntil(30_000) { count(text) > 0 } } catch (e: Throwable) {
        shot("failed_ann")
        fun texts(n: androidx.compose.ui.semantics.SemanticsNode): List<String> =
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().map { it.text } + n.children.flatMap(::texts)
        throw AssertionError("No \"$text\" in ${rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().flatMap(::texts)}", e)
    }
    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun type(text: String, dark: Boolean = false, search: suspend (String) -> List<FoodItem> = { Packs.search(it, abroad = true).foods }) {
        rule.setContent {
            PlateTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    AddFoodScreen(
                        Meal.LUNCH, "Today", emptyList(),
                        search, { Result.success(emptyList()) }, { Result.success(null) },
                        { emptyList() }, { emptyList() }, { emptyList() }, { null }, { _, _, _ -> }, {}, {}, { f, g -> logged += f to g }, {},
                        mixIngredients = { foods }, parseMix = { MixParser.parse(it, foods, search = { q -> cnf.search(q, 1).firstOrNull() }) }, startQuery = text,
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    @Test fun state1Sure() {
        type("khadai paneer"); waitFor("Matched by Annapurna"); shot("ann_1_sure")
        assertEquals("listed once", 1, count("Kadhai paneer"))
        rule.onNodeWithContentDescription("Add Kadhai paneer").performClick(); rule.waitForIdle()
        assertEquals("Kadhai paneer", logged.single().first.name)
        // She was sure, so there was nothing to learn.
        assertTrue(AnnapurnaFoods.picks(app).isEmpty())
    }

    @Test fun state2WhichOne() {
        type("burger"); waitFor("Which burger?"); shot("ann_2_which")
        assertEquals(0, count("Not what you ate?"))
        rule.onNodeWithText("None of these").performScrollTo().performClick(); waitFor("Not what you ate?"); shot("ann_2_none")
        rule.onNodeWithText("Make it yourself").assertExists()
    }

    @Test fun state3Several() { type("kheer halwa puri"); waitFor("Which halwa?"); shot("ann_3_several"); assertEquals(1, count("Kheer")) }
    @Test fun state3Counts() { type("2 bajre ki roti sarson ke saag ke sath ghee dala"); waitFor("Matched by Annapurna"); shot("ann_3_counts"); assertEquals(0, count("roti meal")) }
    @Test fun state3Dark() { type("kheer halwa puri", dark = true); waitFor("Which halwa?"); shot("ann_3_several_dark") }
    @Test fun state3LargeText() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); type("kheer halwa puri"); waitFor("Which halwa?"); shot("ann_3_several_large_text") }

    @Test fun state4IsItLike() {
        type("champaran mutton"); waitFor("Is it like mutton curry?"); shot("ann_4_like")
        rule.onNodeWithText("No, something else").performScrollTo().performClick(); waitFor("Not in Plate yet"); shot("ann_4_no")
    }

    @Test fun state5MakeIt() {
        type("ghiya ke copte"); waitFor("Close ones"); shot("ann_5_make")
        rule.onNodeWithText("Homemade, starting with ghiya").assertExists()
        rule.onNodeWithText("Make it yourself").performScrollTo().performClick()
        waitFor("Bottle gourd"); shot("ann_5_builder")
    }

    @Test fun state6RequestIt() {
        type("sushi"); waitFor("Plate has nothing close enough"); shot("ann_6_request")
        // Its pop-up is the old one; a blinking cursor in it never lets a test settle.
        rule.onNodeWithText("Request it").assertExists()
        rule.onNodeWithText("Packaged food").assertExists(); assertEquals("one way to ask is enough", 0, count("Ask us to add it"))
    }

    @Test fun state7PickedBefore() {
        AnnapurnaFoods.learn(app, "pakoda", read("pakoda").lines.single().rows.last().food)
        type("pakoda"); waitFor("You picked this before"); shot("ann_7_picked")
        rule.onNodeWithText("Forget").performClick(); waitFor("asks you again"); shot("ann_7_forgotten")
        assertTrue(AnnapurnaFoods.picks(app).isEmpty())
    }

    /** The phone also has Burger King's menu: "burger" isn't its name (2.16.17 phone test). */
    @Test fun burgerIsNotBurgerKing() {
        val whopper = FoodItem("Whopper Burger", "Burger King", kcal100 = 250f, protein100 = 10f, carbs100 = 20f, fat100 = 14f)
        type("burger", search = { listOf(whopper) + Packs.search(it, abroad = true).foods }); waitFor("Which burger?")
        assertTrue(Spelling.namesChain(listOf("burger", "king"), "Burger King"))
        assertTrue(Spelling.namesChain(listOf("whopper", "king"), "Burger King"))
        assertTrue(!Spelling.namesChain(listOf("burger"), "Burger King"))
    }

    private val gourd = FoodItem("Gourd, white flowered (calabash gourd), raw", "", kcal100 = 14f, protein100 = .6f, carbs100 = 3f, fat100 = 0f)

    /** Search finds raw gourd for "ghiya": that isn't the dish (2.16.17 phone test). */
    @Test fun aPartOfTheNameIsNotTheDish() {
        val find: suspend (String) -> List<FoodItem> = { q -> if ("ghiya" in q) listOf(gourd) else emptyList() }
        assertEquals(Kind.MAKE, read("ghiya ke copte", find).lines.single().kind)
        type("ghiya ke copte", search = find); waitFor("Close ones"); shot("ann_5_make_with_gourd")
        assertEquals(0, count("Which ghiya"))
    }

    /** She doesn't wait for the other searches, however slow they are. */
    @Test fun aLongLineIsReadBeforeTheSearches() {
        type("2 bajre ki roti sarson ke saag ke sath ghee dala", search = { kotlinx.coroutines.awaitCancellation() })
        waitFor("Matched by Annapurna"); assertEquals(0, count("roti meal"))
    }

    /** One food whose searches are still running: no guess and no "Not in Plate yet" meanwhile. */
    @Test fun nothingIsSaidBeforeSheAnswers() {
        type("roti", search = { kotlinx.coroutines.awaitCancellation() })
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertEquals(0, count("Not in Plate yet")); assertEquals(0, count("roti meal"))
    }

    @Test fun everydayFoodsHaveTheirVitamins() {
        val foods = FoodCatalog.foods.associateBy { it.name }
        listOf("Chicken curry", "Jeera rice", "Biryani, chicken", "Idli", "Dosa, plain", "Poha", "Mixed salad", "Chai with milk & sugar").forEach { n ->
            assertTrue(n, foods.getValue(n).micros.isNotEmpty())
        }
    }

    @Test fun plusOnAChoiceIsRemembered() {
        type("burger"); waitFor("Which burger?")
        val first = read("burger").lines.single().rows[0].food
        rule.onNodeWithContentDescription("Add ${first.name}").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(mapOf("burger" to 1), AnnapurnaFoods.picks(app).mapValues { it.value.size })
    }
}
