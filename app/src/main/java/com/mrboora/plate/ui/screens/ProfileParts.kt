package com.mrboora.plate.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboora.plate.data.Goal
import com.mrboora.plate.data.Selfies
import com.mrboora.plate.ui.components.SecureWhile
import com.mrboora.plate.ui.components.reduceMotion
import com.mrboora.plate.ui.components.rememberSelfie
import com.mrboora.plate.ui.components.rememberSelfieCover
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The selfies at the top of Profile: which days have one, and unlocking them (the selfie lock applies). */
class ProfilePhotos(
    /** Oldest first. */
    val days: List<Long>,
    val version: Int,
    val unlocked: Boolean,
    val locked: Boolean,
    val onUnlock: () -> Unit,
)

/** A soft blob: corner radii as shares of the width (x) and height (y), clockwise from top left. */
private class BlobShape(private val x: List<Float>, private val y: List<Float>) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        fun r(i: Int) = CornerRadius(x[i] * size.width, y[i] * size.height)
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, r(0), r(1), r(2), r(3)))
    }
}

private val bigRim = BlobShape(listOf(.58f, .42f, .46f, .54f), listOf(.46f, .52f, .48f, .54f))
private val bigIn = BlobShape(listOf(.52f, .48f, .50f, .50f), listOf(.46f, .48f, .52f, .54f))
private val smallRim = BlobShape(listOf(.46f, .54f, .58f, .42f), listOf(.54f, .44f, .56f, .46f))
private val smallIn = BlobShape(listOf(.50f, .50f, .44f, .56f), listOf(.52f, .46f, .54f, .48f))

private fun photoDay(day: Long): String {
    val now = LocalDate.now()
    val d = LocalDate.ofEpochDay(day)
    return when {
        d == now -> "Today"
        d.year == now.year -> d.format(DateTimeFormatter.ofPattern("MMM d"))
        else -> d.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
    }
}

/**
 * First photo, a pen-stroke arrow, latest photo (board ProfileV2, Boora's OK Dec 23). Blurred until
 * tapped, every time Profile opens; the screen stays out of screenshots while they show. With one
 * photo it stands alone until there's a second.
 */
@Composable
internal fun PhotoPair(photos: ProfilePhotos, goal: Goal, modifier: Modifier = Modifier) {
    val c = Plate.colors
    val first = photos.days.first()
    val latest = photos.days.last()
    val pair = first != latest
    // Its own tap, not only the app-wide unlock: a selfie opened on Today doesn't open these.
    var tapped by remember { mutableStateOf(false) }
    val shown = tapped && photos.unlocked
    SecureWhile(shown)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val s = maxWidth.value / 390f
        val rim = when (goal) { Goal.LOSE -> c.over; Goal.MAINTAIN -> c.good; Goal.GAIN -> c.water }
        Box(
            Modifier.fillMaxWidth().height((290 * s).dp)
                .clickable(onClickLabel = if (shown) "Hide photos" else "Show photos") {
                    if (shown) tapped = false else { tapped = true; if (!photos.unlocked) photos.onUnlock() }
                }
                .semantics { contentDescription = if (pair) "Your first and latest photos" else "Your first photo" },
        ) {
            Box(
                Modifier.offset((190 * s).dp).size((220 * s).dp, (236 * s).dp).clip(bigRim)
                    .background(Brush.linearGradient(listOf(c.peach, c.pink, c.lilac))),
            ) {
                BlobPhoto(latest, photos.version, shown, Modifier.offset((14 * s).dp, (18 * s).dp).size((178 * s).dp, (196 * s).dp).clip(bigIn))
            }
            if (pair) {
                Box(
                    Modifier.offset((18 * s).dp, (74 * s).dp).size((128 * s).dp, (138 * s).dp).clip(smallRim)
                        .background(Brush.linearGradient(listOf(lerp(rim, c.ground, .35f), rim))),
                ) {
                    BlobPhoto(first, photos.version, shown, Modifier.offset((9 * s).dp, (10 * s).dp).size((110 * s).dp, (118 * s).dp).clip(smallIn))
                }
                // Drawn once as Profile opens, like the stroke under the name.
                val still = reduceMotion()
                val pen0 = remember { Animatable(if (still) 1f else 0f) }
                LaunchedEffect(Unit) { pen0.animateTo(1f, tween(500, delayMillis = 300, easing = FastOutSlowInEasing)) }
                Canvas(Modifier.fillMaxSize()) {
                    val k = size.width / 390f
                    val line = Path().apply { moveTo(80 * k, 68 * k); cubicTo(94 * k, 28 * k, 146 * k, 16 * k, 180 * k, 46 * k) }
                    val head = Path().apply { moveTo(164 * k, 45 * k); lineTo(182 * k, 47 * k); lineTo(179 * k, 29 * k) }
                    val pen = Stroke(4 * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val whole = PathMeasure().apply { setPath(line, false) }
                    val part = Path()
                    whole.getSegment(0f, whole.length * pen0.value, part, true)
                    drawPath(part, c.accent, style = pen)
                    if (pen0.value >= 1f) drawPath(head, c.accent, style = pen)
                }
                PhotoLabel(first, "first", Modifier.offset((8 * s).dp, (216 * s).dp).width((148 * s).dp))
            }
            PhotoLabel(latest, if (pair) "latest" else "first", Modifier.offset((200 * s).dp, (242 * s).dp).width((180 * s).dp))
            if (!shown) Text(
                if (photos.locked) "Unlock to see" else "Tap to see",
                style = MaterialTheme.typography.labelLarge, color = c.ground,
                modifier = Modifier.offset((206 * s).dp, (172 * s).dp).clip(CircleShape).background(c.ink).padding(horizontal = 15.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun BlobPhoto(day: Long, version: Int, shown: Boolean, modifier: Modifier) {
    val cover = rememberSelfieCover(day, version)
    val full = if (shown) rememberSelfie(day, Selfies.MAX_SIDE / 2, version) else null
    // Blurred to sharp in 300 ms: the sharp photo fades in over its blurred cover.
    val clear by animateFloatAsState(if (full != null) 1f else 0f, tween(if (reduceMotion()) 0 else 300), label = "sharp")
    Box(modifier.background(Plate.colors.track)) {
        cover?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium) }
        full?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium, alpha = clear) }
    }
}

@Composable
private fun PhotoLabel(day: Long, word: String, modifier: Modifier) {
    val c = Plate.colors
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = c.ink, fontWeight = FontWeight.SemiBold)) { append(photoDay(day)) }
            append(" $word")
        },
        style = MaterialTheme.typography.bodySmall, color = c.muted, textAlign = TextAlign.Center, modifier = modifier,
    )
}

/** One of Profile's pop-ups: a title, a close button and what it holds, over the page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Plate.colors.card, contentColor = Plate.colors.ink,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = PosterType.section)
                IconButton(onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }
            content()
        }
    }
}

/** A row that opens a pop-up: its name, what it's set to, and an arrow. */
@Composable
internal fun OpenRow(label: String, value: String = "", last: Boolean = false, labelColor: Color = Plate.colors.ink, washed: Boolean = false, onClick: () -> Unit) {
    val c = Plate.colors
    val wash by animateColorAsState(c.good.copy(alpha = if (washed) 0.14f else 0f), tween(400), label = "just changed")
    Column(Modifier.background(wash)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            // The name keeps to one line and the value takes the rest; large text shares the row.
            val one = androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.25f && value.isNotEmpty()
            Text(label, if (one) Modifier else Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = labelColor)
            if (value.isNotEmpty()) Text(
                value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.muted,
                textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = c.accent)
        }
        if (!last) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.line)
    }
}

/** A line of numbers in a pop-up. */
@Composable
internal fun SheetLine(label: String, value: String, color: Color = Plate.colors.ink) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(value, style = PosterType.number.copy(fontSize = 21.sp, lineHeight = 22.sp), color = color)
        }
        HorizontalDivider(color = Plate.colors.line)
    }
}

/** A small number with its unit under it. */
@Composable
internal fun Stat(value: String, unit: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(Plate.colors.card).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = PosterType.number.copy(fontSize = 22.sp, lineHeight = 24.sp), maxLines = 1)
        Text(unit, style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted, textAlign = TextAlign.Center)
    }
}
