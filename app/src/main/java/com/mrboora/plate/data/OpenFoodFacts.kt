package com.mrboora.plate.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Food search using the open Open Food Facts database (data under the ODbL). */
object OpenFoodFacts {
    private const val WORLD = "https://world.openfoodfacts.org"
    private const val SEARCH = "https://search.openfoodfacts.org"
    private const val FIELDS = "code,product_name,brands,nutriments,serving_quantity,serving_size,nutrition_data_per,quantity,categories_tags,countries_tags"

    /**
     * Uses the newer search service first; the classic search.pl endpoint is often
     * overloaded (HTTP 503), so it is only a fallback.
     */
    suspend fun search(query: String): List<FoodItem> = rank(NutritionCheck.clean(listings(query)), query)

    /** Every matching listing, unchecked: [OnlineFoods] checks them together with USDA's. */
    suspend fun listings(query: String): List<FoodItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        relevant(searchRaw(q), query)
    }

    private val STOP = setOf("the", "and", "with", "of", "from", "at", "in", "a", "an")

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9 ]"), "")

    /**
     * The search services match loosely ("papa burger" returns root beer and "Papas" chips).
     * Keep only products whose name or brand contains every word the user typed.
     */
    fun relevant(items: List<FoodItem>, query: String): List<FoodItem> {
        val terms = norm(query.replace('&', ' ')).split(' ').filter { it.length > 1 && it !in STOP }
        if (terms.isEmpty()) return items
        return items.filter { item ->
            val words = norm("${item.name} ${item.brand}".replace('&', ' ')).split(' ').toSet()
            val compact = norm("${item.name} ${item.brand}").replace(" ", "")
            terms.all { t -> words.any { it.startsWith(t) } || (t.length >= 4 && compact.contains(t)) }
        }
    }

    /**
     * Puts what the user asked for first. 2.15.25 test: "Coca-Cola" listed Minute Maid Lemonade,
     * Powerade and Dasani above Coke, because the Coca-Cola Company is their brand. So:
     *  0. the name starts with what was typed ("Coca-Cola", "Coca-Cola Cherry")
     *  1. every word is in the name ("Tic Tac Coca-Cola")
     *  2. some words only match the brand (Powerade by Coca-Cola)
     * Within a group the order stays as it was (trusted listings first, then each source's ranking).
     */
    fun rank(items: List<FoodItem>, query: String): List<FoodItem> {
        val terms = norm(query.replace('&', ' ')).split(' ').filter { it.length > 1 && it !in STOP }
        if (terms.isEmpty()) return items
        val compactQuery = terms.joinToString("")
        return items.sortedBy { item ->
            val name = norm(item.name.replace('&', ' '))
            val words = name.split(' ')
            val compact = name.replace(" ", "")
            val inName = terms.all { t -> words.any { it.startsWith(t) } || (t.length >= 4 && compact.contains(t)) }
            when {
                compact.startsWith(compactQuery) -> 0
                inName -> 1
                else -> 2
            }
        }
    }

    private val UNIT_WORDS = setOf(
        "g", "gr", "gram", "grams", "kg", "mg", "ml", "cl", "dl", "l", "lt", "litre", "liter", "oz", "floz", "lb",
        "cup", "cups", "can", "cans", "bottle", "bottles", "glass", "piece", "pieces", "pc", "pcs", "slice", "slices",
        "portion", "portions", "serving", "servings", "tbsp", "tsp", "bar", "bars", "pack", "packet", "cookie", "cookies",
        "biscuit", "biscuits", "item", "items", "unit", "units", "scoop", "scoops", "stick", "sticks", "pouch", "carton",
        "box", "bag", "sachet", "tablet", "tablets", "mints", "pot", "egg", "eggs", "wrap", "patty",
    )

    /**
     * Tidies a serving label from a label database. 2.15.25 test: "150.0g (146 ml)" and "8.55 oza".
     *  - "150.0g" → "150 g"
     *  - a bare weight or volume ("150 g") → "" (the amount chip already says it, in g or ml)
     *  - a number and a word that isn't a unit ("8.55 oza") → "" (a typo; the amount shows instead)
     *  - "12 fl oz (360 ml)" with [amount] 355 ml → "12 fl oz (355 ml)": one size in brackets, the one used
     */
    internal fun servingText(label: String, amount: Double? = null, unit: String = "g"): String {
        var t = label.trim().replace(Regex("""\s+"""), " ")
            .replace(Regex("""(\d)(g|ml|kg|oz|cl|l)\b""", RegexOption.IGNORE_CASE), "$1 $2")
            .replace(Regex("""(\d)[.,]0+\b"""), "$1")
        if (t.isEmpty()) return ""
        if (amount != null) t = t.replace(Regex("""\s*\([^)]*\)"""), "").trim()
        val one = Regex("""^[\d.,/]+\s*([a-zA-Z.]+)$""").find(t)
        if (one != null) {
            val w = one.groupValues[1].lowercase().replace(".", "")
            if (w in setOf("g", "gr", "ml", "grams", "gram") || w !in UNIT_WORDS) return ""
        }
        if (amount != null) return "$t (${amount.toInt()} $unit)"
        return t
    }

    private suspend fun searchRaw(q: String): List<FoodItem> {
        val primary = runCatching {
            val json = get("$SEARCH/search?q=$q&page_size=30&fields=$FIELDS")
            parseList(json.optJSONArray("hits"))
        }
        return primary.getOrNull()?.takeIf { it.isNotEmpty() } ?: run {
            val fallback = runCatching {
                val json = get("$WORLD/cgi/search.pl?search_terms=$q&search_simple=1&action=process&json=1&page_size=25&fields=$FIELDS")
                parseList(json.optJSONArray("products"))
            }
            // Report an error only if both services failed.
            fallback.getOrNull() ?: primary.getOrNull() ?: throw (fallback.exceptionOrNull() ?: IOException("search failed"))
        }
    }

    /** A scanned product is shown even when its numbers don't add up ([FoodItem.quality]), with a warning. */
    /** A code it knows without the numbers: its name and pack size needn't be asked again on the label. */
    data class Listed(val code: String, val name: String, val pack: LabelText.Pack?)
    @Volatile private var listed: Listed? = null
    fun listed(code: String): Listed? = listed?.takeIf { it.code == code.filter(Char::isDigit) }

    suspend fun barcode(code: String): FoodItem? = withContext(Dispatchers.IO) {
        val clean = code.filter { it.isDigit() }
        if (clean.isEmpty()) return@withContext null
        val json = try {
            get("$WORLD/api/v2/product/$clean.json?fields=$FIELDS")
        } catch (e: HttpException) {
            if (e.code == 404) return@withContext null else throw e
        }
        if (json.optInt("status") != 1) null else json.optJSONObject("product")?.let { p ->
            parse(p) ?: null.also { listed = Listed(clean, p.optString("product_name").trim(), LabelText.size(p.optString("quantity"))) }
        }
    }

    private fun parseList(arr: JSONArray?): List<FoodItem> {
        if (arr == null) return emptyList()
        // Same-named listings with different numbers all stay: the checks compare them.
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parse) }
    }

    internal fun parse(p: JSONObject): FoodItem? {
        val name = p.optString("product_name").trim()
        if (name.isEmpty()) return null
        val n = p.optJSONObject("nutriments") ?: return null
        fun num(k: String) = if (n.has(k)) n.optDouble(k).takeUnless { it.isNaN() } else null
        val kcal = num("energy-kcal_100g") ?: num("energy-kj_100g")?.div(4.184) ?: num("energy_100g")?.div(4.184) ?: return null
        // Impossible numbers (nothing has more than pure fat's 900 kcal per 100 g) mean a broken entry.
        if (kcal < 0 || kcal > 950) return null
        val serving = p.optDouble("serving_quantity", 100.0).let { if (it.isNaN() || it <= 0) 100.0 else it }
        // The new search service returns brands as an array, the classic API as a comma-separated string.
        val brand = when (val b = p.opt("brands")) {
            is JSONArray -> b.optString(0)
            is String -> b.split(",").first()
            else -> ""
        }.trim().let(::brandName)
        // A drink when its label says so: nutrition per 100 ml, a drink category, or a pack in ml.
        val cats = p.optJSONArray("categories_tags")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
        val packMl = ML.find(p.optString("quantity").lowercase())?.let { m -> m.groupValues[1].replace(',', '.').toDoubleOrNull()?.times(UNIT_ML.getValue(m.groupValues[2])) }
        // A pack in ml alone doesn't make a drink: oil, syrup and ketchup come in bottles too.
        // Cola-flavoured mints or gum are candy, whatever their label says (2.15.26 test: Tic Tac
        // "Coca-Cola Flavored Mints" showed as "1 glass (250 ml)").
        val candy = CANDY.containsMatchIn("$name $brand".lowercase()) || cats.any { it in CANDY_CATEGORIES }
        val drink = !candy && (p.optString("nutrition_data_per") == "100ml" || cats.any { it in DRINK_CATEGORIES } || (packMl != null && kcal <= 150))
        val (rawServing, servingAmount) = drinkServing(drink, packMl, p.optString("serving_size"), p.optString("quantity"), cats, serving, p.has("serving_quantity"))
        val servingLabel = servingText(rawServing)
        val unknown = buildString {
            if (num("proteins_100g") == null) append('p')
            if (num("carbohydrates_100g") == null) append('c')
            if (num("fat_100g") == null) append('f')
        }
        val raw = FoodItem(
            name = cleanName(name, brand),
            brand = brand,
            kcal100 = kcal.toFloat(),
            protein100 = (num("proteins_100g") ?: 0.0).toFloat(),
            carbs100 = (num("carbohydrates_100g") ?: 0.0).toFloat(),
            fat100 = (num("fat_100g") ?: 0.0).toFloat(),
            servingG = servingAmount.toFloat(),
            servingLabel = servingLabel,
            source = FoodItem.Source.ONLINE,
            unknown = unknown,
            drink = drink,
            micros = Micro.fromOpenFoodFacts(n),
            origin = "Open Food Facts",
            countries = Country.fromTags(p.optJSONArray("countries_tags")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()),
        )
        // Checked before the ml conversion below: the label's own numbers must add up.
        val item = raw.copy(quality = NutritionCheck.score(raw, (num("alcohol_100g") ?: 0.0).toFloat()) ?: NutritionCheck.REJECTED)
        // A drink is measured in ml, so its values are kept per 100 ml. A label that gives them per
        // 100 g (some milks and juices) is turned into per 100 ml with the drink's weight per ml.
        if (!drink || p.optString("nutrition_data_per") == "100ml") return item
        val d = Portions.density(item.copy(drink = false)).first
        return item.copy(
            kcal100 = item.kcal100 * d, protein100 = item.protein100 * d, carbs100 = item.carbs100 * d, fat100 = item.fat100 * d,
            micros = item.micros.mapValues { it.value * d },
        )
    }

    /**
     * The serving for a drink: a single can or bottle (up to 750 ml) is what people have, even when
     * its label gives nutrition "per 250 ml glass" (test run: a 355 ml can shown as a 250 ml glass).
     * Big bottles keep the label's serving. Foods keep theirs.
     */
    internal fun drinkServing(
        drink: Boolean, packMl: Double?, servingSize: String, quantity: String, cats: List<String>,
        serving: Double, hasServing: Boolean,
    ): Pair<String, Double> {
        if (!drink || packMl == null) return servingSize to serving
        if (packMl in 150.0..750.0) {
            val text = "$servingSize $quantity".lowercase()
            val container = when {
                Regex("\\b(can|cans|canette|lata|tin)\\b").containsMatchIn(text) -> "can"
                Regex("\\b(bottle|bouteille|btl)\\b").containsMatchIn(text) -> "bottle"
                Regex("\\b(carton|box|brick|pouch|tetra)\\b").containsMatchIn(text) -> "carton"
                packMl <= 375.0 && cats.any { it in CANNED } -> "can"
                else -> "bottle"
            }
            return "1 $container (${packMl.toInt()} ml)" to packMl
        }
        return if (hasServing && servingSize.isNotBlank()) servingSize to serving else "1 glass (250 ml)" to 250.0
    }

    private val CANDY = Portions.CANDY
    private val CANDY_CATEGORIES = setOf("en:candies", "en:confectioneries", "en:chewing-gum", "en:sugar-free-chewing-gum", "en:mints")

    private val CANNED = setOf("en:sodas", "en:beers", "en:energy-drinks", "en:carbonated-drinks", "en:colas")

    private val ML = Regex("""(\d+(?:[.,]\d+)?)\s*(ml|cl|dl|l|fl\.? ?oz)\b""")
    private val UNIT_ML = mapOf("ml" to 1.0, "cl" to 10.0, "dl" to 100.0, "l" to 1000.0, "fl oz" to 29.5735, "floz" to 29.5735, "fl.oz" to 29.5735, "fl. oz" to 29.5735)
    /** Open Food Facts categories that are drinks. */
    private val DRINK_CATEGORIES = setOf(
        "en:beverages", "en:alcoholic-beverages", "en:beers", "en:wines", "en:sodas", "en:juices", "en:fruit-juices",
        "en:waters", "en:milks", "en:plant-milks", "en:coffee-drinks", "en:tea-based-beverages", "en:energy-drinks", "en:spirits",
    )

    /** Some entries give a tag instead of a name ("yard-house"): show it as "Yard House". */
    internal fun brandName(raw: String): String {
        // The search service sometimes gives brand tags with a language prefix ("xx:coca-cola").
        val b = raw.replace(Regex("""^[a-z]{2}:"""), "").trim()
        return if (Regex("""^[a-z0-9]+(-[a-z0-9]+)*$""").matches(b)) b.split('-').joinToString(" ") { it.replaceFirstChar(Char::uppercase) } else b
    }

    /**
     * Some names repeat themselves or the brand: "Coca-Cola Zero - Coca Cola - Coca Cola - Coca Cola".
     * Keep each " - " part once, and drop parts that are only the brand (it shows on its own line).
     */
    internal fun cleanName(name: String, brand: String): String {
        val key = { s: String -> norm(s).replace(" ", "") }
        val seen = mutableSetOf<String>()
        // A hyphen with a space on either side splits parts ("Coca-Cola" stays whole). After the first,
        // parts that are only a size or a code are dropped: "Coca-Cola Cachere- 1.5L- Klp -22" (2.15.26 test).
        val parts = name.split(Regex("""\s+-\s*|\s*-\s+""")).map { it.trim() }
            .filterIndexed { i, p -> i == 0 || Regex("[A-Za-z]{4,}").containsMatchIn(p) }
            .filter { it.isNotEmpty() && seen.add(key(it)) }
        val kept = parts.filterIndexed { i, p -> i == 0 || key(p) != key(brand) }
        return kept.joinToString(" - ").ifBlank { name.trim() }
    }

    /**
     * The same product is often listed many times ("Coca Cola" ×7). Keep one row per name, brand and
     * calories (to 5 kcal per 100), the first one, which the service ranked highest.
     */
    internal fun dedupe(items: List<FoodItem>): List<FoodItem> = NutritionCheck.dedupe(items)

    class HttpException(val code: Int) : IOException("HTTP $code")

    /** GET with two retries on server errors and timeouts. */
    private suspend fun get(url: String): JSONObject {
        var last: IOException? = null
        repeat(3) { attempt ->
            try {
                return getOnce(url)
            } catch (e: HttpException) {
                if (e.code < 500 && e.code != 429) throw e
                last = e
            } catch (e: IOException) {
                last = e
            }
            delay(600L * (attempt + 1))
        }
        throw last ?: IOException("request failed")
    }

    private fun getOnce(url: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", "PlateAndroid/1.1")
        conn.setRequestProperty("Accept", "application/json")
        return try {
            if (conn.responseCode !in 200..299) throw HttpException(conn.responseCode)
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }
}
