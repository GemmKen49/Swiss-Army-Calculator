package com.offline.calculator.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Browser-style tabs, looking like the graph's: tap a title to open it, ✕ to close, + for a new one. */
@Composable
fun BrowserTabs(
    titles: List<String>,
    active: Int,
    onSelect: (Int) -> Unit,
    onClose: (Int) -> Unit,
    onAdd: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        titles.forEachIndexed { index, title ->
            val selected = index == active
            Surface(
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                color = if (selected) colors.secondaryContainer else colors.surfaceContainer,
                contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        Modifier.clickable { onSelect(index) }.padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        maxLines = 1,
                    )
                    Text("✕", Modifier.clickable { onClose(index) }.padding(horizontal = 10.dp, vertical = 10.dp))
                }
            }
        }
        TextButton(onClick = onAdd) { Text("+", fontSize = 24.sp) }
    }
}
