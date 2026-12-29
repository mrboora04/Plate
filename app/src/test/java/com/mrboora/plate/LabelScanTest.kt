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
import androidx.compose.runtime.mutableStateOf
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
import com.mrboora.plate.data.Yours
import com.mrboora.plate.ui.screens.CameraOn
import com.mrboora.plate.ui.screens.LabelPhoto
import com.mrboora.plate.ui.screens.LocalStillCamera
import com.mrboora.plate.ui.screens.PacketScan
import com.mrboora.plate.ui.screens.PacketStart
import com.mrboora.plate.ui.screens.ScanFailedCard
import com.mrboora.plate.ui.screens.StillCamera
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
        assertEquals(mapOf("fibre" to 4f, "sugars" to 11f, "satfat" to 1f, "sodium" to 75f), f.also); assertFalse(f.ml); assertTrue(f.readable)
        assertEquals(55f, f.own)
        assertFalse(LabelText.off(250f, 6f, 36f, 9f))
    }

    @Test fun readsAUsTable() = check(
        LabelText.read(lines("Nutrition Facts", "8 servings per container", "Serving size 2/3 cup (55g)", "Amount per serving", "Calories | 230", "Total Fat 8g | 10%",
            "Saturated Fat 1g | 5%", "Trans Fat 0g", "Sodium 160mg | 7%", "Total Carbohydrate 37g | 13%", "Total Sugars 12g", "Includes 10g Added Sugars", "Protein 3g",
            "* 2,000 calories a day is used for general nutrition advice.")),
        55f, 230f, 3f, 37f, 8f,
    )

    @Test fun readsAnIndianTable() {
        val f = LabelText.read(lines("Nutritional Information (Approx.)", "Serving size 30 g", "Nutrients | Per 100 g | Per serve", "Energy (kcal) | 534 | 160", "Protein (g) | 7.5 | 2.3",
            "Carbohydrate (g) | 53.8 | 16.1", "Total Fat (g) | 32.1 | 9.6", "Saturated Fat (g) | 13.4 | 4.0",
            "Sodium (mg) | 780 | 234", "Vitamin C | 12 %"))
        check(f, 100f, 534f, 7.5f, 53.8f, 32.1f)
        // Per 100 g is kept; only the serving's weight comes from beside it.
        assertEquals(30f, f.own); assertEquals(mapOf("satfat" to 13.4f, "sodium" to 780f), f.also)
    }

    @Test fun thePer100ColumnIsReadWhicheverSideItIsOn() {
        val f = LabelText.read(lines("Nutrition Information", "Servings per pack: 5", "Net Qty: 150 g", "| Per serve (30 g) | Per 100 g", "Energy | 168 kcal | 560 kcal", "Protein | 4.8 g | 16 g",
            "Carbohydrate | 12 g | 40 g", "Of which sugars | 0.9 g | 3 g", "Total fat | 11.4 g | 38 g", "Salt | 0.6 g | 2 g"))
        check(f, 100f, 560f, 16f, 40f, 38f)
        assertEquals(30f, f.own); assertEquals(5f, f.packs); assertEquals(150f, f.pack)
        assertEquals(3f, f.sugars); assertEquals(800f, f.also.getValue("sodium"), 0.1f)
    }

    @Test fun kilojoulesAreTurnedIntoCalories() {
        fun kcal(vararg energy: String) = LabelText.read(lines("Nutrition per 100 g", *energy, "Protein 7 g", "Carbohydrate 54 g", "Fat 32 g")).kcal
        assertEquals(535f, kcal("Energy 2240 kJ")); assertEquals(535f, kcal("Energy (kJ) | 2240")); assertEquals(535f, kcal("Energy 2,240 kJ"))
        assertEquals(534f, kcal("Energy 2240 kJ", "534 kcal")); assertEquals(534f, kcal("Energy (kJ/kcal) | 2240/534")); assertEquals(534f, kcal("Energy (kJ) 2240 (kcal) 534"))
    }

    @Test fun piecesPacksAndSizes() {
        fun top(row: String, more: String = "") = LabelText.read(lines(row, more, "Calories 140"))
        top("Per 3 cookies (30 g)").let { assertEquals(10f, it.piece); assertEquals("3 cookies", it.pieces); assertNull(it.pack) }
        assertNull(top("Per 1 cup (30 g)").piece)
        // One pouch is the whole pack, and so is one can.
        assertEquals(40f, top("Per 1 pouch (40 g)").pack); assertNull(top("Per 1 pouch (40 g)").piece)
        top("Per 1 can (355 ml)").let { assertTrue(it.ml); assertEquals(355f, it.pack) }
        assertEquals(175f, top("Per 1 container (175 g)").own)
        top("Serving size 2/3 cup (55g)", "About 8 servings per container").let { assertEquals(8f, it.packs); assertNull(it.pack) }
        // A serving without a weight: nothing is made up.
        top("Per serving").let { assertNull(it.serving); assertNull(it.own) }
        assertEquals(240f, top("Serving size 100 g", "Net Wt 400 g Drained weight 240 g").pack)
        assertEquals(LabelText.Pack(25f, false), LabelText.size("6 x 25 g")); assertEquals(LabelText.Pack(1500f, true), LabelText.size("1,5 L")); assertNull(LabelText.size("12"))
    }

    @Test fun whatWasNotReadIsLeftOut() {
        val f = LabelText.read(lines("Per 1 bar (40 g)", "Calories 170", "Fat 8 g", "Saturated 9 g", "Carbohydrate 20 g", "Fibre 0 g", "Sugars 12", "Protein 4 g", "Sodium 1,200 mg", "Potassium 10 %", "Iron 2.5 mg | 14 %", "Vitamin D 5 \u00b5g"))
        // More saturated than fat, no unit, only a %: left out. A printed 0 is a 0.
        assertEquals(mapOf("fibre" to 0f, "sodium" to 1200f, "iron" to 2.5f, "vitD" to 5f), f.also)
        assertEquals(40f, f.piece)
    }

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
    private var closed by mutableStateOf(false)
    private val code = mutableStateOf<String?>(null)

    /** Bikaneri bhujia, per 100 g, with nothing about a serving. */
    private val bhujia = lines("Nutritional Information per 100 g", "Energy | 560 kcal", "Protein | 16 g", "Carbohydrate | 40 g", "Of which sugars | 3 g", "Total Fat | 38 g", "Saturated fat | 10 g", "Sodium | 800 mg")

    private fun open(
        photos: List<List<OrderShot.Line>?>, typing: Boolean = false, dark: Boolean = false, on: CameraOn = CameraOn.LABEL, name: String = "", word: String = "pack", pack: LabelText.Pack? = null, font: Float = 1f,
    ) {
        val still = StillCamera("8901234567894", photos.map { p -> p?.let { LabelPhoto(table(it), it) } }.toMutableList())
        rule.setContent {
            PlateTheme(dark = dark) {
                val d = androidx.compose.ui.platform.LocalDensity.current
                CompositionLocalProvider(LocalStillCamera provides still, androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, font)) {
                    Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                        if (!closed) PacketScan(PacketStart(on, typing), Meal.LUNCH, name, word, code.value, pack, false, { c, unknown -> code.value = c; unknown() }, {}, {}, { closed = true }) { f, amount -> added += f to amount }
                    }
                }
            }
        }
        rule.waitForIdle()
    }
    private fun snap() { rule.onNodeWithContentDescription("Take the photo").performClick(); rule.waitForIdle() }
    private fun tap(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); rule.waitForIdle() }

    @Test fun aNewBarcodeThenItsLabel() {
        open(listOf(bhujia), on = CameraOn.BARCODE, name = "bikaneri bhujia", word = "packet")
        rule.onNodeWithText("Fill the box with the bars").assertExists()
        shot("packet_barcode")
        rule.onNodeWithContentDescription("Zoom 3 times").performClick(); rule.onNodeWithText("Light off").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Light on").assertExists()
        rule.onNodeWithContentDescription("Camera picture").performClick(); rule.waitForIdle()
        rule.onNodeWithText("New barcode. Now its label").assertExists()
        shot("packet_new")
        snap()
        rule.onNodeWithText("From your photo. The barcode is saved with it.").assertExists()
        shot("packet_check")
        // Nothing is picked, and a serving the label doesn't weigh isn't offered.
        rule.onNodeWithText("Pick how much").assertIsNotEnabled()
        rule.onNodeWithText("1 serving").assertDoesNotExist()
        rule.onNodeWithText("Also saved from the label: sugars 3 g, saturated fat 10 g, sodium 800 mg").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Clear one to leave it out.").performScrollTo()
        shot("packet_also")
        rule.onNodeWithText("Sugars").performTextReplacement(""); rule.waitForIdle()
        tap("Whole packet")
        rule.onNodeWithText("Type the packet\u2019s size").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("How big is one packet?").performScrollTo().performTextReplacement("150"); rule.waitForIdle()
        rule.onNodeWithText("Add 840 kcal to lunch").performScrollTo()
        shot("packet_whole")
        rule.onNodeWithText("Add 840 kcal to lunch").performClick()
        val (food, amount) = added.single()
        assertEquals("Bikaneri bhujia", food.name); assertEquals(150f, amount, 0.01f); assertEquals(560f, food.kcal100, 0.01f)
        assertEquals(mapOf("satfat" to 10f, "sodium" to 800f), food.micros)
        // Next time it's one packet.
        assertEquals("1 packet \u00b7 150 g", Yours.say(food, 150f)); assertEquals("\u00bd packet \u00b7 75 g", Yours.say(food, 75f))
    }

    @Test fun photoToLunch() {
        open(listOf(granola))
        shot("packet_label")
        snap()
        rule.onNodeWithText("Pick how much").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Food name").performTextReplacement("Honey granola")
        rule.onNodeWithText("55 g, from the label").assertExists()
        tap("1 serving")
        rule.onNodeWithText("Add 250 kcal to lunch").performScrollTo()
        shot("packet_serving")
        rule.onNodeWithText("Add 250 kcal to lunch").performClick()
        val (food, amount) = added.single()
        assertEquals("Honey granola", food.name); assertEquals("1 serving (55 g)", food.servingLabel)
        assertEquals(55f, amount, 0.01f)
        assertEquals(250f, food.kcal100 * amount / 100f, 0.5f)
        assertEquals(20f, food.micros.getValue("sugars"), 0.1f)
    }

    @Test fun halfAPackAndGrams() {
        open(listOf(bhujia), pack = LabelText.Pack(200f, false), dark = true)
        snap(); tap("Half the pack")
        // The barcode gave the size, so it isn't asked.
        rule.onNodeWithText("How big is one pack?").assertDoesNotExist()
        rule.onNodeWithText("Add 560 kcal to lunch").assertIsEnabled()
        tap("Enter grams")
        rule.onNodeWithText("Type the grams").assertIsNotEnabled()
        rule.onNodeWithText("Grams").performScrollTo().performTextReplacement("40"); rule.waitForIdle()
        rule.onNodeWithText("Add 224 kcal to lunch").performScrollTo()
        shot("packet_grams_dark")
        rule.onNodeWithText("Add 224 kcal to lunch").performClick()
        assertEquals(40f, added.single().second, 0.01f)
    }

    @Test fun aPackOfOneServingIsPicked() {
        open(listOf(lines("Nutrition Facts", "Per 1 can (355 ml)", "Calories 140", "Fat 0 g", "Carbohydrate 39 g", "Sugars 39 g", "Protein 0 g")))
        snap()
        rule.onNodeWithText("How much did you drink?").assertExists(); rule.onNodeWithText("Spoon, cup or piece").assertDoesNotExist()
        rule.onNodeWithText("Add 140 kcal to lunch").performScrollTo()
        shot("packet_drink")
        rule.onNodeWithText("Add 140 kcal to lunch").performClick()
        added.single().let { (f, ate) -> assertTrue(f.drink); assertEquals(355f, ate, 0.01f); assertEquals("1 pack", f.servingLabel) }
    }

    @Test fun aServingWithoutAWeight() {
        open(listOf(lines("Nutrition Facts per serving", "Calories 300", "Fat 10 g", "Carbohydrate 40 g", "Protein 12 g")))
        snap()
        rule.onNodeWithText("Enter grams").assertDoesNotExist(); rule.onNodeWithText("Whole pack").assertDoesNotExist()
        tap("1 serving"); tap("Add 300 kcal to lunch")
        added.single().let { (f, ate) -> assertTrue(f.perItem); assertEquals(1f, ate, 0f); assertEquals(300f, f.kcalFor(ate), 0.01f) }
    }

    @Test fun aMisreadIsAskedAbout() {
        open(listOf(granola.map { if (it.text.startsWith("Fat")) it.copy(text = "Fat / Lipides 3 g") else it }), dark = true)
        snap()
        shot("packet_check_dark")
        rule.onNodeWithText("These don't add up to 250 calories. Does the photo say 9 g of fat?").assertExists()
        tap("Yes, use 9 g")
        rule.onNodeWithText("These don't add up", substring = true).assertDoesNotExist()
        tap("1 serving")
        rule.onNodeWithText("Add 250 kcal to lunch").assertIsEnabled()
    }

    @Test fun blurryThenAgain() {
        open(listOf(null, granola))
        snap()
        rule.onNodeWithText("COULD NOT READ THAT").assertExists()
        shot("label_blurry")
        rule.onNodeWithText("Try again").performClick(); rule.waitForIdle()
        snap()
        rule.onNodeWithText("From your photo.").assertExists()
    }

    @Test fun typedByHand() {
        open(emptyList())
        rule.onNodeWithText("Type it").performClick(); rule.waitForIdle()
        shot("label_typed")
        rule.onNodeWithText("Fill in the numbers").assertIsNotEnabled()
        listOf("Food name" to "Lassi", "Calories" to "90", "The label is per" to "200", "Protein" to "3", "Carbs" to "12", "Fat" to "3,5").forEach { (box, v) ->
            rule.onNodeWithContentDescription(box).performScrollTo().performTextReplacement(v)
        }
        tap("1 serving"); tap("Add 90 kcal to lunch")
        assertEquals(200f, added.single().second, 0.01f)
        assertTrue(added.single().first.micros.isEmpty())
    }

    @Test fun measuredByTheCup() {
        open(listOf(granola)); snap()
        rule.onNodeWithContentDescription("Food name").performTextReplacement("Honey granola")
        tap("Spoon, cup or piece"); tap("Cup")
        // The label says 1/2 cup is 55 g.
        val one = 110
        rule.onNodeWithText("$one g").assertExists()
        rule.onNodeWithContentDescription("Heavier").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("${one + 10} g").assertExists()
        rule.onNodeWithText("Pick how much").assertIsNotEnabled()
        tap("\u00bd cup")
        rule.onNodeWithText("Add 273 kcal to lunch").performScrollTo()
        shot("label_measure")
        rule.onNodeWithText("Add 273 kcal to lunch").performClick()
        val (food, amount) = added.single()
        assertEquals("1 cup", food.servingLabel); assertEquals(one + 10f, food.servingG, 0.01f)
        assertEquals(60f, amount, 0.01f)
    }

    @Test fun cookiesCanBeCounted() {
        open(listOf(lines("Per 3 cookies (30 g)", "Calories 150", "Fat 7 g", "Carbohydrate 20 g", "Protein 2 g"))); snap()
        rule.onNodeWithText("3 cookies, 30 g, from the label").assertExists()
        tap("Spoon, cup or piece"); tap("Piece"); rule.onNodeWithText("10 g").assertExists()
        tap("2 pieces"); tap("Add 100 kcal to lunch")
        assertEquals(20f, added.single().second, 0.01f)
    }

    @Test fun aSpiceStartsOnSpoon() {
        open(listOf(granola), dark = true, name = "Ground cumin"); snap()
        rule.onNodeWithText("1 teaspoon weighs about").performScrollTo()
        tap("1 tsp")
        shot("label_measure_dark")
        rule.onNodeWithText("Add ", substring = true).performScrollTo().performClick()
        assertEquals("1 teaspoon", added.single().first.servingLabel)
    }

    @Test fun closingOnPurposeAndTurning() {
        open(emptyList(), on = CameraOn.BARCODE)
        rule.onNodeWithText("Label").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Fit the label in the box").assertExists(); rule.onNodeWithText("Type it").assertExists()
        rule.onNodeWithText("Barcode").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Type the number").assertExists()
        rule.onNodeWithContentDescription("Close").performClick()
        assertTrue(closed)
    }

    @Test fun bigWordsFit() {
        open(listOf(bhujia), font = 2f)
        shot("packet_label_huge")
        rule.onNodeWithText("Barcode").performClick(); rule.waitForIdle(); shot("packet_barcode_huge")
        rule.onNodeWithText("Label").performClick(); rule.waitForIdle(); snap()
        tap("Whole pack"); shot("packet_check_huge")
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
