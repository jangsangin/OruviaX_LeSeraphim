package com.mi.oruviax

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.ui.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MultiScopeActionTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun permissionPageConfirmsOnlyItsOwnPackagesInAllStyles() {
        checkTarget(RestartTarget.Permission, listOf(Hosts.Permission, Hosts.SafeCenter, Hosts.Controller, Hosts.Settings))
    }

    @Test fun systemUiConfirmsOnlyItsOwnPackagesInAllStyles() {
        checkTarget(RestartTarget.SystemUi, listOf(Hosts.Ui, Hosts.Settings, LAUNCHER_PACKAGE, Hosts.Direct, Hosts.Metis))
    }

    private fun checkTarget(target: RestartTarget, expected: List<String>) {
        val confirmed = mutableListOf<Pair<ScopeAction, List<String>>>()
        // Supply grants in a different order from the page. Both callbacks are local fixtures.
        val actions = ScopeActions(
            targets = { _, _ ->
                setOf(Hosts.Settings, Hosts.Ui, Hosts.Weather, Hosts.Controller,
                    Hosts.SafeCenter, Hosts.System, Hosts.Permission, Hosts.Metis, Hosts.Direct, LAUNCHER_PACKAGE)
            },
            execute = { _, action, packages, page ->
                assertEquals(target, page)
                confirmed.add(action to packages.toList())
                packages.size
            },
        )
        val style = mutableStateOf(UiStyle.ORUVIA)
        rule.runOnUiThread {
            rule.activity.setContent {
                val kit = style.value.kit
                CompositionLocalProvider(
                    LocalAppearance provides Appearance(style = style.value),
                    LocalScopeActions provides actions,
                ) {
                    kit.Theme(dark = false, accent = Accent.Default) {
                        CompositionLocalProvider(LocalPalette provides kit.palette) {
                            ScopeRestartButton(kit, target, scopeActionRequest(kit, enabled = true))
                        }
                    }
                }
            }
        }

        fun text(id: Int) = rule.onNodeWithText(rule.activity.getString(id))
        fun checkDialog(title: Int) {
            val dialog = text(title)
            rule.waitUntil(3_000) { dialog.isDisplayed() }
            expected.forEach { rule.onNodeWithText(it, substring = true).assertIsDisplayed() }
            rule.onNodeWithText(Hosts.Weather, substring = true).assertDoesNotExist()
            val unrelated = if (target == RestartTarget.SystemUi) Hosts.Permission else Hosts.Ui
            rule.onNodeWithText(unrelated, substring = true).assertDoesNotExist()
        }

        val button = rule.onNodeWithTag("launcherRestart")
        for (variant in UiStyle.entries) {
            rule.runOnIdle {
                style.value = variant
                confirmed.clear()
            }
            button.performTouchInput { click() }
            checkDialog(R.string.launcher_restart_title)
            text(R.string.cancel).performClick()
            rule.runOnIdle { assertEquals(0, confirmed.size) }

            button.performTouchInput { click() }
            checkDialog(R.string.launcher_restart_title)
            rule.runOnIdle { assertEquals(0, confirmed.size) }
            text(R.string.launcher_restart_accept).performClick()
            rule.runOnIdle { assertEquals(listOf(ScopeAction.Restart to expected), confirmed) }

            button.performTouchInput { longClick() }
            checkDialog(R.string.scope_reoptimize_title)
            text(R.string.launcher_restart_title).assertDoesNotExist()
            rule.runOnIdle { assertEquals(1, confirmed.size) }
            text(R.string.desk_reoptimize_scope).performClick()
            rule.runOnIdle {
                assertEquals(listOf(ScopeAction.Restart to expected, ScopeAction.Reoptimize to expected), confirmed)
            }
        }
    }
}
