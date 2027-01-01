package com.mi.oruviax.scopes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAboutTest {
    @Test fun gridUsesLiveItemsAcrossInsertionsAndAdapterReplacement() {
        val first = Any()
        val second = Any()
        val grid = AboutGrid()
        grid.pair(first, second)
        assertFalse(grid.halfWidth(0))
        val items = mutableListOf(first, second)
        grid.bind(items) { owner, i -> (owner as List<*>)[i] }
        assertTrue(grid.halfWidth(0))
        assertTrue(grid.halfWidth(1))
        items.add(0, Any())
        assertFalse(grid.halfWidth(0))
        assertTrue(grid.halfWidth(2))
        assertFalse(grid.halfWidth(-1))
        assertFalse(grid.halfWidth(3))
        val next = listOf(Any(), first, Any(), second)
        grid.bind(next) { owner, i -> (owner as List<*>)[i] }
        assertFalse(grid.halfWidth(2))
        assertTrue(grid.halfWidth(3))
    }

    @Test fun storageArrowMustBelongToTheSameRowAsBothTextFields() {
        val arrow = 0x7f000021
        val legacy = setOf(android.R.id.title, android.R.id.summary)
        assertFalse(isStorageRow(arrow, legacy))
        assertFalse(isStorageRow(arrow, setOf(arrow, android.R.id.title)))
        assertFalse(isStorageRow(arrow, setOf(arrow, android.R.id.summary)))
        assertFalse(isStorageRow(0, legacy + 0))
        assertTrue(isStorageRow(arrow, legacy + arrow))
    }

    @Test fun hardwareSequenceLeavesSpaceForBothArchitectureEntriesAndSeparateCharging() {
        val keys = aboutHardwareOrder.entries.sortedBy { it.value }.map { it.key }
        assertEquals(
            listOf("cpu_info", "battery_and_charge_info", "ram_info", "camera_info", "processor_detail",
                "tidal_architecture", "game_architecture", "security_chip_info", "charge_info",
                "screen_physics_size", "device_market_name_header"), keys,
        )
        assertEquals(keys.size, aboutHardwareOrder.values.toSet().size)
    }

    @Test fun ramExpansionDoesNotDuplicateOperatorOrPrintMissingValues() {
        fun read(base: String?, extra: String?) = aboutDetails("ram_info", "") {
            if (it == "expand_ram") extra else base
        }
        assertEquals(listOf("16 GB + 8 GB"), read("16 GB", "8 GB"))
        assertEquals(listOf("16 GB + 8 GB"), read("16 GB + ", "8 GB"))
        assertEquals(listOf("16 GB +8 GB"), read("16 GB", "+8 GB"))
        assertEquals(listOf("16 GB"), read("16 GB", " "))
        assertTrue(read(null, null).isEmpty())
    }

    @Test fun displaySummarySupportsOldAndSplitLabels() {
        val values = mutableMapOf("text_screen_size_number_int" to "6", "text_screen_size_number_dot" to ".",
            "text_screen_size_number_decimal" to "8", "text_screen_size_unit" to "″",
            "text_screen_description" to "OLED")
        assertEquals(listOf("6.8″", "OLED"), aboutDetails("screen_physics_size", "", values::get))
        values["text_screen_description_part_1"] = "2K"
        values["text_screen_description_part_3"] = "120 Hz"
        assertEquals(listOf("6.8″", "2K 120 Hz"), aboutDetails("screen_physics_size", "", values::get))
    }

    @Test fun batteryUsesCapacityAndChargingRowsIndependently() {
        val data = mapOf("battery_capacity_number" to "7000", "battery_capacity_unit" to "mAh",
            "text_wired_charging" to "100 W", "text_wireless_charging" to "50 W")
        assertEquals(listOf("7000 mAh"), aboutDetails("battery_and_charge_info", "", data::get))
        assertEquals(listOf("100 W", "50 W"), aboutDetails("charge_info", "", data::get))
        assertTrue(aboutDetails("tidal_architecture", "Tidal") { "Tidal" }.isEmpty())
        assertTrue(aboutDetails("unrelated", "Other") { "ignored" }.isEmpty())
    }

    @Test fun modelCaptionOnlySplitsActualEditionSuffix() {
        assertEquals("16", aboutProductName("OnePlus 16"))
        assertEquals("Find X9 Ultra", aboutProductName("OPPO Find X9 Ultra"))
        assertEquals("GT", aboutProductName("realme GT"))
        assertEquals("一加", aboutProductName("一加"))
        assertEquals("16" to "限定版", aboutProductLines(aboutProductName("一加 16 限定版"), "限定版"))
        assertEquals("GT" to null, aboutProductLines("GT", "edition"))
    }
}
