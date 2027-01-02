package com.mrboora.plate

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Packs
import com.mrboora.plate.data.Portions
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.screens.PackLine
import com.mrboora.plate.ui.screens.WhichFoodsSheet
import com.mrboora.plate.ui.screens.OpenRow
import com.mrboora.plate.ui.screens.ProfileSheet
import com.mrboora.plate.ui.screens.YourFoodsChoices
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
import java.io.IOException

/** Food packs, with the real files from packs/ standing in for the download. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PacksTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val realFetch = Packs.fetch
    private val files = File("../packs")
    private fun fromRepo(path: String) = File(files, path).readBytes()
    private val manifest get() = fromRepo("manifest.json").decodeToString()
    private val version get() = org.json.JSONObject(manifest).getJSONArray("packs").getJSONObject(0).getInt("version")
    /** The repository's pack is made for the next build; the test's version may still be this one. */
    private fun served(path: String): ByteArray =
        if (path == "manifest.json") manifest.replace(Regex("\"minApp\": \\d+"), "\"minApp\": 1").toByteArray() else fromRepo(path)

    @Before fun start() { Packs.fetch = ::served; Packs.remove(app, "IN-HR"); Packs.remove(app, "IN"); com.mrboora.plate.data.Country.set(app, "CA"); com.mrboora.plate.data.Country.setExtra(app, ""); Packs.load(app); Packs.seen() }
    @After fun stop() { Packs.remove(app, "IN-HR"); Packs.remove(app, "IN"); Packs.seen(); Packs.fetch = realFetch }

    /** Haryana alone, with India taken out. */
    private fun haryana() { Packs.add(app, "IN-HR"); Packs.remove(app, "IN"); assertTrue(runBlocking { Packs.sync(app) }) }
    /** As on a phone that never took India out: a state brings the whole country's foods. */
    private fun india(id: String = "IN-HR") {
        app.getSharedPreferences("plate_packs", Context.MODE_PRIVATE).edit().clear().commit()
        Packs.add(app, id); assertTrue(runBlocking { Packs.sync(app) })
    }
    private fun names(q: String) = Packs.search(q).foods.map { it.name }

    @Test fun theEverydayFoodTypedGoesFirst() {
        fun food(name: String, brand: String = "") = com.mrboora.plate.data.FoodItem(name, brand, kcal100 = 89f, protein100 = 1f, carbs100 = 22f, fat100 = 0f)
        val kela = food("Kela", "India"); val dq = food("Banana", "Dairy Queen"); val plain = food("Banana"); val skin = food("Banana skin")
        assertEquals(listOf(plain, kela, dq, skin), Packs.plainFirst("banana", listOf(kela), listOf(kela, dq, plain, skin)))
        // Your place's own food with that very name stays on top, and nothing moves for other words.
        val mine = food("Banana", "India")
        assertEquals(listOf(mine, plain), Packs.plainFirst("Banana", listOf(mine), listOf(mine, plain)))
        assertEquals(listOf(kela, plain), Packs.plainFirst("kela", listOf(kela), listOf(kela, plain)))
    }

    @Test fun dalIsNotDalia() {
        haryana()
        val found = Packs.search("dal")
        val top = found.foods.take(found.first).map { it.name.lowercase() }
        assertTrue(top.toString(), top.isNotEmpty() && top.none { "dalia" in it })
        assertTrue(names("dal").any { "dalia" in it.lowercase() })
        assertTrue(names("dalia").first().lowercase().contains("dalia"))
    }

    // ---- Download ----

    @Test fun aPlaceIsDownloadedOnceAndKept() {
        Packs.add(app, "IN-HR"); Packs.remove(app, "IN")
        assertEquals("Getting Haryana foods…", Packs.state.value.line)
        assertTrue(runBlocking { Packs.sync(app) })
        assertEquals("Haryana foods are ready", Packs.state.value.line)
        assertEquals(35, Packs.state.value.foods.size)
        // Offline later, and after a restart: still here, nothing to say.
        Packs.fetch = { throw IOException("offline") }
        Packs.seen(); Packs.load(app)
        assertEquals(35, Packs.state.value.foods.size)
        assertNull(Packs.state.value.line)
        assertFalse(runBlocking { Packs.sync(app) })
        assertEquals(35, Packs.state.value.foods.size)
    }

    @Test fun offlineItWaitsAndThenArrives() {
        Packs.fetch = { throw IOException("offline") }
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        org.robolectric.Shadows.shadowOf(cm).setDefaultNetworkActive(false)
        org.robolectric.Shadows.shadowOf(cm).setActiveNetworkInfo(null)
        Packs.add(app, "IN-HR")
        assertEquals("Haryana foods will arrive when you're online.", Packs.state.value.line)
        assertFalse(runBlocking { Packs.sync(app) })
        Packs.fetch = ::served
        assertTrue(runBlocking { Packs.sync(app) })
        assertEquals("Haryana foods are ready", Packs.state.value.line)
    }

    /** A cut-off or changed file is refused, and the copy on the phone stays. */
    @Test fun aBadDownloadNeverReplacesAGoodOne() {
        haryana()
        val newer = { path: String -> if (path == "manifest.json") served(path).decodeToString().replace("\"version\": $version", "\"version\": ${version + 1}").toByteArray() else served(path) }
        Packs.fetch = { p -> if (p.endsWith("foods.csv")) newer(p).copyOf(900) else newer(p) }
        assertFalse(runBlocking { Packs.sync(app) })
        assertEquals(35, Packs.state.value.foods.size)
        assertTrue(names("saag").isNotEmpty())
        // The whole file next time: taken, and not announced as if it were new.
        Packs.seen(); Packs.fetch = newer
        assertTrue(runBlocking { Packs.sync(app) })
        assertNull(Packs.state.value.line)
    }

    @Test fun aPackForANewerPlateIsLeftAlone() {
        Packs.fetch = { p -> if (p == "manifest.json") manifest.replace(Regex("\"minApp\": \\d+"), "\"minApp\": 9999").toByteArray() else served(p) }
        Packs.add(app, "IN-HR")
        assertTrue(runBlocking { Packs.sync(app) })
        assertTrue(Packs.state.value.foods.isEmpty())
    }

    @Test fun removingAPlaceTakesItsFoodsOut() {
        haryana()
        Packs.remove(app, "IN-HR")
        assertTrue(names("saag").isEmpty())
        assertEquals("Canada", Packs.state.value.summary("CA", ""))
    }

    @Test fun indiaIsAskedOnce() {
        app.getSharedPreferences("plate_packs", Context.MODE_PRIVATE).edit().clear().commit()
        assertFalse(Packs.shouldAsk(app, "CA"))
        assertTrue(Packs.shouldAsk(app, "IN"))
        Packs.asked(app)
        assertFalse(Packs.shouldAsk(app, "IN"))
    }

    // ---- Search ----

    @Test fun foundByEveryName() {
        haryana()
        assertEquals("Sarson ka saag", names("saag").first())
        assertEquals("Sarson ka saag", names("सरसों का साग").first())
        assertEquals("Sarson ka saag", names("mustard greens").first())
        assertEquals("Bajre ki roti", names("bajra roti").first())
        assertTrue("chapati" + names("chapati"), "Gehu ki roti" in names("chapati"))
        assertTrue(names("pizza").isEmpty())
        // "milk" is only in the English name of buffalo milk, so the everyday milks stay above it.
        assertEquals(0, Packs.search("milk", abroad = true).first)
        assertTrue("Bhains ka doodh" in names("milk"))
    }

    /** Hindi typed with another keyboard: a separate nukta, or chandrabindu for the dot. */
    /** Dec 22 test: saag showed twice, and "sag" didn't find it. */
    @Test fun saagOnceAndBySag() {
        haryana()
        val groups = com.mrboora.plate.data.Spelling.parseTwins(java.io.File("src/main/assets/spelling_twins.txt").readLines())
        val variants = com.mrboora.plate.data.Spelling.twins("sag", groups)
        assertTrue("saag" in variants)
        val mine = variants.flatMap { Packs.search(it).foods }
        assertTrue(mine.any { it.name == "Sarson ka saag" })
        val builtIn = com.mrboora.plate.data.FoodItem("Sarson ka Saag", com.mrboora.plate.data.RestaurantFoods.BOWL_DISHES, 69f, 2.2f, 5.4f, 4.2f, 250f)
        val own = builtIn.copy(brand = "")
        assertEquals(listOf(own), Packs.withoutTwins(listOf(builtIn, own), mine))
    }

    @Test fun hindiSpellingsAreTheSame() {
        assertEquals(Packs.plain("राब\u095Cी"), Packs.plain("राब\u0921\u093Cी"))
        assertEquals(Packs.plain("मूँग"), Packs.plain("मूंग"))
    }

    // ---- All of India ----

    @Test fun haryanaBringsIndiaAndWins() {
        india()
        assertEquals(listOf("IN-HR", "IN"), Packs.state.value.chosen.map { it.id })
        val foods = Packs.state.value.foods
        assertTrue("${foods.size}", foods.size > 850)
        assertEquals("Haryana", foods.first { it.id == "kadhi" }.food.brand)
        assertEquals(foods.size, foods.map { it.id }.toSet().size)
        assertEquals("Jeera chawal", names("jeera chawal").first())
        // Taken out by hand, it stays out.
        Packs.remove(app, "IN"); assertTrue(runBlocking { Packs.sync(app) })
        assertEquals(35, Packs.state.value.foods.size)
    }

    /** 2.16.17 test: both were taken out, then Haryana was added, and India's foods stayed away. */
    @Test fun addingHaryanaAfreshBringsIndiaAgain() {
        india()
        Packs.remove(app, "IN"); Packs.remove(app, "IN-HR")
        assertTrue(Packs.state.value.chosen.isEmpty())
        Packs.add(app, "IN-HR"); assertTrue(runBlocking { Packs.sync(app) })
        assertEquals(listOf("IN-HR", "IN"), Packs.state.value.chosen.map { it.id })
    }

    @Test fun indiaAlone() {
        india("IN")
        assertEquals(listOf("India"), Packs.state.value.chosen.map { it.name })
        assertEquals("Bajre ki roti", names("bajra roti").first())
        val all = Packs.state.value.foods.associateBy { it.id }
        assertEquals("ghee", Packs.addOnFor(all.getValue("gehu_roti"))?.id)
        assertEquals("Gehu ki roti", names("phulka").first())
        assertEquals("Kulcha", names("kulcha").first())
        assertEquals("Gur", names("jaggery").first())
        assertEquals("Pyaaz", names("kanda").first())
        assertEquals("Maggi", names("maggi noodles").first())
        assertEquals("Lapsi", names("lapsi").first())
        // Two typed names with a common word never push everything else out.
        assertTrue(Packs.search("dal").first <= 8)
    }

    @Test fun indiasDrinksAreInMl() {
        india("IN")
        val wrong = Packs.state.value.foods.filter { it.drink != Portions.isDrink(it.food) }.map { "${it.id} ${it.drink}" }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun indiasMilks() {
        india()
        val milk = com.mrboora.plate.data.MilkKinds
        val buffalo = Packs.state.value.foods.first { it.id == "bhains_ka_doodh" }.food
        assertTrue(milk.isMilk(buffalo))
        val kinds = milk.of(buffalo, emptyList(), { null }, india = true)!!
        assertEquals(kinds.map { it.first }.toString(), 7, kinds.size)
        assertEquals(buffalo.name, kinds.first().first)
        // Someone else's milk in Canada still gets Health Canada's.
        assertFalse(milk.isMilk(Packs.state.value.foods.first { it.id == "badam_doodh" }.food))
    }

    /** What people will type, for reading through (docs/screenshots/review/india_search.txt). */
    @Test fun indiaSearches() {
        india()
        val out = listOf(
            "dal", "roti", "chicken", "rice", "chawal", "paneer", "aloo", "milk", "doodh", "chai", "tea", "paratha", "dosa", "idli", "biryani", "rajma", "chole",
            "samosa", "sabji", "boiled egg", "yogurt", "white rice", "plain rice", "black tea", "banana", "egg", "anda", "curd", "dahi", "lassi", "poha", "upma", "maggi", "halwa", "gulab jamun", "butter chicken", "palak paneer", "naan", "thali", "khichdi", "curry", "bhindi", "ladyfinger", "okra", "pakora",
        ).joinToString("\n") { q -> Packs.search(q).let { h -> "$q [${h.first} of ${h.foods.size}]: " + h.foods.take(9).joinToString(" · ") { it.name + "/" + it.kcalFor(it.servingG).toInt() } } }
        val t = System.nanoTime(); repeat(20) { Packs.search("butter chicken") }
        File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
            .resolve("india_search.txt").writeText("$out\n${(System.nanoTime() - t) / 20_000_000} ms a search\n")
        assertEquals("Butter chicken", names("butter chicken").first())
        assertTrue(names("rice").take(6).toString(), "Ubla chawal" in names("rice").take(6))
        // In Canada, India's many chicken dishes wait behind the common ones.
        assertEquals(0, Packs.search("chicken", abroad = true).first)
        assertTrue(Packs.search("butter chicken", abroad = true).first > 0)
    }

    @Test fun indiasSaltLimit() {
        val goals = com.mrboora.plate.data.NutrientGoals
        val m = com.mrboora.plate.data.Micro.SODIUM
        assertEquals(2000f, goals.forPerson(emptyList(), com.mrboora.plate.data.Sex.MALE, 30, 2000, india = true).target(m))
        assertEquals(2300f, goals.forPerson(emptyList(), com.mrboora.plate.data.Sex.MALE, 30, 2000).target(m))
        assertTrue(com.mrboora.plate.data.NutrientsDay.footer(0, goals.forPerson(emptyList(), null, 30, 2000, india = true)).endsWith("Salt limit: World Health Organization."))
    }

    // ---- Amounts ----

    @Test fun drinksAreInMlAndTheRestInGrams() {
        haryana()
        Packs.state.value.foods.forEach { assertEquals(it.food.name, it.drink, Portions.isDrink(it.food)) }
        Packs.state.value.foods.forEach { assertEquals(it.food.name, it.serving to it.servingG, Portions.usual(it.food)) }
    }

    @Test fun amountsInWords() {
        haryana()
        val all = Packs.state.value.foods.associateBy { it.id }
        assertEquals("½ bowl", all.getValue("sarson_saag").amountText(0.5f))
        assertEquals("1½ bowls", all.getValue("sarson_saag").amountText(1.5f))
        assertEquals("¼ bowl", all.getValue("sarson_saag").amountText(0.25f)); assertEquals("1.7 bowls", all.getValue("sarson_saag").amountText(1.7f))
        assertEquals("2 rotis", all.getValue("bajra_roti").amountText(2f))
        assertEquals("2 glasses", all.getValue("lassi").amountText(2f))
        assertEquals("3 pieces", all.getValue("golgappa").amountText(0.5f))
        assertEquals("3 tsp", all.getValue("ghee").amountText(3f))
    }

    @Test fun gheeIsAddedIntoOneRow() {
        haryana()
        val all = Packs.state.value.foods.associateBy { it.id }
        val saag = all.getValue("sarson_saag"); val ghee = Packs.addOnFor(saag)!!
        assertNull(Packs.addOnFor(all.getValue("lassi")))
        val both = Packs.with(saag, 200f, ghee, 5f)
        assertEquals("Sarson ka saag with ghee", both.name)
        assertEquals(saag.food.kcalFor(200f) + 45f, both.kcalFor(205f), 0.5f)
        assertEquals(saag.food.fatFor(200f) + 5f, both.fatFor(205f), 0.05f)
        assertEquals(saag.food.micros.getValue("satfat") * 2 + 3f, both.micros.getValue("satfat") * 2.05f, 0.05f)
    }

    // ---- Screens ----

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent { PlateTheme(dark = dark) { Box(Modifier.fillMaxSize().background(Plate.colors.ground)) { content() } } }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeBy(600)
        rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(text: String) =
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private var logged: Pair<FoodItem, Float>? = null
    private var kept: FoodItem? = null

    private fun search(text: String, dark: Boolean = false) = show(dark) {
        AddFoodScreen(
            Meal.LUNCH, "Today", emptyList(),
            { Packs.search(it).foods }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
            { null }, { _, _, _ -> }, {}, {}, { f, g -> logged = f to g }, {},
            onAddWith = { plain, f, g -> kept = plain; logged = f to g }, startQuery = text,
        )
    }

    /** The licence of paneer's numbers (UK CoFID) asks for a line: behind the @ of paneer and every dish with it. */
    private fun credit(dark: Boolean, name: String) {
        india()
        fun food(id: String) = Packs.state.value.foods.first { it.id == id }.food
        listOf("paneer_plain", "matar_paneer", "sandesh", "punjabi_thali").forEach { assertTrue(it, com.mrboora.plate.data.Sources.credit(food(it)) != null) }
        assertTrue("brand's label" in com.mrboora.plate.data.Sources.about(food("doodh_toned")).second)
        assertTrue("recipe" in com.mrboora.plate.data.Sources.about(food("matar_paneer")).second)
        listOf("kheer", "doodh_toned", "aloo_sabji").forEach { assertTrue(it, com.mrboora.plate.data.Sources.credit(food(it)) == null) }
        search("matar paneer", dark)
        waitFor("Matar paneer")
        rule.onAllNodesWithText("@india").onFirst().performClick()
        waitFor("UK government food table")
        waitFor("Open Government Licence v3.0")
        shot("packs_credit$name")
    }
    @Test fun paneerNamesItsLicence() = credit(false, "")
    @Test fun paneerNamesItsLicenceDark() = credit(true, "_dark")

    @Test fun paneerHasItsIronAndFibre() {
        india()
        val paneer = Packs.state.value.foods.first { it.id == "matar_paneer" }.food
        // Everything a dhaba meal's "No info" was about.
        assertTrue(paneer.micros.toString(), paneer.micros.size >= 12)
        val dhaba = runBlocking { com.mrboora.plate.ui.screens.dhabaPlate(emptyMap()) { null } }
        assertEquals(listOf("Matar paneer"), dhaba.rows.map { it.label })
        assertEquals(paneer, dhaba.rows.single().food)
    }

    private fun openSaag(dark: Boolean, name: String) {
        haryana()
        search("saag", dark)
        waitFor("Sarson ka saag")
        shot("packs_search$name")
        rule.onNodeWithText("Sarson ka saag").performClick()
        waitFor("Ghee on top")
    }

    private fun aFood(dark: Boolean, name: String) {
        openSaag(dark, name)
        rule.onNodeWithText("Estimate, not checked yet").assertExists()
        rule.onNodeWithText("1 tsp").performScrollTo().performClick()
        shot("packs_food$name")
        rule.onNodeWithText("Add to lunch").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("Sarson ka saag", kept!!.name)
        assertEquals("Sarson ka saag with ghee", logged!!.first.name)
        assertEquals(205f, logged!!.second, 0.01f)
    }
    @Test fun aFoodWithGhee() = aFood(false, "")
    @Test fun aFoodWithGheeDark() = aFood(true, "_dark")
    @Test fun aFoodWithGheeInLargeText() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); aFood(false, "_large_text") }

    @Test fun halfABowlIsTheLeast() {
        openSaag(false, "")
        rule.onNodeWithText("½ bowl").performScrollTo().performClick()
        rule.onNodeWithText("Add to lunch").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("Sarson ka saag" to 100f, logged!!.first.name to logged!!.second)
        assertNull(kept)
    }

    @Test fun nothingFoundWhileThePackIsComing() {
        Packs.fetch = { throw IOException("offline") }
        Packs.add(app, "IN-HR")
        search("saag")
        waitFor("Haryana foods are on the way. Yours may be in there.")
        rule.onNodeWithText("Getting Haryana foods…").assertExists()
        shot("packs_on_the_way")
    }

    private fun ask(dark: Boolean, name: String) {
        var picked = false
        show(dark) { WhichFoodsSheet(Packs.places.first(), { picked = true }, {}, {}) }
        waitFor("Which foods are yours?")
        shot("packs_ask$name")
        rule.onNodeWithText("HARYANA").performScrollTo().performClick()
        assertTrue(picked)
    }
    @Test fun whichFoods() = ask(false, "")
    @Test fun whichFoodsDark() = ask(true, "_dark")
    @Test fun whichFoodsInLargeText() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); ask(false, "_large_text") }

    @Test fun anotherState() {
        var asked = ""
        show { WhichFoodsSheet(Packs.places.first(), {}, {}, { asked = it }) }
        rule.onNodeWithText("Another state").performClick()
        waitFor("Your state")
        rule.onNodeWithText("Ask for my state").assertIsNotEnabled()
        rule.onNodeWithText("Type your state").performTextInput("Punjab")
        shot("packs_state")
        rule.onNodeWithText("Ask for my state").performClick()
        assertEquals("Punjab", asked)
    }

    private fun places(dark: Boolean, name: String) {
        show(dark) {
            val packs by Packs.state.collectAsState()
            Column(Modifier.padding(16.dp)) {
                PackLine(packs, pill = true)
                // Profile's row and its pop-up.
                var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                OpenRow("Your foods", packs.summary("CA", "IN")) { open = true }
                if (open) ProfileSheet("Your foods", { open = false }) {
                    YourFoodsChoices(packs, "CA", "IN", {}, { Packs.add(app, it) }, { Packs.remove(app, it) })
                }
            }
        }
        rule.onNodeWithText("Canada, India").assertExists()
        rule.onNodeWithText("Your foods").performClick()
        waitFor("+ Haryana foods")
        rule.onNodeWithText("Its menus and beers are on.", substring = true).assertExists()
        rule.onNodeWithText("+ Haryana foods").performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("✓ Haryana", substring = true).fetchSemanticsNodes().isNotEmpty() }
        shot("packs_places$name")
        rule.onNodeWithContentDescription("Close").performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("✓ Haryana", substring = true).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Canada, India (Haryana)").assertExists()
        rule.onNodeWithText("Common", substring = true).assertDoesNotExist()
    }
    /** The old "Canada" switch turns into countries once, keeping what was on. */
    @Test fun theOldSwitchBecomesCountries() {
        val Country = com.mrboora.plate.data.Country
        fun fresh() { app.getSharedPreferences("plate_packs", Context.MODE_PRIVATE).edit().clear().commit(); Country.setExtra(app, "") }
        // Haryana on, India never added: India comes as the added country.
        fresh(); Packs.add(app, "IN-HR"); Country.setExtra(app, ""); Packs.tidy(app)
        assertEquals("IN", Country.extra(app))
        // India added with its foods off: turned on.
        fresh(); Country.setExtra(app, "IN"); Packs.tidy(app); Packs.load(app)
        assertTrue(Packs.state.value.chosen.any { it.id == "IN" })
        assertEquals("Canada, India", Packs.state.value.summary("CA", "IN"))
        // A phone from somewhere else had Canada's foods: still has them, once.
        fresh(); Packs.remove(app, "IN"); Country.set(app, "GB"); Packs.tidy(app); Packs.load(app)
        assertEquals("CA", Country.extra(app)); assertTrue(Packs.state.value.canada)
        Country.setExtra(app, ""); Packs.tidy(app); Packs.load(app)
        assertFalse(Packs.state.value.canada)
    }
    @Test fun places() = places(false, "")
    @Test fun placesDark() = places(true, "_dark")
    @Test fun placesInLargeText() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); places(false, "_large_text") }

    @Test fun thePillOnToday() {
        Packs.add(app, "IN-HR")
        show { val packs by Packs.state.collectAsState(); Column(Modifier.padding(16.dp)) { PackLine(packs, pill = true) } }
        rule.onNodeWithText("Getting Haryana foods…").assertIsDisplayed()
        shot("packs_pill")
    }
}
