package com.mrboora.plate.data

import android.content.Context
import android.net.ConnectivityManager
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mrboora.plate.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.Normalizer
import java.util.concurrent.TimeUnit

/** One food of a place's pack. [food] is what gets logged; the rest is how people there know it. */
data class PackFood(
    val id: String,
    val food: FoodItem,
    val hindi: String,
    val english: String,
    /** Local names and spellings, only for finding it. */
    val names: List<String>,
    /** "1 bowl": the number and the word, so amounts can be counted in the food's own serving. */
    val serving: String,
    val servingG: Float,
    val drink: Boolean,
    /** Goes on these foods instead of being eaten alone (ghee on a roti). */
    val addTo: Set<String> = emptySet(),
    /** Where the numbers come from: "lab", "label", "health_canada", or a usual recipe. */
    val from: String = "",
    /** Whose numbers need a credit line: "cofid" for the UK list behind paneer. See [Sources.credit]. */
    val credit: String = "",
    /** "dal", "bread", "sweet": the list it was collected in. */
    val category: String = "",
    /** The "Foods I don't eat" tags its recipe meets, none of them being an empty set. Null: not known. */
    val has: Set<String>? = null,
) {
    val isAddOn: Boolean get() = addTo.isNotEmpty()

    // Worked out once: every key typed looks through all of a pack.
    internal val plainEnglish by lazy { Packs.plain(english) }
    /** The English name is listed among the names too ("buffalo milk"): it isn't what people there call it. */
    internal val plainOwn by lazy {
        val e = plainEnglish.split(' ')
        (listOf(food.name, hindi) + names).map(Packs::plain).filter { n -> ' ' !in n || !e.containsAll(n.split(' ')) }.distinct()
    }
    internal val plainName by lazy { Packs.plain(food.name) }
    internal val plainAll by lazy { plainOwn + plainEnglish }

    /** "½ bowl", "1½ bowls", "3 rotis", "12 pieces" for [servings] of it. */
    fun amountText(servings: Float): String {
        val n = serving.substringBefore(' ').toFloatOrNull() ?: return serving
        val unit = serving.substringAfter(' ')
        val q = n * servings
        val word = when {
            q <= 1f || n != 1f || unit in UNCOUNTED -> unit
            unit.endsWith("s") -> unit + "es"
            else -> unit + "s"
        }
        val whole = q.toInt()
        val part = PARTS.minBy { kotlin.math.abs(it.first - (q - whole)) }.takeIf { kotlin.math.abs(it.first - (q - whole)) < 0.02f }
        return when {
            part == null -> "%.1f".format(java.util.Locale.US, q)
            part.first == 1f -> "${whole + 1}"
            whole == 0 && part.second.isNotEmpty() -> part.second
            else -> "$whole${part.second}"
        } + " " + word
    }

    private companion object {
        val UNCOUNTED = setOf("tsp", "tbsp", "medium")
        val PARTS = listOf(0f to "", 0.25f to "¼", 0.33f to "⅓", 0.5f to "½", 0.67f to "⅔", 0.75f to "¾", 1f to "")
    }
}

/**
 * Food packs: a place's own foods, downloaded when the person picks the place (board "Food packs",
 * Boora's OK Dec 22). The files live in the repository's packs/ folder, on the branch this build gets
 * its updates from, so new foods arrive without an app update. What's on the phone keeps working
 * offline, and a bad or half download never replaces it.
 */
object Packs {
    /** A place that has a pack. [sample] is for its tile, before anything is downloaded. */
    data class Place(val id: String, val name: String, val country: String, val sample: String)

    /** The whole country's foods. A state's own come first, and win where both have a food. */
    const val INDIA = "IN"
    val places = listOf(
        Place("IN-HR", "Haryana", "IN", "Bajre ki roti, saag, churma and 32 more"),
        Place(INDIA, "India", "IN", "Dal, sabji, dosa, biryani and more"),
    )
    fun place(id: String) = places.first { it.id == id }

    enum class Status { OFF, GETTING, WAITING, READY }

    data class State(
        val status: Map<String, Status> = emptyMap(),
        val foods: List<PackFood> = emptyList(),
        /** Arrived since the app was opened: say so once. */
        val arrived: Set<String> = emptySet(),
        /** Canadian menus and beers: Canada is one of the person's countries. */
        val canada: Boolean = true,
        /** US menus: the United States is one of them. */
        val us: Boolean = false,
        /** Places the last manifest had something for: a pack that isn't out yet isn't offered. */
        val offered: Set<String> = setOf("IN-HR"),
    ) {
        val chosen: List<Place> get() = places.filter { (status[it.id] ?: Status.OFF) != Status.OFF }
        val waiting: Place? get() = places.firstOrNull { status[it.id] == Status.GETTING || status[it.id] == Status.WAITING }

        /** "Getting Haryana foods…", and that they're here; null when there's nothing to say. */
        val line: String? get() = waiting?.let {
            if (status[it.id] == Status.GETTING) "Getting ${it.name} foods…" else "${it.name} foods will arrive when you're online."
        } ?: places.firstOrNull { it.id in arrived }?.let { "${it.name} foods are ready" }

        /** Profile's row: "Canada, India (Haryana)", the person's countries and the states added under them. */
        fun summary(own: String, extra: String): String = listOf(own, extra).filter { it in Country.ADDABLE }.distinct().joinToString(", ") { code ->
            val states = chosen.filter { it.country == code && it.id != code }.joinToString(", ") { it.name }
            Country.name(code) + if (states.isEmpty()) "" else " ($states)"
        }.ifEmpty { "No places added" }
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private const val PREFS = "plate_packs"
    private const val CHOSEN = "chosen"
    private const val ASKED = "asked"
    /** The old "Canada" switch, read once by [tidy]. */
    private const val CANADA = "canada"
    private const val TIDIED = "tidied"
    private const val OFFERED = "offered"
    /** Taken out by hand, so a state doesn't bring it back. */
    private const val TAKEN_OUT = "taken_out"
    private const val WORK = "packs"
    private val BASE get() = "https://raw.githubusercontent.com/mrboora04/Plate/${BuildConfig.UPDATE_BRANCH}/packs/"

    /** One download at a time. */
    private val busy = Mutex()

    /** Reads one file under packs/. Throws when it can't. Swapped in tests. */
    internal var fetch: (String) -> ByteArray = ::download

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun chosen(context: Context): Set<String> =
        prefs(context).getStringSet(CHOSEN, emptySet()).orEmpty().filter { id -> places.any { it.id == id } }.toSet()

    private fun takenOut(context: Context): Set<String> = prefs(context).getStringSet(TAKEN_OUT, emptySet()).orEmpty().toSet()
    private fun offered(context: Context): Set<String> = prefs(context).getStringSet(OFFERED, null) ?: setOf("IN-HR")

    /** Reads what's on the phone. Call when the app opens; [sync] then gets what's missing. */
    fun load(context: Context) {
        val chosen = chosen(context)
        val on = places.map { it.id }.filter { it in chosen }
        val foods = on.associateWith { read(context, it) }
        val countries = setOf(Country.get(context), Country.extra(context))
        _state.update { was ->
            State(
                on.associateWith { if (foods[it] != null) Status.READY else if (online(context)) Status.GETTING else Status.WAITING },
                onlyOnce(on.map { foods[it].orEmpty() }), was.arrived.intersect(on.toSet()), Country.CA in countries, Country.US in countries, offered(context),
            )
        }
    }

    /** Each food once: the first pack with an id or a name keeps it, so the state's kadhi hides the country's. */
    internal fun onlyOnce(packs: List<List<PackFood>>): List<PackFood> {
        val ids = HashSet<String>(); val names = HashSet<String>()
        // Nutrition's pick: India's buffalo milk replaces Haryana's older one.
        val better = packs.any { p -> p.any { it.id == "bhains_ka_doodh" } }
        return packs.map { p -> if (better) p.filter { it.id != "bhains_doodh" } else p }.flatMap { pack ->
            val new = pack.filter { it.id !in ids && plain(it.food.name) !in names }
            pack.forEach { ids += it.id; names += plain(it.food.name) }
            new
        }
    }

    /** The first open in India asks which foods are yours, once. */
    fun shouldAsk(context: Context, country: String): Boolean =
        !prefs(context).getBoolean(ASKED, false) && chosen(context).isEmpty() && places.any { it.country == country }

    fun asked(context: Context) = prefs(context).edit().putBoolean(ASKED, true).apply()

    /**
     * Adds a place. [sync] downloads it; the queued work does it later when the phone is offline.
     * With none of its country's places on, it's a fresh start: the whole country comes along again,
     * also when it was taken out before (2.16.17 test: Haryana came back alone, so Annapurna stayed silent).
     */
    fun add(context: Context, id: String) {
        val had = chosen(context)
        val country = place(id).country
        val back = if (had.none { place(it).country == country }) setOf(id, country) else setOf(id)
        prefs(context).edit().putStringSet(CHOSEN, had + id).putStringSet(TAKEN_OUT, takenOut(context) - back).putBoolean(ASKED, true).apply()
        load(context)
    }

    /** Takes a place's foods out of search. What's in the diary stays as it was logged. */
    fun remove(context: Context, id: String) {
        prefs(context).edit().putStringSet(CHOSEN, chosen(context) - id).putStringSet(TAKEN_OUT, takenOut(context) + id).apply()
        folder(context, id).deleteRecursively()
        load(context)
    }

    /**
     * Once, when countries replaced the "Canada" switch (board ProfileTidy): what was on stays on as
     * a country. A state's foods bring India, a phone from somewhere else gets Canada as before, and
     * India added with its foods off has them turned on.
     */
    fun tidy(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(TIDIED, false)) return
        p.edit().putBoolean(TIDIED, true).apply()
        val own = Country.get(context)
        fun has(code: String) = code == own || code == Country.extra(context)
        val chosen = chosen(context)
        if (chosen.isNotEmpty() && !has(INDIA) && Country.extra(context).isEmpty()) Country.setExtra(context, INDIA)
        val canadaWasOn = if (p.contains(CANADA)) p.getBoolean(CANADA, true) else own !in Country.ADDABLE
        if (canadaWasOn && !has(Country.CA) && Country.extra(context).isEmpty()) Country.setExtra(context, Country.CA)
        // In India the first open asks first; its answer brings the foods.
        if (has(INDIA) && INDIA !in chosen && (own != INDIA || p.getBoolean(ASKED, false))) add(context, INDIA)
    }

    fun seen() = _state.update { it.copy(arrived = emptySet()) }

    /** Downloads chosen packs that are missing or have a newer version. True when nothing is left to get. */
    suspend fun sync(context: Context): Boolean = withContext(Dispatchers.IO) {
        busy.withLock {
            if (chosen(context).isEmpty()) return@withLock true
            val done = runCatching {
                val packs = JSONObject(fetch("manifest.json").decodeToString()).getJSONArray("packs").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
                val ready = packs.filter { it.getInt("minApp") <= BuildConfig.VERSION_CODE }.map { it.getString("id") }.toSet()
                // A state's foods come with the whole country's, also for someone who picked the state before those were out.
                val had = chosen(context)
                val country = had.map { place(it).country }.filter { c -> c in ready && c !in takenOut(context) && places.any { it.id == c } }
                prefs(context).edit().putStringSet(OFFERED, ready).putStringSet(CHOSEN, had + country).apply()
                val want = had + country
                packs.filter { it.getString("id") in want }.map { p ->
                    p.getInt("minApp") > BuildConfig.VERSION_CODE || p.getInt("version") <= version(context, p.getString("id")) ||
                        runCatching { install(context, p) }.getOrDefault(false)
                }.all { it }
            }.getOrDefault(false)
            val before = _state.value.waiting
            load(context)
            if (before != null && _state.value.status[before.id] == Status.READY) _state.update { it.copy(arrived = it.arrived + before.id) }
            done
        }
    }

    /** Tries again by itself when the phone is online, even with Plate closed. */
    fun later(context: Context) {
        val work = OneTimeWorkRequestBuilder<Worker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, work)
    }

    class Worker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result = if (sync(applicationContext)) Result.success() else Result.retry()
    }

    fun find(key: String): PackFood? = _state.value.foods.firstOrNull { it.food.key == key }

    /** What can go on [food]: ghee on a roti, dal or khichdi. */
    fun addOnFor(food: PackFood): PackFood? =
        // One at a time: the one that changes the number most, so ghee before pickle.
        _state.value.foods.filter { food.id in it.addTo }.maxByOrNull { it.food.kcal100 }

    /** Foods with every typed word in their names, best first. The [first] ones have it in a name people there use. */
    data class Hits(val foods: List<FoodItem>, val first: Int)

    /** A built-in Indian dish with the same name as your place's food goes, so it isn't listed twice (Dec 22 test: saag). */
    fun withoutTwins(rest: List<FoodItem>, mine: List<FoodItem>): List<FoodItem> {
        val names = mine.map { plain(it.name) }.toSet()
        return rest.filterNot { it.brand == RestaurantFoods.BOWL_DISHES && plain(it.name) in names }
    }

    /**
     * The everyday food whose whole name was typed goes first: "banana" is Banana, before India's Kela
     * (Banana in English) and a restaurant's banana. Unless your place's own food has that very name.
     */
    fun plainFirst(query: String, mine: List<FoodItem>, all: List<FoodItem>): List<FoodItem> {
        val q = plain(query)
        if (mine.any { plain(it.name) == q }) return all
        val food = all.firstOrNull { it.brand.isBlank() && plain(it.name) == q } ?: return all
        return listOf(food) + all.filter { it !== food }
    }

    /** [abroad]: outside India, the whole country's foods come after the common ones, unless that's the very name typed. */
    fun search(query: String, abroad: Boolean = false): Hits {
        val q = plain(query)
        val words = q.split(' ').filter { it.isNotEmpty() }
        if (q.length < 2) return Hits(emptyList(), 0)
        /** How well one name fits, best 0. A dish is named by its last word: "jeera rice" is rice, "rice pudding" isn't. */
        fun fit(n: String): Int? = when {
            n == q -> 0
            n.endsWith(" $q") -> 1
            n.split(' ').containsAll(words) -> 2
            has(n, words) -> 3
            else -> null
        }
        class Hit(val food: PackFood, val rank: Int, val length: Int, englishOnly: Boolean = false) {
            // "milk" in Canada: buffalo milk only has it in English, so the everyday milks stay above it.
            val top = rank <= 2 && (!abroad || rank <= 0 || (food.food.brand != place(INDIA).name && !englishOnly))
        }
        val ranked = _state.value.foods.mapNotNull { f ->
            // Its own name before a name it shares: "lapsi" is lapsi first, then the sweet dalia some call that.
            if (f.plainName == q) return@mapNotNull Hit(f, -1, 0)
            val own = f.plainOwn.mapNotNull { n -> fit(n)?.let { it to n.length } }
            // The English name counts too, just under what people there call it.
            val english = fit(f.plainEnglish)?.let { maxOf(it, 1) to f.plainEnglish.length }
            val best = (own + listOfNotNull(english)).minWithOrNull(compareBy({ it.first }, { it.second }))
            val rank = best?.first ?: when {
                // A word typed a little wrong, or an English word with a local one ("mustard saag").
                has(f.plainAll.joinToString(" "), words, loose = true) -> 4
                // Joined, split or spelled by sound ("gulabjamun").
                f.plainAll.any { Spelling.sounds(it, q) } -> 5
                else -> return@mapNotNull null
            }
            Hit(f, rank, best?.second ?: f.food.name.length, own.isEmpty())
        }
        // Nothing has the whole word: what starts with it is the best there is ("saa" on the way to saag).
        val typing = ranked.none { it.rank <= 2 }
        fun top(h: Hit) = h.top || (typing && h.rank == 3 && !abroad)
        val sorted = ranked.sortedWith(compareBy({ if (top(it)) 0 else 1 }, { it.rank }, { it.food.isAddOn }, { it.food.food.brand == place(INDIA).name }, { it.length }))
        // A whole country has dozens of dals: past the first few, the common foods get their turn.
        return Hits(sorted.map { it.food.food }, sorted.count(::top).coerceAtMost(maxOf(TOP, sorted.count { it.rank <= 0 })))
    }

    private const val TOP = 6

    private fun has(name: String, words: List<String>, loose: Boolean = false): Boolean {
        val own = name.split(' ')
        return words.all { w -> own.any { it.startsWith(w) || (loose && Spelling.close(w, it)) } }
    }

    /** Letters and digits only, with Hindi spelling differences (nukta, chandrabindu) evened out. */
    internal fun plain(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace("\u093C", "").replace('\u0901', '\u0902')
            .replace(Regex("[^a-z0-9\u0900-\u097F]+"), " ").trim()

    /** What's logged for [grams] of [food] with [addOnG] of [addOn] on it: one row, the two added up. */
    fun with(food: PackFood, grams: Float, addOn: PackFood, addOnG: Float): FoodItem {
        val parts = listOf(Mix.Part(food.food, grams), Mix.Part(addOn.food, addOnG))
        val t = Mix.totals(parts)
        val per = 100f / t.grams
        return food.food.copy(
            name = "${food.food.name} with ${addOn.food.name.lowercase()}",
            kcal100 = t.kcal * per, protein100 = t.protein * per, carbs100 = t.carbs * per, fat100 = t.fat * per,
            servingG = t.grams, servingLabel = "",
            micros = Mix.micros(parts).mapValues { it.value * per },
        )
    }

    // ---- Files ----

    private fun folder(context: Context, id: String) = File(context.filesDir, "packs/$id")

    private fun version(context: Context, id: String): Int =
        if (read(context, id) == null) 0 else File(folder(context, id), "version").takeIf { it.exists() }?.readText()?.trim()?.toIntOrNull() ?: 0

    private fun read(context: Context, id: String): List<PackFood>? = runCatching {
        val dir = folder(context, id)
        val old = File(dir.path + ".old")
        // Stopped halfway through swapping in a new version: the last good one is still here.
        if (!dir.exists() && old.exists()) old.renameTo(dir)
        if (!dir.exists()) null else parse(place(id).name, File(dir, "foods.csv").readText(), File(dir, "names.csv").readText()).ifEmpty { null }
    }.getOrNull()

    /** Checks the files against the manifest before they replace what's here. */
    private fun install(context: Context, pack: JSONObject): Boolean {
        val id = pack.getString("id")
        fun get(kind: String): ByteArray? = pack.getJSONObject(kind).let { f -> fetch(f.getString("path")).takeIf { sha(it) == f.getString("sha256") } }
        val foods = get("foods") ?: return false
        val names = get("names") ?: return false
        if (parse(place(id).name, foods.decodeToString(), names.decodeToString()).size != pack.getInt("foodCount")) return false
        // Removed while it was downloading.
        if (id !in chosen(context)) return true
        val dir = folder(context, id)
        val new = File(dir.path + ".new").apply { deleteRecursively(); mkdirs() }
        val old = File(dir.path + ".old").apply { if (dir.exists()) deleteRecursively() }
        File(new, "foods.csv").writeBytes(foods)
        File(new, "names.csv").writeBytes(names)
        File(new, "version").writeText(pack.getInt("version").toString())
        if (dir.exists() && !dir.renameTo(old)) return false
        if (!new.renameTo(dir)) { old.renameTo(dir); return false }
        old.deleteRecursively()
        return true
    }

    /** Columns are found by name, so a later pack can add some without breaking this version. */
    internal fun parse(place: String, foodsCsv: String, namesCsv: String): List<PackFood> {
        val names = table(namesCsv).groupBy({ it["food_id"].orEmpty() }, { it["search_name"].orEmpty() })
        return table(foodsCsv).mapNotNull { r ->
            fun number(column: String) = r[column]?.toFloatOrNull()
            val id = r["id"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = r["name"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val grams = number("serving_g")?.takeIf { it > 0f } ?: return@mapNotNull null
            val serving = r["serving"].orEmpty()
            val drink = r["category"] == "Drinks"
            PackFood(
                id,
                FoodItem(
                    name, place,
                    kcal100 = number("kcal_100g") ?: return@mapNotNull null, protein100 = number("protein_100g") ?: return@mapNotNull null,
                    carbs100 = number("carbs_100g") ?: return@mapNotNull null, fat100 = number("fat_100g") ?: return@mapNotNull null,
                    servingG = grams, servingLabel = serving, estimated = "k", drink = drink,
                    micros = Micro.decode(r["micros_100g"].orEmpty()), origin = Sources.PACK,
                ),
                r["hindi"].orEmpty(), r["english"].orEmpty(), names[id].orEmpty(), serving, grams, drink,
                r["add_to"].orEmpty().split('|').filter { it.isNotBlank() }.toSet(),
                r["from"].orEmpty(), r["credit"].orEmpty(), r["category"].orEmpty(),
                r["has"]?.takeIf { it.isNotBlank() }?.split('|')?.minus("none")?.toSet(),
            )
        }
    }

    private fun table(csv: String): List<Map<String, String>> {
        val lines = csv.lines().filter { it.isNotBlank() }
        val columns = splitCsv(lines.firstOrNull() ?: return emptyList())
        return lines.drop(1).map { columns.zip(splitCsv(it)).toMap() }
    }

    private fun sha(data: ByteArray) = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    private fun online(context: Context): Boolean =
        runCatching { context.getSystemService(ConnectivityManager::class.java).activeNetwork != null }.getOrDefault(true)

    private fun download(path: String): ByteArray {
        val conn = URL(BASE + path).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }
}
