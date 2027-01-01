package com.mi.oruviax

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.launcher.layout.LayoutSymbols
import com.mi.oruviax.scopes.Hosts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser

/** Inspect only the installed APK and XML. Never launch Settings or change the device region. */
@RunWith(AndroidJUnit4::class)
class SettingsRegionBindingsTest {
    @Test fun regionAndAboutDevice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pm = context.packageManager
        val info = runCatching { pm.getPackageInfo(Hosts.Settings, 0) }.getOrNull()
        assumeTrue("ColorOS 17 Settings fixture missing", info?.versionName == "17.0.0")
        val app = checkNotNull(info?.applicationInfo)
        LayoutSymbols(context.classLoader, app.sourceDir).use { symbols ->
            fun expect(owner: String, method: String, result: String, vararg params: String) {
                val methods = symbols.dex.findMethod {
                    matcher { declaredClass = owner; name = method; returnType = result; paramTypes(params.toList()) }
                }
                assertEquals("$owner.$method", 1, methods.size)
            }

            val feature = "com.oplus.settings.feature."
            val utils = "com.oplus.settings.utils."
            val preferences = "androidx.preference."
            val screen = preferences + "PreferenceScreen"
            val holder = preferences + "PreferenceViewHolder"
            val recycler = "androidx.recyclerview.widget.RecyclerView"
            val customize = utils + "CustomizeFeatureUtils"
            val flags = "com.oplus.coreapp.appfeature.AppFeatureProviderUtils"
            val resolver = "android.content.ContentResolver"
            val ctx = "android.content.Context"
            expect(customize, "isExpVersion", "boolean")
            expect(customize, "isAppFeatureSupport", "boolean", "java.lang.String")
            expect(customize, "isAppFeatureSupport", "boolean", "java.lang.String", flags + "\$FeatureID")
            expect(flags, "isFeatureSupport", "boolean", resolver, "java.lang.String")
            expect(flags, "isFeatureSupport", "boolean", resolver, flags + "\$FeatureID", "java.lang.String")
            val wallet = "homepage.TopLevelWalletAndPaymentPreferenceController"
            for (controller in listOf(
                wallet, "homepage.controller.GooglePreferenceController",
                "appmanager.controller.AutoLaunchMgrPreferenceController",
                "appmanager.controller.AssociationLaunchMgrPreferenceController",
                "deviceinfo.controller.FixInfoPreferenceController",
                "deviceinfo.controller.ContributorInfoPreferenceController",
            )) expect(feature + controller, "getAvailabilityStatus", "int")
            expect(feature + wallet, "displayPreference", "void", screen)
            expect(feature + "password.controller.SmartLockController", "isAvailable", "boolean")
            expect(feature + "password.controller.SmartLockController", "displayPreference", "void", screen)
            expect(utils + "SettingsUtils", "isSmartLockSupport", "boolean", ctx)
            expect(feature + "controller.TypedPreferenceController", "isAvailable", "boolean")
            val special = feature + "spfunction.SpecialFeatureFragment"
            expect(special, "onCreate", "void", "android.os.Bundle")
            expect(special, "createPreferenceControllers", "java.util.List", ctx)
            expect(special, "displayTile", "boolean", "com.android.settingslib.drawer.Tile")
            expect(feature + "spfunction.AutofillPreferenceController\$Companion", "isHideAutofill", "boolean")
            expect("com.oplus.settings.multiuser.MultiUserUtils", "isNotSystemUser", "boolean")

            val about = feature + "deviceinfo.aboutphone."
            val fragment = about + "DeviceInfoFragment"
            expect(fragment, "onCreate", "void", "android.os.Bundle")
            expect(fragment, "onResume", "void")
            expect(fragment, "onCreateLayoutManager", recycler + "\$LayoutManager")
            expect(fragment, "onCreateAdapter", recycler + "\$Adapter", screen)
            expect(about + "OplusHighlightablePreferenceGroupAdapter", "onBindViewHolder", "void", holder, "int")
            expect("com.coui.appcompat.cardlist.COUICardListHelper", "getPositionInGroup", "int", preferences + "Preference")
            expect("com.coui.appcompat.preference.COUIPreferenceItemDecoration", "shouldDrawDivider", "boolean", recycler, "int")
            val ota = "com.oplus.settings.widget.preference.AboutDeviceOtaUpdatePreference"
            expect(ota, "onBindViewHolder", "void", holder)
            expect(ota, "isSupportEasterEggVideo", "boolean")
            expect(ota, "isSupportTopVideo", "boolean")
            expect(ota, "updateFindNewer", "void", "int")
        }

        val resources = pm.getResourcesForApplication(app)
        fun checkKeys(xml: String, vararg keys: String) {
            val missing = keys.toMutableSet()
            resources.getXml(resources.getIdentifier(xml, "xml", Hosts.Settings)).use { doc ->
                while (doc.next() != XmlPullParser.END_DOCUMENT) {
                    if (doc.eventType == XmlPullParser.START_TAG) {
                        doc.getAttributeValue("http://schemas.android.com/apk/res/android", "key")?.let(missing::remove)
                    }
                }
            }
            assertTrue("$xml missing $missing", missing.isEmpty())
        }
        checkKeys("top_level_settings_oplus", "wallet_and_payment")
        checkKeys("special_feature", "power_button", "shut_down_settings", "google_asssist")
        checkKeys("device_info", "device_name", "device_storage", "key_ota_update", "about_device_name_storage_category",
            "cpu_info", "camera_info", "battery_and_charge_info", "authentication_info", "fix_info",
            "key_large_model_disclosure", "contributor_info")
    }
}
