package com.rix.mugenx.core.ui.modifier

import kotlin.test.Test
import kotlin.test.assertEquals

/** The scroll distances TV lists use to follow the remote's focus (see TvScroll.kt). */
class TvScrollTest {
    private val container = 540f

    @Test
    fun `pivot puts the leading edge of an element that fits at 30 percent`() {
        assertEquals(238f, tvPivotScrollDistance(offset = 400f, size = 100f, containerSize = container))
        assertEquals(-262f, tvPivotScrollDistance(offset = -100f, size = 100f, containerSize = container))
    }

    @Test
    fun `pivot ends a tall element at the end of the list`() {
        assertEquals(160f, tvPivotScrollDistance(offset = 300f, size = 400f, containerSize = container))
    }

    @Test
    fun `pivot leaves an element taller than the list at the pivot`() {
        assertEquals(-62f, tvPivotScrollDistance(offset = 100f, size = 700f, containerSize = container))
    }

    @Test
    fun `page does not scroll for an element already in view`() {
        assertEquals(0f, tvPageScrollDistance(offset = 420f, size = 56f, containerSize = container))
        assertEquals(0f, tvPageScrollDistance(offset = 40f, size = 56f, containerSize = container))
    }

    @Test
    fun `page scrolls to the pivot for an element cut by the edge or out of view`() {
        assertEquals(tvPivotScrollDistance(500f, 100f, container), tvPageScrollDistance(500f, 100f, container))
        assertEquals(tvPivotScrollDistance(-80f, 56f, container), tvPageScrollDistance(-80f, 56f, container))
        assertEquals(tvPivotScrollDistance(490f, 50f, container), tvPageScrollDistance(490f, 50f, container))
    }

    @Test
    fun `page scrolls an element hidden behind a top bar into view`() {
        val bar = 257f
        assertEquals(0f, tvPageScrollDistance(offset = 120f, size = 100f, containerSize = container))
        assertEquals(
            tvPivotScrollDistance(offset = 120f, size = 100f, containerSize = container, topInset = bar),
            tvPageScrollDistance(offset = 120f, size = 100f, containerSize = container, topInset = bar),
        )
        assertEquals(-137f, tvPageScrollDistance(offset = 120f, size = 100f, containerSize = container, topInset = bar))
        assertEquals(0f, tvPageScrollDistance(offset = 300f, size = 100f, containerSize = container, topInset = bar))
    }
}
