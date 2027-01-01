package com.mi.oruviax

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.LauncherState
import com.mi.oruviax.launcher.LauncherStatus
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.ui.*
import com.mi.oruviax.ui.navigation.Page
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherPageTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val confirmed = mutableListOf<Pair<ScopeAction, List<String>>>()
    private val actions = ScopeActions(
        targets = { _, _ -> setOf(LAUNCHER_PACKAGE, Hosts.Weather, Hosts.Ui, Hosts.System) },
        execute = { _, action, names, _ -> confirmed.add(action to names); names.size },
    )

    @Test fun toolbarSeparatesRestartAndReoptimizeAllAndOnlyRunsOnConfirmation() {
        val style = mutableStateOf(UiStyle.ORUVIA)
        rule.runOnUiThread {
            rule.activity.setContent {
                val kit = style.value.kit
                CompositionLocalProvider(
                    LocalAppearance provides Appearance(style = style.value), LocalScopeActions provides actions,
                ) {
                    kit.Theme(dark = false, accent = Accent.Default) {
                        CompositionLocalProvider(LocalPalette provides kit.palette) {
                            ScopeRestartButton(kit, target = null, request = scopeActionRequest(kit, enabled = true))
                        }
                    }
                }
            }
        }
        fun text(id: Int) = rule.onNodeWithText(rule.activity.getString(id))
        val button = rule.onNodeWithTag("launcherRestartAll")
        for (variant in UiStyle.entries) {
            rule.runOnIdle { style.value = variant; confirmed.clear() }
            button.performTouchInput { click() }
            text(R.string.feature_restart_all_scope_confirm_title).assertIsDisplayed()
            rule.onNodeWithText(Hosts.Ui, substring = true).assertDoesNotExist()
            text(R.string.cancel).performClick()
            button.performTouchInput { longClick() }
            text(R.string.feature_reoptimize_all_scope_confirm_title).assertIsDisplayed()
            text(R.string.feature_restart_all_scope_confirm_title).assertDoesNotExist()
            rule.onNodeWithText(LAUNCHER_PACKAGE, substring = true).assertIsDisplayed()
            rule.onNodeWithText(Hosts.Weather, substring = true).assertIsDisplayed()
            rule.onNodeWithText(Hosts.Ui, substring = true).assertIsDisplayed()
            rule.runOnIdle { assertEquals(0, confirmed.size) }
            text(R.string.desk_reoptimize_scope).performClick()
            rule.runOnIdle {
                assertEquals(listOf(ScopeAction.Reoptimize to listOf(LAUNCHER_PACKAGE, Hosts.Ui, Hosts.Weather)), confirmed)
            }
        }
    }

    @Test fun onlyReadyCanChangeTheLauncherAndRestartAsksFirstInAllStyles() {
        val style = mutableStateOf(UiStyle.ORUVIA)
        val state = mutableStateOf(LauncherState(LauncherStatus.Unavailable))
        val writes = mutableListOf<Boolean>()
        rule.runOnUiThread {
            rule.activity.setContent {
                val kit = style.value.kit
                CompositionLocalProvider(
                    LocalAppearance provides Appearance(style = style.value), LocalScopeActions provides actions,
                ) {
                    kit.Theme(dark = true, accent = Accent.Default) {
                        CompositionLocalProvider(LocalPalette provides kit.palette) {
                            LauncherSettings(kit, state.value, Page.LauncherIcons, {}, {},
                                change = { writes.add(it) }, update = {}, updateIcons = {})
                        }
                    }
                }
            }
        }
        fun text(id: Int) = rule.onNodeWithText(rule.activity.getString(id))
        fun show(status: LauncherStatus, enabled: Boolean = false) {
            // The test supplies the state directly; scrolling still needs Compose frames.
            rule.runOnIdle { state.value = LauncherState(status, enabled) }
            rule.waitForIdle()
        }
        val row = text(R.string.launcher_folder_dissolve)
        for (variant in UiStyle.entries) {
            rule.runOnIdle {
                style.value = variant
                writes.clear()
            }
            for ((status, message) in listOf(
                LauncherStatus.Checking to R.string.lsp_status_checking,
                LauncherStatus.Unavailable to R.string.launcher_framework_unavailable,
                LauncherStatus.ScopeMissing to R.string.launcher_framework_unavailable,
                LauncherStatus.Unsupported to R.string.launcher_unsupported,
                LauncherStatus.Failed to R.string.launcher_sync_failed,
            )) {
                show(status)
                text(message).assertDoesNotExist()
                row.performScrollTo().assertIsDisplayed().assertIsNotEnabled().performTouchInput { click() }
            }
            rule.onNodeWithTag("launcherRefresh").assertDoesNotExist()
            show(LauncherStatus.Ready)
            val button = rule.onNodeWithTag("launcherRestart")
            button.assertIsEnabled().performClick()
            val title = text(R.string.launcher_restart_title)
            rule.waitUntil(3_000) { title.isDisplayed() }
            title.assertIsDisplayed()
            text(R.string.cancel).performClick()
            title.assertDoesNotExist()
            button.performTouchInput { longClick() }
            text(R.string.scope_reoptimize_title).assertIsDisplayed()
            title.assertDoesNotExist()
            rule.onNodeWithText(LAUNCHER_PACKAGE, substring = true).assertIsDisplayed()
            rule.onNodeWithText(Hosts.Weather, substring = true).assertDoesNotExist()
            text(R.string.cancel).performClick()
            rule.runOnIdle { assertEquals(0, confirmed.size) }
            button.performTouchInput { longClick() }
            text(R.string.desk_reoptimize_scope).performClick()
            rule.runOnIdle {
                assertEquals(listOf(ScopeAction.Reoptimize to listOf(LAUNCHER_PACKAGE)), confirmed)
                confirmed.clear()
            }
            rule.runOnIdle { assertEquals(emptyList<Boolean>(), writes) }
            row.assertIsEnabled().assertIsOff().performClick()
            show(LauncherStatus.Saving, enabled = true)
            row.assertIsEnabled().assertIsOn()
            rule.runOnUiThread { assertEquals(listOf(true), writes) }
            show(LauncherStatus.Ready, enabled = true)
            row.assertIsOn().assertIsEnabled()
            rule.activity.accessShot("launcher-mock-${variant.name}")
            row.performClick()
            rule.runOnIdle { assertEquals(listOf(true, false), writes) }
        }
    }
}
