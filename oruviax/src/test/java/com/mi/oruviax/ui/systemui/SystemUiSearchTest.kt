package com.mi.oruviax.ui.systemui

import com.mi.oruviax.R
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.ui.navigation.Page
import org.junit.Assert.*
import org.junit.Test

class SystemUiSearchTest {
    private val targets = SystemUiSearch.primary + SystemUiSearch.variants
    private val byTitle = SystemUiSearch.primary.associateBy { it.title }

    @Test fun everyVisibleSettingHasOneResultAndAReachableAnchor() {
        assertEquals(byTitle.size, SystemUiSearch.primary.size)
        assertTrue(SystemUiSearch.primary.all { it.titleArg == null })
        for (section in UiCatalog.sections.values.filter { it.id != ROOT }) {
            val page = Page.valueOf("Su" + section.id)
            val results = targets.filter { it.page == page }
            assertTrue(section.id, results.isNotEmpty())
            val initial = section.rows(emptyMap<String, Any>()).flatMap { it.items }.map { it.searchAnchor }.toSet()
            for (item in section.allItems) {
                if (item.kind == UiKind.Link || item.kind == UiKind.Reset || !item.supportsSdk(android.os.Build.VERSION.SDK_INT)) continue
                val target = results.single { it.anchor == item.searchAnchor }
                assertEquals(item.key, item.titleArg, target.titleArg)
                assertTrue(item.key, target.aliases.isNotBlank())
                var row = target
                val seen = mutableSetOf<Int>()
                while (row.anchor !in initial) {
                    assertTrue(item.key, seen.add(row.anchor))
                    row = byTitle.getValue(checkNotNull(row.parent) { item.key })
                    assertEquals(item.key, page, row.page)
                }
            }
        }
    }

    @Test fun duplicateLabelsKeepBothPagesAndAllSizes() {
        assertEquals(setOf(Page.SuPercentageSettings, Page.SuSideVolumePercentageSettings),
            targets.filter { it.title == R.string.su_qs_slider_percentage_color }.map { it.page }.toSet())
        val tiles = targets.filter { it.title == R.string.su_qs_tile_corner_size_radius }
        assertEquals(setOf("1x1", "1x2", "2x1", "2x2", "4x1", "4x2"), tiles.map { it.titleArg }.toSet())
        assertEquals(tiles.size, tiles.map { it.anchor }.distinct().size)
        val edges = targets.filter { it.title == R.string.su_back_gesture_area_height }
        assertEquals(2, edges.map { it.anchor }.distinct().size)
        assertTrue(edges.all { it.parent == R.string.su_back_gesture_area_custom })
    }

    @Test fun statusPagesPreserveDefaultsAndDependentRows() {
        val layout = UiCatalog.sections.getValue("StatusBarLayout")
        fun hasOrder(enabled: Boolean) = layout.rows(mapOf("statusbar_custom_order_enabled" to enabled))
            .flatMap { it.items }.any { it.key == "IconOrder" }
        assertFalse(hasOrder(false))
        assertTrue(hasOrder(true))
        assertEquals(21, UiCatalog.fields.getValue("statusbar_custom_order").entries.size)
        assertEquals("0,1", UiCatalog.fields.getValue("statusbar_custom_sim_order").default)
        assertEquals(setOf(Hosts.System), UiCatalog.fields.getValue("systemui_scroll_to_top_whitelist_bypass").needs)
        val seconds = UiCatalog.fields.getValue("systemui_permanent_clock_seconds")
        assertEquals(setOf(Hosts.Ui, Hosts.Settings), seconds.needs)
        assertTrue(seconds.granted(setOf(Hosts.Ui)))
        val browser = UiCatalog.fields.getValue(CLOUD_BROWSER)
        assertTrue(browser.granted(setOf("com.oplus.metis")))
        assertTrue(browser.granted(setOf("com.coloros.colordirectservice")))
        assertFalse(browser.granted(setOf(Hosts.Ui)))
        assertEquals(mapOf(ONLY_CHARGING to true, HIDE_CHARGING to false),
            systemUiEdits(UiCatalog.fields.getValue(ONLY_CHARGING), true))
    }
}
