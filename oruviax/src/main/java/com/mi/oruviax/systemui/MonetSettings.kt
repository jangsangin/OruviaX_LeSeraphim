package com.mi.oruviax.systemui

import com.mi.oruviax.R
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object MonetSettings {
    const val SPEC = "systemui_monet_color_spec_mode"
    // Retain the original key so installed settings and existing backups keep their selection.
    const val PALETTE = "systemui_force_tonal_spot"
    const val CUSTOM_SEED = "systemui_monet_custom_seed"
    const val SEED = "systemui_monet_seed_color"
    const val DEFAULT_SEED = 0xff2196f3L
    const val OFF = 0

    enum class Spec(val id: Int, val label: Int) {
        SPEC_2026(3, R.string.su_monet_spec_2026),
        SPEC_2025(1, R.string.su_monet_spec_2025),
        SPEC_2021(2, R.string.su_monet_spec_2021),
    }

    // Preference IDs are independent of ThemeStyle values. SPRITZ is 0 in the framework.
    enum class Palette(val id: Int, val frameworkId: Int, val label: Int) {
        TONAL_SPOT(1, 1, R.string.su_monet_tonal_spot),
        SPRITZ(2, 0, R.string.su_monet_spritz),
        VIBRANT(3, 2, R.string.su_monet_vibrant),
        EXPRESSIVE(4, 3, R.string.su_monet_expressive),
        RAINBOW(5, 4, R.string.su_monet_rainbow),
        FRUIT_SALAD(6, 5, R.string.su_monet_fruit_salad),
        MONOCHROMATIC(7, 7, R.string.su_monet_monochromatic),
        CONTENT(8, 6, R.string.su_monet_content),
        CMF(9, 10, R.string.su_monet_cmf),
        CLOCK(10, 8, R.string.su_monet_clock),
        CLOCK_VIBRANT(11, 9, R.string.su_monet_clock_vibrant),
    }

    fun legacyPalette(enabled: Boolean) = if (enabled) Palette.TONAL_SPOT.id else OFF

    // Color preferences can arrive as signed Ints widened to Long or as unsigned ARGB.
    fun opaqueSeed(raw: Long?): Long {
        val color = raw?.takeIf { it in Int.MIN_VALUE.toLong()..0xffffffffL } ?: DEFAULT_SEED
        return (color and 0xffffffL) or 0xff000000L
    }

    fun seed(): Int? = if (HookConfigSnapshot.boolean(CUSTOM_SEED, false) == true)
        opaqueSeed(HookConfigSnapshot.long(SEED)).toInt() else null

    fun palette(): Palette? {
        val fallback = legacyPalette(HookConfigSnapshot.boolean(PALETTE, false) == true)
        val id = HookConfigSnapshot.int(PALETTE, fallback)
        return Palette.entries.firstOrNull { it.id == id }
    }

    fun spec(): Spec? {
        val id = HookConfigSnapshot.int(SPEC, OFF)
        return Spec.entries.firstOrNull { it.id == id }
    }
}
