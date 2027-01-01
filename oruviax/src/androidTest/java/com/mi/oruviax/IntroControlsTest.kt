package com.mi.oruviax

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mi.couiopen17.CouiOpen17Theme
import com.mi.oruviax.ui.coui.OruviaKit
import com.mi.oruviax.ui.Appearance
import com.mi.oruviax.ui.AppLanguage
import com.mi.oruviax.ui.Mode
import com.mi.oruviax.ui.UiStyle
import com.mi.oruviax.ui.intro.IntroPages
import com.mi.oruviax.ui.intro.IntroStep
import com.mi.oruviax.ui.intro.IntroTransferState
import com.mi.oruviax.ui.intro.ImportPhase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IntroControlsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun everySkinShowsAValidatedCountAndLetsTheUserAbandonTheImport() {
        val sample = mutableStateOf(Appearance(style = UiStyle.ORUVIA))
        val file = mutableStateOf(IntroTransferState())
        rule.runOnUiThread {
            rule.activity.setContent {
                IntroPages(AppLanguage.System, sample.value, { IntroStep.Transfer.position }, true,
                    {}, { sample.value.copy(style = it) }, {}, {}, { _, _ -> }, true, {}, file.value,
                    { file.value = IntroTransferState(ImportPhase.Ready, 12) }, { file.value = IntroTransferState() })
            }
        }
        for (style in listOf(UiStyle.ORUVIA, UiStyle.COUI, UiStyle.MD3E)) {
            rule.runOnIdle { sample.value = sample.value.copy(style = style) }
            rule.onNodeWithTag("introTransferChoose").assertIsEnabled().performClick()
            rule.onNodeWithText(rule.activity.getString(R.string.intro_transfer_ready, 12)).assertIsDisplayed()
            rule.onNodeWithTag("introTransferCancel").performScrollTo().performClick()
            rule.onNodeWithTag("introTransferCancel").assertDoesNotExist()
            rule.runOnIdle { file.value = IntroTransferState(ImportPhase.Invalid) }
            rule.onNodeWithText(rule.activity.getString(R.string.intro_transfer_invalid)).assertIsDisplayed()
            rule.runOnIdle { file.value = IntroTransferState() }
        }
    }

    @Test fun iconStepOnlyOffersAndPreviewsTheBackgroundOnCoui() {
        val settings = mutableStateOf(Appearance())
        rule.runOnUiThread {
            rule.activity.setContent {
                IntroPages(AppLanguage.System, settings.value, { 4f }, true,
                    {}, { settings.value.copy(style = it) }, { settings.value = it }, {},
                    { _, _ -> }, agreementAccepted = false, onAgreementChange = {})
            }
        }
        fun text(id: Int) = rule.onNodeWithText(rule.activity.getString(id))
        for (style in listOf(UiStyle.COUI, UiStyle.ORUVIA, UiStyle.MD3E, UiStyle.COUI)) {
            rule.runOnIdle { settings.value = settings.value.copy(style = style) }
            text(R.string.classic_icon_style).assertExists()
            val effect = rule.onNodeWithTag("featureFlowBackground", useUnmergedTree = true)
            if (style == UiStyle.COUI) {
                text(R.string.intro_icons_title).assertIsDisplayed()
                text(R.string.feature_background).assertExists()
                effect.assertExists()
            } else {
                text(R.string.intro_icon_only_title).assertIsDisplayed()
                text(R.string.intro_icon_only_summary).assertExists()
                text(R.string.feature_background).assertDoesNotExist()
                effect.assertDoesNotExist()
            }
        }
    }

    @Test fun skinAndModeChangeInPlaceAndBackDoesNotDimCorners() {
        val settings = mutableStateOf(Appearance(style = UiStyle.ORUVIA, mode = Mode.Light))
        val position = mutableStateOf(2f)
        var buttonText = 0
        rule.runOnUiThread {
            rule.activity.setContent {
                IntroPages(AppLanguage.System, settings.value, { position.value }, position.value == 2f,
                    {}, { Appearance(style = it, mode = settings.value.mode) }, { settings.value = it }, {},
                    { _, ink -> buttonText = ink }, agreementAccepted = false, onAgreementChange = {})
            }
        }
        val corners = rule.onNodeWithText(rule.activity.getString(R.string.smoother_corners))
        fun choose(label: String) {
            rule.onNodeWithText(label).performScrollTo().performClick()
            rule.waitForIdle()
            rule.onNodeWithText(label).assertIsSelected()
        }
        fun checkSectionLabels() {
            fun bounds(id: Int) = rule.onNodeWithText(rule.activity.getString(id)).fetchSemanticsNode().boundsInRoot
            val styleLabel = bounds(R.string.ui_style)
            val modeLabel = bounds(R.string.theme_mode)
            assertEquals(styleLabel.left, modeLabel.left, 1f)
            check(modeLabel.bottom < bounds(R.string.system).top) { "Theme mode heading overlaps the card" }
        }
        checkSectionLabels()
        choose(rule.activity.getString(R.string.dark))
        rule.runOnIdle { assertEquals(Mode.Dark, settings.value.mode) }
        rule.runOnIdle { assertEquals(android.graphics.Color.WHITE, buttonText) }
        choose("MD3E")
        rule.runOnIdle { assertEquals(android.graphics.Color.WHITE, buttonText) }
        corners.assertDoesNotExist()
        checkSectionLabels()
        choose("COUI 17")
        choose(rule.activity.getString(R.string.light))
        for (style in listOf("COUI 17", "Oruvia UI")) {
            choose(style)
            checkSectionLabels()
            corners.assertIsDisplayed().assertIsEnabled()
            rule.runOnIdle { position.value = 1.85f }
            corners.assertIsEnabled()
            rule.runOnIdle { position.value = 2f }
            corners.assertIsEnabled()
        }
        rule.runOnIdle {
            assertEquals(Mode.Light, settings.value.mode)
            assertEquals(android.graphics.Color.WHITE, buttonText)
            position.value = 3f
        }
        rule.onNodeWithText(rule.activity.getString(R.string.intro_monet)).assertDoesNotExist()
        rule.onNodeWithTag("introSignalSlider").assertIsDisplayed()
    }

    @Test fun switchHasOneActionForRowThumbAndDrag() {
        val checked = mutableStateOf(false)
        val enabled = mutableStateOf(true)
        val changes = mutableListOf<Boolean>()
        rule.runOnUiThread {
            rule.activity.setContent {
                CouiOpen17Theme(dark = true) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        OruviaKit.SwitchItem("Switch", checked.value, enabled = enabled.value) {
                            changes.add(it)
                            checked.value = it
                        }
                    }
                }
            }
        }
        rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch),
            useUnmergedTree = true).assertCountEquals(1)
        val row = rule.onNodeWithText("Switch")
        row.assertIsOff().performTouchInput { click(center) }
        row.assertIsOn().performTouchInput { click(Offset(width - 30.dp.toPx(), centerY)) }
        row.assertIsOff().performTouchInput {
            swipe(Offset(width - 54.dp.toPx(), centerY), Offset(width - 30.dp.toPx(), centerY), 240)
        }
        row.assertIsOn().performTouchInput {
            down(Offset(width - 30.dp.toPx(), centerY))
            moveTo(Offset(width - 54.dp.toPx(), centerY))
            cancel()
        }
        row.assertIsOn().performClick()
        rule.runOnIdle { enabled.value = false }
        row.assertIsNotEnabled().assertIsOff().performTouchInput { click(center) }
        rule.runOnIdle { assertEquals(listOf(true, false, true, false), changes) }
    }
}
