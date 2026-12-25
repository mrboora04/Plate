package com.mrboora.plate.ui.components

import androidx.compose.runtime.LaunchedEffect
import com.mrboora.plate.data.SelfieAlign
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.animation.animateContentSize
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.SegmentedButton
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.window.DialogProperties
import com.mrboora.plate.data.Selfies
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Loads [day]'s selfie at [maxPx] off the main thread; reloads when [version] changes. */
@Composable
fun rememberSelfie(day: Long, maxPx: Int, version: Int): Bitmap? {
    val context = LocalContext.current
    return produceState<Bitmap?>(null, day, maxPx, version) {
        value = withContext(Dispatchers.IO) { Selfies.load(context, day, maxPx) }
    }.value
}

/** Loads [day]'s frosted cover (see [Selfies.cover]) off the main thread. */
@Composable
fun rememberSelfieCover(day: Long, version: Int = 0): Bitmap? {
    val context = LocalContext.current
    return produceState<Bitmap?>(null, day, version) {
        value = withContext(Dispatchers.IO) { Selfies.cover(context, day) }
    }.value
}

/** Keeps the screen out of screenshots and the recent-apps preview while a selfie is showing. */
@Composable
fun SecureWhile(active: Boolean) {
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(active) {
        if (active) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (active) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

/**
 * Asks for the phone's screen lock if the selfie lock is on, then calls back.
 * Returns the function to call when the user wants to see their selfies.
 */
@Composable
fun rememberSelfieUnlock(locked: Boolean, onUnlocked: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) onUnlocked()
    }
    return {
        val intent = if (locked) Selfies.unlockIntent(context) else null
        if (intent == null) onUnlocked() else launcher.launch(intent)
    }
}

/** The camera app, asked to start with the front camera (most camera apps honour one of these). */
private class FrontCamera : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent = super.createIntent(context, input)
        .putExtra("android.intent.extras.CAMERA_FACING", 1)
        .putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
        .putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
}

/** Opens the camera; selfies are taken on the day, not picked from the gallery. */
class SelfieTakers(val takePhoto: () -> Unit)

@Composable
fun rememberSelfieTakers(onCaptured: () -> Unit, onNoCamera: () -> Unit, onRefused: () -> Unit = onNoCamera): SelfieTakers {
    val context = LocalContext.current
    val camera = rememberLauncherForActivityResult(FrontCamera()) { ok -> if (ok) onCaptured() }
    var tips by remember { mutableStateOf(false) }
    fun launch() {
        try {
            camera.launch(Selfies.captureUri(context))
        } catch (e: ActivityNotFoundException) {
            onNoCamera()
        }
    }
    // Once an app asks for the camera itself (the label scan), Android wants its yes for the camera app too.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) launch() else onRefused() }
    fun open() {
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) launch()
        else ask.launch(android.Manifest.permission.CAMERA)
    }
    // Tips first (photos taken the same way line up best), until "Don't show again".
    if (tips) SelfieTips(onDismiss = { tips = false }, onCamera = { tips = false; open() })
    return remember(camera) {
        SelfieTakers(takePhoto = { if (Selfies.tipsHidden(context)) open() else tips = true })
    }
}

private fun shortDay(day: Long): String {
    val today = LocalDate.now().toEpochDay()
    return when (day) {
        today -> "Today"
        today - 1 -> "Yesterday"
        else -> LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("MMM d"))
    }
}

/** A selfie that is blurred until [revealed]; tapping the cover asks to reveal. */
@Composable
fun SelfiePicture(day: Long, version: Int, revealed: Boolean, locked: Boolean, onReveal: () -> Unit, modifier: Modifier = Modifier, badge: Boolean = true) {
    val c = Plate.colors
    val cover = rememberSelfieCover(day, version)
    val full = if (revealed) rememberSelfie(day, Selfies.MAX_SIDE, version) else null
    Box(
        modifier.clip(RoundedCornerShape(if (badge) 22.dp else 12.dp)).background(c.track)
            .then(if (!revealed) Modifier.clickable(onClickLabel = "Show selfie", onClick = onReveal) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val shown = full ?: cover
        if (shown != null) {
            Image(
                shown.asImageBitmap(), contentDescription = if (revealed) "Selfie, ${shortDay(day)}" else null,
                contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium, modifier = Modifier.fillMaxSize(),
            )
        }
        if (!revealed && badge) {
            Row(
                Modifier.clip(CircleShape).background(c.card.copy(alpha = 0.85f)).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (locked) Icons.Rounded.Lock else Icons.Rounded.Visibility, null, Modifier.size(18.dp), tint = c.ink)
                Spacer(Modifier.width(8.dp))
                Text(if (locked) "Unlock to see" else "Tap to see", style = MaterialTheme.typography.labelLarge, color = c.ink)
            }
        }
    }
}

/**
 * Today's card, built like the Meals card: a poster title, a line under it and one round
 * camera button. With a photo, a small frosted thumbnail; tap it to see the photo full size.
 * Camera only: a selfie is taken on the day, not picked from the gallery.
 */
@Composable
fun SelfieCard(
    day: Long,
    has: Boolean,
    version: Int,
    revealed: Boolean,
    locked: Boolean,
    canCompare: Boolean,
    takers: SelfieTakers,
    onReveal: () -> Unit,
    onHide: () -> Unit,
    onCompare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Plate.colors
    val isToday = day == LocalDate.now().toEpochDay()
    var confirmDelete by remember { mutableStateOf(false) }
    SecureWhile(has && revealed)
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this selfie?") },
            text = { Text("It's only on this phone, so it can't be brought back.") },
            confirmButton = { TextButton({ confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Keep") } },
        )
    }
    PlateCard(modifier.animateContentSize(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("SELFIE OF THE DAY", style = PosterType.section)
                Text(
                    if (has) "${shortDay(day)} · only on this phone" else "One photo a day · only on this phone",
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
            }
            if (isToday) {
                FilledTonalIconButton(takers.takePhoto) {
                    Icon(Icons.Rounded.CameraAlt, if (has) "Retake selfie" else "Take selfie")
                }
            }
        }
        if (has) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = c.line)
            if (!revealed) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = "Show selfie", onClick = onReveal).padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SelfiePicture(day, version, revealed = false, locked = locked, onReveal = onReveal, modifier = Modifier.size(56.dp), badge = false)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (locked) "Unlock to see" else "Tap to see", style = MaterialTheme.typography.titleSmall)
                        Text("Blurred so no one sees it by accident", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    Icon(if (locked) Icons.Rounded.Lock else Icons.Rounded.Visibility, null, tint = c.muted, modifier = Modifier.padding(end = 8.dp))
                }
            } else {
                SelfiePicture(day, version, revealed = true, locked = false, onReveal = {}, modifier = Modifier.fillMaxWidth().aspectRatio(4f / 5f))
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canCompare) {
                        TextButton(onCompare) {
                            Icon(Icons.Rounded.Compare, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Compare")
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onHide) { Icon(Icons.Rounded.VisibilityOff, "Hide selfie", tint = c.muted) }
                    IconButton({ confirmDelete = true }) { Icon(Icons.Rounded.Delete, "Delete selfie", tint = c.muted) }
                }
            }
        }
    }
}

/**
 * Before and after, one over the other: drag the handle to wipe between them.
 * Pick any two days from the strips below.
 */
@Composable
fun SelfieCompare(days: List<Long>, version: Int, onDismiss: () -> Unit) {
    if (days.size < 2) return
    val c = Plate.colors
    var before by remember { mutableStateOf(days.first()) }
    var after by remember { mutableStateOf(days.last()) }
    var split by remember { mutableFloatStateOf(0.5f) }
    var fade by remember { mutableStateOf(false) }
    var mix by remember { mutableFloatStateOf(0.5f) }
    var lineUp by remember { mutableStateOf(true) }
    var picked by remember { mutableStateOf(false) }
    var tips by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // The user's own fine-tunes, by photo; [adjusting] is the one being changed in Adjust.
    val tweaks = remember { androidx.compose.runtime.mutableStateMapOf<Long, SelfieAlign.Tweak>() }
    fun tweakOf(d: Long) = tweaks.getOrPut(d) { Selfies.tweak(context, d) }
    var adjusting by remember { mutableStateOf<SelfieAlign.Tweak?>(null) }
    // Where the eyes are in each photo (found once, in the background, newest first).
    val found = remember { androidx.compose.runtime.mutableStateMapOf<Long, Found>() }
    LaunchedEffect(days, version) {
        for (d in days.reversed()) {
            if (d in found) continue
            found[d] = Found(withContext(Dispatchers.IO) { Selfies.load(context, d, 640)?.let(SelfieAlign::eyes) })
            // Start with two photos of the same kind: the newest, and the first one like it.
            if (!picked && after in found) {
                val kind = SelfieAlign.kind(found[after]?.eyes)
                days.firstOrNull { it != after && it in found && SelfieAlign.kind(found[it]?.eyes) == kind }
                    ?.takeIf { SelfieAlign.kind(found[before]?.eyes) != kind || before !in found }
                    ?.let { before = it }
            }
        }
    }
    fun kindOf(d: Long) = found[d]?.let { SelfieAlign.kind(it.eyes) }
    SecureWhile(true)
    Dialog({ if (adjusting != null) adjusting = null else onDismiss() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // The dialog has its own window; keep it out of screenshots too.
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            onDispose { }
        }
        val afterPic = rememberSelfie(after, Selfies.MAX_SIDE, version)?.asImageBitmap()
        val beforePic = rememberSelfie(before, Selfies.MAX_SIDE, version)?.asImageBitmap()
        val bEyes = found[before]?.eyes
        val aEyes = found[after]?.eyes
        Column(Modifier.fillMaxSize().background(c.ground).statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
            val editing = adjusting
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (editing != null) {
                        Text("ADJUST ${shortDay(after).uppercase()}", style = PosterType.title)
                        Text("${shortDay(before)} shows faintly on top. Move ${shortDay(after)} until they match.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    } else {
                        Text("BEFORE / AFTER", style = PosterType.title)
                        val gap = kotlin.math.abs((after - before).toInt())
                        Text(if (gap == 0) "Same day" else "$gap day${if (gap == 1) "" else "s"} apart", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                if (editing == null) IconButton(onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }
            Spacer(Modifier.height(10.dp))
            if (editing == null) {
                // Slide: a line you drag across. Fade: one photo melts into the other.
                androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("Slide", "Fade").forEachIndexed { i, label ->
                        SegmentedButton(
                            selected = fade == (i == 1), onClick = { fade = i == 1 },
                            shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(label) }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.track)
                    .then(
                        if (editing != null) Modifier.pointerInput(before, after) {
                            // Pinch: size · drag: move · twist: tilt. All on the after photo.
                            detectTransformGestures { _, pan, zoom, turn ->
                                val t = adjusting ?: return@detectTransformGestures
                                val f = frame(beforePic, afterPic, bEyes, aEyes, true, size.width.toFloat(), size.height.toFloat())
                                adjusting = t.copy(
                                    scale = (t.scale * zoom).coerceIn(0.3f, 3f), degrees = t.degrees + turn,
                                    dx = t.dx + pan.x / f.unit, dy = t.dy + pan.y / f.unit,
                                )
                            }
                        } else if (!fade) Modifier
                            .pointerInput(Unit) { detectTapGestures { split = (it.x / size.width).coerceIn(0f, 1f) } }
                            .pointerInput(Unit) { detectDragGestures { change, _ -> split = (change.position.x / size.width).coerceIn(0f, 1f) } }
                        else Modifier,
                    )
                    .semantics {
                        contentDescription = if (editing != null) "Adjust ${shortDay(after)}: pinch to resize, drag to move, twist to turn"
                        else "Before ${shortDay(before)} and after ${shortDay(after)}" + if (fade) "" else ", drag sideways to compare"
                    },
            ) {
                val lined = lineUp || editing != null
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    val f = frame(beforePic, afterPic, bEyes, aEyes, lined, w, h)
                    val t = editing ?: if (lined) tweakOf(after) else SelfieAlign.Tweak()
                    when {
                        editing != null -> {
                            if (afterPic != null && f.after != null) tweaked(afterPic, f.after, t, f)
                            if (beforePic != null && f.before != null) photo(beforePic, f.before, 0.45f)
                            // Guides through the before photo's eyes.
                            val guide = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                            drawLine(Color.White, androidx.compose.ui.geometry.Offset(0f, f.pivot.y), androidx.compose.ui.geometry.Offset(w, f.pivot.y), 2.5f, pathEffect = guide)
                            drawLine(Color.White, androidx.compose.ui.geometry.Offset(f.pivot.x, 0f), androidx.compose.ui.geometry.Offset(f.pivot.x, h), 2.5f, pathEffect = guide)
                        }
                        fade -> {
                            if (afterPic != null && f.after != null) tweaked(afterPic, f.after, t, f)
                            if (beforePic != null && f.before != null) photo(beforePic, f.before, 1f - mix)
                        }
                        else -> {
                            if (afterPic != null && f.after != null) tweaked(afterPic, f.after, t, f)
                            if (beforePic != null && f.before != null) clipRect(right = w * split) { photo(beforePic, f.before, 1f) }
                        }
                    }
                }
                if (editing != null) {
                    Tag("Pinch · drag · twist", Modifier.align(Alignment.TopStart).padding(12.dp))
                } else {
                    if (!fade) {
                        val x = maxWidth * split
                        Box(Modifier.offset(x = x - 1.5.dp).width(3.dp).fillMaxHeight().background(c.card))
                        Box(
                            Modifier.align(Alignment.CenterStart).offset(x = x - 22.dp).size(44.dp).clip(CircleShape).background(c.card),
                            contentAlignment = Alignment.Center,
                        ) { Text("‹ ›", style = PosterType.section.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize), color = c.ink) }
                    }
                    Tag(shortDay(before), Modifier.align(Alignment.TopStart).padding(12.dp))
                    Tag(shortDay(after), Modifier.align(Alignment.TopEnd).padding(12.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            if (editing != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Size ${(editing.scale * 100).roundToInt()}% · Turn ${"%+d".format(editing.degrees.roundToInt())}°",
                        style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.weight(1f),
                    )
                    TextButton({ adjusting = SelfieAlign.Tweak() }) { Text("Reset") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton({ adjusting = null }, Modifier.weight(1f)) { Text("Cancel") }
                    Button({
                        Selfies.setTweak(context, after, editing); tweaks[after] = editing; lineUp = true; adjusting = null
                    }, Modifier.weight(1f)) { Text("Save") }
                }
                Text(
                    "Saved with ${shortDay(after)}: used whenever it's lined up on another photo. The photo itself isn't changed.",
                    style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp),
                )
                return@Column
            }
            if (fade) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(shortDay(before), style = MaterialTheme.typography.labelMedium)
                    androidx.compose.material3.Slider(mix, { mix = it }, Modifier.weight(1f).padding(horizontal = 10.dp).semantics { contentDescription = "Fade between the photos" })
                    Text(shortDay(after), style = MaterialTheme.typography.labelMedium)
                }
            }
            // Line up: on by default; off shows both photos just as they were taken.
            val bothFaces = bEyes != null && aEyes != null
            val sameKind = kindOf(before) == kindOf(after)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Line up by the eyes", style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            before !in found || after !in found -> "Finding faces…"
                            !bothFaces -> "No face found in one photo. Use Adjust to line them up yourself"
                            !sameKind -> "A face photo and a body photo: pick two of the same kind"
                            lineUp && !tweakOf(after).isNone -> "Lined up, with your adjustment. Photos aren't changed"
                            lineUp -> "Same spot, same size. Your photos aren't changed"
                            else -> "Shown as taken"
                        },
                        style = MaterialTheme.typography.bodySmall, color = c.muted,
                    )
                }
                Switch(lineUp, { lineUp = it }, enabled = bothFaces || !tweakOf(after).isNone)
            }
            // Lining up by the eyes makes both the same size, even if one was taken much closer.
            if (lineUp && sameKind) SelfieAlign.distanceGap(bEyes, aEyes)?.let { pct ->
                Text(
                    "These were taken from different distances (one about $pct% closer). Sizes are matched by your eyes, so compare shape, not how big you look.",
                    style = MaterialTheme.typography.bodySmall, color = c.ink,
                    modifier = Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card).padding(10.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ tips = true }, contentPadding = PaddingValues(0.dp)) { Text("Photo tips") }
                Spacer(Modifier.weight(1f))
                Text("Not lined up right?", style = MaterialTheme.typography.bodySmall, color = c.muted)
                TextButton({ adjusting = tweakOf(after) }, enabled = beforePic != null && afterPic != null) { Text("Adjust") }
            }
            DayStrip("Before", days, before, ::kindOf) { before = it; picked = true }
            Spacer(Modifier.height(6.dp))
            DayStrip("After", days, after, ::kindOf) { after = it; picked = true }
        }
        if (tips) SelfieTips(onDismiss = { tips = false }, onCamera = null, revealed = true)
    }
}

/** Where both photos sit in the view, the point the after photo turns and grows around, and one eye distance in px. */
private class Frame(val before: SelfieAlign.Place?, val after: SelfieAlign.Place?, val pivot: androidx.compose.ui.geometry.Offset, val unit: Float)

private fun frame(
    beforePic: androidx.compose.ui.graphics.ImageBitmap?, afterPic: androidx.compose.ui.graphics.ImageBitmap?,
    bEyes: SelfieAlign.Eyes?, aEyes: SelfieAlign.Eyes?, lineUp: Boolean, w: Float, h: Float,
): Frame {
    val b = beforePic?.let { SelfieAlign.fill(it.width, it.height, w, h) }
    val matched = if (lineUp && beforePic != null && afterPic != null)
        SelfieAlign.match(bEyes, beforePic.width, beforePic.height, aEyes, afterPic.width, afterPic.height, w, h) else null
    val a = matched ?: afterPic?.let { SelfieAlign.fill(it.width, it.height, w, h) }
    return if (matched != null && b != null && bEyes != null && beforePic != null) Frame(
        b, a, androidx.compose.ui.geometry.Offset(b.dx + bEyes.x * beforePic.width * b.scale, b.dy + bEyes.y * beforePic.height * b.scale),
        (bEyes.apart * beforePic.width * b.scale).coerceAtLeast(1f),
    ) else Frame(b, a, androidx.compose.ui.geometry.Offset(w / 2f, h / 2f), w)
}

/** The after photo in place, with the user's fine-tune: moved, turned and sized around the eyes. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.tweaked(
    img: androidx.compose.ui.graphics.ImageBitmap, p: SelfieAlign.Place, t: SelfieAlign.Tweak, f: Frame,
) {
    if (t.isNone) { photo(img, p, 1f); return }
    withTransform({
        translate(t.dx * f.unit, t.dy * f.unit)
        rotate(t.degrees, f.pivot)
        scale(t.scale, t.scale, f.pivot)
    }) { photo(img, p, 1f) }
}

/**
 * How to take selfies that line up: shown once before the camera opens ([onCamera]), and any
 * time from Compare's "Photo tips" (no camera button then).
 *
 * The last selfie is shown as a reference only when the photos are already [revealed] (Compare).
 * Otherwise it gets the same frosted cover as the selfie card, so the tips never show a face
 * the user has hidden. Either way the dialog's window is kept out of screenshots.
 */
@Composable
fun SelfieTips(onDismiss: () -> Unit, onCamera: (() -> Unit)?, revealed: Boolean = false) {
    val c = Plate.colors
    val context = LocalContext.current
    val last = remember { Selfies.days(context).lastOrNull() }
    var hide by remember { mutableStateOf(false) }
    Dialog(onDismiss) {
        // The dialog has its own window; keep it out of screenshots and the recent-apps preview.
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            onDispose { }
        }
        Column(Modifier.clip(RoundedCornerShape(28.dp)).background(c.card).padding(20.dp)) {
            Text(if (onCamera != null) "TAKE A SELFIE" else "PHOTO TIPS", style = PosterType.title)
            Text("Photos taken the same way line up best.", style = MaterialTheme.typography.bodySmall, color = c.muted)
            if (last != null && !Selfies.locked(context)) {
                val pic = (if (revealed) rememberSelfie(last, 480, 0) else rememberSelfieCover(last))?.asImageBitmap()
                if (pic != null) Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(150.dp).clip(RoundedCornerShape(18.dp)).background(c.track)) {
                    androidx.compose.foundation.Image(
                        pic, null, Modifier.fillMaxSize().alpha(0.6f),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                    Tag("Your last one: ${shortDay(last)}", Modifier.align(Alignment.TopStart).padding(10.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            listOf(
                "Same distance: arm straight, or the same spot at the mirror",
                "Phone at eye level, not from below or above",
                "Same light, about the same time of day",
                "Look straight at the phone, head level, whole head in the frame",
            ).forEach { line ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("•", color = c.accent, modifier = Modifier.width(16.dp))
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (onCamera != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(hide, { hide = it })
                    Text("Don't show again", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Button({ if (hide) Selfies.hideTips(context); onCamera() }) { Text("Open camera") }
                }
            } else Row { Spacer(Modifier.weight(1f)); TextButton(onDismiss) { Text("Got it") } }
        }
    }
}

@Composable
private fun Tag(text: String, modifier: Modifier) {
    Text(
        text.uppercase(), style = PosterType.index, color = Plate.colors.onDay,
        modifier = modifier.clip(CircleShape).background(Plate.colors.dayOver).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun DayStrip(label: String, days: List<Long>, selected: Long, kindOf: (Long) -> SelfieAlign.Kind?, onPick: (Long) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Eyebrow(label, Modifier.width(56.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(days.reversed(), key = { it }) { d ->
                // "Nov 20 · Face" / "Nov 21 · Body", so it's easy to pick two alike.
                FilterChip(d == selected, { onPick(d) }, label = { Text(shortDay(d) + (kindOf(d)?.let { " · ${it.label}" } ?: "")) })
            }
        }
    }
}

/** What the face finder found in one photo (null eyes: no face). */
private class Found(val eyes: SelfieAlign.Eyes?)

/** Draws a photo scaled and moved into place. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.photo(img: androidx.compose.ui.graphics.ImageBitmap, p: SelfieAlign.Place, alpha: Float) {
    drawImage(
        img, dstOffset = androidx.compose.ui.unit.IntOffset(p.dx.toInt(), p.dy.toInt()),
        dstSize = androidx.compose.ui.unit.IntSize((img.width * p.scale).toInt(), (img.height * p.scale).toInt()),
        alpha = alpha, filterQuality = FilterQuality.Medium,
    )
}

/** What Profile's Selfies pop-up holds. */
@Composable
fun SelfieSettings(
    count: Int,
    locked: Boolean,
    canLock: Boolean,
    reminder: Boolean,
    reminderHour: Int,
    onLock: (Boolean) -> Unit,
    onReminder: (Boolean, Int) -> Unit,
    onDeleteAll: () -> Unit,
    modifier: Modifier = Modifier,
    onCompare: () -> Unit = {},
) {
    val c = Plate.colors
    var confirm by remember { mutableStateOf(false) }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete all $count selfies?") },
            text = { Text("They're only on this phone, so they can't be brought back.") },
            confirmButton = { TextButton({ confirm = false; onDeleteAll() }) { Text("Delete all") } },
            dismissButton = { TextButton({ confirm = false }) { Text("Keep") } },
        )
    }
    Column(modifier) {
        Text(
            if (count == 0) "No photos yet. Take one from Today." else "$count photo${if (count == 1) "" else "s"}, only on this phone.",
            style = MaterialTheme.typography.bodyMedium, color = c.muted,
        )
        Spacer(Modifier.height(8.dp))
        SettingRow(
            "Lock with screen lock",
            if (canLock) "Ask for your PIN, pattern or fingerprint before showing them" else "Set a screen lock on your phone to use this",
            locked, canLock, onLock,
        )
        SettingRow("Daily reminder", "Only if you haven't taken today's", reminder, true) { onReminder(it, reminderHour) }
        if (reminder) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(7, 9, 12, 19).forEach { h ->
                    FilterChip(h == reminderHour, { onReminder(true, h) }, label = {
                        Text(if (h < 12) "$h AM" else if (h == 12) "12 PM" else "${h - 12} PM")
                    })
                }
            }
        }
        if (count > 0) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (count > 1) OutlinedButton(onCompare, Modifier.weight(1f)) { Text("Compare two days") }
            OutlinedButton({ confirm = true }, Modifier.weight(1f)) { Text("Delete all", color = c.over) }
        }
    }
}

@Composable
private fun SettingRow(title: String, detail: String, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
        }
        // Off stays easy to see on the dark theme (the default outline was almost the card's colour).
        val c = Plate.colors
        Switch(
            on, onChange, enabled = enabled,
            colors = androidx.compose.material3.SwitchDefaults.colors(uncheckedThumbColor = c.muted, uncheckedBorderColor = c.muted, uncheckedTrackColor = c.card),
        )
    }
}

/** Progress card: how many selfies, and the way into Compare. */
@Composable
fun SelfieProgressCard(days: List<Long>, onCompare: () -> Unit, modifier: Modifier = Modifier) {
    if (days.size < 2) return
    val c = Plate.colors
    PlateCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SELFIES", style = PosterType.section)
                val span = (days.last() - days.first()).toInt()
                Text(
                    "${days.size} photos over ${span + 1} days, since ${shortDay(days.first())}",
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
            }
            Button(onCompare) {
                Icon(Icons.Rounded.Compare, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Compare")
            }
        }
    }
}
