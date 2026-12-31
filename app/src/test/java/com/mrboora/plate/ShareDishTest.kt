package com.mrboora.plate

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.mrboora.plate.data.DishShare
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Mix
import com.mrboora.plate.data.Recipe
import com.mrboora.plate.ui.screens.AmountSheet
import com.mrboora.plate.ui.screens.DishForYouSheet
import com.mrboora.plate.ui.screens.ShareDishSheet
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** "Share a dish with someone" (board ShareDish). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ShareDishTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun food(name: String, kcal: Float, p: Float, c: Float, f: Float) = FoodItem(name, kcal100 = kcal, protein100 = p, carbs100 = c, fat100 = f, micros = mapOf("iron" to 5.7f, "calcium" to 255f))
    private val pinni = Mix.build(
        "Alsi ki pinni",
        listOf(Mix.Part(food("Flax seed", 534f, 18f, 29f, 42f), 100f), Mix.Part(food("Wheat flour", 340f, 13f, 72f, 2.5f), 200f), Mix.Part(food("Ghee", 876f, 0.3f, 0f, 99f), 100f), Mix.Part(food("Sugar", 387f, 0f, 100f, 0f), 150f)),
        13, unit = "pinni",
    )

    /** What matters after a trip: the same dish to four digits. */
    private fun same(a: FoodItem, b: FoodItem?) {
        assertNotNull(b); b!!
        assertEquals(a.name, b.name); assertEquals(a.servingLabel, b.servingLabel); assertEquals(a.servingG, b.servingG, 0.1f)
        assertEquals(a.kcal100, b.kcal100, 0.1f); assertEquals(a.fat100, b.fat100, 0.01f)
        assertEquals(a.recipe, b.recipe); assertEquals(a.micros.keys, b.micros.keys)
        assertTrue(b.perItem); assertEquals("Homemade", b.brand)
    }

    @Test fun aDishArrivesWhole() {
        assertEquals(13, pinni.recipe!!.makes); assertEquals(4, pinni.recipe!!.parts.size)
        same(pinni, DishShare.read(DishShare.write(pinni)))
        same(pinni, DishShare.fromCode(DishShare.code(pinni)!!))
        assertEquals(pinni.recipe, Recipe.decode(pinni.recipe!!.encode()))
    }

    @Test fun aDishFromBeforeRecipesStillGoes() {
        val old = pinni.copy(recipe = null)
        same(old, DishShare.read(DishShare.write(old)))
    }

    @Test fun theCodeCanBeRead() {
        val code = DishShare.code(pinni)!!
        val b = com.mrboora.plate.ui.screens.qr(code).let { Bitmap.createScaledBitmap(it, it.width * 6, it.height * 6, false) }
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        assertEquals(code, QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width, b.height, px)))).text)
    }

    @Test fun badFilesAreRefused() {
        val good = DishShare.write(pinni)
        listOf(
            "", "hello", "[]", "{}", good.replace("\"plate\":1", "\"plate\":2"), good.replace("Alsi ki pinni", "  "),
            good.replace(Regex("\"kcal\":[0-9.]+"), "\"kcal\":-5"), good.replace(Regex("\"kcal\":[0-9.]+"), "\"kcal\":1e30"), good.replace(Regex("\"kcal\":[0-9.]+"), "\"kcal\":\"NaN\""),
            good.replace(Regex("\"n\":13"), "\"n\":0"), good + "x".repeat(70_000), "[".repeat(60_000), good.dropLast(20),
        ).forEach { assertNull(it.take(80), DishShare.read(it)) }
        listOf("PLATE1:", "PLATE1:%%%", "PLATE1:AAAA", "https://example.com").forEach { assertNull(it, DishShare.fromCode(it)) }
        assertFalse(DishShare.isCode("627843100215"))
    }

    @Test fun aNameIsOnePlainLine() {
        val f = DishShare.read(DishShare.write(pinni.copy(name = "Alsi\n ki\u202E pinni " + "x".repeat(200))))!!
        assertTrue(f.name.startsWith("Alsi ki pinni")); assertEquals(60, f.name.length)
    }

    @Test fun neverOverYourOwn() {
        assertEquals("Alsi ki pinni", DishShare.freeName(pinni, emptySet()).name)
        assertEquals("Alsi ki pinni 3", DishShare.freeName(pinni, setOf(pinni.key, pinni.copy(name = "Alsi ki pinni 2").key)).name)
    }

    private fun shot(name: String) {
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(dark: Boolean = false, what: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { PlateTheme(dark = dark) { Box(Modifier.fillMaxSize().background(Plate.colors.ground)) { what() } } }
        rule.waitForIdle()
    }

    @Test fun shareFromTheDish() {
        com.mrboora.plate.data.Premium.on.value = true
        com.mrboora.plate.data.Explain.level.value = com.mrboora.plate.data.Explain.Level.BASICS
        show { AmountSheet(pinni, onDismiss = {}, inline = true, homemade = { com.mrboora.plate.data.HomemadeHelp() }) { _, _ -> } }
        rule.onNodeWithText("Share this dish").assertExists()
        shot("share_from_dish")
        rule.onNodeWithText("Share this dish").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Send to someone").assertExists()
        shot("share_ask")
        rule.onNodeWithText("Show a code").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Code for Alsi ki pinni").assertExists()
        shot("share_code")
    }

    @Test fun theCodeInTheDark() { show(dark = true) { ShareDishSheet(pinni) {} }; rule.onNodeWithText("Show a code").performClick(); rule.waitForIdle(); shot("share_code_dark") }

    @Test fun aDishForYou() {
        var saved = false; var closed = false
        show { DishForYouSheet(pinni, { closed = true }, com.mrboora.plate.data.Meal.DINNER) { saved = true } }
        rule.onNodeWithText("The whole batch makes 13.").assertExists()
        shot("share_for_you")
        assertFalse(saved)
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Save to my foods").performClick()
        rule.mainClock.advanceTimeBy(200)
        assertTrue(saved)
        rule.onNodeWithText("\u2713 Saved to my foods").assertExists()
        rule.mainClock.advanceTimeBy(3_000); rule.waitForIdle()
        assertTrue(closed)
    }

    private fun howMuch(dark: Boolean = false): () -> Float? {
        var had: Float? = null; var closed = false
        show(dark) { DishForYouSheet(pinni, { closed = true }, com.mrboora.plate.data.Meal.DINNER, { had = it }) {} }
        rule.onNodeWithText("Add to dinner").performClick(); rule.waitForIdle()
        rule.onNodeWithText("1 pinni").assertExists()
        rule.onNodeWithContentDescription("More").performClick(); rule.waitForIdle()
        rule.onNodeWithText("1\u00bd pinni").assertExists()
        shot("share_how_much" + if (dark) "_dark" else "")
        rule.onNodeWithText("Add to dinner").performClick(); rule.waitForIdle()
        assertTrue(closed)
        return { had }
    }
    @Test fun addAFriendsDish() { assertEquals(1.5f, howMuch()()) }
    @Test fun addAFriendsDishInTheDark() { howMuch(true) }
    @Test fun aDishForYouLarge() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); show { DishForYouSheet(pinni, {}) {} }; shot("share_for_you_large") }

    @Test fun aDishForYouInTheDark() { show(dark = true) { DishForYouSheet(pinni, {}, com.mrboora.plate.data.Meal.DINNER) {} }; shot("share_for_you_dark") }
}
