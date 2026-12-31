package com.mi.oruviax.seraphim.launcher

import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.layout.SearchProvider
import com.mi.oruviax.seraphim.compat.HookConfigSnapshot
import com.mi.oruviax.seraphim.compat.ModernHookRuntime

/** Switches read by the ported launcher hooks. The dock search bar itself belongs to OruviaX. */
internal object LspConfig {
    enum class LauncherFeature(val key: String) {
        RightmostCategories("launcher_rightmost_categories"),
        AllNumberBadge("launcher_all_number_badge"),
        FreeFolder("launcher_free_folder"),
        HomeRotation("launcher_home_rotation"),
    }

    val LAUNCHER_SEARCH_BAR_MODE_OFF = SearchProvider.Off.ordinal
    val LAUNCHER_SEARCH_BAR_MODE_INTERNATIONAL = SearchProvider.Google.ordinal
    val LAUNCHER_SEARCH_BAR_MODE_CHINA = SearchProvider.China.ordinal

    fun isLauncherFeatureEnabledXposed(feature: LauncherFeature): Boolean =
        HookConfigSnapshot.boolean(feature.key, false) == true

    // OruviaX installs its search bar once per launcher start, so one read is enough.
    private val launcher: Map<String, Any?> by lazy { ModernHookRuntime.remotePreferences(LAUNCHER_GROUP)?.all.orEmpty() }

    fun getLauncherSearchBarModeXposed(): Int = when (val mode = launcher["launcher_taskbar_search_box"]) {
        true -> LAUNCHER_SEARCH_BAR_MODE_INTERNATIONAL
        is Int -> mode
        else -> LAUNCHER_SEARCH_BAR_MODE_OFF
    }

    fun searchWidthPercent(): Int {
        val china = getLauncherSearchBarModeXposed() == LAUNCHER_SEARCH_BAR_MODE_CHINA
        return (launcher["launcher_dock_search_width_" + if (china) "china" else "google"] as? Int ?: 100).coerceIn(60, 120)
    }
}
