package com.mrboora.plate

import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.CanadianFoods
import com.mrboora.plate.data.FoodCatalog
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Micro
import com.mrboora.plate.data.MilkB12
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A cup of 2% milk is 55 to 60% of a day's B12 (2.4 µg), not 158%; old rows are corrected. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MilkB12Test {
    private val cnf by lazy { CanadianFoods(ApplicationProvider.getApplicationContext()) }
    private val two = "Milk, fluid, partly skimmed, 2% M.F."

    private fun cup(f: FoodItem) = FoodEntry(1, 1, Meal.BREAKFAST, f.name, f.brand, 250f, f.kcalFor(257.8f), 1f, 1f, 1f,
        unit = "ml", micros = Micro.encode(Micro.forAmount(f, 250f)))
    private fun withB12(f: FoodItem, v: Float) = f.copy(micros = f.micros + ("vitB12" to v))

    @Test fun aCupOfTwoPercent() {
        listOf(cnf.byName(two)!!, FoodCatalog.foods.first { it.name == "Milk, 2%" }).forEach { f ->
            val share = cup(f).microsMap.getValue("vitB12") / 2.4f
            assertTrue("${f.name}: $share", share in 0.55f..0.60f)
        }
    }

    @Test fun oldRowsAreCorrectedAndRightOnesLeftAlone() {
        val f = cnf.byName(two)!!
        val fixed = MilkB12.fix(cup(withB12(f, 1.468f)))!!
        assertEquals(1.366f, fixed.microsMap.getValue("vitB12"), 0.02f)
        assertEquals(cup(f).microsMap - "vitB12", fixed.microsMap - "vitB12")
        assertNull(MilkB12.fix(fixed))
        assertNull(MilkB12.fix(cup(f)))
        // Never measured: no info, not zero.
        val pink = cnf.byName("Milk, fluid, strawberry, 1% M.F.")!!
        assertFalse("vitB12" in pink.micros)
        assertFalse("vitB12" in MilkB12.fix(cup(withB12(pink, 1.27f)))!!.microsMap)
        // Another food with the same number isn't touched.
        assertNull(MilkB12.fix(cup(withB12(f, 1.468f)).copy(name = "Cereal")))
    }
}
