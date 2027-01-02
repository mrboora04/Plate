package com.mrboora.plate.data

import kotlin.math.abs
import kotlin.math.min

/** Offline "Did you mean…?" for food and restaurant searches. */
object Spelling {
    /**
     * Health Canada files almond, soy, rice and cashew milk as "almond beverage". A search for the milk alone
     * looks there first: the milk chocolate with almonds and the Indian badam milk aren't it (phone test of 2.16.19).
     */
    fun plantMilk(query: String): String? = PLANT_MILK.matchEntire(query.trim().lowercase())
        ?.let { m -> m.groupValues[1] + (if (m.groupValues[2] == "soya") "soy" else m.groupValues[2]) + " beverage" }
    private val PLANT_MILK = Regex("(unsweetened |vanilla |chocolate )?(almond|soya?|rice|cashew) milk")

    /**
     * Words spelled more than one way (assets/spelling_twins.txt): "daal" also searches "dal".
     * Each variant of [query], the query itself first, at most [max].
     */
    fun twins(query: String, groups: List<List<String>>, max: Int = 4): List<String> {
        val q = query.lowercase().trim()
        val out = linkedSetOf(q)
        for (g in groups) {
            val hit = g.firstOrNull { Regex("""(?<![a-z])${Regex.escape(it)}(?![a-z])""").containsMatchIn(q) } ?: continue
            for (other in g) if (other != hit) out += q.replace(Regex("""(?<![a-z])${Regex.escape(hit)}(?![a-z])"""), other)
        }
        return out.take(max)
    }

    /**
     * Foods that have the words as typed, or as a spelling twin ("daal" → dal, dhal), before foods
     * found only by a one-letter-off guess (2.16.5 test: "daal" put "Apple Turnovers Deal" above every dal).
     * Keeps the order otherwise.
     */
    fun exactFirst(foods: List<FoodItem>, variants: List<String>): List<FoodItem> {
        val termSets = variants.map { v -> v.lowercase().replace("'", "").split(' ', ',').filter { it.length > 1 } }.filter { it.isNotEmpty() }
        if (termSets.isEmpty()) return foods
        return foods.sortedBy { f ->
            val hay = "${f.brand} ${f.name}".lowercase().replace("'", "")
            if (termSets.any { ts -> ts.all { containsTerm(hay, it) } }) 0 else 1
        }
    }

    fun parseTwins(lines: List<String>): List<List<String>> =
        lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { l -> l.split('|').map { it.trim().lowercase() }.filter { it.isNotEmpty() } }.filter { it.size > 1 }

    private val split = Regex("[^a-z0-9]+")

    /** Lowercase words of 3+ letters, apostrophes dropped ("Osmow's" -> "osmows"). */
    fun words(text: String): List<String> =
        text.lowercase().replace("'", "").replace("’", "").split(split).filter { it.length >= 3 }

    /**
     * The same word, typed a little wrong: a start of it ("gaj" for "gajar"), the same letters in
     * another order ("garaj"), or one letter off ("gajer").
     */
    fun close(typed: String, word: String): Boolean {
        if (word.startsWith(typed)) return true
        if (typed.length >= 4 && typed.length == word.length && typed.toList().sorted() == word.toList().sorted()) return true
        return typed.length >= 4 && distance(typed, word) <= 1
    }

    /**
     * A search word inside a food's name. Words match anywhere ("capp" in "cappuccino"); a number
     * matches only as a whole number: "6%" is in "beer 6%" but not in "9.6%", and "2" isn't in "12".
     */
    fun containsTerm(hay: String, term: String): Boolean =
        if (term.first().isDigit()) Regex("""(?<![\d.])${Regex.escape(term)}(?![\d])""").containsMatchIn(hay) else hay.contains(term)

    /** [term] starts a word of [hay]: "rum" is in "Alcohol, rum", never in "Crumpets". */
    fun startsWord(hay: String, term: String): Boolean =
        // A short one must be the whole word: "rum" isn't in "rump" either.
        Regex("""(?<![\p{L}\p{N}])${Regex.escape(term)}""" + if (term.length <= 4) """(?:e?s)?(?![\p{L}\p{N}])""" else "").containsMatchIn(hay)

    /** What a food is listed as, when nobody calls it that. */
    fun listedAs(query: String): String? = plantMilk(query) ?: LISTED[SERVED.replace(query.lowercase(), " ").trim()]
        ?: query.lowercase().takeIf { q -> DOUBLES.containsMatchIn(q) && "coffee" !in q }?.let { DOUBLES.replace(it, "$0 coffee") }
    private val DOUBLES = Regex("""\b(?:double double|triple triple)\b""")
    /** "red wine glass", "shot of vodka": how it came isn't its name. */
    private val SERVED = Regex("""\b(?:glass|shots?|pegs?)(?: of)?\b""")
    private val LISTED = mapOf(
        "rum" to "alcohol rum", "whisky" to "alcohol whisky", "whiskey" to "alcohol whisky", "vodka" to "alcohol vodka", "gin" to "alcohol gin",
        "red wine" to "table wine red", "white wine" to "table wine white", "wine" to "table wine",
        "coke" to "carbonated drinks cola", "cola" to "carbonated drinks cola", "pepsi" to "carbonated drinks cola",
        "diet coke" to "carbonated drinks cola aspartame", "coke zero" to "carbonated drinks cola aspartame", "zero coke" to "carbonated drinks cola aspartame",
    )

    /**
     * How many of the search words a food's name has: found inside it ("capp" in "cappuccino"),
     * or a word of it typed a little wrong ("crueller" for "cruller").
     */
    fun matched(hay: String, terms: List<String>): Int {
        val words = words(hay)
        return terms.count { t -> containsTerm(hay, t) || (t.length >= 4 && !t.first().isDigit() && words.any { close(t, it) }) }
    }

    /**
     * Whether a food shows up for a search: every word, or for 3 words or more, all but one, so an
     * extra word ("chocolate **honey** cruller") still finds "Chocolate Cruller Donut".
     */
    fun enough(score: Int, terms: Int): Boolean = score == terms || (terms >= 3 && score >= terms - 1)

    /**
     * A word as it sounds, so one dish's many spellings meet: v, w and b alike, "ee" as "i", "oo" as
     * "u", "sh" as "s", "dh" as "d", and double letters once ("paneer"/"panir", "vada"/"wada").
     */
    fun sound(word: String): String = word.replace("ee", "i").replace("oo", "u").replace("sh", "s").replace("dh", "d")
        .replace('v', 'b').replace('w', 'b').replace(Regex("""([a-z])\1+"""), "$1")

    /**
     * Whether [name] is what [query] says by sound, with words joined or split either way:
     * "gulabjamun" finds "Gulab Jamun". No model, nothing leaves the phone.
     */
    fun sounds(name: String, query: String): Boolean {
        val asked = query.lowercase().replace("'", "").replace("’", "").split(split).filter { it.isNotEmpty() }.map(::sound)
        val joined = asked.joinToString("")
        if (joined.length < 4) return false
        val has = soundCache.getOrPut(name) { name.lowercase().replace("'", "").replace("’", "").split(split).filter { it.isNotEmpty() }.map(::sound) }
        // One letter out after that is still the same word, when both are long ("paaner", "paneer").
        if (asked.all { q -> q.length >= 2 && has.any { it.startsWith(q) || (q.length >= 5 && it.length >= 5 && it[0] == q[0] && distance(q, it) <= 1) } }) return true
        return has.indices.any { i -> has.subList(i, has.size).joinToString("").startsWith(joined) }
    }

    private val soundCache = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    /** Whether [query] names the chain [brand]. "burger" alone is the food, not Burger King. */
    fun namesChain(query: List<String>, brand: String): Boolean = words(brand).any { it != "burger" && it in query }

    /** Whether one of [names] has every word of [query], as typed or a little wrong (then no "Did you mean"). */
    fun foundAll(query: String, names: List<String>): Boolean {
        val terms = words(query)
        if (terms.isEmpty()) return false
        return names.any { matched(it.lowercase().replace("'", ""), terms) == terms.size }
    }

    /**
     * A whole name typed out ("shake and bake") keeps only foods with those words, not the near
     * misses it also found (hake, sake, a shaken espresso, a baked potato).
     */
    fun fullNameOnly(foods: List<FoodItem>, query: String): List<FoodItem> {
        val terms = words(query)
        val phrase = query.trim().lowercase()
        if (terms.size < 3 || foods.none { phrase in it.name.lowercase() }) return foods
        return foods.filter { f -> val hay = "${f.brand} ${f.name}".lowercase(); terms.all { it in hay } }
    }

    /** Numbers in a request or a name, as whole tokens: "6% beer" → ["6"], "9.6%" → ["9.6"]. */
    fun numbers(text: String): List<String> = Regex("""\d+(?:\.\d+)?""").findAll(text).map { it.value }.toList()

    /** Optimal string alignment distance: insertions, deletions, substitutions and swaps. */
    fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = min(min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = min(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    /**
     * Replaces each unknown word with the closest known one, if it's close enough
     * (1 edit for short words, about a third of the letters for longer ones).
     * Returns null when nothing needed correcting.
     */
    fun suggest(query: String, vocab: Set<String>): String? {
        val tokens = query.lowercase().replace("'", "").replace("’", "").split(split).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        var changed = false
        val fixed = tokens.map { t ->
            if (t.length < 3 || t in vocab || vocab.any { it.startsWith(t) }) return@map t
            val limit = maxOf(1, t.length / 3)
            val best = vocab.asSequence()
                .filter { abs(it.length - t.length) <= limit }
                .map { it to distance(t, it) }
                .filter { it.second <= limit }
                // On a tie, a word with the same first letter: "mong" → "moong", not "long".
                .minWithOrNull(compareBy({ it.second }, { if (it.first.first() == t.first()) 0 else 1 }, { abs(it.first.length - t.length) }, { it.first }))
            if (best != null) { changed = true; best.first } else t
        }
        return if (changed) fixed.joinToString(" ") else null
    }
}
