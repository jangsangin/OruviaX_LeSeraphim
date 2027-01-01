package com.mi.oruviax.scopes

import android.content.Intent
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.RestartTarget
import com.mi.oruviax.ui.optionSections
import com.mi.oruviax.ui.scopedSearchTargets
import org.junit.Assert.*
import org.junit.Test

class AddedOptionsTest {
    private val picture = "e26a2862-2826-4274-b61c-cd1a947ba4c8"

    @Test fun everyRowHasItsParentInTheSameGroupAndCanBeFound() {
        val features = listOf(ONextBoxFeature.Gallery, ONextBoxFeature.AppMarket, ONextBoxFeature.AppInstaller,
            ONextBoxFeature.PackageInstaller, ONextBoxFeature.Assistant, ONextBoxFeature.Settings, ONextBoxFeature.SystemUi)
        for (feature in features) for (section in feature.optionSections()) for (row in section.rows)
            assertTrue("${row.key}", row.parent == null || section.rows.any { it.key == row.parent })
        val targets = scopedSearchTargets()
        assertEquals(targets.size, targets.map { it.title }.distinct().size)
        assertEquals(galleryGates.keys + Option.GalleryCountdown,
            ONextBoxFeature.Gallery.optionSections().flatMap { it.rows }.map { it.key }.toSet())
        assertTrue(RestartTarget.entries.map { it.host.names.first() }.all { it in scopedAppPackages || it == Hosts.Ui })
    }

    @Test fun galleryAnswersOnlyTheQuestionsOfEnabledOptions() {
        assertEquals(true, galleryAnswer("feature_is_support_ai_matting") { it == Option.GalleryAiMatting })
        assertNull(galleryAnswer("feature_is_support_ai_matting") { false })
        assertNull(galleryAnswer("feature_is_support_ai_matting") { it == Option.GalleryGif })
        assertNull(galleryAnswer("something_else") { true })
        assertNull(galleryAnswer(null) { true })
        assertTrue(galleryKeyReader("boolean", listOf("java.lang.String", "boolean", "boolean")))
        assertFalse(galleryKeyReader("boolean", listOf("java.lang.String")))
    }

    @Test fun theFormerMarketSwitchStandsForEveryPlaceUntilOneIsSaved() {
        val all = mapOf(AppMarketCleanupRules.LEGACY_ALL_KEY to true)
        assertTrue(marketCleanup.all(Options.read(all)::on))
        val edited = Options.read(all + (Option.AppMarketMine.key to false))
        assertFalse(edited.on(Option.AppMarketMine))
        assertTrue(edited.on(Option.AppMarketSplash))
        assertFalse(Options.read(all).on(Option.AppMarketRegion))
        assertTrue(marketCleanup.none(Options.read(mapOf(AppMarketCleanupRules.LEGACY_ALL_KEY to false))::on))
    }

    @Test fun installerAcceptsEachRequestOnlyWithItsSwitch() {
        val base = InstallerConfig(enabled = true)
        fun accepts(config: InstallerConfig, action: String, type: String? = null, uri: String? = null, owner: String? = null, name: String? = null) =
            InstallerRoute.accepts(action, type, uri, owner, config, name)
        assertTrue(accepts(base, Intent.ACTION_VIEW, APK_TYPE, "content://files/1"))
        assertTrue(accepts(base, Intent.ACTION_VIEW, null, "content://files/1", name = "App.APK"))
        assertTrue(accepts(base, Intent.ACTION_VIEW, null, "file:///sdcard/app.apks?x=1"))
        assertFalse(accepts(base, Intent.ACTION_VIEW, null, "https://example.org/app.apk"))
        assertFalse(accepts(base, Intent.ACTION_VIEW, "image/png", "content://files/1", name = "a.png"))
        assertFalse(accepts(base, Intent.ACTION_DELETE, uri = "package:one.two"))
        assertTrue(accepts(base.copy(uninstall = true), Intent.ACTION_DELETE, uri = "package:one.two"))
        assertFalse(accepts(base, Intent.ACTION_VIEW, APK_TYPE, "content://files/1", "com.android.packageinstaller"))
        val system = base.copy(interceptSystem = true)
        assertTrue(accepts(system, Intent.ACTION_VIEW, APK_TYPE, "content://files/1", "com.android.packageinstaller"))
        assertFalse(accepts(system, Intent.ACTION_VIEW, APK_TYPE, "content://files/1", "one.other"))
    }

    @Test fun theFormerInstallerNamesAreReadUntilTheNewOnesAreSaved() {
        val former = mapOf("installer_enabled" to true, "installer_selected_package" to "one.two",
            "installer_intercept_uninstall" to true, "installer_intercept_session_install" to true,
            "installer_intercept_system" to true, "installer_remove_default_app_policy" to true)
        val read = Options.read(former).installer
        assertEquals(InstallerConfig(enabled = true, targetPackage = "one.two", uninstall = true, session = true,
            interceptSystem = true, removeDefaultPolicy = true), read)
        val saved = former + read.copy(targetPackage = "", uninstall = false).values()
        assertEquals("", Options.read(saved).installer.targetPackage)
        assertFalse(Options.read(saved).installer.uninstall)
        assertEquals("", Options.read(mapOf("installer_selected_package" to "a; reboot")).installer.targetPackage)
        assertFalse(InstallerConfig.accepts("installer_selected_package", "a; reboot"))
        assertTrue(InstallerConfig.accepts("installer_intercept_uninstall", true))
    }

    @Test fun thePictureOfTheUpdateCardIsReadInTheFormerFormat() {
        val art = Options.read(mapOf("settings_ota_artwork" to "$picture|0.5|2|9")).artwork
        assertEquals(OtaArtwork(picture, OtaCrop(.5f, 1f, 4f)), art)
    }

    @Test fun upstreamsRefreshUnlockStaysOffBesideTheOneOfThisFork() {
        assertFalse(Options.read(mapOf(Option.UnlockRefresh.key to true)).on(Option.UnlockRefresh))
    }

    @Test fun assistantFollowsTheInternationalChoiceFirst() {
        assertTrue(AssistantChoice.power(0, 0))
        assertFalse(AssistantChoice.power(1, 1))
        assertTrue(AssistantChoice.power(-1, 1))
        assertFalse(AssistantChoice.power(-1, 0))
    }
}
