package com.gyrodrive.bluetooth

/**
 * HID report descriptor for the GyroDrive gamepad (single input report, Report ID 1).
 *
 * Payload layout (13 bytes after the report-ID byte, little-endian) - MUST match
 * [GamepadReport.toBytes]; this is verified by HidDescriptorTest.
 *
 *  bytes 0-1   X   (left stick X)   signed 16-bit, -32767..32767   <- steering
 *  bytes 2-3   Y   (left stick Y)   signed 16-bit
 *  bytes 4-5   Rx  (right stick X)  signed 16-bit
 *  bytes 6-7   Ry  (right stick Y)  signed 16-bit
 *  byte  8     Z   (left trigger)   unsigned 8-bit, 0..255          <- brake
 *  byte  9     Rz  (right trigger)  unsigned 8-bit, 0..255          <- accelerator
 *  bytes 10-11 16 buttons (bit 0 = Button 1 ... bit 15 = Button 16)
 *  byte  12    low nibble: hat switch (0 = released, 1 = N, 2 = NE ... 8 = NW); high nibble: padding
 *
 * Note: the Android API takes the report ID as a separate argument to sendReport(), so the
 * payload handed to it does NOT contain the ID byte.
 */
object HidReportDescriptor {
    const val REPORT_ID = 1
    const val PAYLOAD_SIZE = 13

    @Suppress("MagicNumber")
    val BYTES: ByteArray = intArrayOf(
        0x05, 0x01,             // Usage Page (Generic Desktop)
        0x09, 0x05,             // Usage (Game Pad)
        0xA1, 0x01,             // Collection (Application)
        0x85, REPORT_ID,        //   Report ID (1)

        0x09, 0x30,             //   Usage (X)
        0x09, 0x31,             //   Usage (Y)
        0x09, 0x33,             //   Usage (Rx)
        0x09, 0x34,             //   Usage (Ry)
        0x16, 0x01, 0x80,       //   Logical Minimum (-32767)
        0x26, 0xFF, 0x7F,       //   Logical Maximum (32767)
        0x75, 0x10,             //   Report Size (16)
        0x95, 0x04,             //   Report Count (4)
        0x81, 0x02,             //   Input (Data, Variable, Absolute)

        0x09, 0x32,             //   Usage (Z)   - left trigger
        0x09, 0x35,             //   Usage (Rz)  - right trigger
        0x15, 0x00,             //   Logical Minimum (0)
        0x26, 0xFF, 0x00,       //   Logical Maximum (255)
        0x75, 0x08,             //   Report Size (8)
        0x95, 0x02,             //   Report Count (2)
        0x81, 0x02,             //   Input (Data, Variable, Absolute)

        0x05, 0x09,             //   Usage Page (Button)
        0x19, 0x01,             //   Usage Minimum (Button 1)
        0x29, 0x10,             //   Usage Maximum (Button 16)
        0x15, 0x00,             //   Logical Minimum (0)
        0x25, 0x01,             //   Logical Maximum (1)
        0x75, 0x01,             //   Report Size (1)
        0x95, 0x10,             //   Report Count (16)
        0x81, 0x02,             //   Input (Data, Variable, Absolute)

        0x05, 0x01,             //   Usage Page (Generic Desktop)
        0x09, 0x39,             //   Usage (Hat Switch)
        0x15, 0x01,             //   Logical Minimum (1)
        0x25, 0x08,             //   Logical Maximum (8)
        0x35, 0x00,             //   Physical Minimum (0)
        0x46, 0x3B, 0x01,       //   Physical Maximum (315)
        0x65, 0x14,             //   Unit (English Rotation: degrees)
        0x75, 0x04,             //   Report Size (4)
        0x95, 0x01,             //   Report Count (1)
        0x81, 0x42,             //   Input (Data, Variable, Absolute, Null State)

        0x65, 0x00,             //   Unit (None)
        0x75, 0x04,             //   Report Size (4)
        0x95, 0x01,             //   Report Count (1)
        0x81, 0x03,             //   Input (Constant) - padding to a byte boundary
        0xC0,                   // End Collection
    ).map { it.toByte() }.toByteArray()
}
