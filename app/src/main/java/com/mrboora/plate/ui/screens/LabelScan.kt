package com.mrboora.plate.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mrboora.plate.data.Barcodes
import com.mrboora.plate.data.FoodItem
import com.mrboora.plate.data.LabelText
import com.mrboora.plate.data.Meal
import com.mrboora.plate.data.OrderReader
import com.mrboora.plate.data.OrderShot
import com.mrboora.plate.data.Portions
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A photo of a label and the words on it. */
internal class LabelPhoto(val picture: Bitmap, val lines: List<OrderShot.Line>)

/** The camera inside the pop-up; tests put a still picture here. [onPhoto] gets null when no words could be read. */
internal val LocalLabelCamera = staticCompositionLocalOf<@Composable (onPhoto: (LabelPhoto?) -> Unit, onNoCamera: () -> Unit) -> Unit> { { photo, none -> LabelCamera(photo, none) } }

private enum class Step { CAMERA, UNREADABLE, CHECK }

/** One pop-up over Add food for a barcode Plate doesn't know (board LabelScan): camera, check, amount. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabelScanSheet(meal: Meal, typing: Boolean, onDismiss: () -> Unit, onAdd: (FoodItem, Float) -> Unit) {
    val c = Plate.colors
    var step by remember { mutableStateOf(if (typing) Step.CHECK else Step.CAMERA) }
    var photo by remember { mutableStateOf<LabelPhoto?>(null) }
    var facts by remember { mutableStateOf<LabelText.Facts?>(null) }
    var why by remember { mutableStateOf<String?>(null) }
    fun type() { photo = null; facts = null; step = Step.CHECK }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.card, contentColor = c.ink) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 18.dp)) {
            when (step) {
                Step.CAMERA -> LocalLabelCamera.current({ p ->
                    val read = p?.let { LabelText.read(it.lines) }
                    if (read?.readable == true) { photo = p; facts = read; step = Step.CHECK } else { why = null; step = Step.UNREADABLE }
                }, { why = "Plate needs the camera for this. You can allow it in your phone's settings."; step = Step.UNREADABLE })
                Step.UNREADABLE -> {
                    Text(if (why == null) "COULD NOT READ THAT" else "NO CAMERA", style = PosterType.section)
                    Text(why ?: "Hold the packet flat, move closer, and turn it away from bright light.", style = MaterialTheme.typography.bodyLarge, color = c.muted, modifier = Modifier.padding(top = 8.dp))
                    Button({ step = Step.CAMERA }, Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 54.dp)) { Text("Try again", style = MaterialTheme.typography.titleMedium) }
                    TextButton(::type, Modifier.align(Alignment.CenterHorizontally)) { Text("Type it instead") }
                }
                Step.CHECK -> CheckLabel(meal, photo, facts, onAdd)
            }
        }
    }
}

/** What was read, beside the photo of it: fix a number, say how much, add. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckLabel(meal: Meal, photo: LabelPhoto?, facts: LabelText.Facts?, onAdd: (FoodItem, Float) -> Unit) {
    val c = Plate.colors
    fun say(v: Float?) = v?.clean().orEmpty()
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf(say(facts?.kcal)) }
    var serving by remember { mutableStateOf(say(facts?.serving)) }
    var ml by remember { mutableStateOf(facts?.ml == true) }
    var protein by remember { mutableStateOf(say(facts?.protein)) }
    var carbs by remember { mutableStateOf(say(facts?.carbs)) }
    var fat by remember { mutableStateOf(say(facts?.fat)) }
    // "How do you measure it?" (board LabelScanB): blank until picked, so a spice's name can start it on Spoon.
    var picked by remember { mutableStateOf<Measure?>(null) }
    var weighs by remember { mutableStateOf<Int?>(null) }
    var had by remember { mutableFloatStateOf(1f) }
    var sent by remember { mutableStateOf(false) }
    fun num(s: String) = s.replace(',', '.').toFloatOrNull()?.takeIf { it >= 0f }
    val k = num(kcal); val g = num(serving)?.takeIf { it > 0f }; val p = num(protein); val cb = num(carbs); val f = num(fat)
    val all = k != null && g != null && p != null && cb != null && f != null

    val title = MaterialTheme.typography.titleLarge.copy(color = c.ink)
    // Takes the first focus, so the keyboard doesn't cover the photo.
    Box(Modifier.focusTarget())
    BasicTextField(
        name, { name = it.take(60) }, singleLine = true, textStyle = title, cursorBrush = SolidColor(c.accent),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Food name" },
        decorationBox = { inner -> Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) { if (name.isEmpty()) Text("Name this food", style = title, color = c.muted); inner() } },
    )
    HorizontalDivider(color = c.muted.copy(alpha = 0.5f))
    photo?.let { ph ->
        val table = remember(ph) { crop(ph.picture, facts) }
        Image(
            table.asImageBitmap(), "Your photo of the label", contentScale = ContentScale.Fit,
            modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(max = 230.dp).clip(RoundedCornerShape(4.dp)).border(1.dp, c.line, RoundedCornerShape(4.dp)),
        )
    }
    if (k != null && p != null && cb != null && f != null && LabelText.off(k, p, cb, f)) {
        // Only what the photo can be checked against is offered; typed numbers are the person's own.
        val fix = if (photo != null) LabelText.fix(k, p, cb, f) else null
        Column(
            Modifier.padding(top = 12.dp).fillMaxWidth().background(c.ink, RoundedCornerShape(6.dp, 22.dp, 22.dp, 22.dp)).padding(horizontal = 14.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(
                if (fix != null) "These don't add up to ${k.clean()} calories. Does the photo say ${fix.value.clean()} g of ${fix.field.word}?" else "These don't add up. Check them on the packet.",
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
    val boxes = listOf<@Composable (Modifier) -> Unit>(
        { m -> NumberBox("Calories", kcal, "kcal", c.track, m) { kcal = it } },
        // A drink's label counts in ml: tap the unit.
        { m -> NumberBox("Serving", serving, if (ml) "ml" else "g", c.track, m, onUnit = { ml = !ml }) { serving = it } },
        { m -> NumberBox("Protein", protein, "g", c.protein.copy(alpha = 0.16f).compositeOver(c.card), m) { protein = it } },
        { m -> NumberBox("Carbs", carbs, "g", c.carbs.copy(alpha = 0.18f).compositeOver(c.card), m) { carbs = it } },
        { m -> NumberBox("Fat", fat, "g", c.fat.copy(alpha = 0.18f).compositeOver(c.card), m) { fat = it } },
    )
    val across = if (LocalDensity.current.fontScale > 1.3f) 2 else 3
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        boxes.chunked(across).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { it(Modifier.weight(1f)) }
                repeat(across - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
    // A drink is counted in ml, cups and glasses already.
    val how = picked ?: if (Portions.isSpice(name)) Measure.SPOON else Measure.GRAMS
    // The label's own cup or spoon when it has one ("1/2 cup (55 g)"), else a guess from the name.
    val one = weighs ?: when (how) { Measure.CUP -> facts?.cup; Measure.SPOON -> facts?.spoon; else -> null }?.roundToInt()?.coerceIn(1, 999) ?: how.guess(name)
    if (!ml) {
        Text("How do you measure it?", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp))
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Measure.entries.forEach { m -> Key(m.label, how == m, Role.RadioButton) { picked = m; weighs = null } }
        }
        if (how.one != null) Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${how.one} weighs about", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Key("\u2212", false, Role.Button, Modifier.semantics { contentDescription = "Lighter" }) { weighs = (one - how.step(one - 1)).coerceAtLeast(1) }
            Text("$one g", Modifier.widthIn(min = 60.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            Key("+", false, Role.Button, Modifier.semantics { contentDescription = "Heavier" }) { weighs = (one + how.step(one)).coerceAtMost(999) }
        }
        Text("Next time you add it: ${how.next}", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp))
    }
    Text("How much did you have?", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp))
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("\u00bd" to 0.5f, "1 serving" to 1f, "1\u00bd" to 1.5f, "2" to 2f).forEach { (label, n) -> Key(label, had == n, Role.RadioButton) { had = n } }
    }
    Button(
        {
            if (all && !sent) {
                sent = true
                val measure = how.one?.takeIf { !ml }?.let { it to one }
                onAdd(Barcodes.fromLabel(name.ifBlank { "My food" }, "", g!!, ml, k!!, p!!, cb!!, f!!, facts?.sugars?.takeIf { it <= cb }, measure), g * had)
            }
        },
        Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 54.dp), enabled = all,
    ) { Text(if (all) "Add ${"%,d".format((k!! * had).roundToInt())} kcal to ${meal.low}" else "Fill in the numbers", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
}

/** What the food is measured in next time, and what the amount screen then offers. */
private enum class Measure(val label: String, val one: String?, val next: String) {
    SPOON("Spoon", "1 teaspoon", "\u00bd tsp \u00b7 1 tsp \u00b7 1 tbsp \u00b7 grams"),
    CUP("Cup", "1 cup", "\u00bd cup \u00b7 1 cup \u00b7 grams"),
    PIECE("Piece", "1 piece", "1 \u00b7 2 \u00b7 3 pieces \u00b7 grams"),
    GRAMS("Grams", null, "servings or grams");

    fun guess(name: String): Int = when (this) { SPOON -> Portions.spoonGuess(name); CUP -> Portions.cupGuess(name); else -> 5 }
    /** A cup moves by 10 g, a spoon by 1; a piece by 1 while it's small, then by 5. */
    fun step(from: Int): Int = when (this) { CUP -> 10; PIECE -> if (from >= 20) 5 else 1; else -> 1 }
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

@Composable
private fun LabelCamera(onPhoto: (LabelPhoto?) -> Unit, onNoCamera: () -> Unit) {
    val context = LocalContext.current
    var may by remember { mutableStateOf(cameraAllowed(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> may = ok; if (!ok) onNoCamera() }
    LaunchedEffect(Unit) { if (!may) ask.launch(Manifest.permission.CAMERA) }
    if (!may) { CameraFrame(busy = false, onSnap = null) {}; return }

    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val controller = remember { LifecycleCameraController(context).apply { setEnabledUseCases(androidx.camera.view.CameraController.IMAGE_CAPTURE) } }
    DisposableEffect(owner) {
        runCatching { controller.bindToLifecycle(owner) }.onFailure { onNoCamera() }
        onDispose { controller.unbind() }
    }
    CameraFrame(busy, onSnap = {
        busy = true
        controller.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val picture = runCatching { image.use(::upright) }.getOrNull()
                scope.launch {
                    val photo = picture?.let { b ->
                        try { LabelPhoto(b, OrderReader.words(b)) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                    }
                    busy = false; onPhoto(photo)
                }
            }
            override fun onError(e: ImageCaptureException) { busy = false; onPhoto(null) }
        })
    }) {
        AndroidView({ PreviewView(it).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; this.controller = controller } }, Modifier.fillMaxSize())
    }
}

/** Only what the frame showed, the right way up. */
private fun upright(image: ImageProxy): Bitmap {
    val r = image.cropRect
    val b = image.toBitmap()
    val turn = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
    val x = r.left.coerceIn(0, b.width - 1); val y = r.top.coerceIn(0, b.height - 1)
    return Bitmap.createBitmap(b, x, y, r.width().coerceAtMost(b.width - x), r.height().coerceAtMost(b.height - y), turn, true)
}

/** The picture with its frame, what to do, and the shutter. */
@Composable
internal fun CameraFrame(busy: Boolean, onSnap: (() -> Unit)?, picture: @Composable () -> Unit) {
    val c = Plate.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(24.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
            picture()
            Box(Modifier.fillMaxSize().padding(18.dp).border(3.dp, c.pink, RoundedCornerShape(6.dp)))
        }
        Text(if (busy) "Reading it\u2026" else "Fit the whole table in the frame", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp, bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(c.accent).border(5.dp, c.track, CircleShape)
                .clickable(enabled = onSnap != null && !busy, role = Role.Button) { onSnap?.invoke() }.semantics { contentDescription = "Take the photo" },
            contentAlignment = Alignment.Center,
        ) { if (busy) CircularProgressIndicator(Modifier.size(28.dp), color = c.onAccent, strokeWidth = 3.dp) }
    }
}
