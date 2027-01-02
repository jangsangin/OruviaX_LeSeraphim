package com.mi.oruviax.scopes

import com.mi.oruviax.diagnostics.ConfigValuesPolicy
import com.mi.oruviax.ui.settingsCategories
import org.junit.Assert.*
import org.junit.Test

class SettingsPortTest {
    private val id = "69cb1074-567e-4f45-9993-d53ac81d0a0f"

    @Test fun settingsMenuHasIndependentChildrenAndScopeChecks() {
        assertEquals(6, settingsCategories.map { it.page }.distinct().size)
        val keys = settingsCategories.flatMap { it.groups }.flatMap { it.items.toList() }.map { it.key }
        // Upstream's place for it. The switch there belongs to the fork's own unlock.
        assertTrue(Option.UnlockRefresh in keys)
        assertEquals(35, keys.distinct().size)
        assertEquals(keys.size, keys.toSet().size)
        assertEquals(listOf(Option.ShowMonitor), keys.filter { it.needs.isEmpty() })
        assertTrue(keys.filterNot { it == Option.ShowMonitor }.all { Target.Settings in it.needs })
        assertFalse(AppSettingsState(connected = true, packages = setOf(Hosts.Settings)).editable(Option.ShowMonitor))
        assertFalse(Options.read(mapOf(Option.ShowMonitor.key to true)).on(Option.ShowMonitor))
        assertTrue(Option.SkipSpecialRiskConfirm in keys)
        assertTrue(Option.SuperResolution in keys)
        assertTrue(Option.VideoColor in keys)
        val settings = AppSettingsState(connected = true, packages = setOf(Hosts.Settings))
        val settingsAndSystem = settings.copy(packages = settings.packages + Hosts.System)
        assertTrue(settings.editable(Option.HideAccount))
        assertTrue(settings.editable(Option.SkipSpecialRiskConfirm))
        assertFalse(settings.editable(Option.UnlockRefresh))
        assertFalse(settings.editable(Option.SuperResolution))
        assertFalse(settings.editable(Option.VideoColor))
        assertTrue(settingsAndSystem.editable(Option.UnlockRefresh))
        assertTrue(settingsAndSystem.editable(Option.SuperResolution))
        assertTrue(settingsAndSystem.editable(Option.VideoColor))
        val tracked = mapOf(
            Option.SkipSpecialRiskConfirm.key to true,
            Option.SuperResolution.key to true,
            Option.VideoColor.key to true,
        )
        assertEquals(tracked, ConfigValuesPolicy.capture(APP_GROUP, tracked))
        assertFalse(Options().on(Option.Laboratory))
        val old = Options.read(mapOf("settings_realme_sleep_capsule" to true))
        assertTrue(old.on(Option.SleepCapsule))
        assertFalse(old.change(Option.Laboratory, 0).on(Option.SleepCapsule))
        val children = Options.read(mapOf("settings_restore_smart_lock" to true, "settings_title_collapse_locked" to true))
        assertFalse(children.on(Option.ShowSmartLock))
        assertTrue(children.change(Option.International, 1).on(Option.ShowSmartLock))
        assertFalse(children.on(Option.LockTitle))
        assertTrue(children.change(Option.CollapseTitle, 1).on(Option.LockTitle))
    }

    @Test fun olderArtworkRoundTripAndSafePaths() {
        val encoded = "$id|0.25|0.75|1.5"
        val original = Options.read(mapOf("settings_ota_artwork" to encoded))
        assertEquals(encoded, original.change(Option.ResizeAccount, 1).artwork?.encode())
        assertTrue(original.on(Option.OtaArtwork))
        assertFalse(original.withArtwork(null).on(Option.OtaArtwork))
        assertNull(OtaArtwork.parse("../$encoded"))
        assertNull(OtaArtwork.parse("$id|0.2|NaN|1.0"))
        assertNull(OtaArtwork.parse(true))
        assertEquals(OtaCrop(0f, 1f, 4f), OtaArtwork.parse("$id|-1|2|9")?.crop)
        assertEquals(100, Option.AccountPercent.read(mapOf(Option.AccountPercent.key to 151)))
    }

    @Test fun focalPointAndPanningStayInBounds() {
        val enlarged = OtaCrop().transform(200, 100, 200, 100, 50f, 25f, 0f, 0f, 2f)
        assertEquals(OtaCrop(.25f, .25f, 2f), enlarged)
        assertEquals(OtaCrop(1f, 0f, 4f), enlarged.transform(200, 100, 200, 100, 25f, 25f, -600f, 500f, 3f))
        assertEquals(OtaCrop(), enlarged.transform(200, 100, 200, 100, 0f, 0f, 0f, 0f, .1f))
    }

    @Test fun superResolutionThermalBypassRequiresSafeDisplayState() {
        assertTrue(canBypassSuperResolution(supported = true, screenOn = true, lowPower = false, split = false, throttled = false))
        assertFalse(canBypassSuperResolution(supported = false, screenOn = true, lowPower = false, split = false, throttled = false))
        assertFalse(canBypassSuperResolution(supported = true, screenOn = false, lowPower = false, split = false, throttled = false))
        assertFalse(canBypassSuperResolution(supported = true, screenOn = true, lowPower = true, split = false, throttled = false))
        assertFalse(canBypassSuperResolution(supported = true, screenOn = true, lowPower = false, split = true, throttled = false))
        assertFalse(canBypassSuperResolution(supported = true, screenOn = true, lowPower = false, split = false, throttled = true))
    }

    @Test fun videoAssistantThermalBypassKeepsEffectsIndependent() {
        assertEquals(0, videoAssistantSwitchValue(VIDEO_SR_THERMAL_KEY, 1, bypassSr = true, bypassColor = false))
        assertEquals(1, videoAssistantSwitchValue(VIDEO_SR_KEY, 1, bypassSr = true, bypassColor = false))
        assertEquals(0, videoAssistantSwitchValue(VIDEO_SR_KEY, 0, bypassSr = true, bypassColor = false))
        assertEquals(0, videoAssistantSwitchValue(VIDEO_COLOR_KEY, 1, bypassSr = true, bypassColor = false))

        assertEquals(0, videoAssistantSwitchValue(VIDEO_SR_THERMAL_KEY, 1, bypassSr = false, bypassColor = true))
        assertEquals(0, videoAssistantSwitchValue(VIDEO_SR_KEY, 1, bypassSr = false, bypassColor = true))
        assertEquals(1, videoAssistantSwitchValue(VIDEO_COLOR_KEY, 1, bypassSr = false, bypassColor = true))
        assertEquals(0, videoAssistantSwitchValue(VIDEO_COLOR_KEY, 0, bypassSr = false, bypassColor = true))

        assertEquals(0, videoAssistantSwitchValue(VIDEO_SR_THERMAL_KEY, 1, bypassSr = true, bypassColor = true))
        assertEquals(1, videoAssistantSwitchValue(VIDEO_SR_KEY, 1, bypassSr = true, bypassColor = true))
        assertEquals(1, videoAssistantSwitchValue(VIDEO_COLOR_KEY, 1, bypassSr = true, bypassColor = true))

        assertEquals(1, videoAssistantSwitchValue(VIDEO_SR_THERMAL_KEY, 1, bypassSr = false, bypassColor = false))
        assertEquals(7, videoAssistantSwitchValue("other_key", 7, bypassSr = true, bypassColor = false))
    }

    @Test fun videoThermalOverrideMasksOnlyDuringDecisionAndRestoresGenuineState() {
        class Holder(@JvmField var flag: Boolean)
        val holder = Holder(true)
        val other = Holder(true)
        val override = VideoThermalOverride(Holder::class.java.getDeclaredField("flag"))

        assertTrue(override.decide(holder, enabled = false) {
            assertTrue(holder.flag)
            assertTrue(override.observed(holder, true))
            holder.flag
        })

        val seenInside = override.decide(holder, enabled = true) {
            assertFalse(holder.flag)
            assertTrue(override.observed(other, true))
            assertFalse(override.observed(holder, true))
            override.decide(holder, enabled = true) {
                assertFalse(holder.flag)
                true
            }
        }
        assertTrue(seenInside)
        assertTrue(holder.flag)

        holder.flag = false
        override.decide(holder, enabled = true) {
            assertFalse(override.observed(holder, true))
        }
        assertTrue(holder.flag)

        override.decide(holder, enabled = true, genuineAfter = { false }) {
            assertFalse(holder.flag)
        }
        assertFalse(holder.flag)

        holder.flag = true
        assertThrows(IllegalStateException::class.java) {
            override.decide(holder, enabled = true) {
                assertFalse(holder.flag)
                error("boom")
            }
        }
        assertTrue(holder.flag)
    }
}
