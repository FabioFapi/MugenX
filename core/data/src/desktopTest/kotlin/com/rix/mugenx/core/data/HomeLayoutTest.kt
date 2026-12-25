package com.rix.mugenx.core.data

import com.rix.mugenx.core.model.CatalogNode
import com.rix.mugenx.core.model.HomeSectionDef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class HomeLayoutTest {
    private fun def(id: String, title: String = id) = HomeSectionDef(id, title)

    private val defs = listOf(def("popular", "Popular"), def("latest", "Latest"), def("filter:f1=0", "Action"), def("filter:f1=1", "Comedy"))

    private fun catalog(vararg genres: String) =
        listOf(CatalogNode("f1", "Genre", children = genres.mapIndexed { i, name -> CatalogNode("$i", name, mapOf("f1" to setOf("$i"))) }))

    private fun saved(rows: List<HomeLayoutRow>) = rows.map { row ->
        when (row) {
            is HomeLayoutRow.Own -> SavedHomeRow(row.key)
            is HomeLayoutRow.Section -> SavedHomeRow(row.key, row.name, row.customTitle, row.enabled, row.category)
        }
    }

    private fun arrange(rows: List<HomeLayoutRow>, defs: List<HomeSectionDef> = this.defs, catalog: List<CatalogNode> = emptyList()) =
        arrangeRows(HomeLayout(saved(rows), emptySet()), defs, catalog)

    private val default = arrangeRows(HomeLayout(emptyList(), emptySet()), defs, emptyList())

    private fun titles(rows: List<HomeLayoutRow>) = rows.map { (it as? HomeLayoutRow.Section)?.title ?: it.key.removePrefix("own:") }

    private val horror = listOf(CategoryStep("f1", "Genre"), CategoryStep("2", "Horror"))

    @Test
    fun `without choices the own rows are around the first section`() {
        assertEquals(listOf("continue-watching", "new-episodes", "Popular", "airing-today", "plan-to-watch", "Latest", "Action", "Comedy"), titles(default))
    }

    @Test
    fun `order, names and switches are kept, and new sections go last`() {
        val chosen = default.reversed().map { if (it is HomeLayoutRow.Section && it.name == "Latest") it.copy(customTitle = "New", enabled = false) else it }
        val again = arrange(chosen, defs + def("top", "Top"))
        assertEquals(titles(chosen) + "Top", titles(again))
        assertEquals(false, again.first { it.key == "section:latest" }.enabled)
    }

    @Test
    fun `a hidden own row is hidden with any layout`() {
        val rows = arrangeRows(HomeLayout(saved(default), setOf(OwnRow.AIRING_TODAY.key)), defs, emptyList())
        assertEquals(listOf(OwnRow.AIRING_TODAY.key), rows.filterNot { it.enabled }.map { it.key })
    }

    @Test
    fun `filter shelves are found by name when their position changes`() {
        val chosen = default.map { if (it is HomeLayoutRow.Section && it.name == "Action") it.copy(enabled = false) else it }
        val moved = arrange(chosen, listOf(def("popular", "Popular"), def("latest", "Latest"), def("filter:f1=0", "Adventure"), def("filter:f1=1", "Action"), def("filter:f1=2", "Comedy")))
        val action = moved.single { (it as? HomeLayoutRow.Section)?.name == "Action" } as HomeLayoutRow.Section
        assertEquals(false to "filter:f1=1", action.enabled to action.def?.id)
        assertEquals(true, moved.single { (it as? HomeLayoutRow.Section)?.name == "Adventure" }.enabled)
    }

    @Test
    fun `an added category follows its name, and is not replaced by another when it goes away`() {
        val rows = default.withCategory(horror, shown = true)
        fun horrorIn(catalog: List<CatalogNode>) = arrange(rows, catalog = catalog).last() as HomeLayoutRow.Section
        val before = horrorIn(catalog("Action", "Comedy", "Horror")).def
        val after = horrorIn(catalog("Action", "Adventure", "Comedy", "Horror")).def
        assertEquals("Horror", before?.title)
        assertNotEquals(before?.id, after?.id)
        assertNull(horrorIn(catalog("Action", "Comedy", "Music")).def)
    }

    @Test
    fun `a section that is gone keeps its place for when it returns`() {
        val without = arrange(default, defs.filterNot { it.id == "latest" })
        assertNull((without.first { it.key == "section:latest" } as HomeLayoutRow.Section).def)
        assertEquals(titles(default), titles(arrange(without)))
    }

    @Test
    fun `a category that is already a section is switched, not added twice`() {
        val action = listOf(CategoryStep("f1", "Genre"), CategoryStep("0", "Action"))
        val hidden = default.withCategory(action, shown = false)
        assertEquals(default.size, hidden.size)
        assertEquals(false, hidden.first { it.key == "shelf:Action" }.enabled)
        assertEquals(default, hidden.withCategory(action, shown = true))
        assertEquals(default, default.withCategory(horror, shown = true).withCategory(horror, shown = true).withCategory(horror, shown = false))
    }
}
