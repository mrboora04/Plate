package com.mrboora.plate

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.FoodEntry
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.PlateDatabase
import com.mrboora.plate.data.SavedFood
import com.mrboora.plate.data.toItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** A food whose listing never gave its protein, carbs or fat says "–" in Recent and on Today, not 0. */
@RunWith(RobolectricTestRunner::class)
class MissingMacrosTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()

    @Before fun fresh() = PlateDatabase.resetForTests()
    @After fun close() = PlateDatabase.resetForTests()

    private fun row(unknown: String, p: Float = 0f, c: Float = 0f, f: Float = 0f, kcal: Float = 200f) =
        FoodEntry(day = 1, meal = Meal.SNACK, name = "Namkeen", brand = "Haldiram's", grams = 50f, kcal = kcal, protein = p, carbs = c, fat = f, unknown = unknown)

    @Test fun theRowSaysWhatIsMissing() {
        assertEquals("P\u00A07 · C\u00A0– · F\u00A02", row("c", p = 7f, f = 2f).macrosText)
        assertEquals("P\u00A00 · C\u00A025 · F\u00A00", row("", c = 25f).macrosText)
        assertEquals("calories only", row("pcf").macrosText)
        assertEquals("calories only", row("").macrosText)
        assertEquals("c", row("c", p = 7f).withAmount(100f).unknown)
    }

    @Test fun savedFoodsAndRowsKeepIt() = runBlocking {
        val dao = PlateDatabase.get(app).dao()
        dao.saveFood(SavedFood("namkeen|", "Namkeen", "", 500f, 0f, 40f, 0f, 30f, false, 1L, unknown = "pf", quality = 40))
        dao.addEntry(row("pf", c = 20f))
        val food: FoodItem = dao.allSaved().single().toItem()
        assertEquals("pf", food.unknown); assertEquals(40, food.quality)
        assertEquals("pf", dao.savedFood("namkeen|")!!.unknown)
    }

    /** An update must never lose a diary: a real version 8 file, with food in it, opened by this version. */
    @Test fun anOldDiaryOpensWithEverythingInIt() = runBlocking {
        val file = app.getDatabasePath("plate.db").apply { parentFile!!.mkdirs(); delete() }
        val schema = JSONObject(File("schemas/com.mrboora.plate.data.PlateDatabase/8.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) tables.getJSONObject(i).let { db.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", it.getString("tableName"))) }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO food_entry (day, meal, name, brand, grams, kcal, protein, carbs, fat, createdAt) VALUES (1, 'LUNCH', 'Poha', '', 200, 260, 5, 46, 6, 1)")
            db.execSQL("INSERT INTO saved_food (`key`, name, brand, kcal100, protein100, carbs100, fat100, servingG, custom, lastUsed) VALUES ('poha|', 'Poha', '', 130, 2.5, 23, 3, 200, 0, 1)")
            db.version = 8
        }
        val dao = PlateDatabase.get(app).dao()
        val food = dao.allSaved().single()
        assertEquals("Poha", food.name); assertEquals("", food.unknown); assertEquals(-1, food.quality)
        val e = dao.entries(1).first().single()
        assertEquals(260f, e.kcal, 0f); assertEquals("P\u00A05 · C\u00A046 · F\u00A06", e.macrosText)
    }
}
