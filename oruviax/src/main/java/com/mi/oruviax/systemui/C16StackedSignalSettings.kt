package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object C16StackedSignalSettings {
    const val KEY = "systemui_c16_stacked_signal"
    fun enabledXposed() = HookConfigSnapshot.boolean(KEY, false) == true
}
