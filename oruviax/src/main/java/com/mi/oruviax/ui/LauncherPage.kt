package com.mi.oruviax.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mi.oruviax.R
import com.mi.oruviax.access.FrameworkState
import com.mi.oruviax.launcher.LauncherState
import com.mi.oruviax.launcher.LauncherStatus
import com.mi.oruviax.launcher.icons.IconSettings
import com.mi.oruviax.launcher.layout.LayoutSettings
import com.mi.oruviax.launcher.launcherController
import com.mi.oruviax.launcher.recents.RecentSettings
import com.mi.oruviax.scopes.unavailable
import com.mi.oruviax.ui.navigation.Page

@Composable
internal fun LauncherPage(kit: UiKit, page: Page, open: (Page) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val controller = context.launcherController
    val access = LocalAccess.current
    val state by controller.state.collectAsStateWithLifecycle()
    // Retry a failed prefetch as soon as the page is composed, without waiting for its spring.
    LaunchedEffect(controller, access) {
        if (access.snapshot.value.framework is FrameworkState.Connected) controller.ensureLoaded()
    }
    val status = state.status
    val includesRoot = page == Page.PreviewDesktop || page == Page.LauncherPages || page == Page.LauncherLayout
    val disconnected = status == LauncherStatus.Unavailable || status == LauncherStatus.ScopeMissing
    val error = if (includesRoot && disconnected) null else status.unavailable(context)
    LifecycleResumeEffect(error) {
        if (error != null && controller.state.value.status == status)
            Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
        onPauseOrDispose {}
    }
    LauncherSettings(kit, state, page, open, back, controller::setEnabled, controller::updateRecent,
        controller::updateIcons, controller::updateLayout, controller::setLibrary, controller::updateMotion)
}

internal typealias UpdateRecent = ((RecentSettings) -> RecentSettings) -> Unit
internal typealias UpdateIcons = ((IconSettings) -> IconSettings) -> Unit
internal typealias UpdateLayout = ((LayoutSettings) -> LayoutSettings) -> Unit

@Composable
internal fun LauncherSettings(
    kit: UiKit, state: LauncherState, page: Page, open: (Page) -> Unit, back: () -> Unit,
    change: (Boolean) -> Unit, update: UpdateRecent, updateIcons: UpdateIcons,
    updateLayout: UpdateLayout = {}, setLibrary: (Boolean) -> Unit = {},
    updateMotion: UpdateMotion = {},
) {
    val ready = state.editable
    val title = when (page) {
        Page.LauncherMotion -> R.string.launcher_ios_motion_title
        Page.LauncherPages -> R.string.desktop_category_pages
        Page.LauncherLayout -> R.string.desktop_category_layout
        Page.LauncherIcons -> R.string.desktop_category_icons
        Page.LauncherRecents -> R.string.feature_group_recent_tasks
        Page.LauncherHiddenApps -> R.string.hide_recent_apps_title
        else -> ONextBoxFeature.Desktop.title
    }
    kit.Frame(stringResource(title), back, action = {
        ScopeRestartAction(kit, target = RestartTarget.Desktop, enabled = ready)
    }, bottom = {}) { padding ->
        if (page == Page.LauncherHiddenApps) {
            HiddenRecentApps(kit, state.recent, ready, update, padding)
        } else kit.PageColumn(padding) {
            if (page == Page.LauncherMotion) {
                DesktopMotion(kit, state.motion, ready, updateMotion)
            } else if (page == Page.LauncherPages) {
                DesktopPages(kit, state, setLibrary)
            } else if (page == Page.LauncherLayout) {
                DesktopLayoutSettings(kit, state, updateLayout)
            } else if (page == Page.LauncherIcons) {
                IconFolderSettings(kit, state, updateIcons, change)
            } else if (page == Page.LauncherRecents) {
                RecentTaskSettings(kit, state.recent, ready, update) { open(Page.LauncherHiddenApps) }
            } else Column(Modifier.fillMaxWidth().testTag("featurePreview-Desktop")) {
                kit.Group(null, listOfNotNull<Slot>({
                    kit.Item(stringResource(R.string.desktop_category_pages),
                        modifier = Modifier.testTag("launcherPages"),
                        onClick = { open(Page.LauncherPages) }, trailing = { kit.Chevron() })
                }, {
                    kit.Item(stringResource(R.string.desktop_category_layout),
                        modifier = Modifier.testTag("launcherLayout"),
                        onClick = { open(Page.LauncherLayout) }, trailing = { kit.Chevron() })
                }, {
                    kit.Item(stringResource(R.string.desktop_category_icons),
                        modifier = Modifier.testTag("launcherIcons"),
                        onClick = { open(Page.LauncherIcons) }, trailing = { kit.Chevron() })
                }, {
                    kit.Item(stringResource(R.string.feature_group_recent_tasks),
                        modifier = Modifier.testTag("launcherRecents"),
                        onClick = { open(Page.LauncherRecents) }, trailing = { kit.Chevron() })
                }, {
                    kit.Item(stringResource(R.string.seraphim_launcher_title),
                        summary = stringResource(R.string.seraphim_launcher_summary),
                        modifier = Modifier.testTag("seraphimLauncher"),
                        onClick = { open(Page.SeraphimLauncher) }, trailing = { kit.Chevron() })
                }, if (Page.LauncherMotion.available) ({
                    kit.Item(stringResource(R.string.launcher_ios_motion_title),
                        modifier = Modifier.testTag("launcherMotion"),
                        onClick = { open(Page.LauncherMotion) }, trailing = { kit.Chevron() })
                }) else null))
            }
        }
    }
}
