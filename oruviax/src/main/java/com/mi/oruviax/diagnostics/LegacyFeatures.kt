package com.mi.oruviax.diagnostics

import com.mi.oruviax.launcher.icons.IconOption
import com.mi.oruviax.scopes.AppMarketCleanupRules
import com.mi.oruviax.scopes.InstallerConfig
import com.mi.oruviax.scopes.LEGACY_SETTINGS_ENTRY
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.marketCleanup
import kotlin.math.roundToInt

/** Convert a single ONextBox lsp_features snapshot into two sparse patches. */
internal object LegacyFeatures {
    private const val SEARCH = "launcher_taskbar_search_box"
    private const val OLD_BACK = "systemui_aosp_back_panel"
    private const val BACK = "systemui_back_gesture_style"
    private const val SIDES = "statusbar_adjust_sides"

    internal val aliases = mapOf(
        "athena_c17_vpn_protection_enabled" to listOf(Option.AthenaSwipeUp.key),
        "launcher_free_folder" to listOf(IconOption.FullPageFolders.key),
        "installer_remove_ads" to listOf(Option.AppDetailRemoveAds.key),
        "installer_selected_package" to listOf(InstallerConfig.KEY_PACKAGE),
        "installer_intercept_uninstall" to listOf(InstallerConfig.KEY_UNINSTALL),
        "installer_intercept_session_install" to listOf(InstallerConfig.KEY_SESSION),
        "installer_remove_default_app_policy" to listOf(InstallerConfig.KEY_REMOVE_DEFAULT_POLICY),
        AppMarketCleanupRules.LEGACY_ALL_KEY to marketCleanup.map { it.key },
        AppMarketCleanupRules.LEGACY_UPDATE_DOWNLOAD_KEY to
            listOf(Option.AppMarketUpdate.key, Option.AppMarketDownload.key),
    )

    fun convert(raw: ConfigValues): ConfigGroups {
        val groups = configGroups.associateWith { sortedMapOf<String, Any>() }
        fun add(key: String, value: Any) {
            // The group allowlists are authoritative. For example folder_dissolve
            // belongs to the launcher even though it has no launcher_ prefix.
            val single = mapOf(key to value)
            for ((group, output) in groups) {
                if (!TransferCodec.portable(group, key)) continue
                // One incompatible slider value should not discard other settings.
                val valid = try {
                    ConfigValuesPolicy.capture(group, single)[key]
                } catch (_: IllegalArgumentException) {
                    null
                } ?: continue
                output[key] = valid
            }
        }

        for ((key, value) in raw) {
            // A newer field always wins over its alias, including explicit false
            // and zero values. Never depend on the file's iteration order.
            val targets = aliases[key]
            if (targets != null) {
                targets.filterNot(raw::containsKey).forEach { add(it, value) }
                continue
            }
            when (key) {
                LEGACY_SETTINGS_ENTRY -> if (value is Boolean && Option.SettingsPosition.key !in raw)
                    add(Option.SettingsPosition.key, if (value) 1 else 0)
                OLD_BACK -> if (value is Boolean && BACK !in raw) add(BACK, if (value) 0 else 1)
                BACK -> add(key, if (value == 2) 1 else value)
                SEARCH -> add(key, if (value is Boolean) (if (value) 1 else 0) else value)
                Option.Gain.key -> when (value) {
                    -1f -> add(key, -1)
                    is Float -> if (value in 1f..3f) add(key, Option.Gain.normalize((value * 10f).roundToInt()))
                    else -> add(key, value)
                }
                else -> add(key, value)
            }
        }
        legacyInsets(raw, ::add)
        return groups
    }

    // The original status bar editor used inset distances. The current editor
    // uses signed translations. Only project axes present in the old snapshot.
    private fun legacyInsets(raw: ConfigValues, add: (String, Any) -> Unit) {
        if (SIDES in raw || "statusbar_icon_native_inset_axes" in raw) return
        val horizontal = raw["statusbar_custom_margins_enabled"] as? Boolean
        val vertical = raw["statusbar_custom_vertical_margins_enabled"] as? Boolean
        // Saving just the icon order also wrote both legacy flags as false.
        if (horizontal != true && vertical != true) return
        fun offset(side: String) = (raw["statusbar_${side}_margin_offset"] as? Int)?.takeIf { it in -16..40 }
        fun project(key: String, value: Int) { if (key !in raw) add(key, value) }
        if (horizontal == true) {
            offset("left")?.let { project("statusbar_icon_left_x", it) }
            offset("right")?.let { project("statusbar_icon_right_x", -it) }
        }
        if (vertical == true) {
            val top = offset("top")
            val bottom = offset("bottom")
            if (top != null || bottom != null) {
                val y = (((top ?: 0) - (bottom ?: 0)) / 2f).roundToInt()
                project("statusbar_icon_left_y", y)
                project("statusbar_icon_right_y", y)
            }
        }
        add(SIDES, true)
    }
}
