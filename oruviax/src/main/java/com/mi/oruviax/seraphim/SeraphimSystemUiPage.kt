package com.mi.oruviax.seraphim

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mi.oruviax.R
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.seraphim.controlcentre.PanelSettings
import com.mi.oruviax.ui.DialogSpec
import com.mi.oruviax.ui.FeatureDropdown
import com.mi.oruviax.ui.FeatureSwitch
import com.mi.oruviax.ui.LauncherSlider
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.OptionGroups
import com.mi.oruviax.ui.PageColumn
import com.mi.oruviax.ui.SearchAnchor
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.SmartTarget
import com.mi.oruviax.ui.UiKit
import com.mi.oruviax.ui.navigation.Page
import kotlinx.coroutines.launch

/** Rows bound to one host's preferences. Labels follow the original app; the parts are the current UI kit's. */
internal class SeraphimRows(
    private val kit: UiKit, val state: SeraphimState, private val store: SeraphimStore, private val host: String,
) {
    private val editable = state.editable(host)

    @Composable private fun message(summary: Int?) =
        if (state.loaded && !editable) state.unavailable(LocalContext.current, host)
        else summary?.let { stringResource(it) }

    @Composable fun Switch(
        key: SeraphimFlag, title: Int, summary: Int? = null, change: (Boolean) -> Unit = { store.change(key, it) },
    ) = kit.FeatureSwitch(title, state[key], message(summary), editable, change)

    @Composable fun Choice(key: SeraphimChoice, title: Int, summary: Int? = null, label: (String) -> Int) =
        kit.FeatureDropdown(title, key.values.map { stringResource(label(it)) }, key.values.indexOf(state[key]),
            editable, message(summary)) { store.change(key, key.values[it]) }

    @Composable fun Slider(key: SeraphimNumber, title: Int) =
        LauncherSlider(kit, title, state[key], key.range, key.default, enabled = editable, suffix = "%") { store.change(key, it) }

    @Composable fun RailIcon(page: Int) {
        val icons = PanelSettings.parseRailIcons(state[SeraphimKeys.RailIcons])
        kit.Dropdown(
            if (page == 0) stringResource(R.string.control_centre_grid_page_rail_icon_main)
            else stringResource(R.string.control_centre_grid_page_rail_icon_title, page),
            PanelSettings.RAIL_ICONS.map { stringResource(railIconLabel(it)) },
            PanelSettings.RAIL_ICONS.indexOf(icons[page]), editable,
        ) { index ->
            // Two marks can change before the first is saved. Start from the queued value.
            val latest = PanelSettings.parseRailIcons(store.state.value[SeraphimKeys.RailIcons]).toMutableList()
            latest[page] = PanelSettings.RAIL_ICONS[index]
            store.change(SeraphimKeys.RailIcons, PanelSettings.formatRailIcons(latest))
        }
    }
}

@Composable
internal fun rememberSeraphimRows(kit: UiKit, host: String): SeraphimRows {
    val context = LocalContext.current
    val store = context.seraphimStore
    val state by store.state.collectAsStateWithLifecycle()
    val baseline = remember(store) { store.state.value.failures }
    LaunchedEffect(store) { if (!state.loaded) store.refresh() }
    LaunchedEffect(state.failures) {
        if (state.failures > baseline) Toast.makeText(context, R.string.launcher_sync_failed, Toast.LENGTH_SHORT).show()
    }
    return SeraphimRows(kit, state, store, host)
}

@Composable
internal fun SeraphimSystemUiPage(kit: UiKit, open: (Page) -> Unit, back: () -> Unit) {
    val rows = rememberSeraphimRows(kit, Hosts.Ui)
    kit.Frame(stringResource(ONextBoxFeature.SystemUi.title), back,
        action = { SystemUiRestart(kit, rows.state) }, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            Column(Modifier.testTag("featurePreview-${ONextBoxFeature.SystemUi.name}")) {
                kit.Group(null, listOf<Slot>({
                    kit.ExpandableRow(rows.state[SeraphimKeys.ControlCentre], header = {
                        rows.Switch(SeraphimKeys.ControlCentre, R.string.control_centre_grid_title,
                            R.string.control_centre_grid_summary)
                    }, body = { ControlCentreRows(kit, rows) })
                }))
                kit.Group(null, listOf<Slot>({
                    SearchAnchor(R.string.np_app_name) {
                        kit.Item(stringResource(R.string.np_app_name), summary = stringResource(R.string.np_entry_summary),
                            onClick = { open(Page.SeraphimNotiPanel) }, trailing = { kit.Chevron() })
                    }
                }, {
                    SearchAnchor(R.string.soft_light_glass_title) {
                        kit.Item(stringResource(R.string.soft_light_glass_title),
                            summary = stringResource(R.string.soft_light_glass_summary),
                            onClick = { open(Page.SeraphimGlass) }, trailing = { kit.Chevron() })
                    }
                }, {
                    SearchAnchor(R.string.oled_black_title) {
                        kit.Item(stringResource(R.string.oled_black_title),
                            summary = stringResource(R.string.oled_black_enable_summary),
                            onClick = { open(Page.SeraphimOledBlack) }, trailing = { kit.Chevron() })
                    }
                }))
                OptionGroups(kit, ONextBoxFeature.SystemUi, open)
                // They need no glass, so they are here and not on the glass page.
                kit.Group(stringResource(R.string.cg_light_effects), listOf<Slot>(
                    { rows.Switch(SeraphimKeys.GlassLightSpread, R.string.cg_light_spread) },
                    { rows.Switch(SeraphimKeys.GlassSparkles, R.string.cg_slider_sparkles) },
                    { rows.Switch(SeraphimKeys.GlassPlane, R.string.cg_plane_flight) },
                ))
            }
        }
    }
}

@Composable
private fun ControlCentreRows(kit: UiKit, rows: SeraphimRows) {
    val items = mutableListOf<Slot>(
        { rows.Switch(SeraphimKeys.TileNames, R.string.control_centre_grid_tile_names_title,
            R.string.control_centre_grid_tile_names_summary) },
        { rows.Switch(SeraphimKeys.StockTileSize, R.string.control_centre_grid_stock_size_title,
            R.string.control_centre_grid_stock_size_summary) },
        { rows.Choice(SeraphimKeys.ShadeTheme, R.string.control_centre_grid_shade_theme_title,
            R.string.control_centre_grid_shade_theme_summary, ::shadeThemeLabel) },
        { rows.Choice(SeraphimKeys.FolderTileSize, R.string.control_centre_grid_folder_tile_size_title,
            R.string.control_centre_grid_folder_tile_size_summary, ::folderTileSizeLabel) },
        { rows.Switch(SeraphimKeys.LockScreenActions, R.string.control_centre_grid_lock_screen_actions_title,
            R.string.control_centre_grid_lock_screen_actions_summary) },
        { rows.Switch(SeraphimKeys.PageRail, R.string.control_centre_grid_page_rail_title,
            R.string.control_centre_grid_page_rail_summary) },
    )
    if (rows.state[SeraphimKeys.PageRail]) {
        for (page in 0 until PanelSettings.RAIL_ICON_PAGES) items += { rows.RailIcon(page) }
    }
    kit.JoinedRows(items)
}

/** SystemUI is not in upstream's restart list, so this page restarts it itself after a confirmation. */
@Composable
internal fun SystemUiRestart(kit: UiKit, state: SeraphimState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    val name = stringResource(R.string.restart_scope_entry, stringResource(ONextBoxFeature.SystemUi.title), Hosts.Ui)
    kit.Dialog(if (!asking) null else DialogSpec(
        title = stringResource(R.string.launcher_restart_title),
        summary = stringResource(R.string.launcher_restart_summary, name),
        cancel = stringResource(R.string.cancel),
        accept = stringResource(R.string.launcher_restart_accept),
        dismiss = { asking = false },
        confirm = {
            asking = false
            running = true
            scope.launch {
                val done = restartSystemUi(context.applicationContext)
                running = false
                Toast.makeText(context, if (done) R.string.launcher_restart_requested else R.string.launcher_restart_failed,
                    Toast.LENGTH_SHORT).show()
            }
        },
    ))
    // A change still on its way to the framework would be missed by the new process.
    if (state.editable(Hosts.Ui) && !state.saving && !running) {
        kit.Tool(R.drawable.ic_restart_scope, stringResource(R.string.desk_restart_scope)) { asking = true }
    }
}

internal fun shadeThemeLabel(theme: String) = when (theme) {
    "dark" -> R.string.control_centre_grid_shade_theme_dark
    "light" -> R.string.control_centre_grid_shade_theme_light
    else -> R.string.control_centre_grid_shade_theme_system
}

internal fun folderTileSizeLabel(size: String) = when (size) {
    "2x1" -> R.string.control_centre_grid_folder_tile_size_2x1
    "2x2" -> R.string.control_centre_grid_folder_tile_size_2x2
    "4x1" -> R.string.control_centre_grid_folder_tile_size_4x1
    else -> R.string.control_centre_grid_folder_tile_size_1x1
}

internal fun railIconLabel(icon: String) = when (icon) {
    "heart" -> R.string.control_centre_grid_page_rail_icon_heart
    "music" -> R.string.control_centre_grid_page_rail_icon_music
    "signal" -> R.string.control_centre_grid_page_rail_icon_signal
    "star" -> R.string.control_centre_grid_page_rail_icon_star
    "home" -> R.string.control_centre_grid_page_rail_icon_home
    else -> R.string.control_centre_grid_page_rail_icon_dot
}

internal val seraphimSearchTargets: List<SmartTarget> = run {
    val parent = R.string.control_centre_grid_title
    fun row(title: Int, summary: Int, aliases: String, owner: Int? = parent) =
        SmartTarget(ONextBoxFeature.SystemUi, title, Page.PreviewSystemUi, null, summary, aliases, owner)
    listOf(
        row(parent, R.string.control_centre_grid_summary, "제어센터|타일 배치|控制中心布局|control center grid|quick settings", null),
        row(R.string.control_centre_grid_tile_names_title, R.string.control_centre_grid_tile_names_summary, "타일 이름|磁贴名称|tile labels"),
        row(R.string.control_centre_grid_stock_size_title, R.string.control_centre_grid_stock_size_summary, "순정 크기|原生磁贴大小|stock tiles"),
        row(R.string.control_centre_grid_shade_theme_title, R.string.control_centre_grid_shade_theme_summary, "제어 센터 다크 모드|控制中心主题|control centre dark mode"),
        row(R.string.control_centre_grid_folder_tile_size_title, R.string.control_centre_grid_folder_tile_size_summary, "제어 센터 폴더|控制中心文件夹|control centre folder"),
        row(R.string.control_centre_grid_lock_screen_actions_title, R.string.control_centre_grid_lock_screen_actions_summary, "잠금화면 타일|锁屏磁贴|lock screen tiles"),
        row(R.string.control_centre_grid_page_rail_title, R.string.control_centre_grid_page_rail_summary, "미디어 패널|侧边栏分页|media panel|page rail"),
        row(R.string.np_app_name, R.string.np_entry_summary, "알림 패널|떠 있는 알림|悬浮通知|floating notifications|notification panel", null),
        row(R.string.soft_light_glass_title, R.string.soft_light_glass_summary, "글래스|리퀴드|液态玻璃|liquid glass|frosted", null),
        row(R.string.oled_black_title, R.string.oled_black_enable_summary, "완전 검정|아몰레드|纯黑|amoled|pure black", null),
        row(R.string.cg_light_spread, R.string.cg_light_effects, "빛 번짐|光效|light effect", null),
        row(R.string.cg_slider_sparkles, R.string.cg_light_effects, "반짝임|光效|sparkle", null),
        row(R.string.cg_plane_flight, R.string.cg_light_effects, "비행기 모드 효과|飞行模式动画|airplane animation", null),
    )
}
