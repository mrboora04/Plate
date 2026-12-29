package com.mrboora.plate

import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.AmountTiles
import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.MilkKinds
import com.mrboora.plate.data.WaterContainers
import com.mrboora.plate.data.Yours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The milk and dal amount screens and "Yours" on Add food (boards MilkFix, DalFix, AddHome). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AmountTilesTest {
    private val cnf by lazy { CanadianFoods(ApplicationProvider.getApplicationContext()) }
    private val dal = FoodItem("Moong dal", kcal100 = 100f, protein100 = 6f, carbs100 = 15f, fat100 = 2f, servingG = 250f, servingLabel = "250 ml")
    private val katori = WaterContainers.Container("Katori", 180, true)
    private fun weights(tiles: List<AmountTiles.Tile>) = tiles.mapNotNull { it.each }

    @Test fun dalHasFourChoicesAndNoRepeatedWeight() {
        val t = AmountTiles.bowl(dal, last = 330f, mine = WaterContainers.defaults + katori)
        assertEquals(listOf("last", "bowl", "half", "exact"), t.map { it.key })
        assertEquals("My katori", t[1].name)
        assertEquals(weights(t).distinct(), weights(t))
        // Last time was exactly the bowl: said once, and nothing under "Other ways" repeats a choice.
        val same = AmountTiles.bowl(dal, last = 180f, mine = listOf(katori))
        assertEquals(1, same.count { it.each == 180f })
        val (bowls, kitchen, hand) = AmountTiles.others(dal, same, listOf(katori))
        assertTrue((bowls + kitchen + hand).none { it.each in weights(same) })
    }

    @Test fun amountsAreSaidInWords() {
        val t = AmountTiles.bowl(dal, null, emptyList())
        assertEquals("2 bowls", AmountTiles.say(t.first { it.key == "bowl" }, 2, null, "g"))
        assertEquals("1½ bowls", AmountTiles.say(t.first { it.key == "half" }, 3, null, "g"))
        assertEquals("330 g", AmountTiles.say(t.first { it.key == "exact" }, 1, 330f, "g"))
        val m = AmountTiles.milk(listOf(WaterContainers.Container("Bottle", 500), WaterContainers.Container("Glass", 300)))
        assertEquals(listOf("1 cup", "½ cup", "My glass", "Exact amount"), m.map { it.name })
        assertEquals("300 ml · yours", m[2].sub)
        assertEquals("2 glasses", AmountTiles.say(m[2], 2, null, "ml"))
        // No size of their own yet: no tile that repeats 1 cup.
        assertEquals(listOf("cup", "half", "exact"), AmountTiles.milk(WaterContainers.defaults).map { it.key })
        assertEquals("cup" to 2, AmountTiles.match(m, 500f))
        assertNull(AmountTiles.match(m, 330f))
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
        // No amount three times yet: last time's (board MealTop).
        assertEquals(1f, lunch[0].amount)
        assertEquals("Your dish · last time 200 g", lunch[0].sub)
        val again = Yours.rows(listOf(roti, sabji), history + log(sabji, Meal.LUNCH, 2.7f, 6) + log(sabji, Meal.LUNCH, 1f, 7), Meal.LUNCH)
        assertEquals(2.7f, again[0].amount)
        assertEquals("Your dish · usually 540 g", again[0].sub)
        assertEquals("Roti", Yours.rows(listOf(sabji, roti), history.take(2), Meal.BREAKFAST)[0].food.name)
    }
}
