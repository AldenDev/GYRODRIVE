package com.gyrodrive.model

/** In-game actions exposed on the touch UI. Each one is bound to a [GamepadInput]. */
enum class ControlAction(val label: String) {
    ACCELERATOR("Accelerator"),
    BRAKE("Brake"),
    HANDBRAKE("Handbrake"),
    NITRO("Nitro"),
    GEAR_UP("Gear Up"),
    GEAR_DOWN("Gear Down"),
    RESET("Reset Vehicle"),
}

/**
 * Physical inputs of the virtual gamepad. [buttonIndex] is the 0-based bit position inside the
 * HID button field (-1 for non-button inputs such as triggers and the D-pad).
 */
enum class GamepadInput(val label: String, val buttonIndex: Int = -1) {
    BUTTON_A("A", 0),
    BUTTON_B("B", 1),
    BUTTON_X("X", 2),
    BUTTON_Y("Y", 3),
    LEFT_BUMPER("LB", 4),
    RIGHT_BUMPER("RB", 5),
    BACK("Back / View", 6),
    START("Start / Menu", 7),
    LEFT_STICK_CLICK("L3 (stick click)", 8),
    RIGHT_STICK_CLICK("R3 (stick click)", 9),
    DPAD_UP("D-Pad Up"),
    DPAD_DOWN("D-Pad Down"),
    DPAD_LEFT("D-Pad Left"),
    DPAD_RIGHT("D-Pad Right"),
    LEFT_TRIGGER("LT (analog)"),
    RIGHT_TRIGGER("RT (analog)"),
}

/** Which analog stick axis carries the gyroscope steering. */
enum class SteeringAxis(val label: String) {
    LEFT_STICK_X("Left stick X"),
    RIGHT_STICK_X("Right stick X"),
}

/** Snapshot of what the user is doing right now; input of the gamepad mapper. */
data class ControllerState(
    /** Processed steering, -1 (full left) .. +1 (full right). */
    val steering: Float = 0f,
    val pressed: Set<ControlAction> = emptySet(),
)
