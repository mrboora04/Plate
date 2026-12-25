package com.mrboora.plate.data

import com.mrboora.plate.ui.screens.clean
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * The numbers on a Nutrition Facts table, from the words a photo of it held (board LabelScan,
 * Boora's OK Dec 25). Canadian (English and French), US, Indian and European tables. A number it
 * can't find stays blank for the person to type; nothing is made up.
 */
object LabelText {
    /**
     * Per serving, as printed. [top] and [bottom]: where the table sits on the photo. [cup] and
     * [spoon]: grams in one cup or teaspoon, when the serving is given in them ("1/2 cup (55 g)").
     */
    data class Facts(val serving: Float?, val ml: Boolean, val kcal: Float?, val protein: Float?, val carbs: Float?, val fat: Float?, val sugars: Float? = null, val top: Int = 0, val bottom: Int = 0, val cup: Float? = null, val spoon: Float? = null) {
        /** Enough of the table was read to be worth checking; otherwise the photo is taken again. */
        val readable get() = kcal != null && listOfNotNull(protein, carbs, fat).size >= 2
    }

    /** One number that would make the table add up: "Does the photo say 4 g of fat?" */
    data class Fix(val field: Field, val value: Float)
    enum class Field(val word: String) { PROTEIN("protein"), CARBS("carbs"), FAT("fat") }

    private fun plain(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.US)

    private const val NUM = """(<\s*)?(\d{1,4}(?:[.,]\d{1,2})?)"""
    private val PER = Regex("""\b(?:per|par|pour|serving size|portion|serving)\b""")
    private val PER_100 = Regex("""(?:\b(?:per|par|pour)|/)\s*100\s*(g|gm|ml)\b""")
    private val SERVE = Regex("""\b(?:serv\w*|portion)\b""")
    private val WEIGHT = Regex("""(\d{1,4}(?:[.,]\d{1,2})?)\s*(g|gm|grams?|ml)\b""")
    private val HOUSEHOLD = Regex("""(?:(\d+)\s+)?(\d+)\s*/\s*(\d+)\s*(cups?|tasses?|tbsp|tablespoons?|tsp|teaspoons?)\b|(\d+(?:[.,]\d+)?)\s*([½¼¾⅓⅔])?\s*(cups?|tasses?|tbsp|tablespoons?|tsp|teaspoons?)\b|([½¼¾⅓⅔])\s*(cups?|tasses?|tbsp|tablespoons?|tsp|teaspoons?)\b""")
    private val PARTS = mapOf("½" to 0.5f, "¼" to 0.25f, "¾" to 0.75f, "⅓" to 1 / 3f, "⅔" to 2 / 3f)
    private val KCAL_UNIT = Regex("""$NUM\s*(?:kcal|cal\b)""")
    private val ENERGY = Regex("""\b(?:calories?|energy|energie|kcal)\b""")
    private val GRAMS = Regex("""$NUM\s*(mg|mcg|ug|%|g\b|gm\b)?""")

    private val FAT = Regex("""\b(?:total fat|fat|lipides|matieres grasses)\b""")
    private val NOT_FAT = Regex("""\b(?:saturated|satures|saturates|trans|unsaturated|poly|mono|from fat|free)\b""")
    private val CARBS = Regex("""\b(?:total carbohydrates?|carbohydrates?|carbs?|glucides|carbohydrate)\b""")
    private val SUGARS = Regex("""\b(?:sugars?|sucres)\b""")
    private val ADDED = Regex("""\b(?:added|includes?|ajoutes)\b""")
    private val PROTEIN = Regex("""\bproteins?\b|\bproteines?\b""")

    /** "O g" and "l5 g" are a zero and a 15; only next to a number or a unit, so words stay words. */
    private fun digits(s: String) = s.replace(Regex("""(?<![a-z])o(?=\s*(?:m?g|%)\b)"""), "0").replace(Regex("""(?<=\d)o(?=[\d\s.,]|m?g\b|$)"""), "0")
        .replace(Regex("""(?<![a-z])[li|](?=\d)"""), "1").replace(Regex("""(?<=\d)[l|](?=\s*g\b)"""), "1")

    fun read(lines: List<OrderShot.Line>): Facts {
        val rows = OrderShot.join(lines).map { digits(plain(it)) }
        var serving: Float? = null
        var ml = false
        var cup: Float? = null
        var spoon: Float? = null
        // India and Europe print per 100 g first, sometimes with a serving beside it: the first column is the one read.
        rows.firstNotNullOfOrNull { row -> PER_100.find(row)?.takeIf { !SERVE.containsMatchIn(row.substring(0, it.range.first)) } }?.let { serving = 100f; ml = it.groupValues[1] == "ml" }
        for (i in rows.indices) {
            if (serving != null) break
            if (!PER.containsMatchIn(rows[i]) || "container" in rows[i] && "size" !in rows[i]) continue
            // "Per 3/4 cup (175 g)"; the weight can be on the next line.
            val m = WEIGHT.find(rows[i]) ?: rows.getOrNull(i + 1)?.takeIf { n -> listOf(FAT, CARBS, PROTEIN).none { it.containsMatchIn(n) } }?.let { WEIGHT.find(it) } ?: continue
            serving = number(m.groupValues[1])?.takeIf { it > 0f }
            ml = m.groupValues[2] == "ml"
            if (!ml) serving?.let { g -> household(rows[i])?.let { (n, cups) -> if (cups) cup = g / n else spoon = g / n } }
        }
        val kcal = energy(rows)
        val fat = grams(rows, FAT, NOT_FAT)
        val carbs = grams(rows, CARBS, null)
        val protein = grams(rows, PROTEIN, null)
        val table = lines.filter { l -> plain(l.text).let { t -> listOf(PER, ENERGY, FAT, CARBS, PROTEIN).any { it.containsMatchIn(t) } || "nutrition" in t || "valeur" in t } }
        val (f, c, p) = settle(kcal, fat, carbs, protein)
        // Sugars only feed the nutrients; more sugar than carbs is a misread, so it is left out.
        val sugars = grams(rows, SUGARS, ADDED)?.value?.takeIf { c != null && it <= c }
        return Facts(serving, ml, kcal, p, c, f, sugars, table.minOfOrNull { it.top } ?: 0, table.maxOfOrNull { it.bottom } ?: 0, cup, spoon)
    }

    /** "per 1/2 cup (55 g)" is half a cup; "2 tbsp (30 g)" is six teaspoons. True when it's in cups. */
    private fun household(row: String): Pair<Float, Boolean>? {
        val v = HOUSEHOLD.find(row)?.groupValues ?: return null
        val (n, word) = when {
            v[4].isNotEmpty() -> ((v[1].toFloatOrNull() ?: 0f) + v[2].toFloat() / v[3].toFloat().coerceAtLeast(1f)) to v[4]
            v[7].isNotEmpty() -> ((number(v[5]) ?: 0f) + (PARTS[v[6]] ?: 0f)) to v[7]
            else -> (PARTS[v[8]] ?: 0f) to v[9]
        }
        if (n <= 0f) return null
        return if (word.startsWith("cup") || word.startsWith("tasse")) n to true else (if (word.startsWith("tb") || word.startsWith("tablesp")) n * 3f else n) to false
    }

    private fun number(s: String) = s.replace(',', '.').toFloatOrNull()

    private fun energy(rows: List<String>): Float? {
        for (i in rows.indices) {
            val r = rows[i]
            if (!ENERGY.containsMatchIn(r) || "from fat" in r || "a day" in r || "diet" in r) continue
            // "Energy 2240 kJ / 535 kcal": the kcal one. "Energy (kcal) 534" and "Calories 160": the number after it.
            KCAL_UNIT.find(r)?.let { m -> number(m.groupValues[2])?.let { return it } }
            val after = r.substring(ENERGY.findAll(r).last().range.last + 1)
            Regex(NUM).find(after)?.let { m -> if ("kj" !in after.drop(m.range.last + 1).take(4)) number(m.groupValues[2])?.let { return it } }
            // Its big number can land on a row of its own.
            for (near in listOf(i + 1, i - 1)) rows.getOrNull(near)?.trim()?.takeIf { Regex("""\d{1,4}""").matches(it) }?.let { return it.toFloat() }
        }
        return null
    }

    /** What a row says: its grams, and whether the "g" was really seen ("4 g" can read "49"). */
    private class Said(val value: Float, val sure: Boolean, val text: String)

    private fun grams(rows: List<String>, what: Regex, not: Regex?): Said? {
        for (r in rows) {
            val at = what.find(r) ?: continue
            if (not != null && not.containsMatchIn(r.substring(0, at.range.last + 1))) continue
            val after = r.substring(at.range.last + 1)
            // "Saturated 1 g" can share the row on small tables: only up to the next word like it.
            val own = not?.find(after)?.let { after.substring(0, it.range.first) } ?: after
            val m = GRAMS.findAll(own).firstOrNull { it.groupValues[3] !in setOf("%", "mg", "mcg", "ug") } ?: continue
            val v = number(m.groupValues[2]) ?: continue
            // "< 1 g": half of it, not a whole one.
            return Said(if (m.groupValues[1].isNotBlank()) v / 2 else v, m.groupValues[3].isNotEmpty(), m.groupValues[2])
        }
        return null
    }

    /** Where the unit wasn't seen and the number ends in 9, that 9 may be the "g": keep whichever adds up. */
    private fun settle(kcal: Float?, vararg said: Said?): List<Float?> {
        val options = said.map { s ->
            when {
                s == null -> listOf(null)
                s.sure || s.text.length < 2 || !s.text.endsWith("9") -> listOf(s.value)
                else -> listOf(s.value, number(s.text.dropLast(1).trimEnd('.', ',')) ?: s.value)
            }
        }
        if (kcal == null || options.any { it == listOf(null) }) return options.map { it.first() }
        return options[0].flatMap { f -> options[1].flatMap { c -> options[2].map { p -> listOf(f, c, p) } } }
            .minBy { (f, c, p) -> abs(sum(p!!, c!!, f!!) - kcal) }
    }

    private fun sum(p: Float, c: Float, f: Float) = NutritionCheck.atwaterKcal(p, c, f)

    /** The four numbers disagree by more than rounding and fibre explain. */
    fun off(kcal: Float, p: Float, c: Float, f: Float): Boolean = abs(sum(p, c, f) - kcal) > max(20f, kcal * 0.15f)

    /** Digits a camera mixes up. */
    private val ALIKE = mapOf('0' to "689", '1' to "47", '2' to "7", '3' to "589", '4' to "19", '5' to "368", '6' to "0589", '7' to "12", '8' to "03569", '9' to "03468")

    /** The one misread number that explains it, or null: then the person checks them all. */
    fun fix(kcal: Float, p: Float, c: Float, f: Float): Fix? {
        if (!off(kcal, p, c, f)) return null
        val now = mapOf(Field.PROTEIN to p, Field.CARBS to c, Field.FAT to f)
        return now.flatMap { (field, v) -> misread(v).map { Fix(field, it) } }.map { x ->
            fun of(k: Field) = if (x.field == k) x.value else now.getValue(k)
            x to abs(sum(of(Field.PROTEIN), of(Field.CARBS), of(Field.FAT)) - kcal)
        }.filter { it.second <= max(8f, kcal * 0.05f) }.minByOrNull { it.second }?.first
    }

    private fun misread(v: Float): List<Float> {
        val s = v.clean()
        val out = LinkedHashSet<String>()
        s.forEachIndexed { i, d -> ALIKE[d]?.forEach { out += s.replaceRange(i, i + 1, it.toString()) } }
        if ('.' in s) out += s.replace(".", "") else if (s.length > 1) { out += s.dropLast(1) + "." + s.last(); if (s.last() == '9') out += s.dropLast(1) }
        return out.mapNotNull { it.toFloatOrNull() }.filter { it != v && it in 0f..200f }
    }
}
