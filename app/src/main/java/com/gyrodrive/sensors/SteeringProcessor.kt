package com.gyrodrive.sensors

import com.gyrodrive.model.AppSettings
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sign

/**
 * Turns the fused wheel angle (degrees, clockwise positive) into a steering value in -1..1:
 * normalise by max angle -> deadzone -> response curve -> sensitivity -> inversion -> smoothing.
 *
 * Smoothing is a time-based exponential filter, so the output glides back to exactly 0 when
 * the phone returns to its calibrated neutral position.
 */
class SteeringProcessor {
    private var smoothed = 0f

    fun reset() {
        smoothed = 0f
    }

    fun process(angleDeg: Float, dtSec: Float, s: AppSettings): Float {
        val target = shape(angleDeg, s)
        val tau = s.smoothing.coerceIn(0f, 1f) * MAX_TAU_SEC
        smoothed = if (tau <= 0.0005f || dtSec <= 0f) {
            target
        } else {
            smoothed + (target - smoothed) * (1f - exp(-dtSec / tau))
        }
        if (abs(smoothed) < SNAP_TO_ZERO && target == 0f) smoothed = 0f
        return smoothed
    }

    /** Stateless part of the pipeline (everything except smoothing). Exposed for tests. */
    fun shape(angleDeg: Float, s: AppSettings): Float {
        val maxAngle = s.maxAngleDeg.coerceAtLeast(1f)
        var x = (angleDeg / maxAngle).coerceIn(-1f, 1f)
        val dz = s.deadzone.coerceIn(0f, 0.9f)
        val mag = abs(x)
        x = if (mag <= dz) 0f else sign(x) * ((mag - dz) / (1f - dz))
        x = sign(x) * abs(x).pow(s.response.coerceIn(0.3f, 4f))
        x = (x * s.sensitivity).coerceIn(-1f, 1f)
        if (s.invertSteering) x = -x
        return x
    }

    private companion object {
        const val MAX_TAU_SEC = 0.25f
        const val SNAP_TO_ZERO = 0.002f
    }
}
