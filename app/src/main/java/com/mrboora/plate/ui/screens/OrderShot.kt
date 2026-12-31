package com.mrboora.plate.ui.screens

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.OrderShot
import com.mrboora.plate.data.Portions
import com.mrboora.plate.ui.components.raised
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

/** "11:19 PM", or with its day when that isn't today: the food is logged there. */
private fun clock(at: LocalDateTime, now: LocalDateTime): String = CLOCK.format(at).let { t ->
    when (at.toLocalDate()) {
        now.toLocalDate() -> t
        now.toLocalDate().minusDays(1) -> "yesterday, $t"
        else -> DateTimeFormatter.ofPattern("MMM d", Locale.US).format(at) + ", $t"
    }
}

/** A paper receipt: straight sides and a torn bottom edge. */
private val Receipt = GenericShape { size, _ ->
    val teeth = 10
    val deep = size.width / 26f
    lineTo(size.width, 0f); lineTo(size.width, size.height - deep)
    for (i in 0 until teeth) {
        val x = size.width * (teeth - i) / teeth
        lineTo(x - size.width / teeth / 2, size.height)
        lineTo(x - size.width / teeth, size.height - deep)
    }
    close()
}

private val ints = listSaver<SnapshotStateList<Int>, Int>({ it.toList() }, { it.toMutableStateList() })

/** An order read from a shared picture (board OrderShot, Boora's OK Dec 25): untick what others ate, set how many, add. */
@Composable
internal fun OrderSheet(
    order: OrderShot.Order, onDismiss: () -> Unit, onBuild: (String) -> Unit,
    /** The meal it starts on, from the order's time. */
    start: Meal = Meal.forNow(order.time().hour),
    onAdd: (LocalDateTime, Meal, List<Pair<FoodItem, Int>>) -> Unit,
) {
    val c = Plate.colors
    val counts = rememberSaveable(order.read.toString(), saver = ints) { order.rows.map { it.qty }.toMutableStateList() }
    /** 1 for a row the person ate, 0 for one somebody else did. */
    val ate = rememberSaveable(order.read.toString(), saver = ints) { order.rows.map { if (it.food != null) 1 else 0 }.toMutableStateList() }
    var meal by rememberSaveable(order.read.toString()) { mutableStateOf(start) }
    var done by remember(order) { mutableStateOf(false) }
    val eaten = order.rows.mapIndexedNotNull { i, r -> r.food?.takeIf { ate[i] == 1 }?.let { it to counts[i] } }
    fun sum(of: (FoodItem, Float) -> Float) = eaten.sumOf { (f, n) -> of(f, Portions.weight(f, Portions.usual(f).second * n)).toDouble() }.roundToInt()
    val at = order.at?.let { clock(it, order.read) }
    val big = LocalDensity.current.fontScale >= 1.5f

    val head: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(order.chain ?: "Your order", Modifier.weight(1f).padding(top = 6.dp), style = PosterType.section)
            // The day and the time stay the order's own.
            MealButton(MealPick(meal, "") { meal = it })
        }
        Text(
            (if (order.bill) "From the bill you photographed" else "From your order screenshot") + if (at != null) ", $at" else ". No time on it, so it's added now.",
            style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp),
        )
    }
    val list: @Composable () -> Unit = {
        order.rows.forEachIndexed { i, r ->
            if (i > 0) HorizontalDivider(color = c.line)
            if (r.food == null) Missing(r.said, !done) { onBuild(r.said) }
            else Item(r, r.food, counts[i], ate[i] == 1, !done, { ate[i] = if (it) 1 else 0 }) { counts[i] = it.coerceIn(1, 20) }
        }
    }
    val foot: @Composable () -> Unit = {
        HorizontalDivider(color = c.line)
        Row(Modifier.padding(top = 14.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text("%,d".format(sum(FoodItem::kcalFor)), Modifier.alignByBaseline(), style = PosterType.title)
            Text("kcal", Modifier.alignByBaseline().padding(start = 8.dp), style = MaterialTheme.typography.bodyLarge)
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            fun says(key: Char, of: (FoodItem, Float) -> Float) = if (eaten.any { key in it.first.unknown }) "No info" else "${sum(of)} g"
            Macro("Protein", says('p', FoodItem::proteinFor), c.protein, Modifier.weight(1f))
            Macro("Carbs", says('c', FoodItem::carbsFor), c.carbs, Modifier.weight(1f))
            Macro("Fat", says('f', FoodItem::fatFor), c.fat, Modifier.weight(1f))
        }
        Button(
            { if (!done) { done = true; onAdd(order.time(), meal, eaten); onDismiss() } }, Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 54.dp), enabled = eaten.isNotEmpty(),
        ) { Text("Add to ${meal.low}", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        Text("Read on your phone. Prices, address and card are not kept.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 10.dp))
    }

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        val scroll = rememberScrollState()
        Column(
            Modifier.statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 24.dp).widthIn(max = 460.dp).fillMaxWidth()
                .clip(Receipt).background(c.card).then(if (big) Modifier.verticalScroll(scroll) else Modifier).padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 34.dp),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides c.ink) {
                head()
                if (big) list() else Column(Modifier.weight(1f, fill = false).padding(top = 6.dp).verticalScroll(scroll)) { list() }
                foot()
            }
        }
    }
}

/** "Onion Rings (Medium)" reads "Onion Rings, medium". */
private fun title(food: FoodItem) = Regex("""\s*\(([^)]+)\)$""").replace(food.name) { ", " + it.groupValues[1].lowercase() }

private fun each(food: FoodItem): String {
    val kcal = "%,d kcal".format(food.kcalFor(Portions.weight(food, Portions.usual(food).second)).roundToInt())
    // A pizza is listed by the slice, chicken by the piece: say so, or one pizza reads as one slice.
    val by = Regex("""^1 (slice|piece|pc)\b""", RegexOption.IGNORE_CASE).find(food.servingLabel)?.groupValues?.get(1)?.lowercase()
    return if (by == null) "$kcal each" else "$kcal a ${if (by == "pc") "piece" else by}"
}

@Composable
private fun Item(row: OrderShot.Row, food: FoodItem, n: Int, on: Boolean, enabled: Boolean, onTick: (Boolean) -> Unit, onCount: (Int) -> Unit) {
    val c = Plate.colors
    val name = title(food)
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).toggleable(on, enabled = enabled, role = Role.Checkbox, onValueChange = onTick),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val box = RoundedCornerShape(8.dp)
            Box(Modifier.size(28.dp).background(if (on) c.accent else Color.Transparent, box).border(2.dp, c.accent, box).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                // The box keeps its size, so the tick does too, or large text cuts it.
                if (on) Text("\u2713", style = MaterialTheme.typography.titleMedium.copy(fontSize = with(LocalDensity.current) { 16.dp.toSp() }), color = c.onAccent)
            }
            Column(Modifier.weight(1f).alpha(if (on) 1f else 0.6f)) {
                Text(name, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 19.sp))
                Text(each(food) + if (row.sizeGuessed) ", size not on the order" else "", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
        }
        Count("\u2212", "Fewer $name", enabled && n > 1) { onCount(n - 1) }
        Text("$n", Modifier.widthIn(min = 26.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Count("+", "More $name", enabled) { onCount(n + 1) }
    }
}

@Composable
private fun Missing(said: String, enabled: Boolean, onBuild: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(said, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 19.sp))
        Text("Not on the menu Plate has", style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
    }
    TextButton(onBuild, enabled = enabled) { Text("Make it yourself", fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Macro(name: String, grams: String, color: Color, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(name, style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
    Text(grams, style = MaterialTheme.typography.titleMedium)
    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(4.dp).background(color, CircleShape))
}

@Composable
private fun Count(sign: String, says: String, enabled: Boolean, onClick: () -> Unit) {
    val touch = androidx.compose.runtime.remember { MutableInteractionSource() }
    Box(
        Modifier.size(44.dp, 47.dp).alpha(if (enabled) 1f else 0.45f).raised(false, CircleShape, touch).clickable(touch, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { Text(sign, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge, color = Plate.colors.accent, fontWeight = FontWeight.Bold) }
}
