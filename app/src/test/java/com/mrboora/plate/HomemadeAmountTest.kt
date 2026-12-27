package com.mrboora.plate

import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.HomemadeAmount
import com.mrboora.plate.data.Meal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** "How much did you have?" for a homemade dish (Design 1.2, Dec 11). */
class HomemadeAmountTest {
    // 1 bowl = 300 g, 450 kcal (1.5 kcal/g).
    private val dish = FoodItem("Aloo gajar sabji", "Homemade", 450f, 10f, 50f, 20f, 300f, "1 bowl", FoodItem.Source.CUSTOM, perItem = true, estimated = "k")

    @Test
    fun onlySavedHomemadeDishes() {
        assertTrue(HomemadeAmount.isHomemade(dish))
        assertTrue(!HomemadeAmount.isHomemade(dish.copy(brand = "Tim Hortons")))
        assertTrue(!HomemadeAmount.isHomemade(dish.copy(perItem = false)))
    }

    /** A saved pizza offered "Katori · 70 g" (Boora, Dec 27). */
    @Test
    fun noKatoriForAPizza() {
        val katori = listOf(com.mrboora.plate.data.WaterContainers.Container("Katori", 70, true))
        fun offered(name: String) = com.mrboora.plate.data.AmountTiles.choices(dish.copy(name = name), katori, home = com.mrboora.plate.data.HomemadeHelp(775f, "Saturday dinner", 50f)).all.any { it.key.startsWith("b:") }
        for (n in listOf("Party thin crust cheese pizza with paneer & onion & green pepper", "Paneer sandwich", "Banana shake", "Omelette", "Chicken wrap")) assertTrue(n, !offered(n))
        for (n in listOf("Aloo gajar sabji", "Dal", "Egg curry", "Rice, daal & curd", "Roti & dal")) assertTrue(n, offered(n))
    }

    @Test
    fun fitsWhatsLeftOfTheDay() {
        val s = HomemadeAmount.DEFAULT_SHARES
        // 1,800 target, 900 logged: dinner gets 30 / (30 + 10) of 900 = 675 kcal = 450 g, kept to 1.5 × 300.
        assertEquals(450f, HomemadeAmount.fits(dish, 1800, 900f, Meal.DINNER, s)!!, 0.1f)
        // 1,800 target, 1,400 logged: 400 × 0.75 = 300 kcal = 200 g.
        assertEquals(200f, HomemadeAmount.fits(dish, 1800, 1400f, Meal.DINNER, s)!!, 0.1f)
        // Never under half a serving.
        assertEquals(150f, HomemadeAmount.fits(dish, 1800, 1640f, Meal.SNACK, s)!!, 0.1f)
        // Hidden: no target, little left, or over.
        assertNull(HomemadeAmount.fits(dish, null, 0f, Meal.LUNCH, s))
        assertNull(HomemadeAmount.fits(dish, 1800, 1700f, Meal.DINNER, s))
        assertNull(HomemadeAmount.fits(dish, 1800, 2100f, Meal.DINNER, s))
    }

    @Test
    fun mealSharesComeFromFullyLoggedDays() {
        fun e(day: Long, meal: Meal, kcal: Float, unit: String = "g") = FoodEntry(day = day, meal = meal, name = "x", brand = "", grams = 100f, kcal = kcal, protein = 0f, carbs = 0f, fat = 0f, unit = unit)
        val today = 100L
        // Too few days: the defaults.
        assertEquals(HomemadeAmount.DEFAULT_SHARES, HomemadeAmount.shares(listOf(e(99, Meal.LUNCH, 2000f)), today, 800f))
        val days = (90L..99L).flatMap { d -> listOf(e(d, Meal.BREAKFAST, 500f), e(d, Meal.LUNCH, 500f), e(d, Meal.DINNER, 1000f)) } +
            e(89, Meal.SNACK, 3000f, unit = "estimate")
        val s = HomemadeAmount.shares(days, today, 800f)
        assertEquals(0.5f, s[Meal.DINNER]!!, 0.01f)
        assertEquals(0f, s[Meal.SNACK]!!, 0.01f)
    }

    @Test
    fun saysWhenLastTime() {
        assertEquals("today's lunch", HomemadeAmount.whenLabel(100, Meal.LUNCH, 100))
        assertEquals("yesterday's snack", HomemadeAmount.whenLabel(99, Meal.SNACK, 100))
        assertEquals("Tuesday dinner", HomemadeAmount.whenLabel(java.time.LocalDate.of(2026, 12, 8).toEpochDay(), Meal.DINNER, java.time.LocalDate.of(2026, 12, 11).toEpochDay()))
    }
}
