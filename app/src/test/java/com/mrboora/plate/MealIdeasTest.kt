package com.mrboora.plate

import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Leftovers
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MealIdeas
import com.mrboora.plate.data.MissedDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Not sure what to make?" (Dec 15): leftovers, usual plates, sizing and the roti ½ rule. */
class MealIdeasTest {
    private val day = 20_000L
    private val now = day * 86_400_000L + 19 * 3_600_000L
    private val dal = FoodItem("Dal", "Homemade", 150f, 9f, 20f, 4f, 200f, perItem = false)
    private val roti = FoodItem("Roti", "Homemade", 120f, 3.5f, 20f, 3f, 40f, servingLabel = "1 roti", perItem = true)
    private val rajma = FoodItem("Rajma", "Homemade", 140f, 8f, 20f, 3f, 180f)
    private val rice = FoodItem("Rice, white, cooked", "", 130f, 2.7f, 28f, 0.3f, 160f)
    private val egg = FoodItem("Egg", "", 70f, 6f, 0.5f, 5f, 50f, perItem = true)
    private val foods = listOf(dal, roti, rajma, rice, egg).associateBy { it.name }

    private fun e(d: Long, meal: Meal, f: FoodItem, amount: Float, unit: String = if (f.perItem) "item" else "g") =
        FoodEntry(day = d, meal = meal, name = f.name, brand = f.brand, grams = amount, kcal = f.kcalFor(amount),
            protein = f.proteinFor(amount), carbs = f.carbsFor(amount), fat = f.fatFor(amount),
            createdAt = d * 86_400_000L + 19 * 3_600_000L, unit = unit)

    /** Dal + 2 roti on 6 dinners, rajma + rice on 3. */
    private val history = (1..6).flatMap { listOf(e(day - it, Meal.DINNER, dal, 200f), e(day - it, Meal.DINNER, roti, 2f)) } +
        (7..9).flatMap { listOf(e(day - it, Meal.DINNER, rajma, 180f), e(day - it, Meal.DINNER, rice, 160f)) }

    private fun rank(budget: Float?, pots: List<MealIdeas.Pot> = emptyList(), h: List<FoodEntry> = history) =
        MealIdeas.rank(Meal.DINNER, h, pots, emptyList(), { foods[it.name] }, budget, proteinLow = false, now = now)

    @Test
    fun usualPlatesKeepTheirPartner() {
        val top = rank(null).first()
        assertEquals("Dal and roti", top.name)
        assertEquals(listOf(200f, 2f), top.usual.map { it.amount })
        assertFalse(top.fits)
    }

    @Test
    fun sameInputsSameTopThree() {
        val a = rank(500f).map { it.name }
        repeat(5) { assertEquals(a, rank(500f).map { it.name }) }
        assertEquals(a.take(3), MealIdeas.page(rank(500f), 0).map { it.name })
    }

    @Test
    fun rotiGoesInHalves() {
        assertEquals(1.5f, MealIdeas.round(roti, 2f, 1.6f))
        assertEquals(2f, MealIdeas.round(egg, 2f, 1.6f))
        // ¼ steps of your own bowl, to 10 g.
        assertEquals(150f, MealIdeas.round(dal, 200f, 160f))
    }

    @Test
    fun sizedToTheDayKeepsTheRatio() {
        // Usual dal + roti = 540 kcal; a 430 kcal budget asks for about 0.8×.
        val idea = rank(430f).first { it.name == "Dal and roti" }
        assertTrue(idea.fits)
        assertEquals(150f, idea.sized[0].amount)
        assertEquals(1.5f, idea.sized[1].amount)
    }

    @Test
    fun overBudgetShowsTheUsualAmountWithNoMark() {
        val idea = rank(120f).first { it.name == "Dal and roti" }
        assertFalse(idea.fits)
        assertEquals(idea.usual, idea.sized)
    }

    @Test
    fun leftoversComeFirstAndCountDown() {
        val portion = FoodItem("Chole", "Homemade", 320f, 12f, 40f, 10f, 250f, perItem = true)
        var pots = Leftovers.cooked(emptyList(), portion, portions = 4f, eatenNow = 1f, now = now - 3_600_000L)
        assertEquals(3f, pots.single().left)
        // Three more eaten and taken back, one of them twice: the pot ends where it was.
        val row = com.mrboora.plate.data.FoodEntry(day = java.time.LocalDate.now().plusDays(1).toEpochDay(), meal = Meal.DINNER, name = portion.name, brand = portion.brand, grams = 5f, unit = "item", portion = 5f, kcal = 1f, protein = 0f, carbs = 0f, fat = 0f)
        assertEquals(pots, Leftovers.back(Leftovers.used(pots, portion, 5f), row, 5f))
        assertEquals(4f, Leftovers.back(pots, row, 5f).single().left)
        assertEquals(pots, Leftovers.back(pots, row.copy(unit = "g"), 5f)); assertEquals(pots, Leftovers.back(pots, row.copy(day = 1), 5f)); assertEquals(pots, Leftovers.back(pots, row.copy(name = "Other"), 5f))
        pots = Leftovers.used(pots, portion, 2f)
        assertEquals(1f, pots.single().left)
        val ideas = rank(400f, Leftovers.asIdeaPots(Leftovers.active(pots, now)))
        assertEquals(MealIdeas.Kind.LEFTOVER, ideas.first().kind)
        assertEquals(1, ideas.take(3).count { it.kind == MealIdeas.Kind.LEFTOVER })
        // After 48 h the pot is gone.
        assertTrue(Leftovers.active(pots, now + Leftovers.KEEP_MS).isEmpty())
        assertEquals(pots, Leftovers.decode(Leftovers.encode(pots)).map { it.copy(food = it.food.copy(servingLabel = pots[0].food.servingLabel, source = pots[0].food.source, estimated = pots[0].food.estimated)) })
    }

    @Test
    fun estimatedDaysAreNotHistory() {
        val est = (1..9).map { e(day - 20 - it, Meal.DINNER, egg, 3f, unit = MissedDays.UNIT) }
        val withEggs = est + est.map { it.copy(unit = "item") }
        assertTrue(rank(null, h = withEggs).none { it.name == "Egg" })
    }

    @Test
    fun noHistoryGivesAStartingIdea() {
        val dish = FoodItem("Tandoori chicken", "India", 420f, 32f, 5f, 30f, 250f, perItem = true)
        val ideas = MealIdeas.rank(Meal.DINNER, emptyList(), emptyList(), listOf(dish), { null }, null, false, now)
        assertEquals(MealIdeas.Kind.START, ideas.single().kind)
    }

    @Test
    fun aMainEatenTodayDropsBack() {
        val today = history + listOf(e(day, Meal.LUNCH, dal, 200f).copy(createdAt = now - 3_600_000L))
        assertEquals("Rajma and rice", rank(null, h = today).first().name)
    }
}
