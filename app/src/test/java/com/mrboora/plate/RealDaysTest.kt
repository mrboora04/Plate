package com.mrboora.plate

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mrboora.plate.data.AnnapurnaFoods
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.MixParser
import com.mrboora.plate.data.Packs
import com.mrboora.plate.data.Portions
import com.mrboora.plate.data.Yours
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Whole days of eating, typed the way people type, through the app's real search and both its readers (Boora, Jan 2:
 * "don't just test the app like taking ss of the screen"). Writes what a person would be offered to review/real_days.txt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RealDaysTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val realFetch = Packs.fetch
    private fun served(path: String): ByteArray = File("../packs", path).readBytes().let {
        if (path == "manifest.json") it.decodeToString().replace(Regex("\"minApp\": \\d+"), "\"minApp\": 1").toByteArray() else it
    }
    private fun clear() {
        listOf("plate_annapurna", "plate_packs").forEach { app.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
        Packs.remove(app, "IN-HR"); Packs.remove(app, "IN"); Packs.seen()
    }
    @Before fun start() {
        clear(); Packs.fetch = ::served
        com.mrboora.plate.data.Country.set(app, "CA")
        Packs.add(app, "IN-HR"); runBlocking { Packs.sync(app) }; Packs.seen()
        com.mrboora.plate.data.Premium.on.value = true
    }
    @After fun stop() { clear(); Packs.fetch = realFetch; com.mrboora.plate.data.Premium.on.value = false }

    private fun kcal(f: FoodItem, a: Float) = f.kcalFor(Portions.weight(f, a)).roundToInt()

    /** What Add food offers for [typed], best first. */
    private suspend fun offered(vm: PlateViewModel, typed: String): List<String> {
        val read = AnnapurnaFoods.read(app, typed, Packs.state.value.foods, vm::parseMix, vm::searchLocal)
        val out = ArrayList<String>()
        // One food found by the normal search is shown there, in its own rows.
        val listed = read.lines.size == 1 && read.lines[0].kind.let { it == AnnapurnaFoods.Kind.OTHER || it == AnnapurnaFoods.Kind.REQUEST }
        read.lines.forEach { l -> out += "${l.kind} [${l.typed}] " + l.rows.joinToString(" / ") { "${it.food.name}, ${it.label}, ${kcal(it.food, it.amount)} kcal${if (it.ask) " (asks)" else ""}" } }
        val mix = vm.parseMix(typed)
        if (mix.items.isNotEmpty() && (mix.template != null || mix.dish != null || MixParser.looksLikeMix(typed)))
            out += "MAKE ${mix.template?.id ?: mix.dish?.size?.label ?: "-"}: " + mix.items.joinToString { "${it.label} ${it.grams.roundToInt()} g" } + " = ${mix.items.sumOf { it.food.kcalFor(it.grams).toDouble() }.roundToInt()} kcal, unknown ${mix.unknown}"
        if (read.lines.isEmpty() || listed) {
            val words = if (MixParser.hasAmount(typed)) MixParser.foodWords(typed) else typed
            vm.searchLocal(words).let { f -> if (words != typed) f.sortedBy { it.brand.isNotBlank() } else f }.take(3).forEach { f ->
                val a = MixParser.amountFor(typed, f)?.first ?: Portions.usual(f).second
                out += "SEARCH ${listOf(f.brand, f.name).filter { it.isNotBlank() }.joinToString(" ")}, ${Yours.said(f, a)}, ${kcal(f, a)} kcal"
            }
        }
        return out.ifEmpty { listOf("NOTHING") }
    }

    private val days = mapOf(
        "A day at home" to listOf("chai and 2 biscuit", "2 aloo paratha with dahi", "4 roti matar paneer", "4 roti, matar paneer, salad", "rajma chawal", "1 katori dal 3 roti", "roti sabji", "dudh", "ek glass doodh", "1 apple", "half plate rice and dal", "dahi 100g", "2 roti ghee laga ke", "lassi", "khichdi with ghee", "bhindi ki sabji 2 roti", "egg bhurji and 2 toast"),
        "A work day in Canada" to listOf("double double", "large double double", "2 eggs and toast", "2 eggs 2 toast butter", "3 egg omelette with cheese", "bagel with cream cheese", "subway 6 inch turkey", "mcchicken", "mcdouble no cheese", "big mac and fries", "banana", "banana and peanut butter", "protein shake with milk", "1 scoop protein 300 ml milk", "chicken breast 200g", "200g chicken breast and 150g rice", "chicken rice bowl", "2 slice pizza", "1 beer", "2 busch", "coke can", "timbits", "3 timbits", "granola bar", "instant noodles", "maggi"),
        "Typed in a hurry" to listOf("2roti dal", "roti 2 dal 1", "chiken curry rice", "panner tikka", "chole bhture", "2 rotis + dal + rice", "coffee w milk", "tea", "bread butter", "bread jam", "omlet", "chai x2", "2 chai", "one and a half roti", "aadhi roti", "handful almonds", "10 almonds", "5-6 almonds", "peanuts 50g", "samosa 2 chai 1", "left over dal and rice", "had 2 roti with paneer", "i ate 3 roti and sabji", "some rice and chicken", "ice cream", "dark chocolate 2 pieces", "chips packet"),
        "Gym" to listOf("100g oats", "50g oats 250ml milk 1 banana", "oats with milk and banana", "4 boiled eggs", "4 egg whites", "200g paneer", "100g soya chunks", "whey protein", "1 scoop whey", "greek yogurt 200g", "peanut butter 2 tbsp", "2 tbsp peanut butter 2 brown bread", "sweet potato 200g", "250 ml milk", "moong dal cheela 2", "sprouts 1 bowl", "black coffee", "cold coffee", "banana shake", "mango shake no sugar"),
        "Weekend" to listOf("pani puri 1 plate", "6 golgappe", "butter chicken and 2 naan", "butter chicken 2 garlic naan rice", "chicken biryani", "1 plate biryani and raita", "momos 8", "2 peg whisky", "2 rum and coke", "red wine glass", "popcorn", "gulab jamun 2", "2 samosa with chutney", "pav bhaji", "masala dosa", "poutine", "burger and fries", "dhaba thali", "paneer pizza 3 slices", "1 shot vodka", "diet coke", "cashew 5", "3 egg omelette", "2 cups coffee", "chips"),
    )

    /** The first thing offered, for lines that were badly wrong on Jan 2. Kcal in words people would trust. */
    @Test fun firstAnswersAreRight() = runBlocking {
        val vm = PlateViewModel(app)
        mapOf(
            "10 almonds" to (60..85), "cashew 5" to (35..55), "3 egg omelette" to (340..375), "subway 6 inch turkey" to (380..480),
            "diet coke" to (0..10), "coke can" to (140..165), "chicken breast 200g" to (300..360), "4 egg whites" to (50..80),
            "whey protein" to (90..130), "2 peg whisky" to (120..140), "1 shot vodka" to (90..110), "red wine glass" to (95..130),
            "double double" to (120..140), "100g oats" to (360..400), "2 rum and coke" to (190..215), "mango shake no sugar" to (180..260),
            "2 busch" to (330..350), "100g soya chunks" to (350..360), "50g ragi flour" to (155..165), "6 golgappe" to (180..230), "1 apple" to (80..105), "dark chocolate 2 pieces" to (100..140),
        ).forEach { (typed, range) ->
            val first = offered(vm, typed).first()
            val got = Regex("(\\d+) kcal").find(first)?.groupValues?.get(1)?.toInt()
            org.junit.Assert.assertTrue("$typed: $first", got != null && got in range)
        }
    }

    @Test fun realDays() = runBlocking {
        val vm = PlateViewModel(app)
        val out = StringBuilder()
        days.forEach { (day, lines) ->
            out.append("== $day\n")
            lines.forEach { t -> out.append("> $t\n"); runCatching { offered(vm, t) }.getOrElse { listOf("CRASH $it") }.forEach { out.append("    $it\n") } }
        }
        File(System.getProperty("screenshots.dir") ?: "build/screenshots", "review").apply { mkdirs() }.let { File(it, "real_days.txt").writeText(out.toString()) }
    }
}
