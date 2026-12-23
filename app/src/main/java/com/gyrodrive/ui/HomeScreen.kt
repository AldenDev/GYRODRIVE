package com.gyrodrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gyrodrive.bluetooth.HidStatus

@Composable
fun HomeScreen(
    vm: ControllerViewModel,
    onDrive: () -> Unit,
    onConnection: () -> Unit,
    onSettings: () -> Unit,
) {
    val bt by vm.bluetooth.state.collectAsStateWithLifecycle()
    val events by vm.sensorEvents.collectAsStateWithLifecycle()

    Row(
        Modifier
            .fillMaxSize()
            .background(GdColors.Background)
            .safeDrawingPadding()
            .padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text("GYRODRIVE", fontSize = 40.sp, fontWeight = FontWeight.Black, color = GdColors.Accent)
            Text(
                "Turn your phone into a Bluetooth racing wheel for Windows 11.",
                color = GdColors.TextDim,
                fontSize = 15.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
            )
            Button(
                onClick = onDrive,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GdColors.Accent),
            ) { Text("START DRIVING", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onConnection, Modifier.weight(1f)) { Text("Connection") }
                OutlinedButton(onClick = onSettings, Modifier.weight(1f)) { Text("Settings") }
            }
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val (btText, btColor) = when (bt.status) {
                HidStatus.CONNECTED -> "Connected to ${bt.hostName ?: "PC"}" to GdColors.Good
                HidStatus.REGISTERED, HidStatus.CONNECTING -> "Ready - not connected to a PC yet" to GdColors.Warn
                else -> bt.message to GdColors.Bad
            }
            StatusCard("Bluetooth HID", btText, btColor)

            val gyroText = when {
                !vm.hasAccelerometer -> "No accelerometer - steering is impossible on this phone" to GdColors.Bad
                !vm.hasGyroscope -> "No gyroscope - using accelerometer only (less smooth)" to GdColors.Warn
                events > 0 -> "Gyroscope + accelerometer active" to GdColors.Good
                else -> "Sensors idle (they start when this screen is visible)" to GdColors.Warn
            }
            StatusCard("Motion sensors", gyroText.first, gyroText.second)

            StatusCard(
                "How it works",
                "1. Open Connection and pair with your PC.\n2. Press Start Driving.\n3. Hold the phone upright like a wheel and keep it still for a moment - it calibrates itself.",
                GdColors.Cyan,
            )
        }
    }
}

@Composable
private fun StatusCard(title: String, body: String, color: androidx.compose.ui.graphics.Color) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusDot(color)
            Text(title, fontWeight = FontWeight.Bold)
        }
        Text(body, color = GdColors.TextDim, fontSize = 14.sp)
    }
}
