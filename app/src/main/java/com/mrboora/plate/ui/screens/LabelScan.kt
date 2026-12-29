package com.mrboora.plate.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mrboora.plate.data.Barcodes
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.LabelText
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Micro
import com.mrboora.plate.data.OrderShot
import com.mrboora.plate.data.Portions
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlin.math.roundToInt

/** A photo of a label and the words on it. */
internal class LabelPhoto(val picture: Bitmap, val lines: List<OrderShot.Line>)

/** How a packet is opened: on its bars or its label, or straight on the numbers to type. */
internal class PacketStart(val on: CameraOn, val typing: Boolean = false)

private enum class Step { CAMERA, UNREADABLE, CHECK }

/**
 * A packet, from the camera to "How much did you eat?" (board OneScan). [code]: a barcode Plate doesn't know,
 * saved with the label. [pack]: its size when the barcode gives it. [word]: "pack" or "packet". [onCode] looks a
 * barcode up and calls back when it isn't known; [onNoCamera]: the bars can't be read here, so ask Google's scanner.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PacketScan(
    start: PacketStart, meal: Meal, name: String, word: String, code: String?, pack: LabelText.Pack?, looking: Boolean,
    onCode: (String, () -> Unit) -> Unit, onNumber: () -> Unit, onNoCamera: () -> Unit, onDismiss: () -> Unit, onAdd: (FoodItem, Float) -> Unit,
) {
    val c = Plate.colors
    var on by remember { mutableStateOf(start.on) }
    var step by remember { mutableStateOf(if (start.typing) Step.CHECK else Step.CAMERA) }
    var photo by remember { mutableStateOf<LabelPhoto?>(null) }
    var facts by remember { mutableStateOf<LabelText.Facts?>(null) }
    var why by remember { mutableStateOf<String?>(null) }
    fun type() { photo = null; facts = null; step = Step.CHECK }
    if (step == Step.CAMERA) {
        PacketCamera(
            on, { on = it }, isNew = code != null, looking, onDismiss,
            onNoCamera = { if (on == CameraOn.BARCODE) onNoCamera() else { why = "Plate needs the camera for this. You can allow it in your phone's settings."; step = Step.UNREADABLE } },
            onCode = { onCode(it) { on = CameraOn.LABEL } }, onNumber,
            onPhoto = { p ->
                val read = p?.let { LabelText.read(it.lines) }
                if (read?.readable == true) { photo = p; facts = read; step = Step.CHECK } else { why = null; step = Step.UNREADABLE }
            },
            onType = ::type,
        )
        return
    }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 18.dp)) {
            if (step == Step.UNREADABLE) {
                Text(if (why == null) "COULD NOT READ THAT" else "NO CAMERA", style = PosterType.section)
                Text(why ?: "Hold the $word flat, move closer, and turn it away from bright light.", style = MaterialTheme.typography.bodyLarge, color = c.muted, modifier = Modifier.padding(top = 8.dp))
                Button({ step = Step.CAMERA }, Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 54.dp)) { Text("Try again", style = MaterialTheme.typography.titleMedium) }
                TextButton(::type, Modifier.align(Alignment.CenterHorizontally)) { Text("Type it instead") }
            } else CheckLabel(meal, name, word, code != null, pack, photo, facts, onAdd)
        }
    }
}

/** "How much did you eat?" */
private enum class Had { WHOLE, HALF, SERVING, GRAMS, MEASURE }

/** What was read, beside the photo of it: fix a number, say how much, add. The label's numbers are kept as printed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckLabel(meal: Meal, start: String, word: String, barcode: Boolean, known: LabelText.Pack?, photo: LabelPhoto?, facts: LabelText.Facts?, onAdd: (FoodItem, Float) -> Unit) {
    val c = Plate.colors
    fun say(v: Float?) = v?.clean().orEmpty()
    var name by remember { mutableStateOf(start.trim().replaceFirstChar { it.uppercase() }.take(60)) }
    var kcal by remember { mutableStateOf(say(facts?.kcal)) }
    var per by remember { mutableStateOf(say(facts?.serving)) }
    var ml by remember { mutableStateOf(facts?.ml ?: (known?.ml == true)) }
    var protein by remember { mutableStateOf(say(facts?.protein)) }
    var carbs by remember { mutableStateOf(say(facts?.carbs)) }
    var fat by remember { mutableStateOf(say(facts?.fat)) }
    val read = remember { Micro.entries.filter { it.key in facts?.also.orEmpty() } }
    var also by remember { mutableStateOf(facts?.also.orEmpty().mapValues { it.value.clean() }) }
    var more by remember { mutableStateOf(false) }
    // The barcode's pack size isn't asked again; the label's own, or its servings, only fill the box.
    val sized = known?.takeIf { it.ml == ml }?.amount
    val servings = facts?.let { f -> f.packs?.let { n -> f.own?.times(n) } }
    var pack by remember { mutableStateOf(say(facts?.pack ?: servings?.let { kotlin.math.round(it) })) }
    var grams by remember { mutableStateOf("") }
    fun num(s: String) = s.replace(',', '.').toFloatOrNull()?.takeIf { it >= 0f }
    val k = num(kcal); val g = num(per)?.takeIf { it > 0f }; val p = num(protein); val cb = num(carbs); val f = num(fat)
    val packN = sized ?: num(pack)?.takeIf { it > 0f }
    val unit = if (ml) "ml" else "g"
    // One serving's weight: beside a per-100 table it's another number, or not on the label at all.
    val own = if (g == null) null else if (g == facts?.serving) facts.own else g.takeIf { it != 100f }
    // Nothing is picked for the person, except a pack that is about one serving.
    var had by remember { mutableStateOf(Had.WHOLE.takeIf { packN != null && own != null && packN / own in 0.9f..1.1f }) }
    // "Spoon, cup or piece" (board LabelScanB): what it's had in from now on, and how many this time.
    var picked by remember { mutableStateOf<Measure?>(null) }
    var ways by remember { mutableStateOf<Boolean?>(null) }
    var weighs by remember { mutableStateOf<Int?>(null) }
    var count by remember { mutableFloatStateOf(0f) }
    var sent by remember { mutableStateOf(false) }
    val spice = !ml && Portions.isSpice(name)
    val way = if (ml) null else picked ?: Measure.SPOON.takeIf { spice }
    val one = weighs ?: when (way) { Measure.CUP -> facts?.cup; Measure.SPOON -> facts?.spoon; Measure.PIECE -> facts?.piece; else -> null }?.roundToInt()?.coerceIn(1, 999) ?: way?.guess(name) ?: 0

    val numbers = k != null && p != null && cb != null && f != null
    val ate = when (had) {
        null -> null
        Had.WHOLE -> packN
        Had.HALF -> packN?.div(2)
        Had.SERVING -> if (g == null) 1f else own
        Had.GRAMS -> num(grams)?.takeIf { it > 0f }
        Had.MEASURE -> if (way == null) null else one * count
    }
    // A label that gives no weight still counts in servings.
    val byServing = g == null && had == Had.SERVING
    val total = if (numbers && ate != null && (g != null || byServing)) k!! * (if (byServing) ate else ate / g!!) else null

    val title = MaterialTheme.typography.titleLarge.copy(color = c.ink)
    // Takes the first focus, so the keyboard doesn't cover the photo.
    Box(Modifier.focusTarget())
    BasicTextField(
        name, { name = it.take(60) }, singleLine = true, textStyle = title, cursorBrush = SolidColor(c.accent),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Food name" },
        decorationBox = { inner -> Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) { if (name.isEmpty()) Text("Name this food", style = title, color = c.muted); inner() } },
    )
    HorizontalDivider(color = c.muted.copy(alpha = 0.5f))
    Text(
        (if (photo == null) "Copy the numbers from the $word." else "From your photo.") + if (barcode) " The barcode is saved with it." else "",
        style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 5.dp),
    )
    photo?.let { ph ->
        val table = remember(ph) { crop(ph.picture, facts) }
        Image(
            table.asImageBitmap(), "Your photo of the label", contentScale = ContentScale.Fit,
            modifier = Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(max = 200.dp).clip(RoundedCornerShape(4.dp)).border(1.dp, c.line, RoundedCornerShape(4.dp)),
        )
    }
    if (numbers && LabelText.off(k!!, p!!, cb!!, f!!)) {
        // Only what the photo can be checked against is offered; typed numbers are the person's own.
        val fix = if (photo != null) LabelText.fix(k, p, cb, f) else null
        Column(
            Modifier.padding(top = 12.dp).fillMaxWidth().background(c.ink, RoundedCornerShape(6.dp, 22.dp, 22.dp, 22.dp)).padding(horizontal = 14.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(
                if (fix != null) "These don't add up to ${k.clean()} calories. Does the photo say ${fix.value.clean()} g of ${fix.field.word}?" else "These don't add up. Check them on the $word.",
                style = MaterialTheme.typography.bodyMedium, color = c.card,
            )
            if (fix != null) Box(
                Modifier.padding(top = 8.dp).heightIn(min = 44.dp).clip(CircleShape).background(c.card).clickable(role = Role.Button) {
                    val v = fix.value.clean()
                    when (fix.field) { LabelText.Field.PROTEIN -> protein = v; LabelText.Field.CARBS -> carbs = v; LabelText.Field.FAT -> fat = v }
                }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center,
            ) { Text("Yes, use ${fix.value.clean()} g", style = MaterialTheme.typography.labelLarge, color = c.ink) }
        }
    }
    val big = LocalDensity.current.fontScale > 1.3f
    val top = listOf<@Composable (Modifier) -> Unit>(
        { m -> NumberBox("Calories", kcal, "kcal", c.track, m) { kcal = it } },
        // A drink's label counts in ml: tap the unit.
        { m -> NumberBox("The label is per", per, unit, c.track, m, onUnit = { ml = !ml }) { per = it } },
    )
    val macros = listOf<@Composable (Modifier) -> Unit>(
        { m -> NumberBox("Protein", protein, "g", c.protein.copy(alpha = 0.16f).compositeOver(c.card), m) { protein = it } },
        { m -> NumberBox("Carbs", carbs, "g", c.carbs.copy(alpha = 0.18f).compositeOver(c.card), m) { carbs = it } },
        { m -> NumberBox("Fat", fat, "g", c.fat.copy(alpha = 0.18f).compositeOver(c.card), m) { fat = it } },
    )
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (if (big) (top + macros).chunked(2) else listOf(top, macros)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { it(Modifier.weight(1f)) }
                if (big && row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
    if (facts?.prepared == true) Text("These numbers are for it prepared, the way the label says. Count it that way.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp))
    if (photo != null && read.isNotEmpty()) {
        Row(
            Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button) { more = !more },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val list = read.filter { num(also[it.key].orEmpty()) != null }.joinToString(", ") { "${it.label.lowercase().replace("vitamin d", "vitamin D")} ${also[it.key]}\u00a0${it.unit}" }
            Text("Also saved from the label: ${list.ifEmpty { "nothing" }}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(if (more) "Hide" else "See", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelLarge, color = c.accent)
        }
        if (more) {
            read.chunked(if (big) 1 else 2).forEach { row ->
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { m -> UnitField(m.label, also[m.key].orEmpty(), m.unit, Modifier.weight(1f)) { v -> also = also + (m.key to v) } }
                    if (row.size == 1 && !big) Box(Modifier.weight(1f))
                }
            }
            Text("Clear one to leave it out.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp))
        }
    }

    Text(if (ml) "How much did you drink?" else "How much did you eat?", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(top = 14.dp))
    val front = "Size is on the front"
    // With no weight on the label there is nothing to work a pack or grams out from.
    val weightless = photo != null && g == null
    val choices = listOfNotNull(
        Triple(Had.WHOLE, "Whole $word", packN?.let { "${it.clean()} $unit" } ?: front).takeUnless { weightless },
        Triple(Had.HALF, "Half the $word", packN?.let { "${(it / 2).clean()} $unit" } ?: front).takeUnless { weightless },
        Triple(Had.SERVING, "1 serving", own?.let { "${facts?.pieces?.takeIf { _ -> own == facts.own }?.let { n -> "$n, " }.orEmpty()}${it.clean()} $unit, from the label" } ?: if (photo == null) "From the label" else "The label gives no weight").takeIf { own != null || g == null },
        Triple(Had.GRAMS, "Enter ${if (ml) "ml" else "grams"}", if (ml) "If you measured it" else "If you weighed it").takeUnless { weightless },
    )
    Column(Modifier.padding(top = 8.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.chunked(if (big) 1 else 2).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (h, label, sub) -> BigChoice(label, sub, had == h, Modifier.weight(1f).fillMaxHeight()) { had = h } }
                if (row.size == 1 && !big) Box(Modifier.weight(1f))
            }
        }
    }
    if ((had == Had.WHOLE || had == Had.HALF) && sized == null) {
        UnitField("How big is one $word?", pack, unit, Modifier.padding(top = 10.dp).fillMaxWidth()) { pack = it }
        Text(
            when { facts?.pack != null -> "From the label. Change it if it\u2019s not right."; servings != null -> "Worked out from its servings. Check \u201cNet\u201d on the front."; else -> "Look for \u201c${if (word == "packet") "Net Qty" else "Net"}\u201d on the front. Plate remembers it." },
            style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 4.dp),
        )
    }
    if (had == Had.GRAMS) UnitField(if (ml) "Millilitres" else "Grams", grams, unit, Modifier.padding(top = 10.dp).fillMaxWidth()) { grams = it }

    // A drink is counted in ml already.
    if (!ml && !weightless) {
        val open = ways ?: spice
        Box(Modifier.heightIn(min = 44.dp).clickable(role = Role.Button) { ways = !open }.semantics { stateDescription = if (open) "Open" else "Closed" }, contentAlignment = Alignment.CenterStart) {
            Text("Spoon, cup or piece", style = MaterialTheme.typography.labelLarge, color = c.accent)
        }
        if (open) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Measure.entries.forEach { m -> Key(m.label, way == m, Role.RadioButton) { picked = m; weighs = null } }
            }
            if (way != null) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${way.one} weighs about", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Key("\u2212", false, Role.Button, Modifier.semantics { contentDescription = "Lighter" }) { weighs = (one - way.step(one - 1)).coerceAtLeast(1) }
                    Text("$one g", Modifier.widthIn(min = 60.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                    Key("+", false, Role.Button, Modifier.semantics { contentDescription = "Heavier" }) { weighs = (one + way.step(one)).coerceAtMost(999) }
                }
                FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5f, 1f, 1.5f, 2f, 3f).forEach { n -> Key(way.many(n), had == Had.MEASURE && count == n, Role.RadioButton) { count = n; had = Had.MEASURE } }
                }
                Text("Next time you add it: ${way.next}", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
    Button(
        {
            if (total != null && !sent) {
                sent = true
                val next = when {
                    way != null -> way.one to one.toFloat()
                    (had == Had.WHOLE || had == Had.HALF) && packN != null -> "1 $word" to packN
                    own != null && spice -> "${own.clean()} g" to own
                    own != null -> "1 serving (${own.clean()} $unit)" to own
                    else -> "100 $unit" to 100f
                }
                val rest = LabelText.keep(also.mapNotNull { (n, v) -> num(v)?.let { n to it } }.toMap(), cb, f)
                onAdd(Barcodes.fromLabel(name.ifBlank { "My food" }, "", g, ml, k!!, p!!, cb!!, f!!, rest, next), ate!!)
            }
        },
        Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 54.dp), enabled = total != null,
    ) {
        Text(
            when {
                total != null -> "Add ${"%,d".format(total.roundToInt())} kcal to ${meal.low}"
                !numbers || g == null && had != null -> "Fill in the numbers"
                had == null -> "Pick how much"
                had == Had.GRAMS -> if (ml) "Type the ml" else "Type the grams"
                else -> "Type the $word\u2019s size"
            },
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BigChoice(label: String, sub: String, on: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val c = Plate.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.heightIn(min = 58.dp).clip(shape).background(if (on) c.track else Color.Transparent).border(if (on) 2.dp else 1.dp, if (on) c.ink else c.line, shape)
            .selectable(on, role = Role.RadioButton, onClick = onPick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = c.muted)
    }
}

@Composable
private fun UnitField(label: String, value: String, unit: String, modifier: Modifier, onText: (String) -> Unit) = OutlinedTextField(
    value, { v -> onText(v.filter { it.isDigit() || it == '.' || it == ',' }.take(6)) }, label = { Text(label) }, suffix = { Text(unit) }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = modifier,
)

/** What the food is measured in next time, and what the amount screen then offers. */
private enum class Measure(val label: String, val one: String, val next: String) {
    SPOON("Spoon", "1 teaspoon", "\u00bd tsp \u00b7 1 tsp \u00b7 1 tbsp \u00b7 grams"),
    CUP("Cup", "1 cup", "\u00bd cup \u00b7 1 cup \u00b7 grams"),
    PIECE("Piece", "1 piece", "1 \u00b7 2 \u00b7 3 pieces \u00b7 grams");

    fun guess(name: String): Int = when (this) { SPOON -> Portions.spoonGuess(name); CUP -> Portions.cupGuess(name); PIECE -> 5 }
    /** A cup moves by 10 g, a spoon by 1; a piece by 1 while it's small, then by 5. */
    fun step(from: Int): Int = when (this) { CUP -> 10; PIECE -> if (from >= 20) 5 else 1; else -> 1 }
    /** "½ cup", "2 pieces". */
    fun many(n: Float): String = (when (n) { 0.5f -> "\u00bd"; 1.5f -> "1\u00bd"; else -> n.clean() }) + " " + when (this) { SPOON -> "tsp"; CUP -> "cup"; PIECE -> "piece" } + if (n > 1f && this != SPOON) "s" else ""
}

/** The table with a little room around it; the whole photo when its place wasn't clear. */
private fun crop(b: Bitmap, facts: LabelText.Facts?): Bitmap {
    if (facts == null || facts.bottom <= facts.top) return b
    val room = (facts.bottom - facts.top) / 12
    val top = (facts.top - room).coerceIn(0, b.height - 1)
    val high = (facts.bottom + room).coerceAtMost(b.height) - top
    return if (high < 40) b else Bitmap.createBitmap(b, 0, top, b.width, high)
}

@Composable
private fun NumberBox(label: String, value: String, unit: String, fill: Color, modifier: Modifier, onUnit: (() -> Unit)? = null, onText: (String) -> Unit) {
    val c = Plate.colors
    val style = MaterialTheme.typography.titleLarge.copy(color = c.ink, fontWeight = FontWeight.SemiBold)
    Column(modifier.background(fill, RoundedCornerShape(16.dp)).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value, { v -> onText(v.filter { it.isDigit() || it == '.' || it == ',' }.take(6)) }, singleLine = true, textStyle = style, cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f, fill = false).widthIn(min = 40.dp, max = 72.dp).semantics { contentDescription = label },
                decorationBox = { inner -> Column { Box(Modifier.heightIn(min = 34.dp), contentAlignment = Alignment.CenterStart) { inner() }; HorizontalDivider(color = c.muted.copy(alpha = 0.5f)) } },
            )
            Text(
                unit, style = MaterialTheme.typography.bodySmall, color = if (onUnit != null) c.accent else c.muted,
                modifier = (if (onUnit != null) Modifier.clickable(onClickLabel = "Change between g and ml", role = Role.Button, onClick = onUnit) else Modifier).padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
    }
}

// ---- The camera

internal fun cameraAllowed(context: Context) = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
