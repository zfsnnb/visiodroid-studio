package com.zfsn.visiodroidstudio.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun VdsFontRow(
    name: String,
    fontKey: String,
    selected: Boolean,
    supportingText: String? = null,
    actionIcon: ImageVector? = null,
    actionDescription: String? = null,
    actionEnabled: Boolean = true,
    onAction: (() -> Unit)? = null,
    onSelect: () -> Unit,
) {
    ListItem(
        modifier = Modifier
            .clickable(onClick = onSelect)
            .heightIn(min = 56.dp),
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
        ),
        leadingContent = { RadioButton(selected = selected, onClick = onSelect) },
        headlineContent = { Text(name, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        supportingContent = supportingText?.let { supporting ->
            {
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        trailingContent = if (actionIcon != null && onAction != null) {
            {
                IconButton(onClick = onAction, enabled = actionEnabled) {
                    Icon(actionIcon, contentDescription = actionDescription)
                }
            }
        } else null,
    )
}
