package com.offline.calculator.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.data.Settings
import com.offline.calculator.ui.theme.Style

/** An icon-only button. Its outline follows the button shape chosen in Settings. */
@Composable
fun IconKey(
    icon: Int,
    description: String,
    settings: Settings,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(42.dp),
        shape = Style.iconShape(settings.keyShape),
        color = if (selected) colors.primary else colors.secondaryContainer,
        contentColor = when {
            selected -> colors.onPrimary
            enabled -> colors.onSecondaryContainer
            else -> colors.onSecondaryContainer.copy(alpha = 0.35f)
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), description, Modifier.size(22.dp))
        }
    }
}

/** Like [IconKey], but shows a short word such as DEG instead of an icon. */
@Composable
fun LabelKey(
    text: String,
    description: String,
    settings: Settings,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.size(42.dp).semantics { contentDescription = description },
        shape = Style.iconShape(settings.keyShape),
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}
