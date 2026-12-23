package com.gyrodrive

import com.gyrodrive.bluetooth.GamepadReport
import com.gyrodrive.input.GamepadMapper
import com.gyrodrive.model.AppSettings
import com.gyrodrive.model.ControlAction
import com.gyrodrive.model.ControllerState
import com.gyrodrive.model.GamepadInput
import com.gyrodrive.model.SteeringAxis
import com.gyrodrive.sensors.SteeringProcessor
import com.gyrodrive.sensors.WheelAngleEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class SteeringAndMappingTest {
    private val linear = AppSettings(sensitivity = 1f, deadzone = 0f, smoothing = 0f, response = 1f, maxAngleDeg = 45f)

    // ---------------- SteeringProcessor
    @Test fun fullLockAtMaxAngle() {
        val p = SteeringProcessor()
        assertEquals(1f, p.process(45f, 0.01f, linear), 1e-4f)
        assertEquals(-1f, p.process(-90f, 0.01f, linear), 1e-4f)
        assertEquals(0.5f, p.process(22.5f, 0.01f, linear), 1e-4f)
    }

    @Test fun deadzoneSwallowsSmallAnglesAndRescales() {
        val s = linear.copy(deadzone = 0.1f)
        val p = SteeringProcessor()
        assertEquals(0f, p.process(3f, 0.01f, s), 0f)           // 3/45 = 6.7% < 10%
        assertEquals(1f, p.process(45f, 0.01f, s), 1e-4f)       // still reaches full lock
    }

    @Test fun inversionFlipsSign() {
        val p = SteeringProcessor()
        assertEquals(-0.5f, p.process(22.5f, 0.01f, linear.copy(invertSteering = true)), 1e-4f)
    }

    @Test fun responseCurveSoftensCentre() {
        val p = SteeringProcessor()
        assertTrue(p.shape(11.25f, linear.copy(response = 2f)) < 0.25f)
    }

    @Test fun smoothingReturnsToExactlyZero() {
        val s = linear.copy(smoothing = 0.5f)
        val p = SteeringProcessor()
        repeat(100) { p.process(45f, 0.005f, s) }
        var v = 1f
        repeat(600) { v = p.process(0f, 0.005f, s) }
        assertEquals(0f, v, 0f)
    }

    // ---------------- WheelAngleEstimator (sign convention: clockwise = positive)
    private fun upright(angleCw: Double): Triple<Float, Float, Float> {
        // device rotated clockwise by angleCw -> "up" vector rotates counter-clockwise in device frame
        return Triple((9.81 * cos(angleCw)).toFloat(), (9.81 * sin(angleCw)).toFloat(), 0f)
    }

    private fun calibrated(): WheelAngleEstimator {
        val e = WheelAngleEstimator(gyroAvailable = true)
        e.requestCalibration()
        repeat(300) {
            val (x, y, z) = upright(0.0)
            e.onAccelerometer(x, y, z); e.step(0f, 0.005f)
        }
        assertTrue("calibration should finish when still", !e.calibrating)
        return e
    }

    @Test fun clockwiseTurnIsPositive() {
        val e = calibrated()
        val target = 30.0 * PI / 180
        var a = 0.0
        val rate = -1.0 // gz < 0 = clockwise seen from the front
        while (a < target) {
            a += -rate * 0.005
            val (x, y, z) = upright(a)
            e.onAccelerometer(x, y, z); e.step(rate.toFloat(), 0.005f)
        }
        assertEquals(30.0, Math.toDegrees(e.angleRad.toDouble()), 2.0)
    }

    @Test fun gyroBiasDoesNotCauseDrift() {
        val e = calibrated()
        repeat(200 * 60) { // one minute still, with a 0.02 rad/s gyro bias that appeared after calibration
            val (x, y, z) = upright(0.0)
            e.onAccelerometer(x, y, z); e.step(0.02f, 0.005f)
        }
        assertTrue("drift ${Math.toDegrees(e.angleRad.toDouble())} deg", abs(Math.toDegrees(e.angleRad.toDouble())) < 2.0)
    }

    @Test fun returnsToNeutralWhenPhoneReturns() {
        val e = calibrated()
        repeat(400) { val (x, y, z) = upright(0.5); e.onAccelerometer(x, y, z); e.step(0f, 0.005f) }
        assertTrue(e.angleRad > 0.3f)
        repeat(2000) { val (x, y, z) = upright(0.0); e.onAccelerometer(x, y, z); e.step(0f, 0.005f) }
        assertEquals(0f, e.angleRad, 0.02f)
    }

    // ---------------- GamepadMapper
    @Test fun defaultMappingMatchesSpecification() {
        val m = GamepadMapper()
        val all = ControlAction.entries.toSet()
        var r = GamepadReport()
        repeat(50) { r = m.map(ControllerState(0.5f, all), AppSettings(), 0.01f) }
        assertEquals(255, r.rightTrigger)   // accelerator = RT
        assertEquals(255, r.leftTrigger)    // brake = LT
        val a = 1 shl GamepadInput.BUTTON_A.buttonIndex
        val b = 1 shl GamepadInput.BUTTON_B.buttonIndex
        val x = 1 shl GamepadInput.BUTTON_X.buttonIndex
        val y = 1 shl GamepadInput.BUTTON_Y.buttonIndex
        val start = 1 shl GamepadInput.START.buttonIndex
        assertEquals(a or b or x or y or start, r.buttons)
        assertEquals(16384.0, r.leftX.toDouble(), 1.0)
        assertEquals(0, r.rightX)
    }

    @Test fun customBindingAndAxisAreHonoured() {
        val s = AppSettings(
            steeringAxis = SteeringAxis.RIGHT_STICK_X,
            bindings = AppSettings.DEFAULT_BINDINGS + (ControlAction.NITRO to GamepadInput.RIGHT_BUMPER),
        )
        val r = GamepadMapper().map(ControllerState(-1f, setOf(ControlAction.NITRO)), s, 0.01f)
        assertEquals(1 shl GamepadInput.RIGHT_BUMPER.buttonIndex, r.buttons)
        assertEquals(-32767, r.rightX)
        assertEquals(0, r.leftX)
    }

    @Test fun triggerRampsInsteadOfJumping() {
        val m = GamepadMapper()
        val first = m.map(ControllerState(0f, setOf(ControlAction.ACCELERATOR)), AppSettings(), 0.008f)
        assertTrue(first.rightTrigger in 1..254)
    }

    @Test fun hatDirections() {
        assertEquals(0, GamepadMapper.hatValue(false, false, false, false))
        assertEquals(1, GamepadMapper.hatValue(true, false, false, false))
        assertEquals(2, GamepadMapper.hatValue(true, false, false, true))
        assertEquals(7, GamepadMapper.hatValue(false, false, true, false))
        assertEquals(0, GamepadMapper.hatValue(true, true, false, false)) // opposing directions cancel
    }
}
