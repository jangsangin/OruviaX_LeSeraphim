package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object SideVolumeAppearanceSettings {
    const val KEEP_WIDE = "systemui_side_volume_keep_wide"
    val keys = setOf(KEEP_WIDE)
    data class State(val keepWide: Boolean = false)
    fun enabledXposed() = HookConfigSnapshot.boolean(KEEP_WIDE, false) == true
    fun configurationTokenXposed(): Int? = if (enabledXposed()) 1 else null
}
