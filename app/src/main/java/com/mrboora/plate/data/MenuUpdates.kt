package com.mrboora.plate.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mrboora.plate.MainActivity
import com.mrboora.plate.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Keeps restaurant menus current without an app update. Once a day, and every hour while one of
 * the user's requests is still waiting, ask GitHub whether the menu file changed; download it only
 * if it did (it replaces the old copy, so nothing is ever doubled), and tell the user when something
 * they asked for has arrived. With no request waiting, the hourly check is switched off.
 */
object MenuUpdates {
    const val URL_MENUS =
        "https://raw.githubusercontent.com/mrboora04/Plate/main/app/src/main/assets/canada_restaurants.csv"
    const val FILE = "canada_restaurants.csv"
    private const val CHANNEL = "menu_updates"

    private const val WATCH = "request-watch"
    private const val PREFS = "plate_menu_updates"

    fun schedule(context: Context) {
        val work = PeriodicWorkRequestBuilder<Worker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("menu-updates", ExistingPeriodicWorkPolicy.KEEP, work)
        // A request still waiting (e.g. after a restart or an app update): keep watching for it.
        if (Requests.pending(context).isNotEmpty()) watch(context)
    }

    /**
     * After a request: check an hour later, then every hour, until everything asked for has arrived
     * ([WatchWorker] stops itself then). Calling it again doesn't restart the clock.
     */
    fun watch(context: Context) {
        val work = PeriodicWorkRequestBuilder<WatchWorker>(1, TimeUnit.HOURS)
            .setInitialDelay(1, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WATCH, ExistingPeriodicWorkPolicy.KEEP, work)
    }

    fun stopWatching(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WATCH)
    }

    /** The downloaded menu file, if there is one. */
    fun localFile(context: Context) = File(context.filesDir, FILE)

    /** Downloads menus; returns the requests that are now available. */
    suspend fun refresh(context: Context): List<FoodRequest> = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Only download when the file changed since our copy (GitHub answers "not modified" otherwise).
        val known = prefs.getString("etag", null)?.takeIf { localFile(context).exists() }
        val got = download(URL_MENUS, known)
        var rows = got?.first?.lineSequence()?.mapNotNull(RestaurantFoods::parseCanadianLine)?.toList()
        if (got != null && rows != null && rows.size >= 1000) {
            val tmp = File(context.filesDir, "$FILE.tmp")
            tmp.writeText(got.first)
            tmp.renameTo(localFile(context))
            prefs.edit().putString("etag", got.second).apply()
        } else {
            // Not changed (or a bad download, which is refused): the requests are still checked against
            // the copy already on the phone. A food added before the request was made counts too.
            rows = runCatching { localFile(context).takeIf { it.exists() }?.useLines { l -> l.mapNotNull(RestaurantFoods::parseCanadianLine).toList() } }
                .getOrNull().orEmpty()
        }
        prefs.edit().putLong("checked", System.currentTimeMillis()).apply()
        // Requests an older, looser check marked as added, but that aren't really there: waiting again.
        if (rows.isNotEmpty()) wronglyAdded(Requests.all(context), rows).takeIf { it.isNotEmpty() }?.let { Requests.reopen(context, it.map { r -> r.id }.toSet()) }
        val found = fulfilled(Requests.all(context), rows)
        Requests.markAdded(context, found.associate { r -> r.id to (matchRow(r, rows)?.let { "${it.brand}\t${it.name}" } ?: "") })
        // If Plate may not show notifications, the app says it next time it's opened instead.
        if (found.isNotEmpty() && !canNotify(context)) {
            val unseen = prefs.getStringSet("unseen", emptySet()).orEmpty() + found.map { it.label }
            prefs.edit().putStringSet("unseen", unseen).apply()
        }
        found
    }

    /** When the requests were last checked, or 0. */
    fun lastChecked(context: Context): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("checked", 0)

    /** Requests that arrived while notifications weren't allowed; cleared once read. */
    fun takeUnseen(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val unseen = prefs.getStringSet("unseen", emptySet()).orEmpty().toList()
        if (unseen.isNotEmpty()) prefs.edit().remove("unseen").apply()
        return unseen
    }

    private fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** The menu row a request became, if any (homemade dishes have none). */
    fun matchRow(r: FoodRequest, rows: List<FoodItem>): FoodItem? = if (r.terms.isEmpty()) null else rows.firstOrNull { row -> matches(r, row) }

    /** Words that only say which size of the same item it is ("Iced Capp (Small)"). */
    private val SIZE_WORDS = setOf("small", "medium", "large", "regular", "extra", "kids", "mini")

    /**
     * Every word asked for is in the row (small typos allowed), every number asked for is in its
     * name ("6% beer" needs a 6), and the request covers more than half of the item's own name, so
     * "beer" doesn't count as "Barq's Root Beer" but "hazelnut muffin" counts as "Chocolate Hazelnut Muffin".
     */
    fun matches(r: FoodRequest, row: FoodItem): Boolean {
        val words = Spelling.words("${row.brand} ${row.name}").toSet()
        // The restaurant: every word of one part, with two-letter typos forgiven in longer names ("popoys"
        // is Popeyes). A brand and a store ("verka - Walmart") need only the part the row is listed under.
        val parts = r.placeParts
        if (parts.isNotEmpty() && parts.none { part -> part.all { t -> words.any { closeName(t, it) } } }) return false
        // The item: every word, or all but one when 3 or more were typed ("chocolate honey cruller").
        val found = r.itemTerms.count { t -> words.any { Spelling.close(t, it) } }
        if (!Spelling.enough(found, r.itemTerms.size)) return false
        // Numbers in the item name it ("6% beer"); in the details only a strength counts ("6%"), not
        // the size of the can or glass ("473 ml tall can"), which never shows in a row's name.
        val asked = Spelling.numbers(r.item) + Regex("""(\d+(?:\.\d+)?)\s*%""").findAll(r.details).map { it.groupValues[1] }
        if (!asked.all { it in Spelling.numbers(row.name) }) return false
        // The item's own name, words and numbers ("Beer 6% (lager)" → beer, 6, lager), without size words.
        val nameWords = Spelling.words(row.name).filter { it !in SIZE_WORDS && !it.all(Char::isDigit) } // numbers count once, below
        val nameNumbers = Spelling.numbers(row.name)
        if (nameWords.isEmpty()) return true
        val covered = nameWords.count { w -> r.terms.any { Spelling.close(it, w) } } + nameNumbers.count { it in asked }
        return covered * 2 > nameWords.size + nameNumbers.size
    }

    /** A restaurant's name typed from memory: one letter off for short names, two for 5 letters or more. */
    internal fun closeName(typed: String, word: String): Boolean =
        Spelling.close(typed, word) || (typed.length >= 5 && kotlin.math.abs(typed.length - word.length) <= 2 && Spelling.distance(typed, word) <= 2)

    /** Pending requests whose words all appear in some restaurant row (chain + item). */
    fun fulfilled(requests: List<FoodRequest>, rows: List<FoodItem>): List<FoodRequest> {
        val haystacks = rows.map { Spelling.words("${it.brand} ${it.name}").toSet() }
        return requests.filter { r -> !r.done && (r.homemade || matchRow(r, rows) != null) }
    }

    /** Requests marked added earlier that don't really match anything under today's rules (and weren't logged). */
    fun wronglyAdded(requests: List<FoodRequest>, rows: List<FoodItem>): List<FoodRequest> =
        requests.filter { r -> r.done && !r.logged && !r.homemade && r.trackable && matchRow(r, rows) == null }

    /** The file and its version tag, or null if it hasn't changed since [etag] (or the download failed). */
    private fun download(url: String, etag: String?): Pair<String, String?>? = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        if (etag != null) conn.setRequestProperty("If-None-Match", etag)
        try {
            if (conn.responseCode != 200) null
            else conn.inputStream.bufferedReader().use { it.readText() } to conn.getHeaderField("ETag")
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    fun notify(context: Context, found: List<FoodRequest>) {
        if (found.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Menu updates", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = when {
            found.size == 1 && Mix.isShake(found[0].label) -> "Build your ${found[0].label} in Plate's shake builder"
            found.size == 1 && found[0].homemade -> "Build your ${found[0].label} in Plate's ${Templates.forText(found[0].label + " " + found[0].details)?.dishName?.lowercase() ?: "dish"} builder"
            found.size == 1 -> "${found[0].label} has been added"
            else -> "${found.size} foods you asked for have been added"
        }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText("Check it out in Plate, or add the food you wanted.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(found.first().id.toInt(), n) }
    }

    /** The hourly check while a request is waiting; switches itself off once nothing is left. */
    class WatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            notify(applicationContext, refresh(applicationContext))
            if (Requests.pending(applicationContext).isEmpty()) stopWatching(applicationContext)
            return Result.success()
        }
    }

    class Worker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            notify(applicationContext, refresh(applicationContext))
            if (!Packs.sync(applicationContext)) Packs.later(applicationContext)
            AppUpdates.cleanUpInstalled(applicationContext)
            AppUpdates.check(applicationContext)?.let { AppUpdates.notify(applicationContext, it) }
            return Result.success()
        }
    }
}
