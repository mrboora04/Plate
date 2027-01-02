package com.mrboora.plate.data

import java.text.Normalizer
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Annapurna: picks foods from the India pack for what a person typed ("samose chatni ke sath").
 * It only names foods by their pack id. It never gives a number, never logs anything and never uses
 * the internet; calories come from Plate's own food table.
 *
 * A straight port of annapurna.py v12 (handoff: annapurna/for-builder/HANDOFF.md). AnnapurnaTest holds
 * it to the Python's answer on every line of parity.json, so change the two together.
 *
 * [read] gives the text of a file in assets/annapurna.
 */
class Annapurna(private val read: (String) -> String) {

    enum class Answer { SURE, CHOOSE, MISSING }

    /** One food read from the line. [foods]: pack ids, best first. */
    data class Found(
        val typed: String,
        val answer: Answer,
        val foods: List<String>,
        val count: Float = 1f,
        /** "Is it like mutton curry?": the first food is a stand-in, not the dish. */
        val isItLike: Boolean = false,
        val note: String = "",
        val why: String = "",
        /** What "Make it yourself" can start with. */
        val build: List<String> = emptyList(),
        /** For a missing food: the words to look up in Plate's other foods. */
        val search: String = "",
        internal val counted: Boolean = false,
        /** The word after the typed number: "" for "2 roti", "spoon" for "2 spoon ghee". Null when no number was typed. */
        val unit: String? = null,
        /** A typed weight, for each of [count]: "g" or "ml" and how much. */
        val weight: Pair<String, Float>? = null,
        /** "3 egg omelette": one omelette of three eggs. 0 when no eggs were counted. */
        val eggs: Float = 0f,
        /** For a missing roti, dal and the like: the everyday ones, to pick from. None of them is counted without a tap. */
        val close: List<String> = emptyList(),
    )

    /** What this person picked before, by typed words: food id to times picked, latest last. */
    interface Memory { fun picks(typed: String): Map<String, Int> }
    var memory: Memory? = null
    private fun mine(text: String): List<String> =
        memory?.picks(plain(text))?.entries?.toList()?.asReversed()?.sortedByDescending { it.value }?.map { it.key }.orEmpty()

    // ---- Words ----------------------------------------------------------------------------------

    private fun rows(file: String): List<Map<String, String>> {
        val lines = read(file).removePrefix("\uFEFF").lines().filter { it.isNotBlank() }
        val columns = splitCsv(lines.first()).map { it.trim() }
        return lines.drop(1).map { columns.zip(splitCsv(it).map { v -> v.trim() }).toMap() }
    }
    private fun Map<String, String>.list(column: String) = this[column].orEmpty().split('|')

    private class Parts(val words: List<String>, val sounds: List<String>, val bones: List<String>) {
        val whole = sounds.joinToString(" ")
        val all: List<Word> = words.indices.map { Word(words[it], sounds[it], bones[it]) }
        val grams: Set<String> by lazy { grams(whole) }
    }
    private data class Word(val word: String, val sound: String, val bones: String)

    /** Names as they're written, for "X and Y" that is one food. */
    private val written = rows("names.csv").mapTo(HashSet()) { it["name"].orEmpty().lowercase() }
    /** "roti", "daal": the everyday foods of that kind. */
    private val family: Map<String, List<String>> = rows("family_words.csv").flatMap { r -> r.list("words").map { it to r.list("foods") } }.toMap()
    /** Hindi letters to the same word in Latin ones. */
    private val hindi = rows("hindi_words.csv").associate { plain(it["hindi"].orEmpty()) to it["latin"].orEmpty() }
    private val nameRows = rows("names.csv").map { it["food_id"].orEmpty() to plain(it["name"].orEmpty()) }
    /** Words that mean one thing ("curd|dahi"): each becomes the first of its line. */
    private val same = LinkedHashMap<String, String>().apply {
        rows("same_words.csv").forEach { r -> val g = r.list("words").map(::plain); g.drop(1).forEach { put(it, g[0]) } }
    }
    private val sameAny = Regex("\\b(" + same.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")\\b")
    private val known: Set<String> = nameRows.flatMapTo(HashSet()) { it.second.split(' ') }
    /** Plate's words with one vowel left out: "gthiya". */
    private val lost: Set<String> = HashSet<String>().apply {
        known.filter(::ascii).forEach { x -> for (k in 1 until x.length) if (x[k] in VOWELS) add(x.removeRange(k, k + 1)) }
    }

    private val partsKept = HashMap<String, Parts>()
    private fun parts(name: String): Parts = partsKept.getOrPut(name) {
        // "chiken" is nearly "chicken", so it means murgh too. Words Plate's names use are left as they are.
        fun near(w: String): String =
            if (w in known || w in same || w in lost || w.length <= 4) w
            else same.keys.firstOrNull { it[0] == w[0] && alike(w, it) > .8 } ?: w
        val text = sameAny.replace(words(name).joinToString(" ", transform = ::near)) { same.getValue(it.groupValues[1]) }
        val all = words(text)
        val kept = all.filter { it !in FILLER }.ifEmpty { all }
        val sounds = kept.map(::sound)
        Parts(kept, sounds, sounds.map(::bones))
    }

    private val mainWords: List<Pair<String, Set<String>>>
    private val mainFoods = HashMap<String, MutableSet<String>>()
    init {
        val table = rows("main_ingredients.csv")
        mainWords = table.map { r -> r["main"].orEmpty() to r.list("words").map { parts(plain(it)).words.joinToString(" ") }.toSet() }
        table.forEach { r -> r.list("foods").filter { it.isNotEmpty() }.forEach { mainFoods.getOrPut(it) { HashSet() } += r["main"].orEmpty() } }
    }

    private val mainsKept = HashMap<String, Set<String>>()
    /** The main ingredients a name says: "gosht biryani" is mutton. */
    private fun mains(name: String): Set<String> = mainsKept.getOrPut(name) {
        val words = parts(name).words
        val line = " " + words.joinToString(" ") + " "
        val found = mainWords.filter { (_, ws) -> ws.any { " $it " in line } }.mapTo(HashSet()) { it.first }
        if ("keema" in words && "mutton" !in words && ((found - "mutton").isNotEmpty() || words.any { it in NOT_MEAT })) found -= "mutton"
        found
    }

    // ---- The foods ------------------------------------------------------------------------------

    private val foodRows = rows("foods.csv")
    private val names: List<Pair<String, String>>
    private val exact = LinkedHashMap<String, MutableList<String>>()
    private val foodWords = LinkedHashMap<String, LinkedHashSet<Word>>()
    private val having = HashMap<String, MutableList<Int>>()
    private val foodMains = HashMap<String, MutableSet<String>>()
    private val curry = rows("plain_curry.csv").associate { it["main"].orEmpty() to it["curry"].orEmpty() }
    private val notCurry = rows("not_curry.csv").flatMapTo(HashSet()) { r -> plain(r["word"].orEmpty()).let { listOf(it) + parts(it).words } }
    private val style = rows("style_words.csv").mapTo(HashSet()) { plain(it["word"].orEmpty()) }
    private val styled: List<Set<String>>
    private val rare: Map<String, Double>
    private val unseen: Double

    private val weights: DoubleArray
    private val base: Double
    private val trustWeights: DoubleArray
    private val trustBase: Double

    init {
        val ids = foodRows.mapTo(HashSet()) { it["id"].orEmpty() }
        names = nameRows.filter { it.first in ids && it.second.isNotEmpty() }.distinct()
        names.forEachIndexed { k, (id, n) ->
            exact.getOrPut(n) { ArrayList() }.let { if (id !in it) it += id }
            val p = parts(n)
            foodWords.getOrPut(id) { LinkedHashSet() } += p.all
            p.grams.forEach { having.getOrPut(it) { ArrayList() } += k }
            foodMains.getOrPut(id) { HashSet() } += mains(n)
        }
        mainFoods.forEach { (id, m) -> foodMains.getOrPut(id) { HashSet() } += m }
        styled = names.map { it.second }.filter { n -> words(n).any { it in style } }.map { n -> words(n).toSet() + parts(n).words }
        val seen = HashMap<String, Int>()
        foodWords.values.forEach { ws -> ws.mapTo(HashSet()) { it.sound }.forEach { seen[it] = (seen[it] ?: 0) + 1 } }
        rare = seen.mapValues { ln(1 + foodWords.size.toDouble() / it.value) }
        unseen = ln(1.0 + foodWords.size)

        val json = read("model.json")
        fun numbers(key: String) = Regex("\"$key\"\\s*:\\s*\\[([^\\]]*)]").find(json)!!.groupValues[1].split(',').map { it.trim().toDouble() }.toDoubleArray()
        fun number(key: String) = Regex("\"$key\"\\s*:\\s*(-?[0-9.eE+-]+)").find(json)!!.groupValues[1].toDouble()
        weights = numbers("weights"); base = number("base"); trustWeights = numbers("trust_weights"); trustBase = number("trust_base")
    }

    /** Drops words that say where or how: "goan fish curry" is fish curry. Kept when a Plate name has it with another typed word. */
    private fun withoutStyle(q: String): String {
        val all = words(q)
        val rest = all.filter { it !in style }
        if (rest.isEmpty() || rest.size == all.size) return q
        val said = (rest + parts(rest.joinToString(" ")).words).filter { it !in FILLER }
        return all.filter { w -> w !in style || styled.any { n -> w in n && said.any { it in n } } }.joinToString(" ")
    }

    /** The main ingredient never changes: chicken stays chicken, and veg gets no meat, fish or egg. */
    private fun allowed(food: String, q: String): Boolean {
        val typed = mains(q)
        val has = foodMains[food].orEmpty()
        return if (typed.isNotEmpty()) typed.any { it in has } else !("veg" in parts(q).words && (has - "paneer").isNotEmpty())
    }

    /** "champaran mutton" isn't here but is close to mutton curry. Never for a roll, rice, fry or soup. */
    private fun plainCurry(q: String): String? {
        val m = mains(q)
        if (m.size != 1 || (words(q) + parts(q).words).any { it in notCurry }) return null
        return curry[m.first()]?.takeIf { it in foodMains }
    }

    /** Every main ingredient of the food was typed. "rogan josh" counts as saying mutton. */
    private fun said(food: String, q: String): Boolean {
        val typed = mains(q) + mainFoods[food].orEmpty()
        return foodMains[food].orEmpty().all { it in typed }
    }

    /** A typed word is also in the food's names, in any spelling. "Biscuit" shares nothing with Bisi bele bath. */
    private fun shares(food: String, q: String): Boolean = parts(q).all.filter { it.word !in FILLER }.any { x ->
        foodWords.getValue(food).any { y -> x.word == y.word || max(alike(x.word, y.word), alike(x.sound, y.sound)) >= SHARED || x.bones.length > 2 && x.bones == y.bones }
    }

    /** How much of [a] is in [b], rare words counting more, and the worst of its words. */
    private fun cover(a: List<Word>, b: Collection<Word>): Pair<Double, Double> {
        var num = 0.0; var den = 0.0; var worst = 1.0
        for (x in a) {
            var best = 0.0
            for (y in b) {
                val word = if (x.word == y.word) 1.0 else 0.95 * alike(x.word, y.word)
                best = max(best, max(max(word, 0.97 * alike(x.sound, y.sound)), if (x.bones.length > 2 && x.bones == y.bones) 0.85 else 0.0))
            }
            val w = rare[x.sound] ?: unseen
            num += w * best; den += w; worst = min(worst, best)
        }
        return num / den to worst
    }

    private class Row(val food: String, val clues: DoubleArray)

    /** Foods with sugar in them: "without sugar" isn't one of these. */
    private val sweet: Set<String> = foodRows.filter { r ->
        val id = r["id"].orEmpty()
        r["category"] == "sweet" || r["category"] == "Sweets" || SWEET_ENDS.any { id.endsWith(it) } || id in SWEET_DRINKS
    }.mapTo(HashSet()) { it["id"].orEmpty() }

    /** The closest names and how well each fits. */
    private fun table(q: String): List<Row> {
        if (q.isEmpty()) return emptyList()
        val a = parts(q)
        val g = a.grams
        val count = HashMap<Int, Int>()
        g.forEach { x -> having[x]?.forEach { count[it] = (count[it] ?: 0) + 1 } }
        val fine = HashMap<String, Boolean>()
        val near = count.entries.filter { (k, _) -> fine.getOrPut(names[k].first) { allowed(names[k].first, q) } }
            .map { (k, n) -> k to -n.toDouble() / (g.size + parts(names[k].second).grams.count { it !in g }) }
            .sortedWith(compareBy({ it.second }, { it.first })).take(80)
        val whole = HashMap<String, Pair<Double, Double>>()
        return near.map { (k, _) ->
            val (id, n) = names[k]
            val b = parts(n)
            val w = whole.getOrPut(id) { cover(a.all, foodWords.getValue(id)) }
            val (c1, w1) = cover(a.all, b.all)
            val c2 = cover(b.all, a.all).first
            val shared = b.grams.count { it in g }
            val ja = a.whole.replace(" ", ""); val jb = b.whole.replace(" ", "")
            Row(id, doubleArrayOf(
                c1, w1, c2, shared.toDouble() / (g.size + b.grams.size - shared), alike(q, n), alike(ja, jb),
                if (ja == jb) 1.0 else 0.0, c1.pow(4.0), c2.pow(4.0), w.first, w.second,
            ))
        }
    }

    /** Best first. [unsaid]: foods with a meat, fish, egg or paneer nobody typed; they move down a little. */
    private fun ranked(table: List<Row>, unsaid: Set<String> = emptySet()): List<Pair<String, Double>> {
        val best = HashMap<String, Double>()
        table.forEach { r ->
            val z = base + weights.indices.sumOf { weights[it] * r.clues[it] } - (if (r.food in unsaid) UNSAID else 0.0)
            best[r.food] = max(best[r.food] ?: -99.0, z)
        }
        return best.toList().sortedWith(compareBy({ -it.second }, { it.first }))
    }

    // ---- Picking --------------------------------------------------------------------------------

    /** The same words however they're spelled: "potato" and "alu" both give "aloo". */
    private fun key(q: String) = parts(q).words.joinToString(" ")
    /** The words in any order, without the endings grammar changes: "bajre khichdi" is "khichdi bajra". */
    private fun endsOff(q: String): Set<String> = words(key(q)).mapTo(HashSet()) { if (it.length > 3) it.trimOneOf("aei") else it }

    private val ask = LinkedHashMap<String, List<String>>()
    private val notes = HashMap<String, String>()
    private val askKey = HashMap<String, String>()
    private val one = HashMap<String, MutableList<String>>()
    private val times = HashMap<String, Int>()
    private val typedWords: Map<String, Int>
    private val gone: Set<String> = rows("other_foods.csv").mapTo(HashSet()) { plain(it["word"].orEmpty()) }
    private val other: Set<String> = gone.filterTo(HashSet()) { ' ' !in it }
    private val talk: Set<String> = rows("talk_words.csv").mapTo(HashSet()) { plain(it["word"].orEmpty()) }
    private val anyOrder = HashMap<Set<String>, String>()
    /** Counted in pieces ("2 samosa"), not bowls. */
    private val counted: Set<String> = foodRows.filter { r ->
        val s = r["serving"].orEmpty()
        s.firstOrNull()?.isDigit() == true && !MEASURES.containsMatchIn(s)
    }.mapTo(HashSet()) { it["id"].orEmpty() }
    private val sides = rows("side_by_side.csv").map { r -> r.list("words").map { key(plain(it)) }.toSet() }
    private val part = rows("build_parts.csv").flatMap { r -> r.list("typed").map { key(plain(it)) to r["food"].orEmpty() } }.toMap()
    private val apart = rows("split_foods.csv").associate { plain(it["typed"].orEmpty()) to it.list("foods") }

    init {
        rows("always_ask.csv").forEach { r ->
            r.list("typed").map(::plain).forEach { n ->
                ask[n] = r.list("foods").filter { it in foodWords }
                r["note"]?.takeIf { it.isNotEmpty() }?.let { notes[n] = it }
            }
        }
        // "kanda" can mean onion or yam but "pyaaz" can't: a word that turns into a food's name only asks as it was typed.
        ask.keys.reversed().forEach { q -> key(q).let { k -> if (k == q || k in ask || k !in exact) askKey[k] = q } }
        exact.forEach { (n, foods) -> one.getOrPut(key(n)) { ArrayList() }.let { l -> foods.forEach { if (it !in l) l += it } } }
        foodWords.values.forEach { ws -> ws.mapTo(HashSet()) { it.word }.forEach { times[it] = (times[it] ?: 0) + 1 } }
        // "rava" counts as often as "suji".
        typedWords = same.filter { (w, to) -> (times[to] ?: 0) > 0 && ' ' !in w && ascii(w) }.mapValues { times.getValue(it.value) } + times
        val two = HashMap<Set<String>, MutableSet<String>>()
        exact.forEach { (n, foods) -> two.getOrPut(endsOff(n)) { HashSet() } += foods }
        // Two foods with the same words: don't guess.
        exact.keys.sortedWith(compareBy({ it.length }, { it })).asReversed().forEach { n -> endsOff(n).let { if (two.getValue(it).size == 1) anyOrder[it] = n } }
    }

    private class Guess(val same: Boolean, val away: Int, val times: Int, val word: String) : Comparable<Guess> {
        override fun compareTo(other: Guess) = compareValuesBy(this, other, { it.same }, { -it.away }, { it.times }, { it.word })
    }

    private val fixesKept = HashMap<String, Pair<String, Boolean>>()
    /** Repairs misspelled words: "payaj" is pyaaz. Words Plate knows, and foods it doesn't have, stay. And whether that's a safe repair. */
    private fun fix(text: String): Pair<String, Boolean> = fixesKept.getOrPut(text) {
        val q = words(text).map { w -> if (w.length > 4 && w.endsWith("s") && w !in known && w !in same && (w.dropLast(1) in known || w.dropLast(1) in same)) w.dropLast(1) else w } // "rotis"
        var safe = true
        val out = ArrayList<String>()
        for (w in q) {
            if (w in known || w in same || w in FILLER || w in other || w in style || w.length < 3 || !ascii(w)) { out += w; continue }
            val s = sound(w)
            val bones = w.take(1) + s.drop(1).filter { it !in VOWELS }
            var best: Guess? = null
            for ((x, n) in typedWords) {
                if (x[0] != w[0] || (n < 2 && w.length < 6) || x.length < 3) continue
                val dropped = x.length == w.length + 1 && (1 until x.length).any { x[it] in VOWELS && x.removeRange(it, it + 1) == w } // "dhi" is dahi
                if (w.length < 4 && !dropped) continue
                val y = sound(x)
                val away = distance(w, x)
                val alike = dropped || y == s || (bones.length > 2 && away < 3 && bones == x.take(1) + y.drop(1).filter { it !in VOWELS })
                if (alike || away == 1) Guess(alike, away, n, x).let { g -> if (best == null || g > best!!) best = g }
            }
            val b = best
            if (b == null && w.length > 4 && MADE.any { it[0] == w[0] && distance(w, it) == 1 }) continue // "think crust"
            if (b != null) { out += b.word; safe = safe && w.length > 3 && b.same && (b.away < 2 || sound(b.word) == s) } else out += w
        }
        out.joinToString(" ").ifEmpty { q.joinToString(" ") } to safe
    }

    private class Hit(val sure: Boolean, val foods: List<String>, val note: String = "", val why: String = "")

    /** An always-ask word or an exact name, in any spelling of the same words. */
    private fun known(q: String): Hit? {
        val k = key(q)
        (if (q in ask) q else askKey[k])?.let { return Hit(false, ask.getValue(it), notes[it].orEmpty()) }
        val foods = exact[q] ?: one[k] ?: return null
        return Hit(foods.size == 1, foods, why = if (foods.size == 1) "exact name" else "")
    }

    private fun pick(text: String): Found {
        val q = plain(text)
        val mine = mine(q)
        fun first(foods: List<String>) = (mine + foods).distinct().take(CHOICES)
        fun found(answer: Answer, foods: List<String>, note: String = "", why: String = "", like: Boolean = false) = Found("", answer, foods, note = note, why = why, isItLike = like)
        val (fixed, safe) = fix(q)
        val bare = withoutStyle(fixed)
        val asTyped = known(q)
        var hit = asTyped ?: known(fixed) ?: if (bare != fixed) known(bare) else null
        if (hit != null && "veg" in words(q)) hit = Hit(hit.sure, hit.foods.filter { allowed(it, q) }.ifEmpty { hit!!.foods }, hit.note, hit.why)
        if (hit != null && !hit.sure) return found(Answer.CHOOSE, first(hit.foods), hit.note)
        if (Spelling.plantMilk(q) != null || hit == null && (q in gone || words(q).any { it in other }))
            return found(Answer.MISSING, first(if (mine.isEmpty()) ranked(table(bare)).map { it.first } else emptyList()))
        val table = table(bare)
        val unsaid = table.map { it.food }.filterTo(HashSet()) { !said(it, bare) }
        val rank = ranked(table, unsaid)
        val ids = rank.map { it.first }
        if (mine.isNotEmpty()) return found(Answer.SURE, first(ids), why = PICKED)
        if (hit != null) return found(if (safe || asTyped != null) Answer.SURE else Answer.CHOOSE, first(hit.foods + ids), hit.note, hit.why)
        if (rank.isEmpty()) return found(Answer.MISSING, emptyList())
        val lead = min(8.0, rank[0].second - (rank.getOrNull(1)?.second ?: -10.0))
        val p = 1 / (1 + exp(-(trustBase + trustWeights[0] * rank[0].second + trustWeights[1] * lead)))
        val word = key(bare)
        // Never sure about a food with meat, fish, egg or paneer nobody typed, or when a typed word is nowhere in its names.
        val clear = safe && !(' ' !in word && (times[word] ?: 0) > 0) && ids[0] !in unsaid && table.filter { it.food == ids[0] }.maxOf { it.clues[1] } >= FOUND
        if (p >= SURE && clear) return found(Answer.SURE, ids.take(CHOICES))
        if (p >= MAYBE) return found(Answer.CHOOSE, ids.take(1) + ids.subList(1, min(CHOICES, ids.size)).filter { shares(it, q) })
        // One word many foods share: ask which one.
        if (' ' !in word && (times[word] ?: 0) > 1) return found(Answer.CHOOSE, first(ids.filter { i -> foodWords.getValue(i).any { it.word == word } }))
        val like = if (words(q).any { it in other }) null else plainCurry(bare)
        if (like != null) return found(Answer.CHOOSE, first(listOf(like) + ids), like = true)
        return found(Answer.MISSING, ids.take(CHOICES))
    }

    /** The parts of an unknown dish that are in the list: "noodles wala burger" is bun and noodles. */
    private fun build(item: String): List<String> {
        val out = ArrayList<String>()
        for (w in words(fix(plain(item)).first)) {
            if (w in FILLER || w in style) continue
            val k = key(w)
            (part[k] ?: one[k]?.firstOrNull())?.let { if (it !in out) out += it }
        }
        return out
    }

    /** "kheer halwa puri" is three foods, when they're served side by side and the whole isn't one food. */
    private fun apart(item: String): List<String> {
        val all = words(item)
        val whole = listOf(item)
        val q = plain(item)
        if (all.size !in 2..8 || all.any { it in WALA } || known(q) != null || q in apart || mine(item).isNotEmpty() || pick(item).answer == Answer.SURE) return whole
        val same = all.map { key(fix(plain(it)).first) }
        if (sides.any { it.containsAll(same) } && same.toSet().size == same.size) return all
        val head = all.dropLast(1).joinToString(" ")
        if (all.size > 2 && all.none { it in FILLER } && same.last() in sides[0] && known(fix(plain(head)).first) != null) return listOf(head, all.last()) // "masala dosa sambar"
        for (e in 2 until all.size - 1) { // "butter chicken tandoori chicken"
            val a = all.take(e).joinToString(" "); val b = all.drop(e).joinToString(" ")
            if (mains(plain(a)).isNotEmpty() && mains(plain(a)) == mains(plain(b)) && known(plain(a)) != null) return listOf(a, b)
        }
        return whole
    }

    /** What was typed, the name to look up, and whether that reading is safe. */
    private class Said(val typed: String, val name: String, val safe: Boolean)

    /** A food's own name for these words in any order: "paratha gobhi" is gobhi paratha. */
    private fun food(all: List<String>): Pair<String, Boolean>? {
        val q = all.joinToString(" ")
        if (q in gone) return q to true
        for ((t, safe) in listOf(q to true, fix(q))) {
            if (known(t) != null) return t to safe
            if (all.size > 1) anyOrder[endsOff(t)]?.let { return it to safe }
        }
        if (all.size > 2 && "sabji" in words(key(q))) return all.filter { key(it) != "sabji" }.takeIf { it.size < all.size }?.let(::food) // "aloo tamatar ki sabji"
        return null
    }

    /**
     * A meal typed with no commas: "roti dal chai". Every part must be a food's own name. Each next part must be a drink
     * or side, follow a roti, or join two everyday foods, and only one part may be anything else: "aloo naan" stays one dish.
     */
    /** Hindi letters to the same words in Latin ones, when it isn't one of Plate's Hindi names and every word is known. */
    private fun latin(q: String): String {
        if (ascii(q) || q in exact) return q
        val all = words(q).map { w -> if (ascii(w)) w else hindi[w].orEmpty() }
        return if (all.all { it.isNotEmpty() }) all.joinToString(" ") else q
    }

    /** Leaves out what wasn't eaten: "chai without sugar", "no roti only dal", "roti nahi khayi". */
    private fun less(raw: List<String>): List<String> {
        if (raw.none { it in LESS || it in NOT } || raw.joinToString(" ") in exact) return raw
        val out = ArrayList<String>(); val left = HashSet<String>()
        var k = 0
        while (k < raw.size) {
            val w = raw[k]; val next = raw.getOrNull(k + 1)
            if (w in LESS && next != null && !(w == "no" && next.last() == 'o')) { // "makai no chevdo" is Gujarati for "of"
                val n = listOf(3, 2).firstOrNull { k + it < raw.size && known(raw.subList(k + 1, k + 1 + it).joinToString(" ")) != null } ?: 1
                left += raw.subList(k + 1, k + 1 + n)
                k += 1 + n
                if (raw.getOrNull(k) in setOf("ke", "ka", "ki")) k++
            } else if (w in NOT) {
                val n = listOf(3, 2).firstOrNull { out.size >= it && known(out.takeLast(it).joinToString(" ")) != null } ?: 1
                repeat(min(n, out.size)) { left += out.removeAt(out.size - 1) }
                k++
            } else { out += w; k++ }
        }
        val drink = out.firstOrNull { it == "chai" || it == "tea" || it == "coffee" }
        return if (drink != null && left.any { it == "milk" || it == "doodh" || it == "dudh" }) listOf("black", drink) else out // "chai bina doodh ki"
    }

    private fun listed(raw: List<String>): List<Said>? {
        if (raw.size !in 2..8 || raw.any { it in FILLER || it in talk || it in WALA || it == "bina" || it == "nahi" }) return null
        val best = HashMap<Int, List<Said>>().apply { put(0, emptyList()) }
        for (k in raw.indices) {
            val so = best[k] ?: continue
            for (e in k + 1..min(k + 3, raw.size)) {
                val typed = raw.subList(k, e).joinToString(" ")
                val (fixed, safe) = fix(typed)
                val name = if (known(typed) != null) typed else if (safe && known(fixed) != null) fixed else continue
                // As many parts: the longer food comes last.
                if (best[e].let { it == null || so.size + 1 <= it.size }) best[e] = so + Said(typed, name, true)
            }
        }
        val got = best[raw.size].orEmpty()
        val said = got.map { key(it.name) }
        return got.takeIf {
            got.size > 1 && said.count { it !in STAPLES } <= 1 && said.zipWithNext().all { (a, b) ->
                b in SIDES || a in BREADS || b == "chutney" && a in DIPPED || a in STAPLES && b in STAPLES
            } ||
                // "samosa jalebi", "dal makhani butter naan": dishes that are never part of another dish's name.
                got.size > 1 && got.all { it.name in COMPLETE || it.name in BREADS || it.name in SIDES } && got.drop(1).none { it.name == "samosa" }
        }
    }

    /** Reads a line written the way people talk: "biryani chicken wali raita ke sath" is chicken biryani and raita. */
    private fun sentence(line: String, sideBySide: Boolean): List<Said> {
        var beside = sideBySide || BESIDE in line
        val typed = plain(line)
        val raw = less(words(latin(typed)))
        val item = raw.joinToString(" ")
        val whole = listOf(Said(typed, item, true))
        fun said(n: Pair<String, Boolean>) = listOf(Said(item, n.first, n.second))
        if (raw.size == 2 && raw[1] in WALA) return emptyList() // "ghee wale" belongs to the food before it
        if (raw.isEmpty()) return emptyList() // "roti nahi khayi"
        if (item in apart || mine(item).isNotEmpty() || known(item) != null || pick(item).answer == Answer.SURE) return whole
        food(raw.filter { it !in WALA })?.let { if (it.second) return said(it) }
        if (!beside) listed(raw)?.let { return it }
        beside = beside || raw.any { it in PUT_ON }
        if ("namak wal" in item) food(raw.filter { it != "namak" && it !in WALA && it !in talk } + "namkeen")?.let { return said(it) } // the salty lassi
        val all = ArrayList<String>()
        /** Words that can be left out, and foods Plate doesn't have, by place in [all]. */
        val extra = HashSet<Int>(); val missing = HashSet<Int>()
        fun at(k: Int) = raw.getOrNull(k)
        var k = 0
        while (k < raw.size) {
            val w = raw[k]
            if (w == "namak") extra += all.size
            if (w == "bina" || at(k + 1) == "nahi") { k += 2; continue } // "bina ghee ke", "poha nahi"
            if (w in other && listOf(k - 1, k).none { a -> a >= 0 && a < raw.size - 1 && raw.subList(a, a + 2).let { two -> two.any { it !in other } && food(two) != null } }) {
                missing += all.size // stays in one piece: "methi ki roti", "paratha methi wala"
                val head = listOf(k + 1, k + 2).firstOrNull { at(it) in family }
                if (head != null && raw.subList(k + 1, head).none { it in JOINS }) { all += raw.subList(k, head + 1).joinToString(" "); k = head + 1; continue } // "methi paratha", "methi aloo sabji"
                if (at(k + 1) in setOf("ki", "ka", "ke") && at(k + 2) != null) { all += raw.subList(k, k + 3).joinToString(" "); k += 3; continue }
                if (at(k + 1) in WALA && all.isNotEmpty()) { missing -= all.size; all[all.size - 1] += " $w"; missing += all.size - 1; k += 2; continue }
                all += w; k++; continue
            }
            if (w in WALA) { if (all.isNotEmpty() && all.last() == raw[k - 1] && mains(all.last()).isEmpty()) extra += all.size - 1 } // "meetha wala" may go, "chicken wali" may not
            else if (w !in talk && w !in FILLER) all += w
            k++
        }
        if (all.isEmpty() || (all.size == 1 && extra.size == 1)) return emptyList()
        if (all == raw && !beside) return whole
        // "daal roti sabji thi": the story words are gone, now it may be a plain list.
        if (!beside && missing.isEmpty() && raw.none { it in JOINS } && raw.all { it in all || it in talk || it in FILLER }) listed(all)?.let { return it }
        if (missing.isEmpty()) food(all)?.let { return said(it) }
        if (beside) {
            val best = HashMap<Int, Pair<Double, List<Said>>>().apply { put(0, 0.0 to emptyList()) }
            for (from in all.indices) {
                val (cost, got) = best[from] ?: continue
                val ways = ArrayList<Triple<Int, Double, List<Said>>>()
                if (from in extra) ways += Triple(from + 1, cost + .5, got)
                if (from !in extra || got.isEmpty()) for (e in from + 1..min(from + 4, all.size)) {
                    val name = when {
                        e - from > 1 && (from until e).any { it in missing } -> null
                        from in missing -> all[from] to true
                        else -> food(all.subList(from, e).toList())
                    } ?: continue
                    ways += Triple(e, cost + 1, got + Said(all.subList(from, e).joinToString(" "), name.first, name.second))
                }
                ways.forEach { (e, c, g) -> if (best[e].let { it == null || c <= it.first }) best[e] = c to g }
            }
            best[all.size]?.second?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        if (missing.isEmpty()) food(all.filterIndexed { i, _ -> i !in extra })?.let { return said(it) }
        return if (raw.filterTo(HashSet()) { it !in FILLER } != all.toSet()) listOf(Said(item, all.joinToString(" "), true)) else whole
    }

    /** The everyday foods of the kinds named in an unknown dish, the last kind first: "daal ki khadai" is kadhi, then dal. */
    private fun close(item: String): List<String> {
        val kinds = words(plain(item)).asReversed().mapNotNull { family[it] }
        return (0 until (kinds.maxOfOrNull { it.size } ?: 0)).flatMap { k -> kinds.mapNotNull { it.getOrNull(k) } }.distinct().take(CHOICES)
    }

    private fun answers(found: List<Said>): List<Found> = found.flatMap { s -> apart(s.name).map { Said(if (s.name == it) s.typed else it, it, s.safe) } }.flatMap { s ->
        // "butter naan" is naan plus butter, two lines.
        apart[plain(s.name)]?.map { Found(s.name, Answer.SURE, listOf(it), why = SPLIT) } ?: run {
            var x = pick(s.name).copy(typed = s.typed)
            if (x.answer == Answer.SURE && !s.safe) x = x.copy(answer = Answer.CHOOSE) // a repaired word is only a guess, so it asks
            val build = if (x.answer == Answer.SURE) emptyList() else build(s.name)
            listOf(when (x.answer) {
                Answer.SURE -> x
                Answer.CHOOSE -> x.copy(build = build.takeIf { it.size > 1 }.orEmpty())
                Answer.MISSING -> plain(s.typed).let { t -> x.copy(build = build, close = close(s.name), search = words(t).filter { it !in talk && it !in FILLER }.joinToString(" ").ifEmpty { t }) }
            })
        }
    }

    /** The foods in a typed line, with how many of each. Slow the first time; call it off the main thread. */
    @Synchronized
    fun meal(text: String): List<Found> {
        val line = plain(text)
        // A food's whole name, even with "and" or "with" in it.
        if (line in exact && line !in apart && (text.none { it in ",+&/.;\n" } || text.trim().lowercase() in written)) return listOf(pick(text).copy(typed = line))
        val out = ArrayList<Found>()
        val beside = SIDE.containsMatchIn(text.lowercase())
        fun last(n: Float) { out[out.size - 1] = out.last().copy(count = n, unit = "") }
        fun pieces(x: Found) = x.foods.firstOrNull() in counted
        for (piece in pieces(text)) {
            val n = piece.count?.takeIf { it > 0f }
            val new = answers(sentence(piece.words, beside)).toMutableList()
            val said = words(latin(plain(piece.words)))
            if (said.zipWithNext().any { (a, b) -> a in LESS && b in SUGAR || a in SUGAR && b in NOT }) new.indices.forEach { i ->
                // Plate's chai, coffee, shakes and sweets have sugar in them, so "chai without sugar" is a food it doesn't have.
                val x = new[i]
                val left = x.foods.filter { it !in sweet }
                if (x.answer == Answer.CHOOSE && x.note.isNotEmpty() && left.isNotEmpty() && left.size < x.foods.size) new[i] = x.copy(foods = left) // "lassi without sugar": chaach or the salty one
                else if (x.answer != Answer.MISSING && x.foods.firstOrNull() in sweet)
                    new[i] = x.copy(answer = Answer.MISSING, why = "", note = "", build = emptyList(), close = emptyList(), search = plain(piece.words))
            }
            if (new.isEmpty()) { if (n != null && piece.loose && out.isNotEmpty()) last(n); continue } // "amrood 2 kate hue"
            piece.weight?.let { new[0] = new[0].copy(weight = it) }
            val many = new.indices.filter { pieces(new[it]) }
            if (n != null && piece.loose && many.isEmpty() && out.isNotEmpty() && !out.last().counted && pieces(out.last())) last(n) // "aloo ke paranthe 2 dahi ke sath": two paranthe
            else if (n != null) {
                // "2 samose chatni ke sath": one chutney.
                (if (new[0].why == SPLIT) new.indices.toList() else listOf(many.firstOrNull() ?: 0)).forEach { new[it] = new[it].copy(count = n, unit = piece.unit) }
                new[0] = new[0].copy(counted = true)
            }
            piece.last?.let { l ->
                if (new.size > 1) new[new.size - 1] = new.last().copy(count = l.n, unit = l.unit)
                else if (l.pieces) new[0] = new[0].copy(count = l.n, unit = l.unit) // "aadhi katori gulab jamun 3 piece": three
            }
            out += new
        }
        EGGS.find(tidy(text))?.let { m ->
            val n = m.groupValues[1].let { NUMBER[it] ?: it.toFloat() }
            val i = out.indexOfFirst { (it.foods.firstOrNull() == "masala_omelette" || it.foods.firstOrNull() == "anda_bhurji") && it.count == n }
            if (i >= 0) out[i] = out[i].copy(count = 1f, eggs = n)
        }
        return if (line.isEmpty() || out.isNotEmpty()) out else listOf(pick(text).copy(typed = line))
    }

    /** A second number at the end, for the last food: "2 roti dal 1 katori". [pieces]: it counts pieces. */
    private class Last(val n: Float, val unit: String, val pieces: Boolean)
    private class Piece(
        val count: Float?, /** The number stood alone, as in "2 roti", not "2 katori dal". */ val loose: Boolean, val words: String, val unit: String = "",
        val weight: Pair<String, Float>? = null, val last: Last? = null,
    )

    /** The many ways to write an amount or a list, in one form: "roti x2" is "roti 2 ,", "1/2" is "0.5", "samosa/jalebi" is "samosa , jalebi". The order matters. */
    private fun tidy(typed: String): String {
        fun num(x: Double) = java.math.BigDecimal(x).round(java.math.MathContext(6)).stripTrailingZeros().toPlainString()
        fun cents(x: Double) = Math.round(x * 100) / 100.0
        fun of(w: String) = NUMBER[w]?.toDouble() ?: w.toDouble()
        var text = typed.lowercase().map { if (it in '\u0966'..'\u096f') '0' + (it - '\u0966') else it }.joinToString("")
        text = text.replace("।", " , ").replace(",", " , ").split(" ").joinToString(" ") { HINDI[it] ?: it }.replace("के sath", "ke sath")
        // Names with a number in them stay in one piece.
        text = text.let { t -> NAMED.replace(t) { m -> if (m.groupValues[2] != "65" || t.substring(0, m.range.first + 1).endsWith("chicken")) m.value.replace(' ', '\u0003') else m.value } }
        text = PART.replace(text) { m -> " " + num((m.groupValues[1].toDoubleOrNull() ?: 0.0) + PARTS.getValue(m.groupValues[2])) + " " }
        text = FRACTION.replace(text) { m -> num((m.groupValues[1].toDoubleOrNull() ?: 0.0) + cents(m.groupValues[2].toDouble() / m.groupValues[3].toDouble())) + " " }
        text = COMMA.replace(text, "$1.$2") // "1,5 katori"
        text = AND_HALF.replace(text) { m -> num(of(m.groupValues[1]) + .5) }
        text = DOZEN.replace(text) { m -> num(12 * if (m.groupValues[1] == "half") .5 else m.groupValues[1].toDouble()) }
        text = RANGE.replace(text) { m -> val (a, b) = m.destructured; if (a.toDouble() < b.toDouble()) num((a.toDouble() + b.toDouble()) / 2) else m.value } // "2-3 roti": the middle
        text = TWO_WORDS.replace(text) { m -> num((of(m.groupValues[1]) + of(m.groupValues[2])) / 2) } // "do teen roti"
        text = TIMES.replace(text) { m -> "${m.groupValues[1]} ${m.groupValues[2].ifEmpty { m.groupValues[3] }} , " } // "roti x2", "roti (2)"
        text = TIMES_FIRST.replace(text, "$1") // "2x roti"
        text = DASH.replace(text, "$1 $2 , ") // "roti-2, sabji-1"
        text = WITH.replace(text, " with ")
        text = LIST.replace(text, " , ")
        text = TOAST.replace(text, "peanut butter toast")
        text = LEFTOVER.replace(text, " ")
        text = INCHES.replace(text, " ") // "subway 6 inch turkey": a size, not a count
        text = JAM_AFTER.replace(JAM.replace(text, "$1$2 , jam"), "$1 , jam")
        text = ADDED_TO.replace(text, "$1 dala") // "gur dal ke doodh": added to it, it isn't dal
        text = KI_AND.replace(text, "ki ")
        return THEN.replace(text, " , ")
    }

    private fun pieces(typed: String): List<Piece> {
        var text = tidy(typed)
        for ((from, to) in READING) text = from.replace(text, to)
        val out = ArrayList<Piece>()
        class Item(var n: Float?, var loose: Boolean, var unit: String = "") { val words = ArrayList<String>(); var weight: Pair<String, Float>? = null; var last: Last? = null }
        for (piece in text.split(',')) {
            var all = words(piece)
            if ("i" in all || "it" in all) all = withoutPlace(all)
            var now = Item(null, false)
            val items = arrayListOf(now)
            for ((k, w) in all.withIndex()) {
                val next = all.getOrNull(k + 1)
                if (w in TALK || (w in BIG && next in UNITS)) continue
                val n = if (DIGITS.matches(w)) w.toFloat() else NUMBER[w]
                val alone = next == null || next !in UNITS
                val unit = if (alone) "" else next.orEmpty()
                val weighed = if (n != null) WEIGHT[next] else null
                if (w in WEIGHT && k > 0 && DIGITS.matches(all[k - 1])) continue
                when {
                    n != null && weighed != null -> { // "200 g paneer": a weight, not 200 of them
                        if (now.words.isNotEmpty() && all.size > k + 2 && all.drop(k + 2).any { it !in TALK }) { now = Item(null, false); items += now }
                        now.weight = weighed.first to Math.round(n * weighed.second * 10) / 10f
                    }
                    n == null -> if (w !in UNITS) now.words += w
                    now.words.isEmpty() -> { now.n = n; now.loose = alone; now.unit = unit }
                    next in UNITS && all.getOrNull(k + 2) == "it" -> { now.n = n; now.unit = unit } // "pizza ... 8 piece it has paneer": still the pizza
                    all.drop(k + 1).all { it in UNITS } -> when {
                        items.size > 1 && items[0].n == null && items[0].words.isNotEmpty() && now.n != null -> { // "idli 4 sambar 1": every number came after its food
                            items.zipWithNext { one, after -> one.n = after.n; one.loose = true; one.unit = after.unit }
                            now.n = n; now.unit = unit
                        }
                        now.n != null && now.words.size > 1 -> now.last = Last(n, unit, alone || next in PIECE) // "2 roti dal 1 katori": the last number is the dal's
                        else -> { now.n = n; now.unit = unit } // "chole bhature half plate"
                    }
                    w == "ek" || w == "one" -> if (next != null && next !in UNITS && next !in BIG) now.words += BESIDE.toString() // "sabji khayi ek roti"
                    n >= 1f -> { now = Item(n, alone, unit); items += now }
                    else -> { now.n = n; now.loose = alone; now.unit = unit }
                }
            }
            for (i in items) {
                val n = i.n
                if (i.words.any { it != BESIDE.toString() }) out += Piece(n, i.loose, i.words.joinToString(" "), i.unit, i.weight, i.last)
                else if (n != null && n > 0f && out.isNotEmpty()) out[out.size - 1] = out.last().let { Piece(n, true, it.words, i.unit, it.weight, it.last) } // "til ke ladoo 2 khaye"
            }
        }
        return out
    }

    /** "from popular pizza" says where the food came from: left out up to the next talk word or number. */
    private fun withoutPlace(all: List<String>): List<String> {
        val out = ArrayList<String>()
        var skip = false
        for (w in all) {
            if (w == "from") { skip = out.isNotEmpty(); continue }
            if (skip && (w in TALK || w in NUMBER || w[0].isDigit())) skip = false
            if (!skip) out += w
        }
        return out.filter { it != "on" && it != "in" }
    }

    /** What the model calls a food, for a pack that has it under another id. */
    fun nameOf(id: String): String? = foodNames[id]
    private val foodNames by lazy { foodRows.associate { it["id"].orEmpty() to it["name"].orEmpty() } }

    companion object {
        /** At or above SURE: one pick. Down to MAYBE: up to three choices. Below: not in the list. */
        private const val SURE = 0.75
        private const val MAYBE = 0.30
        private const val CHOICES = 3
        /** How close a typed word must be to a name's, for a second or third choice. */
        private const val SHARED = .81
        private const val UNSAID = 1.0
        private const val FOUND = 0.6
        const val PICKED = "you picked this before"
        const val SPLIT = "bread and butter are logged apart"
        /** Two foods next to each other. */
        private const val BESIDE = '\u0001'
        private const val VOWELS = "aeiou"

        private val FILLER = setOf("ki", "ka", "ke", "wala", "wali", "wale", "da", "di", "de", "the", "a", "of")
        private val WALA: Set<String?> = setOf("wala", "wali", "wale")
        private val BREADS = setOf("roti", "phulka", "phulke", "chapati")
        /** Drinks and sides that no dish name ends in. */
        private val SIDES = setOf("chai", "tea", "coffee", "dahi", "raita", "lassi", "chaach", "doodh", "salad", "papad", "sambar")
        /** "idli sambar chutney" is chutney on the side; "amrood chutney" is one dish. */
        private val DIPPED = setOf("idli", "idli sambar", "sambar", "dosa", "samosa", "pakora", "pakoda", "dhokla")
        private val STAPLES = BREADS + SIDES + setOf("paratha", "chawal", "dal", "sabji", "idli", "chutney", "achar")
        private val PUT_ON = setOf("dala", "dali", "daali", "laga", "me", "mein")
        /** Aloo keema and soya keema have no meat in them. */
        private val NOT_MEAT = setOf("aloo", "gobhi", "soya", "mushroom")
        private val MADE = setOf("thin", "thick", "crust", "regular", "normal", "small", "medium", "large")
        private val BIG = setOf("bada", "badi", "bade", "chota", "choti", "chhota", "chhoti", "big", "small", "large")
        private val TALK = setOf("i", "it", "ate", "had", "was", "were", "is", "has", "have", "my", "just", "today", "khaya", "khayi", "khaye", "piya", "maine")
        private val NUMBER = mapOf(
            "ek" to 1f, "do" to 2f, "teen" to 3f, "char" to 4f, "chaar" to 4f, "paanch" to 5f, "one" to 1f, "two" to 2f, "three" to 3f, "four" to 4f,
            "half" to .5f, "aadha" to .5f, "adha" to .5f, "aadhi" to .5f,
            "dedh" to 1.5f, "ded" to 1.5f, "dhai" to 2.5f, "adhai" to 2.5f, "cheh" to 6f, "chhe" to 6f, "che" to 6f, "saat" to 7f, "aath" to 8f, "ath" to 8f, "nau" to 9f, "das" to 10f,
            "six" to 6f, "seven" to 7f, "eight" to 8f, "nine" to 9f, "ten" to 10f, "eleven" to 11f, "twelve" to 12f, "couple" to 2f, "quarter" to .25f, "dozen" to 12f, "darjan" to 12f,
        )
        private val HINDI = mapOf(
            "एक" to "1", "दो" to "2", "तीन" to "3", "चार" to "4", "पांच" to "5", "पाँच" to "5", "छह" to "6", "छः" to "6", "सात" to "7", "आठ" to "8", "नौ" to "9", "दस" to "10",
            "आधा" to "0.5", "आधी" to "0.5", "डेढ़" to "1.5", "ढाई" to "2.5",
            "और" to ",", "व" to ",", "साथ" to "sath", "में" to "me", "कटोरी" to "katori", "गिलास" to "glass", "प्लेट" to "plate", "कप" to "cup", "चम्मच" to "chammach", "ग्राम" to "g", "किलो" to "kg",
        )
        private val PARTS = mapOf("½" to .5, "¼" to .25, "¾" to .75, "⅓" to .33, "⅔" to .67)
        private val WEIGHT: Map<String?, Pair<String, Float>> = mapOf(
            "g" to ("g" to 1f), "gm" to ("g" to 1f), "gms" to ("g" to 1f), "gram" to ("g" to 1f), "grams" to ("g" to 1f), "kg" to ("g" to 1000f), "oz" to ("g" to 28.35f),
            "ml" to ("ml" to 1f), "l" to ("ml" to 1000f), "ltr" to ("ml" to 1000f), "litre" to ("ml" to 1000f), "liter" to ("ml" to 1000f),
        )
        private val SWEET_ENDS = listOf("_chai", "_coffee", "_shake", "_sharbat")
        private val SWEET_DRINKS = setOf("lassi", "aam_lassi", "thandai", "nimbu_shikanji", "dalia_meetha", "haldi_doodh")
        private val SUGAR = setOf("sugar", "cheeni", "chini", "shakkar")
        private val PIECE: Set<String?> = setOf("piece", "pieces", "pc", "pcs", "tukda", "tukde")
        private val LESS = setOf("bina", "without", "no")
        private val JOINS = setOf("ki", "ka", "ke", "wala", "wali", "wale")
        private val NOT = setOf("nahi", "nahin", "nhi")
        /** Dishes that are never part of another dish's name. */
        private val COMPLETE = setOf(
            "samosa", "jalebi", "gulab jamun", "rasgulla", "vada pav", "pav bhaji", "masala dosa", "dal makhani", "dal fry", "dal tadka", "jeera rice", "naan", "butter naan", "garlic naan",
            "veg biryani", "chicken biryani", "butter chicken", "chicken curry", "mutton curry", "palak paneer", "matar paneer", "shahi paneer", "kadhai paneer", "paneer butter masala", "aloo gobhi",
            "aloo paratha", "paneer paratha", "gobhi paratha", "boondi raita", "masala chai", "masala omelette", "anda bhurji", "poha", "rajma", "chole", "kadhi", "golgappa", "golgappe",
            "chole bhature", "dal chawal", "sarson sag", "sarson ka saag", "makki roti", "makki ki roti", "rajma chawal", "kadhi chawal", "suji halwa", "gajar halwa", "besan ladoo",
        )

        // For [tidy]. The edges of a word are spelled out: \b treats Hindi vowel signs one way on a phone and another on a computer.
        private const val A = """(?<![\p{L}\p{N}_])"""
        private const val Z = """(?![\p{L}\p{N}_])"""
        private const val LETTER = """a-z\u0900-\u097f"""
        private const val DEC = """\d+(?:\.\d+)?"""
        private val NAMED = Regex("""([\p{L}\p{N}_]) +(do pyaza|65)(?![0-9a-z])""")
        private val PART = Regex("""(\d*) *([½¼¾⅓⅔])""")
        private val FRACTION = Regex("""(?:(\d+) +)?$A([1-9])/([2-9])$Z(?!/)""")
        private val COMMA = Regex("""(\d) , (5|25|75)(?= )(?! *,)""")
        private val AND_HALF = Regex("""$A(\d+|one|two|three|four|five) and (?:a )?half$Z""")
        private val DOZEN = Regex("""$A(half|\d+)(?: a)? (?:dozen|darjan)$Z""")
        private val RANGE = Regex("""$A(\d+) ?(?:-|to|se) ?(\d+)$Z(?! *(?:%|/))""")
        private val TWO_WORDS = Regex("""$A(ek|do|teen|char|chaar)[ -](do|teen|char|chaar|paanch)$Z""")
        private val TIMES = Regex("""([$LETTER)]) *(?:[x×*] *($DEC)|\( *[x×]? *($DEC) *\))(?![\d.]*[a-z])""")
        private val TIMES_FIRST = Regex("""$A($DEC) *[x×](?= )""")
        private val DASH = Regex("""([$LETTER]) *- *($DEC)(?= *(?:$|[,;\n+&]))""")
        private val WITH = Regex("""${A}w/ ?""")
        private val LIST = Regex("""(?<=[$LETTER]) *(?:/|\||\.(?= )| - ) *(?=[${LETTER}0-9])""")
        private val TOAST = Regex("""${A}toast (?:with|and|on) peanut butter$Z|${A}peanut butter on toast$Z""")
        private val ADDED_TO = Regex("""${A}(ghee|gur|cheeni|chini|shakkar|namak|makhan|malai|haldi) (?:dal|daal) ke$Z""")
        private val KI_AND = Regex("""${A}ki and (?=roti$Z)""")
        private val LEFTOVER = Regex("""${A}left ?-?overs?$Z""")
        private val INCHES = Regex("""$A\d+(?:\.\d+)? *-?(?:inch|inches)$Z""")
        private val JAM = Regex("""$A(bread|toast)( butter)? jam$Z""")
        private val JAM_AFTER = Regex("""${A}jam (bread|toast)$Z""")
        private val EGGS = Regex("""$A(\d+(?:\.\d+)?|${NUMBER.keys.joinToString("|")}) (?:eggs?|anda|ande|andey) (?:ki |ka |ke )?(?:oml?e?le?t+e?|amlet|bhurji|burji)$Z""")
        private val THEN = Regex(""" (then|phir|bhi|n) """)
        private val UNITS: Set<String?> = (
            "plate plates katori bowl bowls glass glas cup cups piece pieces pcs pc serving servings gilas gillas glasses catori katora katoris chammach " +
                "chamac chamach chamch chamcha chamche chamchi spoon spoons tbsp tsp tablespoon tablespoons teaspoon teaspoons mutthi muthi guccha handful handfuls packet packets peg pegs can scoop scoops tukda tukde"
            ).split(' ').toSet()
        private val DIGITS = Regex("""\d+(\.\d+)?""")
        private val MEASURES = Regex("""\b(bowl|plate|glass|thali|tbsp|tsp|cup|mutthi|scoop|g|ml)\b""")
        private val SIDE = Regex("""\b(ke (saath|sath)|uper|upar)\b""")
        private val SOUNDS = listOf(
            "chh" to "c", "ch" to "c", "ph" to "f", "ee" to "i", "oo" to "u", "ou" to "u", "aa" to "a", "sh" to "s", "th" to "t", "dh" to "d", "kh" to "k",
            "gh" to "g", "bh" to "b", "jh" to "j", "z" to "j", "w" to "v", "q" to "k", "ck" to "k", "x" to "ks", "ai" to "e", "ay" to "e", "ei" to "e", "y" to "i",
        )
        /** How people talk, evened out before the line is cut into foods, in this order. */
        private val READING: List<Pair<Regex, String>> = listOf(
            Regex("""\b(dal|daal) ke\s*(?=$|,)""") to " dala ", // "shakkar dal ke": sugar was added, it isn't dal
            Regex("""\bke (saath|sath)\b""") to " $BESIDE, ",
            Regex("""\b(ke )?(uper|upar)\b""") to " , ",
            Regex("""\S+ (me|mein) (banaya|banayi)\b""") to " ",
            Regex("""\b(with|and|aur|or|plus)\b|[+&;\n]""") to " , ", // "or" is how many people type aur
            Regex("""(\d)([a-z])""") to "$1 $2",
            Regex("""\b(desi|cow|buffalo|gaay? ka|bhains ka|ghar ka) (?=ghee\b)""") to "", // where the ghee came from doesn't change the numbers
            Regex("""\bshakkar (wali|wala) ((ghee )?roti)\b""") to "$2 , shakkar ,",
            Regex("""\broti shakkar (wali|wala)\b""") to "roti , shakkar ,",
            Regex("""(\bchole bhature\b.*?)\b(\d+|do|teen|char) bhature (the|thi|tha)\b""") to "$1", // says what was on the plate
            Regex("""\b((namak|namkeen|dahi) (wala|wale) ghee)\b""") to ", $1",
        )

        /** Lowercase letters and digits. Hindi script stays, accents on Latin letters go. */
        internal fun plain(text: String): String {
            val b = StringBuilder()
            Normalizer.normalize(text.lowercase().replace("'", "").replace("\u2019", ""), Normalizer.Form.NFD).forEach { c ->
                val hindi = c in '\u0900'..'\u097f'
                when {
                    c == '\u093c' -> {}
                    c == '\u0901' -> b.append('\u0902')
                    hindi || c in 'a'..'z' || c in '0'..'9' -> b.append(c)
                    Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> {}
                    else -> b.append(' ')
                }
            }
            return words(b.toString()).joinToString(" ")
        }

        private fun words(s: String): List<String> = s.split(' ', '\t', '\n', '\r', '\u00a0').filter { it.isNotEmpty() }
        private fun ascii(s: String) = s.all { it.code < 128 }
        private fun String.trimOneOf(ends: String) = if (last() in ends) dropLast(1) else this

        /** One form for the many ways people spell a word: panir and paneer, chole and chhole. */
        private fun sound(word: String): String {
            var w = word
            for ((a, b) in SOUNDS) w = w.replace(a, b)
            return buildString { w.forEach { if (isEmpty() || last() != it) append(it) } }
        }
        private fun bones(sound: String) = sound.take(1) + sound.drop(1).filter { it !in VOWELS }

        /** Letters added, dropped, changed or swapped. */
        private fun distance(a: String, b: String): Int {
            var two = IntArray(0)
            var one = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val row = IntArray(b.length + 1)
                row[0] = i
                for (j in 1..b.length) {
                    var v = min(min(one[j] + 1, row[j - 1] + 1), one[j - 1] + if (a[i - 1] != b[j - 1]) 1 else 0)
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = min(v, two[j - 2] + 1)
                    row[j] = v
                }
                two = one; one = row
            }
            return one[b.length]
        }

        private fun alike(a: String, b: String): Double {
            if (a == b) return 1.0
            val longest = max(a.length, b.length)
            return if (min(a.length, b.length) < 0.4 * longest) 0.0 else 1 - distance(a, b).toDouble() / longest
        }

        private fun grams(s: String): Set<String> {
            val t = "^" + s.replace(" ", "") + "$"
            val out = LinkedHashSet<String>()
            for (n in 2..3) for (i in 0..t.length - n) out += t.substring(i, i + n)
            return out
        }
    }
}
