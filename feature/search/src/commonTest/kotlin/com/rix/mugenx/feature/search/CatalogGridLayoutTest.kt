package com.rix.mugenx.feature.search

import androidx.compose.ui.unit.dp
import com.rix.mugenx.feature.search.catalog.CatalogGridLayout
import com.rix.mugenx.feature.search.catalog.catalogGridLayout
import com.rix.mugenx.feature.search.catalog.catalogMetrics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CatalogGridLayoutTest {
    private val wide = catalogMetrics(wide = true)
    private val phone = catalogMetrics(wide = false)

    private fun CatalogGridLayout.rows(count: Int): Int {
        val columns = checkNotNull(columns)
        return (count + columns - 1) / columns
    }

    private fun CatalogGridLayout.used(count: Int) = tileHeight.value * rows(count) + wide.spacing.value * (rows(count) - 1)

    @Test
    fun `phones keep the boxes they had`() {
        val layout = catalogGridLayout(phone, width = 360.dp, height = 900.dp, count = 8)
        assertEquals(CatalogGridLayout(columns = null, tileHeight = phone.tileHeight), layout)
    }

    @Test
    fun `no categories keeps the boxes they had`() {
        val layout = catalogGridLayout(wide, width = 1800.dp, height = 700.dp, count = 0)
        assertEquals(CatalogGridLayout(columns = null, tileHeight = wide.tileHeight), layout)
    }

    @Test
    fun `nine categories on a laptop make a full grid that fills the height`() {
        val layout = catalogGridLayout(wide, width = 1368.dp, height = 634.dp, count = 9)
        assertEquals(3, layout.columns)
        assertEquals(3, layout.rows(9))
        assertTrue(layout.used(9) in 633f..634f, "used ${layout.used(9)}")
    }

    @Test
    fun `eleven categories on a large window fill the height without a lone box`() {
        val layout = catalogGridLayout(wide, width = 1776.dp, height = 692.dp, count = 11)
        assertEquals(4, layout.columns)
        assertTrue(layout.used(11) in 691f..692f, "used ${layout.used(11)}")
    }

    @Test
    fun `boxes never grow past the maximum`() {
        val layout = catalogGridLayout(wide, width = 1800.dp, height = 900.dp, count = 2)
        assertNotNull(layout.columns)
        assertEquals(wide.tileMaxHeight, layout.tileHeight)
    }

    @Test
    fun `more categories than fit keep the minimum height and scroll`() {
        val layout = catalogGridLayout(wide, width = 1800.dp, height = 300.dp, count = 60)
        assertEquals(wide.tileHeight, layout.tileHeight)
        assertTrue(layout.used(60) > 300f)
    }

    @Test
    fun `every window gets boxes within limits and never thin strips`() {
        for (count in 1..60) {
            for (width in listOf(640, 800, 1024, 1280, 1440, 1760, 2400)) {
                for (height in listOf(300, 500, 700, 900, 1200)) {
                    val layout = catalogGridLayout(wide, width.dp, height.dp, count)
                    assertTrue(layout.tileHeight in wide.tileHeight..wide.tileMaxHeight, "$count in ${width}x$height: ${layout.tileHeight}")
                    val columns = layout.columns ?: continue
                    val tileWidth = (width - wide.spacing.value * (columns - 1)) / columns
                    assertTrue(tileWidth / layout.tileHeight.value <= 3.5f, "$count in ${width}x$height: $columns columns of $tileWidth by ${layout.tileHeight}")
                }
            }
        }
    }
}
