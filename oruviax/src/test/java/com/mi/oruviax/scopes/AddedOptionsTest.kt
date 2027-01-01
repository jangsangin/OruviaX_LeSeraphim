package com.mi.oruviax.scopes

import android.content.Intent
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.RestartTarget
import com.mi.oruviax.ui.optionSections
import com.mi.oruviax.ui.movedCrop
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

    @Test fun marketRemovesAdvertisingCardsOnly() {
        assertTrue(MarketCards.SearchHome.matches(40118, null, null))
        assertFalse(MarketCards.SearchHome.matches(531, null, null))
        assertTrue(MarketCards.SearchResult.matches(531, null, null))
        assertTrue(MarketCards.Detail.matches(null, null, "相似应用"))
        assertTrue(MarketCards.SearchHome.matches(null, null, "热门 APP 合集"))
        assertFalse(MarketCards.Detail.matches(1, 1, "应用详情"))
        assertTrue(marketManagementPage(sequenceOf("com.heytap.market.appmanage.core.upgrade.AppUpdateFragment")))
        assertFalse(marketManagementPage(sequenceOf("com.heytap.market.mine.MineFragment")))
    }

    @Test fun installerAcceptsEachRequestOnlyWithItsSwitch() {
        val base = Options().change(Option.Installer, 1)
        fun accepts(options: Options, action: String, type: String? = null, uri: String? = null, owner: String? = null, name: String? = null) =
            InstallerRoute.accepts(action, type, uri, owner, options, name)
        assertTrue(accepts(base, Intent.ACTION_VIEW, APK_TYPE, "content://files/1"))
        assertTrue(accepts(base, Intent.ACTION_VIEW, null, "content://files/1", name = "App.APK"))
        assertTrue(accepts(base, Intent.ACTION_VIEW, null, "file:///sdcard/app.apks?x=1"))
        assertFalse(accepts(base, Intent.ACTION_VIEW, null, "https://example.org/app.apk"))
        assertFalse(accepts(base, Intent.ACTION_VIEW, "image/png", "content://files/1", name = "a.png"))
        assertFalse(accepts(base, Intent.ACTION_DELETE, uri = "package:one.two"))
        assertTrue(accepts(base.change(Option.InstallerUninstall, 1), Intent.ACTION_DELETE, uri = "package:one.two"))
        assertFalse(accepts(base, Intent.ACTION_VIEW, APK_TYPE, "content://files/1", "com.android.packageinstaller"))
        val system = base.change(Option.InstallerSystem, 1)
        assertTrue(accepts(system, Intent.ACTION_VIEW, APK_TYPE, "content://files/1", "com.android.packageinstaller"))
        assertFalse(accepts(system, Intent.ACTION_VIEW, APK_TYPE, "content://files/1", "one.other"))
    }

    @Test fun textChoicesAreReadCheckedAndKeptBesideOtherOptions() {
        val raw = mapOf("installer_enabled" to true, "installer_selected_package" to "com.android.packageinstaller",
            "settings_ota_artwork" to "$picture|0.5|2|9")
        val options = Options.read(raw)
        assertEquals("com.android.packageinstaller", options[TextOption.Installer])
        assertEquals(PictureCrop(.5f, 1f, 4f), CardPicture.parse(options[TextOption.UpdatePicture])!!.crop)
        val edited = options.change(Option.Installer, 0).withSideKey(SideKeyConfig())
        assertEquals("com.android.packageinstaller", edited[TextOption.Installer])
        assertEquals("", edited.change(TextOption.Installer, "")[TextOption.Installer])
        assertEquals("", Options.read(mapOf("installer_selected_package" to "a; reboot"))[TextOption.Installer])
        for (bad in listOf("../../x|0|0|1", "$picture|NaN|0|1", "$picture|0|0", picture)) assertFalse(TextOption.UpdatePicture.accepts(bad))
        val saved = CardPicture(picture, PictureCrop(.25f, .75f, 1.5f))
        assertEquals(saved, CardPicture.parse(saved.encode()))
    }

    @Test fun pictureStaysInsideItsCard() {
        assertEquals(.5f, movedCrop(.2f, 100f, 100f, 1f, 50f, 30f), 0f)
        assertEquals(.3f, movedCrop(.5f, 100f, 200f, 1f, 50f, 20f), .0001f)
        assertEquals(0f, movedCrop(.5f, 100f, 200f, 1f, 50f, 500f), 0f)
        // Enlarging around the middle keeps the middle.
        assertEquals(.5f, movedCrop(.5f, 100f, 100f, 2f, 50f, 0f), .0001f)
    }

    @Test fun assistantFollowsTheInternationalChoiceFirst() {
        assertTrue(AssistantChoice.power(0, 0))
        assertFalse(AssistantChoice.power(1, 1))
        assertTrue(AssistantChoice.power(-1, 1))
        assertFalse(AssistantChoice.power(-1, 0))
    }
}
