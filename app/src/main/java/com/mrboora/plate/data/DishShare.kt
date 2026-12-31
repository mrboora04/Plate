package com.mrboora.plate.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

/** What a homemade dish was made of: the whole batch, and how many it makes. */
data class Recipe(val parts: List<Ingredient>, val makes: Int) {
    /** [unit] is "g", or blank for something counted. */
    data class Ingredient(val name: String, val amount: Float, val unit: String = "g")

    fun encode(): String = JSONObject().put("n", makes).put("in", JSONArray(parts.map { JSONArray(listOf(it.name, short(it.amount), it.unit)) })).toString()

    companion object {
        /** Blank or damaged reads as no recipe. */
        fun decode(s: String): Recipe? = if (s.isBlank()) null else runCatching { DishShare.recipe(JSONObject(s)) }.getOrNull()

        /** 41.67, never 41.66999816894531. */
        internal fun short(v: Float): Double = java.math.BigDecimal(v.toDouble()).round(java.math.MathContext(4)).toDouble()
    }
}

/**
 * A dish sent to someone (board ShareDish): its recipe and numbers as a small file, or as a code
 * another phone scans with no internet. Nothing about the person is in it. What comes in is
 * somebody else's file, so every value is checked, and nothing is kept until "Save to my foods".
 */
object DishShare {
    const val MIME = "application/json"
    private const val PREFIX = "PLATE1:"
    private const val MAX_BYTES = 64 * 1024
    /** Longer than this is a code too dense to scan from a screen. */
    private const val MAX_CODE = 1200
    private const val MAX_PARTS = 40

    fun isCode(text: String) = text.startsWith(PREFIX)

    fun write(food: FoodItem): String = json(food, micros = true).toString()

    private fun json(food: FoodItem, micros: Boolean): JSONObject = JSONObject()
        .put("plate", 1).put("name", food.name).put("one", food.servingLabel).put("g", Recipe.short(food.servingG))
        .put("kcal", Recipe.short(food.kcal100)).put("p", Recipe.short(food.protein100)).put("c", Recipe.short(food.carbs100)).put("f", Recipe.short(food.fat100))
        .apply {
            // "–" stays "–" on their phone. Older Plates don't read it.
            if (food.unknown.isNotEmpty()) put("unknown", food.unknown)
            if (micros && food.micros.isNotEmpty()) put("more", Micro.encode(food.micros))
            food.recipe?.let { put("recipe", JSONObject(it.encode())) }
        }

    /** The text of the code, or null when the dish is too long for one. */
    fun code(food: FoodItem): String? = listOf(true, false).firstNotNullOfOrNull { m -> (PREFIX + pack(json(food, m).toString())).takeIf { it.length <= MAX_CODE } }

    private fun pack(s: String): String {
        val d = Deflater(9, true).apply { setInput(s.toByteArray()); finish() }
        val out = ByteArrayOutputStream(); val buf = ByteArray(1024)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    private fun unpack(s: String): String {
        val inf = Inflater(true).apply { setInput(Base64.getUrlDecoder().decode(s)) }
        try {
            val out = ByteArrayOutputStream(); val buf = ByteArray(1024)
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                require(n > 0 || inf.finished()) { "cut short" }
                out.write(buf, 0, n)
                // A tiny code can unpack into a huge text.
                require(out.size() <= MAX_BYTES) { "too big" }
            }
            return out.toString("UTF-8")
        } finally { inf.end() }
    }

    fun fromCode(code: String): FoodItem? = guarded { if (!isCode(code) || code.length > MAX_CODE) null else parse(unpack(code.removePrefix(PREFIX))) }

    /** The dish in a file, or null when it isn't one of Plate's or anything in it is out of place. */
    fun fromFile(context: Context, uri: Uri): FoodItem? = guarded {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream(); val buf = ByteArray(4096)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_BYTES) return@use null
            }
            parse(out.toString("UTF-8"))
        }
    }

    fun read(text: String): FoodItem? = guarded { if (text.length > MAX_BYTES) null else parse(text) }

    // Brackets inside brackets thousands deep run the JSON reader out of stack.
    private fun guarded(read: () -> FoodItem?): FoodItem? = try { read() } catch (e: Exception) { null } catch (e: StackOverflowError) { null }

    private fun parse(text: String): FoodItem? {
        val o = JSONObject(text)
        if (o.optInt("plate") != 1) return null
        return FoodItem(
            name = words(o.getString("name"), 60), brand = "Homemade",
            kcal100 = number(o, "kcal", 0.0, 10_000.0), protein100 = number(o, "p", 0.0, 1_000.0), carbs100 = number(o, "c", 0.0, 1_000.0), fat100 = number(o, "f", 0.0, 1_000.0),
            servingG = number(o, "g", 1.0, 5_000.0), servingLabel = words(o.getString("one"), 24),
            source = FoodItem.Source.CUSTOM, perItem = true, estimated = "k",
            micros = Micro.decode(o.optString("more").take(2_000)).filter { (k, v) -> v <= Micro.byKey(k)!!.dv * 100f },
            recipe = o.optJSONObject("recipe")?.let(::recipe),
            unknown = "pcf".filter { it in o.optString("unknown") },
        ).takeIf(::possible)
    }

    /**
     * Refuses only what no dish can be (Dec 29 audit: 50 kcal with 200 g of protein was taken): more protein,
     * carbs and fat than it weighs, more calories than pure fat, or less than half of what its own numbers
     * add up to. Alcohol, fibre, rounding and numbers that were never known make honest dishes differ.
     */
    private fun possible(f: FoodItem): Boolean {
        if (f.protein100 + f.carbs100 + f.fat100 > f.servingG * 1.05f + 2f) return false
        if (f.kcal100 > f.servingG * 9.5f + 20f) return false
        val carbs = (f.carbs100 - (f.micros["fibre"] ?: 0f)).coerceAtLeast(0f)
        val adds = 4f * f.protein100 + 4f * carbs + 9f * f.fat100
        return adds - f.kcal100 < 40f || adds < 2f * f.kcal100
    }

    internal fun recipe(o: JSONObject): Recipe {
        val list = o.getJSONArray("in")
        require(list.length() in 1..MAX_PARTS)
        return Recipe(
            (0 until list.length()).map { i ->
                val row = list.getJSONArray(i)
                val much = row.getDouble(1)
                require(much > 0 && much <= 50_000)
                Recipe.Ingredient(words(row.getString(0), 90), much.toFloat(), if (row.optString(2) == "g") "g" else "")
            },
            o.getInt("n").also { require(it in 1..200) },
        )
    }

    private fun number(o: JSONObject, key: String, from: Double, to: Double): Float = o.getDouble(key).also { require(it in from..to) }.toFloat()

    /** One plain line: no line breaks, hidden characters or marks that flip the text's direction. */
    private fun words(s: String, max: Int): String =
        s.replace(Regex("\\s+"), " ").filter { Character.getType(it).let { t -> t != Character.CONTROL.toInt() && t != Character.FORMAT.toInt() && t != Character.LINE_SEPARATOR.toInt() && t != Character.PARAGRAPH_SEPARATOR.toInt() } }
            .replace(Regex("\\s+"), " ").trim().take(max).also { require(it.isNotEmpty()) }

    /** A free name: "Alsi ki pinni" is theirs already, so this one is "Alsi ki pinni 2". */
    fun freeName(food: FoodItem, taken: Set<String>): FoodItem =
        if (food.key !in taken) food else (2..99).asSequence().map { food.copy(name = "${food.name} $it") }.firstOrNull { it.key !in taken } ?: food.copy(name = "${food.name} ${System.currentTimeMillis()}")
}
