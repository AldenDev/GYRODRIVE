package com.gyrodrive

import com.gyrodrive.bluetooth.GamepadReport
import com.gyrodrive.bluetooth.HidReportDescriptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parses the real descriptor bytes and checks them against the report payload layout. */
class HidDescriptorTest {

    private data class Item(val type: Int, val tag: Int, val data: Int, val signedData: Int)

    private fun parse(bytes: ByteArray): List<Item> {
        val items = mutableListOf<Item>()
        var i = 0
        while (i < bytes.size) {
            val prefix = bytes[i].toInt() and 0xFF
            val size = when (prefix and 3) { 3 -> 4; else -> prefix and 3 }
            var value = 0
            for (k in 0 until size) value = value or ((bytes[i + 1 + k].toInt() and 0xFF) shl (8 * k))
            val signed = when (size) {
                1 -> value.toByte().toInt()
                2 -> value.toShort().toInt()
                else -> value
            }
            items += Item((prefix shr 2) and 3, prefix shr 4, value, signed)
            i += 1 + size
        }
        return items
    }

    @Test
    fun descriptorIsStructurallyBalanced() {
        val items = parse(HidReportDescriptor.BYTES)
        val opens = items.count { it.type == 0 && it.tag == 0xA }
        val closes = items.count { it.type == 0 && it.tag == 0xC }
        assertEquals(1, opens)
        assertEquals(opens, closes)
    }

    @Test
    fun inputBitsMatchPayloadSize() {
        var size = 0
        var count = 0
        var bits = 0
        parse(HidReportDescriptor.BYTES).forEach {
            if (it.type == 1 && it.tag == 7) size = it.data      // Report Size (global)
            if (it.type == 1 && it.tag == 9) count = it.data     // Report Count (global)
            if (it.type == 0 && it.tag == 8) bits += size * count // Input (main)
        }
        assertEquals("descriptor payload bits", HidReportDescriptor.PAYLOAD_SIZE * 8, bits)
        assertEquals(HidReportDescriptor.PAYLOAD_SIZE, GamepadReport().toBytes().size)
    }

    @Test
    fun reportIdMatches() {
        val id = parse(HidReportDescriptor.BYTES).first { it.type == 1 && it.tag == 8 }
        assertEquals(HidReportDescriptor.REPORT_ID, id.data)
    }

    @Test
    fun axisRangesMatchEncoder() {
        val items = parse(HidReportDescriptor.BYTES)
        val min = items.first { it.type == 1 && it.tag == 1 }.signedData
        val max = items.first { it.type == 1 && it.tag == 2 }.signedData
        assertEquals(-GamepadReport.AXIS_MAX, min)
        assertEquals(GamepadReport.AXIS_MAX, max)
    }

    @Test
    fun payloadLayout() {
        val r = GamepadReport(
            leftX = -32767, leftY = 1, rightX = 258, rightY = -2,
            leftTrigger = 200, rightTrigger = 255, buttons = 0b1000_0000_0000_0101, hat = 3,
        ).toBytes()
        // X = -32767 = 0x8001 little endian
        assertEquals(0x01, r[0].toInt() and 0xFF); assertEquals(0x80, r[1].toInt() and 0xFF)
        assertEquals(0x01, r[2].toInt() and 0xFF); assertEquals(0x00, r[3].toInt() and 0xFF)
        assertEquals(0x02, r[4].toInt() and 0xFF); assertEquals(0x01, r[5].toInt() and 0xFF)
        assertEquals(0xFE, r[6].toInt() and 0xFF); assertEquals(0xFF, r[7].toInt() and 0xFF)
        assertEquals(200, r[8].toInt() and 0xFF)
        assertEquals(255, r[9].toInt() and 0xFF)
        assertEquals(0x05, r[10].toInt() and 0xFF); assertEquals(0x80, r[11].toInt() and 0xFF)
        assertEquals(3, r[12].toInt() and 0xFF)
        assertTrue(GamepadReport.NEUTRAL.toBytes().all { it.toInt() == 0 })
    }

    @Test
    fun outOfRangeValuesAreClamped() {
        val r = GamepadReport(leftX = 99999, leftTrigger = 999, hat = 99).toBytes()
        assertEquals(0xFF, r[0].toInt() and 0xFF); assertEquals(0x7F, r[1].toInt() and 0xFF)
        assertEquals(255, r[8].toInt() and 0xFF)
        assertEquals(8, r[12].toInt() and 0xFF)
    }
}
