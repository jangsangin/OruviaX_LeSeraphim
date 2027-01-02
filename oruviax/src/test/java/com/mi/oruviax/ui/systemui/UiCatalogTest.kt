package com.mi.oruviax.ui.systemui

import com.mi.oruviax.diagnostics.ConfigCodec
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.systemui.BackGestureSettings
import org.junit.Assert.*
import org.junit.Test

class UiCatalogTest {
    @Test fun inAppProgressIsAnIndependentSystemUiToggleOnAndroid17() {
        val key = BackGestureSettings.IN_APP_FIX
        val toggle = UiCatalog.fields.getValue(key)
        assertEquals(false, toggle.default)
        assertEquals(setOf(Hosts.Ui), toggle.needs)
        assertFalse(toggle.supportsSdk(36))
        assertTrue(toggle.supportsSdk(37))
        assertFalse(toggle.supportsSdk(38))
        assertEquals(mapOf(key to true), systemUiEdits(toggle, true))
        for (style in 0..1) {
            val rows = UiCatalog.sections.getValue("BackGesture")
                .rows(mapOf(BackGestureSettings.PREDICTIVE to style)).flatMap { it.items }
            assertEquals(toggle, rows.single { it.key == key })
        }
    }

    @Test fun expandingSettingsPreservesCardSlotsAndNestedBranches() {
        val toggles = UiCatalog.fields.filterValues { it.kind == UiKind.Toggle }.mapValues { true }
        for (section in UiCatalog.sections.values) {
            val initial = section.rows(emptyMap<String, Any>())
            val expanded = section.rows(toggles)
            fun List<UiGroup>.slots() = map { group -> group.title to group.rows.map { it.item.key } }
            assertEquals(section.id, initial.slots(), expanded.slots())
            assertEquals(section.id, initial.flatMap { it.flatten(true) }.map { it.key },
                expanded.flatMap { it.flatten(true) }.map { it.key })
        }
        val edges = UiCatalog.sections.getValue("BackGestureArea")
        val off = edges.rows(emptyMap<String, Any>())
        assertEquals(2, off.count { it.conditional && !it.visible && it.items.isEmpty() })
        assertTrue(edges.rows(toggles).all { it.visible })
        val power = UiCatalog.sections.getValue("StatusBarPower")
        val closed = power.rows(emptyMap<String, Any>()).single()
        assertEquals(1, closed.items.size)
        assertTrue(closed.rows.single().children.last().children.isNotEmpty())
        assertEquals("statusbar_power_temperature_unit", power.rows(toggles).single().items.last().key)
    }

    @Test fun allRegisteredPagesHaveUniqueFieldsWithValidDefaults() {
        val catalog = UiCatalog.sections
        assertEquals(12, catalog.values.count { it.parent == ROOT })
        val items = catalog.values.flatMap { it.allItems }.filterNot { it.kind == UiKind.Link || it.kind == UiKind.Reset }
        assertEquals(items.size, UiCatalog.fields.size)
        assertEquals(174, items.size)
        items.forEach { assertTrue(it.key, it.valid(it.default)) }
        for (section in catalog.values) {
            if (section.id != ROOT) assertNotNull(section.parent, catalog[section.parent])
            section.allItems.filter { it.kind == UiKind.Link }.forEach { assertEquals(section.id, catalog[it.key]?.parent) }
        }
    }
    @Test fun editIsAtomicAndTurningOffHidingResetsTouch() {
        fun edits(key: String, value: Boolean) = systemUiEdits(UiCatalog.fields.getValue(key), value)
        assertEquals(mapOf(ONLY_CHARGING to true, HIDE_CHARGING to false), edits(ONLY_CHARGING, true))
        assertEquals(mapOf(HIDE_CHARGING to true, ONLY_CHARGING to false), edits(HIDE_CHARGING, true))
        assertEquals(true, edits(HIDE_EMERGENCY, true)?.get(KEEP_TOUCH))
        assertEquals(true, edits(HIDE_EMERGENCY, false)?.get(KEEP_TOUCH))
        assertTrue(requiresWarning(KEEP_TOUCH, false))
        assertTrue(requiresWarning(HIDE_EMERGENCY, true))
        assertFalse(requiresWarning(HIDE_EMERGENCY, false))
        assertFalse(requiresWarning(KEEP_TOUCH, true))
        assertTrue(UiCatalog.fields.getValue(CLOUD_BROWSER).granted(setOf(Hosts.Metis)))
        assertFalse(UiCatalog.fields.getValue(HIDE_EMERGENCY).granted(setOf(Hosts.Metis)))
    }
    @Test fun configurationRoundTripIncludesColorsAndSets() {
        val values = UiCatalog.fields.mapValues { (_, item) -> when (item.kind) {
            UiKind.Color -> 0xff102030L
            UiKind.Apps -> setOf("com.android.settings")
            else -> requireNotNull(item.default)
        } }
        assertEquals(values, ConfigCodec.decode(APP_GROUP, ConfigCodec.encode(values)))
    }
}
