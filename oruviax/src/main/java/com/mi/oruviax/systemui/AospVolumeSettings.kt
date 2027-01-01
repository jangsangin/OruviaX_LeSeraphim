package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object AospVolumeSettings {
    const val KEY = "systemui_aosp_volume"
    const val SCALE = "systemui_aosp_volume_scale"
    const val HIDE_IN_QS = "systemui_aosp_volume_hide_in_qs"
    fun scaleXposed() = if (enabledXposed()) AospVolumeSize.percent(HookConfigSnapshot.int(SCALE, 100) ?: 100) else 100
    fun hideInQsXposed() = enabledXposed() && HookConfigSnapshot.boolean(HIDE_IN_QS, false) == true
    fun enabledXposed() = HookConfigSnapshot.boolean(KEY, false) == true
}
