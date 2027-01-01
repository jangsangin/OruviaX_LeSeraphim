package com.mi.oruviax

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mi.oruviax.scopes.AppSettingsState
import com.mi.oruviax.scopes.Target
import com.mi.oruviax.ui.*
import com.mi.oruviax.ui.navigation.Page
import com.mi.oruviax.ui.systemui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Use the real Activity and theme implementations with an isolated in-memory writer.
 * Tests never change emergency access, call the dialer or touch the real PIN screen.
 */
@RunWith(AndroidJUnit4::class)
class SystemUiPagesTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val style = mutableStateOf(UiStyle.COUI)
    private val page = mutableStateOf(Page.PreviewSystemUi)
    private val state = mutableStateOf(AppSettingsState(loaded = true, connected = true,
        packages = Target.entries.flatMap { it.names.toList() }.toSet()))

    private fun render() {
        rule.runOnUiThread {
            rule.activity.setContent {
                val variant = style.value
                val kit = variant.kit
                CompositionLocalProvider(LocalAppearance provides Appearance(style = variant)) {
                    kit.Theme(dark = variant != UiStyle.MD3E, accent = Accent.Default) {
                        CompositionLocalProvider(LocalPalette provides kit.palette) {
                            key(variant, page.value) {
                                SystemUiContent(kit, page.value, { page.value = it }, {}, state.value) { item, value ->
                                    val before = state.value
                                    state.value = before.copy(systemUi = before.systemUi + checkNotNull(systemUiEdits(item, value)))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    private fun text(id: Int) = rule.activity.getString(id)
    private fun tap(id: Int) = rule.onNodeWithText(text(id)).performScrollTo().performClick()

    @Test fun clockOptionsMoveTheFollowingRowInBothDirections() {
        page.value = Page.SuClock
        render()
        fun position(id: Int) = rule.onNodeWithText(text(id)).getUnclippedBoundsInRoot().top.value
        val header = R.string.su_clock_period_title
        val next = R.string.su_clock_compact_spacing
        for (variant in UiStyle.entries) {
            rule.runOnIdle { style.value = variant }
            rule.waitForIdle()
            val top = position(header)
            val start = position(next)
            rule.mainClock.autoAdvance = false
            try {
                rule.onNodeWithText(text(header)).performClick()
                rule.mainClock.advanceTimeBy(96)
                val opening = position(next)
                rule.mainClock.advanceTimeBy(800)
                val end = position(next)
                assertTrue("$variant open: $start $opening $end", start < opening && opening < end)
                assertEquals(top, position(header), 1f)
                rule.onNodeWithText(text(header)).performClick()
                rule.mainClock.advanceTimeBy(96)
                val closing = position(next)
                assertTrue("$variant close: $end $closing $start", start < closing && closing < end)
                rule.mainClock.advanceTimeBy(800)
                assertEquals(start, position(next), 1f)
                rule.onNodeWithText(text(R.string.su_clock_period_small)).assertDoesNotExist()
            } finally {
                rule.mainClock.autoAdvance = true
            }
        }
    }

    @Test fun nestedOptionsAndEditorDismissalFollowTheSelectedBranch() {
        page.value = Page.SuStatusBarNetwork
        render()
        for (variant in UiStyle.entries) {
            rule.runOnIdle {
                style.value = variant
                state.value = state.value.copy(systemUi = mapOf(
                    "systemui_custom_carrier_name_enabled" to true,
                    "systemui_large_network_type" to true,
                    "systemui_large_network_type_system_font" to true,
                ))
            }
            val carrier = R.string.su_carrier_name_sim1
            tap(carrier)
            rule.onNode(hasSetTextAction()).performTextReplacement("Test")
            rule.onNodeWithText(text(R.string.confirm)).performClick()
            rule.waitUntil(2500) { state.value.systemUi["systemui_custom_carrier_name_sim1"] == "Test" }
            tap(carrier)
            rule.onNode(hasSetTextAction()).performTextReplacement("Discard")
            rule.onNodeWithText(text(R.string.cancel)).performClick()
            rule.waitUntil(2500) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
            rule.runOnIdle { assertEquals("Test", state.value.systemUi["systemui_custom_carrier_name_sim1"]) }
            val artwork = R.string.su_feature_large_network_artwork_title
            val bold = text(R.string.su_feature_large_network_bold_title)
            val lte = text(R.string.su_feature_large_network_lte_title)
            rule.onNodeWithText(bold).assertExists()
            tap(artwork)
            rule.onNodeWithText(lte).assertExists()
            rule.onNodeWithText(bold).assertDoesNotExist()
            tap(artwork)
            rule.onNodeWithText(bold).assertExists()
            rule.onNodeWithText(lte).assertDoesNotExist()
        }
    }

    private fun buttonCenters(accept: String): List<androidx.compose.ui.geometry.Offset> {
        val cancel = rule.onNodeWithText(text(R.string.cancel)).fetchSemanticsNode().boundsInRoot
        val confirm = rule.onNodeWithText(accept, substring = true).fetchSemanticsNode().boundsInRoot
        assertTrue("Confirmation must stay above cancel: $confirm, $cancel", confirm.bottom <= cancel.top)
        assertEquals(cancel.center.x, confirm.center.x, 2f)
        return listOf(cancel.center, confirm.center)
    }

    @Test fun everySectionAndNestedRowRendersInAllStyles() {
        render()
        val enabled = UiCatalog.fields.filterValues { it.kind == UiKind.Toggle }.mapValues { true }
        for (variant in UiStyle.entries) {
            rule.runOnIdle {
                style.value = variant
                state.value = state.value.copy(systemUi = enabled)
                page.value = Page.PreviewSystemUi
            }
            rule.onNodeWithTag("featurePreview-SystemUi", true).assertExists()
            rule.onNodeWithTag("systemUiItem-LockScreen", true).performScrollTo().performClick()
            rule.onNodeWithTag("systemUi-LockScreen", true).assertExists()
            for (section in UiCatalog.sections.values.filter { it.id != ROOT }) {
                rule.runOnIdle { page.value = Page.valueOf("Su" + section.id) }
                rule.onNodeWithTag("systemUi-" + section.id, true).assertExists()
                for (row in section.rows(enabled).flatMap { it.items }) {
                    val name = if (row.titleArg == null) text(row.title) else rule.activity.getString(row.title, row.titleArg)
                    if (row.key.startsWith("systemui_aosp_charging_") && android.os.Build.VERSION.SDK_INT < 37) continue
                    rule.onAllNodesWithText(name, useUnmergedTree = true).assertAny(isEnabled())
                }
            }
        }
    }

    @Test fun bothWarningsRequireFullDelayAndExplicitConsent() {
        page.value = Page.SuLockScreen
        render()
        val accept = text(R.string.su_warning_confirm)
        for (variant in UiStyle.entries) {
            rule.runOnIdle {
                style.value = variant
                state.value = state.value.copy(systemUi = emptyMap())
            }
            tap(R.string.su_keyguard_hide_emergency_title)
            rule.onNodeWithText(text(R.string.su_warning_title)).assertExists()
            rule.onNodeWithText(accept, substring = true).assertIsNotEnabled()
            rule.onNodeWithText(text(R.string.cancel)).performClick()
            rule.runOnIdle { assertTrue(state.value.systemUi.isEmpty()) }
            rule.waitUntil(2500) { rule.onAllNodesWithText(accept, substring = true).fetchSemanticsNodes().isEmpty() }
            for (main in listOf(true, false)) {
                val start = android.os.SystemClock.elapsedRealtime()
                tap(if (main) R.string.su_keyguard_hide_emergency_title else R.string.su_emergency_keep_touch)
                rule.onNodeWithText(accept, substring = true).assertIsNotEnabled()
                rule.waitForIdle()
                val before = buttonCenters(accept)
                rule.waitUntil(8500) { rule.onAllNodesWithText(accept).fetchSemanticsNodes().isNotEmpty() }
                assertTrue(android.os.SystemClock.elapsedRealtime() - start >= 4950)
                rule.waitForIdle()
                val after = buttonCenters(accept)
                before.zip(after).forEach { (a, b) ->
                    assertEquals(a.x, b.x, 2f)
                    assertEquals(a.y, b.y, 2f)
                }
                rule.runOnIdle {
                    if (main) assertTrue(state.value.systemUi.isEmpty()) else assertEquals(true, state.value.systemUi[KEEP_TOUCH])
                }
                rule.onNodeWithText(accept).assertIsEnabled().performClick()
                rule.waitUntil(2500) { rule.onAllNodesWithText(accept, substring = true).fetchSemanticsNodes().isEmpty() }
                rule.runOnIdle {
                    assertEquals(true, state.value.systemUi[HIDE_EMERGENCY])
                    assertEquals(main, state.value.systemUi[KEEP_TOUCH])
                }
            }
            tap(R.string.su_keyguard_hide_emergency_title)
            rule.runOnIdle { assertEquals(false, state.value.systemUi[HIDE_EMERGENCY]) }
        }
    }
}
