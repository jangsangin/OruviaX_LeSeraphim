package com.mi.oruviax.diagnostics

import com.mi.oruviax.launcher.DISSOLVE_KEY
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.ui.AppLanguage
import com.mi.oruviax.ui.systemui.HIDE_EMERGENCY
import com.mi.oruviax.ui.systemui.UiCatalog
import com.mi.oruviax.ui.systemui.UiKind
import org.junit.Assert.*
import org.junit.Test

class TransferCodecTest {
    private fun parse(text: String) = TransferCodec.read(text.byteInputStream())
    private val old = """
        {"version":1,"packageName":"com.mi.onextbox","exportedAt":1000,"preferences":{
            "onextbox_prefs":{"app_language":{"type":"string","value":"zh-TW"}},
            "lsp_features":{
                "launcher_taskbar_search_box":{"type":"boolean","value":true},
                "keyboard_blur_radius_value":{"type":"int","value":123},
                "browser_remove_ads":{"type":"boolean","value":false},
                "launcher_hide_recent_apps_packages":{"type":"string_set","value":["com.example.first","com.example.second"]},
                "launcher_grid_apply_request":{"type":"string","value":"obsolete"},
                "gone":{"type":"float","value":0.1}
            },"touch_sampling_page":{"obsolete":{"type":"long","value":100}}
        }}
    """.trimIndent()

    @Test fun onextboxAndItsPredecessorAreSparseTypedPatches() {
        for (source in listOf(old, old.replace("com.mi.onextbox", "com.mi.fluidbox"))) {
            val plan = parse(source)
            assertEquals(AppLanguage.TraditionalChinese, plan.language)
            assertTrue(plan.legacy)
            assertEquals(mapOf("launcher_taskbar_search_box" to 1,
                "launcher_hide_recent_apps_packages" to setOf("com.example.first", "com.example.second")),
                plan.groups[LAUNCHER_GROUP])
            assertEquals(mapOf(Option.KeyboardBlurRadiusValue.key to 123, Option.BrowserRemoveAds.key to false),
                plan.groups[APP_GROUP])
            assertEquals(plan, TransferCodec.read(TransferCodec.encode(plan).inputStream()))
        }
    }

    @Test fun currentFormatKeepsTypesAndEmptyGroups() {
        val color = UiCatalog.fields.values.first { it.kind == UiKind.Color }.key
        val plan = TransferPlan(mapOf(
            APP_GROUP to mapOf<String, Any>(color to 0xff45cc21L, Option.KeyboardBlurRadiusValue.key to 69),
            LAUNCHER_GROUP to mapOf(DISSOLVE_KEY to true,
                "launcher_hide_recent_apps_packages" to setOf("com.example.app")),
            "appearance" to mapOf("style" to "COUI", "materialSeed" to 0xff004411L),
            "feature_desk" to emptyMap(), "software_updates" to mapOf("startup" to false)
        ), language = AppLanguage.System)
        assertEquals(plan, TransferCodec.read(TransferCodec.encode(plan).inputStream()))
    }

    @Test fun unsupportedAndMalformedFilesCannotBecomeAReset() {
        val inputs = listOf(
            old.replace("com.mi.onextbox", "com.example"),
            old.replace("\"version\":1", "\"version\":2"),
            old.replace("\"value\":123", "\"value\":2147483648"),
            old.replace("\"value\":false", "\"value\":\"false\""),
            old.replace("\"value\":123", "\"value\":12.3"),
            """{"packageName":"com.mi.onextbox","version":1,"preferences":{"lsp_features":{"gone":{"type":"int","value":1}}}}""",
            """{"packageName":"com.mi.oruviax","version":1,"preferences":{}}""",
            old + " ".repeat(TransferCodec.MAX_BYTES), old.dropLast(1),
        )
        for (text in inputs) assertThrows(Exception::class.java) { parse(text) }
    }

    @Test fun replaceMergeAndClearHaveSeparateSemantics() {
        val oldApp = mapOf(Option.WalletHome.key to true, Option.BrowserRemoveAds.key to true,
            Option.KeyboardMonet.key to true, HIDE_EMERGENCY to false)
        val original = mapOf(APP_GROUP to oldApp, LAUNCHER_GROUP to mapOf(DISSOLVE_KEY to true),
            "appearance" to mapOf("style" to "ORUVIA"))
        val native = TransferPlan(mapOf(APP_GROUP to mapOf(Option.WalletHome.key to false)))
        val granted = setOf(Hosts.Browser, Hosts.Wallet, LAUNCHER_PACKAGE)
        val (replaced, result) = transferTarget(original, native, granted)
        assertEquals(mapOf(Option.WalletHome.key to false, Option.KeyboardMonet.key to true,
            HIDE_EMERGENCY to false), replaced[APP_GROUP])
        assertEquals(1, result.skipped)
        assertEquals(original[LAUNCHER_GROUP], replaced[LAUNCHER_GROUP])
        val (merged, _) = transferTarget(original, native.copy(legacy = true), granted)
        assertEquals(oldApp + (Option.WalletHome.key to false), merged[APP_GROUP])
        assertTrue(transferTarget(original, null, emptySet()).first.values.all { it.isEmpty() })
    }

    @Test fun rollbackIncludesPreferencesAlreadyWrittenToTheDevice() {
        val original = linkedMapOf(APP_GROUP to mapOf(Option.WalletHome.key to true),
            "appearance" to mapOf("style" to "ORUVIA"), "software_updates" to mapOf("startup" to true))
        val current = original.toMutableMap<String, ConfigValues>()
        val target = transferTarget(original, null, emptySet()).first
        assertThrows(IllegalStateException::class.java) {
            applyConfig(original, target, false, current::getValue) { group, _, values ->
                current[group] = values
                if (group == "software_updates" && values.isEmpty()) error("simulated failure")
            }
        }
        assertEquals(original, current)
    }

    @Test fun privateFileReferencesAndPerDeviceConfirmationsStayOnDevice() {
        val id = "a".repeat(64)
        val plan = TransferPlan(mapOf(APP_GROUP to mapOf(
            Option.OtaArtwork.key to "private_image", "wallet_art_card_$id" to "private_image",
            HIDE_EMERGENCY to true, "systemui_block_hearing_safety_warning" to true,
            Option.PermissionClear.key to true, Option.WalletSurvey.key to true
        )))
        val exported = TransferCodec.encode(plan)
        assertFalse(exported.decodeToString().contains("private_image"))
        assertFalse(exported.decodeToString().contains(id))
        assertEquals(mapOf(Option.WalletSurvey.key to true),
            TransferCodec.read(exported.inputStream()).groups[APP_GROUP])
    }
}
