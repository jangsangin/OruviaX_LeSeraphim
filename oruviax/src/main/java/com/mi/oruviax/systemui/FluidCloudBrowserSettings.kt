package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object FluidCloudBrowserSettings {
    const val PACKAGE_NAME = "com.coloros.colordirectservice"
    const val METIS_PACKAGE_NAME = "com.oplus.metis"
    val packages = listOf(PACKAGE_NAME, METIS_PACKAGE_NAME)
    const val ENABLED = "fluid_cloud_default_browser_enabled"

    fun isEnabledXposed(): Boolean = HookConfigSnapshot.boolean(ENABLED, false) == true
}
