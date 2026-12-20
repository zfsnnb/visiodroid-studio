package com.zfsn.visiodroidstudio.ui.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.rk.color.ColorPicker
import com.rk.color.ColorFormat

/**
 * The editor palette uses the upstream Skydoves picker so HSV, brightness,
 * alpha and format conversion all share the same well-tested implementation.
 */
@Composable
fun SkydovesPaletteDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    ColorPicker(
        initialColor = Color.Black,
        initialFormat = ColorFormat.HEX,
        onApply = { value ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("颜色", value))
            Toast.makeText(context, "颜色已复制：$value", Toast.LENGTH_SHORT).show()
        },
        onDismissRequest = onDismiss,
    )
}
