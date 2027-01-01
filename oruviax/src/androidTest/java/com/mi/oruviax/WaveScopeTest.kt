package com.mi.oruviax

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mi.oruviax.ui.*
import com.mi.oruviax.ui.navigation.Page
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Render every page without toggling options or issuing framework commands. */
@RunWith(AndroidJUnit4::class)
class WaveScopeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val pages = listOf(
        ONextBoxFeature.SecurityPermission to R.string.feature_permission_disable_malicious_title,
        ONextBoxFeature.GameAssistant to R.string.game_assistant_root_title,
        ONextBoxFeature.Wallpapers to R.string.feature_wallpapers_red_one_entry_title,
        ONextBoxFeature.MobileNetwork to R.string.feature_mobile_network_hide_high_data_sim_card_title,
        ONextBoxFeature.EngineerMode to R.string.engineer_spoof_keys,
        ONextBoxFeature.Pictorial to R.string.pictorial_keep_clock_title,
        ONextBoxFeature.AndroidSystem to R.string.feature_settings_gms_region_bypass_title,
        ONextBoxFeature.QuickAppServices to R.string.feature_express_no_mini_program_title,
        ONextBoxFeature.Translation to R.string.translation_allow_restricted_pages_title,
        ONextBoxFeature.FileManager to R.string.feature_file_manager_native_picker_title,
        ONextBoxFeature.Esim to R.string.feature_group_esim_diagnostics,
    )

    private fun text(id: Int) = rule.onNodeWithText(rule.activity.getString(id), useUnmergedTree = true)

    private fun checkPages(style: UiStyle) {
        val feature = mutableStateOf(pages.first().first)
        val subpage = mutableStateOf<Page?>(null)
        rule.runOnUiThread {
            rule.activity.setContent {
                val kit = style.kit
                CompositionLocalProvider(LocalAppearance provides Appearance(style = style)) {
                    kit.Theme(dark = style == UiStyle.COUI, accent = Accent.Default) {
                        CompositionLocalProvider(LocalPalette provides kit.palette) {
                            key(feature.value, subpage.value) {
                                when (subpage.value) {
                                    Page.EsimDiagnostics -> EsimDiagnosticsPage(kit) { subpage.value = null }
                                    else -> ScopedAppPage(kit, feature.value, {}) {
                                        if (it == Page.EsimDiagnostics) subpage.value = it
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        for ((page, title) in pages) {
            rule.runOnIdle {
                subpage.value = null
                feature.value = page
            }
            rule.onNodeWithTag("featurePreview-${page.name}", true).assertIsDisplayed()
            if (page == ONextBoxFeature.SecurityPermission) {
                rule.onNodeWithTag("launcherRestart").assertIsDisplayed()
            }
            text(title).performScrollTo().assertIsDisplayed()
            if (page == ONextBoxFeature.AndroidSystem) {
                text(R.string.side_key_group).assertDoesNotExist()
                text(R.string.side_key_title).assertDoesNotExist()
            }
        }
        text(R.string.feature_group_esim_diagnostics).performClick()
        text(R.string.feature_esim_diagnostics_refresh_title).performScrollTo().assertIsDisplayed()
    }

    @Test fun coui() = checkPages(UiStyle.COUI)
    @Test fun oruvia() = checkPages(UiStyle.ORUVIA)
    @Test fun material() = checkPages(UiStyle.MD3E)
}
