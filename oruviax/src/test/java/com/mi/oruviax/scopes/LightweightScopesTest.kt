package com.mi.oruviax.scopes

import com.mi.oruviax.diagnostics.ConfigValuesPolicy
import com.mi.oruviax.scopes.corepatch.CorePatchRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LightweightScopesTest {
    @Test fun athenaXmlPatcherForcesOnlySwipeUpFlags() {
        val sample = """
            <athena>
              <clear_config>
                <cc_name>normal_clear</cc_name>
                <cc_skip_vpn>false</cc_skip_vpn>
                <cc_skip_foreground_service>false</cc_skip_foreground_service>
              </clear_config>
              <clear_config>
                <cc_name>swipeup_forcestop_clear</cc_name>
                <cc_skip_vpn>false</cc_skip_vpn>
                <cc_skip_foreground_service>false</cc_skip_foreground_service>
              </clear_config>
            </athena>
        """.trimIndent()
        val patched = AthenaPolicyRules.patchSwipeUpProtection(sample)
        assertNotNull(patched)
        assertTrue(patched!!.contains("<cc_name>normal_clear</cc_name>\n    <cc_skip_vpn>false</cc_skip_vpn>"))
        assertTrue(patched.contains("<cc_name>swipeup_forcestop_clear</cc_name>\n    <cc_skip_vpn>true</cc_skip_vpn>\n    <cc_skip_foreground_service>true</cc_skip_foreground_service>"))
        assertNull(AthenaPolicyRules.patchSwipeUpProtection("<athena><clear_config><cc_name>other</cc_name></clear_config></athena>"))
        assertTrue(AthenaPolicyRules.isProtectedKeepReason(36))
        assertTrue(AthenaPolicyRules.isProtectedKeepReason(41))
        assertFalse(AthenaPolicyRules.isProtectedKeepReason(12))
        assertTrue(AthenaPolicyRules.isSupportedVersion(700L))
        assertTrue(AthenaPolicyRules.isSupportedVersion(701L))
        assertFalse(AthenaPolicyRules.isSupportedVersion(699L))
    }

    @Test fun installerCleanupStdspAndThemeRules() {
        assertTrue(InstallerCleanupRules.maySkip(childrenMode = false, minorsMode = false))
        assertFalse(InstallerCleanupRules.maySkip(childrenMode = true, minorsMode = false))
        assertFalse(InstallerCleanupRules.maySkip(childrenMode = false, minorsMode = true))
        assertTrue(InstallerCleanupRules.legacyFile("file", true))
        assertFalse(InstallerCleanupRules.legacyFile("content", true))

        assertTrue(
            StdspInstallRules.mayAllow(
                enabled = true,
                host = Hosts.Stdsp,
                action = "android.intent.action.PACKAGE_NEEDS_VERIFICATION",
                verificationId = 42,
                hasData = true,
            ),
        )
        assertFalse(StdspInstallRules.mayAllow(true, Hosts.Stdsp, "android.intent.action.PACKAGE_NEEDS_VERIFICATION", -1, true))
        assertFalse(StdspInstallRules.mayAllow(true, Hosts.AppDetail, "android.intent.action.PACKAGE_NEEDS_VERIFICATION", 42, true))

        assertEquals(
            "system_primary_dark",
            NativeInstallerThemeRules.replacement(Hosts.PackageInstaller, "primaryColor", night = true, enabled = true),
        )
        assertEquals(
            "system_on_surface_dark",
            NativeInstallerThemeRules.replacement("android", "system_on_surface_light", night = true, enabled = true),
        )
        assertNull(NativeInstallerThemeRules.replacement(Hosts.PackageInstaller, "primaryColor", night = false, enabled = true))

        val slots = NativeInstallerThemeRules.Slots(stride = 7, type = 0, data = 1, cookie = 2, id = 3, configurations = 4, density = 5)
        assertTrue(slots.valid())
        val raw = intArrayOf(
            28, 0xFF111111.toInt(), 1, 100, 0, 480, 0,
            3, 0, 1, 100, 0, 480, 0, // non-color type must be untouched
        )
        val changed = NativeInstallerThemeRules.rewriteColors(raw, 2, slots) { source ->
            if (source == 100) NativeInstallerThemeRules.ColorValue(29, 0xFFEEEEEE.toInt(), 2, 200, 512, 480) else null
        }
        assertEquals(1, changed)
        assertEquals(200, raw[3])
        assertEquals(100, raw[10])
    }

    @Test fun installerRoutingAndConfigValidation() {
        assertTrue(InstallerRoutingPolicy.isArchiveName("content://foo/bar/app.apk"))
        assertTrue(InstallerRoutingPolicy.isArchiveName("file:///sdcard/app.apk.1"))
        assertTrue(InstallerRoutingPolicy.isArchiveName("bundle.xapk"))
        assertFalse(InstallerRoutingPolicy.isArchiveName("photo.jpg"))
        assertTrue(
            InstallerRoutingPolicy.shouldRedirect(
                action = InstallerRoutingPolicy.VIEW,
                type = InstallerRoutingPolicy.APK_TYPE,
                uri = "content://downloads/12",
                componentPackage = null,
                uninstallEnabled = false,
                sessionEnabled = false,
            ),
        )
        assertFalse(
            InstallerRoutingPolicy.shouldRedirect(
                action = InstallerRoutingPolicy.DELETE,
                type = null,
                uri = "package:com.example.demo",
                componentPackage = null,
                uninstallEnabled = false,
                sessionEnabled = false,
            ),
        )
        assertTrue(
            InstallerRoutingPolicy.shouldRedirect(
                action = InstallerRoutingPolicy.DELETE,
                type = null,
                uri = "package:com.example.demo",
                componentPackage = null,
                uninstallEnabled = true,
                sessionEnabled = false,
            ),
        )
        assertTrue(
            InstallerRoutingPolicy.shouldRedirect(
                action = InstallerRoutingPolicy.VIEW,
                type = InstallerRoutingPolicy.APK_TYPE,
                uri = "file:///data/local/tmp/a.apk",
                componentPackage = Hosts.PackageInstaller,
                uninstallEnabled = false,
                sessionEnabled = false,
                systemInstaller = Hosts.PackageInstaller,
                interceptSystem = true,
            ),
        )

        val config = InstallerConfig(
            enabled = true,
            targetPackage = "com.example.installer",
            uninstall = true,
            session = true,
            interceptSystem = true,
            systemPackage = Hosts.PackageInstaller,
            removeDefaultPolicy = true,
        )
        val captured = ConfigValuesPolicy.capture(APP_GROUP, config.values())
        assertEquals(config, InstallerConfig.fromValues(captured))
        assertFalse(InstallerConfig.accepts(InstallerConfig.KEY_PACKAGE, "bad package name!"))
    }

    @Test fun corePatchDependencyRules() {
        val none = CorePatchRules.capture { false }
        assertFalse(none.anyActive)

        val onlyShared = CorePatchRules.capture { it == Option.CorePatchSharedUser }
        assertFalse(onlyShared.effectiveSharedUser)
        assertFalse(onlyShared.anyActive)

        val digestAndShared = CorePatchRules.capture {
            it == Option.CorePatchDigest || it == Option.CorePatchSharedUser
        }
        assertTrue(digestAndShared.effectiveSharedUser)
        assertTrue(digestAndShared.anyActive)

        val prevMissingVerify = CorePatchRules.capture {
            it == Option.CorePatchDigest || it == Option.CorePatchPrevSig
        }
        assertFalse(prevMissingVerify.effectivePrevSig)

        val prevFull = CorePatchRules.capture {
            it == Option.CorePatchDigest || it == Option.CorePatchVerification || it == Option.CorePatchPrevSig
        }
        assertTrue(prevFull.effectivePrevSig)
    }

    @Test fun appMarketCleanupRulesAndLegacyInheritance() {
        assertEquals(
            AppMarketCleanupRules.Page.UPDATE,
            AppMarketCleanupRules.page(sequenceOf("com.heytap.market.appmanage.core.upgrade.AppUpdateFragment")),
        )
        assertEquals(
            AppMarketCleanupRules.Page.DOWNLOAD,
            AppMarketCleanupRules.page(sequenceOf("com.heytap.market.appmanage.core.download.DownloadManageFragment")),
        )
        assertNull(AppMarketCleanupRules.page(sequenceOf("com.heytap.market.home.HomeFragment")))
        assertTrue(AppMarketCleanupRules.isSearchHomeRecommendation(40118, null))
        assertTrue(AppMarketCleanupRules.isSearchResultRecommendation(null, 56432, null))
        assertTrue(AppMarketCleanupRules.isDetailRecommendation(null, null, "猜你喜欢"))
        assertFalse(AppMarketCleanupRules.isDetailRecommendation(100, 100, "应用介绍"))

        val inherited = Options.read(
            mapOf(
                AppMarketCleanupRules.LEGACY_UPDATE_DOWNLOAD_KEY to true,
                "installer_skip_detection" to true,
                "installer_remove_ads" to true,
            ),
        )
        assertTrue(inherited.on(Option.AppMarketUpdate))
        assertTrue(inherited.on(Option.AppMarketDownload))
        assertTrue(inherited.on(Option.AppDetailSkipScan))
        assertTrue(inherited.on(Option.AppDetailRemoveAds))
    }

    @Test fun allTargetsAreDeclaredInStaticScope() {
        val stream = javaClass.classLoader?.getResourceAsStream("META-INF/xposed/scope.list")
        assertNotNull("Missing META-INF/xposed/scope.list on test classpath", stream)
        val declared = stream!!.bufferedReader().useLines { lines ->
            lines.map(String::trim).filter(String::isNotEmpty).toSet()
        }
        val missing = Target.entries.flatMap { it.names.toList() }.filterNot { it in declared }
        assertEquals("Targets missing from static Xposed scope", emptyList<String>(), missing)
    }
}
