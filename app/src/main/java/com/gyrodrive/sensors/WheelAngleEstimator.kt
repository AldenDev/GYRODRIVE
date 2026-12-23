package com.gyrodrive.sensors

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Estimates how far the phone has been turned like a steering wheel (rotation about the axis
 * that points out of the screen), relative to a calibrated neutral pose.
 *
 * Sign convention: positive = clockwise as seen by the player = steer right.
 *
 * Sensor fusion (complementary filter):
 *  - the gyroscope's Z rate is integrated for fast, low-latency response;
 *  - the direction of gravity in the screen plane (accelerometer) slowly pulls the estimate back,
 *    so gyro bias can never accumulate into permanent drift;
 *  - the gravity correction is skipped while the phone is nearly flat (direction undefined) and
 *    weakened while the phone is being shaken (|a| far from 1 g).
 *
 * Pure Kotlin, no Android dependencies, so it can be unit-tested on the JVM.
 */
class WheelAngleEstimator(private val gyroAvailable: Boolean) {

    /** Current estimate in radians, clockwise positive, relative to the calibrated neutral. */
    var angleRad: Float = 0f
        private set

    /** True while waiting for the phone to be held still so that the neutral pose can be captured. */
    var calibrating: Boolean = true
        private set

    /** False when gravity lies (almost) perpendicular to the screen, i.e. the phone is held flat. */
    var orientationUsable: Boolean = true
        private set

    private var ax = 0f
    private var ay = 0f
    private var az = 0f
    private var hasAccel = false

    private var refAngle = 0f
    private var hasReference = false
    private var gyroBias = 0f

    private var steadyTime = 0f
    private var calibrationTime = 0f
    private var sumCos = 0f
    private var sumSin = 0f
    private var sumGz = 0f
    private var samples = 0

    fun onAccelerometer(x: Float, y: Float, z: Float) {
        ax = x; ay = y; az = z
        hasAccel = true
    }

    /** Start capturing a new neutral pose as soon as the phone is held still. */
    fun requestCalibration() {
        calibrating = true
        steadyTime = 0f
        calibrationTime = 0f
        clearAccumulators()
    }

    /**
     * Advance the filter by [dt] seconds. [gz] is the gyroscope rate about the Z axis in rad/s
     * (pass 0 when no gyroscope exists; the estimate then follows the accelerometer only).
     */
    fun step(gz: Float, dt: Float) {
        if (!hasAccel || dt <= 0f) return
        val axy = hypot(ax, ay)
        orientationUsable = axy >= MIN_PLANE_ACCEL
        val measuredAbs = atan2(ay, ax)

        if (calibrating) {
            calibrationTime += dt
            val moving = abs(gz - gyroBias) > STEADY_RATE || !orientationUsable
            if (moving && calibrationTime < CALIBRATION_TIMEOUT) {
                steadyTime = 0f
                clearAccumulators()
            } else {
                steadyTime += dt
                if (orientationUsable) {
                    sumCos += (ax / axy)
                    sumSin += (ay / axy)
                    sumGz += gz
                    samples++
                }
            }
            if ((steadyTime >= STEADY_HOLD || calibrationTime >= CALIBRATION_TIMEOUT)) finishCalibration()
            return
        }
        if (!hasReference) return

        if (gyroAvailable) angleRad += -(gz - gyroBias) * dt

        if (orientationUsable) {
            val measured = wrap(measuredAbs - refAngle)
            var k = if (gyroAvailable) dt / (FUSION_TAU + dt) else dt / (ACCEL_ONLY_TAU + dt)
            val g = sqrt(ax * ax + ay * ay + az * az)
            if (abs(g - GRAVITY) > SHAKE_TOLERANCE) k *= 0.1f
            angleRad += wrap(measured - angleRad) * k
        }
        angleRad = wrap(angleRad)
    }

    private fun finishCalibration() {
        if (samples > 0) {
            refAngle = atan2(sumSin, sumCos)
            gyroBias = if (gyroAvailable) sumGz / samples else 0f
            hasReference = true
            angleRad = 0f
        }
        calibrating = false
        clearAccumulators()
    }

    private fun clearAccumulators() {
        sumCos = 0f; sumSin = 0f; sumGz = 0f; samples = 0
    }

    companion object {
        const val GRAVITY = 9.81f
        const val MIN_PLANE_ACCEL = 3.0f      // m/s^2 of gravity that must lie in the screen plane
        const val STEADY_RATE = 0.15f         // rad/s considered "held still"
        const val STEADY_HOLD = 0.5f          // s of stillness needed to calibrate
        const val CALIBRATION_TIMEOUT = 6f    // s, then calibrate with whatever we have
        const val FUSION_TAU = 0.8f           // s, gravity correction time constant
        const val ACCEL_ONLY_TAU = 0.06f      // s, low-pass when there is no gyroscope
        const val SHAKE_TOLERANCE = 2.5f      // m/s^2

        fun wrap(a: Float): Float {
            var x = a
            val twoPi = (2 * PI).toFloat()
            while (x > PI) x -= twoPi
            while (x < -PI) x += twoPi
            return x
        }
    }
}
