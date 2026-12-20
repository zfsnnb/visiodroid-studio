package com.rk.theme

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.color.MaterialColors

// ============================================================================
//  状态色与 Git 变更色
//
//  原封搬迁自 Xed-Editor core/main/.../theme/Theme.kt（第 85-138 行），
//  用于 LSP 服务器状态徽标、警告信息块与 Git gutter 着色。
//  harmonize() 通过 MaterialColors.harmonizeWithPrimary 把固定色值与
//  当前主题基色调和，因此在 VDS 的动态取色/自定义配色下同样自然。
// ============================================================================

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
fun supportsDynamicTheming() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun harmonize(color: Long): Int {
    // MaterialColors.harmonizeWithPrimary() resolves the legacy XML colorPrimary
    // attribute and crashes under the app's Compose-only theme. Use the Compose
    // primary color directly instead.
    return MaterialColors.harmonize(color.toInt(), MaterialTheme.colorScheme.primary.toArgb())
}

// Custom warning colors
val ColorScheme.warningSurface: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(harmonize(0xFF633F00)) else Color(harmonize(0xFFFFDDB4))

val ColorScheme.onWarningSurface: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(harmonize(0xFFFFDDB4)) else Color(harmonize(0xFF633F00))

// Status colors
val ColorScheme.greenStatus: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(harmonize(0xFFA6DA95)) else Color(harmonize(0xFF44842E))

val ColorScheme.yellowStatus: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(harmonize(0xFFFFE082)) else Color(harmonize(0xFFE6AC00))

// Git change colors
val ColorScheme.gitAdded: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(harmonize(0xFF81C784)) else Color(harmonize(0xFF2E7D32))

val ColorScheme.gitModified: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(harmonize(0xFF64B5F6)) else Color(harmonize(0xFF1565C0))

val ColorScheme.gitDeleted: Color
    get() = this.onSurface.copy(alpha = 0.6f)

val ColorScheme.gitConflicted: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(harmonize(0xFFE57373)) else Color(harmonize(0xFFC62828))

data class GitColorScheme(
    val added: Color,
    val modified: Color,
    val deleted: Color,
    val conflicted: Color,
) {
    companion object {
        @Composable
        fun create(): GitColorScheme {
            return GitColorScheme(
                added = MaterialTheme.colorScheme.gitAdded,
                modified = MaterialTheme.colorScheme.gitModified,
                deleted = MaterialTheme.colorScheme.gitDeleted,
                conflicted = MaterialTheme.colorScheme.gitConflicted,
            )
        }
    }
}
