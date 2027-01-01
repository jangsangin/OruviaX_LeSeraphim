package com.mi.oruviax

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.launcher.layout.LayoutSymbols
import com.mi.oruviax.scopes.Hosts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Read only. Verify the installed OEM menu and policy without changing any display settings. */
@RunWith(AndroidJUnit4::class)
class SettingsRefreshBindingsTest {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun LayoutSymbols.expect(owner: String, method: String, result: String, vararg params: String) {
        val matches = dex.findMethod {
            matcher { declaredClass = owner; name = method; returnType = result; paramTypes(params.toList()) }
        }
        assertEquals("$owner.$method", 1, matches.size)
    }

    private fun LayoutSymbols.expectAny(owner: String, method: String) {
        val matches = dex.findMethod {
            matcher { declaredClass = owner; name = method }
        }
        assertTrue("$owner.$method", matches.isNotEmpty())
    }

    @Test fun nativeMenu() {
        val info = runCatching { app.packageManager.getPackageInfo(Hosts.Settings, 0) }.getOrNull()
        assumeTrue(Build.MODEL == "PYB110" && info?.versionName == "17.0.0")
        LayoutSymbols(app.classLoader, checkNotNull(info?.applicationInfo).sourceDir).use {
            val video = "com.oplus.settings.utils.Iris5SwitchAndTemperatureControlObserver"
            it.expect(video, "isPowerTemperatureControlVideosr", "boolean", "android.content.Context")
            it.expect(video, "isPowerTemperatureControlOsie", "boolean", "android.content.Context")
            assertTrue(
                "VideoColorBoostGetPreference",
                it.dex.findClass { matcher { className = "com.oplus.settings.appfunctions.VideoColorBoostGetPreference" } }.isNotEmpty(),
            )
            val riskHelper = "com.oplus.settings.applications.specialaccess.SpecialPermRiskConfirmHelper"
            val riskContent = "$riskHelper\$Content"
            it.expect(
                riskHelper, "show", "boolean",
                "androidx.fragment.app.Fragment", "androidx.preference.TwoStatePreference",
                "boolean", riskContent, "java.lang.Runnable",
            )
            it.expect(
                riskHelper, "show", "boolean",
                "androidx.fragment.app.Fragment", "java.util.function.Consumer",
                "boolean", riskContent, "java.lang.Runnable",
            )
            it.expectAny("com.oplus.settings.adaptor.ManageExternalStorageDetailsAdaptor", "showRiskConfirmBottomSheet")
            it.expectAny("com.oplus.settings.feature.accessibility.a11yservice.ui.OplusUseServicePreference", "showEnableRiskConfirmPanel")
            it.expectAny("com.oplus.settings.feature.accessibility.a11yservice.ui.OplusA11yServiceShortcutPreference", "showEnableRiskConfirmPanel")
            it.expect("com.oplus.settings.feature.othersettings.development.SystemOptimizationPreferenceController",
                "isAvailable", "boolean")
            val display = "com.oplus.settings.feature.display."
            val fragment = display + "ScreenRefreshRateFragment"
            val utils = display + "ScreenRefreshUtils"
            it.expect(fragment, "setupRefreshRateSettingEntries", "void", "int")
            it.expect(fragment, "applyRefreshRateSetting", "void", "int")
            it.expect(fragment, "refreshRateSettingSummary", "void", "int", "int")
            it.expect(utils, "getExtremeRefreshLevelRate", "int")
            it.expect(utils, "getGameExceedRefreshRate", "int")
            it.expect(utils, "normalizeHighRefreshGear", "int", "android.content.Context", "int")
            it.expect(display + "ScreenRefreshRateController", "get144hzRateMode", "int", "android.content.Context", "int")
        }
    }

    @Test fun frameworkPolicy() {
        val file = File("/system/framework/oplus-services.jar")
        assumeTrue(Build.MODEL == "PYB110" && file.canRead())
        LayoutSymbols(app.classLoader, file.absolutePath).use {
            val sr = "com.android.server.display.feature.vrr.memc.OplusFeatureMEMC"
            val color = "com.android.server.display.color.feature.OplusFeatureVideoColorEnhance"
            val assistant = "com.android.server.display.color.feature.OplusFeatureVideoAssistant"
            for (owner in listOf(sr, color, assistant)) {
                it.expect(owner, "onSetUp", "void", "android.content.Context", "int")
                it.expect(owner, "onTearDown", "void")
            }
            it.expect(assistant, "onVaSwitchChanged", "void", "android.net.Uri")
            it.expect(assistant, "getSwitchValue", "int", "java.lang.String")
            it.expect(sr, "registerCallback", "void")
            it.expect(sr, "handlePowerTemperatureChange", "void")
            it.expect(sr, "getPowerTemperatureFromSettings", "boolean")
            it.expect(sr, "shouldSkipActivityEnter", "boolean", "int")
            it.expect(sr, "handleAppEnterX7PMode", "void")
            it.expect(sr, "checkTopActivity", "void")
            it.expect(color, "sendVideoColorChangedMsg", "void")
            it.expect(color, "notifySFChanged", "void")
            val wm = "com.android.server.wm."
            val policy = wm + "OplusRefreshRatePolicyImpl"
            it.expect(policy, "onSystemReady", "void")
            it.expect(policy, "getPreferredModeId", "int", "float", "int")
            it.expect(policy, "getPreferredMinRefreshRate", "float", "float")
            it.expect(policy, "getPreferredMaxRefreshRate", "float", "float")
            it.expect(policy, "applyVrrScene", "void", "int", "android.view.Display\$Mode", "boolean")
            it.expect(wm + "OplusRefreshRateCore", "getPerfectRefreshRate", "float", "android.util.SparseArray", "int", "boolean")
            it.expect(wm + "OplusRefreshRateConfigs", "getDefaultRateId", "int", "int")
            val preferred = wm + "OplusRefreshRateConstants\$PreferredRefreshRateData"
            it.expect(preferred, "getPreferredRefreshRateId", "int", "int")
            it.expect(preferred, "getPreferredRefreshRateId", "int", "int", "int")
            val output = "com.oplus.vrr.OPlusSurfaceFlingerController"
            it.expect(output, "setTouchIdleConfig", "void", "com.oplus.vrr.bean.TouchIdleBean")
            it.expect(output, "setTouchIdleShouldPause", "void", "boolean")
        }
    }
}
