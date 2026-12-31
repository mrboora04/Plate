package com.mrboora.plate

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.Activity
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.Profile
import com.mrboora.plate.data.Sex
import com.mrboora.plate.ui.screens.TodayScreen
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.OrderShot
import com.mrboora.plate.data.RestaurantFoods
import com.mrboora.plate.ui.screens.OrderSheet
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PlateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime

/** "Log an order from a screenshot" (board OrderShot): the words on a picture, matched to the chain's own menu. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class OrderShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val menus by lazy { RestaurantFoods(app).apply { country = "CA" }.let { r -> r.chains().associate { it.name to OrderShot.menu(r.menu(it.name), "CA") } } }
    private val now = LocalDateTime.of(2026, 12, 25, 9, 0)

    /** Rows of text down a picture; a tab puts the next words on the same height, further right. */
    private fun read(vararg rows: String, bill: Boolean = false) = OrderShot.read(
        rows.flatMapIndexed { i, r -> r.split('\t').mapIndexed { x, t -> OrderShot.Line(t, x * 300, i * 60, i * 60 + 40) } }, menus, bill, now,
    )

    private val burgers get() = read(
        "9:41", "Burger King", "Dec 24, 2026 at 11:19 PM", "2×\tOriginal Chicken Sandwich\t\$17.98", "1×\tOnion Rings\t\$4.49", "Medium", "1×\tGarden side\t\$3.99",
        "Subtotal\t\$26.46", "Delivery Fee\t\$1.99", "Tax\t\$3.70", "Total\t\$32.15", "12 King St W", "Visa •••• 4242",
    )

    private fun said(o: OrderShot.Order) = o.rows.map { "${it.qty} ${it.food?.name ?: "? ${it.said}"}" }

    @Test fun aDeliveryOrder() {
        val o = burgers
        assertEquals("Burger King", o.chain)
        assertEquals(listOf("2 Original Chicken Sandwich", "1 Onion Rings (Medium)", "1 ? Garden side"), said(o))
        assertTrue(o.rows.none { it.sizeGuessed })
        assertEquals(LocalDateTime.of(2026, 12, 24, 23, 19), o.at)
    }

    @Test fun aPrintedBill() {
        val o = read("McDONALD'S CANADA", "123 MAIN ST", "2026-12-24 18:05", "1 BIG MAC\t7.49", "10 CHICKEN MCNUGGETS\t9.99", "2 SM FRIES\t5.98", "SUBTOTAL\t23.46", "HST 13%\t3.05", bill = true)
        assertEquals("McDonald's", o.chain)
        assertEquals(LocalDateTime.of(2026, 12, 24, 18, 5), o.at)
        assertEquals("1 Big Mac", said(o)[0])
        assertEquals(3, o.rows.size)
        assertEquals(1, o.rows[1].qty)
        assertTrue(said(o).toString(), "10" in o.rows[1].food!!.name)
        assertEquals(2, o.rows[2].qty)
        assertTrue(said(o).toString(), "Small" in o.rows[2].food!!.name)
    }

    @Test fun aLookalikeIsNotCounted() {
        // The menu has a plain and a spicy one, and no "Cheesy" one: a near name must not lend its calories.
        assertNull(read("Burger King", "1x Cheesy Original Chicken Sandwich").rows.single().food)
        assertEquals("Spicy Original Chicken Sandwich", read("Burger King", "1x Spicy Original Chicken Sandwich").rows.single().food!!.name)
        assertNull(read("Burger King", "1x Whopper Meal").rows.single().food)
        val rings = read("Burger King", "1x Onion Rings").rows.single()
        assertEquals("Onion Rings (Medium)", rings.food!!.name)
        assertTrue(rings.sizeGuessed)
    }

    @Test fun aMealWithItsPartsListed() {
        assertEquals(listOf("1 Whopper", "1 Fries (Medium)"), said(read("Burger King", "1x Whopper Meal\t\$14.99", "Whopper", "Medium Fries", "No onions")))
    }

    @Test fun aLongNameOnTwoLines() {
        assertEquals(listOf("1 Deluxe Crispy Chicken Sandwich"), said(read("Burger King", "1x Deluxe Crispy\t\$9.99", "Chicken Sandwich")))
    }

    @Test fun theTimeOrdered() {
        assertEquals(LocalDateTime.of(2026, 12, 24, 23, 19), read("9:41", "Burger King", "Placed 11:19 PM", "1x Whopper").at)
        assertEquals(LocalDateTime.of(2026, 12, 25, 8, 30), read("9:41", "Burger King", "Placed 8:30 AM", "1x Whopper").at)
        assertNull("the phone's own clock", read("9:41", "Burger King", "1x Whopper").at)
    }

    @Test fun aPlaceWithNoMenu() {
        val o = read("Some Cafe", "1x Soup of the day\t\$8.00", "Total\t\$8.00")
        assertNull(o.chain)
        assertEquals(listOf("1 ? Soup of the day"), said(o))
    }

    // ---- The receipt

    private val me = Profile(name = "Test", sex = Sex.MALE, age = 27, heightCm = 175f, weightKg = 80f, goalWeightKg = 74f, activity = Activity.entries.first(), goal = Goal.LOSE, paceKgPerWeek = 0.5f)
    private var added: Pair<LocalDateTime, List<Pair<FoodItem, Int>>>? = null
    private var build: String? = null
    private var to: Meal? = null
    private var closed = false

    private fun open(dark: Boolean = false, order: OrderShot.Order = burgers) {
        rule.setContent {
            PlateTheme(dark = dark) {
                // Over Today, dimmed as the phone dims behind a pop-up (the test window doesn't draw that).
                Box(Modifier.fillMaxSize().background(Plate.colors.ground)) {
                    TodayScreen(me, Nutrition.targets(me), 0L, emptyList(), 0, PaddingValues(top = 24.dp), {}, {}, {}, {}, {})
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
                    OrderSheet(order, { closed = true }, { build = it }) { at, meal, eaten -> added = at to eaten; to = meal }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { captureWithPopups(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun addWhatIAte() {
        open()
        rule.onNodeWithText("1,660").assertExists() // 2 × 680 + 300
        shot("order_shot")
        rule.onNodeWithText("Make it yourself").performClick()
        assertEquals("Garden side", build)
        rule.onNodeWithContentDescription("Fewer Original Chicken Sandwich").performClick()
        rule.onNodeWithText("Onion Rings, medium").performClick()
        rule.onNodeWithText("680").assertExists()
        shot("order_shot_unticked")
        // Ordered at 11:19 PM: a snack, until another meal is picked.
        rule.onNodeWithText("Add to snacks").assertExists()
        rule.onNodeWithContentDescription("Meal: Snacks. Change it").performClick(); rule.waitForIdle(); shot("order_shot_menu")
        rule.onNodeWithText("Dinner").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Add to dinner").performClick(); rule.waitForIdle()
        assertEquals(Meal.DINNER, to); assertTrue(closed)
        val (at, eaten) = added!!
        assertEquals(LocalDateTime.of(2026, 12, 24, 23, 19), at)
        assertEquals(listOf("Original Chicken Sandwich" to 1), eaten.map { it.first.name to it.second })
    }

    @Test fun dark() { open(dark = true); shot("order_shot_dark"); rule.onNodeWithContentDescription("Meal: Snacks. Change it").performClick(); rule.waitForIdle(); shot("order_shot_menu_dark") }

    @Test fun largeText() {
        org.robolectric.RuntimeEnvironment.setFontScale(2f); open()
        shot("order_shot_large")
        rule.onNodeWithText("Add to snacks").performScrollTo()
        shot("order_shot_large_end")
    }

    @Test fun bill() { open(order = read("Tim Hortons", "8:05 AM", "2 Farmers Wrap Bacon\t9.98", "1 Double Double\t2.19", bill = true)); shot("order_shot_bill") }
}
