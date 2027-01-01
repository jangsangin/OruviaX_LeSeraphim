package com.mi.oruviax.scopes

import com.mi.oruviax.scopes.Option.*
import org.junit.Assert.*
import org.junit.Test

class KeyboardRulesTest {
    @Test fun controlsAndRangesMatchTheLegacyKeyboard() {
        val sliders = mapOf(
            KeyboardBlurRadiusValue to 150, KeyboardBlurOpacityValue to 14, KeyboardBlurCornerValue to 30,
            KeyboardToolbarIconAlphaValue to 100, KeyboardToolbarBgAlphaValue to 63,
            KeyboardKeyCornerValue to 100, KeyboardKeyAlphaValue to 100, KeyboardKeyFontScaleValue to 100,
        )
        val switches = Option.entries.filter { Target.Keyboard in it.needs && it !in sliders }
        assertEquals(20, switches.size)
        val defaults = Options()
        for (option in switches) {
            assertFalse(defaults.on(option))
            assertTrue(defaults.change(option, 1).on(option))
            assertEquals(setOf(Target.Keyboard), option.needs.toSet())
        }
        sliders.forEach { (slider, initial) ->
            val control = switches.single { slider.key == it.key + "_value" }
            assertEquals(initial, defaults[slider])
            val range = when (slider) {
                KeyboardBlurRadiusValue -> 0..250
                KeyboardKeyFontScaleValue -> 50..150
                else -> 0..100
            }
            assertEquals(range, slider.range)
            val values = Options.read(mapOf(slider.key to range.first, control.key to true))
            assertEquals(range.first, values[slider])
            assertTrue(values.on(control))
            assertFalse(defaults.change(slider, range.last).on(control))
        }
    }

    @Test fun materialIsLimitedToPackageNamesAndKnownLists() {
        assertTrue(KeyboardMaterial.packageName("org.example.app_1"))
        listOf(null, false, "", "name", ".bad", "a..b", "a.1", "a.b/c", "a." + "b".repeat(255)).forEach {
            assertFalse(KeyboardMaterial.packageName(it))
        }
        val stock = listOf("com.heytap.quicksearchbox", "com.heytap.speechassist", "com.android.contacts",
            "com.android.settings", "com.heytap.market", "com.oplus.aimemory", "com.coloros.filemanager", "com.oplus.tips")
        assertTrue(KeyboardMaterial.isMaterialList(stock + "com.android.mms"))
        assertFalse(KeyboardMaterial.isMaterialList(stock.drop(1)))
        assertFalse(KeyboardMaterial.isMaterialList(stock + "bad/package"))
    }

    @Test fun themeMaskAndKeyShapesAreIndependent() {
        val mask = Options().change(KeyboardBlurOpacity, 1)
        val base = 0x654321
        assertEquals(0x23654321, KeyboardPalette.color("bgKeyboardBlur", base, mask) { 9 })
        assertEquals(base, KeyboardPalette.color("bgKeyboard", base, mask) { 9 })
        val monet = mask.change(KeyboardMonet, 1)
        assertEquals(9, KeyboardPalette.color("bgKeyboardBlur", base, monet) { 9 })
        assertEquals(base, KeyboardPalette.color("keyTextWeight", base, monet) { 9 })
        assertEquals("on_primary_container", KeyboardPalette.role("colorKeyPopTextSelected"))
        assertEquals("outline_variant", KeyboardPalette.role("colorDivider"))
        assertNull(KeyboardPalette.role("colorShadow"))
        assertEquals(45f, monet.keyboardRadius(false, 200), 0.01f)
        assertEquals(100f, monet.keyboardRadius(true, 200), 0.01f)
        val custom = monet.change(KeyboardKeyCorner, 1).change(KeyboardKeyCornerValue, 12)
        assertEquals(12f, custom.keyboardRadius(true, 200), 0.01f)
        assertEquals("keyFunction", KeyboardRenderer.style("SHIFT", false))
        assertEquals("keyEnterPressed", KeyboardRenderer.style("ENTER_SEARCH", true))
    }

    @Test fun markVisibilityIsLayoutSpecific() {
        val t9 = Options().change(KeyboardHideT9Marks, 1)
        val qwerty = Options().change(KeyboardHideQwertyMarks, 1)
        assertTrue(KeyboardRenderer.hide("T9_PINYIN", t9))
        assertFalse(KeyboardRenderer.hide("T9_PINYIN", qwerty))
        assertFalse(KeyboardRenderer.hide("QWERTY_EN", t9))
        assertTrue(KeyboardRenderer.hide("QWERTY_EN", qwerty))
        assertTrue(KeyboardRenderer.hide("DOUBLE_PY_MSPY", qwerty))
        assertFalse(KeyboardRenderer.hide("HANDWRITING", qwerty))
    }

    @Test fun navigationUsesOnlyVisibleButtonsAndRaisedPortraitWindows() {
        assertEquals(4, KeyboardLayout.visibility(true, true, 0))
        assertEquals(8, KeyboardLayout.visibility(true, true, 8))
        assertEquals(0, KeyboardLayout.visibility(true, false, 0))
        assertEquals(0, KeyboardLayout.visibility(false, true, 0))
        assertTrue(KeyboardLayout.synchronize(true, true, true, true, true))
        repeat(5) { index ->
            assertFalse(KeyboardLayout.synchronize(index != 0, index != 1, index != 2, index != 3, index != 4))
        }
    }

    private data class Emoji(val code: String, val title: String, val timestamp: Long)
    private data class Row(val items: List<Emoji>)

    @Test fun onlyTheNativeFlagListsAreAugmentedAndOriginalVariantsSurvive() {
        val models = KeyboardEmojiModels(Emoji::class.java, Row::class.java, Pair::class.java)
        fun make(value: String) = Row(listOf(Emoji(value, "Original", 42L)))
        val rainbow = make("🏳‍🌈")
        val native = listOf(make("🇲🇴"), make("🇬🇧"), rainbow, make("🏳️‍🌈"))
        val data = native to listOf(make("🏁"))
        val updated = models.update(data) as Pair<*, *>
        val full = updated.first as List<*>
        assertEquals(5, full.size)
        assertEquals(4, (updated.second as List<*>).size)
        assertSame(rainbow, full[2])
        assertEquals(listOf("🇲🇴", "🇹🇼", "🏳‍🌈", "🏳️‍⚧️", "🇬🇧"), full.map { (it as Row).items.first().code })
        assertEquals(updated, models.update(updated))
        assertEquals(4, native.size)
    }
}
