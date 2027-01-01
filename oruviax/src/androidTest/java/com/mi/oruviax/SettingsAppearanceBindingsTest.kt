package com.mi.oruviax

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.launcher.layout.LayoutSymbols
import com.mi.oruviax.scopes.Hosts
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Check the installed host APK without invoking any Settings methods. */
@RunWith(AndroidJUnit4::class)
class SettingsAppearanceBindingsTest {
    @Test fun homeAndAppDetails() {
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
            val home = "com.oplus.settings.feature.homepage."
            expect(home + "OplusTopLevelSettings", "onCreate", "void", "android.os.Bundle")
            expect(home + "OplusTopLevelSettings", "onResume", "void")
            expect("com.android.settings.homepage.TopLevelSettings", "onCreateAdapter",
                "androidx.recyclerview.widget.RecyclerView\$Adapter", "androidx.preference.PreferenceScreen")
            expect("com.oplus.settings.widget.preference.SettingsSimpleJumpPreference", "<init>",
                "void", "android.content.Context", "android.util.AttributeSet")
            expect(home + "OplusTopLevelSettings", "updateFirstGroupCategory", "void")
            expect(home + "user.UserCenterPreference", "onBindViewHolder", "void", "androidx.preference.PreferenceViewHolder")
            val outer = home + "user.UserCenterAccountRowOuterLayout"
            expect(outer, "applyCollapseOffsetToLayout", "void")
            expect(outer, "onLayout", "void", "boolean", "int", "int", "int", "int")
            val messages = home + "messageentry.MessageEntryController"
            expect(messages, "isMessageEntriesEmpty", "boolean")
            expect(messages, "updateMessageEntry", "void")
            expect("androidx.preference.Preference", "setVisible", "void", "boolean")
            val bar = "com.google.android.material.appbar.SettingsCollapsableAppBarLayout"
            expect(bar, "onAttachedToWindow", "void")
            expect(bar, "isCollapsed", "boolean")
            expect(bar, "getMode", "int")
            expect(bar, "setMode", "void", "int")
            expect(bar, "onSaveInstanceState", "android.os.Parcelable")
            expect(bar, "onRestoreInstanceState", "void", "android.os.Parcelable")
            expect("com.google.android.material.appbar.AppBarLayout", "setExpanded", "void", "boolean", "boolean")
            val fragment = "com.android.settings.applications.appinfo.AppInfoDashboardFragment"
            expect(fragment, "getPackageInfo", "android.content.pm.PackageInfo")
            expect(fragment, "onCreatePreferences", "void", "android.os.Bundle", "java.lang.String")
            expect(fragment, "onResume", "void")
            expect("com.android.settings.applications.AppStoreUtil", "getInstallerPackageName", "java.lang.String",
                "android.content.Context", "java.lang.String")
            expect("com.coui.appcompat.rotateview.COUIRotateView", "setExpanded", "void", "boolean", "boolean")
            val expandable = "com.coui.appcompat.expandable."
            val list = expandable + "COUIExpandableRecyclerView"
            val adapter = expandable + "COUIExpandableRecyclerAdapter"
            val holder = "androidx.recyclerview.widget.RecyclerView\$ViewHolder"
            expect(list, "setAdapter", "void", adapter)
            expect(adapter, "onBindGroupView", "void", "int", "boolean", holder)
            expect(adapter, "onBindChildView", "void", "int", "int", "boolean", holder)
            expect(expandable + "ExpandableRecyclerConnector", "isAllAnimatorEnd", "boolean")
            expect("androidx.recyclerview.widget.COUIRecyclerView\$COUIDividerItemDecoration",
                "onDrawOver", "void", "android.graphics.Canvas", "androidx.recyclerview.widget.RecyclerView",
                "androidx.recyclerview.widget.RecyclerView\$State")
            expect("com.oplus.settings.widget.preference.SettingsSimpleJumpPreference", "<init>",
                "void", "android.content.Context")
            val feature = "com.oplus.settings.feature.appmanager.AppInfoFeature"
            expect(feature, "isSupportArchingFeature", "boolean")
            expect(feature, "updateAppArchiveAndRestoreButtonStatus", "void",
                "com.android.settings.applications.appinfo.AppButtonsPreferenceController")
        }
    }
}
