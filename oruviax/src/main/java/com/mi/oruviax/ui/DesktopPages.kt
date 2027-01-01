package com.mi.oruviax.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.mi.oruviax.R
import com.mi.oruviax.launcher.LauncherState
import com.mi.oruviax.launcher.pages.LeftScreen

@Composable
internal fun DesktopPages(kit: UiKit, state: LauncherState, setLibrary: (Boolean) -> Unit) {
    kit.Group(stringResource(R.string.feature_group_minus_one), listOf<Slot>({ LeftScreenChoice(kit) }))
    kit.Group(stringResource(R.string.launcher_group_pages), listOf<Slot>({
        kit.FeatureSwitch(R.string.launcher_rightmost_categories, state.library,
            stringResource(R.string.launcher_rightmost_categories_summary), state.editable, setLibrary)
    }))
}

@Composable
private fun LeftScreenChoice(kit: UiKit) {
    val setting = rootControls().left
    val choice = setting.observeSetting()
    kit.FeatureDropdown(R.string.event_page_tool_title, listOf(
        stringResource(R.string.event_shelf_option), stringResource(R.string.event_disable_option),
        stringResource(R.string.event_default_option)
    ), (choice.value ?: LeftScreen.Default).ordinal, choice.editable,
        summary = stringResource(R.string.event_page_tool_summary)) { index ->
        LeftScreen.entries.getOrNull(index)?.let(setting::set)
    }
}
