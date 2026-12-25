package com.mrboora.plate

import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.AmountTiles
import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.HomemadeHelp
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MilkKinds
import com.mrboora.plate.data.WaterContainers
import com.mrboora.plate.data.Yours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the amount pop-up offers, the milk kinds and "Yours" on Add food (boards NextAmount, MilkFix, AddHome). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AmountTilesTest {
    private val cnf by lazy { CanadianFoods(ApplicationProvider.getApplicationContext()) }
    private val dal = FoodItem("Moong dal", kcal100 = 100f, protein100 = 6f, carbs100 = 15f, fat100 = 2f, servingG = 250f, servingLabel = "250 ml")
    private val katori = WaterContainers.Container("Katori", 180, true)
    private fun names(c: AmountTiles.Choices) = c.tiles.map { "${it.name} · ${it.sub}" }

    @Test fun dalIsMeasuredInYourBowl() {
        assertEquals(listOf("½ bowl", "1 bowl", "1½ bowls", "2 bowls"), AmountTiles.of(dal).tiles.map { it.name })
        val t = AmountTiles.of(dal, mine = WaterContainers.defaults + katori)
        assertEquals(listOf("½ katori", "1 katori", "1½ katoris", "2 katoris"), t.tiles.map { it.name })
        assertEquals("1 katori · ${t.one!!.toInt()} g", t.sayAll(t.one!!))
        assertEquals("330 g", t.sayAll(330f))
        // Nothing under "Other ways" repeats a chip.
        val (bowls, kitchen, hand) = AmountTiles.others(dal, t.tiles, listOf(katori))
        assertTrue((bowls + kitchen + hand).none { it.each in t.tiles.map { x -> x.each } })
    }

    @Test fun breadIsCountedAndFruitHasSizes() {
        val roti = AmountTiles.of(FoodCatalog.foods.first { it.name == "Roti / chapati" })
        assertTrue(roti.counted)
        assertEquals("roti", roti.unit)
        assertEquals(listOf("1 roti", "2 rotis", "3 rotis", "4 rotis"), roti.tiles.map { it.name })
        assertEquals("2 rotis", roti.sayAll(roti.one!! * 2))
        val banana = AmountTiles.of(FoodCatalog.foods.first { it.name == "Banana" })
        assertFalse(banana.counted)
        assertEquals(3, banana.sizes.size)
        assertEquals("1 banana · 120 g", banana.sayAll(120f))
        assertEquals("118 g", banana.sayAll(118f))
    }

    @Test fun drinksAreInCupsAndYourGlass() {
        val milk = cnf.byName("Milk, fluid, partly skimmed, 2% M.F.")!!
        assertEquals(listOf("½ cup · 125 ml", "1 cup · 250 ml", "1½ cups · 375 ml", "2 cups · 500 ml"), names(AmountTiles.of(milk, mine = WaterContainers.defaults)))
        val mine = AmountTiles.of(milk, mine = listOf(WaterContainers.Container("Bottle", 500), WaterContainers.Container("Glass", 300)))
        assertTrue(names(mine).toString(), "My glass · 300 ml" in names(mine))
        assertEquals("275 ml", mine.sayAll(275f))
    }

    @Test fun homemadeIsInGramsWithLastTime() {
        val sabji = FoodItem("Aloo sabji", "Homemade", 200f, 4f, 20f, 9f, 200f, perItem = true, source = FoodItem.Source.CUSTOM)
        val t = AmountTiles.of(sabji, help = HomemadeHelp(lastGrams = 270f, fitsGrams = 330f))
        assertEquals(200f, t.tiles[0].each)
        assertEquals(listOf("Last time · 270 g", "Fits today · 330 g"), names(t).slice(1..2))
        assertEquals("g", t.unit)
    }

    @Test fun milkMenuHasOnlyMilkYoursFirst() {
        val two = cnf.byName("Milk, fluid, partly skimmed, 2% M.F.")!!
        val mine = FoodItem("Homogenized milk 3.25%", "Gay Lea", 60f, 3.2f, 4.8f, 3.2f, 250f, servingLabel = "250 ml", drink = true)
        val kinds = MilkKinds.of(two, listOf(mine), cnf::byName)!!
        assertEquals(two, kinds[0].second)
        assertEquals("3.25% · Gay Lea, your usual", kinds[1].first)
        assertEquals(listOf("2%", "3.25%", "Skim", "1%", "Chocolate 1%"), kinds.map { it.first }.filter { "Gay Lea" !in it })
        listOf("Milk, fluid, sheep, whole", "Milk, fluid, human (breast milk), mature", "Milk, dry whole", "Milk, fluid, buttermilk, 1% M.F.", "Milk, condensed, sweetened, canned")
            .forEach { assertFalse(it, MilkKinds.isMilk(cnf.byName(it)!!)) }
        assertFalse(MilkKinds.isMilk(FoodItem("Almond milk", "", 20f, 0f, 0f, 0f, 250f, servingLabel = "250 ml")))
    }

    @Test fun yoursPutsThisMealsFoodsFirstAtTheUsualAmount() {
        val roti = FoodItem("Roti", "", 300f, 9f, 50f, 5f, 40f, servingLabel = "1 roti")
        val sabji = FoodItem("Aloo sabji", "Homemade", 200f, 4f, 20f, 9f, 200f, perItem = true, source = FoodItem.Source.CUSTOM)
        fun log(f: FoodItem, meal: Meal, amount: Float, at: Long) =
            FoodEntry(at, 1, meal, f.name, f.brand, amount, 1f, 1f, 1f, 1f, createdAt = at, unit = if (f.perItem) "item" else "g")
        val history = listOf(log(roti, Meal.BREAKFAST, 40f, 1), log(roti, Meal.BREAKFAST, 40f, 2),
            log(sabji, Meal.LUNCH, 2.7f, 3), log(sabji, Meal.LUNCH, 2.7f, 4), log(sabji, Meal.LUNCH, 1f, 5))
        val lunch = Yours.rows(listOf(roti, sabji), history, Meal.LUNCH)
        assertEquals("Aloo sabji", lunch[0].food.name)
        assertEquals(2.7f, lunch[0].amount)
        assertEquals("Your dish · usually 540 g", lunch[0].sub)
        assertEquals("Roti", Yours.rows(listOf(sabji, roti), history.take(2), Meal.BREAKFAST)[0].food.name)
    }
}
