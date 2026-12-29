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
     * As printed, for [serving] g or ml of it: 100 on a per-100 table, else the label's own serving. [own]: the
     * weight of one serving when the label gives it, also beside a per-100 table. [top] and [bottom]: where the
     * table sits on the photo. [cup] and [spoon]: grams in one cup or teaspoon, when the serving is given in
     * them ("1/2 cup (55 g)"); [piece] and [pieces]: "3 cookies (30 g)" is 10 g each. [pack]: the size of one
     * pack when the photo has it; [packs]: servings in it, which only suggests that size. [also]: other nutrients
     * by [Micro.key], for the same amount as the rest. [prepared]: the numbers are for it made up.
     */
    data class Facts(
        val serving: Float?, val ml: Boolean, val kcal: Float?, val protein: Float?, val carbs: Float?, val fat: Float?, val also: Map<String, Float> = emptyMap(),
        val top: Int = 0, val bottom: Int = 0, val cup: Float? = null, val spoon: Float? = null,
        val own: Float? = null, val piece: Float? = null, val pieces: String? = null, val pack: Float? = null, val packs: Float? = null, val prepared: Boolean = false,
    ) {
        val sugars get() = also[Micro.SUGARS.key]
        /** Enough of the table was read to be worth checking; otherwise the photo is taken again. */
        val readable get() = kcal != null && listOfNotNull(protein, carbs, fat).size >= 2
    }

    /** One number that would make the table add up: "Does the photo say 4 g of fat?" */
    data class Fix(val field: Field, val value: Float)
    enum class Field(val word: String) { PROTEIN("protein"), CARBS("carbs"), FAT("fat") }

    private fun plain(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.US).replace('\u00b5', 'u').replace('\u03bc', 'u')

    private const val NUM = """(<\s*)?(\d{1,4}(?:[.,]\d{1,2})?)"""
    private val PER = Regex("""\b(?:per|par|pour|serving size|portion|serving)\b""")
    private val COUNT_FIRST = Regex("""(\d{1,3}(?:[.,]\d)?)\s*(?:\(?approx\.?\)?\s*)?serv\w*\s*(?:per|/)\s*(?:container|pack|pouch|box|bag|bottle|can)""")
    private val COUNT_LAST = Regex("""serv\w*\s*(?:per|/)\s*(?:container|pack|pouch|box|bag|bottle|can)[a-z]*[^\d]{0,14}(\d{1,3}(?:[.,]\d)?)(?!\s*(?:g|gm|ml)\b)""")
    private val COUNT = Regex("""serv\w*\s*(?:per|/)\s*(?:container|pack|pouch|box|bag|bottle|can)""")
    /** "1 pouch (40 g)": one serving is the whole pack. */
    private val WHOLE = Regex("""(?<![\d/.,])1\s+(?:pouch|packet|pack|package|container|contenant|sachet|bottle|bouteille|can|canette|bag|carton|tub|cup container)\b""")
    private val PIECES = Regex("""(?<![\d/.,])(\d{1,2})\s+([a-z][a-z -]{1,22}?)\s*\(\s*(?:about\s*|approx\.?\s*|env\.?\s*)?(\d{1,4}(?:[.,]\d{1,2})?)\s*(?:g|gm|grams?)\b""")
    private val NOT_PIECES = Regex("""\b(?:cups?|tasses?|tbsp|tablespoons?|tsp|teaspoons?|oz|ml|g|serv\w*|portions?|pouch|packets?|packs?|packages?|containers?|contenants?|sachets?|bags?|tubs?)\b""")
    private val NET = Regex("""\bnet\s*(?:qty|quantity|wt|weight|contents?|poids)?\b|\bpoids net\b""")
    private val DRAINED = Regex("""\bdrained\b|\begoutte\b""")
    private val SIZE = Regex("""(?:\d{1,3}\s*[x\u00d7*]\s*)?(\d{1,4}(?:[.,]\d{1,3})?)\s*(kg|gms?|grams?|g|ml|cl|litres?|liters?|ltr|l)\b""")
    private val PER_100 = Regex("""(?:\b(?:per|par|pour)|/)\s*100\s*(g|gm|ml)\b""")
    private val SERVE = Regex("""\b(?:serv\w*|portion)\b""")
    private val WEIGHT = Regex("""(\d{1,4}(?:[.,]\d{1,2})?)\s*(g|gm|grams?|ml)\b""")
    private val HOUSEHOLD = Regex("""(?:(\d+)\s+)?(\d+)\s*/\s*(\d+)\s*(cups?|tasses?|tbsp|tablespoons?|tsp|teaspoons?)\b|(\d+(?:[.,]\d+)?)\s*([½¼¾⅓⅔])?\s*(cups?|tasses?|tbsp|tablespoons?|tsp|teaspoons?)\b|([½¼¾⅓⅔])\s*(cups?|tasses?|tbsp|tablespoons?|tsp|teaspoons?)\b""")
    private val PARTS = mapOf("½" to 0.5f, "¼" to 0.25f, "¾" to 0.75f, "⅓" to 1 / 3f, "⅔" to 2 / 3f)
    private val KCAL_UNIT = Regex("""$NUM\s*(?:kcal|cal\b)""")
    private val ENERGY = Regex("""\b(?:calories?|energy|energie|kcal)\b""")
    private val KJ = Regex("""kj\b""")
    private val KJ_UNIT = Regex("""$NUM\s*kj\b""")
    private val GRAMS = Regex("""$NUM\s*(mg|mcg|ug|%|g\b|gm\b)?""")

    private val FAT = Regex("""\b(?:total fat|fat|lipides|matieres grasses)\b""")
    private val NOT_FAT = Regex("""\b(?:saturated|satures|saturates|trans|unsaturated|poly|mono|from fat|free)\b""")
    private val CARBS = Regex("""\b(?:total carbohydrates?|carbohydrates?|carbs?|glucides|carbohydrate)\b""")
    private val SUGARS = Regex("""\b(?:sugars?|sucres)\b""")
    private val ADDED = Regex("""\b(?:added|includes?|ajoutes)\b""")
    private val PROTEIN = Regex("""\bproteins?\b|\bproteines?\b""")

    /** The other lines worth keeping, by the words labels use for them. */
    private val ALSO = listOf(
        Micro.FIBRE to Regex("""\b(?:fibres?|fibers?)\b"""),
        Micro.SUGARS to SUGARS,
        Micro.SAT_FAT to Regex("""\b(?:saturated|satures|saturates)\b"""),
        Micro.SODIUM to Regex("""\bsodium\b"""),
        Micro.POTASSIUM to Regex("""\bpotassium\b"""),
        Micro.CALCIUM to Regex("""\bcalcium\b"""),
        Micro.IRON to Regex("""\b(?:iron|fer)\b"""),
        Micro.VIT_D to Regex("""\b(?:vitamine?|vit\.?)\s*d3?\b"""),
    )
    private val SALT = Regex("""\b(?:salt|sel)\b""")
    /** Any nutrient's name: a value belongs to the last one before it. */
    private val NAMES = Regex("""\b(?:total fat|fat|lipides|saturated|satures|saturates|trans|monounsaturated|polyunsaturated|cholesterol|carbohydrates?|glucides|fibres?|fibers?|sugars?|sucres|proteins?|proteines?|sodium|salt|sel|potassium|calcium|iron|fer|vitamine?|energy|energie|calories)\b""")
    private val VALUE = Regex("""(<\s*)?(\d{1,5}(?:[.,]\d{1,3})?)\s*(mg|mcg|ug|gm|g|%|iu|kj|kcal)?(?![a-z\d])""")
    private val IN_LABEL = Regex("""^[^\d]{0,14}?[(\[]\s*(mg|mcg|ug|gm|g)\s*[)\]]""")

    /** "O g" and "l5 g" are a zero and a 15; only next to a number or a unit, so words stay words. */
    private fun digits(s: String) = s.replace(Regex("""(?<![a-z])o(?=\s*(?:m?g|%)\b)"""), "0").replace(Regex("""(?<=\d)o(?=[\d\s.,]|m?g\b|$)"""), "0")
        .replace(Regex("""(?<![a-z])[li|](?=\d)"""), "1").replace(Regex("""(?<=\d)[l|](?=\s*g\b)"""), "1")

    fun read(lines: List<OrderShot.Line>): Facts {
        val rows = OrderShot.join(lines).map { digits(plain(it)) }
        var own: Float? = null
        var ml = false
        var cup: Float? = null
        var spoon: Float? = null
        var piece: Float? = null
        var pieces: String? = null
        var whole = false
        val per100 = rows.firstNotNullOfOrNull { PER_100.find(it) }
        // One serving: "Per 3/4 cup (175 g)", also beside a per-100 column; the weight can be on the next line.
        val bare = rows.map { it.replace(PER_100, " ") }
        for (i in rows.indices) {
            if (own != null) break
            if (!PER.containsMatchIn(bare[i]) && !SERVE.containsMatchIn(bare[i]) || COUNT.containsMatchIn(bare[i]) && "size" !in bare[i]) continue
            val m = WEIGHT.find(bare[i]) ?: bare.getOrNull(i + 1)?.takeIf { n -> listOf(FAT, CARBS, PROTEIN, ENERGY).none { it.containsMatchIn(n) } }?.let { WEIGHT.find(it) } ?: continue
            own = number(m.groupValues[1])?.takeIf { it > 0f }
            ml = m.groupValues[2] == "ml"
            whole = WHOLE.containsMatchIn(bare[i])
            if (!ml) own?.let { g ->
                household(bare[i])?.let { (n, cups) -> if (cups) cup = g / n else spoon = g / n }
                PIECES.find(bare[i])?.takeIf { !NOT_PIECES.containsMatchIn(it.groupValues[2]) }?.let { p ->
                    val n = p.groupValues[1].toInt()
                    if (n > 0) { piece = g / n; pieces = "$n ${p.groupValues[2].trim()}" }
                }
            }
        }
        val serving = if (per100 != null) 100f else own
        if (per100 != null) ml = per100.groupValues[1] == "ml"
        // Per 100 is the column read, also when the serving's is printed before it.
        val second = rows.any { r -> PER_100.find(r)?.let { SERVE.containsMatchIn(r.substring(0, it.range.first)) } == true } &&
            listOf(FAT, CARBS, PROTEIN).count { what -> rows.any { r -> what.find(r)?.let { at -> GRAMS.findAll(r.substring(at.range.last + 1)).count { it.groupValues[3] != "%" } >= 2 } == true } } >= 2
        val col = if (second) 1 else 0
        val kcal = energy(rows, col)
        val fat = grams(rows, FAT, NOT_FAT, col)
        val carbs = grams(rows, CARBS, null, col)
        val protein = grams(rows, PROTEIN, null, col)
        val table = lines.filter { l -> plain(l.text).let { t -> listOf(PER, ENERGY, FAT, CARBS, PROTEIN, NAMES).any { it.containsMatchIn(t) } || "nutrition" in t || "valeur" in t } }
        val (f, c, p) = settle(kcal, fat, carbs, protein)
        val packs = rows.firstNotNullOfOrNull { r -> (COUNT_FIRST.find(r) ?: COUNT_LAST.find(r))?.let { number(it.groupValues[1]) } }?.takeIf { it > 0f }
        val pack = (rows.firstOrNull { DRAINED.containsMatchIn(it) && SIZE.containsMatchIn(it) } ?: rows.firstOrNull { NET.containsMatchIn(it) && SIZE.containsMatchIn(it) })
            ?.let { r -> size(r.substring((DRAINED.find(r) ?: NET.find(r))!!.range.first)) }?.takeIf { it.ml == ml }?.amount ?: own.takeIf { whole }
        val prepared = rows.any { Regex("""\b(?:as prepared|prepared|prepare)\b""").containsMatchIn(it) } && rows.none { Regex("""\b(?:as sold|unprepared|dry|sec)\b""").containsMatchIn(it) }
        return Facts(
            serving, ml, kcal, p, c, f, keep(also(rows, col), c, f), table.minOfOrNull { it.top } ?: 0, table.maxOfOrNull { it.bottom } ?: 0, cup, spoon,
            own, piece, pieces, pack, packs, prepared,
        )
    }

    /** One pack's size, in g or ml. */
    data class Pack(val amount: Float, val ml: Boolean)

    /** "150 g", "0.5 kg", "1,5 L"; "6 x 25 g" is 25, the size of the one eaten. */
    fun size(text: String): Pack? {
        val m = SIZE.find(text.lowercase(Locale.US)) ?: return null
        val n = number(m.groupValues[1])?.takeIf { it > 0f } ?: return null
        return when (val u = m.groupValues[2]) {
            "kg" -> Pack(n * 1000f, false)
            "ml" -> Pack(n, true)
            "cl" -> Pack(n * 10f, true)
            else -> if (u.startsWith("l")) Pack(n * 1000f, true) else Pack(n, false)
        }
    }

    /** A part can't be more than its whole: more sugar than carbs is a misread, so it is left out. */
    fun keep(also: Map<String, Float>, carbs: Float?, fat: Float?): Map<String, Float> = also.filter { (k, v) ->
        when (k) {
            Micro.SUGARS.key, Micro.FIBRE.key -> carbs == null || v <= carbs
            Micro.SAT_FAT.key -> fat == null || v <= fat
            else -> true
        }
    }

    /** Nutrients beyond the four, only where the unit was read too; a bare % stays out. */
    private fun also(rows: List<String>, col: Int): Map<String, Float> = buildMap {
        for ((m, name) in ALSO) inGrams(rows, name, if (m == Micro.SUGARS) ADDED else null, col)?.let { put(m.key, m.fromGrams(it)) }
        if (Micro.SODIUM.key !in this) inGrams(rows, SALT, null, col)?.let { put(Micro.SODIUM.key, Micro.SODIUM.fromGrams(it / 2.5)) }
    }

    private fun inGrams(rows: List<String>, name: Regex, not: Regex?, col: Int): Double? {
        for (r in rows) {
            // "Fibre / Fibres 4 g": the value follows the last of its names.
            val at = name.findAll(r).toList().let { all -> all.lastOrNull { x -> r.substring(all[0].range.first, x.range.first).none(Char::isDigit) } } ?: continue
            if (not != null && not.containsMatchIn(r.substring(0, at.range.last + 1))) continue
            val after = r.substring(at.range.last + 1).let { a ->
                // "Saturated Fat 1 g" is one name; any other name after it starts another value.
                NAMES.findAll(a).firstOrNull { it.value != "fat" || a.substring(0, it.range.first).any(Char::isDigit) }?.let { a.substring(0, it.range.first) } ?: a
            }
            val unit = IN_LABEL.find(after)?.groupValues?.get(1)
            val said = VALUE.findAll(after).filter { v -> v.groupValues[3].let { if (unit != null) it.isEmpty() || it == unit else it in setOf("mg", "mcg", "ug", "gm", "g") } }.toList()
            val v = said.getOrNull(col) ?: continue
            val u = v.groupValues[3].ifEmpty { unit!! }
            // "1,200 mg" is over a thousand; "4,7 g" is not.
            val n = (if (u == "mg" && Regex("""\d{1,2},\d{3}""").matches(v.groupValues[2])) v.groupValues[2].replace(",", "") else v.groupValues[2]).replace(',', '.').toDoubleOrNull() ?: continue
            val half = if (v.groupValues[1].isNotBlank()) n / 2 else n
            return when (u) { "mg" -> half / 1_000; "mcg", "ug" -> half / 1_000_000; else -> half }
        }
        return null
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

    /** Calories; a label that gives only kilojoules is worked out from those. */
    private fun energy(rows: List<String>, col: Int): Float? {
        val said = rows.map { it.replace(Regex("""(?<=\d),(?=\d{3}\b)"""), "") }
        fun mine(r: String) = ENERGY.containsMatchIn(r) && "from fat" !in r && "a day" !in r && "diet" !in r
        fun after(r: String) = Regex(NUM).findAll(r.substring(ENERGY.findAll(r).last().range.last + 1)).mapNotNull { number(it.groupValues[2]) }.toList()
        for (i in said.indices) {
            val r = said[i]
            if (!mine(r)) continue
            // "Energy 2240 kJ / 535 kcal": the kcal one. "Energy (kcal) 534" and "Calories 160": the number after it.
            KCAL_UNIT.findAll(r).mapNotNull { number(it.groupValues[2]) }.toList().getOrNull(col)?.let { return it }
            if (KJ.containsMatchIn(r)) {
                // "Energy (kJ/kcal) 2240/535": two numbers of which one is the other in kcal.
                val n = after(r)
                if ("cal" in r) n.zipWithNext().filter { (a, b) -> max(a, b) / minOf(a, b).coerceAtLeast(1f) in 4f..4.4f }.map { (a, b) -> minOf(a, b) }.getOrNull(col)?.let { return it }
                // "Energy (kJ) 2240 (kcal) 535".
                if (Regex("""kj\D*\d[\d.\s]*\W*kcal\D*\d""").containsMatchIn(r)) n.firstOrNull()?.let { return it }
                continue
            }
            after(r).getOrNull(col)?.let { return it }
            // Its big number can land on a row of its own.
            for (near in listOf(i + 1, i - 1)) said.getOrNull(near)?.trim()?.takeIf { Regex("""\d{1,4}""").matches(it) }?.let { return it.toFloat() }
        }
        for (r in said) {
            if (!mine(r) || !KJ.containsMatchIn(r)) continue
            val kj = KJ_UNIT.findAll(r).mapNotNull { number(it.groupValues[2]) }.toList().ifEmpty { after(r) }.getOrNull(col) ?: continue
            return kotlin.math.round(kj / 4.184f)
        }
        return null
    }

    /** What a row says: its grams, and whether the "g" was really seen ("4 g" can read "49"). */
    private class Said(val value: Float, val sure: Boolean, val text: String)

    private fun grams(rows: List<String>, what: Regex, not: Regex?, col: Int): Said? {
        for (r in rows) {
            val at = what.find(r) ?: continue
            if (not != null && not.containsMatchIn(r.substring(0, at.range.last + 1))) continue
            val after = r.substring(at.range.last + 1)
            // "Saturated 1 g" can share the row on small tables: only up to the next word like it.
            val own = not?.find(after)?.let { after.substring(0, it.range.first) } ?: after
            val m = GRAMS.findAll(own).filter { it.groupValues[3] !in setOf("%", "mg", "mcg", "ug") }.toList().getOrNull(col) ?: continue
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
