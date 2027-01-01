package com.mi.oruviax.diagnostics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mi.oruviax.FeatureAvailability
import com.mi.oruviax.R
import com.mi.oruviax.launcher.DISSOLVE_KEY
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.LIBRARY_KEY
import com.mi.oruviax.launcher.icons.IconOption
import com.mi.oruviax.launcher.icons.IconSettings
import com.mi.oruviax.launcher.layout.GRID_KEY
import com.mi.oruviax.launcher.layout.LayoutSettings
import com.mi.oruviax.launcher.layout.SearchProvider
import com.mi.oruviax.launcher.motion.MotionAmount
import com.mi.oruviax.launcher.motion.MotionSwitch
import com.mi.oruviax.launcher.recents.RecentSettings
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.InstallerConfig
import com.mi.oruviax.scopes.LEGACY_SETTINGS_ENTRY
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.Options
import com.mi.oruviax.scopes.Target
import com.mi.oruviax.ui.ExpandableBody
import com.mi.oruviax.ui.LocalAppearance
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.UiKit
import com.mi.oruviax.ui.featureOptionTitles
import com.mi.oruviax.ui.keyboardSliders
import com.mi.oruviax.ui.iconOptionTitles
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class FeatureEvidence(val status: Int, val process: String, val time: Long?)

internal class FeatureReceiptIndex(events: List<DiagEvent>) {
    private val processes = events.latestProcesses().groupBy { it.process }

    fun status(key: String, target: Target, digest: String): FeatureEvidence {
        val group = if (target == Target.Desktop) LAUNCHER_GROUP else APP_GROUP
        val candidates = processes.filterKeys { name ->
            name in target.names || target == Target.Battery && name in setOf(Hosts.BatteryUi, Hosts.SharedPower)
        }
        val process = candidates.maxByOrNull { (_, rows) ->
            rows.filter { it.kind == "feature_init" && it.name == key }.maxOfOrNull { it.time } ?: 0L
        } ?: return FeatureEvidence(R.string.config_no_record, target.names.first(), null)
        val rows = process.value
        val config = rows.lastOrNull { it.kind == "config" && it.name == group }
        val probes = rows.filter { it.kind == "feature_init" && it.name == key }
        val registered = probes.lastOrNull { it.detail == "bound" }
        val failure = probes.lastOrNull { it.detail == "failed" }
        val unmatched = probes.lastOrNull { it.detail == "unmatched" }
        val completed = rows.lastOrNull { it.kind == "initialization" }
        val blocked = rows.lastOrNull { it.kind == "safe_mode" && it.detail.contains("protection active") }
        fun evidence(text: Int, event: DiagEvent?) = FeatureEvidence(text, process.key, event?.time)
        return when {
            blocked != null && completed == null -> evidence(R.string.config_not_loaded, blocked)
            config != null && config.detail != digest -> evidence(R.string.config_pending, config)
            registered != null -> evidence(R.string.config_bound, registered)
            failure != null -> evidence(R.string.config_failed, failure)
            unmatched != null -> evidence(R.string.config_unmatched, unmatched)
            completed != null && config != null -> evidence(R.string.config_not_loaded, completed)
            else -> evidence(R.string.config_no_record, null)
        }
    }
}

private data class FeatureSetting(val key: String, val label: Int, val on: Boolean, val targets: List<Target>)

private fun featureGroups(config: ConfigGroups?): Map<Int, List<FeatureSetting>> = buildMap {
    val raw = config?.get(LAUNCHER_GROUP).orEmpty()
    val icons = IconSettings.read(raw)
    val recent = RecentSettings.read(raw)
    val layout = LayoutSettings.read(raw)
    fun desktop(key: String, label: Int, on: Boolean) = FeatureSetting(key, label, on, listOf(Target.Desktop))
    put(R.string.onextbox_section_system_desktop, listOfNotNull(
        desktop(DISSOLVE_KEY, R.string.launcher_folder_dissolve, raw[DISSOLVE_KEY] == true),
        desktop(LIBRARY_KEY, R.string.launcher_rightmost_categories, raw[LIBRARY_KEY] == true),
        if (FeatureAvailability.launcherMotion)
            desktop(MotionSwitch.Enabled.key, R.string.launcher_ios_motion_title, raw[MotionSwitch.Enabled.key] == true)
        else null,
        desktop(GRID_KEY, R.string.launcher_custom_grid_title, layout.grid.enabled),
        desktop("launcher_hide_widget_labels", R.string.feature_launcher_hide_widget_labels_title, layout.hideLabels),
        desktop("launcher_page_indicator_tap_target", R.string.page_indicator_tap_title, layout.googleTap),
        desktop("launcher_taskbar_search_box", R.string.feature_launcher_taskbar_search_box_title,
            layout.search != SearchProvider.Off),
        desktop("launcher_dock", R.string.launcher_dock, layout.dock),
        desktop("launcher_force_blur", R.string.launcher_force_blur_title, layout.forceBlur),
    ))
    put(R.string.desktop_category_icons, iconOptionTitles().map { (flag, title) ->
        desktop(flag.key, title, if (flag == IconOption.IndicatorTouch) icons.blockIndicator else icons[flag])
    })
    put(R.string.feature_group_recent_tasks, listOf(
        desktop("launcher_hide_recent_apps_enabled", R.string.hide_recent_apps_title, recent.hideApps),
        desktop("launcher_simplify_swipe_top", R.string.launcher_swipe_top_title, recent.simplify),
        desktop("launcher_recent_memory", R.string.launcher_recent_memory, recent.memory),
        desktop("launcher_disable_previous_task_auto_focus", R.string.launcher_disable_previous_task_auto_focus, recent.disableAutoFocus),
        desktop("launcher_recent_icon_app_details", R.string.launcher_recent_icon_app_details, recent.iconDetails),
        desktop("launcher_old_clear_button", R.string.launcher_old_clear_button, recent.oldClear),
        desktop("launcher_hide_clear_button", R.string.launcher_hide_clear_button, recent.hideClear),
        desktop("recent_task_radius_enabled", R.string.feature_recent_task_radius_title, recent.radiusEnabled),
    ))
    val options = Options.read(config?.get(APP_GROUP).orEmpty())
    fun app(option: Option, label: Int) = FeatureSetting(option.key, label, options.on(option), option.needs.toList())
    put(R.string.settings_section_system_entry, listOf(app(Option.SettingsPosition, R.string.setting_settings_home_entry)))
    for ((title, items) in featureOptionTitles()) {
        put(title, items.filterNot { it.first.isLevel || it.first.needs.isEmpty() }.map { (option, label) -> app(option, label) })
    }
}

internal fun configFeatureLabels(): Map<String, Int> = buildMap {
    for (group in featureGroups(null).values) for (item in group) put(item.key, item.label)
    for (group in featureOptionTitles().values) for ((option, title) in group) {
        put(option.key, title)
        keyboardSliders[option]?.let { put(it.key, title) }
    }
    put(Option.SettingsIcon.key, R.string.setting_settings_home_entry_style)
    put(LEGACY_SETTINGS_ENTRY, R.string.setting_settings_home_entry)
    put("launcher_hide_recent_apps_packages", R.string.hide_recent_apps_title)
    put("launcher_swipe_float_width", R.string.launcher_float_trigger_width)
    put("recent_task_radius_dp", R.string.feature_recent_task_radius_label)
    put("launcher_icon_size_adjustment", R.string.custom_desktop_icon_size)
    put("launcher_icon_size_percent", R.string.custom_desktop_icon_size)
    put("launcher_icon_label_spacing_offset", R.string.launcher_icon_label_spacing_offset)
    put("launcher_open_folder_columns", R.string.custom_folder_columns)
    put("launcher_open_folder_rows", R.string.custom_folder_rows)
    put("launcher_folder_icon_size_percent", R.string.launcher_folder_icon_size)
    put("launcher_dock_blur", R.string.launcher_dock_blur)
    put("launcher_dock_corner_mode", R.string.launcher_dock_corners)
    put("launcher_dock_corner_radius_dp", R.string.launcher_dock_custom_radius)
    put("launcher_search_compatibility", R.string.feature_launcher_search_compatibility_title)
    put("launcher_dock_search_width_china", R.string.launcher_search_width_china)
    put("launcher_dock_search_width_google", R.string.launcher_search_width_google)
    // A snapshot created by an earlier version can still include these settings.
    put(MotionSwitch.Enabled.key, R.string.launcher_ios_motion_title)
    put(Option.SideKey.key, R.string.side_key_title)
    put(MotionSwitch.Bend.key, R.string.launcher_ios_genie)
    put(MotionSwitch.Open.key, R.string.launcher_ios_opening_apps)
    put(MotionSwitch.Close.key, R.string.launcher_ios_closing_apps)
    put(MotionSwitch.Corners.key, R.string.launcher_ios_droplet_corners)
    put(MotionSwitch.Bounce.key, R.string.launcher_ios_bounce)
    put(MotionSwitch.Widgets.key, R.string.launcher_ios_widgets)
    put(MotionSwitch.Wallpaper.key, R.string.launcher_ios_static_wallpaper)
    put(MotionAmount.Bend.key, R.string.launcher_ios_bend)
    put(MotionAmount.Open.key, R.string.launcher_ios_open_speed)
    put(MotionAmount.Close.key, R.string.launcher_ios_close_speed)
    put(MotionAmount.Bounce.key, R.string.launcher_ios_bounce_strength)
    put(MotionAmount.Time.key, R.string.launcher_ios_slow_motion)
    put(Option.AssistantNativeCircle.key, R.string.feature_assistant_native_combined_title)
    put(InstallerConfig.KEY_PACKAGE, R.string.installer_target)
    put(InstallerConfig.KEY_UNINSTALL, R.string.installer_uninstall)
    put(InstallerConfig.KEY_SESSION, R.string.installer_session)
    put(InstallerConfig.KEY_INTERCEPT_SYSTEM, R.string.installer_intercept_system)
    put(InstallerConfig.KEY_SYSTEM_PACKAGE, R.string.installer_intercept_system)
    put(InstallerConfig.KEY_REMOVE_DEFAULT_POLICY, R.string.installer_remove_default_policy)
}

@Composable
internal fun FeatureReceipts(kit: UiKit, events: List<DiagEvent>) {
    val context = LocalContext.current.applicationContext
    var open by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<Int?>(null) }
    var detail by rememberSaveable(expanded) { mutableStateOf<String?>(null) }
    var config by remember { mutableStateOf<ConfigGroups?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(events, open) {
        if (open) {
            config = withContext(Dispatchers.IO) { ConfigTools.live(context) }
            loaded = true
        }
    }
    kit.ExpandableRowGroup(expanded = open, header = {
        kit.Item(stringResource(R.string.config_feature_states), modifier = Modifier.expansionState(open),
            summary = stringResource(R.string.config_feature_note),
            onClick = { open = !open }, trailing = { kit.ExpandArrow(open) })
    }, body = {
        val groups = remember(config) { featureGroups(config) }
        val records = remember(events) { FeatureReceiptIndex(events) }
        val hashes = remember(config) { config?.mapValues { (group, values) -> ConfigTools.receipt(group, values) } }
        Column {
            if (!loaded) kit.Item(stringResource(R.string.diagnostics_loading))
            ExpandableBody(loaded) {
                kit.JoinedRows(buildList<Slot> {
                    for ((title, items) in groups) add {
                        val active = expanded == title
                        ConfigDisclosure(kit, stringResource(title), null, active,
                            toggle = { if (open) expanded = if (active) null else title }) {
                            val indent = if (LocalAppearance.current.style.isCoui) Modifier.padding(start = 12.dp) else Modifier
                            kit.JoinedRows(items.map<FeatureSetting, Slot> { feature -> {
                                FeatureStatus(kit, feature, records, hashes, detail == feature.key) {
                                    if (open && expanded == title) detail = feature.key.takeUnless { it == detail }
                                }
                            } }, modifier = indent)
                        }
                    }
                })
            }
        }
    })
}

@Composable
private fun FeatureStatus(
    kit: UiKit, feature: FeatureSetting, records: FeatureReceiptIndex, hashes: Map<String, String>?,
    expanded: Boolean, toggle: () -> Unit,
) {
    val title = stringResource(feature.label)
    if (hashes == null || !feature.on) {
        val state = stringResource(if (hashes == null) R.string.config_unavailable else R.string.config_disabled)
        kit.Item(title, trailing = { BasicText(state, style = kit.bodyMedium.copy(color = kit.palette.secondary)) })
        return
    }
    val results = remember(feature, records, hashes) {
        feature.targets.map { target ->
            val group = if (target == Target.Desktop) LAUNCHER_GROUP else APP_GROUP
            records.status(feature.key, target, hashes.getValue(group))
        }
    }
    val summary = results.map { stringResource(it.status) }.distinct().joinToString(" · ")
    ConfigDisclosure(kit, title, summary, expanded, toggle) {
        val format = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM) }
        val processes = results.map {
            val time = it.time?.let { value -> format.format(Date(value)) }
            val state = listOfNotNull(stringResource(it.status), time).joinToString(" · ")
            "${it.process}\n$state"
        }
        ConfigReadout(kit, (listOf(feature.key) + processes).joinToString("\n\n"))
    }
}
