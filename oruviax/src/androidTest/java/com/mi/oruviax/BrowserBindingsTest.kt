package com.mi.oruviax

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.launcher.layout.LayoutSymbols
import com.mi.oruviax.scopes.BROWSER
import com.mi.oruviax.scopes.BROWSER_ACCOUNT
import com.mi.oruviax.scopes.BROWSER_AGENT
import com.mi.oruviax.scopes.BROWSER_CHANNELS
import com.mi.oruviax.scopes.BROWSER_DEFAULT
import com.mi.oruviax.scopes.BROWSER_ENGINE
import com.mi.oruviax.scopes.BROWSER_ENGINES
import com.mi.oruviax.scopes.BROWSER_HOME
import com.mi.oruviax.scopes.BROWSER_HOME_PREFERENCES
import com.mi.oruviax.scopes.BROWSER_MANAGER
import com.mi.oruviax.scopes.BROWSER_MULTI
import com.mi.oruviax.scopes.BROWSER_PROFILE
import com.mi.oruviax.scopes.BROWSER_VISION
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.browserFlagTarget
import com.mi.oruviax.scopes.browserFlags
import com.mi.oruviax.scopes.browserWidgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BrowserBindingsTest {
    @Test fun localBrowserContracts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val archive = InstrumentationRegistry.getArguments().getString("browserApk")?.takeIf { it.isNotBlank() }
        val info = if (archive != null) {
            assertTrue("Cannot read browserApk", File(archive).canRead())
            checkNotNull(context.packageManager.getPackageArchiveInfo(archive, 0)) { "Invalid browserApk" }
        } else {
            val installed = runCatching { context.packageManager.getPackageInfo(Hosts.Browser, 0) }.getOrNull()
            assumeTrue("Browser is not installed", installed != null)
            checkNotNull(installed)
        }
        assertEquals(Hosts.Browser, info.packageName)
        val app = checkNotNull(info.applicationInfo)
        if (archive != null) {
            app.sourceDir = archive
            app.publicSourceDir = archive
        }
        val version = info.versionName
        assumeTrue("Unverified browser version " + version, version in listOf("40.10.23.9.3", "40.10.27.1"))
        val newer = version == "40.10.27.1"
        LayoutSymbols(context.classLoader, app.sourceDir).use { symbols ->
            val resolved = browserFlags.map { symbols.browserFlagTarget(it.key) }
            val expected = if (newer) listOf("d", "Z1", "C1", "a1", "d1", "f1", "U1", "V1", "L1", "p")
                else listOf("d", "R1", "u1", "S0", "V0", "X0", "M1", "N1", "D1", "p")
            assertEquals(expected, resolved.map { it.name })
            assertEquals(browserFlags.size, resolved.map { it.descriptor }.distinct().size)
            assertTrue(resolved.all { it.returnTypeName == "boolean" })
            fun owner(name: String) = checkNotNull(symbols.dex.getClassData(name)) { name }
            fun method(type: String, name: String, vararg args: String) =
                owner(type).methods.single { it.name == name && it.paramTypeNames == args.toList() }
            val body = "android.content.Context"
            val text = "java.lang.String"
            val list = "java.util.List"
            val sdk = "com.bytedance.sdk.openadsdk."
            assertEquals("boolean", method(sdk + "TTAdSdk", "init", body, sdk + "TTAdConfig").returnTypeName)
            assertEquals(list, method(BROWSER_MANAGER, if (newer) "l" else "k").returnTypeName)
            assertEquals("int", method(BROWSER + "trait.tab.d", if (newer) "k" else "j").returnTypeName)
            assertEquals(BROWSER_DEFAULT + "\$b", method(BROWSER_DEFAULT, "d").returnTypeName)
            assertEquals(list, method(BROWSER_DEFAULT, "g").returnTypeName)
            assertEquals("boolean", method(BROWSER_DEFAULT, "i", text).returnTypeName)
            val page = method(BROWSER_HOME, if (newer) "U0" else "V0").returnTypeName
            val available = method(BROWSER_HOME, "A1")
            assertTrue(method(BROWSER_HOME, if (newer) "v2" else "u2", "boolean").invokes.any {
                it.descriptor == available.descriptor
            })
            val route = owner(BROWSER_HOME).methods.single { it.name == if (newer) "C2" else "B2" }
            assertTrue(route.invokes.any { it.returnTypeName.endsWith(".major.MajorHomePage") })
            val change = method(BROWSER_HOME, if (newer) "u2" else "t2", checkNotNull(owner(page).superClass).name,
                route.paramTypeNames.single())
            assertTrue(route.invokes.any { it.descriptor == change.descriptor })
            val first = method(BROWSER_HOME, if (newer) "x2" else "w2")
            assertTrue(first.usingFields.any { it.field.className == BROWSER_HOME + "\$showFirstSharePage\$item\$1" })
            assertEquals("void", method(BROWSER_HOME, if (newer) "t2" else "s2", change.paramTypeNames.first()).returnTypeName)

            assertEquals(list, method(BROWSER_ENGINES, if (newer) "o" else "n", "boolean").returnTypeName)
            val key = method(BROWSER_ENGINES, if (newer) "i" else "G")
            assertTrue(method(BROWSER_ENGINES, "J").invokes.any { it.descriptor == key.descriptor })
            val companion = owner(BROWSER_ENGINES).fields.single { it.typeName.startsWith(BROWSER_ENGINES + "\$") }
            assertEquals(BROWSER_ENGINES, method(companion.typeName, "b").returnTypeName)
            val resource = method(BROWSER + "search.impl.engine.m", "c", text)
            assertTrue(resource.usingStrings.containsAll(listOf("bing_ov", "baidu", "google")))
            assertEquals(BROWSER_ENGINE, method(BROWSER_ENGINES, "T", resource.returnTypeName).returnTypeName)
            assertEquals("void", method(BROWSER_CHANNELS, if (newer) "H0" else "G0", list, "boolean", body).returnTypeName)
            assertEquals(text, method(BROWSER_MULTI, "S", BROWSER_ENGINE, text, text, text).returnTypeName)

            browserWidgets.keys.forEach { widget ->
                assertTrue(widget, owner(widget).methods.any { it.name == "<init>" })
            }
            assertEquals("void", method(BROWSER_PROFILE, "onAttachedToWindow").returnTypeName)
            assertEquals("void", method(BROWSER_HOME_PREFERENCES, "initView", "android.view.View").returnTypeName)
            assertTrue(owner(BROWSER_VISION).fields.any { it.name == "b" && it.typeName.endsWith(".BrowserDraweeView") })
            assertTrue(owner(BROWSER_ACCOUNT).fields.map { it.name }.containsAll(
                listOf("mHayTapPlateAndIcon", "mBtnSignIn", "mImageBtnSignIn")))
            assertTrue(owner(BROWSER_AGENT).methods.any { it.name == "e" && it.paramCount == 2 })
            assertTrue(owner(BROWSER_AGENT).methods.any { it.name == "f" && it.paramCount == 4 })
        }
        val resources = context.packageManager.getResourcesForApplication(app)
        val ids = if (newer) listOf("e2e", "cs2", "cs_", "enz", "aic", "djw", "ceg")
            else listOf("item_msg", "item_scan", "service_container", "button_login_sign", "nearx_btn_sign_in", "heytap_plate_and_icon")
        ids.forEach { name -> assertTrue(name, resources.getIdentifier(name, "id", Hosts.Browser) != 0) }
    }
}
