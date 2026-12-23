package com.gyrodrive.input

import com.gyrodrive.bluetooth.GamepadReport
import com.gyrodrive.model.AppSettings
import com.gyrodrive.model.ControlAction
import com.gyrodrive.model.ControllerState
import com.gyrodrive.model.GamepadInput
import com.gyrodrive.model.SteeringAxis
import kotlin.math.roundToInt

/**
 * Converts UI state + user-configured bindings into a [GamepadReport].
 *
 * Trigger outputs go through a short attack/release ramp so that a finger press produces an
 * analog rise instead of an instant 0 -> 255 step (feels better in racing games).
 * The mapper is stateful only because of this ramp.
 */
class GamepadMapper {
    private var leftTrigger = 0f
    private var rightTrigger = 0f

    fun map(state: ControllerState, settings: AppSettings, dtSec: Float): GamepadReport {
        var buttons = 0
        var up = false
        var down = false
        var left = false
        var right = false
        var ltTarget = 0f
        var rtTarget = 0f

        for (action in state.pressed) {
            when (val input = settings.bindingFor(action)) {
                GamepadInput.DPAD_UP -> up = true
                GamepadInput.DPAD_DOWN -> down = true
                GamepadInput.DPAD_LEFT -> left = true
                GamepadInput.DPAD_RIGHT -> right = true
                GamepadInput.LEFT_TRIGGER -> ltTarget = 1f
                GamepadInput.RIGHT_TRIGGER -> rtTarget = 1f
                else -> if (input.buttonIndex >= 0) buttons = buttons or (1 shl input.buttonIndex)
            }
        }

        leftTrigger = approach(leftTrigger, ltTarget, dtSec)
        rightTrigger = approach(rightTrigger, rtTarget, dtSec)

        val steer = (state.steering.coerceIn(-1f, 1f) * GamepadReport.AXIS_MAX).roundToInt()
        return GamepadReport(
            leftX = if (settings.steeringAxis == SteeringAxis.LEFT_STICK_X) steer else 0,
            rightX = if (settings.steeringAxis == SteeringAxis.RIGHT_STICK_X) steer else 0,
            leftTrigger = (leftTrigger * 255f).roundToInt(),
            rightTrigger = (rightTrigger * 255f).roundToInt(),
            buttons = buttons,
            hat = hatValue(up, down, left, right),
        )
    }

    fun reset() {
        leftTrigger = 0f
        rightTrigger = 0f
    }

    private fun approach(current: Float, target: Float, dt: Float): Float {
        val rate = if (target > current) RISE_PER_SEC else FALL_PER_SEC
        val step = rate * dt.coerceIn(0f, 0.1f)
        return when {
            current < target -> minOf(target, current + step)
            current > target -> maxOf(target, current - step)
            else -> current
        }
    }

    companion object {
        const val RISE_PER_SEC = 12f   // ~80 ms to full
        const val FALL_PER_SEC = 20f   // ~50 ms to zero

        fun hatValue(up: Boolean, down: Boolean, left: Boolean, right: Boolean): Int {
            val v = (up && !down)
            val d = (down && !up)
            val l = (left && !right)
            val r = (right && !left)
            return when {
                v && r -> 2
                v && l -> 8
                d && r -> 4
                d && l -> 6
                v -> 1
                r -> 3
                d -> 5
                l -> 7
                else -> 0
            }
        }
    }
}
