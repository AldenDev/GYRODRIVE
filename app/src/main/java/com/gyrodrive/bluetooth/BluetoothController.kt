package com.gyrodrive.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

enum class HidStatus {
    STOPPED,
    UNSUPPORTED,
    PERMISSION_REQUIRED,
    BLUETOOTH_OFF,
    INITIALIZING,
    /** HID app registered with the Bluetooth stack; waiting for a host (PC) to connect. */
    REGISTERED,
    CONNECTING,
    CONNECTED,
    ERROR,
}

data class HostDevice(val name: String, val address: String, val isComputer: Boolean)

data class BluetoothUiState(
    val status: HidStatus = HidStatus.STOPPED,
    val message: String = "Not started",
    val hostName: String? = null,
    val hostAddress: String? = null,
    val bondedDevices: List<HostDevice> = emptyList(),
    val sentReports: Long = 0,
    val failedReports: Long = 0,
    val reportsPerSecond: Int = 0,
    val log: List<String> = emptyList(),
)

/**
 * Wraps android.bluetooth.BluetoothHidDevice (API 28+).
 *
 * Nothing here is simulated: [BluetoothUiState.status] only becomes CONNECTED when the
 * Bluetooth stack reports STATE_CONNECTED for a host, and every failure path surfaces a message.
 */
@SuppressLint("MissingPermission") // guarded by hasPermission() before every privileged call
class BluetoothController(
    private val context: Context,
    private val lastHost: () -> String?,
    private val autoReconnect: () -> Boolean,
    private val onHostConnected: (String) -> Unit,
) {
    private val adapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private var hid: BluetoothHidDevice? = null
    @Volatile private var host: BluetoothDevice? = null
    @Volatile private var registered = false
    @Volatile private var latestReport: ByteArray = GamepadReport.NEUTRAL.toBytes()
    private var userDisconnected = false
    private var reconnectAttempts = 0
    private var stateReceiverRegistered = false

    private val sent = AtomicLong()
    private val failed = AtomicLong()
    private var lastSentSnapshot = 0L
    private var lastSnapshotTime = System.nanoTime()

    private val _state = MutableStateFlow(BluetoothUiState())
    val state: StateFlow<BluetoothUiState> = _state.asStateFlow()

    val isHostConnected: Boolean get() = host != null && hid != null && registered

    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    val isBluetoothEnabled: Boolean get() = adapter?.isEnabled == true

    // ---------------------------------------------------------------- lifecycle

    fun start() {
        val a = adapter
        if (a == null) {
            setStatus(HidStatus.UNSUPPORTED, "This device has no Bluetooth adapter.")
            return
        }
        if (!hasPermission()) {
            setStatus(HidStatus.PERMISSION_REQUIRED, "Bluetooth permission (Nearby devices) is required.")
            return
        }
        registerStateReceiver()
        if (!a.isEnabled) {
            setStatus(HidStatus.BLUETOOTH_OFF, "Bluetooth is turned off.")
            return
        }
        refreshBondedDevices()
        val proxy = hid
        if (proxy != null) {
            if (!registered) registerApp(proxy)
            return
        }
        if (_state.value.status == HidStatus.INITIALIZING) return
        setStatus(HidStatus.INITIALIZING, "Starting Bluetooth HID service...")
        val accepted = a.getProfileProxy(context, serviceListener, BluetoothProfile.HID_DEVICE)
        if (!accepted) {
            setStatus(
                HidStatus.UNSUPPORTED,
                "This phone's Bluetooth stack refused the HID Device profile. " +
                    "Bluetooth HID gamepad mode is not available on this device/ROM.",
            )
            return
        }
        main.postDelayed(proxyTimeout, PROXY_TIMEOUT_MS)
    }

    fun stop() {
        main.removeCallbacks(proxyTimeout)
        userDisconnected = true
        val proxy = hid
        if (proxy != null) {
            runCatching { proxy.unregisterApp() }
            runCatching { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy) }
        }
        hid = null
        host = null
        registered = false
        if (stateReceiverRegistered) {
            runCatching { context.unregisterReceiver(stateReceiver) }
            stateReceiverRegistered = false
        }
        setStatus(HidStatus.STOPPED, "Stopped")
    }

    // ---------------------------------------------------------------- user actions

    fun connectTo(address: String) {
        val proxy = hid
        if (proxy == null || !registered) {
            log("Cannot connect: HID service is not registered yet.")
            return
        }
        if (!hasPermission()) return
        val device = runCatching { adapter?.getRemoteDevice(address) }.getOrNull()
        if (device == null) {
            log("Unknown device $address")
            return
        }
        userDisconnected = false
        log("Connecting to ${safeName(device)} ...")
        setStatus(HidStatus.CONNECTING, "Connecting to ${safeName(device)}...")
        if (!proxy.connect(device)) {
            log("connect() returned false - the PC must be paired first.")
            setStatus(
                HidStatus.REGISTERED,
                "Could not start a connection to ${safeName(device)}. Pair the phone in Windows first.",
            )
        }
    }

    fun disconnect() {
        userDisconnected = true
        val device = host ?: return
        log("Disconnecting from ${safeName(device)}")
        hid?.disconnect(device)
    }

    fun sendReport(data: ByteArray): Boolean {
        val device = host ?: return false
        val proxy = hid ?: return false
        latestReport = data
        val ok = try {
            proxy.sendReport(device, HidReportDescriptor.REPORT_ID, data)
        } catch (e: Exception) {
            false
        }
        if (ok) sent.incrementAndGet() else failed.incrementAndGet()
        return ok
    }

    /** Called about once per second by the owner to publish counters and refresh the paired list. */
    fun refreshDiagnostics() {
        val now = System.nanoTime()
        val total = sent.get()
        val seconds = (now - lastSnapshotTime) / 1e9
        val rate = if (seconds > 0) ((total - lastSentSnapshot) / seconds).toInt() else 0
        lastSentSnapshot = total
        lastSnapshotTime = now
        _state.update { it.copy(sentReports = total, failedReports = failed.get(), reportsPerSecond = rate) }
    }

    fun refreshBondedDevices() {
        val a = adapter ?: return
        if (!hasPermission()) return
        val list = runCatching {
            a.bondedDevices.orEmpty().map {
                HostDevice(
                    name = it.name ?: it.address,
                    address = it.address,
                    isComputer = it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.COMPUTER,
                )
            }.sortedWith(compareByDescending<HostDevice> { it.isComputer }.thenBy { it.name })
        }.getOrDefault(emptyList())
        _state.update { it.copy(bondedDevices = list) }
    }

    // ---------------------------------------------------------------- Bluetooth callbacks

    private val proxyTimeout = Runnable {
        if (hid == null && _state.value.status == HidStatus.INITIALIZING) {
            setStatus(
                HidStatus.UNSUPPORTED,
                "The Bluetooth HID Device service never started. This phone/ROM most likely does not " +
                    "expose the HID Device profile (common on some Samsung, Huawei/Honor and Xiaomi builds).",
            )
        }
    }

    private val serviceListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            main.removeCallbacks(proxyTimeout)
            hid = proxy as BluetoothHidDevice
            log("HID Device profile service connected")
            registerApp(proxy)
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            log("HID Device profile service disconnected")
            hid = null
            host = null
            registered = false
            setStatus(HidStatus.ERROR, "The Bluetooth HID service stopped. Toggle Bluetooth or press Restart.")
        }
    }

    private fun registerApp(proxy: BluetoothHidDevice) {
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "GyroDrive Gamepad",
            "Gyroscope racing controller",
            "GyroDrive",
            BluetoothHidDevice.SUBCLASS2_GAMEPAD,
            HidReportDescriptor.BYTES,
        )
        val ok = try {
            proxy.registerApp(sdp, null, null, executor, hidCallback)
        } catch (e: Exception) {
            log("registerApp threw ${e.javaClass.simpleName}: ${e.message}")
            false
        }
        if (!ok) {
            setStatus(
                HidStatus.ERROR,
                "registerApp() was rejected. Another app may already own the Bluetooth HID Device " +
                    "role - close other gamepad/keyboard apps and press Restart.",
            )
        } else {
            log("registerApp() accepted, waiting for callback")
        }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, isRegistered: Boolean) {
            registered = isRegistered
            log("App status: registered=$isRegistered plugged=${pluggedDevice?.let { safeName(it) }}")
            if (!isRegistered) {
                host = null
                setStatus(HidStatus.ERROR, "HID app was unregistered by the Bluetooth stack.")
                return
            }
            val already = hid?.connectedDevices?.firstOrNull()
            if (already != null) {
                onConnected(already)
                return
            }
            setStatus(HidStatus.REGISTERED, "Ready. Waiting for a PC to connect.")
            val last = lastHost()
            if (autoReconnect() && last != null && !userDisconnected) {
                val bonded = adapter?.bondedDevices.orEmpty().firstOrNull { it.address == last }
                if (bonded != null) {
                    log("Auto-reconnecting to ${safeName(bonded)}")
                    connectTo(bonded.address)
                }
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> onConnected(device)
                BluetoothProfile.STATE_CONNECTING -> {
                    log("Connecting: ${safeName(device)}")
                    setStatus(HidStatus.CONNECTING, "Connecting to ${safeName(device)}...")
                }
                BluetoothProfile.STATE_DISCONNECTING -> log("Disconnecting: ${safeName(device)}")
                BluetoothProfile.STATE_DISCONNECTED -> onDisconnected(device)
            }
        }

        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            val proxy = hid ?: return
            if (type == BluetoothHidDevice.REPORT_TYPE_INPUT &&
                (id.toInt() == 0 || id.toInt() == HidReportDescriptor.REPORT_ID)
            ) {
                proxy.replyReport(device, type, HidReportDescriptor.REPORT_ID.toByte(), latestReport)
            } else {
                proxy.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
            }
        }

        override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray?) {
            hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ)
        }

        override fun onVirtualCableUnplug(device: BluetoothDevice) {
            log("Host removed the pairing (virtual cable unplug): ${safeName(device)}")
            userDisconnected = true // the PC forgot us; do not fight it with reconnect attempts
            onDisconnected(device)
        }
    }

    private fun onConnected(device: BluetoothDevice) {
        host = device
        reconnectAttempts = 0
        userDisconnected = false
        main.removeCallbacksAndMessages(RECONNECT_TOKEN)
        log("CONNECTED to ${safeName(device)} (${device.address})")
        _state.update {
            it.copy(
                status = HidStatus.CONNECTED,
                message = "Connected to ${safeName(device)}",
                hostName = safeName(device),
                hostAddress = device.address,
            )
        }
        onHostConnected(device.address)
    }

    private fun onDisconnected(device: BluetoothDevice) {
        if (host?.address == device.address || host == null) host = null
        log("Disconnected: ${safeName(device)}")
        _state.update {
            it.copy(
                status = if (registered) HidStatus.REGISTERED else HidStatus.ERROR,
                message = "Disconnected. Waiting for a PC to connect.",
                hostName = null,
                hostAddress = null,
            )
        }
        scheduleReconnect(device)
    }

    private fun scheduleReconnect(device: BluetoothDevice) {
        if (!autoReconnect() || userDisconnected || !registered || reconnectAttempts >= MAX_RECONNECTS) return
        reconnectAttempts++
        val delayMs = 2000L * reconnectAttempts
        log("Reconnect attempt $reconnectAttempts/$MAX_RECONNECTS in ${delayMs / 1000}s")
        main.postAtTime({
            if (host == null && registered && !userDisconnected) connectTo(device.address)
        }, RECONNECT_TOKEN, android.os.SystemClock.uptimeMillis() + delayMs)
    }

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_OFF -> {
                    log("Bluetooth turned off")
                    hid = null
                    host = null
                    registered = false
                    setStatus(HidStatus.BLUETOOTH_OFF, "Bluetooth is turned off.")
                }
                BluetoothAdapter.STATE_ON -> {
                    log("Bluetooth turned on")
                    userDisconnected = false
                    start()
                }
            }
        }
    }

    private fun registerStateReceiver() {
        if (stateReceiverRegistered) return
        ContextCompat.registerReceiver(
            context,
            stateReceiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        stateReceiverRegistered = true
    }

    // ---------------------------------------------------------------- helpers

    private fun safeName(device: BluetoothDevice): String =
        runCatching { device.name }.getOrNull() ?: device.address

    private fun setStatus(status: HidStatus, message: String) {
        log("[$status] $message")
        _state.update { it.copy(status = status, message = message) }
    }

    private fun log(message: String) {
        Log.i(TAG, message)
        val line = "${timeFormat.format(Date())}  $message"
        _state.update { it.copy(log = (it.log + line).takeLast(LOG_LINES)) }
    }

    private companion object {
        const val TAG = "GyroDriveBT"
        const val PROXY_TIMEOUT_MS = 6000L
        const val MAX_RECONNECTS = 5
        const val LOG_LINES = 40
        val RECONNECT_TOKEN = Any()
    }
}
