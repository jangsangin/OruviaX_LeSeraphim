package com.mi.oruviax.systemui
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object AospUiSettings {
    const val CHARGING_EFFECT = "systemui_aosp_charging_ripple"
    const val CHARGING_SOUND = "systemui_aosp_charging_sound"
    fun enabledXposed(key: String) = HookConfigSnapshot.boolean(key, false) == true
}
