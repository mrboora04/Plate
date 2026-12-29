package com.mrboora.plate

import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Micro
import com.mrboora.plate.data.MissedDays
import com.mrboora.plate.data.NutrientsDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lighter Nutrients card (board NutriLite, Dec 16): words, rounding, no info, tips. */
class NutrientsDayTest {
    private val day = 20_000L
    private fun e(name: String, micros: String, d: Long = day, unit: String = "g", kcal: Float = 200f) =
        FoodEntry(day = d, meal = Meal.LUNCH, name = name, brand = "", grams = 100f, kcal = kcal, protein = 0f, carbs = 0f, fat = 0f, unit = unit, micros = micros)

    @Test fun roundsToFivePercent() {
        assertEquals(25, NutrientsDay.pct(Micro.VIT_D, 5.2f)) // 26% → 25%
        assertEquals("about 85% of a day's worth", NutrientsDay.worth(NutrientsDay.pct(Micro.SODIUM, 1950f)))
    }

    @Test fun foodsWithNoInfoAreNamedNotCountedAsZero() {
        val t = NutrientsDay.today(listOf(e("Dal", "iron=3"), e("Chicken wrap", ""), e("Samosa", ""), e("≈", "", unit = MissedDays.UNIT)))
        assertEquals("Known for 33% of today's food. Chicken wrap and samosa: no info.", NutrientsDay.coverage(t))
    }

    @Test fun leastIsTheLowestShareOfADay() {
        val t = NutrientsDay.today(listOf(e("Milk", Micro.entries.filter { !it.limit }.joinToString(";") { "${it.key}=${it.dv}" }.replace("vitD=20", "vitD=2"))))
        assertEquals(Micro.VIT_D, NutrientsDay.least(t))
        assertNull(NutrientsDay.least(NutrientsDay.today(listOf(e("Wrap", "")))))
    }

    @Test fun limitsOnlyShowNearADaysWorth() {
        val t = NutrientsDay.today(listOf(e("Chips", "sodium=1900;sugars=10")))
        assertEquals(listOf(Micro.SODIUM to 85), NutrientsDay.nearLimits(t))
    }

    @Test fun rangesLeaveOutEstimatedAndEmptyDays() {
        val log = listOf(
            e("Milk", "calcium=1400", d = day), e("Milk", "calcium=600", d = day - 1),
            e("≈", "", d = day - 2, unit = MissedDays.UNIT), e("Chips", "sodium=2500", d = day - 3),
        )
        val r = NutrientsDay.range(log, day, 7)
        assertEquals(3, r.days)
        assertEquals(1, r.estimated)
        assertEquals(1, r.enough[Micro.CALCIUM])
        assertEquals(1, r.over[Micro.SODIUM])
        assertTrue(NutrientsDay.footer(r.estimated).endsWith("1 estimated day (≈) and days not logged are left out."))
    }

    @Test fun tipFitsTheDayAndDoesNotAddSalt() {
        val milk = FoodItem("Milk, 3.25%", "", 60f, 3f, 5f, 3f, 250f, drink = true, micros = mapOf("vitD" to 1f, "calcium" to 110f))
        val ham = FoodItem("Ham", "", 150f, 20f, 1f, 6f, 60f, micros = mapOf("vitD" to 2f, "sodium" to 1200f))
        val cake = FoodItem("Cake", "", 400f, 4f, 50f, 20f, 100f, micros = mapOf("vitD" to 3f))
        val t = NutrientsDay.today(listOf(e("Chips", "sodium=1500")))
        val tip = NutrientsDay.tip(Micro.VIT_D, t, listOf(milk to 250f, ham to 100f, cake to 200f), kcalLeft = 300f)
        assertEquals("Milk, 3.25%", tip?.food?.name) // ham pushes salt over, cake doesn't fit 300 kcal
        assertEquals(15, tip?.adds)
    }

    /** One limit passed used to mean no tips at all (nutrition's audit, Dec 28). */
    @Test fun aPassedLimitOnlyRefusesFoodsThatAddToIt() {
        fun food(name: String, micros: String) = FoodItem(name, "", 90f, 1f, 20f, 0f, 100f, micros = Micro.decode("folate=80;$micros"))
        val t = NutrientsDay.today(listOf(e("Chips", "sodium=2600")))
        fun tip(f: FoodItem) = NutrientsDay.tip(Micro.FOLATE, t, listOf(f to 100f), kcalLeft = 500f)
        assertEquals("Orange", tip(food("Orange", "sodium=1;sugars=9;satfat=0"))?.food?.name)
        assertEquals(null, tip(food("Beans in sauce", "sodium=300;sugars=2;satfat=0")))
        // Not listed isn't none.
        assertEquals(null, tip(food("Soup", "sugars=2;satfat=0")))
        // Salt isn't over yet, but this would take it there.
        val near = NutrientsDay.today(listOf(e("Chips", "sodium=2200")))
        assertEquals(null, NutrientsDay.tip(Micro.FOLATE, near, listOf(food("Beans in sauce", "sodium=300") to 100f), kcalLeft = 500f))
    }

    @Test fun unknownIsNotZero() {
        val t = NutrientsDay.today(listOf(e("Dal", "iron=3;fibre=8")))
        val zinc = Micro.entries.first { it.key == "zinc" }
        val iron = Micro.entries.first { it.key == "iron" }
        assertEquals(NutrientsDay.NO_INFO, NutrientsDay.value(zinc, t))
        assertEquals("about 15% of a day's worth", NutrientsDay.value(iron, t))
        // The gap is never a nutrient nobody has a number for.
        assertEquals(iron, NutrientsDay.least(t))
        assertEquals("0 of 1 day", NutrientsDay.ofDays(0, 1))
        assertEquals("2 of 6 days", NutrientsDay.ofDays(2, 6))
    }

    private val rows = java.io.File("src/main/assets/dri_targets.csv").readLines().asSequence().let { com.mrboora.plate.data.NutrientGoals.parse(it) }

    @Test fun targetsByAgeAndSex() {
        val man = com.mrboora.plate.data.NutrientGoals.forPerson(rows, com.mrboora.plate.data.Sex.MALE, 35, 2000)
        val woman = com.mrboora.plate.data.NutrientGoals.forPerson(rows, com.mrboora.plate.data.Sex.FEMALE, 35, 2000)
        assertEquals(8f, man.target(Micro.IRON), 0f)
        assertEquals(18f, woman.target(Micro.IRON), 0f)
        assertEquals(2000f * 0.1f / 9f, man.target(Micro.SAT_FAT), 0.01f)
        assertEquals("8 mg a day for you", man.targetLine(Micro.IRON))
        assertEquals("15 µg a day for you", man.targetLine(Micro.VIT_D))
        assertEquals("1 cup", NutrientsDay.cups(250f))
        assertEquals("1½ cups", NutrientsDay.cups(375f))
        assertNull(NutrientsDay.cups(330f))
        assertEquals("No info yet: zinc, vitamins A, C", NutrientsDay.noInfoLine(listOf(Micro.ZINC, Micro.VIT_A, Micro.VIT_C)))
        assertEquals("under 2,300 mg a day", man.targetLine(Micro.SODIUM))
        assertEquals("Health Canada's 100 g daily value", man.targetLine(Micro.SUGARS))
        // Teens fall back to the label value.
        assertEquals(Micro.IRON.dv, com.mrboora.plate.data.NutrientGoals.forPerson(rows, com.mrboora.plate.data.Sex.MALE, 16, 2000).target(Micro.IRON), 0f)
        // "High" only where the upper limit counts food: zinc yes, magnesium never.
        assertEquals(40f, man.upper(Micro.ZINC))
        assertNull(man.upper(Micro.MAGNESIUM))
        assertNull(man.upper(Micro.SODIUM))
    }

    @Test fun statesAndCoverageByCalories() {
        val lunch = e("Dal", "iron=3", kcal = 400f)
        val wrap = e("Chicken wrap", "", kcal = 600f)
        assertEquals(NutrientsDay.State.NOTHING, NutrientsDay.state(NutrientsDay.today(emptyList()), true, 20))
        assertEquals(NutrientsDay.State.LOW_INFO, NutrientsDay.state(NutrientsDay.today(listOf(lunch, wrap)), true, 20))
        assertEquals("Known for 40% of today's food. Chicken wrap: no info.", NutrientsDay.coverage(NutrientsDay.today(listOf(lunch, wrap))))
        assertEquals(NutrientsDay.State.EARLY, NutrientsDay.state(NutrientsDay.today(listOf(lunch)), true, 9))
        assertEquals(NutrientsDay.State.NORMAL, NutrientsDay.state(NutrientsDay.today(listOf(lunch)), true, 18))
        assertEquals(NutrientsDay.State.NORMAL, NutrientsDay.state(NutrientsDay.today(listOf(lunch, lunch.copy(meal = Meal.DINNER))), true, 9))
    }

    @Test fun multivitaminCountsEveryDayFromWhenAdded() {
        val multi = mapOf("vitD" to 25f)
        val t = NutrientsDay.today(listOf(e("Dal", "iron=3")), multi)
        assertEquals(25f, t.totals["vitD"])
        assertTrue("vitD" in t.known)
        val log = listOf(e("Dal", "iron=3", d = day), e("Dal", "iron=3", d = day - 1), e("Dal", "iron=3", d = day - 2))
        val r = NutrientsDay.range(log, day, 7, multi = { if (it >= day - 1) multi else emptyMap() })
        assertEquals(2, r.enough[Micro.VIT_D])
    }

    /** A changed bottle counts from the day it's changed; removing it leaves the days before alone. */
    @Test fun aChangedBottleNeverRewritesOldDays() {
        val M = com.mrboora.plate.data.Multivitamin
        val log = com.mrboora.plate.data.Multivitamin.Log().change(day - 5, mapOf("vitD" to 15f)).change(day - 2, mapOf("vitD" to 25f)).change(day, emptyMap())
        val back = M.decode(M.encode(log))
        assertEquals(emptyMap<String, Float>(), back.on(day - 6))
        assertEquals(15f, back.on(day - 3)["vitD"])
        assertEquals(25f, back.on(day - 1)["vitD"])
        assertTrue(back.on(day).isEmpty() && !back.isOn)
        assertEquals(1, com.mrboora.plate.data.Multivitamin.Log().change(day, mapOf("iron" to 1f)).change(day, mapOf("iron" to 2f)).from.size)
    }

    /** Labels print folic acid; the targets are DFE. The limit is on what's printed. */
    @Test fun folicAcidIsKeptAsDfe() {
        val M = com.mrboora.plate.data.Multivitamin
        assertEquals(1020f, M.stored(Micro.FOLATE, 600f), 0.01f)
        assertEquals(600f, M.printed(Micro.FOLATE, 1020f), 0.01f)
        assertNull(M.warning(mapOf(Micro.FOLATE to 1000f, Micro.VIT_D to 100f), 30))
        assertTrue("folic acid" in M.warning(mapOf(Micro.FOLATE to 1100f), 30)!!)
        assertTrue("doctor" in M.warning(mapOf(Micro.IRON to 60f), 30)!!)
        assertTrue(M.warning(mapOf(Micro.CALCIUM to 2200f), 55) != null && M.warning(mapOf(Micro.CALCIUM to 2200f), 30) == null)
    }

    /** A day is coloured only with enough known; an estimated day never is. */
    @Test fun nutrientDays() {
        val D = NutrientsDay
        val g = com.mrboora.plate.data.NutrientGoals.LABEL
        val days = D.days(listOf(
            e("Dal", "iron=20", d = day), e("Dal", "iron=2", d = day - 1), e("Dal", "iron=5", kcal = 100f, d = day - 2), e("Wrap", "", kcal = 900f, d = day - 2),
            e("Dal", "iron=20", d = day - 3).copy(unit = com.mrboora.plate.data.MissedDays.UNIT),
        ))
        assertEquals(listOf(NutrientsDay.Mark.ENOUGH, NutrientsDay.Mark.UNDER, NutrientsDay.Mark.UNKNOWN, NutrientsDay.Mark.ESTIMATED), (0L..3L).map { days[day - it]!!.mark(Micro.IRON, g) })
        // The little that is known is already over the salt limit: over, whatever the wrap had.
        val salty = D.days(listOf(e("Pickle", "sodium=4000", kcal = 100f), e("Wrap", "", kcal = 900f)))
        assertEquals(NutrientsDay.Mark.ENOUGH, salty.values.single().mark(Micro.SODIUM, g))
    }

    @Test fun foodsIDontEat() {
        val tags = java.io.File("src/main/assets/foods_i_dont_eat.csv").readLines().asSequence().let { com.mrboora.plate.data.FoodsIDontEat.parse(it) }
        val F = com.mrboora.plate.data.FoodsIDontEat
        val veg = F.expand(setOf("vegetarian"), tags)
        assertTrue(F.hides(listOf("Butter chicken"), null, veg))
        assertTrue(!F.hides(listOf("Dal (lentil curry)"), null, veg))
        assertTrue(!F.hides(listOf("Eggplant curry"), null, F.expand(setOf("allergy_egg"), tags)))
        assertTrue(F.hides(listOf("Rice", "Fried egg"), null, F.expand(setOf("allergy_egg"), tags))) // a dish line
        assertTrue(F.hides(listOf("Something"), "13", F.expand(setOf("no_beef"), tags)))
        assertTrue(F.expand(setOf("vegan"), tags).any { it.tag == "vegetarian" })
    }

    @Test fun shortListLowestThreeAndOneNearLimit() {
        val g = com.mrboora.plate.data.NutrientGoals.forPerson(rows, com.mrboora.plate.data.Sex.MALE, 35, 2000)
        // iron 100% (left out), fibre 10%, calcium 10%, vitD 20%, potassium 50%; sodium 80% shows, sugar doesn't.
        val t = NutrientsDay.today(listOf(e("Dal", "iron=8;fibre=3.8;calcium=100;vitD=3;potassium=1700;sodium=1840;sugars=20")))
        assertEquals(listOf(Micro.FIBRE, Micro.CALCIUM, Micro.VIT_D), NutrientsDay.lowest(t, g, veg = false))
        assertEquals(Micro.SODIUM, NutrientsDay.topLimit(t, g))
        assertEquals("Enough", NutrientsDay.valueAll(Micro.IRON, t, g))
        // Vegetarian: B12 and iron go first in ties.
        val tie = NutrientsDay.today(listOf(e("Rice", "fibre=0;vitB12=0;calcium=0")))
        assertEquals(listOf(Micro.VIT_B12, Micro.FIBRE, Micro.CALCIUM), NutrientsDay.lowest(tie, g, veg = true))
        assertNull(NutrientsDay.topLimit(NutrientsDay.today(listOf(e("Rice", "sodium=100"))), g))
    }

    /** A day counts for a nutrient when 60% of its food has a number, as in the day-by-day view (nutrition's audit, Dec 28). */
    @Test fun daysMostlyUnknownAreNotCounted() {
        val log = listOf(
            e("Milk", "calcium=1400", kcal = 700f, d = day), e("Wrap", "", kcal = 300f, d = day),
            e("Milk", "calcium=600", kcal = 300f, d = day - 1), e("Wrap", "", kcal = 700f, d = day - 1),
        )
        val r = NutrientsDay.range(log, day, 7)
        assertEquals(1, r.known[Micro.CALCIUM]); assertEquals(1, r.enough[Micro.CALCIUM])
        // Known food that reaches the target by itself does count, whatever the wrap had.
        val more = NutrientsDay.range(log + e("Milk", "calcium=1400", kcal = 100f, d = day - 1), day, 7)
        assertEquals(2, more.known[Micro.CALCIUM]); assertEquals(2, more.enough[Micro.CALCIUM])
        NutrientsDay.days(log).let { d -> assertEquals(NutrientsDay.Mark.UNKNOWN, d.getValue(day - 1).mark(Micro.CALCIUM, com.mrboora.plate.data.NutrientGoals.LABEL)) }
    }

    /** Only the multivitamin has vitamin D: the food's part is unknown, not covered. */
    @Test fun aMultivitaminSaysNothingAboutTheFood() {
        val g = com.mrboora.plate.data.NutrientGoals.LABEL
        val t = NutrientsDay.today(listOf(e("Dal", "iron=3")), mapOf("vitD" to 10f))
        assertEquals(0f, t.knownShare(Micro.VIT_D), 0f)
        assertEquals("about 50% of a day's worth from your multivitamin, food not known", NutrientsDay.value(Micro.VIT_D, t, g))
        assertTrue(Micro.VIT_D !in NutrientsDay.lowest(t, g, false))
        assertEquals(NutrientsDay.Mark.UNKNOWN, NutrientsDay.DayInfo(t, false).mark(Micro.VIT_D, g))
        // Enough by itself is enough, whatever the food gave.
        assertEquals(NutrientsDay.Mark.ENOUGH, NutrientsDay.DayInfo(NutrientsDay.today(listOf(e("Dal", "iron=3")), mapOf("vitD" to 25f)), false).mark(Micro.VIT_D, g))
    }
}
