package com.rix.mugenx.feature.watchparty

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoomComponentsTest {
    @Test
    fun `initials are the first letters of the first two words`() {
        assertEquals("GR", initialsOf("Giulia Rossi"))
        assertEquals("GM", initialsOf("giulia   maria rossi"))
        assertEquals("F", initialsOf("Franco"))
    }

    @Test
    fun `initials of an empty name are a placeholder`() {
        assertEquals("?", initialsOf(""))
        assertEquals("?", initialsOf("   "))
    }

    @Test
    fun `an emoji at the start is kept whole`() {
        assertEquals("🔥", initialsOf("🔥"))
        assertEquals("🔥M", initialsOf("🔥 Marco"))
    }

    @Test
    fun `the color depends only on the name`() {
        assertEquals(avatarHue("Giulia"), avatarHue("  giulia "))
        assertTrue(avatarHue("Giulia") != avatarHue("Marco"))
    }

    @Test
    fun `the hue is always a valid angle`() {
        listOf("", "a", "Zzzzzzzzzzzzzzzzzzzzzzzzzzzz", "🔥🔥🔥", "Giulia Rossi").forEach {
            val hue = avatarHue(it)
            assertTrue(hue >= 0f && hue < 360f, "hue $hue for '$it'")
        }
    }
}
