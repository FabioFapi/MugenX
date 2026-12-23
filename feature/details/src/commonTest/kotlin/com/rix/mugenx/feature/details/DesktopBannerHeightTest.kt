package com.rix.mugenx.feature.details

import androidx.compose.ui.unit.dp
import com.rix.mugenx.feature.details.components.desktopBannerHeight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * JVM tests for the height of the desktop details banner: it takes what the window leaves once
 * the content peek is out, within bounds, and never gets taller than the 16:9 backdrop.
 */

class DesktopBannerHeightTest {

    @Test
    fun `a default window gets a banner well over the old 46 percent share`() {
        assertEquals(524.dp, desktopBannerHeight(1280.dp, 800.dp))
    }

    @Test
    fun `a taller window gets a taller banner`() {
        assertTrue(desktopBannerHeight(1600.dp, 1000.dp) > desktopBannerHeight(1600.dp, 800.dp))
    }

    @Test
    fun `the content peek stays the same whatever the window height`() {
        for (height in listOf(700.dp, 800.dp, 900.dp, 1000.dp)) {
            val banner = desktopBannerHeight(1920.dp, height)
            assertEquals(220.dp, height - banner - 56.dp, "window height $height")
        }
    }

    @Test
    fun `a very tall window is capped`() {
        assertEquals(800.dp, desktopBannerHeight(3000.dp, 2000.dp))
    }

    @Test
    fun `a low window keeps the minimum`() {
        assertEquals(380.dp, desktopBannerHeight(1280.dp, 400.dp))
    }

    @Test
    fun `a narrow window does not get a banner taller than the backdrop`() {
        assertEquals(900.dp / (16f / 9f), desktopBannerHeight(900.dp, 1000.dp))
    }
}
