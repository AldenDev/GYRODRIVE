package com.gyrodrive.bluetooth

/** One input report; field ranges match [HidReportDescriptor]. */
data class GamepadReport(
    val leftX: Int = 0,        // -32767..32767
    val leftY: Int = 0,
    val rightX: Int = 0,
    val rightY: Int = 0,
    val leftTrigger: Int = 0,  // 0..255
    val rightTrigger: Int = 0,
    val buttons: Int = 0,      // bit i = button i+1 (16 bits)
    val hat: Int = 0,          // 0 = released, 1..8 = N, NE, E, SE, S, SW, W, NW
) {
    fun toBytes(): ByteArray {
        val b = ByteArray(HidReportDescriptor.PAYLOAD_SIZE)
        putShort(b, 0, leftX.coerceIn(-AXIS_MAX, AXIS_MAX))
        putShort(b, 2, leftY.coerceIn(-AXIS_MAX, AXIS_MAX))
        putShort(b, 4, rightX.coerceIn(-AXIS_MAX, AXIS_MAX))
        putShort(b, 6, rightY.coerceIn(-AXIS_MAX, AXIS_MAX))
        b[8] = leftTrigger.coerceIn(0, 255).toByte()
        b[9] = rightTrigger.coerceIn(0, 255).toByte()
        putShort(b, 10, buttons and 0xFFFF)
        b[12] = (hat.coerceIn(0, 8) and 0x0F).toByte()
        return b
    }

    private fun putShort(b: ByteArray, offset: Int, value: Int) {
        b[offset] = (value and 0xFF).toByte()
        b[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }

    companion object {
        const val AXIS_MAX = 32767

        /** Neutral report: sticks centred, nothing pressed. */
        val NEUTRAL = GamepadReport()
    }
}
