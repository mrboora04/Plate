package com.mrboora.plate.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.SizeMode
import androidx.glance.Image
import androidx.glance.ColorFilter
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.components.FilledButton
import androidx.glance.appwidget.components.OutlineButton
import androidx.glance.ButtonDefaults
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.mrboora.plate.MainActivity
import com.mrboora.plate.R
import com.mrboora.plate.data.Nutrition
import com.mrboora.plate.data.PlateDatabase
import com.mrboora.plate.data.Water
import com.mrboora.plate.data.WaterContainers
import com.mrboora.plate.data.volume
import com.mrboora.plate.data.volumeNumber
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/**
 * Home-screen widgets. Both read today's numbers straight from Plate's database, follow the
 * phone's light/dark mode, and show nothing private (no weight, no selfie): a home screen is
 * seen by others. Water buttons are the user's own containers from the water card.
 */
object PlateWidgets {
    /** Redraw both widgets, e.g. after water or food is logged in the app. */
    suspend fun updateAll(context: Context) {
        runCatching { WaterWidget().updateAll(context) }
        runCatching { TodayWidget().updateAll(context) }
    }

    /**
     * A new day just after midnight, not at the next half-hourly refresh. Not exact: with the phone
     * asleep it comes when it wakes, which is when somebody looks. Asked again at every refresh.
     */
    fun atMidnight(context: Context, now: java.time.ZonedDateTime = java.time.ZonedDateTime.now()) = runCatching {
        val widgets = android.appwidget.AppWidgetManager.getInstance(context) ?: return@runCatching
        if (listOf(WaterWidgetReceiver::class.java, TodayWidgetReceiver::class.java).all { widgets.getAppWidgetIds(android.content.ComponentName(context, it)).isEmpty() }) return@runCatching
        val go = android.app.PendingIntent.getBroadcast(
            context, 0, android.content.Intent(context, NewDayReceiver::class.java), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val at = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli() + 2_000
        context.getSystemService(android.app.AlarmManager::class.java).setWindow(android.app.AlarmManager.RTC, at, 10 * 60_000L, go)
    }
}

/** Today's numbers for the widgets. */
internal data class WidgetState(
    val waterMl: Int,
    val waterGoal: Int,
    val kcalLeft: Int?,
    val kcalTarget: Int?,
    /** The first two of the app's own water buttons (the same list as the water card). */
    val buttons: List<WaterContainers.Button>,
    /** ml or fl oz, as in the app. */
    val units: com.mrboora.plate.data.Units.Prefs = com.mrboora.plate.data.Units.Prefs(),
    /** Under 18: today's foods, counted in place of what's left of a target (board TeenRest). */
    val foods: Int? = null,
    /** How far over the goal, 0 to 4 ([com.mrboora.plate.data.OverSteps]). */
    val over: Int = 0,
)

/**
 * Today's numbers, live: a new value every time water, food, the profile or a weigh-in changes,
 * whether from the app or from a widget button. The widgets draw from this, so they follow at once.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun stateFlow(context: Context): Flow<WidgetState> {
    // A widget drawn just before midnight moves to the new day by itself.
    return flow {
        while (true) {
            emit(LocalDate.now().toEpochDay())
            delay(Duration.between(LocalDateTime.now(), LocalDate.now().plusDays(1).atStartOfDay()).toMillis().coerceAtLeast(0) + 500)
        }
    }.distinctUntilChanged().flatMapLatest { day -> stateOn(context, day) }.distinctUntilChanged()
}

private fun stateOn(context: Context, day: Long): Flow<WidgetState> {
    val dao = PlateDatabase.get(context).dao()
    return combine(dao.water(day), dao.profile(), dao.weights(), dao.entries(day)) { water, profile, weights, entries ->
        val latest = weights.lastOrNull()?.kg
        val teen = profile != null && Nutrition.noTarget(profile)
        val targets = profile?.takeUnless { teen }?.let {
            val burn = com.mrboora.plate.data.BurnFactor.get(context)
            val p = if (latest != null) it.copy(weightKg = latest) else it
            com.mrboora.plate.data.Premium.load(context)
            if (!com.mrboora.plate.data.Premium.on.value) Nutrition.targets(p, burn) else {
                // A widget can't read steps: it uses the level and today's extra the app last worked out.
                val W = com.mrboora.plate.data.WeekBurn
                val s = W.load(context)
                val factor = W.stepsLevel(context).takeIf { s.stepsOn } ?: W.regularFactor(s, p.activity.factor, null)
                Nutrition.targets(p, burn, factor, if (s.irregular == day) W.extras(context)[day] ?: 0 else 0)
            }
        }
        val eaten = entries.sumOf { it.kcal.toDouble() }.roundToInt()
        WidgetState(
            waterMl = water?.ml ?: 0, waterGoal = WaterContainers.roundGoal(profile?.waterGoalMl ?: 2000),
            kcalLeft = targets?.let { it.kcal - eaten }, kcalTarget = targets?.kcal,
            buttons = WaterContainers.buttons(context).take(2),
            units = com.mrboora.plate.data.Units.load(context),
            foods = if (teen) entries.filter { it.unit != com.mrboora.plate.data.MissedDays.UNIT }.distinctBy { it.name }.size else null,
            over = targets?.let { com.mrboora.plate.data.OverSteps.of(entries.sumOf { e -> e.kcal.toDouble() }.toFloat(), it) } ?: 0,
        )
    }
}

internal suspend fun loadState(context: Context): WidgetState = stateFlow(context).first()

// ---- Colours: Plate's palette, light and dark ----------------------------------------------
private val Card = ColorProvider(day = Color(0xFFFFF9F6), night = Color(0xFF2F2E32))
private val Ink = ColorProvider(day = Color(0xFF3A2230), night = Color(0xFFF6E7ED))
private val Muted = ColorProvider(day = Color(0xFF6E4A5C), night = Color(0xFFC9C3C8))
private val Track = ColorProvider(day = Color(0xFFEED6DD), night = Color(0xFF444248))
private val WaterBlue = ColorProvider(day = Color(0xFF5C7CE0), night = Color(0xFF8FA8FF))
private val Accent = ColorProvider(day = Color(0xFFD2477A), night = Color(0xFFFF7AA8))

private fun n(v: Int) = "%,d".format(v)

internal val MlKey = ActionParameters.Key<Int>("ml")

/** One tap on a water button: add that container's amount to today. */
class AddWaterAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val ml = parameters[MlKey] ?: return
        val dao = PlateDatabase.get(context).dao()
        val day = LocalDate.now().toEpochDay()
        val now = dao.waterNow(day)?.ml ?: 0
        dao.saveWater(Water(day, (now + ml).coerceIn(0, 10_000)))
        PlateWidgets.updateAll(context)
    }
}

@Composable
private fun WaterBlock(s: WidgetState, big: Boolean) {
    Row(verticalAlignment = Alignment.Vertical.Bottom) {
        Text(s.units.volumeNumber(s.waterMl), style = TextStyle(color = Ink, fontSize = if (big) 30.sp else 20.sp, fontWeight = FontWeight.Bold))
        Text(" / ${s.units.volume(s.waterGoal)}", style = TextStyle(color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium))
    }
    Spacer(GlanceModifier.height(8.dp))
    // The app's water drops, not a bar: one per 250 ml of the goal, filled blue as you drink.
    val total = WaterContainers.drops(s.waterGoal)
    val filled = WaterContainers.filledDrops(s.waterMl)
    // Widgets show at most 10 items in one row, so the drops sit in two half-rows side by side
    // (all of them show: up to 16 for big goals).
    val firstHalf = (total + 1) / 2
    Row(GlanceModifier.fillMaxWidth()) {
        listOf(0 until firstHalf, firstHalf until total).forEach { range ->
            Row(GlanceModifier.defaultWeight()) {
                range.forEach { i ->
                    Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                        Image(
                            ImageProvider(R.drawable.ic_water_drop), contentDescription = null,
                            colorFilter = ColorFilter.tint(if (i < filled) WaterBlue else Track),
                            modifier = GlanceModifier.size(if (big) 20.dp else 18.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The water buttons, from the app's one list. Glance's own button components handle their
 * taps themselves, so a tap always adds water instead of opening the app.
 */
@Composable
private fun WaterButtons(s: WidgetState) {
    // Each button gets half the width. When half is too narrow for "+ Bottle 500 ml" (a narrow
    // widget, or the phone's biggest text), a whole container shows just its amount, "+ 500 ml",
    // so the label is never cut off.
    val half = LocalSize.current.width / 2
    val fontScale = androidx.glance.LocalContext.current.resources.configuration.fontScale
    val short = half < (150 * fontScale).dp
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
        s.buttons.forEachIndexed { i, b ->
            if (i > 0) Spacer(GlanceModifier.width(8.dp))
            val add = actionRunCallback<AddWaterAction>(actionParametersOf(MlKey to b.ml))
            val label = if (b.whole && short) "+ ${s.units.volume(b.ml)}" else b.label
            if (b.whole) {
                FilledButton(
                    text = label, onClick = add, maxLines = 1,
                    colors = ButtonDefaults.buttonColors(backgroundColor = Track, contentColor = Ink),
                    modifier = GlanceModifier.defaultWeight(),
                )
            } else {
                OutlineButton(text = label, contentColor = Accent, onClick = add, maxLines = 1, modifier = GlanceModifier.defaultWeight())
            }
        }
    }
}

/** A · Plate · Water: the app's water card, same layout. */
class WaterWidget : GlanceAppWidget() {
    // Exact: the layout reads the real size (LocalSize), so the buttons can shorten their labels.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val start = loadState(context)
        val live = stateFlow(context)
        provideContent {
            val s by live.collectAsState(start)
            Column(
                GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(24.dp).background(Card).padding(16.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                // Only the numbers open the app; the buttons add water. The spacer takes any extra
                // height, so a taller widget puts the buttons at the bottom instead of leaving a gap.
                Column(GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>())) {
                    Text("WATER", style = TextStyle(color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium))
                    WaterBlock(s, big = true)
                }
                Spacer(GlanceModifier.height(12.dp))
                Spacer(GlanceModifier.defaultWeight())
                WaterButtons(s)
            }
        }
    }
}

class WaterWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WaterWidget()
    override fun onUpdate(context: Context, manager: android.appwidget.AppWidgetManager, ids: IntArray) { super.onUpdate(context, manager, ids); PlateWidgets.atMidnight(context) }
}

/** The ring's colour, redder in the same four steps as in the app. */
private val RING = listOf(
    0xFFE0578A to 0xFFE0578A, 0xFFEBA79C to 0xFFB0756E, 0xFFDF877A to 0xFFC88079, 0xFFD06B5F to 0xFFDE8F87, 0xFFBF5348 to 0xFFF0A59D,
).map { (day, night) -> ColorProvider(day = Color(day), night = Color(night)) }

/** The kcal ring as two pictures, the track and what's eaten: widgets can't draw shapes. The second is tinted, so it follows light and dark. */
private fun ring(progress: Float?): Bitmap {
    val size = 240
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val stroke = 24f
    val r = RectF(stroke / 2 + 4, stroke / 2 + 4, size - stroke / 2 - 4, size - stroke / 2 - 4)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
    p.color = 0x40E0578A
    if (progress == null) c.drawArc(r, 0f, 360f, false, p)
    p.color = 0xFFFFFFFF.toInt()
    if (progress != null && progress > 0f) c.drawArc(r, -90f, 360f * progress.coerceIn(0f, 1f), false, p)
    return bmp
}

/** B · Plate · Today (2 × 2). */
class TodayWidget : GlanceAppWidget() {
    // Exact: the layout reads the real size (LocalSize) and fills it. With the old fixed layout a
    // tall widget (4 × 5 on a Pixel 7) showed its content in the middle third only.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val start = loadState(context)
        val live = stateFlow(context)
        provideContent {
            val s by live.collectAsState(start)
            val left = s.kcalLeft
            val target = s.kcalTarget
            val progress = if (left != null && target != null && target > 0) (target - left).toFloat() / target else 0f
            val track = remember { ring(null) }
            val bmp = remember(progress) { ring(progress) }
            // The ring grows with the widget: the room left after the water block and buttons
            // (about 170 dp) and the padding, never wider than half the widget, 104 to 180 dp.
            val size = LocalSize.current
            val ringDp = minOf(size.height - 200.dp, size.width / 2).coerceIn(104.dp, 180.dp)
            val big = ringDp >= 140.dp
            Column(
                GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(24.dp).background(Card).padding(16.dp),
                horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                // The ring and numbers open the app; the buttons add water. The two spacers share
                // any extra height, so the content spreads over the whole widget.
                Box(GlanceModifier.size(ringDp).clickable(actionStartActivity<MainActivity>()), contentAlignment = Alignment.Center) {
                    Image(ImageProvider(track), contentDescription = null, modifier = GlanceModifier.size(ringDp))
                    Image(ImageProvider(bmp), contentDescription = null, modifier = GlanceModifier.size(ringDp), colorFilter = androidx.glance.ColorFilter.tint(RING[s.over]))
                    Column(horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
                        Text(
                            s.foods?.toString() ?: if (left == null) "–" else n(kotlin.math.abs(left)),
                            style = TextStyle(color = Ink, fontSize = if (big) 30.sp else 22.sp, fontWeight = FontWeight.Bold),
                        )
                        Text(
                            if (s.foods != null) (if (s.foods == 1) "food today" else "foods today") else if (s.over == 4) "kcal over" else if ((left ?: 0) < 0) (if (big) "over your goal" else "over goal") else "kcal left",
                            style = TextStyle(color = Muted, fontSize = if (big) 13.sp else 11.sp),
                        )
                    }
                }
                Spacer(GlanceModifier.height(12.dp))
                Spacer(GlanceModifier.defaultWeight())
                Column(GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>())) {
                    Text("WATER", style = TextStyle(color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium))
                    WaterBlock(s, big = big)
                }
                Spacer(GlanceModifier.height(10.dp))
                Spacer(GlanceModifier.defaultWeight())
                WaterButtons(s)
            }
        }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
    override fun onUpdate(context: Context, manager: android.appwidget.AppWidgetManager, ids: IntArray) { super.onUpdate(context, manager, ids); PlateWidgets.atMidnight(context) }
}

/** Just after midnight ([PlateWidgets.atMidnight]): both widgets start the new day, and the next one is asked for. */
class NewDayReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: android.content.Intent?) {
        PlateWidgets.atMidnight(context)
        val done = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            try { PlateWidgets.updateAll(context) } finally { done?.finish() }
        }
    }
}
