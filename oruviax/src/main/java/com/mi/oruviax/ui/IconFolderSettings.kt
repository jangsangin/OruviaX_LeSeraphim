package com.mi.oruviax.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.mi.oruviax.R
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.LauncherState
import com.mi.oruviax.launcher.icons.IconOption
import com.mi.oruviax.launcher.icons.IconValue
import com.mi.oruviax.launcher.icons.desktopScale
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.rememberSeraphimRows
import kotlin.math.roundToInt

private data class Control(val flag: IconOption, val title: Int, val summary: Int = 0)

private val touch = Control(IconOption.IndicatorTouch, R.string.launcher_block_folder_indicator_touch,
    R.string.launcher_block_folder_indicator_touch_summary)
private val groups = linkedMapOf(
    R.string.custom_icon_size to listOf(
        Control(IconOption.Size, R.string.custom_desktop_icon_size, R.string.custom_desktop_icon_size_restart_summary),
    ),
    R.string.launcher_icon_interaction_group to listOf(
        Control(IconOption.FlatMenu, R.string.launcher_disable_icon_menu_title, R.string.launcher_disable_icon_menu_summary),
        Control(IconOption.Widgets, R.string.launcher_widgets_menu_title, R.string.launcher_widgets_menu_summary),
        Control(IconOption.LabelGap, R.string.launcher_icon_label_spacing_title, R.string.launcher_icon_label_spacing_summary),
    ),
    R.string.launcher_group_badges to listOf(
        Control(IconOption.Shortcut, R.string.launcher_hide_shortcut_badge, R.string.launcher_hide_shortcut_badge_summary),
        Control(IconOption.Work, R.string.launcher_hide_work_badge, R.string.launcher_hide_work_badge_summary),
        Control(IconOption.Clone, R.string.launcher_hide_clone_badge, R.string.launcher_hide_clone_badge_summary),
        Control(IconOption.Updates, R.string.launcher_hide_update_dot, R.string.launcher_hide_update_dot_summary),
        Control(IconOption.Color, R.string.launcher_colorful_notification_dot, R.string.launcher_colorful_notification_dot_summary),
        Control(IconOption.Shadow, R.string.launcher_notification_dot_shadow, R.string.launcher_notification_dot_shadow_summary),
    ),
    R.string.launcher_group_folder to listOf(
        Control(IconOption.Grid, R.string.custom_folder_layout, R.string.custom_folder_layout_restart_summary),
        Control(IconOption.FolderSize, R.string.launcher_folder_icon_size),
        Control(IconOption.ReturnHome, R.string.launcher_folder_return_home),
        Control(IconOption.Background, R.string.launcher_hide_folder_background),
        Control(IconOption.Indicator, R.string.launcher_hide_folder_indicator),
        Control(IconOption.LongNames, R.string.launcher_unlimited_folder_input, R.string.launcher_unlimited_folder_input_summary),
    ),
)

internal val iconFolderSearch = listOf(R.string.desktop_category_icons) +
    groups.values.flatten().map { it.title } + groups.keys + listOf(touch.title,
        R.string.custom_folder_columns, R.string.custom_folder_rows, R.string.launcher_icon_label_spacing_offset)

/** Option, title and summary (0 = none) of each group, for the Settings add-on. */
internal fun iconOptionGroups(): Map<Int, List<Triple<IconOption, Int, Int>>> =
    groups.mapValues { (_, controls) -> controls.map { Triple(it.flag, it.title, it.summary) } }

internal fun iconOptionTitles() = (groups.values.flatten() + touch).associate { it.flag to it.title }

@Composable
internal fun IconFolderSettings(kit: UiKit, state: LauncherState, update: UpdateIcons, dissolve: (Boolean) -> Unit) {
    val prefs = state.icons
    val ready = state.editable
    @Composable fun slider(field: IconValue, label: Int, suffix: String = "", format: ((Int) -> String)? = null) {
        LauncherSlider(kit, label, prefs[field], field.bounds, field.default, enabled = ready, suffix = suffix,
            format = format) { next -> update { it.with(field, next) } }
    }

    fun row(control: Control): Slot = {
        val flag = control.flag
        val checked = prefs[flag]
        val summary = if (control.summary != 0) stringResource(control.summary) else null
        val toggle: (Boolean) -> Unit = { value ->
            if (ready && value != checked) update { it.with(flag, value) }
        }
        when (flag) {
            IconOption.Size, IconOption.LabelGap, IconOption.Grid, IconOption.FolderSize ->
                kit.SwitchWithSlider(control.title, checked, ready, summary, toggle) {
                    when (flag) {
                        IconOption.Size -> slider(IconValue.Adjustment, R.string.custom_icon_size) {
                            "$it (${(desktopScale(it) * 100).roundToInt()}%)"
                        }
                        IconOption.LabelGap -> slider(IconValue.Spacing, R.string.launcher_icon_label_spacing_offset, " dp")
                        IconOption.Grid -> kit.JoinedRows(listOf<Slot>(
                            { slider(IconValue.Columns, R.string.custom_folder_columns) },
                            { slider(IconValue.Rows, R.string.custom_folder_rows) },
                        ))
                        else -> slider(IconValue.FolderPercent, label = control.title, suffix = "%")
                    }
                }
            IconOption.Indicator -> kit.ExpandableRow(checked, header = {
                kit.FeatureSwitch(control.title, checked, enabled = ready, change = toggle)
            }, body = {
                kit.FeatureSwitch(touch.title, prefs[touch.flag], stringResource(touch.summary),
                    enabled = ready && checked) { next ->
                    if (ready && checked) update { it.with(touch.flag, next) }
                }
            })
            else -> kit.FeatureSwitch(control.title, checked, summary, ready, toggle)
        }
    }

    val fork = rememberSeraphimRows(kit, LAUNCHER_PACKAGE)
    groups.forEach { (title, controls) ->
        val items = controls.mapTo(mutableListOf<Slot>(), ::row)
        if (title == R.string.launcher_group_badges) items.add {
            fork.Switch(SeraphimKeys.AllNumberBadge, R.string.launcher_all_number_badge, R.string.launcher_all_number_badge_summary)
        }
        if (title == R.string.launcher_group_folder) items.add {
            fork.Switch(SeraphimKeys.FreeFolder, R.string.launcher_free_folder, R.string.launcher_free_folder_summary)
        }
        if (title == R.string.launcher_group_folder) items.add {
            fork.Switch(SeraphimKeys.FolderAdd, R.string.launcher_folder_add_apps, R.string.launcher_folder_add_apps_summary)
        }
        if (title == R.string.launcher_group_folder) items.add {
            kit.FeatureSwitch(R.string.launcher_folder_dissolve, state.enabled,
                enabled = ready && state.supportsDissolve) { if (ready && state.supportsDissolve) dissolve(it) }
        }
        kit.Group(stringResource(title), items)
    }
}
