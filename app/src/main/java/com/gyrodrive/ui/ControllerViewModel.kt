package com.gyrodrive.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gyrodrive.bluetooth.BluetoothController
import com.gyrodrive.data.BatteryMonitor
import com.gyrodrive.data.SettingsRepository
import com.gyrodrive.input.GamepadMapper
import com.gyrodrive.model.AppSettings
import com.gyrodrive.model.ControlAction
import com.gyrodrive.model.ControllerState
import com.gyrodrive.sensors.GyroscopeManager
import com.gyrodrive.sensors.SteeringProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Glue between sensors, UI, mapping and Bluetooth.
 *
 *  sensors -> SteeringProcessor -> steering (-1..1) ─┐
 *  touch buttons -> pressed set ─────────────────────┴-> GamepadMapper -> GamepadReport
 *                                                           -> BluetoothController.sendReport (~125 Hz)
 */
class ControllerViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = SettingsRepository(app)
    val settings: StateFlow<AppSettings> =
        repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val gyro = GyroscopeManager(app)
    private val processor = SteeringProcessor()
    private val mapper = GamepadMapper()
    private val battery = BatteryMonitor(app)

    val hasGyroscope: Boolean get() = gyro.hasGyroscope
    val hasAccelerometer: Boolean get() = gyro.hasAccelerometer
    val calibrating: StateFlow<Boolean> = gyro.calibrating
    val orientationUsable: StateFlow<Boolean> = gyro.orientationUsable
    val sensorEvents: StateFlow<Long> = gyro.eventCount
    val batteryLevel: StateFlow<Int?> = battery.level

    private val _steering = MutableStateFlow(0f)
    val steering: StateFlow<Float> = _steering.asStateFlow()
    private val _angleDeg = MutableStateFlow(0f)
    val angleDeg: StateFlow<Float> = _angleDeg.asStateFlow()
    @Volatile private var steeringValue = 0f

    private val _pressed = MutableStateFlow<Set<ControlAction>>(emptySet())
    val pressed: StateFlow<Set<ControlAction>> = _pressed.asStateFlow()

    val bluetooth = BluetoothController(
        context = app,
        lastHost = { settings.value.lastHostAddress },
        autoReconnect = { settings.value.autoReconnect },
        onHostConnected = { address -> viewModelScope.launch { repository.setLastHost(address) } },
    )

    init {
        battery.start()
        gyro.onUpdate = { angleDeg, dt ->
            val value = if (gyro.calibrating.value) {
                processor.reset()
                0f
            } else {
                processor.process(angleDeg, dt, settings.value)
            }
            steeringValue = value
            _steering.value = value
            _angleDeg.value = angleDeg
        }
        bluetooth.start()
        startSendLoop()
        startDiagnosticsLoop()
    }

    // -------------------------------------------------------------- UI API

    fun startSensors() = gyro.start()

    fun stopSensors() {
        gyro.stop()
        steeringValue = 0f
        _steering.value = 0f
    }

    fun calibrate() = gyro.calibrate()

    fun press(action: ControlAction, down: Boolean) {
        _pressed.update { if (down) it + action else it - action }
    }

    fun releaseAll() {
        _pressed.value = emptySet()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.update(transform) }
    }

    fun resetSettings() {
        viewModelScope.launch { repository.resetToDefaults() }
    }

    // -------------------------------------------------------------- loops

    /** Builds a report every 8 ms; sends when it changed, plus a 100 ms refresh while idle. */
    private fun startSendLoop() = viewModelScope.launch(Dispatchers.Default) {
        var lastTick = System.nanoTime()
        var lastSent: ByteArray? = null
        var lastSentAt = 0L
        while (isActive) {
            val now = System.nanoTime()
            val dt = (now - lastTick) / 1e9f
            lastTick = now
            val report = mapper.map(ControllerState(steeringValue, _pressed.value), settings.value, dt)
            val bytes = report.toBytes()
            if (bluetooth.isHostConnected) {
                val changed = lastSent == null || !bytes.contentEquals(lastSent)
                if ((changed || now - lastSentAt > REFRESH_NS) && bluetooth.sendReport(bytes)) {
                    lastSent = bytes
                    lastSentAt = now
                }
            } else {
                lastSent = null
            }
            delay(SEND_INTERVAL_MS)
        }
    }

    private fun startDiagnosticsLoop() = viewModelScope.launch(Dispatchers.Default) {
        while (isActive) {
            bluetooth.refreshDiagnostics()
            delay(1000)
        }
    }

    override fun onCleared() {
        gyro.stop()
        battery.stop()
        bluetooth.stop()
    }

    private companion object {
        const val SEND_INTERVAL_MS = 8L
        const val REFRESH_NS = 100_000_000L
    }
}
