package com.mrboora.plate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mrboora.plate.data.MissedWords.Word
import com.mrboora.plate.ui.theme.Plate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/** "Words Plate missed" on Profile: the list, changing it, and writing the email. */
class MissedList(
    val words: List<Word>,
    val onChange: (List<Word>) -> Unit,
    /** Opens the email; false when there is no email app. */
    val onEmail: (List<Word>) -> Boolean,
    /** The app's own message with Undo, for when the pop-up has closed. */
    val onSay: (text: String, undo: List<Word>?) -> Unit,
)

private enum class MissedStep { LIST, SEND, SENDING, SENT }

private fun whenSaid(w: Word, today: LocalDate): String {
    val day = Instant.ofEpochMilli(w.at).atZone(ZoneId.systemDefault()).toLocalDate()
    val at = when (day) { today -> "today"; today.minusDays(1) -> "yesterday"; else -> day.format(DateTimeFormatter.ofPattern("MMM d")) }
    return when {
        w.none -> "You tapped “None of these”, $at"
        w.times > 1 -> "Not found, ${w.times} times"
        else -> "Not found, $at"
    }
}

@Composable
internal fun MissedWordsSheet(list: MissedList, onClose: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(MissedStep.LIST) }
    var undo by remember { mutableStateOf<Pair<String, List<Word>>?>(null) }
    val words = list.words
    fun change(now: List<Word>, said: String) {
        if (now.isEmpty()) { onClose(); list.onSay(said, words) } else undo = said to words
        list.onChange(now)
    }
    LaunchedEffect(undo) { if (undo != null) { delay(6000); undo = null } }
    // Back from the email app: ask whether it went.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && step == MissedStep.SENDING) step = MissedStep.SENT }
        lifecycle.addObserver(watch); onDispose { lifecycle.removeObserver(watch) }
    }
    when (step) {
        MissedStep.LIST -> ProfileSheet("Words Plate missed", onClose) {
            Sub("Foods you typed that Plate couldn’t find. They stay on this phone unless you send them.")
            Box {
                val today = LocalDate.now()
                words.forEachIndexed { i, w ->
                    if (i > 0) HorizontalDivider(color = Plate.colors.line)
                    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(w.typed, style = MaterialTheme.typography.titleMedium)
                            Text(whenSaid(w, today), style = MaterialTheme.typography.bodySmall, color = Plate.colors.muted)
                        }
                        IconButton({ change(words - w, "Removed ${w.typed}") }) { Icon(Icons.Rounded.Close, "Remove ${w.typed}", tint = Plate.colors.muted) }
                    }
                }
            }
            undo?.let { (said, before) ->
                val shape = RoundedCornerShape(16.dp)
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp).border(1.dp, Plate.colors.good, shape).padding(start = 16.dp, end = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(said, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton({ undo = null; list.onChange(before) }) { Text("Undo", color = Plate.colors.good) }
                }
            }
            Main(if (words.size == 1) "Send this word" else "Send these ${words.size}") { step = MissedStep.SEND }
            Second("Clear the list") { change(emptyList(), "List cleared") }
        }
        MissedStep.SEND, MissedStep.SENDING -> ProfileSheet("Send to improve Plate", onClose) {
            Sub("Only these words go. No diary, weight or name. It goes by email, so your email name and address may show.")
            Box { words.forEach { Text(it.typed, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodyLarge) } }
            Main("Write the email") { step = MissedStep.SENDING; if (!list.onEmail(words)) { step = MissedStep.LIST; onClose(); list.onSay("No email app found. Your list is kept.", null) } }
            Second("Back to the list") { step = MissedStep.LIST }
        }
        MissedStep.SENT -> ProfileSheet("Did you send it?", onClose) {
            Sub("Plate can’t see your email app. If you sent it, these words leave your list.")
            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 14.dp))
            Main("Yes, I sent it") { onClose(); list.onChange(emptyList()); list.onSay("Thank you. The list is empty.", null) }
            Second("Not yet, keep them") { step = MissedStep.LIST }
        }
    }
}

@Composable
private fun Sub(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = Plate.colors.muted)

@Composable
private fun Box(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.padding(vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Plate.colors.ground).padding(horizontal = 14.dp, vertical = 4.dp), content = content)

@Composable
private fun Main(text: String, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(text, style = MaterialTheme.typography.titleMedium) }

@Composable
private fun ColumnScope.Second(text: String, onClick: () -> Unit) =
    TextButton(onClick, Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)) { Text(text) }
