package com.mi.oruviax.seraphim

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.mi.oruviax.R
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.PageColumn
import com.mi.oruviax.ui.RestartTarget
import com.mi.oruviax.ui.ScopeRestartAction
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.SmartTarget
import com.mi.oruviax.ui.UiKit
import com.mi.oruviax.ui.navigation.Page

/** Launcher features of this fork, reached from the launcher page. */
@Composable
internal fun SeraphimLauncherPage(kit: UiKit, back: () -> Unit) {
    val rows = rememberSeraphimRows(kit, LAUNCHER_PACKAGE)
    val state = rows.state
    kit.Frame(stringResource(R.string.seraphim_launcher_title), back, action = {
        ScopeRestartAction(kit, RestartTarget.Desktop, state.editable(LAUNCHER_PACKAGE) && !state.saving)
    }, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            kit.Group(null, listOf<Slot>(
                { rows.Switch(SeraphimKeys.HomeRotation, R.string.launcher_home_rotation, R.string.launcher_home_rotation_summary) },
                { rows.Switch(SeraphimKeys.Library, R.string.seraphim_library_title, R.string.seraphim_library_summary) },
                { rows.Switch(SeraphimKeys.FolderAdd, R.string.launcher_folder_add_apps, R.string.launcher_folder_add_apps_summary) },
                { rows.Switch(SeraphimKeys.FolderDelete, R.string.launcher_folder_delete, R.string.launcher_folder_delete_summary) },
                { rows.Switch(SeraphimKeys.AllNumberBadge, R.string.launcher_all_number_badge,
                    R.string.launcher_all_number_badge_summary) },
            ))
            kit.Group(stringResource(R.string.launcher_hyper_motion_title), listOf<Slot>({
                rows.Switch(SeraphimKeys.HyperMotion, R.string.launcher_hyper_motion_enable, R.string.launcher_hyper_motion_summary)
            }))
            if (state[SeraphimKeys.HyperMotion]) {
                val stack = state[SeraphimKeys.HyperStack]
                val depth = state[SeraphimKeys.HyperDepth]
                kit.Group(stringResource(R.string.launcher_hyper_stack_group), listOfNotNull<Slot>(
                    { rows.Switch(SeraphimKeys.HyperStack, R.string.launcher_hyper_stack, R.string.launcher_hyper_stack_summary) },
                    if (stack) ({ rows.Switch(SeraphimKeys.HyperStackBlur, R.string.launcher_hyper_stack_blur,
                        R.string.launcher_hyper_stack_blur_summary) }) else null,
                    if (stack) ({ rows.Slider(SeraphimKeys.HyperStackAmount, R.string.launcher_hyper_stack_amount) }) else null,
                ))
                kit.Group(stringResource(R.string.launcher_hyper_app_group), listOfNotNull<Slot>(
                    { rows.Switch(SeraphimKeys.HyperDepth, R.string.launcher_hyper_depth, R.string.launcher_hyper_depth_summary) },
                    if (depth) ({ rows.Slider(SeraphimKeys.HyperDepthScale, R.string.launcher_hyper_depth_scale) }) else null,
                    { rows.Switch(SeraphimKeys.HyperWindow, R.string.launcher_hyper_window, R.string.launcher_hyper_window_summary) },
                    if (depth || state[SeraphimKeys.HyperWindow]) ({
                        rows.Slider(SeraphimKeys.HyperSpeed, R.string.launcher_hyper_speed)
                    }) else null,
                ))
            }
        }
    }
}

internal val seraphimLauncherSearchTargets: List<SmartTarget> = run {
    fun row(title: Int, summary: Int, aliases: String) =
        SmartTarget(ONextBoxFeature.Desktop, title, Page.SeraphimLauncher, null, summary, aliases, null)
    listOf(
        row(R.string.launcher_home_rotation, R.string.launcher_home_rotation_summary, "가로 홈|桌面旋转|landscape home"),
        row(R.string.seraphim_library_title, R.string.seraphim_library_summary, "앱 서랍|资源库|app drawer"),
        row(R.string.launcher_folder_add_apps, R.string.launcher_folder_add_apps_summary, "폴더 더하기|文件夹添加应用|add to folder"),
        row(R.string.launcher_folder_delete, R.string.launcher_folder_delete_summary, "폴더 제거|移除文件夹|delete folder"),
        row(R.string.launcher_all_number_badge, R.string.launcher_all_number_badge_summary, "숫자 뱃지|数字角标|number badge"),
        row(R.string.launcher_hyper_motion_enable, R.string.launcher_hyper_motion_summary, "하이퍼 모션|澎湃动效|hyper motion"),
    )
}
