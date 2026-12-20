package com.zfsn.visiodroidstudio.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch

// ============================================================
//  CommonComponents.kt (ui.components 包)
//  ApkProjectConfig.kt / WebViewProjectConfig.kt 共用组件
// ============================================================

/**
 * 带标题 + 描述的 Switch 选项行。
 *
 * @param title         选项标题（加粗显示）
 * @param description   选项说明（小字，可选）
 * @param checked       当前状态
 * @param onCheckedChange 状态变更回调
 * @param enabled       是否可交互，默认 true
 * @param modifier      外部 Modifier
 */
@Composable
fun SwitchOption(
    title: String,
    description: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text       = title,
                style      = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color      = if (enabled) MaterialTheme.colorScheme.onSurface
                             else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
            if (description.isNotBlank()) {
                Text(
                    text  = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                )
            }
        }
        ExpressiveSwitch(
            checked         = checked,
            onCheckedChange = onCheckedChange,
            enabled         = enabled
        )
    }
}

/**
 * 带文字的复选框选项（横排，用于紧凑的多列布局）。
 *
 * @param text          选项文字
 * @param checked       当前状态
 * @param onCheckedChange 状态变更回调
 * @param enabled       是否可交互，默认 true
 * @param modifier      外部 Modifier（通常传 Modifier.weight(1f)）
 */
@Composable
fun CheckboxOption(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier          = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked         = checked,
            onCheckedChange = onCheckedChange,
            enabled         = enabled
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text  = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        )
    }
}
