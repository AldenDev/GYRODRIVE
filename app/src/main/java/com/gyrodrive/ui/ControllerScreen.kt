package com.gyrodrive.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gyrodrive.bluetooth.HidStatus
import com.gyrodrive.model.ControlAction

@Composable
fun ControllerScreen(vm: ControllerViewModel, onBack: () -> Unit, onOpenConnection: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val steering by vm.steering.collectAsStateWithLifecycle()
    val angle by vm.angleDeg.collectAsStateWithLifecycle()
    val pressed by vm.pressed.collectAsStateWithLifecycle()
    val calibrating by vm.calibrating.collectAsStateWithLifecycle()
    val usable by vm.orientationUsable.collectAsStateWithLifecycle()
    val bt by vm.bluetooth.state.collectAsStateWithLifecycle()
    val battery by vm.batteryLevel.collectAsStateWithLifecycle()
    val view = LocalView.current

    // Keep the screen awake while driving; auto-calibrate neutral on entry; release inputs on exit.
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            vm.releaseAll()
        }
    }
    LaunchedEffect(Unit) { vm.calibrate() }

    fun hold(action: ControlAction): (Boolean) -> Unit = { down ->
        if (down && settings.vibration) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        vm.press(action, down)
    }

    @Composable
    fun actionButton(action: ControlAction, color: Color, modifier: Modifier) {
        HoldButton(
            label = action.label.uppercase(),
            sublabel = "\u2192 " + settings.bindingFor(action).label,
            pressed = action in pressed,
            color = color,
            modifier = modifier,
            onPressChange = hold(action),
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(GdColors.Background)
            .safeDrawingPadding()
            .padding(12.dp),
    ) {
        // ---- top bar
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(onClick = onBack) { Text("\u2190 Menu") }
            val (text, color) = when (bt.status) {
                HidStatus.CONNECTED -> "Connected: ${bt.hostName ?: "PC"}" to GdColors.Good
                HidStatus.CONNECTING -> "Connecting..." to GdColors.Warn
                HidStatus.REGISTERED -> "Not connected - waiting for PC" to GdColors.Warn
                else -> "Bluetooth not ready" to GdColors.Bad
            }
            Chip(text, color)
            Chip(battery?.let { "Phone battery $it%" } ?: "Battery n/a", if ((battery ?: 100) > 20) GdColors.Good else GdColors.Bad)
            if (!usable && !calibrating) Chip("Hold phone upright like a wheel", GdColors.Warn)
            Row(Modifier.weight(1f)) {}
            OutlinedButton(onClick = onOpenConnection) { Text("Connection") }
            OutlinedButton(onClick = { vm.calibrate() }) { Text(if (calibrating) "Calibrating..." else "Recalibrate") }
        }

        // ---- main controls
        Row(
            Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                actionButton(ControlAction.BRAKE, GdColors.Bad, Modifier.weight(1f).fillMaxWidth())
                actionButton(ControlAction.HANDBRAKE, GdColors.Warn, Modifier.height(76.dp).fillMaxWidth())
            }
            Column(Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SteeringIndicator(steering, angle, calibrating, Modifier.weight(1f).fillMaxWidth())
                Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    actionButton(ControlAction.GEAR_DOWN, GdColors.Cyan, Modifier.weight(1f).fillMaxSize())
                    actionButton(ControlAction.GEAR_UP, GdColors.Cyan, Modifier.weight(1f).fillMaxSize())
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.height(76.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    actionButton(ControlAction.NITRO, Color(0xFFB36BFF), Modifier.weight(1f).fillMaxSize())
                    actionButton(ControlAction.RESET, Color(0xFF8793AA), Modifier.weight(1f).fillMaxSize())
                }
                actionButton(ControlAction.ACCELERATOR, GdColors.Good, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}
