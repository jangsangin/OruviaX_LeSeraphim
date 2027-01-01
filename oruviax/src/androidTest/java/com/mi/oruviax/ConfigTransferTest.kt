package com.mi.oruviax

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mi.oruviax.diagnostics.StagedConfig
import com.mi.oruviax.diagnostics.TransferCodec
import com.mi.oruviax.diagnostics.TransferPlan
import com.mi.oruviax.diagnostics.applyConfig
import com.mi.oruviax.diagnostics.transferTarget
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.ui.*
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConfigTransferTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val legacy = """{"packageName":"com.mi.onextbox","version":1,"preferences":{
       "lsp_features":{"browser_remove_ads":{"type":"boolean","value":true},
          "launcher_taskbar_search_box":{"type":"boolean","value":true},
          "missing_feature":{"type":"int","value":9}}}}"""

    @Test fun validatedSelectionIsReusableAfterRecreationAndMayBeDiscarded() {
        val file = File.createTempFile("setup-transfer-", ".pending", rule.activity.cacheDir)
        val pending = StagedConfig(file)
        try {
            val plan = TransferCodec.read(legacy.byteInputStream())
            pending.write(plan)
            assertEquals(2, StagedConfig(file).count())
            assertEquals(plan, StagedConfig(file).read())
            assertFalse(file.readText().contains("missing_feature"))
            val device = mutableMapOf(APP_GROUP to mapOf<String, Any>(Option.WalletHome.key to true),
                LAUNCHER_GROUP to emptyMap())
            val untouched = device.toMap()
            val (target, _) = transferTarget(device, pending.read(), setOf(Hosts.Browser, LAUNCHER_PACKAGE))
            assertEquals(untouched, device)
            applyConfig(device.toMap(), target, false, device::getValue) { name, _, next -> device[name] = next }
            assertEquals(1, device.getValue(LAUNCHER_GROUP)["launcher_taskbar_search_box"])
            assertEquals(true, device.getValue(APP_GROUP)[Option.BrowserRemoveAds.key])
            assertEquals(true, device.getValue(APP_GROUP)[Option.WalletHome.key])
            val exported = TransferCodec.encode(TransferPlan(device))
            assertEquals(device, TransferCodec.read(exported.inputStream()).groups)
            pending.clear()
            assertNull(pending.read())
            assertNull(pending.count())
        } finally { pending.clear() }
    }

    @Test fun exportImportAndClearUseIndependentConfirmedActions() {
        val style = mutableStateOf(UiStyle.COUI)
        val plan = TransferCodec.read(legacy.byteInputStream())
        val preview = mutableStateOf<TransferPlan?>(null)
        var exports = 0
        var imports = 0
        var clears = 0
        rule.runOnUiThread {
            rule.activity.setContent {
                val variant = style.value
                val kit = variant.kit
                CompositionLocalProvider(LocalAppearance provides Appearance(style = variant)) {
                    kit.Theme(dark = variant != UiStyle.MD3E, accent = Accent.Default) {
                        CompositionLocalProvider(LocalPalette provides kit.palette) {
                            key(variant) {
                                kit.PageColumn(PaddingValues()) {
                                    TransferRows(kit, false, preview.value, export = { exports++ },
                                        pick = { preview.value = plan }, cancel = { preview.value = null },
                                        accept = { imports++; preview.value = null }, clear = { clears++ })
                                }
                            }
                        }
                    }
                }
            }
        }
        fun tap(action: String) = rule.onNodeWithTag("transfer-" + action, true).performClick()
        fun dialogButton(id: Int) = rule.onNode(hasText(rule.activity.getString(id)) and
            hasAnyAncestor(isDialog()) and hasClickAction())
        for ((n, variant) in UiStyle.entries.withIndex()) {
            rule.runOnIdle { style.value = variant }
            tap("export")
            rule.runOnIdle { assertEquals(n + 1, exports) }
            tap("import")
            dialogButton(R.string.cancel).performClick()
            rule.runOnIdle { assertEquals(n, imports) }
            tap("import")
            dialogButton(R.string.transfer_import).performClick()
            rule.runOnIdle { assertEquals(n + 1, imports) }
            tap("clear")
            dialogButton(R.string.cancel).performClick()
            rule.runOnIdle { assertEquals(n, clears) }
            tap("clear")
            dialogButton(R.string.transfer_clear).performClick()
            rule.runOnIdle { assertEquals(n + 1, clears) }
        }
    }
}
