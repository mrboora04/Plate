package com.mrboora.plate

import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.MyFoods
import com.mrboora.plate.data.YourWay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/** Change any dish your way (Boora, Dec 9): read the changes, add them up, name it in plain words. */
class YourWayTest {
    private val dishes = YourWay.parse(java.io.File("src/main/assets/dish_parts.txt").readText())
    private fun read(text: String) = YourWay.read(text, dishes)!!
    private fun kcal(r: YourWay.Reading) = YourWay.total(r.dish, r.choice).kcal.roundToInt()

    @Test fun everyDishInTheFileHasParts() {
        assertTrue(dishes.size >= 5)
        dishes.forEach { d -> assertTrue(d.id, d.parts.isNotEmpty()); assertTrue(d.id, d.usual.kcal > 0f) }
    }

    @Test fun burgerLettuceWrapNoMayo() {
        val r = read("burger lettuce wrap no mayo")
        assertEquals("burger", r.dish.id)
        assertEquals(listOf("Lettuce instead of bun", "No mayo"), r.changes)
        assertTrue(kcal(r) < r.dish.usual.kcal.roundToInt())
        assertEquals("My burger, lettuce wrap", YourWay.suggestName(r.dish, "", r.choice))
    }

    @Test fun theWrapInLettuceWrapIsNotAWrap() {
        assertEquals("burger", read("lettuce wrap burger").dish.id)
        assertEquals("wrap", read("chicken shawarma wrap no garlic sauce").dish.id)
    }

    @Test fun extrasAndLessAndDouble() {
        val r = read("double cheeseburger extra cheese less sauce")
        assertEquals(listOf("Double patty", "Extra cheese", "Less sauce"), r.changes)
        assertTrue(kcal(r) > r.dish.usual.kcal)
    }

    @Test fun aRestaurantNameIsLeftOverToFindItsRow() {
        val r = read("popeyes chicken sandwich no mayo")
        assertEquals("sandwich", r.dish.id)
        assertEquals("popeyes", r.leftover)
    }

    @Test fun buildYourOwnFillingsAndSize() {
        val r = read("large burrito no beans extra cheese with guac")
        assertEquals(listOf("Large", "No beans", "Extra cheese", "+ Guac"), r.changes)
        val beef = read("beef burrito")
        // Beef takes the usual chicken's place instead of piling on.
        assertEquals(listOf("No chicken", "+ Beef"), beef.changes)
        assertEquals("My burrito, with beef", YourWay.suggestName(beef.dish, "", beef.choice))
    }

    @Test fun changesApplyToARestaurantsOwnNumbersAndNeverGoBelowZero() {
        val d = dishes.first { it.id == "burger" }
        val small = YourWay.Nut(200f, 10f, 20f, 8f)
        val noBunNoMayo = YourWay.Choice(YourWay.usualChoice(d).picks + mapOf("Bun" to 1, "Mayo" to 1), d.usualSize)
        val n = YourWay.total(d, noBunNoMayo, small)
        assertEquals(0f, n.kcal)
        assertTrue(n.protein >= 0f && n.carbs >= 0f && n.fat >= 0f)
    }

    @Test fun nothingToReadWithoutADish() {
        assertNull(YourWay.read("aloo gajar sabji", dishes))
    }

    @Test fun aKeptVersionIsFoundByItsNameAndByTheDishWord() {
        val d = dishes.first { it.id == "burger" }
        val brand = YourWay.brandFor("Nani's special", d)
        assertEquals("Burger", brand)
        assertTrue(MyFoods.score("burger", "Nani's special", brand) > 0)
        assertEquals("Your way", YourWay.brandFor("My burger, lettuce wrap", d))
        val food = YourWay.food("My burger, lettuce wrap", "Your way", "burger", YourWay.Nut(320f, 25f, 12f, 20f))
        assertTrue(food.perItem && food.isEstimate && food.source == FoodItem.Source.CUSTOM)
        assertEquals("1 burger", food.servingLabel)
    }
    // 2.15.28 phone test: change words must not break the menu search.
    private val menu by lazy {
        java.io.File("src/main/assets/canada_restaurants.csv").readLines()
            .mapNotNull { com.mrboora.plate.data.RestaurantFoods.parseCanadianLine(it) }
    }
    private fun rowFor(q: String): FoodItem? {
        val r = read(q)
        val plain = YourWay.withoutChanges(q, dishes)
        return YourWay.rowFor(r, menu.filter { MyFoods.score(plain, it.name, it.brand) > 0 }, dishes)
    }

    @Test fun changeWordsAreTakenOutBeforeSearching() {
        assertEquals("mcdouble", YourWay.withoutChanges("mcdouble no cheese", dishes))
        assertEquals("big mac", YourWay.withoutChanges("big mac no pickles", dishes))
        assertEquals("big mac", YourWay.withoutChanges("big Mac with no pickle", dishes))
        assertEquals("aloo gajar sabji", YourWay.withoutChanges("aloo gajar sabji no onion", dishes))
    }

    @Test fun menuNamesAreDishesToo() {
        assertEquals("burger", read("big mac no pickles").dish.id)
        assertEquals(listOf("No pickles"), read("big mac no pickles").changes)
        assertEquals("burger", read("mcdouble no cheese").dish.id)
    }

    @Test fun aChangedMenuItemFindsItsOwnRow() {
        assertEquals("Big Mac", rowFor("big mac no pickles")?.name)
        assertTrue(rowFor("mcdouble no cheese")!!.name.contains("McDouble"))
        assertTrue(rowFor("popeyes chicken sandwich no mayo")!!.brand.contains("Popeyes"))
        assertNull(rowFor("burger lettuce wrap no mayo"))
    }
}
