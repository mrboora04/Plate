package com.mrboora.plate.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * What Add food shows for [Annapurna]'s reading of a typed line. She only picks foods: names,
 * calories and servings all come from the food packs on this phone. Nothing typed leaves the phone.
 */
object AnnapurnaFoods {
    /**
     * One food to add. [amount] is what + logs. [ask]: open the amount first (ghee with no amount).
     * [typed]: the amount was typed. [had]: it's the amount this person usually has.
     */
    data class Row(val food: FoodItem, val amount: Float, val label: String, val ask: Boolean = false, val typed: Boolean = false, val had: Boolean = false) {
        /** With no amount typed, a food had before is offered at its usual amount. */
        fun at(usual: UsualAmount): Row = if (typed) this else usual.of(food)?.let { copy(amount = it.amount, label = usual.say(food, it), ask = false, had = true) } ?: this
    }

    enum class Kind {
        /** One food fits. */ SURE,
        /** The one this person picked last time. */ PICKED,
        /** Several fit: ask which. */ CHOOSE,
        /** Not in Plate, but like a plain curry that is. */ LIKE,
        /** Not in the packs; Plate's other foods have it. */ OTHER,
        /** Not in Plate, and there is something to start making it with. */ MAKE,
        /** Not in Plate, and nothing close. */ REQUEST;

        /** The food itself is in Plate, not a stand-in for it. */
        val found: Boolean get() = this != LIKE && this != MAKE && this != REQUEST
    }

    /** [again]: how often each of its foods was already in an earlier line ("2 roti, dal, 1 roti"). */
    data class Line(
        val typed: String, val kind: Kind, val rows: List<Row>, /** For a dish Plate doesn't have: the everyday ones of its kind, to tap. */ val close: List<Row> = emptyList(),
        val again: Map<String, Int> = emptyMap(),
    ) {
        /** Names this line's row, so the same food typed twice is added twice and taken back one by one. */
        fun key(food: FoodItem): String = food.key + (again[food.key]?.let { "#$it" } ?: "")
    }
    data class Reading(val query: String, val lines: List<Line>) {
        /** Some of it isn't in Plate at all. */
        val missing: Boolean get() = lines.any { it.kind == Kind.MAKE || it.kind == Kind.REQUEST }

        /** Foods she knows beside a pizza or a shake ("2 roti, dal, 1 slice pizza"), not what goes in one. */
        val besides: Boolean get() = lines.size > 1 && lines.any { l ->
            l.rows.firstOrNull()?.food?.origin == Sources.PACK && !MixParser.namesPizzaOrShake(l.typed) && !MixParser.isIngredient(l.typed)
        }
    }

    private fun told(lines: List<Line>): List<Line> {
        val seen = HashMap<String, Int>()
        return lines.map { l ->
            val keys = (l.rows + l.close).map { it.food.key }.toSet()
            l.copy(again = keys.filter { it in seen }.associateWith { seen.getValue(it) }).also { keys.forEach { k -> seen[k] = (seen[k] ?: 0) + 1 } }
        }
    }

    /** Several foods [MixParser] read, as the same rows: each with the amount typed, and what Plate doesn't know said. */
    fun of(query: String, d: MixParser.Draft): Reading = Reading(query, told(
        d.items.map { i ->
            val guessed = MixParser.guessed(i)
            // No amount typed: what + adds for that food anywhere else (a tablespoon of peanut butter, not a teaspoon).
            val amount = if (guessed && i.said != "bread" && i.label != "Whey protein" && i.label != "Soy protein") Portions.usual(i.food).second else i.grams / Portions.gramsPerMl(i.food)
            Line(i.said.ifBlank { i.label.lowercase() }, Kind.SURE, listOf(Row(i.food, amount, Yours.said(i.food, amount), typed = !guessed)))
        } + d.unknown.map { Line(MixParser.foodWords(it).ifBlank { it }, Kind.REQUEST, emptyList()) },
    ))

    @Volatile private var model: Annapurna? = null
    private fun model(context: Context): Annapurna = model ?: synchronized(this) {
        model ?: Annapurna { f -> context.assets.open("annapurna/$f").bufferedReader().use { it.readText() } }.also { model = it }
    }

    /** She reads Indian food, so only with India's pack on the phone. */
    fun ready(foods: List<PackFood>): Boolean = foods.any { it.food.brand == Packs.place(Packs.INDIA).name }

    /** Loads the model ahead of the first word typed. */
    suspend fun warm(context: Context) = withContext(Dispatchers.Default) { model(context).let { m -> synchronized(m) { m.meal("dal") } }; Unit }

    /**
     * The foods in [query], from [foods]. [other] looks in the rest of Plate's lists; [plate] is Plate's own
     * reader, which takes a line of everyday foods she doesn't have ("1 banana, 30 g berries, 400 ml milk").
     */
    suspend fun read(
        context: Context, query: String, foods: List<PackFood>, plate: suspend (String) -> MixParser.Draft? = { null }, other: suspend (String) -> List<FoodItem>,
    ): Reading {
        val none = Reading(query, emptyList())
        if (query.trim().length < 3 || !ready(foods)) return none
        var close = emptyList<List<Row>>()
        val (found, rows) = withContext(Dispatchers.Default) {
            val m = model(context)
            val before = picks(context)
            val ids = foods.associateBy { it.id }
            val names by lazy { foods.associateBy { Packs.plain(it.food.name) } }
            fun pack(id: String) = ids[id] ?: m.nameOf(id)?.let { names[Packs.plain(it)] }
            // She keeps notes as she reads, so one line at a time: a fast typist's last one may still be running.
            val found = synchronized(m) {
                ensureActive() // typed on while waiting: nobody needs this one any more
                m.memory = object : Annapurna.Memory { override fun picks(typed: String) = before[typed].orEmpty() }
                m.meal(query)
            }
            close = found.map { f -> f.close.mapNotNull { id -> pack(id)?.let { row(it, f) } }.distinctBy { it.food.key } }
            found to found.map { f -> f.foods.map { id -> pack(id)?.let { row(it, f) } } }
        }
        val (hers, notHers) = found.partition { it.answer != Annapurna.Answer.MISSING }
        val anyWeighed = found.any { it.weight != null }
        if (found.size > 1 && (notHers.isNotEmpty() || anyWeighed) && hers.all { MixParser.knows(it.typed) }) {
            // Weighed everyday foods have always been Plate's to read, also when she knows some of them.
            plate(query)?.takeIf { MixParser.separateFoods(query, it) && if (anyWeighed) it.unknown.size <= notHers.size else it.unknown.size < notHers.size }?.let { return of(query, it) }
        }
        // Her chai has sugar in it, so Plate's reader makes the one without, as one row.
        val cups = found.filter { it.answer == Annapurna.Answer.MISSING && MixParser.unsweetened(it.search) }.mapNotNull { f -> plate(f.search)?.let { cup(f.search, it) }?.let { f to it } }.toMap()
        // None of it is hers, and some is weighed: the normal search reads amounts itself.
        val dry = found.filter { it.weight?.first == "g" }.mapNotNull { f ->
            DryFoods.of(f.typed)?.let { name -> other(name).firstOrNull { it.name == name } }?.let { f to it }
        }.toMap()
        if (hers.isEmpty() && anyWeighed && dry.isEmpty()) return none
        val lines = found.mapIndexed { i, f ->
            val here = rows[i].filterNotNull().distinctBy { it.food.key }
            dry[f]?.let { food -> weighed(food, f)?.let { return@mapIndexed Line(f.typed, Kind.SURE, listOf(it)) } }
            if (kindOf(f) == null || f.typed in PLATES_OWN) plates(f, plate)?.let { return@mapIndexed it }
            val kind = when {
                // The food she's sure of isn't in this pack: normal search has the better answer.
                f.answer != Annapurna.Answer.MISSING && rows[i].firstOrNull() == null -> return none
                // "Is it like chicken curry?" only when Plate has no chicken breast itself.
                f.isItLike && whole(f.typed, other, strict = true).isNotEmpty() -> null
                else -> kindOf(f)
            }
            if (kind != null) return@mapIndexed Line(f.typed, kind, if (kind == Kind.SURE || kind == Kind.LIKE) here.take(1) else here)
            cups[f]?.let { cup ->
                return@mapIndexed Line(f.typed, Kind.SURE, listOf(Row(cup, f.count, "${count(f.count)} ${cup.servingLabel.removePrefix("1 ")}${if (f.count <= 1f) "" else if (cup.servingLabel.endsWith("s")) "es" else "s"}", typed = f.unit != null)))
            }
            val wanted = f.search.ifBlank { f.typed }
            val inside = CONTAINER.find(wanted)?.value
            val asked = CONTAINER.replace(wanted, " ").trim().replace(Regex(" +"), " ").ifBlank { wanted }
            val rest = whole(asked, other, strict = f.isItLike).let { all -> all.firstOrNull { Packs.plain(it.name) == Packs.plain(asked) }?.let(::listOf) ?: all }
                .take(3).map { o -> weighed(o, f) ?: poured(o, f, inside) ?: counted(o, f) ?: Portions.usual(o).let { (label, amount) -> Row(o, amount, label, ask = f.weight != null) } }
            when {
                // Its very name is that food: nothing to ask.
                rest.size == 1 && Packs.plain(rest[0].food.name) == Packs.plain(asked) -> Line(f.typed, Kind.SURE, rest)
                rest.isNotEmpty() -> Line(f.typed, Kind.OTHER, rest)
                f.build.isNotEmpty() -> Line(f.typed, Kind.MAKE, here, close[i])
                else -> Line(f.typed, Kind.REQUEST, emptyList(), close[i])
            }
        }
        return Reading(query, told(lines))
    }

    /**
     * Foods from [other] that match every word of [typed]: "ghiya ke copte" isn't raw gourd. Each word
     * may be under another name in the list (ghiya is gourd), so a word counts when it finds the food too.
     */
    private suspend fun whole(typed: String, other: suspend (String) -> List<FoodItem>, strict: Boolean = false): List<FoodItem> {
        val found = other(typed)
        val words = Spelling.words(Spelling.listedAs(typed) ?: typed)
        // Names with those very words, before near misses: "timbits" aren't tomato tidbits, nor is beer roast beef.
        val exact = found.filter { f -> words.isNotEmpty() && words.all { Spelling.startsWord("${f.brand} ${f.name}".lowercase(), it.removeSuffix("s")) } }
        if (exact.isNotEmpty() || strict) {
            // No chain was named: the plain food before its restaurant versions.
            return exact.sortedBy { it.brand.isNotBlank() && !Spelling.namesChain(Spelling.words(typed), it.brand) }
        }
        if (found.isEmpty() || words.size < 2) return found
        val byWord = HashMap<String, Set<String>>()
        return found.filter { f ->
            Spelling.foundAll(typed, listOf("${f.brand} ${f.name}")) || words.all { w ->
                Spelling.foundAll(w, listOf("${f.brand} ${f.name}")) || f.key in byWord.getOrPut(w) { other(w).mapTo(HashSet()) { it.key } }
            }
        }
    }

    private fun count(n: Float): String = if (n == 0.5f) "½" else if (n % 1f == 0.5f) "${n.toInt()}½" else if (n % 1f == 0f) "${n.toInt()}" else "%.1f".format(java.util.Locale.US, n)

    private fun cup(typed: String, d: MixParser.Draft): FoodItem? {
        if (d.unknown.isNotEmpty() || d.items.isEmpty()) return null
        if (d.template == null && Mix.isShake(typed)) {
            val name = Mix.shakeName(d.items.filter { !it.isBase }.map { it.label })
            return Mix.build("$name without sugar", d.items.map { Mix.Part(it.food, it.grams) }, 1)
        }
        if (d.template !== Templates.CHAI) return null
        val name = if (d.items.any { it.label == "Coffee" }) "Coffee" else "Chai"
        return Mix.build("$name without sugar", d.items.map { Mix.Part(it.food, it.grams) }, 1, d.template.unit)
    }

    /** "200 g paneer bhurji", "2 20 g biscuits": the weight itself. Null for "200 ml" of something that isn't poured. */
    private fun weighed(food: FoodItem, f: Annapurna.Found): Row? {
        val (unit, each) = f.weight ?: return null
        val typed = each * f.count
        val drink = Portions.isDrink(food)
        if (typed <= 0f || food.perItem || unit == "ml" && !drink) return null
        // A drink is logged in ml.
        val amount = if (unit == "g" && drink) typed / Portions.gramsPerMl(food) else typed
        return Row(food, amount, (if (typed % 1f == 0f) "%.0f" else "%.1f").format(java.util.Locale.US, typed) + " " + unit, typed = true)
    }

    private val CONTAINER = Regex("""\b(?:pegs?|shots?|cans?|tins?|bottles?|packets?|glass)\b""")
    /** Everyday foods she only guesses at, which Plate has. */
    private val PLATES_OWN = setOf("protein", "whey", "whey protein", "protein powder", "greek yogurt", "greek yoghurt")

    private fun kindOf(f: Annapurna.Found): Kind? = when {
        f.answer == Annapurna.Answer.MISSING -> null
        f.isItLike -> Kind.LIKE
        f.answer == Annapurna.Answer.CHOOSE -> Kind.CHOOSE
        f.why == Annapurna.PICKED -> Kind.PICKED
        else -> Kind.SURE
    }

    /** One food of the line in Plate's own words, with its amount ("1 scoop protein", "200 g greek yogurt"). */
    private suspend fun plates(f: Annapurna.Found, plate: suspend (String) -> MixParser.Draft?): Line? {
        if (!MixParser.knows(f.typed)) return null
        val amount = f.weight?.let { (unit, each) -> "${each * f.count} $unit" } ?: f.unit?.let { "${f.count} $it" }.orEmpty()
        val d = plate("$amount ${f.typed}".trim()) ?: return null
        val only = d.takeIf { it.template == null && it.unknown.isEmpty() }?.items?.firstOrNull() ?: return null
        return of(f.typed, d.copy(items = listOf(only))).lines.single().copy(typed = f.typed)
    }

    /** "2 pegs of whisky", "1 can coke": that much of a drink. */
    private fun poured(food: FoodItem, f: Annapurna.Found, container: String?): Row? {
        val ml = when ((f.unit?.takeIf { it.isNotBlank() } ?: container)?.removeSuffix("s")) {
            "peg" -> 30f; "shot" -> 45f; "can" -> 355f
            else -> if (f.unit == "" && Portions.isSpirit(food)) 45f else return null // "2 rum": two shots
        }
        if (!Portions.isDrink(food) || food.perItem) return null
        val amount = ml * f.count
        return Row(food, amount, "%.0f ml".format(java.util.Locale.US, amount), typed = true)
    }

    /** "10 almonds" are ten almonds, not ten handfuls. */
    private val NUT_G = mapOf("badam" to 1.2f, "kaju" to 1.6f, "akhrot" to 4f, "moongfali" to 1f, "kishmish" to 0.5f)

    /** "3 eggs" beside her foods: that many, for a food that is counted in pieces. */
    private fun counted(food: FoodItem, f: Annapurna.Found): Row? {
        // "2 busch" are two cans, "2 red wine" two glasses.
        if (f.weight == null && f.unit == "" && f.count <= MOST && !food.perItem && Portions.isDrink(food)) {
            val amount = Portions.usual(food).second * f.count
            return Row(food, amount, Yours.said(food, amount), typed = true)
        }
        if (f.weight != null || f.unit != "" || f.count > MOST || !food.perItem && (food.servingG <= 0f || Portions.countUnit(food) == null)) return null
        val amount = if (food.perItem) f.count else f.count * food.servingG
        return Row(food, amount, Yours.said(food, amount), typed = true)
    }

    private fun row(p: PackFood, f: Annapurna.Found): Row {
        weighed(p.food, f)?.let { return it }
        // Her omelette and bhurji are two eggs each, so three eggs are one and a half, oil and all (nutrition, Jan 2).
        if (f.eggs > 0f) {
            val g = p.food.servingG * f.eggs / 2f
            return Row(p.food, g, "${count(f.eggs)} ${if (f.eggs == 1f) "egg" else "eggs"} · ${"%.0f".format(java.util.Locale.US, g)} g", typed = true)
        }
        if (f.weight != null) return Row(p.food, p.food.servingG, p.serving.ifBlank { p.food.servingLabel }, ask = true)
        NUT_G[p.id]?.takeIf { f.unit != null && (f.unit == "" || f.unit in PIECES) }?.let { each ->
            return Row(p.food, f.count * each, "${count(f.count)} ${p.food.name.lowercase()}", typed = true)
        }
        val n = servings(p.serving, p.servingG, f.count.takeIf { f.unit != null }, f.unit.orEmpty())
        return Row(p.food, p.food.servingG * n, if (n == 1f) p.serving.ifBlank { p.food.servingLabel } else p.amountText(n), ask = f.unit == null && p.id in SPOONED, typed = f.unit != null)
    }

    /** How much is anyone's guess, and it changes the number a lot (nutrition's rule, Dec 27). */
    private val SPOONED = setOf("ghee", "makhan")

    private val PIECES = setOf("piece", "pieces", "pcs", "pc", "tukda", "tukde")
    private val SPOONS = setOf("chammach", "chamac", "chamach", "chamch", "chamcha", "chamche", "chamchi", "spoon", "spoons")
    private val TBSP = setOf("tbsp", "tablespoon", "tablespoons")
    private val TSP = setOf("tsp", "teaspoon", "teaspoons")
    /** Served in something, so a bare number counts servings: "2 dal" is two bowls. */
    private val MEASURED = Regex("""\b(bowl|plate|glass|thali|tbsp|tsp|cup|mutthi|scoop|g|ml)\b""")

    /**
     * Servings of a food served as [serving] ("2 poori", "1 bowl", "2 tbsp") for a typed [count] and
     * its [unit]: 4 poori are two servings, 2 plates of golgappe are two, not two golgappe.
     */
    internal fun servings(serving: String, servingG: Float, count: Float?, unit: String): Float {
        if (count == null || count <= 0f) return 1f
        val per = serving.substringBefore(' ').toFloatOrNull()?.takeIf { it > 0f } ?: 1f
        val measured = MEASURED.containsMatchIn(serving)
        val spoon = when { "tbsp" in serving -> 15f; "tsp" in serving -> 5f; else -> 0f }
        val typedSpoon = when (unit) { in TBSP -> 15f; in TSP -> 5f; in SPOONS -> if (spoon > 0f) spoon else 15f; else -> 0f }
        val n = when {
            typedSpoon > 0f && spoon > 0f -> count * typedSpoon / (per * spoon)
            typedSpoon > 0f && servingG > 0f -> count * typedSpoon / servingG
            !measured && (unit.isEmpty() || unit in PIECES) -> count / per
            else -> count
        }
        // "Chicken 65" is a name, not 65 plates.
        return if (n > MOST) 1f else n
    }
    private const val MOST = 20f

    // ---- What this person picked before ----------------------------------------------------------

    private const val PREFS = "plate_annapurna"
    private const val PICKS = "picks"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Typed words to the food ids picked for them and how often, latest last. Only on this phone. */
    internal fun picks(context: Context): Map<String, Map<String, Int>> = runCatching {
        val all = JSONObject(prefs(context).getString(PICKS, null) ?: "{}")
        all.keys().asSequence().associateWith { typed ->
            val a = all.getJSONArray(typed)
            (0 until a.length()).associate { i -> a.getJSONArray(i).let { it.getString(0) to it.getInt(1) } }
        }
    }.getOrDefault(emptyMap())

    private fun save(context: Context, picks: Map<String, Map<String, Int>>) {
        val all = JSONObject()
        picks.forEach { (typed, foods) ->
            all.put(typed, org.json.JSONArray().apply { foods.forEach { (id, n) -> put(org.json.JSONArray().put(id).put(n)) } })
        }
        prefs(context).edit().putString(PICKS, all.toString()).apply()
    }

    /** Next time [typed] offers [food] first. */
    fun learn(context: Context, typed: String, food: FoodItem) {
        val id = Packs.find(food.key)?.id ?: return
        val key = Annapurna.plain(typed).ifEmpty { return }
        val all = picks(context)
        val had = all[key].orEmpty()
        save(context, all + (key to (had - id) + (id to (had[id] ?: 0) + 1)))
    }

    /** One pick taken back with its ✓. */
    fun unlearn(context: Context, typed: String, food: FoodItem) {
        val id = Packs.find(food.key)?.id ?: return
        val key = Annapurna.plain(typed)
        val all = picks(context)
        val had = all[key] ?: return
        val left = (had[id] ?: return) - 1
        val now = if (left > 0) had + (id to left) else had - id
        save(context, if (now.isEmpty()) all - key else all + (key to now))
    }

    fun forget(context: Context, typed: String) = save(context, picks(context) - Annapurna.plain(typed))
}
