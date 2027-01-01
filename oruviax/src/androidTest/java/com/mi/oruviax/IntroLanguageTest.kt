package com.mi.oruviax

import android.app.LocaleManager
import android.content.res.Configuration
import android.os.LocaleList
import android.view.ViewGroup
import androidx.activity.BackEventCompat
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.ui.AGREEMENT_UPDATED_AT
import com.mi.oruviax.ui.AppLanguage
import com.mi.oruviax.ui.AppearanceStore
import com.mi.oruviax.ui.intro.IntroActivity
import com.mi.oruviax.ui.intro.IntroView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IntroLanguageTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val locales = requireNotNull(context.getSystemService(LocaleManager::class.java))

    private fun IntroActivity.scene() = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as IntroView

    @Test fun setupPagesShareAReversibleProgressLineAndNeverRecordReplayAsConsent() {
        val welcome = context.getSharedPreferences("welcome", 0)
        val before = welcome.all
        val appearance = AppearanceStore(context.getSharedPreferences("appearance", 0)).read()
        val iconsTitle = if (appearance.supportsFeatureBackground) R.string.intro_icons_title else R.string.intro_icon_only_title
        ActivityScenario.launch<IntroActivity>(IntroActivity.replay(context)).use { scenario ->
            lateinit var host: IntroActivity
            scenario.onActivity {
                host = it
                it.scene().performClick()
            }
            fun ready() {
                rule.waitUntil(5000) { rule.runOnUiThread {
                    val button = host.scene().getChildAt(1)
                    button.isShown && button.isEnabled && host.scene().alpha == 1f
                } }
            }
            fun page(title: Int, expected: Float, locked: Boolean = false) {
                if (locked) {
                    rule.waitUntil(5000) {
                        rule.onAllNodes(hasTestTag("introAgreementAccept") and isEnabled())
                            .fetchSemanticsNodes().isNotEmpty()
                    }
                    scenario.onActivity {
                        val button = it.scene().getChildAt(1)
                        check(!button.isEnabled && !button.isClickable)
                    }
                } else ready()
                rule.onNodeWithText(host.getString(title)).assertIsDisplayed()
                val info = rule.onNodeWithTag("introProgress").fetchSemanticsNode()
                    .config[SemanticsProperties.ProgressBarRangeInfo]
                assertEquals(expected, info.current, .001f)
                scenario.onActivity {
                    val label = when (expected) {
                        1f -> R.string.intro_finish
                        7f / 8 -> R.string.intro_transfer_skip
                        else -> R.string.intro_next
                    }
                    assertEquals(it.getString(label), it.scene().getChildAt(1).contentDescription)
                }
            }
            fun next() = scenario.onActivity {
                val button = it.scene().getChildAt(1)
                button.performClick()
                if (!button.isEnabled) button.performClick()
            }
            ready()
            next()
            page(R.string.intro_language_title, 1f / 8)
            next()
            page(R.string.intro_appearance_title, 2f / 8)
            rule.onNodeWithText("Oruvia UI").assertIsDisplayed().assertIsEnabled()
            rule.onNodeWithText("COUI 17").assertIsDisplayed()
            rule.onNodeWithText("MD3E").assertIsDisplayed()
            next()
            page(R.string.theme_colors, 3f / 8)
            next()
            page(iconsTitle, 4f / 8)
            next()
            page(R.string.intro_navigation_title, 5f / 8)
            next()
            page(R.string.about_agreements, 6f / 8, locked = true)
            val consent = rule.onNodeWithTag("introAgreementAccept")
            consent.assertIsOff().assertIsNotDisplayed()
            next() // Even a direct View.performClick must not skip the unchecked row.
            rule.onNodeWithTag("introRoot").assertDoesNotExist()
            rule.onNodeWithTag("projectAgreement").assertIsDisplayed()
            rule.onNodeWithText(host.getString(R.string.agreement_updated, AGREEMENT_UPDATED_AT)).assertIsDisplayed()
            rule.onNodeWithText(host.getString(R.string.agreement_lead)).assertIsDisplayed()
            rule.onNodeWithText(host.getString(R.string.agreement_rights)).performScrollTo().assertIsDisplayed()
            rule.onNodeWithText("MiToverG · GitHub @MiToverG422").performScrollTo().assertIsDisplayed()
            rule.onNodeWithText(host.getString(R.string.agreement_license)).performScrollTo().assertIsDisplayed()
            consent.performScrollTo().assertIsDisplayed().assertIsOff()
            host.accessShot("agreement-locked")
            rule.onNodeWithText(host.getString(R.string.agreement_accept)).performClick()
            consent.assertIsOn()
            ready()
            scenario.recreate()
            scenario.onActivity { host = it }
            page(R.string.about_agreements, 6f / 8)
            consent.assertIsOn().assertIsDisplayed()
            host.accessShot("agreement-checked")
            consent.performClick().assertIsOff()
            page(R.string.about_agreements, 6f / 8, locked = true)
            scenario.onActivity {
                val back = it.onBackPressedDispatcher
                back.dispatchOnBackStarted(BackEventCompat(0f, 600f, 0f, 0))
                back.dispatchOnBackProgressed(BackEventCompat(340f, 600f, .52f, 0))
                back.dispatchOnBackCancelled()
            }
            page(R.string.about_agreements, 6f / 8, locked = true)
            consent.assertIsOff().performClick().assertIsOn()
            ready()
            next()
            page(R.string.intro_transfer_title, 7f / 8)
            rule.onNodeWithTag("introTransferChoose").assertIsDisplayed().assertIsNotEnabled()
            rule.onNodeWithText(host.getString(R.string.intro_transfer_preview)).assertIsDisplayed()
            rule.onNodeWithTag("introRoot").assertDoesNotExist()
            scenario.onActivity {
                val back = it.onBackPressedDispatcher
                back.dispatchOnBackStarted(BackEventCompat(0f, 600f, 0f, 0))
                back.dispatchOnBackProgressed(BackEventCompat(340f, 600f, .6f, 0))
                back.dispatchOnBackCancelled()
            }
            page(R.string.intro_transfer_title, 7f / 8)
            scenario.recreate()
            scenario.onActivity { host = it }
            page(R.string.intro_transfer_title, 7f / 8)
            rule.onNodeWithTag("introTransferChoose").assertIsNotEnabled()
            host.accessShot("setup-import")
            next()
            page(R.string.intro_permissions_title, 1f)
            rule.onNodeWithText(host.getString(R.string.intro_root_title)).assertIsDisplayed()
            rule.onNodeWithText(host.getString(R.string.intro_lsp_title)).assertIsDisplayed()
            rule.waitForIdle()
            host.accessShot("setup")
            rule.onNodeWithTag("introRoot").performClick()
            rule.onNodeWithText(host.getString(R.string.access_verify)).assertIsDisplayed()
            host.accessShot("root")
            rule.onNodeWithText(host.getString(R.string.cancel)).performClick()
            rule.onNodeWithTag("introFramework").performClick()
            rule.onNodeWithText(host.getString(R.string.access_refresh)).performClick()
            rule.onNodeWithText(host.getString(R.string.access_root_unchecked)).assertIsDisplayed()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            page(R.string.intro_transfer_title, 7f / 8)
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            page(R.string.about_agreements, 6f / 8)
            consent.assertIsOn().assertIsDisplayed()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            page(R.string.intro_navigation_title, 5f / 8)
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            page(iconsTitle, 4f / 8)
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            page(R.string.theme_colors, 3f / 8)
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            page(R.string.intro_appearance_title, 2f / 8)
            next()
            page(R.string.theme_colors, 3f / 8)
            next()
            page(iconsTitle, 4f / 8)
            next()
            page(R.string.intro_navigation_title, 5f / 8)
            next()
            page(R.string.about_agreements, 6f / 8)
            next()
            page(R.string.intro_transfer_title, 7f / 8)
            next()
            page(R.string.intro_permissions_title, 1f)
            scenario.onActivity { it.scene().getChildAt(1).performClick() }
            rule.waitUntil(5000) { scenario.state == Lifecycle.State.DESTROYED }
        }
        assertEquals(before, welcome.all)
    }

    @Test fun replayAppliesImmediatelyAndTracksAndroidWithoutRestartingTheFilm() {
        val original = locales.applicationLocales
        val pending = IntroActivity.pending(context)
        try {
            ActivityScenario.launch<IntroActivity>(IntroActivity.replay(context)).use { scenario ->
                lateinit var initial: IntroActivity
                scenario.onActivity {
                    initial = it
                    it.scene().performClick()
                }
                rule.waitUntil(5000) { rule.runOnUiThread {
                    val button = initial.scene().getChildAt(1)
                    button.isShown && button.isEnabled && initial.scene().alpha == 1f
                } }
                scenario.onActivity { it.scene().getChildAt(1).performClick() }
                rule.waitUntil(5000) { rule.runOnUiThread {
                    initial.scene().language.isShown && initial.scene().getChildAt(1).isEnabled
                } }

                fun checkChoice(choice: AppLanguage) {
                    val expected = if (choice == AppLanguage.System) locales.systemLocales
                        else LocaleList.forLanguageTags(choice.tag)
                    val copy = context.createConfigurationContext(Configuration().apply { setLocales(expected) })
                    val next = copy.getString(R.string.intro_next)
                    rule.waitUntil(5000) {
                        locales.applicationLocales.toLanguageTags() == choice.tag &&
                            rule.runOnUiThread { initial.scene().getChildAt(1).contentDescription == next }
                    }
                    rule.onNodeWithText(copy.getString(R.string.intro_language_title)).assertIsDisplayed()
                    rule.onNodeWithText(choice.nativeName.ifEmpty { copy.getString(R.string.language_system) })
                        .assertIsSelected()
                    scenario.onActivity { assertSame(initial, it) }
                }

                for (choice in AppLanguage.entries.drop(1)) {
                    rule.onNodeWithText(choice.nativeName).performClick()
                    checkChoice(choice)
                }
                locales.applicationLocales = LocaleList.forLanguageTags("en")
                checkChoice(AppLanguage.English)
                scenario.recreate()
                scenario.onActivity { initial = it }
                checkChoice(AppLanguage.English)
                rule.onNodeWithText("Follow system").performClick()
                checkChoice(AppLanguage.System)
                scenario.onActivity { it.scene().getChildAt(1).performClick() }
            }
            assertEquals(LocaleList.getEmptyLocaleList(), locales.applicationLocales)
            assertEquals(pending, IntroActivity.pending(context))
        } finally {
            locales.applicationLocales = original
            rule.waitUntil(5000) { locales.applicationLocales == original }
        }
    }
}
