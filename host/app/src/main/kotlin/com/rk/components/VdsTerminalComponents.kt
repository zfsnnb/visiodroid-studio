package com.rk.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.rk.activities.settings.SettingsRoutes
import com.rk.components.compose.preferences.base.PreferenceTemplate
import com.rk.resources.strings
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch

@Composable
fun <T> PreferenceList(label: String, description: String?, items: List<Pair<T, String>>, selectedItem: T,
    onItemSelected: (T) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(selectedItem) }
    val availableWidth = (LocalConfiguration.current.screenWidthDp - 32).coerceAtLeast(1)
    val dialogMaxWidth = minOf(640, availableWidth).dp
    val dialogMinWidth = minOf(360, availableWidth).dp
    SettingsItem(label = label, default = false, description = description, showSwitch = false, sideEffect = { visible = true })
    if (visible) AlertDialog(
        modifier = Modifier.widthIn(min = dialogMinWidth, max = dialogMaxWidth),
        onDismissRequest = { visible = false }, title = { Text(label) }, text = {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { items.forEach { item -> Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { selected = item.first }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected == item.first, null); Text(item.second)
        } } }
    }, confirmButton = {
        VdsTerminalDialogButtons(
            onConfirm = { onItemSelected(selected); visible = false },
            onCancel = { visible = false },
        )
    })
}

@Composable
fun SteppedValueSlider(label: String, min: Int, max: Int, default: Int, valueLabel: (Int) -> String = { it.toString() },
    onValueChanged: (Int) -> Unit) = ValueSlider(label, min, max, default, 1, onValueChanged, valueLabel = valueLabel)

@Composable
fun RoundedValueSlider(label: String, description: String? = null, min: Int, max: Int, default: Int,
    stepSize: Int, valueLabel: (Int) -> String = { it.toString() }, onValueChanged: (Int) -> Unit) =
    ValueSlider(label, min, max, default, stepSize, onValueChanged, description, valueLabel)

@Composable
private fun ValueSlider(label: String, min: Int, max: Int, default: Int, stepSize: Int,
    onValueChanged: (Int) -> Unit, description: String? = null, valueLabel: (Int) -> String) {
    var value by remember { mutableIntStateOf(default) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(valueLabel(value), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
        description?.let { Text(it) }
        Slider(
            value = value.toFloat(),
            onValueChange = {
                value = (((it.toInt() - min) / stepSize) * stepSize + min).coerceIn(min, max)
                onValueChanged(value)
            },
            valueRange = min.toFloat()..max.toFloat(),
            steps = ((max - min) / stepSize - 1).coerceAtLeast(0),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VdsTerminalDialogButtons(onConfirm: () -> Unit, onCancel: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { onConfirm() }) { Text(stringResource(strings.ok)) }
        TextButton(onClick = { onCancel() }) { Text(stringResource(strings.cancel)) }
    }
}

@Composable
fun VdsTerminalLoadingOverlay(visible: Boolean) {
    if (visible) {
        Dialog(onDismissRequest = {}) {
            Surface(shape = MaterialTheme.shapes.large, tonalElevation = 8.dp) {
                CircularProgressIndicator(Modifier.padding(28.dp))
            }
        }
    }
}
