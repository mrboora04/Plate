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
                listOf(it.getString("answer"), it.optJSONArray("foods").list(), it.getDouble("count"), it.has("question"), it.optJSONArray("build").list(), it.optJSONArray("weight")?.let { w -> w.getString(0) to w.getDouble(1).toFloat() }, it.optDouble("eggs", 0.0).toFloat(), it.optJSONArray("close")?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty())
            }
            val got = model.meal(r.getString("input")).map {
                val answer = when (it.answer) { Annapurna.Answer.SURE -> "sure"; Annapurna.Answer.CHOOSE -> "choose"; Annapurna.Answer.MISSING -> "not in the list" }
                listOf(answer, it.foods, it.count.toDouble(), it.isItLike, it.build, it.weight, it.eggs, it.close)
            }
            "${r.getString("input")}: $want, got $got".takeIf { want != got }
        }
        assertEquals(wrong.take(5).joinToString("\n"), 0, wrong.size)
    }

    private fun rows(text: String) = runBlocking { AnnapurnaFoods.read(app, text, Packs.state.value.foods, { draft(it) }) { q -> cnf.search(q, 5) } }.lines

    /** "200g paneer bhurji" is that much of it, in any line (the Annapurna audit, Jan 2). */
    @Test fun weighedFood() {
        fun row(text: String, i: Int = 0) = rows(text)[i].rows.first()
        row("2 roti, 200g paneer bhurji").let { assertTrue(it.label, it.label.startsWith("2 ")) }
        row("2 roti, 200g paneer bhurji", 1).let { assertEquals("Paneer bhurji", it.food.name); assertEquals(200f, it.amount, 0.1f); assertEquals("200 g", it.label); assertTrue(it.typed && !it.ask) }
        row("paneer bhurji 200g").let { assertEquals(200f, it.amount, 0.1f) }
        row("200ml chaach").let { assertEquals("200 ml", it.label); assertEquals(200f, it.amount, 0.1f); assertTrue(!it.ask) }
        row("2 20g biscuit").let { assertEquals(40f, it.amount, 0.1f) }
        // Nobody pours paneer: the amount is asked.
        row("200 ml paneer bhurji").let { assertTrue(it.ask) }
        // Something she doesn't have keeps its weight, and the roti stays.
        rows("2 roti, 30 g berries").let { assertEquals(2, it.size); assertEquals(30f, it[1].rows.first().amount, 0.1f); assertEquals("30 g", it[1].rows.first().label) }
        assertTrue(rows("100 g sushi").isEmpty())
        // Oats are weighed dry (about 150 kcal), not as her cooked bowl.
        listOf(row("40 g oats"), row("2 roti, 40g oats", 1), row("40g dry oats")).forEach { assertEquals(40f, it.amount, 0.1f); assertEquals(152f, it.food.kcalFor(40f), 12f) }
        // So are flours. Rice and dal are cooked, unless raw or dry was typed.
        listOf("100g raw rice" to 365f, "100 g kaccha chawal" to 365f, "100 g dry dal" to 352f, "100 g besan" to 387f, "100 g atta" to 369f, "100 g maida" to 364f)
            .forEach { (t, kcal) -> row(t).let { assertEquals(t, kcal, it.food.kcal100, 1f); assertEquals("100 g", it.label) } }
        listOf("100g cooked rice", "100 g rice", "100 g dal tadka").forEach { t -> assertTrue(t, row(t).food.kcal100 < 220f) }
    }

    /** Lines a person typed and Plate got badly wrong (Jan 2): ten handfuls of almonds were 1,794 kcal. */
    @Test fun realLinesMakeSense() {
        fun kcal(t: String, i: Int = 0) = rows(t)[i].rows.first().let { it.food.kcalFor(com.mrboora.plate.data.Portions.weight(it.food, it.amount)) }
        assertEquals(72f, kcal("10 almonds"), 5f); assertEquals(44f, kcal("cashew 5"), 5f); assertTrue(kcal("handful almonds") in 150f..200f)
        assertEquals(358f, kcal("3 egg omelette"), 8f); assertEquals(239f, kcal("2 egg omelette"), 8f); assertEquals(388f, kcal("3 egg bhurji"), 8f)
        assertEquals(717f, kcal("3 omelette"), 8f)
        rows("bread jam").let { assertEquals(2, it.size) }
        fun mix(t: String) = draft(t).items.sumOf { it.food.kcalFor(it.grams).toDouble() }.toFloat()
        assertEquals(1, draft("2 slice pizza").dish!!.let { if (it.ate == 2) 1 else 0 }); assertEquals(mix("pizza"), mix("2 slice pizza"), 1f); assertEquals(2 * mix("pizza"), mix("2 pizza"), 1f)
        assertEquals(2 * mix("chai"), mix("2 chai"), 2f)
        assertTrue(mix("3 egg omelette") > 1.4f * mix("2 egg omelette") - 30f)
        rows("2 peg whisky").single().rows.first().let { assertEquals(60f, it.amount, 1f) }
        rows("1 shot vodka").single().rows.first().let { assertTrue(it.food.name, it.food.name.startsWith("Alcohol, vodka")); assertEquals(45f, it.amount, 1f) }
        assertEquals(354f, kcal("100g soya chunks"), 1f); assertEquals(161f, kcal("50g ragi flour"), 1f)
        rows("2 samosa, mango shake no sugar").last().rows.single().food.let { assertTrue(it.name, it.name.endsWith("without sugar")); assertTrue(it.kcal100 < 260f) }
    }

    @Test fun halvesAndNegations() {
        fun label(text: String) = rows(text).single().rows.first().label
        assertTrue(label("1/2 roti"), label("1/2 roti").startsWith("½ ")); assertTrue(label("2-3 roti"), label("2-3 roti").startsWith("2½ "))
        assertTrue(label("roti x2"), label("roti x2").startsWith("2 ")); assertTrue(label("quarter plate poha"), label("quarter plate poha").startsWith("¼ "))
        assertEquals(1, rows("no roti only dal makhani").size)
    }

    @Test fun withoutSugarAddsNone() {
        fun labels(t: String) = draft(t).items.map { it.label }
        listOf("chai without sugar", "masala chai without sugar", "no sugar chai", "sugar free chai", "bina cheeni ki chai", "coffee without sugar", "chai, no sugar")
            .forEach { t -> assertTrue("$t: ${labels(t)}", "Sugar" !in labels(t) && labels(t).any { it == "Tea" || it == "Coffee" } && labels(t).any { it.startsWith("Milk") }) }
        listOf("chai without milk", "coffee no milk", "bina doodh ki chai").forEach { t -> assertTrue("$t: ${labels(t)}", labels(t).none { it.startsWith("Milk") }) }
        labels("coffee without milk or sugar").let { assertEquals(listOf("Coffee"), it) }
        assertTrue("Sugar" in labels("chai"))
        // Her chai has sugar in it, so beside other foods it's a cup Plate makes.
        rows("2 cup chai without sugar, 2 roti").let { l ->
            val cup = l[0].rows.single(); assertEquals("Chai without sugar", cup.food.name); assertEquals(2f, cup.amount, 0f); assertEquals("2 cups", cup.label); assertEquals(59f, cup.food.kcal100, 3f)
            assertTrue(l[1].rows[0].label.startsWith("2 "))
        }
        assertEquals("Chai without sugar", rows("chai without sugar").single().rows.single().food.name)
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
        assertEquals(Kind.SURE, read("sushi") { listOf(sushi) }.lines.single().kind)
        // Almond milk is the plant drink; badam milk is still the Indian one.
        assertEquals(Kind.OTHER, read("almond milk") { listOf(sushi.copy(name = "Almond beverage")) }.lines.single().kind)
        assertTrue(read("badam milk").lines.single().rows.single().food.name.contains("Badam"))
    }

    @Test fun everydayFoodsAndNoPackAreLeftAlone() {
        // Plate's own reader has all of it, so what she lacks hides nothing.
        rows("1 banana with 30 g berries and 400 ml milk").let { l ->
            assertEquals(listOf("118 g", "30 g", "400 ml"), l.map { it.rows.single().let { r -> "%.0f".format(r.amount) + if (com.mrboora.plate.data.Portions.isDrink(r.food)) " ml" else " g" } })
        }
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

    /** An unknown roti offers the everyday ones (Boora, Jan 2). */
    @Test fun closeOnes() {
        type("mittar ki roti with daal ki khadai"); waitFor("Close ones"); assertTrue(count("Arhar dal") > 0); shot("ann_8_close")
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

    // ---- Foods typed side by side, read by Plate's own reader (Boora's yes, Jan 2) ----

    private val line = "peanut butter on two sourdough with one banana and 500ml milk"
    private fun draft(text: String) = MixParser.parse(text, foods, search = { q -> cnf.search(q, 1).firstOrNull() })

    @Test fun separateFoodsAreRead() {
        val d = draft(line)
        assertEquals(listOf("Peanut butter", "Sourdough bread", "Banana", "Milk 2%"), d.items.map { it.label })
        assertTrue(d.unknown.isEmpty()); assertTrue(MixParser.separateFoods(line, d)); assertTrue(!MixParser.couldBlend(d))
        d.items[1].let { assertEquals(100f, it.grams, 0.1f); assertEquals(272, it.food.kcalFor(it.grams).toInt()); assertEquals(Mix.SOURDOUGH, it.food.name) }
        val rows = AnnapurnaFoods.of(line, d).lines.map { it.rows.single() }
        assertEquals("2 slices · 100 g", rows[1].label); assertEquals(16f, rows[0].amount, 1f); assertEquals("500 ml", rows[3].label); assertEquals(500f, rows[3].amount, 0.5f)
        // One thing made of them stays one thing.
        listOf("banana shake with milk and oats", "pizza with onion and corn", "rice with chicken and aloo", "2 egg omelette with cheese and toast")
            .forEach { assertTrue(it, !MixParser.separateFoods(it, draft(it))) }
        val oats = "1 banana, 40 g oats, 300 ml milk"
        assertTrue(MixParser.separateFoods(oats, draft(oats)) && MixParser.couldBlend(draft(oats)))
    }

    @Test fun sourdoughIsBread() {
        fun grams(t: String) = draft("$t, 1 banana").items.first().let { assertEquals(t, "Sourdough bread", it.label); it.grams }
        assertEquals(100f, grams("two sourdough"), 0.1f); assertEquals(100f, grams("2 slices sourdough toast"), 0.1f)
        assertEquals(50f, grams("1 slice sourdough"), 0.1f); assertEquals(100f, grams("sourdough"), 0.1f); assertEquals(80f, grams("80 g sourdough"), 0.1f)
        fun first(q: String) = Mix.sourdoughFirst(q, cnf.search(q, 20)) { cnf.byName(Mix.SOURDOUGH) }
        assertEquals(Mix.SOURDOUGH, first("sourdough").first().name); assertTrue(first("sourdough").none { it.name.startsWith("English muffin") })
        assertEquals(50f, first("sourdough").first().servingG, 0f)
        assertTrue(first("sourdough english muffin").any { it.name.startsWith("English muffin") })
    }

    @Test fun separateFoodsRows() { type(line); waitFor("2 slices · 100 g"); shot("several_light"); assertEquals(0, count("I read")); assertEquals(0, count("Matched by"))
        rule.onNodeWithContentDescription("Add Milk", substring = true).performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(500f, logged.single().second, 0.5f) }
    @Test fun separateFoodsDark() { type(line, dark = true); waitFor("2 slices · 100 g"); shot("several_dark") }
    @Test fun separateFoodsLargeText() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); type(line); waitFor("2 slices · 100 g"); shot("several_large_text") }
    @Test fun whatCouldBeAShakeKeepsItsBuilder() { type("1 banana, 40 g oats, 300 ml milk, 2 zorbix"); waitFor("1 medium banana"); waitFor("“zorbix”"); shot("several_blend")
        rule.onAllNodesWithText("Make it yourself").fetchSemanticsNodes().let { assertEquals(1, it.size) }
        rule.onNodeWithText("Make it yourself").performScrollTo().performClick(); waitFor("HOW I READ IT"); shot("several_builder")
        // The reading follows what's changed below it.
        assertEquals(1, count("Banana: 1 × medium")); rule.onNodeWithText("Large").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(0, count("Banana: 1 × medium")); assertEquals(1, count("Banana: 136 g")); shot("several_builder_changed") }

    @Test fun weighedRows() { type("2 roti, 200g paneer bhurji, chai without sugar"); waitFor("200 g"); waitFor("Chai without sugar"); waitFor("1 cup"); shot("ann_weighed") }

    @Test fun unsweetenedChai() { type("chai without sugar"); waitFor("Chai without sugar"); waitFor("1 cup"); shot("ann_unsweetened"); assertEquals(0, count("Matched by")) }

    @Test fun theSameFoodTwice() {
        val r = read("2 roti, dal tadka, 1 roti")
        val (a, b) = r.lines.first() to r.lines.last()
        assertEquals(a.rows[0].food.key, b.rows[0].food.key)
        assertTrue(a.key(a.rows[0].food) != b.key(b.rows[0].food)); assertEquals(a.rows[0].food.key, a.key(a.rows[0].food))
        val rest = runBlocking { com.mrboora.plate.data.RestFoods.read(app, "1 roti, dal tadka, 1 roti", Packs.state.value.foods, com.mrboora.plate.data.UsualAmount(emptyList(), Meal.LUNCH)) { Packs.search(it, abroad = true).foods } }
        assertEquals(3, rest.map { it.id }.distinct().size)
    }

    @Test fun aPizzaDoesntHideTheRest() {
        assertTrue(read("2 roti, dal tadka, 1 slice pizza").besides)
        assertTrue(!read("pizza with paneer and onion").besides); assertTrue(!read("mango shake with milk").besides)
    }

    @Test fun plusOnAChoiceIsRemembered() {
        type("burger"); waitFor("Which burger?")
        val first = read("burger").lines.single().rows[0].food
        rule.onNodeWithContentDescription("Add ${first.name}").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(mapOf("burger" to 1), AnnapurnaFoods.picks(app).mapValues { it.value.size })
    }
}
