package com.mrboora.plate

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.DishShare
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.HomemadeAmount
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Mix
import com.mrboora.plate.data.MixParser
import com.mrboora.plate.data.OrderShot
import com.mrboora.plate.data.RestaurantFoods
import com.mrboora.plate.data.SavedFood
import com.mrboora.plate.data.Templates
import com.mrboora.plate.data.YourWay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Nutrition's audit of 2.16.18 (Dec 29): the examples that went wrong. */
@RunWith(RobolectricTestRunner::class)
class AuditFixesTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val cnf by lazy { CanadianFoods(app) }
    private val foods by lazy {
        val names = (Mix.ALL_FRUITS + Mix.EXTRAS + Mix.ALL_BASES + Mix.TOPPINGS).map { it.second } + Mix.BERRY_PARTS + Mix.CRUST_FOODS + Templates.foodNames + Mix.TYPED.map { it.second }
        val m = names.mapNotNull { n -> (cnf.byName(n) ?: FoodCatalog.foods.firstOrNull { it.name == n })?.let { n to it } }.toMap().toMutableMap()
        m[Mix.MIXED_BERRIES] = Mix.mixedBerries(Mix.BERRY_PARTS.mapNotNull { m[it] })!!
        m[Mix.WATER] = Mix.water
        m
    }
    private fun read(text: String, usual: Map<String, String> = emptyMap()) = MixParser.parse(text, foods, { cnf.search(it, 1).firstOrNull() }, usual)
    private fun grams(text: String) = read(text).let { d -> assertTrue("$text: ${d.unknown}", d.unknown.isEmpty()); d.items.associate { it.label to it.grams } }

    private val menus by lazy { RestaurantFoods(app).apply { country = "CA" }.let { r -> r.chains().associate { it.name to OrderShot.menu(r.menu(it.name), "CA") } } }
    private fun order(vararg rows: String) = OrderShot.read(rows.mapIndexed { i, r -> OrderShot.Line(r, 0, i * 60, i * 60 + 40) }, menus).rows.map { it.food?.name ?: "? ${it.said}" }

    @Test fun theSubStaysOnTheOrder() {
        assertEquals("Italian B.M.T. Footlong Sub", order("Subway", "1x Footlong Italian B.M.T.", "Mayonnaise").first())
        assertEquals("Italian B.M.T. Footlong Sub", order("Subway", "1x Footlong Italian BMT").single())
        // Not on the menu: said so, never just its sauce.
        assertEquals("? Footlong Moon Sub", order("Subway", "1x Footlong Moon Sub", "Mayonnaise").first())
    }

    /** A delivery app that prints the calories after each name (Boora, Dec 31), without the person's own details. */
    @Test fun caloriesAfterTheName() {
        val rows = listOf(
            "1:01", "DOORDASH", "Sam Add a tip", "McDonald's", "3 Items Rate store",
            "2× McChicken [480.0 Cals]", "CA${"$"}18.38", "1× Happy Meal Lettuce & Tomato Snack Wrap", "w/ Apple Slices [230-340 Cals]", "CA${"$"}5.85",
            "Happy Meal Toy, Chocolate Milk [170.0 Cals]", "Subtotal CA${"$"}24.23", "Delivery Fee CA${"$"}3.99 CA${"$"}0.00", "Discount -CA${"$"}9.19", "Total CA${"$"}21.10",
            "Payment CA${"$"}21.10", "Visa....0000 · 12/30/2026 · 10:40 PM", "Address", "12 Example Maple Dr", "Leave at door",
        )
        val o = OrderShot.read(rows.mapIndexed { i, r -> OrderShot.Line(r, 0, i * 60, i * 60 + 40) }, menus, now = java.time.LocalDateTime.of(2026, 12, 31, 1, 2))
        assertEquals("McDonald's", o.chain)
        assertEquals(listOf("2 McChicken 480", "1 Lettuce and Tomato Snack Wrap Happy Meal 340"), o.rows.map { "${it.qty} ${it.food?.name} ${it.food?.kcal100?.toInt()}" })
        assertEquals(java.time.LocalDateTime.of(2026, 12, 30, 22, 40), o.time())
    }

    @Test fun ringsAreAnOrderOfThem() {
        assertEquals("Onion Rings (Regular)", order("Harvey's", "1x Onion Rings").single())
        assertEquals("Onion Rings (Large)", order("Harvey's", "1x Large Onion Rings").single())
        assertEquals("Onion Ring", order("Harvey's", "1x Onion Ring").single())
    }

    @Test fun aLassi() {
        val l = grams("mango lassi with 2 spoon sugar")
        assertEquals(setOf("Mango", "Sugar", "Yogurt", "Water"), l.keys)
        assertEquals(2 * 5f * 211.3f / 250f, l["Sugar"]!!, 0.1f)
        assertEquals(150f, l["Yogurt"]!!, 0.1f)
        assertEquals("Yogurt", read("mango lassi with 2 spoon sugar").base!!.label)
        assertEquals(150f, grams("mango lassi with dahi and 1 spoon honey")["Yogurt"]!!, 0.1f)
        // Typed amounts win, and nothing is poured on top.
        assertEquals(setOf("Mango", "Yogurt"), grams("mango lassi with 200 g dahi").keys)
        assertEquals(setOf("Mango", "Milk 2%"), grams("mango lassi with 1 cup milk").keys)
        assertFalse("Sugar" in grams("mango lassi without sugar"))
    }

    @Test fun aShake() {
        val s = grams("banana shake with 1 scoop whey")
        assertEquals(setOf("Banana", "Whey protein", "Milk 2%"), s.keys)
        assertEquals(30f, s["Whey protein"]!!, 0.1f)
        assertEquals(250f, read("banana shake with 1 scoop whey").base!!.ml!!, 0.5f)
        assertEquals(106f, foods.getValue("Beverage, protein powder, whey based, powder").kcalFor(30f), 1f)
        assertEquals("Milk 3.25%", read("banana shake with 1 spoon honey", mapOf("milk" to "Milk 3.25%")).base!!.label)
        // Juice by the glass, no coating mix, and no milk beside it.
        val j = grams("shake with orange juice and 1 banana")
        assertEquals(setOf("Orange juice", "Banana"), j.keys)
        assertEquals(263f, j["Orange juice"]!!, 1f)
        assertNull(read("banana smoothie with 1 scoop whey").base)
        assertNull(read("protein shake with 1 spoon honey").base)
        assertEquals(30f, grams("protein shake with 1 spoon honey")["Whey protein"]!!, 0.1f)
    }

    /** Found when nutrition ran the first fixes (Dec 30). */
    @Test fun wordsAboutTheDrink() {
        assertEquals(setOf("Sugar", "Yogurt", "Water"), grams("sweet lassi with 2 spoon sugar").keys)
        assertTrue(read("salted lassi").items.none { it.label != "Yogurt" && it.label != "Water" })
        assertEquals(setOf("Banana", "Milk 2%"), grams("thick banana shake with ice").keys)
        assertTrue(read("sugar cane juice").items.isEmpty())
        assertTrue(read("sugarcane juice").items.isEmpty())
        // Almonds are nuts, not almond butter.
        assertEquals(28f, grams("banana shake with 1 handful almonds")["Almonds"]!!, 0.1f)
        assertEquals(6f, grams("banana shake with 5 almonds")["Almonds"]!!, 0.1f)
        assertEquals(28f, grams("banana shake with badam")["Almonds"]!!, 0.1f)
        assertEquals("Almond drink", read("banana shake with 1 cup almond milk").base!!.label)
        assertFalse("Almonds" in grams("banana shake with 1 spoon almond butter"))
        // Berries by the cup, unless an amount was typed.
        for (b in listOf("strawberry" to "Strawberries", "blueberry" to "Blueberries", "mixed berry" to "Mixed berries")) assertEquals(150f, grams("${b.first} shake")[b.second]!!, 0.1f)
        assertTrue(grams("shake with 5 strawberries")["Strawberries"]!! < 100f)
        assertEquals(30f, grams("banana shake with 1 scoop vanilla protein")["Whey protein"]!!, 0.1f)
        assertEquals(30f, grams("banana shake with 1 scoop chocolate protein powder")["Whey protein"]!!, 0.1f)
        assertTrue("Soy protein" in grams("banana shake with 1 scoop vegan protein"))
        // The glasses are the drink's; a typed amount is the whole amount.
        val one = grams("mango lassi with 2 spoon sugar")
        val two = grams("2 glasses mango lassi with 2 spoon sugar")
        for (k in listOf("Mango", "Yogurt", "Water")) assertEquals(k, 2 * one[k]!!, two[k]!!, 0.1f)
        assertEquals(one["Sugar"]!!, two["Sugar"]!!, 0.1f)
        assertEquals(500f, read("2 glasses banana shake").base!!.ml!!, 0.5f)
        assertEquals(one["Mango"]!!, grams("1 glass mango lassi with 2 spoon sugar")["Mango"]!!, 0.1f)
    }

    @Test fun spoonsHandfulsAndSplashes() {
        val ghee = FoodItem("Ghee", kcal100 = 900f, protein100 = 0f, carbs100 = 0f, fat100 = 100f)
        assertEquals(9.2f, MixParser.amountFor("2 spoon ghee", ghee)!!.first, 0.1f)
        assertEquals(27.6f, MixParser.amountFor("2 tbsp ghee", ghee)!!.first, 0.1f)
        val almonds = FoodCatalog.foods.first { it.name == "Almonds" }
        assertEquals(28f, MixParser.amountFor("1 handful almonds", almonds)!!.first, 0.1f)
        assertEquals(150f, grams("2 roti with dahi")["Curd"]!!, 0.1f)
        val o = read("omelette with 2 eggs and milk")
        assertEquals(30f, o.items.first { it.label == "Milk" }.grams, 0.1f)
        assertNull(o.base)
        assertEquals(258f, read("omelette with 2 eggs and 1 glass milk").base!!.grams, 1f)
        val milk = foods.getValue("Milk, fluid, partly skimmed, 2% M.F.")
        assertEquals(258f, Mix.quickAmounts(milk).last().second, 1f)
    }

    @Test fun aSnackLeavesRoomForDinner() {
        val s = HomemadeAmount.DEFAULT_SHARES
        fun room(had: Set<Meal>, hour: Int, india: Boolean = false) = HomemadeAmount.budget(2000, 1100f, Meal.SNACK, s, HomemadeAmount.still(Meal.SNACK, had, hour, india))!!
        val day = setOf(Meal.BREAKFAST, Meal.LUNCH)
        assertEquals(225f, room(day, 16), 0.5f)            // 900 × 10 / 40
        assertEquals(900f, room(day + Meal.DINNER, 20), 0.5f)
        assertEquals(900f, room(day, 22), 0.5f)            // dinner time is over
        assertEquals(225f, room(day, 22, india = true), 0.5f)
        assertEquals(120f, room(setOf(Meal.BREAKFAST), 11), 0.5f) // lunch and dinner still to come
        assertEquals(675f, HomemadeAmount.budget(2000, 1100f, Meal.DINNER, s, HomemadeAmount.still(Meal.DINNER, day, 19, false))!!, 0.5f)
    }

    private fun dish(potato: Float) = Mix.build("Aloo sabji", listOf(Mix.Part(foods.getValue("Potato, flesh and skin, raw"), potato), Mix.Part(foods.getValue("Vegetable oil, canola"), 9f)), 1, "cup")

    private fun saved(f: FoodItem) = SavedFood(
        key = f.key, name = f.name, brand = f.brand, kcal100 = f.kcal100, protein100 = f.protein100, carbs100 = f.carbs100, fat100 = f.fat100,
        servingG = f.servingG, custom = true, lastUsed = 0L, perItem = f.perItem, recipe = f.recipe!!.encode(),
    )

    @Test fun aNewRecipeNeverReplacesAnOldOne() {
        val first = dish(171f)
        assertEquals("Aloo sabji", Mix.keepName(first, emptyList()).name)
        val saved = listOf(saved(first))
        assertEquals("Aloo sabji", Mix.keepName(dish(171f), saved).name)
        val second = Mix.keepName(dish(120f), saved)
        assertEquals("Aloo sabji 2", second.name)
        val both = saved + saved(second)
        assertEquals("Aloo sabji 2", Mix.keepName(dish(120f), both).name)
        assertEquals("Aloo sabji 3", Mix.keepName(dish(90f), both).name)
    }

    @Test fun aSentDishThatCantBeIsRefused() {
        val good = dish(171f)
        fun sent(f: FoodItem) = DishShare.read(DishShare.write(f))
        assertNotNull(sent(good))
        assertNull(sent(good.copy(kcal100 = 50f, protein100 = 200f, carbs100 = 300f, fat100 = 100f)))
        assertNull(sent(good.copy(kcal100 = 50f, servingG = 900f, protein100 = 200f, carbs100 = 300f, fat100 = 100f)))
        assertNull(sent(good.copy(kcal100 = 9000f)))
        // Fibre, alcohol and a number nobody knew are honest.
        assertNotNull(sent(good.copy(servingG = 60f, kcal100 = 90f, protein100 = 3f, carbs100 = 45f, fat100 = 1f, micros = mapOf("fibre" to 35f))))
        assertNotNull(sent(good.copy(servingG = 150f, kcal100 = 220f, protein100 = 0f, carbs100 = 5f, fat100 = 0f)))
        assertEquals("p", sent(good.copy(unknown = "p"))!!.unknown)
    }

    @Test fun whatIsMissingStaysMissing() {
        fun f(kcal: Float, unknown: String = "") = FoodItem("x", kcal100 = kcal, protein100 = if ('p' in unknown) 0f else 5f, carbs100 = 5f, fat100 = 5f, unknown = unknown)
        assertEquals("", Mix.build("a", listOf(Mix.Part(f(100f), 200f), Mix.Part(f(100f, "p"), 5f)), 1).unknown)
        assertEquals("p", Mix.build("a", listOf(Mix.Part(f(100f), 200f), Mix.Part(f(100f, "p"), 50f)), 1).unknown)
        val base = YourWay.Nut.of(f(100f, "c"), 100f)
        assertEquals("c", YourWay.food("My x", "Your way", "serving", base + YourWay.Nut.of(f(50f), 10f)).unknown)
    }

    /** Nutrition's rules for typed toast and bread (Dec 31). */
    @Test fun typedToastAndBread() {
        listOf(
            "1 slice toast" to mapOf("Brown bread" to 32f, "Butter" to 5f), "3 toast" to mapOf("Brown bread" to 96f, "Butter" to 5f), "toast" to mapOf("Brown bread" to 64f, "Butter" to 5f),
            "2 eggs with 1 toast" to mapOf("Brown bread" to 32f, "Egg" to 100f), "1 toast with 2 eggs" to mapOf("Brown bread" to 32f, "Egg" to 100f),
            "2 eggs with 1 slice of toast" to mapOf("Brown bread" to 32f, "Egg" to 100f), "2 eggs and 1 slice bread" to mapOf("Brown bread" to 32f, "Egg" to 100f),
            "2 eggs and 2 slices of bread" to mapOf("Brown bread" to 64f, "Egg" to 100f), "toast with 3 eggs" to mapOf("Brown bread" to 64f, "Egg" to 150f),
            "toast with peanut butter" to mapOf("Brown bread" to 64f, "Peanut butter" to 16f), "toast with almond butter" to mapOf("Brown bread" to 64f, "Almond butter" to 16f),
            "toast with butter" to mapOf("Brown bread" to 64f, "Butter" to 5f), "toast with butter and peanut butter" to mapOf("Brown bread" to 64f, "Butter" to 5f, "Peanut butter" to 16f),
            "sandwich with 3 slices bread and cheese" to mapOf("Brown bread" to 96f, "Cheese" to 28f), "1 sandwich with 2 slices cheese" to mapOf("Brown bread" to 64f, "Cheese" to 56f),
        ).forEach { (text, want) -> assertEquals(text, want, grams(text)) }
        assertTrue(read("omelette with 2 slices bread").items.any { it.food.name == "Bread, whole wheat" && it.grams == 64f })
    }

    @Test fun berriesHaveVitamins() {
        val b = foods.getValue(Mix.MIXED_BERRIES)
        assertTrue(b.micros.size >= 10)
        val c = Mix.BERRY_PARTS.map { foods.getValue(it).micros.getValue("vitC") }.average().toFloat()
        assertEquals(c, b.micros.getValue("vitC"), 0.01f)
    }
}
