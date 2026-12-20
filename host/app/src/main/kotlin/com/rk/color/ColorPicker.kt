package com.rk.color

import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.PorterDuff
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.skydoves.colorpicker.compose.AlphaSlider
import com.github.skydoves.colorpicker.compose.BrightnessSlider
import com.github.skydoves.colorpicker.compose.HsvColorPicker as SkydovesHsvColorPicker
import com.github.skydoves.colorpicker.compose.rememberColorPickerController
import com.rk.icons.Error
import com.rk.icons.XedIcons
import com.rk.resources.getString
import com.rk.resources.strings

private typealias AndroidColor = android.graphics.Color

@Composable
fun ColorPicker(
    modifier: Modifier = Modifier,
    initialColor: Color = Color.Black,
    initialFormat: ColorFormat = ColorFormat.HEX,
    onApply: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val controller = rememberColorPickerController()
    var selectedColorFormat by remember { mutableStateOf(initialFormat) }
    var colorValue by remember { mutableStateOf(selectedColorFormat.getString(initialColor)) }
    var colorError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(strings.color_picker)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkydovesHsvColorPicker(
                    modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(20.dp)),
                    controller = controller,
                    initialColor = initialColor,
                    onColorChanged = { envelope ->
                        colorValue = selectedColorFormat.getString(envelope.color)
                        colorError = null
                    },
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("亮度", style = MaterialTheme.typography.labelMedium)
                        BrightnessSlider(
                            modifier = Modifier.fillMaxWidth().height(24.dp),
                            controller = controller,
                            initialColor = initialColor,
                        )
                        Text("透明度", style = MaterialTheme.typography.labelMedium)
                        AlphaSlider(
                            modifier = Modifier.fillMaxWidth().height(24.dp),
                            controller = controller,
                            initialColor = initialColor,
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    ColorFormat.availableTypes.forEach { colorType ->
                        FilterChip(
                            onClick = {
                                selectedColorFormat = colorType
                                colorValue = selectedColorFormat.getString(controller.selectedColor.value)
                            },
                            label = { Text(colorType.label) },
                            selected = selectedColorFormat == colorType,
                            leadingIcon =
                                if (selectedColorFormat == colorType) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Done,
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                                        )
                                    }
                                } else null,
                        )
                    }
                }

                TextField(
                    value = colorValue,
                    isError = colorError != null,
                    supportingText =
                        colorError?.let {
                            { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth()) }
                        },
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = {
                        colorValue = it
                        val parsedColor = selectedColorFormat.getColor(it)
                        if (parsedColor != null) {
                            colorError = null
                        } else {
                            colorError = strings.invalid_color.getString()
                        }
                    },
                    maxLines = 1,
                    label = { Text(selectedColorFormat.label) },
                    trailingIcon = {
                        colorError?.let {
                            Icon(XedIcons.Error, stringResource(strings.error), tint = MaterialTheme.colorScheme.error)
                        } ?: Box(Modifier.size(16.dp).background(controller.selectedColor.value))
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = colorError == null,
                onClick = {
                    onApply(colorValue)
                    onDismissRequest()
                },
            ) {
                Text(stringResource(strings.ok))
            }
        },
        dismissButton = { TextButton(onDismissRequest) { Text(stringResource(strings.cancel)) } },
    )
}
