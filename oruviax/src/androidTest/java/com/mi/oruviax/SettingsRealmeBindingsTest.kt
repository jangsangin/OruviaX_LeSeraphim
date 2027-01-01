package com.mi.oruviax

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.launcher.layout.LayoutSymbols
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.realmeLabEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Reads only Settings' DEX and translated resources. No feature is toggled. */
@RunWith(AndroidJUnit4::class)
class SettingsRealmeBindingsTest {
    @Test fun settingsEntryContracts() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val info = runCatching { app.packageManager.getPackageInfo(Hosts.Settings, 0) }.getOrNull()
        assumeTrue("ColorOS 17 Settings fixture missing", info?.versionName == "17.0.0")
        val settings = checkNotNull(info?.applicationInfo)
        val resources = app.packageManager.getResourcesForApplication(settings)
        realmeLabEntries.forEach { entry ->
            assertTrue(entry.title, resources.getIdentifier(entry.title, "string", Hosts.Settings) != 0)
        }
        LayoutSymbols(app.classLoader, settings.sourceDir).use { symbols ->
            fun expect(owner: String, method: String, result: String, vararg params: String) {
                val found = symbols.dex.findMethod {
                    matcher { declaredClass = "com.oplus.settings." + owner; name = method
                        returnType = result; paramTypes(params.toList()) }
                }
                assertEquals("$owner.$method", 1, found.size)
            }
            for (controller in listOf(
                "feature.appmanager.controller.RunningApplicationsNewPreferenceController",
                "feature.spfunction.RunningApplicationsPreferenceController",
                "feature.sound.multiappvolume.MultiAppVolumeAdjustmentPreferenceController",
                "feature.sound.multiappvolume.AppVolumeSingleAdjustPreferenceController",
                "feature.sound.controller.DirectionalTransmitController",
                "feature.homepage.TopLevelLaboratoryPreferenceController",
                "feature.display.controller.DcDimmingModePreferenceController",
                "doubleears.controller.DoubleEarPageJumpController",
            )) expect(controller, "getAvailabilityStatus", "int")
            val brightness = "feature.display.controller.IncreaseBrightnessRangePreferenceController"
            expect(brightness, "isPreferenceAvailable", "boolean")
            expect(brightness, "isAvailable", "boolean")
            expect(brightness, "onDestroy", "void")
            expect("feature.sound.controller.DirectionalTransmitController", "isSupportDirectionalTransmit", "boolean")
            expect("feature.homepage.TopLevelLaboratoryPreferenceController", "getAvailabilitySupport", "boolean", "android.content.Context")
            expect("feature.homepage.OplusTopLevelSettings", "onStart", "void")
            expect("feature.laboratory.LaboratorySettingsFragment", "onResume", "void")
            expect("feature.laboratory.LaboratorySettingsFragment", "checkRmDC", "void")
            expect("doubleears.controller.DoubleEarPageJumpController", "checkEnable", "void")
            expect("feature.face.multiple.MultiFaceUtil", "isSupportMultipleFaces", "boolean")
            expect("feature.face.multiple.MultiFaceUtil", "is4GMemorySize", "boolean")
            expect("feature.face.FaceUtils", "isSupportAlternateFace", "boolean")
            expect("SettingsApplicationEx", "getAppContext", "android.content.Context")
            val face = "feature.face.FaceSettings\$FaceSettingsFragment"
            expect(face, "onCreate", "void", "android.os.Bundle")
            expect(face, "onCreatePreferences", "void", "android.os.Bundle", "java.lang.String")
            expect(face, "createPreferenceControllers", "java.util.List", "android.content.Context")
            for (event in listOf("onStart", "onResume", "onPause", "onDestroy")) expect(face, event, "void")
        }
    }
}
