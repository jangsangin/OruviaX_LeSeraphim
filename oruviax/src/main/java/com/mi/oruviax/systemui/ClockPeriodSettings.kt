package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object ClockPeriodSettings {
    const val ENABLED = "systemui_clock_period_enabled"
    const val FORMAT = "systemui_clock_period_format"
    const val SMALL = "systemui_clock_period_small"
    const val COMPACT = "systemui_clock_compact_spacing"
    const val SHADE = "systemui_clock_period_shade"
    const val LOCK_SECONDS = "systemui_clock_lock_seconds"
    const val TABULAR_DIGITS = "systemui_clock_tabular_digits"
    val keys = setOf(ENABLED, FORMAT, SMALL, COMPACT, SHADE, LOCK_SECONDS, TABULAR_DIGITS)
    data class State(val enabled: Boolean = false, val format: Int = 1, val small: Boolean = false, val compact: Boolean = false, val shade: Boolean = false, val lockSeconds: Boolean = false, val tabularDigits: Boolean = false)

    fun snapshot() = State(enabledXposed(),
        ClockPeriodRules.normalizeFormat(HookConfigSnapshot.int(FORMAT, 1) ?: 1), HookConfigSnapshot.boolean(SMALL, false) == true, compactXposed(), shadeXposed(), HookConfigSnapshot.boolean(LOCK_SECONDS, false) == true, tabularDigitsXposed())

    fun enabledXposed() = HookConfigSnapshot.boolean(ENABLED, false) == true
    fun shadeXposed() = HookConfigSnapshot.boolean(SHADE, false) == true
    fun compactXposed() = HookConfigSnapshot.boolean(COMPACT, false) == true
    fun tabularDigitsXposed() = HookConfigSnapshot.boolean(TABULAR_DIGITS, false) == true

    fun secondsLockedXposed() = LspConfig.isPermanentClockSecondsEnabledXposed() &&
        HookConfigSnapshot.boolean(LOCK_SECONDS, false) == true

}
