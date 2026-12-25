package com.mrboora.plate

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.LabelText
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.OrderShot
import com.mrboora.plate.ui.screens.BarcodeFrame
import com.mrboora.plate.ui.screens.CameraFrame
import com.mrboora.plate.ui.screens.LabelPhoto
import com.mrboora.plate.ui.screens.LabelScanSheet
import com.mrboora.plate.ui.screens.LocalLabelCamera
import com.mrboora.plate.ui.screens.ScanFailedCard
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** "Scan a label: one pop-up" (board LabelScan). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class LabelScanTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Rows of a table, 60 px apart; "|" splits a row into the pieces a text reader gives. */
    private fun lines(vararg rows: String) = rows.flatMapIndexed { i, r ->
        r.split("|").mapIndexed { n, t -> OrderShot.Line(t.trim(), 40 + n * 500, 40 + i * 60, 80 + i * 60) }
    }

    private val granola = lines(
        "Nutrition Facts", "Valeur nutritive", "Per 1/2 cup (55 g) / pour 1/2 tasse (55 g)", "Calories 250 | % Daily Value*",
        "Fat / Lipides 9 g | 12 %", "Saturated / satur\u00e9s 1 g | 5 %", "+ Trans / trans 0 g", "Carbohydrate / Glucides 36 g",
        "Fibre / Fibres 4 g | 14 %", "Sugars / Sucres 11 g | 11 %", "Protein / Prot\u00e9ines 6 g", "Cholesterol / Cholest\u00e9rol 0 mg", "Sodium 75 mg | 3 %",
    )

    private fun check(f: LabelText.Facts, serving: Float?, kcal: Float?, p: Float?, c: Float?, fat: Float?) =
        assertEquals(listOf(serving, kcal, p, c, fat), listOf(f.serving, f.kcal, f.protein, f.carbs, f.fat))

    @Test fun readsACanadianTable() {
        val f = LabelText.read(granola)
        check(f, 55f, 250f, 6f, 36f, 9f)
        assertEquals(11f, f.sugars); assertFalse(f.ml); assertTrue(f.readable)
        assertFalse(LabelText.off(250f, 6f, 36f, 9f))
    }

    @Test fun readsAUsTable() = check(
        LabelText.read(lines("Nutrition Facts", "8 servings per container", "Serving size 2/3 cup (55g)", "Amount per serving", "Calories | 230", "Total Fat 8g | 10%",
            "Saturated Fat 1g | 5%", "Trans Fat 0g", "Sodium 160mg | 7%", "Total Carbohydrate 37g | 13%", "Total Sugars 12g", "Includes 10g Added Sugars", "Protein 3g",
            "* 2,000 calories a day is used for general nutrition advice.")),
        55f, 230f, 3f, 37f, 8f,
    )

    @Test fun readsAnIndianTable() = check(
        LabelText.read(lines("Nutritional Information (Approx.)", "Serving size 30 g", "Nutrients | Per 100 g | Per serve", "Energy (kcal) | 534 | 160", "Protein (g) | 7.5 | 2.3",
            "Carbohydrate (g) | 53.8 | 16.1", "Total Fat (g) | 32.1 | 9.6")),
        100f, 534f, 7.5f, 53.8f, 32.1f,
    )

    @Test fun readsAEuropeanDrink() {
        val f = LabelText.read(lines("Nutrition per 100 ml", "Energy | 270 kJ / 64 kcal", "Fat | 3,6 g", "of which saturates | 2,3 g", "Carbohydrate | 4,7 g", "of which sugars | 4,7 g", "Protein | 3,4 g"))
        check(f, 100f, 64f, 3.4f, 4.7f, 3.6f); assertTrue(f.ml)
    }

    @Test fun aGReadAsANineAndAnOReadAsZero() {
        // "26 g" read as "269", "0 g" read as "O g".
        assertEquals(82.5f, LabelText.read(lines("Serving size 2/3 cup (55g)", "Calories 230")).cup!!, 0.1f)
        assertEquals(40f, LabelText.read(lines("Per 1 1/2 cups (60 g)", "Calories 230")).cup!!, 0.1f)
        assertEquals(5f, LabelText.read(lines("Per 2 tbsp (30 g)", "Calories 90")).spoon!!, 0.1f)
        assertEquals(null, LabelText.read(lines("Per 4 crackers (20 g)", "Calories 90")).cup)
        check(LabelText.read(lines("Per 1 cup (30 g)", "Calories 120", "Fat O g", "Carbohydrate 269", "Protein 4 g")), 30f, 120f, 4f, 26f, 0f)
    }

    @Test fun aBlurryPhotoIsNotReadable() {
        assertFalse(LabelText.read(lines("Nutr tion", "Calor es 25", "Fat")).readable)
        assertFalse(LabelText.read(emptyList()).readable)
    }

    @Test fun offersOnlyAFixThatAddsUp() {
        // 6 g of protein, 36 g of carbs and 9 g of fat are 249 kcal; the camera read 3 g of fat.
        assertEquals(LabelText.Fix(LabelText.Field.FAT, 9f), LabelText.fix(250f, 6f, 36f, 3f))
        assertNull(LabelText.fix(250f, 6f, 36f, 9f))
        assertNull(LabelText.fix(600f, 1f, 1f, 1f))
    }

    // ---- The pop-up

    private fun table(rows: List<OrderShot.Line>): Bitmap {
        val b = Bitmap.createBitmap(900, rows.maxOf { it.bottom } + 40, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 34f; color = Color.BLACK }
        Canvas(b).apply { drawColor(Color.WHITE); rows.forEach { drawText(it.text, it.left.toFloat(), it.bottom.toFloat() - 6f, paint) } }
        return b
    }

    private fun shot(name: String) {
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val added = ArrayList<Pair<FoodItem, Float>>()

    private fun open(photos: List<List<OrderShot.Line>?>, typing: Boolean = false, dark: Boolean = false) {
        val left = photos.toMutableList()
        rule.setContent {
            PlateTheme(dark = dark) {
                CompositionLocalProvider(LocalLabelCamera provides { onPhoto, _ ->
                    CameraFrame(busy = false, onSnap = { onPhoto(left.removeAt(0)?.let { LabelPhoto(table(it), it) }) }) { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.DarkGray)) }
                }) {
                    Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                        LabelScanSheet(Meal.LUNCH, typing, onDismiss = {}) { f, amount -> added += f to amount }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test fun photoToLunch() {
        open(listOf(granola))
        shot("label_camera")
        rule.onNodeWithContentDescription("Take the photo").performClick(); rule.waitForIdle()
        shot("label_check")
        rule.onNodeWithContentDescription("Food name").performTextReplacement("Honey granola")
        rule.onNodeWithText("1\u00bd").performScrollTo().performClick()
        rule.onNodeWithText("Add 375 kcal to lunch").performScrollTo().performClick()
        val (food, amount) = added.single()
        assertEquals("Honey granola", food.name)
        assertEquals(82.5f, amount, 0.01f)
        assertEquals(375f, food.kcal100 * amount / 100f, 0.5f)
        assertEquals(20f, food.micros.values.single(), 0.1f)
    }

    @Test fun aMisreadIsAskedAbout() {
        open(listOf(granola.map { if (it.text.startsWith("Fat")) it.copy(text = "Fat / Lipides 3 g") else it }), dark = true)
        rule.onNodeWithContentDescription("Take the photo").performClick(); rule.waitForIdle()
        shot("label_check_dark")
        rule.onNodeWithText("These don't add up to 250 calories. Does the photo say 9 g of fat?").assertExists()
        rule.onNodeWithText("Yes, use 9 g").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("These don't add up", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Add 250 kcal to lunch").assertIsEnabled()
    }

    @Test fun blurryThenAgain() {
        open(listOf(null, granola))
        rule.onNodeWithContentDescription("Take the photo").performClick(); rule.waitForIdle()
        rule.onNodeWithText("COULD NOT READ THAT").assertExists()
        shot("label_blurry")
        rule.onNodeWithText("Try again").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Take the photo").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Add 250 kcal to lunch").assertExists()
    }

    @Test fun typedByHand() {
        open(emptyList(), typing = true)
        shot("label_typed")
        rule.onNodeWithText("Fill in the numbers").assertIsNotEnabled()
        listOf("Food name" to "Lassi", "Calories" to "90", "Serving" to "200", "Protein" to "3", "Carbs" to "12", "Fat" to "3,5").forEach { (box, v) ->
            rule.onNodeWithContentDescription(box).performScrollTo().performTextReplacement(v)
        }
        rule.onNodeWithText("\u00bd").performScrollTo().performClick()
        rule.onNodeWithText("Add 45 kcal to lunch").performScrollTo().performClick()
        assertEquals(100f, added.single().second, 0.01f)
        assertTrue(added.single().first.micros.isEmpty())
    }

    @Test fun measuredByTheCup() {
        open(listOf(granola))
        rule.onNodeWithContentDescription("Take the photo").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Next time you add it: servings or grams").assertExists()
        rule.onNodeWithContentDescription("Food name").performTextReplacement("Honey granola")
        rule.onNodeWithText("Cup").performScrollTo().performClick(); rule.waitForIdle()
        // The label says 1/2 cup is 55 g.
        val one = 110
        rule.onNodeWithText("$one g").assertExists()
        rule.onNodeWithContentDescription("Heavier").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("${one + 10} g").assertExists()
        rule.onNodeWithText("Add 250 kcal to lunch").performScrollTo()
        shot("label_measure")
        rule.onNodeWithText("Add 250 kcal to lunch").performClick()
        val (food, amount) = added.single()
        assertEquals("1 cup", food.servingLabel); assertEquals(one + 10f, food.servingG, 0.01f)
        assertEquals(55f, amount, 0.01f)
    }

    @Test fun aSpiceStartsOnSpoon() {
        open(listOf(granola), dark = true)
        rule.onNodeWithContentDescription("Take the photo").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Food name").performTextReplacement("Ground cumin"); rule.waitForIdle()
        rule.onNodeWithText("1 teaspoon weighs about").performScrollTo()
        rule.onNodeWithText("Add 250 kcal to lunch").performScrollTo()
        shot("label_measure_dark")
        rule.onNodeWithText("Add 250 kcal to lunch").performClick()
        assertEquals("1 teaspoon", added.single().first.servingLabel)
    }

    /** The barcode camera (board CanDigits): the box, zoom and light. */
    @Test fun theTightBarcodeCamera() {
        var zoom by androidx.compose.runtime.mutableFloatStateOf(2f); var light by androidx.compose.runtime.mutableStateOf(false); var closed = false
        rule.setContent {
            PlateTheme { BarcodeFrame(zoom, listOf(1f, 2f, 3f), { zoom = it }, light, { light = it }, { closed = true }) { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Gray)) } }
        }
        rule.waitForIdle(); shot("barcode_camera")
        rule.onNodeWithContentDescription("Zoom 3 times").performClick()
        rule.onNodeWithText("Light off").performClick(); rule.waitForIdle()
        shot("barcode_camera_light")
        rule.onNodeWithText("Light on").assertExists()
        rule.onNodeWithContentDescription("Close").performClick()
        assertEquals(3f, zoom); assertTrue(closed)
    }

    @Test fun theNewBarcodeCard() {
        var scan = false; var type = false
        rule.setContent {
            PlateTheme { Box(Modifier.fillMaxSize().background(Plate.colors.ground).padding(16.dp)) { ScanFailedCard("6 27843 10021 5", "627843100215", { type = true }, { scan = true }, {}, {}, {}) } }
        }
        rule.waitForIdle(); shot("label_new_barcode")
        rule.onNodeWithText("Scan the label").performClick(); rule.onNodeWithText("Type it instead").performClick()
        assertTrue(scan && type)
    }
}
