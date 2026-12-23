package com.gyrodrive.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Battery level (0..100) of this phone, or null when unavailable. */
class BatteryMonitor(private val context: Context) {
    private val _level = MutableStateFlow<Int?>(null)
    val level: StateFlow<Int?> = _level.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) = publish(intent)
    }

    fun start() {
        // ACTION_BATTERY_CHANGED is sticky, so registering returns the current value immediately.
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.let { publish(it) }
    }

    fun stop() {
        runCatching { context.unregisterReceiver(receiver) }
    }

    private fun publish(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        _level.value = if (level >= 0 && scale > 0) level * 100 / scale else null
    }
}
