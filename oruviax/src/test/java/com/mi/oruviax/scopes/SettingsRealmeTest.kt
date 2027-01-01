package com.mi.oruviax.scopes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRealmeTest {
    @Test fun laboratoryRestoresExplicitLegacySelectionsAndHonorsAnExplicitParent() {
        val legacy = Options.read(mapOf(Option.SleepCapsule.key to true, Option.DcDimming.key to false))
        assertTrue(legacy.on(Option.Laboratory))
        assertTrue(legacy.on(Option.SleepCapsule))
        assertTrue(legacy.on(Option.DualMusic))
        assertFalse(legacy.on(Option.DcDimming))
        val disabled = legacy.change(Option.Laboratory, 0)
        assertTrue(labChildren.none(disabled::on))
        assertTrue(disabled.change(Option.Laboratory, 1).on(Option.SleepCapsule))
        assertFalse(Options.read(mapOf(Option.Laboratory.key to false, Option.HeartRate.key to true)).on(Option.HeartRate))
    }

    @Test fun defaultChildSelectionsDoNotTurnOnThePage() {
        assertTrue(labChildren.none(Options()::on))
        val opened = Options().change(Option.Laboratory, 1)
        assertEquals(setOf(Option.DcDimming, Option.DualMusic), labChildren.filterTo(mutableSetOf(), opened::on))
    }

    @Test fun laboratoryTargetsAreUniqueAndNeverAmbiguous() {
        assertEquals(labChildren, realmeLabEntries.map { it.option }.toSet())
        assertEquals(labChildren.size, realmeLabEntries.map { it.key }.distinct().size)
        assertTrue(realmeLabEntries.all { (it.app == null) != (it.fragment == null) })
        assertEquals(setOf("com.realme.wellbeing", "com.oplus.heartrate.detect"),
            realmeLabEntries.mapNotNull { it.app }.toSet())
    }

    @Test fun switchingDuringAVisibleFacePageDoesNotRebuildItsControllers() {
        val pages = RealmeFacePages()
        val visible = Any()
        val rotated = Any()
        pages.enter(visible) { false }
        pages.enter(visible) { error("must not re-evaluate a visible page") }
        pages.enter(rotated) { true }
        pages.leave(visible)
        assertFalse(pages.multiple())
        pages.leave(rotated)
        pages.enter(visible) { true }
        assertTrue(pages.multiple())
        pages.leave(visible)
        assertFalse(pages.multiple())
    }

    @Test fun faceEntryUsesCurrentChoiceExceptWhileAPageOwnsTheLayout() {
        val pages = RealmeFacePages()
        assertTrue(pages.multiple { true })
        val existing = Any()
        pages.enter(existing) { false }
        assertFalse(pages.multiple { true })
        pages.leave(existing)
        assertTrue(pages.multiple { true })
        pages.enter(existing) { true }
        assertTrue(pages.multiple { false })
        pages.leave(existing)
        assertFalse(pages.multiple { false })
    }

    @Test fun faceLayoutChecksUseTheNearestSettingsCaller() {
        fun frame(owner: String, method: String) = StackTraceElement(REALME + owner, method, null, 0)
        val helper = frame("feature.face.multiple.MultiFaceUtil", "isSupportMultipleFaces")
        val fragment = frame("feature.face.FaceSettings\$FaceSettingsFragment", "onCreatePreferences")
        fun allowed(owner: String, method: String) =
            faceLayoutCaller(arrayOf(helper, frame(owner, method), fragment))
        assertTrue(faceLayoutCaller(arrayOf(helper, fragment)))
        assertTrue(allowed("feature.face.FaceSettings\$FaceSettingsFragment\$9", "getNonIndexableKeys"))
        assertTrue(allowed("feature.face.FaceSettingsAppLockPreferenceController", "<init>"))
        assertTrue(allowed("feature.face.FaceEnrollNewActivity", "updateView"))
        assertFalse(allowed("feature.face.FaceEnrollNewActivity", "onActivityResult"))
        assertFalse(allowed("feature.face.FaceUtils", "deleteAllFaces"))
        assertFalse(allowed("privacy.ConfirmBiometricInfo", "sendFaceCmd"))
        assertFalse(faceLayoutCaller(arrayOf(helper)))
    }

    @Test fun auxiliaryDiscoveryLeavesOnlyTheExactProcessPlacementMethodFree() {
        val owner = REALME + "feature.spfunction.RunningApplicationsPreferenceController"
        val status = "getAvailabilityStatus"
        assertTrue(isProcessPlacement(owner, status, 0, INT))
        assertFalse(isProcessPlacement(owner, status, 1, INT))
        assertFalse(isProcessPlacement(owner, status, 0, BOOL))
        assertFalse(isProcessPlacement(owner, "isAvailable", 0, BOOL))
        assertFalse(isProcessPlacement(REALME + "feature.spfunction.AutofillPreferenceController", status, 0, INT))
    }
}
