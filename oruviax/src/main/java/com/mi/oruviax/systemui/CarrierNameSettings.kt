package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object CarrierNameSettings {
    const val ENABLED = "systemui_custom_carrier_name_enabled"
    const val SIM1 = "systemui_custom_carrier_name_sim1"
    const val SIM2 = "systemui_custom_carrier_name_sim2"
    val keys = setOf(ENABLED, SIM1, SIM2)
    data class State(val enabled: Boolean = false, val sim1: String = "", val sim2: String = "") {
        fun name(slot: Int) = when (slot) { 0 -> sim1; 1 -> sim2; else -> "" }
    }
    fun enabledXposed() = HookConfigSnapshot.boolean(ENABLED, false) == true
    fun nameXposed(slot: Int): String = when (slot) {
        0 -> CarrierNameRules.normalize(HookConfigSnapshot.string(SIM1, ""))
        1 -> CarrierNameRules.normalize(HookConfigSnapshot.string(SIM2, ""))
        else -> ""
    }
}
