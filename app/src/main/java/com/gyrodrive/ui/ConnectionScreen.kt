package com.gyrodrive.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gyrodrive.bluetooth.HidStatus

@Composable
fun ConnectionScreen(vm: ControllerViewModel, onBack: () -> Unit) {
    val bt by vm.bluetooth.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val controller = vm.bluetooth

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        controller.start()
    }
    val enableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        controller.start()
    }
    val discoverableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    LaunchedEffect(Unit) {
        controller.start()
        controller.refreshBondedDevices()
    }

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
            Text("Connection", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }

        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // ---------------- left column: status + actions
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val (label, color) = when (bt.status) {
                    HidStatus.CONNECTED -> "CONNECTED" to GdColors.Good
                    HidStatus.CONNECTING -> "CONNECTING" to GdColors.Warn
                    HidStatus.REGISTERED -> "READY - WAITING FOR PC" to GdColors.Warn
                    HidStatus.INITIALIZING -> "STARTING" to GdColors.Warn
                    HidStatus.BLUETOOTH_OFF -> "BLUETOOTH OFF" to GdColors.Bad
                    HidStatus.PERMISSION_REQUIRED -> "PERMISSION NEEDED" to GdColors.Bad
                    HidStatus.UNSUPPORTED -> "NOT SUPPORTED" to GdColors.Bad
                    HidStatus.ERROR -> "ERROR" to GdColors.Bad
                    HidStatus.STOPPED -> "STOPPED" to GdColors.Bad
                }
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusDot(color)
                        Text(label, fontWeight = FontWeight.Bold, color = color)
                    }
                    Text(bt.message, color = GdColors.TextDim, fontSize = 14.sp)
                    Text("Connected device: ${bt.hostName ?: "none"}${bt.hostAddress?.let { "  ($it)" } ?: ""}", fontSize = 14.sp)
                    Text("Bluetooth: ${if (controller.isBluetoothEnabled) "on" else "off"}", fontSize = 14.sp)
                }

                when (bt.status) {
                    HidStatus.PERMISSION_REQUIRED -> Button(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    }, Modifier.fillMaxWidth()) { Text("Grant Bluetooth permission") }

                    HidStatus.BLUETOOTH_OFF -> Button(onClick = {
                        enableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                    }, Modifier.fillMaxWidth()) { Text("Turn Bluetooth on") }

                    HidStatus.UNSUPPORTED -> Unit
                    else -> Unit
                }

                if (bt.status == HidStatus.REGISTERED || bt.status == HidStatus.CONNECTED || bt.status == HidStatus.CONNECTING) {
                    Button(onClick = {
                        discoverableLauncher.launch(
                            Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300),
                        )
                    }, Modifier.fillMaxWidth()) { Text("Make phone discoverable (5 min)") }
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }, Modifier.fillMaxWidth()) { Text("Open Android Bluetooth settings") }
                }
                if (bt.status == HidStatus.CONNECTED) {
                    OutlinedButton(onClick = { controller.disconnect() }, Modifier.fillMaxWidth()) { Text("Disconnect") }
                }
                if (bt.status == HidStatus.ERROR || bt.status == HidStatus.UNSUPPORTED || bt.status == HidStatus.STOPPED) {
                    OutlinedButton(onClick = { controller.stop(); controller.start() }, Modifier.fillMaxWidth()) { Text("Restart Bluetooth HID") }
                }

                if (bt.status == HidStatus.UNSUPPORTED) {
                    Card {
                        Text("Technically valid alternatives", fontWeight = FontWeight.Bold)
                        Text(
                            "Android only allows Bluetooth HID gamepad mode when the phone's Bluetooth stack exposes " +
                                "the HID Device profile. If yours does not, GyroDrive cannot work as a Bluetooth " +
                                "controller on this phone. Use another Android 9+ phone, or a Wi-Fi/USB based " +
                                "virtual-gamepad bridge (needs a receiver app on the PC).",
                            color = GdColors.TextDim, fontSize = 13.sp,
                        )
                    }
                }

                Card {
                    Text("Paired devices (tap to connect)", fontWeight = FontWeight.Bold)
                    if (bt.bondedDevices.isEmpty()) {
                        Text("No paired devices yet. Pair from Windows first (see instructions).", color = GdColors.TextDim, fontSize = 13.sp)
                    }
                    bt.bondedDevices.forEach { device ->
                        OutlinedButton(
                            onClick = { controller.connectTo(device.address) },
                            enabled = bt.status == HidStatus.REGISTERED,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text((if (device.isComputer) "\uD83D\uDDA5 " else "") + device.name) }
                    }
                    OutlinedButton(onClick = { controller.refreshBondedDevices() }) { Text("Refresh list") }
                }
            }

            // ---------------- right column: instructions + diagnostics
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Card {
                    Text("Pairing with Windows 11", fontWeight = FontWeight.Bold)
                    Text(
                        "1. Here: wait for status READY, then tap \"Make phone discoverable\".\n" +
                            "2. Windows: Settings \u2192 Bluetooth & devices \u2192 Add device \u2192 Bluetooth.\n" +
                            "3. Pick \"${android.os.Build.MODEL}\" (or this phone's name) and confirm the code on both screens.\n" +
                            "4. Windows connects automatically. If it shows \"Paired\" but not \"Connected\", " +
                            "tap the paired phone here in the list above, or click it in Windows.\n" +
                            "5. Test: Win+R \u2192 joy.cpl \u2192 Properties. Move the phone: the X axis must follow.\n" +
                            "If you ever change the button layout in a new app version, remove the phone in Windows " +
                            "and pair again (Windows caches the HID descriptor).",
                        color = GdColors.TextDim, fontSize = 13.sp,
                    )
                }
                Card {
                    Text("Diagnostics", fontWeight = FontWeight.Bold)
                    Text(
                        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
                            "${Build.MANUFACTURER} ${Build.MODEL}\n" +
                            "Reports sent: ${bt.sentReports}   failed: ${bt.failedReports}   rate: ${bt.reportsPerSecond}/s",
                        fontSize = 13.sp, fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        bt.log.takeLast(14).joinToString("\n").ifEmpty { "(no events yet)" },
                        fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = GdColors.TextDim,
                    )
                }
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}
