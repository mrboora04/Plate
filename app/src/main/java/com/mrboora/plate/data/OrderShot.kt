package com.mrboora.plate.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

/**
 * "Log an order from a screenshot" (board OrderShot, Boora's OK Dec 25): turns the words on an order
 * screenshot or a bill into the chain, its items and when it was ordered. An item gets numbers only
 * when the chain's menu in Plate clearly has it; prices, addresses and cards are never kept.
 */
object OrderShot {
    /** One line of text and where it sat on the picture. */
    data class Line(val text: String, val left: Int, val top: Int, val bottom: Int) {
        val middle get() = (top + bottom) / 2
    }

    /** [food] is null when the menu doesn't have it. [sizeGuessed]: the order didn't say the size, so this is the usual one. */
    data class Row(val said: String, val food: FoodItem?, val qty: Int, val sizeGuessed: Boolean = false)

    /** [at] is null when the picture showed no time. */
    data class Order(val chain: String?, val rows: List<Row>, val at: LocalDateTime?, val bill: Boolean = false, val read: LocalDateTime = LocalDateTime.now()) {
        /** When it is logged: the order's own time, else when it was shared. */
        fun time(): LocalDateTime = at ?: read
    }

    /** The menu as sold in the person's country: another country's row has other sizes and numbers. */
    fun menu(foods: List<FoodItem>, country: String): List<FoodItem> = foods.filter { country in it.countries }.ifEmpty { foods }

    fun read(lines: List<Line>, menus: Map<String, List<FoodItem>>, bill: Boolean = false, now: LocalDateTime = LocalDateTime.now()): Order {
        val rows = join(lines)
        val chain = chain(rows, menus.keys)
        return Order(chain, items(rows, chain, menus[chain].orEmpty()), time(rows, now), bill, now)
    }

    /** Text on the same height is one row: a bill prints the count, the name and the price apart. */
    fun join(lines: List<Line>): List<String> {
        val out = ArrayList<MutableList<Line>>()
        for (l in lines.filter { it.text.isNotBlank() }.sortedBy { it.middle }) {
            val row = out.lastOrNull()
            val near = row?.let { r -> kotlin.math.abs(r.map { it.middle }.average() - l.middle) < 0.5 * minOf(l.bottom - l.top, r.minOf { it.bottom - it.top }) } == true
            if (near) row!!.add(l) else out.add(mutableListOf(l))
        }
        return out.map { r -> r.sortedBy { it.left }.joinToString(" ") { it.text.trim() } }
    }

    // ---- Which chain

    /** In the menu file, but not places to order from. */
    private val NOT_CHAINS = setOf(RestaurantFoods.BOWL_DISHES, Sources.PLATE_LIST, "Ingredients", "Verka")
    private val SHORT = mapOf("dq" to "Dairy Queen", "tims" to "Tim Hortons", "bk" to "Burger King")

    private fun squash(s: String) = plain(s).replace(Regex("[^a-z0-9]"), "")

    private fun chain(rows: List<String>, chains: Set<String>): String? {
        val known = (chains - NOT_CHAINS).sortedByDescending { it.length }
        for (row in rows) {
            val all = squash(row)
            val words = plain(row).split(Regex("[^a-z0-9&]+"))
            known.firstOrNull { c ->
                val key = squash(c)
                if (key.length >= 5) key in all
                else c.lowercase() in words || Regex("(?<![a-z])" + c.lowercase().map { Regex.escape(it.toString()) }.joinToString("\\s*") + "(?![a-z])").containsMatchIn(plain(row))
            }?.let { return it }
            words.firstNotNullOfOrNull { SHORT[it] }?.takeIf { it in chains }?.let { return it }
        }
        return null
    }

    // ---- When

    private val CLOCK12 = Regex("""(?<!\d)(1[0-2]|0?[1-9]):([0-5]\d)(?::[0-5]\d)?\s*([ap])\.?\s*m\b""")
    private val CLOCK24 = Regex("""(?<![\d:])([01]?\d|2[0-3]):([0-5]\d)(?::[0-5]\d)?(?!\d)""")
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    /** Whole words only: "2 Decaf" is not December 2. */
    private const val MONTH = "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
    private val MONTH_DAY = Regex("""\b$MONTH\b\.?\s+(\d{1,2})(?!\d|:)(?:st|nd|rd|th)?(?:,?\s*(20\d\d))?""")
    private val DAY_MONTH = Regex("""\b(\d{1,2})\s+$MONTH\b\.?(?:,?\s*(20\d\d))?""")
    private val ISO = Regex("""\b(20\d\d)[-/](\d{1,2})[-/](\d{1,2})\b""")
    private val SLASHED = Regex("""\b(\d{1,2})[-/](\d{1,2})[-/](20\d\d|\d\d)\b""")

    private fun time(rows: List<String>, now: LocalDateTime): LocalDateTime? {
        // The first row of a screenshot is the phone's own clock.
        val low = rows.drop(1).map(::plain) + rows.take(1).map(::plain).filter { date(it, now.toLocalDate()) != null }
        fun at(row: String): LocalTime? = CLOCK12.find(row)?.destructured?.let { (h, m, half) -> LocalTime.of(h.toInt() % 12 + if (half == "p") 12 else 0, m.toInt()) }
            ?: CLOCK24.find(row)?.destructured?.let { (h, m) -> LocalTime.of(h.toInt(), m.toInt()) }
        val timed = low.mapNotNull { r -> at(r)?.let { r to it } }
        val (row, clock) = timed.firstOrNull { date(it.first, now.toLocalDate()) != null }
            ?: timed.firstOrNull { ORDERED.containsMatchIn(it.first) } ?: timed.firstOrNull() ?: return null
        val day = date(row, now.toLocalDate()) ?: low.firstNotNullOfOrNull { date(it, now.toLocalDate()) }
        if (day != null) return day.atTime(clock).takeIf { !it.isAfter(now.plusMinutes(5)) }
        // Only a clock: today, or last night when that hour hasn't come yet.
        val today = now.toLocalDate().atTime(clock)
        return if (today.isAfter(now.plusMinutes(5))) today.minusDays(1) else today
    }

    private val ORDERED = Regex("""\b(order|ordered|placed|paid|delivered|completed|picked)\b""")

    private fun date(row: String, today: LocalDate): LocalDate? {
        fun of(y: Int?, m: Int, d: Int): LocalDate? = runCatching { LocalDate.of(y ?: today.year, m, d) }.getOrNull()
            ?.let { if (y == null && it.isAfter(today)) it.minusYears(1) else it }?.takeIf { !it.isAfter(today) }
        if (Regex("""\byesterday\b""").containsMatchIn(row)) return today.minusDays(1)
        if (Regex("""\btoday\b""").containsMatchIn(row)) return today
        MONTH_DAY.find(row)?.destructured?.let { (m, d, y) -> of(y.toIntOrNull(), MONTHS.indexOf(m.take(3)) + 1, d.toInt())?.let { return it } }
        DAY_MONTH.find(row)?.destructured?.let { (d, m, y) -> of(y.toIntOrNull(), MONTHS.indexOf(m.take(3)) + 1, d.toInt())?.let { return it } }
        ISO.find(row)?.destructured?.let { (y, m, d) -> of(y.toInt(), m.toInt(), d.toInt())?.let { return it } }
        SLASHED.find(row)?.destructured?.let { (a, b, y) ->
            val year = y.toInt().let { if (it < 100) 2000 + it else it }
            // 03/04 can be read two ways: use it only when one of them is in the future.
            return listOfNotNull(of(year, a.toInt(), b.toInt()), of(year, b.toInt(), a.toInt())).distinct().singleOrNull()
        }
        return null
    }

    // ---- What

    private val PRICE = Regex("""\s*[-+]?\s*(?:ca|cad)?\s*\$?\s*\d{1,4}[.,]\d{2}\s*[a-z]?\s*$""", RegexOption.IGNORE_CASE)
    private val DOLLARS = Regex("""\s*[-+]?\s*(?:ca)?\$\s*\d{1,4}(?:[.,]\d{1,2})?\s*$""", RegexOption.IGNORE_CASE)
    /** "[480.0 Cals]", "(230-340 Cal)": printed after the name, not part of it. */
    private val CALORIES = Regex("""\s*[\[({|]?\s*\d[\d.,]*\s*(?:[-–]\s*\d[\d.,]*\s*)?k?cal(?:orie)?s?\b\.?\s*[\])}|]?""", RegexOption.IGNORE_CASE)
    private val COUNT_X = Regex("""^\s*(?:qty:?\s*)?(\d{1,2})\s*[x×*]\s+|^\s*[x×]\s*(\d{1,2})\s+|\s+[x×]\s*(\d{1,2})\s*$""", RegexOption.IGNORE_CASE)
    private val COUNT = Regex("""^\s*(\d{1,2})\s+(?=\S)""")
    /** Rows of money, delivery and payment, never food. */
    private val NOT_FOOD = Regex(
        """\b(sub\s?-?total|total|tax|taxes|hst|gst|pst|qst|tip|gratuity|fees?|delivery|delivered|courier|dasher|driver|service|discount|promo(tion)?|savings?|saved|visa|mastercard|amex|debit|credits?|cash|change|payment|paid|charged?|balance|refund(ed)?|rewards?|points|rounding|due|approved|auth|receipt|invoice|items?|order|table|server|cashier|tel|phone|bag|tvq|tps|tvh)\b""",
    )
    /** Never shown, even when the row looks like an item. */
    private val ADDRESS = Regex("""\b(st|street|ave|avenue|rd|road|blvd|boulevard|hwy|highway|cres|crescent|unit|apt|suite|parkway|pkwy|drive|lane|court)\b|\b(dr|ln|crt|pl)\.?$|\b[a-z]\d[a-z]\s?\d[a-z]\d\b|\d{3}[-. ]\d{3}[-. ]?\d{4}|[*x•.]{2,}\s*\d{4}\b|@|www|\.c(om|a)\b""")

    private class Read(val said: String, val qty: Int, val hit: Hit?) { val more = ArrayList<String>() }

    private fun items(rows: List<String>, chain: String?, menu: List<FoodItem>): List<Row> {
        val names = menu.map { Name(it) }
        val out = ArrayList<Read>()
        var last: Read? = null
        for (raw in rows) {
            if (chain != null && squash(raw) == squash(chain)) { last = null; continue }
            // A bill can print the price of one and of all.
            var text = CALORIES.replace(raw.trim(), "").trim()
            val whole0 = text.length
            repeat(2) { text = DOLLARS.replace(PRICE.replace(text, ""), "").trim() }
            val priced = text.length < whole0
            if (text.none { it.isLetter() } || ADDRESS.containsMatchIn(plain(text))) { last = null; continue }
            val x = COUNT_X.find(text)
            val bare = if (x == null) COUNT.find(text) else null
            val counted = (x?.let { m -> m.groupValues.drop(1).first { it.isNotEmpty() } } ?: bare?.groupValues?.get(1))?.toInt()?.takeIf { it in 1..20 }
            val rest = (x?.let { text.removeRange(it.range) } ?: bare?.let { text.removeRange(it.range) } ?: text).trim().trim('-', '•', '·', '*', ':').trim()
            // "10 Chicken McNuggets" is one box of ten when the menu has it.
            val whole = if (bare != null) match(text, names)?.takeIf { !it.guessed } else null
            val hit = whole ?: match(rest, names)
            val qty = if (whole != null || counted == null) 1 else counted
            val name = if (whole != null) text else rest
            val item = if (counted != null) x != null || priced || hit != null else priced
            val addOn = hit == null && (rest.startsWith("+") || Regex("""^(no|add|extra|without|sub)\b""").containsMatchIn(plain(rest)))
            when {
                hit == null && NOT_FOOD.containsMatchIn(plain(text)) -> last = null
                item && !addOn && plain(rest).count { it in 'a'..'z' } >= 3 -> last = Read(name, qty, hit).also { out += it }
                // A line under an item: the rest of its name, its size, or what's in the meal.
                else -> last?.more?.add(rest)
            }
        }
        return out.flatMap { r -> finish(r, names) }
    }

    private fun finish(r: Read, names: List<Name>): List<Row> {
        var hit = r.hit
        val said = r.said
        // Its size, or the end of a long name, is on the next lines.
        val tries = r.more.take(6).map { "${r.said} $it" } + if (r.more.size > 1) listOf("${r.said} ${r.more[0]} ${r.more[1]}") else emptyList()
        val better = tries.mapNotNull { match(it, names) }
        val sized = r.more.any { m -> words(m).let { w -> w.isNotEmpty() && w.all { it in SIZES } } }
        if (hit == null || hit.guessed || sized) hit = better.firstOrNull { !it.guessed } ?: hit ?: better.firstOrNull()
        if (hit != null) return listOf(Row(said, hit.food, r.qty, hit.guessed))
        // A meal Plate has no numbers for, with its parts listed under it: count the parts. Anything else that
        // wasn't found stays on the list as not counted: a sub must not turn into its mayonnaise (Dec 29 audit).
        val parts = r.more.mapNotNull { m -> match(m.removePrefix("1 "), names)?.let { Row(m, it.food, r.qty, it.guessed) } }
        val meal = words(said).any { it == "combo" }
        return if (meal && parts.isNotEmpty()) parts else listOf(Row(said, null, r.qty)) + parts
    }

    // ---- Matching a name to the menu

    internal class Hit(val food: FoodItem, val guessed: Boolean)

    private class Name(val food: FoodItem) {
        val words = words(food.name); val joined = words(food.name, false).sorted().joinToString("")
        /** One of what's ordered many at a time: "Onion Ring", 1 ring. */
        val onePiece = Regex("""1 ([a-z]+)""").matchEntire(food.servingLabel.substringBefore(',').trim().lowercase())?.groupValues?.get(1)?.let { plain(food.name).endsWith(it) } == true
    }

    private val SIZES = setOf("small", "medium", "large", "xlarge", "tall", "grande", "venti", "trenta", "footlong", "6inch", "short", "regular")
    /** The size most people mean, when the order doesn't say. */
    private val USUAL = listOf("regular", "medium", "grande", "6inch", "small", "large")
    private val SAY = mapOf("med" to "medium", "md" to "medium", "sm" to "small", "sml" to "small", "lg" to "large", "lrg" to "large", "xl" to "xlarge", "meal" to "combo", "pieces" to "pc", "piece" to "pc", "pcs" to "pc", "pce" to "pc")
    private val FILL = setOf("the", "world", "famous", "a", "an", "and", "n", "with", "w", "of", "pc", "sandwich", "burger", "sandwiches", "burgers", "sub", "subs")

    private fun plain(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.US)

    private fun words(name: String, short: Boolean = true): List<String> {
        val t = plain(name).replace(Regex("['’`®™]"), "")
            .replace(Regex("""\b(?:[a-z]\.){2,}""")) { it.value.replace(".", "") } // B.M.T.
            .replace(Regex("""\b(6|six)[- ]?(inch|in|")(?![a-z])"""), " 6inch ").replace(Regex("""\b(foot[- ]?long|12[- ]?(inch|in|"))(?![a-z])"""), " footlong ")
            .replace(Regex("""\b(x|extra)[- ]large\b"""), " xlarge ").replace(Regex("""(\d)(pcs?|pieces?)\b"""), "$1 pc")
        val all = t.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.map { SAY[it] ?: it }.filter { !short || it !in FILL }.map { if (it.length > 3 && it.endsWith("s") && !it.endsWith("ss")) it.dropLast(1) else it }
        return if (short) all else all.filter { it !in setOf("the", "and", "n", "with", "pc") }
    }

    private fun same(a: String, b: String) = a == b || (a.length >= 5 && b.length >= 5 && a.none(Char::isDigit) && Spelling.distance(a, b) <= 1)

    /**
     * The menu item with exactly these words. Only its size or count may be missing from [said]: anything
     * else that differs ("Spicy", "Combo") is another food, and a wrong number is worse than none.
     */
    private fun match(said: String, menu: List<Name>): Hit? {
        val want = words(said)
        if (want.isEmpty()) return null
        val joined = words(said, false).sorted().joinToString("")
        val inOrder = squash(said)
        class Found(val name: Name, val missing: List<String>, val exact: Int, val piece: Boolean = false)
        val many = plain(said).trim().endsWith("s")
        val found = menu.mapNotNull { n ->
            if (n.joined == joined || squash(n.food.name) == inOrder) return@mapNotNull Found(n, emptyList(), 100, piece = many && n.onePiece)
            val left = n.words.toMutableList()
            var exact = 0
            for (w in want) {
                val i = left.indexOf(w).takeIf { it >= 0 }?.also { exact++ } ?: left.indexOfFirst { same(it, w) }
                if (i < 0) return@mapNotNull null
                left.removeAt(i)
            }
            if (left.all { it in SIZES || it.all(Char::isDigit) } && left.size < n.words.size) Found(n, left, exact) else null
        }
        if (found.isEmpty()) return null
        val order = found.any { !it.piece && it.missing.isNotEmpty() && it.missing.all { w -> w in SIZES } }
        val best = found.minWith(
            // "Onion Rings" is an order of them, not the menu's single ring, when there's an order to pick.
            compareBy<Found> { order && it.piece }.thenBy { it.missing.size }.thenByDescending { it.exact }
                .thenBy { f -> f.missing.minOfOrNull { USUAL.indexOf(it).let { i -> if (i < 0) 9 else i } } ?: 0 },
        )
        return Hit(best.name.food, best.missing.isNotEmpty())
    }
}
