package com.mi.oruviax

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.launcher.layout.LayoutSymbols
import com.mi.oruviax.scopes.Hosts
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsOpenButtonBindingsTest {
    @Test fun nativeOpenAndRestoreBranches() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = runCatching { context.packageManager.getPackageInfo(Hosts.Settings, 0) }.getOrNull()
        assumeTrue("ColorOS 17 Settings fixture missing", info?.versionName == "17.0.0")
        LayoutSymbols(context.classLoader, checkNotNull(info?.applicationInfo).sourceDir).use { symbols ->
            fun expect(owner: String, method: String, result: String, vararg params: String) {
                val methods = symbols.dex.findMethod {
                    matcher { declaredClass = owner; name = method; returnType = result; paramTypes(params.toList()) }
                }
                assertEquals("$owner.$method", 1, methods.size)
            }
            fun fields(owner: String, vararg names: String) {
                names.forEach { field ->
                    val matches = symbols.dex.findField { matcher { declaredClass = owner; name = field } }
                    assertEquals("$owner.$field", 1, matches.size)
                }
            }
            val controller = "com.android.settings.applications.appinfo.AppButtonsPreferenceController"
            val feature = "com.oplus.settings.feature.appmanager.AppInfoFeature"
            expect(controller, "updateOpenButton", "void")
            expect(controller, "launchApplication", "void")
            expect(feature, "performOpenButton", "boolean", "android.content.Intent")
            expect(feature, "performOpenButton", "boolean", "android.content.Intent", controller)
            expect(feature, "isExpArchiveUiEnabled", "boolean")
            expect(feature, "isSupportArchingFeature", "boolean")
            expect(feature, "updateAppArchiveAndRestoreButtonStatus", "void", controller)
            fields(feature, "mRecoverButton", "mOpenButton")
            fields(controller, "mFragment", "mAppLaunchIntent", "mPackageInfo")
            fields("com.android.settings.applications.appinfo.AppInfoDashboardFragment", "mAppEntry")
        }
    }
}
