package com.gyrodrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gyrodrive.model.ControlAction
import com.gyrodrive.model.GamepadInput
import com.gyrodrive.model.SteeringAxis
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: ControllerViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val steering by vm.steering.collectAsStateWithLifecycle()
    val angle by vm.angleDeg.collectAsStateWithLifecycle()
    val calibrating by vm.calibrating.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .background(GdColors.Background)
            .safeDrawingPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onBack) { Text("\u2190 Back") }
            Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { vm.resetSettings() }) { Text("Restore defaults") }
        }

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // ---------------- steering
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Panel("Live steering preview") {
                    SteeringBar(steering, Modifier.fillMaxWidth())
                    Text(
                        if (calibrating) "Calibrating - hold the phone still"
                        else "${(steering * 100).roundToInt()}%  (${angle.roundToInt()}\u00B0 wheel angle)",
                        fontSize = 13.sp, color = GdColors.TextDim,
                    )
                    OutlinedButton(onClick = { vm.calibrate() }) { Text("Calibrate neutral position") }
                }
                Panel("Steering") {
                    SliderRow("Sensitivity", "%.2f\u00D7".format(s.sensitivity), s.sensitivity, 0.5f..2f) { v ->
                        vm.updateSettings { it.copy(sensitivity = v) }
                    }
                    SliderRow("Deadzone", "${(s.deadzone * 100).roundToInt()}%", s.deadzone, 0f..0.3f) { v ->
                        vm.updateSettings { it.copy(deadzone = v) }
                    }
                    SliderRow("Smoothing", "${(s.smoothing * 100).roundToInt()}%", s.smoothing, 0f..1f) { v ->
                        vm.updateSettings { it.copy(smoothing = v) }
                    }
                    SliderRow("Response curve", "%.2f".format(s.response) + if (s.response > 1.05f) " (soft centre)" else if (s.response < 0.95f) " (sharp centre)" else " (linear)", s.response, 0.6f..2.5f) { v ->
                        vm.updateSettings { it.copy(response = v) }
                    }
                    SliderRow("Max steering angle", "${s.maxAngleDeg.roundToInt()}\u00B0", s.maxAngleDeg, 15f..90f) { v ->
                        vm.updateSettings { it.copy(maxAngleDeg = v) }
                    }
                    SwitchRow("Invert steering", s.invertSteering) { v -> vm.updateSettings { it.copy(invertSteering = v) } }
                }
            }

            // ---------------- mapping + misc
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Panel("Button mapping") {
                    Text("Steering axis", fontSize = 13.sp, color = GdColors.TextDim)
                    Picker(s.steeringAxis.label, SteeringAxis.entries.map { it.label }) { index ->
                        vm.updateSettings { it.copy(steeringAxis = SteeringAxis.entries[index]) }
                    }
                    val used = s.bindings.values.groupingBy { it }.eachCount()
                    ControlAction.entries.forEach { action ->
                        val current = s.bindingFor(action)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(action.label, fontSize = 15.sp)
                                if ((used[current] ?: 0) > 1) {
                                    Text("Shares its input with another action", fontSize = 11.sp, color = GdColors.Warn)
                                }
                            }
                            Picker(current.label, GamepadInput.entries.map { it.label }) { index ->
                                vm.updateSettings { it.copy(bindings = it.bindings + (action to GamepadInput.entries[index])) }
                            }
                        }
                    }
                }
                Panel("General") {
                    SwitchRow("Haptic feedback on buttons", s.vibration) { v -> vm.updateSettings { it.copy(vibration = v) } }
                    SwitchRow("Auto-reconnect to last PC", s.autoReconnect) { v -> vm.updateSettings { it.copy(autoReconnect = v) } }
                    Text("Theme: dark (fixed)", fontSize = 13.sp, color = GdColors.TextDim)
                }
            }
        }
    }
}

@Composable
private fun Panel(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, fontWeight = FontWeight.Bold, color = GdColors.Cyan)
        content()
    }
}

/** Slider that stays smooth while dragging and only writes to DataStore when released. */
@Composable
private fun SliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onCommit: (Float) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(value) }
    val shown = if (dragging) local else value
    Column {
        Row {
            Text(title, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(if (dragging) "..." else valueText, fontSize = 14.sp, color = GdColors.TextDim)
        }
        Slider(
            value = shown,
            onValueChange = { dragging = true; local = it },
            onValueChangeFinished = { dragging = false; onCommit(local) },
            valueRange = range,
        )
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Picker(current: String, options: List<String>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(current) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { index, label ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onPick(index) })
            }
        }
    }
}
