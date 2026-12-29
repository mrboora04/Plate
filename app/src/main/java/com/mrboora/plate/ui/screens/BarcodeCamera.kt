package com.mrboora.plate.ui.screens

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.mrboora.plate.data.DishShare
import com.mrboora.plate.data.OrderReader
import com.mrboora.plate.ui.components.FullScreenDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// The camera is dark in both themes, with the board's own shades.
private val Night = Color(0xFF1F1A1D)
private val Knob = Color(0xFF3A2E34)
private val Frame = Color(0xFFFF7AA8)
private val Lamp = Color(0xFFFFD9A0)

/** What the packet camera is looking at. */
internal enum class CameraOn(val label: String) { BARCODE("Barcode"), LABEL("Label") }

/** A still picture in place of the camera, for tests: the code it "sees" when its picture is tapped, and the photos it takes. */
internal class StillCamera(val code: String = "", val photos: MutableList<LabelPhoto?> = mutableListOf())
internal val LocalStillCamera = staticCompositionLocalOf<StillCamera?> { null }

/**
 * One camera for a packet (board OneScan): its barcode or its label, by the switch. [isNew]: the barcode was
 * just read and isn't known, so its label is next. [onNoCamera]: not allowed or not working.
 */
@Composable
internal fun PacketCamera(
    on: CameraOn, onTurn: (CameraOn) -> Unit, isNew: Boolean, looking: Boolean, onClose: () -> Unit, onNoCamera: () -> Unit,
    onCode: (String) -> Unit, onNumber: () -> Unit, onPhoto: (LabelPhoto?) -> Unit, onType: () -> Unit,
) {
    LocalStillCamera.current?.let { still ->
        var zoom by remember { mutableFloatStateOf(2f) }
        var light by remember { mutableStateOf(false) }
        FullScreenDialog(onClose, dark = true) {
            PacketFrame(on, onTurn, isNew, looking, false, zoom, listOf(1f, 2f, 3f), { zoom = it }, light, { light = it }, onClose, onNumber, { onPhoto(still.photos.removeAt(0)) }, onType) {
                Box(Modifier.fillMaxSize().background(Color(0xFF6E6268)).clickable { onCode(still.code) }.semantics { contentDescription = "Camera picture" })
            }
        }
        return
    }
    val context = LocalContext.current
    var may by remember { mutableStateOf(cameraAllowed(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> may = ok; if (!ok) onNoCamera() }
    LaunchedEffect(Unit) { if (!may) ask.launch(Manifest.permission.CAMERA) }
    if (!may) return

    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val found by rememberUpdatedState(onCode)
    val broken by rememberUpdatedState(onNoCamera)
    var zoom by remember { mutableFloatStateOf(2f) }
    var zooms by remember { mutableStateOf(listOf(1f, 2f, 3f)) }
    var light by remember { mutableStateOf(false) }
    var hasLight by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    // One answer each time it turns to the bars, whichever comes first.
    var seen by remember(on) { mutableStateOf(false) }
    val reading by rememberUpdatedState(on == CameraOn.BARCODE && !looking && !seen)
    val saw by rememberUpdatedState { code: String -> if (!seen) { seen = true; found(code) } }
    val controller = remember {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS or CameraController.IMAGE_CAPTURE)
        }
    }
    DisposableEffect(owner) {
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E, Barcode.FORMAT_QR_CODE).build(),
        )
        var over = false
        fun end() { if (!over) { over = true; broken() } }
        val main = ContextCompat.getMainExecutor(context)
        controller.setImageAnalysisAnalyzer(main) { image ->
            if (over || !reading) image.close() else look(scanner, image, { code -> if (!over && reading) saw(code) }, { if (reading) end() })
        }
        val zoomable = androidx.lifecycle.Observer<androidx.camera.core.ZoomState> { z -> zooms = listOf(1f, 2f, 3f).filter { it <= z.maxZoomRatio }.ifEmpty { listOf(1f) } }
        controller.zoomState.observe(owner, zoomable)
        controller.initializationFuture.addListener({
            if (!over) runCatching {
                controller.bindToLifecycle(owner)
                hasLight = controller.cameraInfo?.hasFlashUnit() == true
                ready = true
            }.onFailure { end() }
        }, main)
        onDispose { over = true; controller.zoomState.removeObserver(zoomable); controller.clearImageAnalysisAnalyzer(); controller.unbind(); scanner.close() }
    }
    // A label is read whole, at 1× and without the light, which shines back off the packet.
    LaunchedEffect(ready, on, zoom, light) {
        if (ready) { controller.setZoomRatio(if (on == CameraOn.BARCODE) zoom else 1f); if (hasLight) controller.enableTorch(light && on == CameraOn.BARCODE) }
    }
    FullScreenDialog(onClose, dark = true) {
        PacketFrame(
            on, { if (!busy) onTurn(it) }, isNew, looking, busy, zoom.coerceAtMost(zooms.last()), zooms, { zoom = it }, light, if (hasLight) ({ light = it }) else null, onClose, onNumber,
            onSnap = { box ->
                busy = true
                controller.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val picture = runCatching { image.use { upright(it, box) } }.getOrNull()
                        scope.launch {
                            val photo = picture?.let { b ->
                                try { LabelPhoto(b, OrderReader.words(b)) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                            }
                            busy = false; onPhoto(photo)
                        }
                    }
                    override fun onError(e: ImageCaptureException) { busy = false; onPhoto(null) }
                })
            }, onType,
        ) {
            AndroidView({ PreviewView(it).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; this.controller = controller } }, Modifier.fillMaxSize())
        }
    }
}

/** The photo the right way up, only what was in the [box] (parts of the screen) and a little around it. */
private fun upright(image: ImageProxy, box: Rect): Bitmap {
    val r = image.cropRect
    val b = image.toBitmap()
    val turn = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
    val x = r.left.coerceIn(0, b.width - 1); val y = r.top.coerceIn(0, b.height - 1)
    val all = Bitmap.createBitmap(b, x, y, r.width().coerceAtMost(b.width - x), r.height().coerceAtMost(b.height - y), turn, true)
    val left = ((box.left - 0.05f) * all.width).toInt().coerceIn(0, all.width - 1); val top = ((box.top - 0.03f) * all.height).toInt().coerceIn(0, all.height - 1)
    val right = ((box.right + 0.05f) * all.width).toInt().coerceIn(left + 1, all.width); val bottom = ((box.bottom + 0.03f) * all.height).toInt().coerceIn(top + 1, all.height)
    return Bitmap.createBitmap(all, left, top, right - left, bottom - top)
}

/** Looks for a barcode in one camera picture; with two in view, the one nearest the middle, where the box is. */
@OptIn(ExperimentalGetImage::class)
private fun look(scanner: BarcodeScanner, image: ImageProxy, onCode: (String) -> Unit, onBroken: () -> Unit) {
    val picture = image.image ?: return image.close()
    val turn = image.imageInfo.rotationDegrees
    val sideways = turn % 180 != 0
    val x = (if (sideways) image.height else image.width) / 2
    val y = (if (sideways) image.width else image.height) / 2
    scanner.process(InputImage.fromMediaImage(picture, turn))
        .addOnSuccessListener { codes ->
            // Of the square codes only a dish from another Plate counts; packets carry web links in theirs.
            codes.filter { b -> !b.rawValue.isNullOrBlank() && (b.format != Barcode.FORMAT_QR_CODE || DishShare.isCode(b.rawValue!!)) }
                .minByOrNull { b -> b.boundingBox?.let { kotlin.math.abs(it.centerX() - x) + kotlin.math.abs(it.centerY() - y) } ?: Int.MAX_VALUE }
                ?.let { onCode(it.rawValue!!) }
        }
        // The reader isn't on this phone yet: Google's own scanner still works.
        .addOnFailureListener { onBroken() }
        .addOnCompleteListener { image.close() }
}

/** The box, what to do, the Barcode or Label switch, and that side's buttons, over [picture]. [onLight] is null on a camera without one. */
@Composable
internal fun PacketFrame(
    on: CameraOn, onTurn: (CameraOn) -> Unit, isNew: Boolean, looking: Boolean, busy: Boolean,
    zoom: Float, zooms: List<Float>, onZoom: (Float) -> Unit, light: Boolean, onLight: ((Boolean) -> Unit)?,
    onClose: () -> Unit, onNumber: () -> Unit, onSnap: (Rect) -> Unit, onType: () -> Unit, picture: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().background(Night)) {
    val bars = on == CameraOn.BARCODE
    val above = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val below = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Bigger words need more room over the label's box.
    val words = 68.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    val turnTop = maxHeight - below - 224.dp
    val zoomTop = turnTop - 72.dp
    val wide = minOf(if (bars) 280.dp else 290.dp, maxWidth - 40.dp)
    val top = if (bars) minOf(maxHeight * 0.355f, zoomTop - 170.dp).coerceAtLeast(above + 64.dp) else above + 66.dp + words
    val high = if (bars) 150.dp else minOf(390.dp, turnTop - top - 20.dp).coerceAtLeast(110.dp)
    val left = (maxWidth - wide) / 2
    val part = Rect(left / maxWidth, top / maxHeight, (left + wide) / maxWidth, (top + high) / maxHeight)
    picture()
    Canvas(Modifier.fillMaxSize()) {
        val box = RoundRect(Rect(Offset(left.toPx(), top.toPx()), Size(wide.toPx(), high.toPx())), CornerRadius(22.dp.toPx()))
        drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addRoundRect(box) }, Color(if (bars) 0xB8140E11 else 0x99140E11))
        drawPath(Path().apply { addRoundRect(box) }, Frame, style = Stroke(3.dp.toPx()))
    }
    Column(
        Modifier.fillMaxWidth().height(top - 14.dp).padding(horizontal = 24.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val (say, more) = when {
            looking -> "Looking it up\u2026" to null
            busy -> "Reading it\u2026" to null
            bars -> "Fill the box with the bars" to "No bars on it? Tap Label"
            isNew -> "New barcode. Now its label" to "Plate keeps the barcode, so next time it\u2019s one scan"
            else -> "Fit the label in the box" to "Plate fills in the numbers"
        }
        Text(say, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White, textAlign = TextAlign.Center)
        if (more != null) Text(more, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE2CFD6), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp))
    }
    if (bars && zooms.size > 1) Row(Modifier.fillMaxWidth().offset(y = zoomTop), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        zooms.forEach { z ->
            val now = z == zoom
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(if (now) Color.White else Knob).selectable(now, role = Role.RadioButton) { onZoom(z) }.semantics { contentDescription = "Zoom ${z.toInt()} times" },
                contentAlignment = Alignment.Center,
            ) { Text("${z.toInt()}\u00d7", style = MaterialTheme.typography.titleSmall, color = if (now) Night else Color.White, maxLines = 1) }
        }
    }
    Row(Modifier.align(Alignment.TopCenter).offset(y = turnTop).widthIn(max = 280.dp).fillMaxWidth().clip(CircleShape).background(Knob).padding(4.dp).selectableGroup()) {
        CameraOn.entries.forEach { m ->
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(if (m == on) Color.White else Color.Transparent).selectable(m == on, role = Role.Tab) { onTurn(m) },
                contentAlignment = Alignment.Center,
            ) { Text(m.label, style = MaterialTheme.typography.titleMedium, color = if (m == on) Night else Color.White, maxLines = 1) }
        }
    }
    Row(
        Modifier.align(Alignment.BottomCenter).padding(bottom = below + 32.dp).fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (bars) {
            if (onLight != null) Pill(if (light) "Light on" else "Light off", light, Modifier.toggleable(light, role = Role.Switch, onValueChange = onLight))
            Pill("Type the number", false, Modifier.clickable(role = Role.Button, onClick = onNumber))
        } else {
            Box(
                Modifier.size(76.dp).clip(CircleShape).background(Frame).border(5.dp, Color.White, CircleShape)
                    .clickable(enabled = !busy, role = Role.Button) { onSnap(part) }.semantics { contentDescription = "Take the photo" },
                contentAlignment = Alignment.Center,
            ) { if (busy) CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 3.dp) }
            Pill("Type it", false, Modifier.clickable(role = Role.Button, onClick = onType))
        }
    }
    Box(
        Modifier.statusBarsPadding().padding(start = 14.dp, top = 12.dp).size(48.dp).clip(CircleShape).background(Knob).clickable(role = Role.Button, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
}

@Composable
private fun Pill(text: String, lit: Boolean, tap: Modifier) {
    Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (lit) Lamp else Knob).then(tap).padding(horizontal = 22.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = if (lit) Night else Color.White)
    }
}
