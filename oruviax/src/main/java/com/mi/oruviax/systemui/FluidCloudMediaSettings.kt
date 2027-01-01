package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object FluidCloudMediaSettings {
    const val ENABLED = "systemui_fluid_cloud_media_blacklist_enabled"
    const val PACKAGES = "systemui_fluid_cloud_media_blacklist_packages"

    fun isEnabledXposed(): Boolean = HookConfigSnapshot.boolean(ENABLED, false) == true

    fun blockedXposed(): Set<String> = if (isEnabledXposed()) {
        HookConfigSnapshot.stringSet(PACKAGES, emptySet()).orEmpty()
    } else emptySet()
}
