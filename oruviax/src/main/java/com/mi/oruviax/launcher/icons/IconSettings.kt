package com.mi.oruviax.launcher.icons

import android.content.SharedPreferences
import kotlin.math.roundToInt

internal enum class IconOption(val key: String) {
    Size("launcher_custom_icon_size"),
    FullPageApps("launcher_full_page_apps"),
    FullPageFolders("launcher_full_page_folders"),
    FlatMenu("launcher_disable_icon_menu"),
    Widgets("launcher_widgets_in_icon_menu"),
    LabelGap("launcher_icon_label_spacing_enabled"),
    Shortcut("launcher_hide_shortcut_badge"),
    Work("launcher_hide_work_badge"),
    Clone("launcher_hide_clone_badge"),
    Updates("launcher_hide_update_dot"),
    Color("launcher_colorful_notification_dot"),
    Shadow("launcher_notification_dot_shadow"),
    Grid("launcher_custom_folder_layout"),
    FolderSize("launcher_custom_folder_icon_size"),
    ReturnHome("launcher_folder_return_home"),
    Background("launcher_hide_folder_background"),
    Indicator("launcher_hide_folder_indicator"),
    IndicatorTouch("launcher_block_folder_indicator_touch"),
    LongNames("launcher_unlimited_folder_input"),
}

internal enum class IconValue(val key: String, val bounds: IntRange, val default: Int) {
    Adjustment("launcher_icon_size_adjustment", -400..400, 0),
    Spacing("launcher_icon_label_spacing_offset", 0..20, 0),
    Columns("launcher_open_folder_columns", 2..6, 3),
    Rows("launcher_open_folder_rows", 2..9, 4),
    FolderPercent("launcher_folder_icon_size_percent", 20..200, 100),
}

private const val LEGACY_SCALE = "launcher_icon_size_percent"

internal fun desktopScale(value: Int): Float {
    val step = value.coerceIn(IconValue.Adjustment.bounds)
    return if (step >= 0) (100 + step) / 100f else 100f / (100 - step)
}

@ConsistentCopyVisibility
internal data class IconSettings private constructor(
    private val flags: Set<IconOption>,
    private val numbers: Map<IconValue, Int>,
    private val legacyPercent: Int?,
) {
    constructor() : this(emptySet(), emptyMap(), null)

    operator fun get(option: IconOption) = option in flags
    operator fun get(value: IconValue) = numbers[value] ?: value.default
    val desktopFactor get() = legacyPercent?.let { it / 100f } ?: desktopScale(get(IconValue.Adjustment))
    val folderFactor get() = get(IconValue.FolderPercent) / 100f
    val blockIndicator get() = get(IconOption.Indicator) && get(IconOption.IndicatorTouch)

    fun with(option: IconOption, enabled: Boolean) =
        copy(flags = if (enabled) flags + option else flags - option)

    fun with(value: IconValue, input: Int): IconSettings {
        val next = input.coerceIn(value.bounds)
        val updated = if (next == value.default) numbers - value else numbers + (value to next)
        return copy(numbers = updated, legacyPercent = legacyPercent.takeUnless { value == IconValue.Adjustment })
    }

    fun writeChanges(previous: IconSettings, edit: SharedPreferences.Editor): Boolean {
        for (flag in IconOption.entries) if (get(flag) != previous[flag]) {
            if (get(flag)) edit.putBoolean(flag.key, true) else edit.remove(flag.key)
        }
        for (value in IconValue.entries) {
            val migrated = value == IconValue.Adjustment && previous.legacyPercent != legacyPercent
            if (migrated || (value == IconValue.Adjustment && get(value) != previous[value])) {
                if (legacyPercent == null) edit.remove(LEGACY_SCALE) else edit.putInt(LEGACY_SCALE, legacyPercent)
            }
            if (get(value) == previous[value] && !migrated) continue
            if (get(value) == value.default || migrated && legacyPercent != null) edit.remove(value.key)
            else edit.putInt(value.key, get(value))
        }
        return edit.commit()
    }

    companion object {
        fun read(raw: Map<String, *>): IconSettings {
            val enabled = IconOption.entries.filterTo(mutableSetOf()) { raw[it.key] == true }
            val old = (raw[LEGACY_SCALE] as? Int)?.coerceIn(50, 150)
                ?.takeUnless { raw.containsKey(IconValue.Adjustment.key) }
            val values = buildMap {
                for (field in IconValue.entries) {
                    val value = if (field == IconValue.Adjustment && old != null) {
                        if (old >= 100) old - 100 else (100f - 10000f / old).roundToInt()
                    } else (raw[field.key] as? Int)?.coerceIn(field.bounds) ?: continue
                    if (value != field.default) put(field, value)
                }
            }
            return IconSettings(enabled, values, old)
        }
    }
}
