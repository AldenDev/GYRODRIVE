package com.gyrodrive.model

data class AppSettings(
    /** Steering gain applied after the response curve. 0.5 .. 2.0 */
    val sensitivity: Float = 1.0f,
    /** Fraction of the maximum angle that is ignored around neutral. 0 .. 0.30 */
    val deadzone: Float = 0.04f,
    /** 0 = no filtering, 1 = very heavy filtering (adds latency). */
    val smoothing: Float = 0.25f,
    /** Response curve exponent. 1 = linear, >1 = softer around centre. 0.6 .. 2.5 */
    val response: Float = 1.2f,
    /** Phone rotation (degrees) that gives full lock. 15 .. 90 */
    val maxAngleDeg: Float = 45f,
    val invertSteering: Boolean = false,
    val vibration: Boolean = true,
    val steeringAxis: SteeringAxis = SteeringAxis.LEFT_STICK_X,
    val autoReconnect: Boolean = true,
    val bindings: Map<ControlAction, GamepadInput> = DEFAULT_BINDINGS,
    /** MAC address of the last host (PC) that connected, used for auto-reconnect. */
    val lastHostAddress: String? = null,
) {
    fun bindingFor(action: ControlAction): GamepadInput =
        bindings[action] ?: DEFAULT_BINDINGS.getValue(action)

    companion object {
        val DEFAULT_BINDINGS: Map<ControlAction, GamepadInput> = mapOf(
            ControlAction.ACCELERATOR to GamepadInput.RIGHT_TRIGGER,
            ControlAction.BRAKE to GamepadInput.LEFT_TRIGGER,
            ControlAction.HANDBRAKE to GamepadInput.BUTTON_A,
            ControlAction.NITRO to GamepadInput.BUTTON_B,
            ControlAction.GEAR_UP to GamepadInput.BUTTON_Y,
            ControlAction.GEAR_DOWN to GamepadInput.BUTTON_X,
            ControlAction.RESET to GamepadInput.START,
        )
    }
}
