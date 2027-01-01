package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object FluidCloudRecentsSettings {
    const val ENABLED = "fluid_cloud_keep_in_recents"

    fun isEnabledXposed(): Boolean = HookConfigSnapshot.boolean(ENABLED, false) == true
}
