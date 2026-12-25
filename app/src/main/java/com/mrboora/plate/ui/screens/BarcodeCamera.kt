package com.mrboora.plate.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import com.mrboora.plate.ui.components.FullScreenDialog

// The camera is dark in both themes, with the board's own shades.
private val Night = Color(0xFF1F1A1D)
private val Knob = Color(0xFF3A2E34)
private val Frame = Color(0xFFFF7AA8)
private val Lamp = Color(0xFFFFD9A0)

/**
 * Plate's own barcode camera (board CanDigits, "A tighter camera for cans"): one small box to fill
 * with the bars, zoom, and a light. [onNoCamera]: not allowed or not working, so the caller uses
 * Google's scanner as before.
 */
@Composable
internal fun BarcodeCamera(onClose: () -> Unit, onNoCamera: () -> Unit, onCode: (String) -> Unit) {
    val context = LocalContext.current
    var may by remember { mutableStateOf(cameraAllowed(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> may = ok; if (!ok) onNoCamera() }
    LaunchedEffect(Unit) { if (!may) ask.launch(Manifest.permission.CAMERA) }
    if (!may) return

    val owner = LocalLifecycleOwner.current
    val found by rememberUpdatedState(onCode)
    val broken by rememberUpdatedState(onNoCamera)
    var zoom by remember { mutableFloatStateOf(2f) }
    var zooms by remember { mutableStateOf(listOf(1f, 2f, 3f)) }
    var light by remember { mutableStateOf(false) }
    var hasLight by remember { mutableStateOf(false) }
    val controller = remember {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        }
    }
    DisposableEffect(owner) {
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E, Barcode.FORMAT_QR_CODE).build(),
        )
        // One answer only, whichever comes first.
        var over = false
        fun end(then: () -> Unit) { if (!over) { over = true; then() } }
        val main = ContextCompat.getMainExecutor(context)
        controller.setImageAnalysisAnalyzer(main) { image -> look(scanner, image, { code -> end { found(code) } }, { end { broken() } }) }
        val zoomable = androidx.lifecycle.Observer<androidx.camera.core.ZoomState> { z -> zooms = listOf(1f, 2f, 3f).filter { it <= z.maxZoomRatio }.ifEmpty { listOf(1f) } }
        controller.zoomState.observe(owner, zoomable)
        controller.initializationFuture.addListener({
            if (!over) runCatching {
                controller.bindToLifecycle(owner)
                hasLight = controller.cameraInfo?.hasFlashUnit() == true
                controller.setZoomRatio(zoom)
            }.onFailure { end { broken() } }
        }, main)
        onDispose { over = true; controller.zoomState.removeObserver(zoomable); controller.clearImageAnalysisAnalyzer(); controller.unbind(); scanner.close() }
    }
    FullScreenDialog(onClose, dark = true) {
        BarcodeFrame(
            zoom.coerceAtMost(zooms.last()), zooms, { zoom = it; controller.setZoomRatio(it) },
            light, if (hasLight) ({ light = it; controller.enableTorch(it) }) else null, onClose,
        ) {
            AndroidView({ PreviewView(it).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; this.controller = controller } }, Modifier.fillMaxSize())
        }
    }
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

/** The box, what to do, zoom and light, over [picture]. [onLight] is null on a camera without one. */
@Composable
internal fun BarcodeFrame(
    zoom: Float, zooms: List<Float>, onZoom: (Float) -> Unit, light: Boolean, onLight: ((Boolean) -> Unit)?, onClose: () -> Unit, picture: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().background(Night)) {
    val wide = minOf(280.dp, maxWidth - 40.dp)
    val top = maxHeight * 0.355f
    val high = 150.dp
    picture()
    Canvas(Modifier.fillMaxSize()) {
        val box = RoundRect(Rect(Offset((size.width - wide.toPx()) / 2, top.toPx()), Size(wide.toPx(), high.toPx())), CornerRadius(22.dp.toPx()))
        drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addRoundRect(box) }, Color(0xB8140E11))
        drawPath(Path().apply { addRoundRect(box) }, Frame, style = Stroke(3.dp.toPx()))
    }
    Box(Modifier.fillMaxWidth().height(top - 24.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.BottomCenter) {
        Text("Fill the box with the bars", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White, textAlign = TextAlign.Center)
    }
    Row(Modifier.fillMaxWidth().offset(y = top + high + 34.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        if (zooms.size > 1) zooms.forEach { z ->
            val on = z == zoom
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(if (on) Color.White else Knob).selectable(on, role = Role.RadioButton) { onZoom(z) }.semantics { contentDescription = "Zoom ${z.toInt()} times" },
                contentAlignment = Alignment.Center,
            ) { Text("${z.toInt()}\u00d7", style = MaterialTheme.typography.titleSmall, color = if (on) Night else Color.White, maxLines = 1) }
        }
    }
    Box(
        Modifier.statusBarsPadding().padding(start = 14.dp, top = 12.dp).size(48.dp).clip(CircleShape).background(Knob).clickable(role = Role.Button, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
    if (onLight != null) Box(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 40.dp).heightIn(min = 48.dp).clip(CircleShape).background(if (light) Lamp else Knob)
            .toggleable(light, role = Role.Switch, onValueChange = onLight).padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(if (light) "Light on" else "Light off", style = MaterialTheme.typography.titleSmall, color = if (light) Night else Color.White) }
}
