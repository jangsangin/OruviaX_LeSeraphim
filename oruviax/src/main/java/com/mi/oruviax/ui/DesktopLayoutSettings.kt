package com.mi.oruviax.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mi.oruviax.R
import com.mi.oruviax.launcher.LauncherState
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.launcherController
import com.mi.oruviax.launcher.layout.DockCorners
import com.mi.oruviax.launcher.layout.SearchProvider
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.rememberSeraphimRows

internal val desktopLayoutSearch = listOf(
    R.string.desktop_category_layout, R.string.feature_launcher_layout_unlock_title,
    R.string.launcher_custom_grid_title, R.string.launcher_custom_grid_columns, R.string.launcher_custom_grid_rows,
    R.string.feature_launcher_hide_widget_labels_title, R.string.launcher_group_widgets,
    R.string.feature_launcher_taskbar_search_box_title, R.string.feature_launcher_search_bar_mode_china,
    R.string.feature_launcher_search_bar_mode_international, R.string.launcher_search_width_china,
    R.string.launcher_search_width_google, R.string.feature_launcher_search_compatibility_title,
    R.string.page_indicator_tap_title, R.string.page_indicator_tap_breeno, R.string.page_indicator_tap_google_search,
    R.string.launcher_dock, R.string.launcher_dock_blur, R.string.launcher_dock_corners,
    R.string.launcher_dock_follow_icon_radius, R.string.launcher_dock_custom_radius, R.string.launcher_force_blur_title,
)

@Composable
private fun LayoutUnlockRow(kit: UiKit, ready: Boolean) {
    val setting = LocalContext.current.launcherController.system?.layout
    val unlocked = setting?.state?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(ready, setting) { if (ready) setting?.ensureLoaded() }
    kit.FeatureSwitch(R.string.feature_launcher_layout_unlock_title, unlocked?.value == true,
        stringResource(R.string.feature_launcher_layout_unlock_summary), ready && unlocked?.editable == true) { requested ->
        if (ready && unlocked?.editable == true) setting?.set(requested)
    }
}

@Composable
internal fun DesktopLayoutSettings(kit: UiKit, state: LauncherState, update: UpdateLayout) {
    val ready = state.editable
    val config = state.layout
    val grid = config.grid
    val resources = LocalResources.current
    val fork = rememberSeraphimRows(kit, LAUNCHER_PACKAGE)
    kit.Group(stringResource(R.string.feature_group_layout), listOf<Slot>(
        { LayoutUnlockRow(kit, ready) },
        { fork.Switch(SeraphimKeys.HomeRotation, R.string.launcher_home_rotation, R.string.launcher_home_rotation_summary) },
        {
            kit.SwitchWithSlider(R.string.launcher_custom_grid_title, grid.enabled, ready,
                change = { on -> update { it.copy(grid = it.grid.copy(enabled = on)) } }) {
                kit.JoinedRows(listOf<Slot>({
                    LauncherSlider(kit, R.string.launcher_custom_grid_columns, grid.columns, 3..6, 4,
                        enabled = ready && grid.enabled, suffix = "",
                        format = { resources.getString(R.string.launcher_custom_grid_columns_value, it) }) { count ->
                        update { it.copy(grid = it.grid.copy(columns = count)) }
                    }
                }, {
                    LauncherSlider(kit, R.string.launcher_custom_grid_rows, grid.rows, 4..10, 7,
                        enabled = ready && grid.enabled, suffix = "",
                        format = { resources.getString(R.string.launcher_custom_grid_rows_value, it) }) { count ->
                        update { it.copy(grid = it.grid.copy(rows = count)) }
                    }
                }))
            }
        }
    ))
    kit.Group(stringResource(R.string.launcher_group_widgets), listOf<Slot>({
        kit.FeatureSwitch(R.string.feature_launcher_hide_widget_labels_title, config.hideLabels,
            stringResource(R.string.feature_launcher_hide_widget_labels_summary), ready) { on -> update { it.copy(hideLabels = on) } }
    }))
    kit.Group(stringResource(R.string.desktop_category_search), listOf<Slot>({
        val visible = config.search != SearchProvider.Off
        var provider by remember { mutableStateOf(config.search) }
        androidx.compose.runtime.SideEffect { if (visible) provider = config.search }
        kit.ExpandableRow(visible, header = {
            val options = listOf(SearchProvider.China, SearchProvider.Google, SearchProvider.Off)
            kit.FeatureDropdown(R.string.feature_launcher_taskbar_search_box_title, listOf(
                stringResource(R.string.feature_launcher_search_bar_mode_china),
                stringResource(R.string.feature_launcher_search_bar_mode_international),
                stringResource(R.string.feature_launcher_search_bar_mode_off)
            ), options.indexOf(config.search), ready, summary = stringResource(R.string.feature_launcher_taskbar_search_box_summary)) {
                index -> update { it.copy(search = options[index]) }
            }
        }, body = {
            val china = (if (visible) config.search else provider) == SearchProvider.China
            kit.JoinedRows(listOf<Slot>({
                LauncherSlider(kit, if (china) R.string.launcher_search_width_china else R.string.launcher_search_width_google,
                    if (china) config.chinaWidth else config.googleWidth, 60..120, 100,
                    enabled = ready && visible, suffix = "%") { width ->
                    update { if (china) it.copy(chinaWidth = width) else it.copy(googleWidth = width) }
                }
            }, {
                kit.FeatureSwitch(R.string.feature_launcher_search_compatibility_title, config.repair,
                    stringResource(R.string.feature_launcher_search_compatibility_summary), ready && visible) { on ->
                    update { it.copy(repair = on) }
                }
            }))
        })
    }))
    kit.Group(stringResource(R.string.launcher_group_page_indicator), listOf<Slot>({
        kit.FeatureDropdown(R.string.page_indicator_tap_title, listOf(
            stringResource(R.string.page_indicator_tap_breeno), stringResource(R.string.page_indicator_tap_google_search)
        ), if (config.googleTap) 1 else 0, ready, summary = stringResource(R.string.page_indicator_tap_summary)) { index ->
            update { it.copy(googleTap = index == 1) }
        }
    }))
    kit.Group(stringResource(R.string.launcher_group_dock), listOf<Slot>({
        kit.ExpandableRow(config.dock, header = {
            kit.FeatureSwitch(R.string.launcher_dock, config.dock,
                stringResource(R.string.launcher_dock_summary), ready) { on -> update { it.copy(dock = on) } }
        }, body = {
            val enabled = ready && config.dock
            kit.JoinedRows(listOf<Slot>({
                kit.FeatureSwitch(R.string.launcher_dock_blur, config.dockBlur,
                    stringResource(R.string.launcher_dock_blur_summary), enabled) { on -> update { it.copy(dockBlur = on) } }
            }, {
                kit.ExpandableRow(config.corners == DockCorners.Custom, header = {
                    kit.FeatureDropdown(R.string.launcher_dock_corners, listOf(
                        stringResource(R.string.custom_system_default), stringResource(R.string.launcher_dock_follow_icon_radius),
                        stringResource(R.string.launcher_dock_custom_radius)
                    ), config.corners.ordinal, enabled) { index -> update { it.copy(corners = DockCorners.entries[index]) } }
                }, body = {
                    LauncherSlider(kit, R.string.launcher_dock_custom_radius, config.radius, 0..64, 24,
                        enabled = enabled && config.corners == DockCorners.Custom, suffix = " dp") { value ->
                        update { it.copy(radius = value) }
                    }
                })
            }))
        })
    }))
    kit.Group(stringResource(R.string.launcher_group_effects), listOf<Slot>({
        kit.FeatureSwitch(R.string.launcher_force_blur_title, config.forceBlur,
            enabled = ready) { on -> update { it.copy(forceBlur = on) } }
    }))
}
