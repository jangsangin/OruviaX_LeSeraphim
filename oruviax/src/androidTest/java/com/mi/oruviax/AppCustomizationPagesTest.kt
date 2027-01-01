package com.mi.oruviax

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mi.oruviax.scopes.*
import com.mi.oruviax.ui.*
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real screens, isolated switches, synthetic cards. Never launch Wallet or edit the user's preferences. */
@RunWith(AndroidJUnit4::class)
class AppCustomizationPagesTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val style = mutableStateOf(UiStyle.COUI)
    private val feature = mutableStateOf(ONextBoxFeature.Keyboard)
    private val settings = mutableStateOf(AppSettingsState(connected = true, loaded = true,
        packages = setOf(Hosts.Browser, Hosts.Wallet, Hosts.Keyboard)))
    private val cards = mutableStateOf(emptyList<Pair<String, String>>())

    private fun render() {
        rule.runOnUiThread {
            val store = AppSettingsStore(rule.activity.applicationContext)
            rule.activity.setContent {
                val variant = style.value
                val kit = variant.kit
                CompositionLocalProvider(LocalAppearance provides Appearance(style = variant)) {
                    kit.Theme(dark = variant != UiStyle.MD3E, accent = Accent.Default) {
                        CompositionLocalProvider(LocalPalette provides kit.palette) {
                            key(variant, feature.value) {
                                ScopedAppContent(kit, feature.value, {}, null, {}, settings.value, store,
                                    change = { option, value ->
                                        val state = settings.value
                                        settings.value = state.copy(options = state.options.change(option, value))
                                    }) { WalletCardContent(kit, settings.value, store, cards.value) }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun row(title: Int) = rule.onNodeWithText(rule.activity.getString(title))

    @Test fun switchesAndSliderControlsAcrossAllThreeStyles() {
        render()
        for (variant in UiStyle.entries) for (scope in listOf(
            ONextBoxFeature.Browser, ONextBoxFeature.Wallet, ONextBoxFeature.Keyboard,
        )) {
            rule.runOnIdle {
                style.value = variant
                feature.value = scope
                settings.value = settings.value.copy(options = Options())
            }
            rule.waitForIdle()
            val rows = featureOptionTitles().getValue(scope.title)
            for ((_, title) in rows) row(title).assertExists()
            val interactive = if (scope == ONextBoxFeature.Keyboard) rows.filter { it.first in keyboardSliders }
                else listOf(rows.first(), rows.last())
            for ((switch, title) in interactive) {
                row(title).performScrollTo().performClick()
                rule.runOnIdle { assertTrue("$variant $switch", settings.value.options.on(switch)) }
                if (switch in keyboardSliders) {
                    rule.onNodeWithTag("launcherSlider-$title", true).performScrollTo().assertIsDisplayed()
                    row(title).performScrollTo().performClick()
                    rule.waitForIdle()
                    rule.onNodeWithTag("launcherSlider-$title", true).assertDoesNotExist()
                }
            }
        }
    }

    @Test fun animatedSliderMovesFollowingRowAndCommitsOnlyItsOwnValue() {
        render()
        val header = R.string.keyboard_blur_radius_title
        fun next() = row(R.string.keyboard_blur_opacity_title).getUnclippedBoundsInRoot().top.value
        for (variant in UiStyle.entries) {
            rule.runOnIdle {
                style.value = variant
                settings.value = settings.value.copy(options = Options())
            }
            rule.waitForIdle()
            row(header).performScrollTo()
            rule.mainClock.autoAdvance = false
            try {
                val start = next()
                row(header).performClick()
                rule.mainClock.advanceTimeBy(96)
                val opening = next()
                rule.mainClock.advanceTimeBy(800)
                val end = next()
                assertTrue("$variant $start $opening $end", start < opening && opening < end)
                row(header).performClick()
                rule.mainClock.advanceTimeBy(96)
                val closing = next()
                assertTrue("$variant $start $closing $end", start < closing && closing < end)
                rule.mainClock.advanceTimeBy(800)
                assertEquals(start, next(), 1f)
            } finally { rule.mainClock.autoAdvance = true }
            row(header).performScrollTo().performClick()
            rule.onNodeWithTag("launcherSlider-$header", true).performScrollTo().performTouchInput {
                swipe(center, centerRight - androidx.compose.ui.geometry.Offset(24f, 0f), 360)
            }
            rule.runOnIdle {
                val options = settings.value.options
                assertTrue("$variant slider", options[Option.KeyboardBlurRadiusValue] > 150)
                assertEquals(14, options[Option.KeyboardBlurOpacityValue])
            }
        }
    }

    @Test fun walletSelectionCropAndCancelStayWithOneCard() {
        feature.value = ONextBoxFeature.Wallet
        val context = rule.activity.applicationContext
        val temp = File.createTempFile("ota-", ".image", context.cacheDir)
        val bitmap = Bitmap.createBitmap(320, 190, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xff5588dd.toInt())
        temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val art = WalletArtwork.store(context, temp, OtaCrop())
        val id = "b".repeat(64)
        val key = WalletArtwork.key(id)
        try {
            assertFalse(OtaArtwork.file(context, art.id).exists())
            render()
            for (variant in UiStyle.entries) {
                rule.runOnIdle {
                    style.value = variant
                    cards.value = emptyList()
                    settings.value = settings.value.copy(cardArt = mapOf(key to art))
                }
                row(R.string.wallet_open_cards).assertExists()
                rule.runOnIdle { cards.value = listOf(id to "Sample B") }
                row(R.string.wallet_choose).assertExists()
                rule.runOnIdle { cards.value = listOf("a".repeat(64) to "Sample A", id to "Sample B") }
                row(R.string.ota_art_crop).performScrollTo().performClick()
                val cancel = context.getString(android.R.string.cancel)
                rule.waitUntil(5000) { rule.onAllNodesWithText(cancel).fetchSemanticsNodes().isNotEmpty() }
                rule.onNodeWithText(cancel).performClick()
                rule.waitForIdle()
                assertEquals(art, settings.value.cardArt[key])
                assertTrue(WalletArtwork.file(context, art.id).isFile)
                row(R.string.wallet_select_card).performScrollTo().performClick()
                rule.onNodeWithText("Sample A").performClick()
                rule.waitForIdle()
                row(R.string.ota_art_crop).assertDoesNotExist()
                row(R.string.ota_art_restore).assertDoesNotExist()
            }
        } finally {
            WalletArtwork.file(context, art.id).delete()
            temp.delete()
        }
    }

    @Test fun scopedSearchFindsActionsByAlias() {
        val index = SmartSearchIndex(rule.activity)
        for ((query, title) in listOf(
            "web ads" to R.string.browser_web_adblock_title,
            "search engines" to R.string.browser_pure_search_title,
            "刷卡自动开关" to R.string.wallet_nfc,
            "wallet artwork" to R.string.wallet_art,
            "key font scale" to R.string.keyboard_key_font_scale_title,
            "键盘模糊半径" to R.string.keyboard_blur_radius_title,
        )) assertTrue(query, index.search(query).any { it.title == title })
    }
}
