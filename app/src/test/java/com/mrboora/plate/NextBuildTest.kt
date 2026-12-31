package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.Country
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MissedDays
import com.mrboora.plate.data.Mix
import com.mrboora.plate.data.MixParser
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.RestaurantFoods
import com.mrboora.plate.data.Sources
import com.mrboora.plate.data.Templates
import com.mrboora.plate.data.UsualTime
import com.mrboora.plate.ui.components.DishPicture
import com.mrboora.plate.ui.screens.AddFoodScreen
import com.mrboora.plate.ui.screens.DayLine
import com.mrboora.plate.ui.screens.LocalHomes
import com.mrboora.plate.ui.screens.ShakeBuilder
import com.mrboora.plate.ui.screens.TodayScreen
import com.mrboora.plate.ui.screens.UsualTimeBubble
import com.mrboora.plate.ui.screens.isPlateWord
import com.mrboora.plate.ui.screens.usualTitle
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** The final designs of Dec 23: amount box, who added it, dhaba, shakes by place, day line, usual time, pictures. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class NextBuildTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now()
    private fun at(hour: Int, minute: Int, day: LocalDate = today) = day.atTime(hour, minute).atZone(zone)
    private var ids = 0L
    private fun ate(name: String, time: ZonedDateTime, kcal: Float = 200f, grams: Float = 100f, brand: String = "", unit: String = "g") = FoodEntry(
        id = ++ids, day = time.toLocalDate().toEpochDay(), meal = Meal.LUNCH, name = name, brand = brand, grams = grams, kcal = kcal,
        protein = 8f, carbs = 25f, fat = 5f, createdAt = time.toInstant().toEpochMilli(), unit = unit, portion = grams,
    )

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent { PlateTheme(dark = dark) { Box(Modifier.fillMaxSize().background(Plate.colors.ground)) { content() } } }
        rule.waitForIdle()
    }
    private fun large() = org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
    private fun shot(name: String, settle: Boolean = true) {
        if (settle) { rule.mainClock.advanceTimeBy(800); rule.waitForIdle() }
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun waitFor(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    // ---- Usual time

    @Test fun usualTimeNeedsThreeDaysAtThisTime() {
        val now = at(16, 20)
        val past = (1L..3L).map { ate("Banana", at(16, 0, today.minusDays(it))) }
        assertEquals(listOf("Banana" to 3), UsualTime.find(past, now).map { it.last.name to it.days })
        assertTrue("two days", UsualTime.find(past.drop(1), now).isEmpty())
        assertTrue("another time", UsualTime.find(past, at(18, 0)).isEmpty())
        assertTrue("had it today", UsualTime.find(past + ate("Banana", at(9, 0)), now).isEmpty())
        assertTrue("filled in later", UsualTime.find(past.map { it.copy(day = it.day - 1) }, now).isEmpty())
        assertTrue("an estimate", UsualTime.find(past.map { it.copy(unit = MissedDays.UNIT) }, now).isEmpty())
        assertTrue("too long ago", UsualTime.find((20L..23L).map { ate("Banana", at(16, 0, today.minusDays(it))) }, now).isEmpty())
        assertEquals("Your 4:20 snack?", usualTitle(LocalTime.of(16, 20), Meal.SNACK))
    }

    private fun bubble(name: String, dark: Boolean) {
        val foods = listOf(UsualTime.Food(ate("Onion rings", at(16, 0), 300f, 85f, "Harvey's"), 5), UsualTime.Food(ate("Banana", at(16, 5), 105f, 118f), 4))
        val added = mutableListOf<Boolean>()
        var gone: Boolean? = null
        rule.mainClock.autoAdvance = false
        show(dark) { Box(Modifier.padding(bottom = 80.dp)) { UsualTimeBubble(foods, "Your 4:20 snack?", { _, on -> added += on }, { gone = it }, {}) } }
        if (!dark) { rule.mainClock.advanceTimeBy(120); shot("usual_time_growing", settle = false) }
        rule.mainClock.autoAdvance = true
        shot("usual_time$name")
        rule.onNodeWithContentDescription("Add Onion rings", substring = true).performClick()
        rule.waitForIdle()
        assertEquals(listOf(true), added)
        rule.onNodeWithText("Why these?").performClick()
        shot("usual_time_why$name")
        rule.onNodeWithContentDescription("Close").performClick()
        rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        assertEquals(true, gone)
    }
    @Test fun usualTimeBubble() = bubble("", false)
    @Test fun usualTimeBubbleDark() = bubble("_dark", true)
    @Test fun usualTimeBubbleLarge() { large(); bubble("_large", false) }

    // ---- Day line and dish pictures

    private val foods = listOf(
        ate("Eggs, boiled", at(8, 10), 140f, 100f), ate("Dal (lentil curry)", at(13, 5), 232f, 200f), ate("Roti / chapati", at(13, 6), 242f, 80f),
        ate("Basmati rice, cooked", at(13, 7), 208f, 160f), ate("Kachri chutney", at(13, 8), 25f, 30f), ate("Banana shake", at(16, 30), 263f, 400f),
    )
    private fun todayWith(name: String, dark: Boolean) {
        show(dark) {
            TodayScreen(profileOf(), Nutrition.targets(profileOf()), today.toEpochDay(), foods, 1250, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, {}, {}, {}, dayLine = true, pictures = true)
        }
        shot("today_day_line$name")
        rule.onNodeWithText("Kachri chutney").assertExists()
        shot("today_pictures$name")
    }
    private fun profileOf() = com.mrboora.plate.data.Profile(
        name = "Vishal", sex = com.mrboora.plate.data.Sex.MALE, age = 28, heightCm = 175f, weightKg = 80f, goalWeightKg = 75f,
        activity = com.mrboora.plate.data.Activity.entries[1], goal = com.mrboora.plate.data.Goal.LOSE, paceKgPerWeek = 0.5f, waterGoalMl = 2500,
    )
    @Test @Config(qualifiers = "w411dp-h1700dp-xxhdpi") fun todayLineAndPictures() = todayWith("", false)
    @Test @Config(qualifiers = "w411dp-h1700dp-xxhdpi") fun todayLineAndPicturesDark() = todayWith("_dark", true)
    @Test @Config(qualifiers = "w411dp-h2200dp-xxhdpi") fun todayLineAndPicturesLarge() { large(); todayWith("_large", false) }

    @Test fun theDayLineSaysWhatWasHad() {
        show { Column(Modifier.padding(top = 40.dp)) { DayLine(foods, now = LocalTime.of(14, 40)) } }
        rule.onNodeWithContentDescription("Dal (lentil curry) and 3 more, 1:05 PM").performClick()
        rule.waitForIdle()
        listOf("Dal", "Roti", "Basmati rice").forEach { rule.onNodeWithText("\u2022 $it", substring = true).assertExists() }
        rule.onNodeWithText("707", substring = true).assertExists()
        shot("day_line_tip")
        // By hours from today's midnight; one logged for another day than it was typed on has no known time.
        val around = com.mrboora.plate.ui.screens.loggedAround(
            listOf(ate("Now", at(9, 0)), ate("Then", at(21, 0, today.minusDays(1))), ate("Late", at(9, 0)).copy(day = today.minusDays(1).toEpochDay())), today,
        )
        assertEquals(listOf(-3f to "Then", 9f to "Now"), around.map { it.first to it.second.name })
    }

    /** Board DayLoop: the line carries on past midnight, says which day it's on, and Now goes back. */
    private fun loop(name: String, dark: Boolean) {
        val lately = listOf(ate("Rajma", at(21, 0, today.minusDays(1)), 300f, 200f))
        val now = today.toEpochDay()
        val day = mutableStateOf(now)
        show(dark) {
            val d = day.value
            TodayScreen(profileOf(), Nutrition.targets(profileOf()), d, if (d == now) foods else lately, 1250, PaddingValues(top = 24.dp, bottom = 16.dp), { day.value += it }, { day.value = now }, {}, {}, {}, dayLine = true, lately = if (d == now) lately else lately + foods, pictures = true)
        }
        val line = rule.onNodeWithContentDescription("Your day so far, 6 foods logged")
        fun drag(hours: Float) {
            var left = hours * 60 * rule.density.density
            while (kotlin.math.abs(left) > 1f) {
                val step = left.coerceIn(-900f, 900f)
                line.performTouchInput { val y = 3f; down(androidx.compose.ui.geometry.Offset(centerX - step / 2, y)); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(step / 10, 0f)) }; up() }
                left -= step
            }
            rule.waitForIdle()
        }
        val hour = LocalTime.now().let { it.hour + it.minute / 60f }
        drag(hour - 29f)
        rule.onNodeWithText("Tomorrow, ", substring = true).assertExists()
        // A day that hasn't come doesn't open.
        rule.onNodeWithText("Tomorrow, ", substring = true).performClick(); rule.waitForIdle()
        assertEquals(now, day.value)
        shot("day_loop_tomorrow$name")
        drag(34f)
        rule.onNodeWithText("Yesterday, ", substring = true).assertExists()
        rule.onNodeWithContentDescription("Rajma, 9:00 PM").assertExists()
        shot("day_loop_yesterday$name")
        rule.onNodeWithText("Now").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Yesterday, ", substring = true).assertDoesNotExist()
        // Board LineOpens: the day's name opens it, the line stays with it, and Now closes it again.
        drag(hour + 5f)
        rule.onNodeWithText("Yesterday, ", substring = true).performClick(); rule.waitForIdle()
        assertEquals(now - 1, day.value)
        rule.onNodeWithText("Now").assertDoesNotExist()
        line.assertExists()
        shot("line_opened$name")
        drag(24f)
        rule.onNodeWithText("Now").performClick(); rule.waitForIdle()
        assertEquals(now, day.value)
        rule.onNodeWithText("Now").assertDoesNotExist()
        // "Today" in the day's own row goes back as well, and the line with it.
        drag(hour + 5f)
        rule.onNodeWithText("Yesterday, ", substring = true).performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Go to today").performClick(); rule.waitForIdle()
        assertEquals(now, day.value)
        rule.onNodeWithText("Now").assertDoesNotExist()
        // The arrows open a day without the line, as before.
        rule.onNodeWithContentDescription("Previous day").performClick(); rule.waitForIdle()
        line.assertDoesNotExist()
    }
    @Test fun dayLoop() = loop("", false)
    @Test fun dayLoopDark() = loop("_dark", true)
    @Test fun dayLoopLarge() { large(); loop("_large", false) }

    /** Board DayIsland: it grows out of the dot, the date steps aside, another dot slides the neck, and a tap elsewhere closes it. */
    private fun island(name: String, dark: Boolean) {
        val now = LocalTime.now()
        // Around now, wherever that is, so both dots are on the screen.
        val a = maxOf(now.minusMinutes(150), LocalTime.of(0, 1)).takeIf { now.hour >= 3 } ?: LocalTime.of(0, 1)
        val two = listOf(ate("Dal (lentil curry)", at(a.hour, a.minute), 232f, 200f), ate("Masala chai", at(a.plusMinutes(75).hour, a.plusMinutes(75).minute), 105f, 200f))
        show(dark) {
            TodayScreen(profileOf(), Nutrition.targets(profileOf()), today.toEpochDay(), two, 1250, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, {}, {}, {}, dayLine = true, pictures = true)
        }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription("Dal (lentil curry), ${com.mrboora.plate.ui.screens.timeText(two[0])}").performClick()
        if (!dark) { rule.mainClock.advanceTimeBy(250); shot("day_island_growing", settle = false) }
        rule.mainClock.advanceTimeBy(1000)
        shot("day_island$name", settle = false)
        rule.onNodeWithContentDescription("Masala chai, ${com.mrboora.plate.ui.screens.timeText(two[1])}").performClick()
        if (!dark) { rule.mainClock.advanceTimeBy(250); shot("day_island_sliding", settle = false) }
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("Masala chai · ", substring = true).assertExists()
        shot("day_island_second$name", settle = false)
        rule.onNodeWithText("Good ", substring = true).performClick()
        rule.mainClock.advanceTimeBy(1200)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithText("Masala chai · ", substring = true).assertDoesNotExist()
    }
    /** Foods logged together are listed one under the other. */
    private fun several(name: String, dark: Boolean) {
        val t = LocalTime.now().let { if (it.hour >= 3) it.minusMinutes(90) else LocalTime.of(0, 1) }
        val three = listOf("Honey Cruller Donut", "Double Double Coffee (Medium)", "Chicken Wrap, Grilled").map { ate(it, at(t.hour, t.minute), 200f, 100f) }
        show(dark) {
            TodayScreen(profileOf(), Nutrition.targets(profileOf()), today.toEpochDay(), three, 1250, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, {}, {}, {}, dayLine = true)
        }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription("Honey Cruller Donut and 2 more, ${com.mrboora.plate.ui.screens.timeText(three[0])}").performClick()
        rule.mainClock.advanceTimeBy(1200)
        listOf("Honey Cruller Donut", "Double Double Coffee", "Chicken Wrap").forEach { rule.onNodeWithText("\u2022 $it", substring = true).assertExists() }
        shot("day_island_list$name", settle = false)
        rule.mainClock.autoAdvance = true
    }
    @Test fun dayIslandList() = several("", false)
    @Test fun dayIslandListDark() = several("_dark", true)

    @Test fun dayIsland() = island("", false)
    @Test fun dayIslandDark() = island("_dark", true)
    @Test fun dayIslandLarge() { large(); island("_large", false) }

    /** Board HeaderTight: a long name gets smaller, then only the first name, then dots. */
    private fun header(name: String, file: String) {
        show { TodayScreen(profileOf().copy(name = name), Nutrition.targets(profileOf()), today.toEpochDay(), foods, 1250, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, {}, {}, {}, dayLine = true) }
        shot(file)
    }
    @Test fun headerLongName() { header("Ananya Krishnamurthy", "header_long"); rule.onNodeWithText("ANANYA KRISHNAMURTHY").assertExists() }
    @Test fun headerFirstNameOnly() { header("Priyadarshini Ramaswamy Venkataraman", "header_first"); rule.onNodeWithText("PRIYADARSHINI").assertExists() }
    @Test fun headerOneLongWord() = header("Venkatalakshminarasimhacharyulu", "header_dots")
    @Test fun headerPastDay() {
        show { TodayScreen(profileOf(), Nutrition.targets(profileOf()), today.toEpochDay() - 2, foods, 1250, PaddingValues(top = 24.dp, bottom = 16.dp), {}, {}, {}, {}, {}, dayLine = true, updateVersion = "2.16.14") }
        shot("header_past_day")
    }

    /** Board ProfileTop: the pace that was chosen, and the one the date means. */
    @Test fun goalPaceWords() {
        val u = com.mrboora.plate.data.Units.Prefs()
        val p = profileOf()
        assertEquals("Your goal: lose 0.5 kg a week", com.mrboora.plate.ui.screens.goalLine(p, u))
        assertEquals("Your goal: stay at 75 kg", com.mrboora.plate.ui.screens.goalLine(p.copy(goal = com.mrboora.plate.data.Goal.MAINTAIN), u))
        // 5 kg in 50 days.
        assertEquals("0.7 kg a week", com.mrboora.plate.ui.screens.actualPace(p, 80f, 50L, 0L, u))
        assertEquals("1.0 kg a week", com.mrboora.plate.ui.screens.actualPace(p.copy(goal = com.mrboora.plate.data.Goal.GAIN, goalWeightKg = 90f), 80f, 70L, 0L, u))
        assertNull(com.mrboora.plate.ui.screens.actualPace(p, 80f, null, 0L, u))
    }

    @Test fun picturesOnlyForWhatTheyShow() {
        assertEquals(R.drawable.dish_roti, DishPicture.of("Roti / chapati"))
        assertEquals(R.drawable.dish_dal, DishPicture.of("Dal Makhani"))
        assertEquals(R.drawable.dish_rice, DishPicture.of("Basmati rice, cooked"))
        assertEquals(R.drawable.dish_shake, DishPicture.of("Banana & peanut butter shake"))
        assertEquals(R.drawable.dish_eggs, DishPicture.of("Egg"))
        listOf("Rice pudding", "Egg roll", "Eggplant, cooked", "Kachri chutney", "Banana", "Dal and rice").forEach { assertNull(it, DishPicture.of(it)) }
    }

    // ---- Amount box

    private fun amount(name: String, dark: Boolean) {
        var logged = 0f
        val jeera = FoodItem("Whole jeera", kcal100 = 375f, protein100 = 18f, carbs100 = 44f, fat100 = 22f, servingG = 100f, servingLabel = "100 g", origin = "Label")
        show(dark) { Column(Modifier.padding(top = 40.dp)) { com.mrboora.plate.ui.screens.AmountSheet(jeera, onDismiss = {}, inline = true) { _, g -> logged = g } } }
        shot("amount_box$name")
        rule.onNodeWithText("Exact amount").performClick()
        rule.waitForIdle()
        // It starts from the amount that was lit, and takes the number on the counter.
        rule.onNodeWithContentDescription("Exact amount in grams").performTextReplacement("37")
        shot("amount_box_typing$name")
        rule.onNodeWithText("Add").performClick()
        assertEquals(37f, logged, 0f)
    }
    @Test fun typeYourOwnGrams() = amount("", false)
    @Test fun typeYourOwnGramsDark() = amount("_dark", true)
    @Test fun typeYourOwnGramsLarge() { large(); amount("_large", false) }

    // ---- Who added it

    private val found = listOf(
        FoodItem("Rice pudding", kcal100 = 120f, protein100 = 3f, carbs100 = 20f, fat100 = 3f, servingG = 220f, servingLabel = "1 cup", origin = Sources.HEALTH_CANADA),
        FoodItem("Kheer", "Haryana", kcal100 = 134f, protein100 = 4f, carbs100 = 20f, fat100 = 4f, servingG = 180f, servingLabel = "1 bowl", origin = Sources.PACK),
        FoodItem("Kheer, less sugar", Sources.PLATE_LIST, kcal100 = 114f, protein100 = 4f, carbs100 = 15f, fat100 = 4f, servingG = 180f, servingLabel = "1 bowl", origin = Sources.MENU, estimated = "k"),
        FoodItem("Rice pudding cup", "Tim Hortons", kcal100 = 130f, protein100 = 3f, carbs100 = 20f, fat100 = 4f, servingG = 150f, servingLabel = "1 cup", origin = Sources.MENU),
        FoodItem("Hans rice pudding", kcal100 = 130f, protein100 = 3f, carbs100 = 20f, fat100 = 4f, servingG = 150f, servingLabel = "1 tub", origin = "Label", source = FoodItem.Source.CUSTOM),
    )

    @Test fun marksSayWhoWithoutNamingWhoAsked() {
        assertEquals(listOf("Health Canada", "@haryana", "@request", "menu", "@you"), found.map(Sources::mark))
        assertTrue("never show who asked" in Sources.about(found[2]).third)
        assertEquals("Tim Hortons menu", Sources.about(found[3]).first)
    }

    private val cnf = CanadianFoods(androidx.test.core.app.ApplicationProvider.getApplicationContext())
    private val parts: Map<String, FoodItem> = run {
        val names = (Mix.ALL_FRUITS + Mix.EXTRAS + Mix.ALL_BASES + Mix.TOPPINGS).map { it.second } + Mix.BERRY_PARTS + Mix.CRUST_FOODS + Templates.foodNames
        names.mapNotNull { n -> (cnf.byName(n) ?: FoodCatalog.foods.firstOrNull { it.name == n })?.let { n to it } }.toMap() +
            listOf(Mix.water, Mix.buffaloMilk, Mix.chaach).associateBy { it.name }
    }
    private val restaurants = RestaurantFoods(androidx.test.core.app.ApplicationProvider.getApplicationContext())
    private var saved: FoodItem? = null

    private fun search(text: String, dark: Boolean, results: List<FoodItem>) = show(dark) {
        AddFoodScreen(
            Meal.LUNCH, "Today", emptyList(),
            { q -> if (q == text) results else restaurants.search(q) }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
            { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, {},
            mixIngredients = { parts }, onSaveMix = { f, _ -> saved = f }, searchIngredients = { cnf.search(it, 12) },
            parseMix = { MixParser.parse(it, parts, { q -> cnf.search(q, 1).firstOrNull() }) }, startQuery = text, country = Country.CA,
            targets = com.mrboora.plate.data.Targets(2000, 115, 227, 59, 1500, 2000),
        )
    }

    private fun who(name: String, dark: Boolean) {
        search("pudding", dark, found)
        waitFor("@request")
        shot("who_added$name")
        rule.onAllNodesWithText("@request").onFirst().performClick()
        waitFor("Asked for by someone")
        shot("who_added_popup$name")
        rule.onNodeWithText("Got it").performClick()
    }
    @Test fun whoAdded() = who("", false)
    @Test fun whoAddedDark() = who("_dark", true)
    @Test fun whoAddedLarge() { large(); who("_large", false) }

    // ---- Dhaba

    @Test fun onlyTheWordOpensThePlate() {
        listOf("dhaba", "dabha", "Thali", "dhaba food ", "thali meal").forEach { assertTrue(it, isPlateWord(it)) }
        listOf("chicken thali", "dhaba dal", "thal").forEach { assertFalse(it, isPlateWord(it)) }
    }

    private fun dhaba(name: String, dark: Boolean) {
        search("dhaba", dark, emptyList())
        waitFor("Dhaba meal")
        shot("dhaba_search$name")
        rule.onNodeWithText("Dhaba meal").performClick()
        waitFor("Usual amounts, so an estimate")
        listOf("Rice", "Ghee", "Salad").forEach { rule.onNodeWithText(it).assertExists() }
        // Chosen: a ticked chip, and a row in the list. The rest are only chips.
        listOf("Dal", "Matar paneer", "Roti").forEach { rule.onNodeWithText("\u2713  $it").assertExists(); rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithContentDescription("More Rice").assertDoesNotExist()
        shot("dhaba_plate$name")
        // Search is in the bar itself.
        rule.onNodeWithContentDescription("Search dhaba food").performClick()
        waitFor("Tap a dish to add it")
        rule.onNodeWithContentDescription("Search dhaba food").performTextReplacement("naan")
        waitFor("Naan, whole wheat")
        rule.onNodeWithText("1 piece, about 260 kcal").assertExists()
        shot("dhaba_searching$name")
        rule.onNodeWithText("Naan").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Tap a dish to add it").assertDoesNotExist()
        rule.onNodeWithContentDescription("More Naan").assertExists()
        shot("dhaba_added$name")
    }
    @Test fun dhabaPlate() {
        dhaba("", false)
        // Rotis are counted, not weighed.
        fun rotis(n: String) = assertEquals(n, rule.onNodeWithContentDescription("Number of Roti").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        rotis("2")
        rule.onNodeWithContentDescription("More Roti").performClick()
        rotis("3")
        rule.onNodeWithContentDescription("Less Roti").performClick()
        // Down to none takes it off the plate.
        rule.onNodeWithContentDescription("Less Naan").performClick()
        rule.onNodeWithContentDescription("Less Naan").assertDoesNotExist()
        rule.onNodeWithText("Ghee").performClick()
        rule.onNodeWithContentDescription("Less Matar paneer").performClick()
        rule.onNodeWithText("Add to lunch").performClick()
        rule.waitForIdle()
        assertEquals("Dhaba meal", saved!!.name)
        // Dal 200 g, paneer 150 g, two rotis and a teaspoon of ghee.
        assertEquals(200f + 150f + 80f + 5f, saved!!.servingG, 1f)
        assertTrue(saved!!.isEstimate)
        // Next time those have the gold edge.
        assertEquals(setOf("Dal", "Matar paneer", "Roti", "Ghee"), com.mrboora.plate.ui.screens.PlateHad.load(rule.activity))
        val rice = FoodItem("Basmati rice, cooked", kcal100 = 130f, protein100 = 3f, carbs100 = 28f, fat100 = 0f, servingG = 160f, servingLabel = "1 cup")
        assertFalse(com.mrboora.plate.ui.screens.PlateHad.had("Rice", rice, emptySet(), setOf("Rice pudding")))
        assertTrue(com.mrboora.plate.ui.screens.PlateHad.had("Rice", rice, emptySet(), setOf("Rice, chicken & aloo")))
    }
    @Test fun dhabaPlateDark() = dhaba("_dark", true)
    @Test fun dhabaPlateLarge() { large(); dhaba("_large", false) }

    // ---- Shakes by place

    @Test fun shakeListsFollowThePlaces() {
        assertEquals(Mix.FRUITS + Mix.EXTRAS, Mix.fruits(setOf("CA")))
        assertEquals(Mix.BASES, Mix.bases(emptySet()))
        assertEquals("Banana, Mango, Chikoo, Papaya, Guava, Dates, Apple, Peanut butter, Oats", Mix.fruits(setOf("IN")).joinToString(", ") { it.first })
        assertTrue(Mix.fruits(setOf("CA", "IN")).map { it.first }.containsAll(listOf("Kiwi", "Chikoo")))
        assertEquals("Water", Mix.bases(setOf("CA", "IN")).last().first)
        // Every chip has a food with numbers behind it.
        (Mix.fruits(setOf("CA", "IN")) + Mix.bases(setOf("CA", "IN"))).filter { it.first != "Mixed berries" }.forEach { assertTrue(it.first, it.second in parts) }
    }

    @Test @Config(qualifiers = "w411dp-h1500dp-xxhdpi") fun shakeInIndia() {
        show { CompositionLocalProvider(LocalHomes provides setOf("IN")) { ShakeBuilder({ parts }, { emptyList() }, {}, { _, _ -> }, preview = parts) } }
        rule.onNodeWithText("Buffalo milk").performClick()
        shot("shake_india")
    }

    @Test @Config(qualifiers = "w411dp-h1500dp-xxhdpi") fun fruitHadBeforeHasAGoldEdge() {
        val had: suspend () -> Set<String> = { setOf("Mango", "Blueberries") }
        show { CompositionLocalProvider(com.mrboora.plate.ui.screens.LocalFruitsHad provides had) { ShakeBuilder({ parts }, { emptyList() }, {}, { _, _ -> }, preview = parts) } }
        shot("shake_gold_edge")
    }

    /** One frame from the middle of a food's row growing into its page. */
    @Test fun aFoodGrowsIntoItsPage() {
        show {
            AddFoodScreen(
                Meal.SNACK, "Today", listOf(FoodCatalog.foods.first { it.name == "Banana" }),
                { emptyList() }, { Result.success(emptyList()) }, { Result.success(null) }, { emptyList() }, { emptyList() }, { emptyList() },
                { null }, { _, _, _ -> }, {}, {}, { _, _ -> }, {},
            )
        }
        shot("food_grows_1_before")
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Banana").performClick()
        repeat(10) { rule.mainClock.advanceTimeByFrame() }
        shot("food_grows_2_middle", settle = false)
        rule.mainClock.autoAdvance = true
        shot("food_grows_3_after")
    }

    @Test fun oneMoreCountryComesAfterYours() {
        fun f(n: String, vararg c: String) = FoodItem(n, kcal100 = 1f, protein100 = 0f, carbs100 = 0f, fat100 = 0f, servingG = 1f, servingLabel = "", countries = c.toSet())
        val list = listOf(f("a", "US"), f("b", "IN"), f("c", "CA"))
        assertEquals(listOf("c", "b", "a"), Country.firstFor(list, "CA", "IN").map { it.name })
        assertEquals(listOf("b", "a", "c"), Country.firstFor(list, "GB", "IN").map { it.name })
    }
}
