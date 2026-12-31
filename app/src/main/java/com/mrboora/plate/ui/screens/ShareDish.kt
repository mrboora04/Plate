package com.mrboora.plate.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.mrboora.plate.data.DishShare
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.Sources
import com.mrboora.plate.ui.components.raised
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

/** Takes the text of a dish code the barcode camera saw. */
val LocalTakeDish = staticCompositionLocalOf<(String) -> Unit> { {} }

/** "Share Alsi ki pinni": through any app as a small file, or as a code for someone next to you (board ShareDish). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareDishSheet(food: FoodItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val c = Plate.colors
    var sent by remember { mutableStateOf<Boolean?>(null) }
    var showCode by remember { mutableStateOf(false) }
    val code = remember(food) { DishShare.code(food) }
    Pop(onDismiss) {
        if (!showCode || code == null) {
            Text("Share ${food.name}", style = PosterType.section)
            Text("They get the recipe and its numbers. Never your diary or weight.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            Button({ sent = send(context, food) }, Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 54.dp)) {
                Text(if (sent == true) "\u2713 Ready in your apps" else "Send to someone", style = MaterialTheme.typography.titleMedium)
            }
            if (sent == false) Text("Couldn't make the file. Try again, or show a code.", style = MaterialTheme.typography.bodySmall, color = c.over, modifier = Modifier.padding(top = 8.dp))
            if (code != null) OutlinedButton({ showCode = true }, Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 54.dp)) { Text("Show a code", style = MaterialTheme.typography.titleMedium) }
        } else {
            val picture = remember(code) { qr(code) }
            Text("Scan with Plate", style = PosterType.section)
            // Black on white with its quiet edge in both themes, or cameras can't find it.
            Image(
                picture.asImageBitmap(), "Code for ${food.name}", filterQuality = FilterQuality.None,
                modifier = Modifier.padding(top = 16.dp).align(Alignment.CenterHorizontally).size(260.dp).background(Color.White),
            )
            Text("For someone next to you. Works with no internet.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            Button(onDismiss, Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 54.dp)) { Text("Done", style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** "A dish for you": what somebody sent. Nothing is kept until it's saved. */
@Composable
internal fun DishForYouSheet(food: FoodItem, onDismiss: () -> Unit, meal: Meal = Meal.forNow(), onAdd: (Float) -> Unit = {}, onSave: () -> Unit) {
    val c = Plate.colors
    var saved by remember(food) { mutableStateOf(false) }
    /** "How much did you have?" (board MealAll); null until "Add to dinner". */
    var had by remember(food) { mutableStateOf<Float?>(null) }
    LaunchedEffect(saved) { if (saved) { delay(1400); onDismiss() } }
    if (had != null) Pop({ onDismiss() }) {
        val n = had ?: 1f
        val unit = food.servingLabel.replace(Regex("^1 "), "").ifBlank { "serving" }
        fun by(d: Float) { had = ((had ?: 1f) + d).coerceIn(0.5f, 20f) }
        BackHandler { had = null }
        Text(food.name, style = MaterialTheme.typography.titleMedium)
        Text("How much did you have?", style = PosterType.section, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally)) {
            Stepper("\u2212", "Less", n > 0.5f, raised = true) { by(-0.5f) }
            Column(Modifier.widthIn(min = 120.dp).weight(1f, fill = false).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${halves(n)} $unit", style = PosterType.title, textAlign = TextAlign.Center)
                Text((if (food.servingG > 0f) "${(food.servingG * n).clean()} g \u00b7 " else "") + "%,d kcal".format((food.kcal100 * n).roundToInt()), style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
            Stepper("+", "More", n < 20f, raised = true) { by(0.5f) }
        }
        Button({ onAdd(had ?: 1f); onDismiss() }, Modifier.fillMaxWidth().padding(top = 20.dp).heightIn(min = 54.dp)) { Text("Add to ${meal.low}", style = MaterialTheme.typography.titleMedium) }
        Text("It\u2019s saved in your foods too.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 12.dp))
    } else Pop(onDismiss) {
        Text("A dish for you", style = PosterType.section)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(food.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${food.servingLabel}, ${food.servingG.clean()} g. P ${food.protein100.roundToInt()}, C ${food.carbs100.roundToInt()}, F ${food.fat100.roundToInt()}",
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
            }
            Text("%,d".format(food.kcal100.roundToInt()), Modifier.padding(start = 10.dp), style = PosterType.title)
        }
        RecipeRows(food)
        Button({ if (!saved) { saved = true; onSave() } }, Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 54.dp)) {
            Text(if (saved) "\u2713 Saved to my foods" else "Save to my foods", style = MaterialTheme.typography.titleMedium)
        }
        if (!saved) {
            val touch = remember { MutableInteractionSource() }
            Box(
                Modifier.fillMaxWidth().padding(top = 12.dp).raised(false, RoundedCornerShape(27.dp), touch)
                    .clickable(touch, LocalIndication.current, role = Role.Button) { had = 1f }.heightIn(min = 52.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Add to ${meal.low}", style = MaterialTheme.typography.titleMedium) }
        }
        Text("It becomes your own copy. Change anything.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 10.dp))
    }
}

/** 1½, 2, ½. */
private fun halves(n: Float): String = (if (n >= 1f) "${n.toInt()}" else "") + if (n % 1f != 0f) "\u00bd" else ""

/** What went into the batch, and how many it makes. Nothing for a dish made before Plate kept recipes. */
@Composable
internal fun RecipeRows(food: FoodItem, modifier: Modifier = Modifier) {
    val r = food.recipe ?: return
    val c = Plate.colors
    Column(modifier) {
        r.parts.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(color = c.line)
            Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Sources.plainName(p.name).replaceFirstChar { it.uppercase() }, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(if (p.unit == "g") "${p.amount.clean()} g" else "\u00d7 ${p.amount.clean()}", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
        if (r.makes > 1) Text("The whole batch makes ${r.makes}.", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Pop(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Plate.colors.card, contentColor = Plate.colors.ink,
) { Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().imePadding().padding(bottom = 18.dp), content = content) }

internal fun qr(text: String): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 4))
    val dots = IntArray(m.width * m.height) { if (m.get(it % m.width, it / m.width)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return Bitmap.createBitmap(dots, m.width, m.height, Bitmap.Config.ARGB_8888)
}

/** Hands the dish to Android's share sheet as a file. False when it couldn't. */
private fun send(context: Context, food: FoodItem): Boolean = try {
    // Only the latest one stays on the phone.
    val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
    val title = food.name.replace(Regex("""[^\p{L}\p{M}\p{N} _-]"""), "").trim().take(40).ifBlank { "Dish" }
    val file = File(dir, "$title.plate.json").apply { writeText(DishShare.write(food)) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.capture", file)
    val intent = Intent(Intent.ACTION_SEND).setType(DishShare.MIME).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, "${food.name}. Open this with Plate to save it.").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = ClipData.newRawUri(food.name, uri)
    context.startActivity(
        Intent.createChooser(intent, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, com.mrboora.plate.MainActivity::class.java))),
    )
    true
} catch (e: java.io.IOException) { false } catch (e: ActivityNotFoundException) { false }
