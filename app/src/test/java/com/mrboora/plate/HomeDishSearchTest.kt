package com.mrboora.plate

import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Mix
import com.mrboora.plate.data.MixParser
import com.mrboora.plate.data.Templates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A home meal typed without "sabji" or "stew" (2.16.9 test) is a cooked dish, not a shake. */
@RunWith(RobolectricTestRunner::class)
class HomeDishSearchTest {
    private val cnf = CanadianFoods(androidx.test.core.app.ApplicationProvider.getApplicationContext())
    private val foods: Map<String, FoodItem> = run {
        val names = (Mix.ALL_FRUITS + Mix.EXTRAS + Mix.ALL_BASES + Mix.TOPPINGS).map { it.second } + Mix.CRUST_FOODS + Templates.foodNames
        names.mapNotNull { n -> (cnf.byName(n) ?: FoodCatalog.foods.firstOrNull { it.name == n })?.let { n to it } }.toMap() + (Mix.WATER to Mix.water)
    }

    private fun parse(text: String) = MixParser.parse(text, foods, { cnf.search(it, 1).firstOrNull() })

    @Test
    fun riceChickenAlooGajarIsAHomeDish() {
        val text = "rice with chicken breast and aloo and gajar"
        assertTrue(MixParser.looksLikeMix(text))
        val d = parse(text)
        assertEquals("meal", d.template?.id)
        assertEquals(listOf("Rice", "Chicken", "Potato", "Carrot", "Oil"), d.items.map { it.label })
        assertEquals(listOf(160f, 120f, 150f, 60f, 9f), d.items.map { it.grams })
        assertTrue(d.unknown.toString(), d.unknown.isEmpty())
    }

    @Test
    fun shakesStayShakesAndGuessedWordsAreNotFoods() {
        assertFalse(MixParser.namesDish("banana and spinach with milk"))
        assertFalse(MixParser.namesDish("chicken and mushroom pizza"))
        assertFalse(MixParser.namesDish("chicken shawarma plate"))
        assertFalse(MixParser.namesDish("green beans"))
        assertFalse(MixParser.namesDish("patta gobhi"))
        assertEquals("dish", parse("aloo gajar ki sabji").template?.id)
        // "aloo" is one letter off "also", which is in "English muffin, plain (also sourdough)".
        val d = parse("1 banana and aloo")
        assertFalse(d.items.toString(), d.items.any { it.food.name.startsWith("English muffin") })
    }
}
