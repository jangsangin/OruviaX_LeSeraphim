package com.mi.oruviax.diagnostics

import com.mi.oruviax.launcher.DISSOLVE_KEY
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.LIBRARY_KEY
import com.mi.oruviax.launcher.icons.IconOption
import com.mi.oruviax.launcher.icons.IconValue
import com.mi.oruviax.launcher.layout.DesktopGrid
import com.mi.oruviax.launcher.layout.GRID_KEY
import com.mi.oruviax.launcher.motion.MotionAmount
import com.mi.oruviax.launcher.motion.MotionSwitch
import com.mi.oruviax.launcher.recents.validRecentPackage
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.scopes.AppMarketCleanupRules
import com.mi.oruviax.scopes.InstallerConfig
import com.mi.oruviax.scopes.LEGACY_SETTINGS_ENTRY
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.OperatorConfig
import com.mi.oruviax.scopes.SideKeyConfig
import com.mi.oruviax.scopes.gameSkins
import com.mi.oruviax.seraphim.SERAPHIM_GROUP
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.systemui.MonetSettings
import java.security.MessageDigest

internal typealias ConfigValues = Map<String, Any>
internal typealias ConfigGroups = Map<String, ConfigValues>
internal val configGroups = listOf(LAUNCHER_GROUP, APP_GROUP, SERAPHIM_GROUP)

// This allowlist is shared by the injected reader and the module. Never copy grid
// migration requests, framework metadata or unrelated preferences into a snapshot.
internal object ConfigValuesPolicy {
    private const val PACKAGES = "launcher_hide_recent_apps_packages"
    private const val SEARCH = "launcher_taskbar_search_box"
    private val flags = buildSet {
        addAll(IconOption.entries.map { it.key })
        addAll(MotionSwitch.entries.map { it.key })
        addAll(listOf(
            DISSOLVE_KEY, LIBRARY_KEY, "launcher_hide_widget_labels", "launcher_search_compatibility",
            "launcher_dock", "launcher_dock_blur", "launcher_force_blur", "launcher_hide_recent_apps_enabled",
            "launcher_simplify_swipe_top", "launcher_recent_memory", "launcher_disable_previous_task_auto_focus",
            "launcher_recent_icon_app_details", "launcher_old_clear_button", "launcher_hide_clear_button",
            "recent_task_radius_enabled",
        ))
    }
    private val numbers = buildMap {
        IconValue.entries.forEach { put(it.key, it.bounds) }
        MotionAmount.entries.forEach { put(it.key, it.range) }
        put("launcher_icon_size_percent", 50..150)
        put("launcher_swipe_float_width", 50..100)
        put("recent_task_radius_dp", -1..260)
        put("launcher_dock_search_width_china", 60..120)
        put("launcher_dock_search_width_google", 60..120)
        put("launcher_page_indicator_tap_target", 0..1)
        put("launcher_dock_corner_mode", 0..2)
        put("launcher_dock_corner_radius_dp", 0..64)
    }
    private val options = Option.entries.associateBy { it.key }

    private fun valid(group: String, key: String, value: Any?): Boolean? = when (group) {
        LAUNCHER_GROUP -> when (key) {
            in flags -> value is Boolean
            in numbers -> value is Int && value in numbers.getValue(key)
            SEARCH -> value is Boolean || value is Int && value in 0..2
            GRID_KEY -> value is String && DesktopGrid.decode(value).encode() == value
            PACKAGES -> value is Set<*> && value.all { it is String && validRecentPackage(it) }
            else -> null
        }
        APP_GROUP -> if (OperatorConfig.owns(key)) OperatorConfig.accepts(key, value)
        else if (SideKeyConfig.owns(key)) SideKeyConfig.accepts(key, value)
        else if (InstallerConfig.owns(key)) InstallerConfig.accepts(key, value)
        else if (key == Option.OtaArtwork.key) com.mi.oruviax.scopes.OtaArtwork.parse(value) != null
        else if (key in com.mi.oruviax.ui.systemui.UiCatalog.fields)
            com.mi.oruviax.ui.systemui.UiCatalog.fields.getValue(key).valid(value)
        else if (key == LEGACY_SETTINGS_ENTRY || key == AppMarketCleanupRules.LEGACY_ALL_KEY) value is Boolean else options[key]?.let {
            if (it.isInteger) value is Int && (value in it.range || value == it.default) else value is Boolean
        }
        SERAPHIM_GROUP -> SeraphimKeys.all[key]?.let { it.accept(value) != null }
        else -> null
    }

    fun capture(group: String, raw: Map<String, *>): ConfigValues = buildMap {
        require(group in configGroups)
        for ((key, stored) in raw) {
            if (group == APP_GROUP && key == MonetSettings.PALETTE && stored is Boolean) {
                put(key, MonetSettings.legacyPalette(stored))
                continue
            }
            // ONextBox saved these two choices as strings. Normalize only known values,
            // so an old selection can be backed up without accepting arbitrary packages.
            val value = if (group == APP_GROUP && stored is String) when (key) {
                Option.GameSkin.key -> gameSkins.indexOf(stored).takeIf { it >= 0 } ?: stored
                Option.MtManager.key -> when (stored) { "" -> false; "bin.mt.plus" -> true; else -> stored }
                else -> stored
            } else stored
            val accepted = valid(group, key, value) ?: continue
            require(accepted)
            put(key, if (value is Set<*>) value.filterIsInstance<String>().toSortedSet() else requireNotNull(value))
        }
    }.toSortedMap()

    // Pure JVM path for injected processes. Keys and sets have deterministic order.
    fun receipt(group: String, raw: Map<String, *>): String {
        val normalized = buildString {
            appendLine(group)
            for ((key, value) in capture(group, raw)) {
                append(key).append('=')
                when (value) {
                    is Set<*> -> value.joinTo(this, separator = ",", prefix = "[", postfix = "]")
                    is String -> append('"').append(value).append('"')
                    else -> append(value)
                }
                appendLine()
            }
        }
        return MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray()).toHexString(0, 8)
    }
}

internal data class ConfigDifference(val group: String, val key: String, val before: Any?, val after: Any?)

internal fun configDifferences(before: ConfigGroups, after: ConfigGroups) = configGroups.flatMap { group ->
    val current = before.getValue(group)
    val desired = after.getValue(group)
    (current.keys + desired.keys).sorted().mapNotNull { key ->
        if (current[key] == desired[key]) null else ConfigDifference(group, key, current[key], desired[key])
    }
}

internal class ConfigChanged : Exception()
internal class ConfigRollbackFailed(cause: Throwable) : Exception(cause)

/** Each store commits independently. Only undo our own verified values. */
internal fun applyConfig(
    before: ConfigGroups, target: ConfigGroups, republish: Boolean,
    read: (String) -> ConfigValues, write: (String, ConfigValues, ConfigValues) -> Unit,
) {
    require(before.keys == target.keys)
    val touched = mutableListOf<String>()
    try {
        for (group in before.keys) {
            val old = before.getValue(group)
            val next = target.getValue(group)
            if (read(group) != old) throw ConfigChanged()
            if (old == next && !republish) continue
            touched += group
            write(group, old, next)
            check(read(group) == next)
        }
        if (before.keys.any { read(it) != target.getValue(it) }) throw ConfigChanged()
    } catch (error: Throwable) {
        var failed = false
        for (group in touched.asReversed()) {
            val old = before.getValue(group)
            val next = target.getValue(group)
            if (old == next) continue
            runCatching {
                val actual = read(group)
                if (actual != old) {
                    check(actual == next)
                    write(group, next, old)
                    check(read(group) == old)
                }
            }.onFailure { failed = true }
        }
        if (failed) throw ConfigRollbackFailed(error)
        throw error
    }
}
