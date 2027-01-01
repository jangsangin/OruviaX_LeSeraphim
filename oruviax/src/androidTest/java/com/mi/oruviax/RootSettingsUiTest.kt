package com.mi.oruviax

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mi.oruviax.access.AccessSnapshot
import com.mi.oruviax.access.FrameworkState
import com.mi.oruviax.access.RootState
import com.mi.oruviax.launcher.LauncherState
import com.mi.oruviax.launcher.LauncherStatus
import com.mi.oruviax.launcher.RootSettings
import com.mi.oruviax.launcher.pages.LeftScreen
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.ui.*
import com.mi.oruviax.ui.navigation.Page
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** All three controls read and write a fixture. No shell or device settings are used. */
@RunWith(AndroidJUnit4::class)
class RootSettingsUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @After fun stop() = scope.cancel()

    @Test fun preloadedControlsWorkWithoutScopesAndDisableOnRootRevocation() {
        val style = mutableStateOf(UiStyle.COUI)
        val page = mutableStateOf<Page?>(null)
        val access = MutableStateFlow(AccessSnapshot(RootState.Denied, FrameworkState.Unbound))
        val launcher = LauncherState(LauncherStatus.ScopeMissing)
        val reads = mutableListOf<String>()
        val writes = mutableListOf<String>()
        fun <T : Any> setting(name: String, default: T): suspend (T?) -> T? = { value ->
            if (value == null) reads += name else writes += "$name=$value"
            value ?: default
        }
        rule.runOnUiThread {
            check(rule.activity.application is IsolatedApplication)
            rule.activity.appSettingsStore.disconnected()
            val fixture = RootSettings(
                scope, access, { error("Unexpected Root write failure") },
                setting("left", LeftScreen.Default), setting("layout", false), setting("monitor", false),
            )
            rule.activity.setContent {
                val current = page.value ?: return@setContent
                val kit = style.value.kit
                CompositionLocalProvider(
                    LocalAppearance provides Appearance(style = style.value),
                    LocalRootSettings provides fixture,
                ) {
                    kit.Theme(dark = true, accent = Accent.Default) {
                        CompositionLocalProvider(LocalPalette provides kit.palette) {
                            if (current == Page.SettingsPermissions) {
                                ScopedAppPage(kit, ONextBoxFeature.Settings, {}, current, {})
                            } else {
                                LauncherSettings(kit, launcher, current, {}, {},
                                    change = {}, update = {}, updateIcons = {})
                            }
                        }
                    }
                }
            }
        }
        fun row(id: Int) = rule.onNodeWithText(rule.activity.getString(id))
        fun open(next: Page) = rule.runOnIdle { page.value = next }
        val left = row(R.string.event_page_tool_title)
        val layout = row(R.string.feature_launcher_layout_unlock_title)
        val monitor = row(R.string.feature_permission_monitor_title)
        for (variant in UiStyle.entries) {
            rule.runOnIdle {
                page.value = null
                style.value = variant
                reads.clear()
                writes.clear()
                access.value = access.value.copy(root = RootState.Granted)
            }
            // All reads must have started before the first page is composed.
            rule.runOnIdle { assertEquals(listOf("layout", "left", "monitor"), reads.sorted()) }
            open(Page.LauncherPages)
            row(R.string.launcher_rightmost_categories).assertIsNotEnabled()
            left.assertIsDisplayed().assertIsEnabled().performClick()
            row(R.string.event_shelf_option).assertIsDisplayed().performClick()
            open(Page.LauncherLayout)
            layout.assertIsDisplayed().assertIsEnabled().assertIsOff().performClick()
            layout.assertIsOn()
            open(Page.SettingsPermissions)
            monitor.assertIsDisplayed().assertIsEnabled().assertIsOff().performClick()
            monitor.assertIsOn()
            open(Page.LauncherLayout)
            layout.assertIsEnabled().assertIsOn()
            rule.runOnIdle {
                assertEquals(3, reads.size)
                access.value = access.value.copy(root = RootState.Denied)
            }
            layout.assertIsNotEnabled().performTouchInput { click() }
            open(Page.LauncherPages)
            left.assertIsNotEnabled().performTouchInput { click() }
            open(Page.SettingsPermissions)
            monitor.assertIsNotEnabled().performTouchInput { click() }
            rule.runOnIdle {
                assertEquals(listOf("left=Shelf", "layout=true", "monitor=true"), writes)
            }
        }
    }
}
