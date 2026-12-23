package com.gyrodrive.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns the Android sensors and feeds a [WheelAngleEstimator].
 * Sensor callbacks run on a dedicated high-priority thread to keep latency low.
 */
class GyroscopeManager(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val gyroscope: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    val hasGyroscope: Boolean get() = gyroscope != null
    val hasAccelerometer: Boolean get() = accelerometer != null

    private val estimator = WheelAngleEstimator(gyroAvailable = gyroscope != null)

    /** Called on the sensor thread with (angle in degrees, clockwise positive; dt in seconds). */
    @Volatile
    var onUpdate: ((angleDeg: Float, dtSec: Float) -> Unit)? = null

    private val _calibrating = MutableStateFlow(true)
    val calibrating: StateFlow<Boolean> = _calibrating.asStateFlow()

    private val _orientationUsable = MutableStateFlow(true)
    val orientationUsable: StateFlow<Boolean> = _orientationUsable.asStateFlow()

    /** Number of gyroscope/accelerometer events received; proves the sensors are alive. */
    private val _eventCount = MutableStateFlow(0L)
    val eventCount: StateFlow<Long> = _eventCount.asStateFlow()

    private var thread: HandlerThread? = null
    private var lastTimestampNs = 0L
    private var counter = 0L

    fun start() {
        if (thread != null || accelerometer == null || sensorManager == null) return
        val t = HandlerThread("GyroDrive-Sensors", android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY).also { it.start() }
        thread = t
        val handler = Handler(t.looper)
        lastTimestampNs = 0L
        estimator.requestCalibration()
        _calibrating.value = true
        // 5000 us = 200 Hz, the highest rate that needs no HIGH_SAMPLING_RATE_SENSORS permission.
        sensorManager.registerListener(this, accelerometer, SAMPLING_US, handler)
        gyroscope?.let { sensorManager.registerListener(this, it, SAMPLING_US, handler) }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
        thread?.quitSafely()
        thread = null
    }

    /** Re-capture the neutral position; the phone must be held still for about half a second. */
    fun calibrate() {
        estimator.requestCalibration()
        _calibrating.value = true
    }

    override fun onSensorChanged(event: SensorEvent) {
        val dt = if (lastTimestampNs == 0L) 0f else ((event.timestamp - lastTimestampNs) / 1e9f).coerceIn(0f, 0.1f)
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                estimator.onAccelerometer(event.values[0], event.values[1], event.values[2])
                if (gyroscope == null) {
                    lastTimestampNs = event.timestamp
                    estimator.step(0f, dt)
                    publish(dt)
                }
            }
            Sensor.TYPE_GYROSCOPE -> {
                lastTimestampNs = event.timestamp
                estimator.step(event.values[2], dt)
                publish(dt)
            }
        }
    }

    private fun publish(dt: Float) {
        if (dt <= 0f) return
        _calibrating.value = estimator.calibrating
        _orientationUsable.value = estimator.orientationUsable
        if (++counter % 20L == 0L) _eventCount.value = counter
        val degrees = Math.toDegrees(estimator.angleRad.toDouble()).toFloat()
        onUpdate?.invoke(degrees, dt)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val SAMPLING_US = 5000
    }
}
