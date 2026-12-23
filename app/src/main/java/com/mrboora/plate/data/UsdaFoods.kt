package com.mrboora.plate.data

import com.mrboora.plate.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * USDA FoodData Central (public domain, CC0): brand-name foods from manufacturers' labels
 * ("Branded"), and lab-measured whole foods ("Foundation", "SR Legacy") with full vitamins and
 * minerals. A second opinion next to Open Food Facts: label data checked by the USDA, so a
 * listing typed in wrong is rare, and its numbers help spot the wrong ones in Open Food Facts.
 *
 * Needs a free api.data.gov key (build property `plate.fdcKey`, or FDC_API_KEY in the
 * environment). Without one it uses DEMO_KEY, which allows about 30 searches an hour per phone.
 */
object UsdaFoods {
    private const val SEARCH = "https://api.nal.usda.gov/fdc/v1/foods/search"

    suspend fun listings(query: String): List<FoodItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val types = URLEncoder.encode("Branded,Foundation,SR Legacy", "UTF-8")
        val key = BuildConfig.FDC_API_KEY.ifBlank { "DEMO_KEY" }
        val json = get("$SEARCH?api_key=$key&query=$q&pageSize=25&requireAllWords=true&dataType=$types")
        val foods = json.optJSONArray("foods") ?: return@withContext emptyList()
        OpenFoodFacts.relevant((0 until foods.length()).mapNotNull { foods.optJSONObject(it)?.let(::parse) }, query)
    }

    /** Energy, protein, carbs, fat, alcohol. 957/958 are the Atwater energies some whole foods give instead of 208. */
    private val KCAL = listOf("208", "958", "957")

    internal fun parse(f: JSONObject): FoodItem? {
        val desc = f.optString("description").trim()
        if (desc.isEmpty()) return null
        val values = HashMap<String, Pair<Double, String>>()
        val micros = HashMap<String, Float>()
        f.optJSONArray("foodNutrients")?.let { arr ->
            for (i in 0 until arr.length()) {
                val n = arr.optJSONObject(i) ?: continue
                val num = n.optString("nutrientNumber")
                val v = n.optDouble("value")
                if (num.isEmpty() || v.isNaN()) continue
                val unit = n.optString("unitName")
                values[num] = v to unit
                Micro.fromFdc(num, v, unit)?.let { (k, x) -> micros[k] = x }
            }
        }
        val kcal = KCAL.firstNotNullOfOrNull { k -> values[k]?.takeIf { it.second.equals("KCAL", true) }?.first }
            ?: values["268"]?.first?.div(4.184) // kJ
            ?: return null
        if (kcal < 0 || kcal > 950) return null
        fun g(num: String) = values[num]?.first
        val branded = f.optString("dataType") == "Branded"
        val unit = f.optString("servingSizeUnit").lowercase()
        val perMl = unit == "ml" || unit == "mlt"
        // Branded drinks are listed per 100 ml; whole-food ones (milk, juice) are known by name,
        // not by category ("Fruits and Fruit Juices" holds bananas too).
        // A brand-name food weighed in grams is a drink only when its category says so: "Tic Tac
        // Coca-Cola" mints are candy, not a glass of cola (2.15.25 test).
        val category = f.optString("brandedFoodCategory").ifBlank { f.optString("foodCategory") }.lowercase()
        val byName = Portions.isDrink(FoodItem(desc, kcal100 = 0f, protein100 = 0f, carbs100 = 0f, fat100 = 0f))
        val drink = perMl || when {
            !branded -> byName
            category.isBlank() -> byName && kcal <= 150
            else -> DRINK_CATEGORY.containsMatchIn(category) && !NOT_POURED.containsMatchIn(category)
        }
        val size = f.optDouble("servingSize").takeUnless { it.isNaN() || it <= 0 }
        val household = f.optString("householdServingFullText").trim().lowercase()
        // "12 fl oz (360 ml)" with a 355 ml serving showed as "12 fl oz (360 ml) (355 ml)" (2.15.25 test).
        val servingLabel = when {
            size == null -> ""
            household.isBlank() -> "${size.toInt()} ${if (perMl) "ml" else "g"}"
            else -> OpenFoodFacts.servingText(household, size, if (perMl) "ml" else "g")
                .let { if (it.isNotEmpty() && !it.first().isDigit()) "1 $it" else it }
        }
        val unknown = buildString {
            if (g("203") == null) append('p')
            if (g("205") == null) append('c')
            if (g("204") == null) append('f')
        }
        val item = FoodItem(
            name = if (branded) tidy(desc) else desc,
            brand = if (branded) brand(f.optString("brandName").ifBlank { f.optString("brandOwner") }) else "",
            kcal100 = kcal.toFloat(),
            protein100 = (g("203") ?: 0.0).toFloat(),
            carbs100 = (g("205") ?: 0.0).toFloat(),
            fat100 = (g("204") ?: 0.0).toFloat(),
            servingG = (size ?: 100.0).toFloat(),
            servingLabel = servingLabel,
            source = FoodItem.Source.ONLINE,
            unknown = unknown,
            drink = drink,
            micros = micros,
            origin = "USDA",
            countries = setOf(Country.US),
        )
        val checked = item.copy(quality = NutritionCheck.score(item, (g("221") ?: 0.0).toFloat()) ?: NutritionCheck.REJECTED)
        // Drinks are kept per 100 ml; whole-food drinks (milk, juice) are measured per 100 g.
        if (!drink || perMl) return checked
        val d = Portions.density(checked.copy(drink = false)).first
        return checked.copy(
            kcal100 = checked.kcal100 * d, protein100 = checked.protein100 * d, carbs100 = checked.carbs100 * d, fat100 = checked.fat100 * d,
            micros = checked.micros.mapValues { it.value * d }, servingG = if (size == null) 250f else checked.servingG,
        )
    }

    private val DRINK_CATEGORY = Regex("""soda|soft drink|beverage|drink|juice|water|tea\b|coffee|milk|beer|wine|liquor|spirit|smoothie""")

    private val NOT_POURED = Regex("""powder|mix|additive|creamer|ground|bean|candy|confection""")

    /** "The Coca-Cola Company-0049000000016" → "The Coca-Cola Company": a barcode isn't part of the brand. */
    internal fun brand(raw: String): String = tidy(raw.replace(Regex("""[\s-]*\d{6,}\s*$"""), ""))

    /** "COCA-COLA, COLA" → "Coca-Cola, Cola". Names already in mixed case stay as they are. */
    internal fun tidy(s: String): String {
        val t = s.trim()
        if (t.any { it.isLowerCase() }) return t
        return t.lowercase().split(' ').joinToString(" ") { w ->
            w.split('-').joinToString("-") { p -> p.replaceFirstChar(Char::uppercase) }
        }
    }

    private fun get(url: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/json")
        return try {
            if (conn.responseCode !in 200..299) throw OpenFoodFacts.HttpException(conn.responseCode)
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Online search across both sources at once. Each source's listings are checked together, so
 * USDA's label data helps outvote a wrong Open Food Facts listing of the same product. One
 * source failing (no key, no connection to it) still shows the other's results.
 */
object OnlineFoods {
    /** [country]: the person's, so products sold there come first ([Country.firstFor]). */
    suspend fun search(query: String, country: String = "", extra: String = ""): List<FoodItem> = coroutineScope {
        val off = async { runCatching { OpenFoodFacts.listings(query) } }
        val usda = async { runCatching { UsdaFoods.listings(query) } }
        val a = off.await()
        val b = usda.await()
        if (a.isFailure && b.isFailure) throw a.exceptionOrNull()!!
        Sources.offLast(Country.firstFor(OpenFoodFacts.rank(NutritionCheck.clean(interleave(a.getOrDefault(emptyList()), b.getOrDefault(emptyList()))), query), country, extra))
    }

    /** Alternates the two lists, so each source's best matches come first. */
    internal fun <T> interleave(a: List<T>, b: List<T>): List<T> = buildList {
        for (i in 0 until maxOf(a.size, b.size)) {
            a.getOrNull(i)?.let(::add)
            b.getOrNull(i)?.let(::add)
        }
    }
}
