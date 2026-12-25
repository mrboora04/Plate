package com.mrboora.plate.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mrboora.plate.data.Portions
import com.mrboora.plate.ui.theme.Plate
import com.mrboora.plate.ui.theme.PosterType

/**
 * "What did you drink from?" (2.16.0 design, approved Dec 10): one size picked at a time, two to a
 * row, then How many? with − and +. Replaces the serving and × 2 chips and the Pour list for drinks.
 */
@Composable
fun DrinkSizePicker(
    sizes: List<Portions.DrinkSize>,
    size: Int,
    count: Int,
    onChange: (size: Int, count: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Plate.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("WHAT DID YOU DRINK FROM?", style = PosterType.section)
        sizes.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                pair.forEachIndexed { j, s ->
                    val i = row * 2 + j
                    FilterChip(
                        size == i, { onChange(i, count) }, modifier = Modifier.weight(1f),
                        label = {
                            Column(Modifier.padding(vertical = 8.dp)) {
                                Text(s.name, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "${s.ml.toInt()} ml${if (s.mine) " · your size" else ""}",
                                    style = MaterialTheme.typography.labelSmall, color = c.muted,
                                )
                            }
                        },
                    )
                }
                // An odd last size keeps its half width.
                if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
        }
        val s = sizes.getOrNull(size)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Column(Modifier.weight(1f)) {
                Text("How many?", style = MaterialTheme.typography.titleSmall)
                if (s != null) Text(
                    if (s.name.startsWith("1 ")) Portions.drinkAmount(s.name, 2).removePrefix("2 ") else s.name,
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
            }
            FilledTonalIconButton({ onChange(size, count - 1) }, enabled = count > 1) { Icon(Icons.Rounded.Remove, "One less") }
            Text("$count", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 16.dp))
            FilledTonalIconButton({ onChange(size, (count + 1).coerceAtMost(Portions.MAX_COUNT)) }) { Icon(Icons.Rounded.Add, "One more") }
        }
    }
}
