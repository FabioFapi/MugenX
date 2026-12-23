package com.rix.mugenx.feature.settings.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The color picker's conversions: hex code, color and HSV must agree in every direction. */
class ColorPickerTest {

    @Test
    fun `hex code - full, short, with or without the hash`() {
        assertEquals(Color(0xFFB98F1C), parseHexColor("#B98F1C"))
        assertEquals(Color(0xFFB98F1C), parseHexColor("b98f1c"))
        assertEquals(Color(0xFFFFAA00), parseHexColor("#FA0"))
        assertEquals(Color(0xFF000000), parseHexColor(" 000000 "))
    }

    @Test
    fun `hex code - anything else is not a color`() {
        listOf("", "#", "B98F1", "B98F1CC", "GGGGGG", "#12 456").forEach { assertNull(parseHexColor(it), it) }
    }

    @Test
    fun `color back to hex`() {
        assertEquals("B98F1C", Color(0xFFB98F1C).toHex())
        assertEquals("00000A", Color(0xFF00000A).toHex())
        assertEquals("FFFFFF", Color.White.toHex())
    }

    @Test
    fun `HSV of the primary colors`() {
        assertHsv(Hsv(0f, 1f, 1f), Hsv.of(Color.Red))
        assertHsv(Hsv(120f, 1f, 1f), Hsv.of(Color.Green))
        assertHsv(Hsv(240f, 1f, 1f), Hsv.of(Color.Blue))
        assertHsv(Hsv(0f, 0f, 1f), Hsv.of(Color.White))
        assertHsv(Hsv(0f, 0f, 0f), Hsv.of(Color.Black))
    }

    @Test
    fun `every preset survives color to HSV and back`() {
        listOf(0xFFB98F1C, 0xFF6750A4, 0xFF1E88E5, 0xFF00897B, 0xFFE53935, 0xFFD81B60, 0xFF607D8B, 0xFF795548).forEach { argb ->
            val color = Color(argb)
            assertEquals(color.toHex(), Hsv.of(color).toColor().toHex(), "0x" + argb.toString(16))
        }
    }

    private fun assertHsv(expected: Hsv, actual: Hsv) {
        assertTrue(
            abs(expected.hue - actual.hue) < 0.5f && abs(expected.saturation - actual.saturation) < 0.01f && abs(expected.value - actual.value) < 0.01f,
            "expected $expected, was $actual",
        )
    }
}
