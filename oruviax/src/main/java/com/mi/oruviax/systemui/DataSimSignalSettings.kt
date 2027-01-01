package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object DataSimSignalSettings {
    const val KEY = "systemui_only_data_sim_signal"
    const val INDEPENDENT_ONLY = "systemui_only_data_sim_signal_independent_only"
    fun enabledXposed() = HookConfigSnapshot.boolean(KEY, false) == true
    fun independentOnlyXposed() = HookConfigSnapshot.boolean(INDEPENDENT_ONLY, false) == true
}

internal object DataSimSignalRules {
    fun forceIndependent(enabled: Boolean, independentOnly: Boolean, dataSubId: Int): Boolean =
        enabled && !independentOnly && dataSubId >= 0
    fun select(ids: List<Int>, enabled: Boolean, dataSubId: Int): List<Int> =
        if (enabled && ids.size > 1 && dataSubId >= 0 && dataSubId in ids) listOf(dataSubId) else ids
}
