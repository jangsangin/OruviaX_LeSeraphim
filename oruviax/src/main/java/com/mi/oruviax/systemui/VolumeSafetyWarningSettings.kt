package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object VolumeSafetyWarningSettings {
    const val KEY = "systemui_block_hearing_safety_warning"

    fun enabledXposed(): Boolean = HookConfigSnapshot.boolean(KEY, false) == true

}
