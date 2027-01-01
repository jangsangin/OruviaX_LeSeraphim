package com.mi.oruviax.seraphim.refresh

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** OEM classes cannot run on the JVM; keep the writer, native UI and rollback boundaries explicit. */
class SettingsNativeRefreshRateMenuContractTest {
    @Test fun usesExistingToggleAndNativeWriterRatherThanInjectingModesOrPreferences() {
        val code = source()
        assertTrue(code.contains("app.unlocksRates()"))
        assertTrue(code.contains("apply.invoke(owner, SettingsRefreshRateMenuRules.RATE_90)"))
        assertFalse(code.contains("Settings.Secure.put"))
        assertFalse(code.contains("setOnPreferenceChangeListener"))
        assertFalse(code.contains("newInstance("))
        assertFalse(code.contains("choiceModeRateToWmsMode"))
    }

    @Test fun resolvesFullSignatureContractBeforeInstallingAnyHookAndCleansUpOnFailure() {
        val code = source()
        assertTrue(code.indexOf("val apply = method(") < code.indexOf("        around("))
        assertTrue(code.indexOf("val normalize = method(") < code.indexOf("        around("))
        assertTrue(code.contains("check(it.returnType == result)"))
        assertTrue(File("src/main/java/com/mi/oruviax/seraphim/refresh/SettingsRefreshRateHooker.kt").readText()
            .contains("together { native90Menu(utils) }"))
    }

    @Test fun stale90ChoiceNeverFallsThroughToNative120Fallback() {
        val selection = source().substringAfter("around(selection)")
            .substringBefore("around(classify)")
        assertTrue(selection.contains("if (call.getArg(2) != SettingsRefreshRateMenuRules.VALUE_90) return@around call.proceed()"))
        assertTrue(selection.indexOf("var applied = false") < selection.indexOf("if (!enabled(context))"))
        assertTrue(selection.indexOf("apply.invoke(") < selection.indexOf("applied = true"))
    }

    @Test fun nativeSelectionSummaryAndReturningToHighRemainConsistent() {
        val code = source()
        assertTrue(code.contains("around(classify)"))
        assertTrue(code.contains("currentRates.get(null)"))
        assertTrue(code.contains("setValue.invoke(menu, SettingsRefreshRateMenuRules.VALUE_90)"))
        assertTrue(code.contains("choice.invoke(null, context) == SettingsRefreshRateMenuRules.RATE_90"))
        assertTrue(code.contains("display.mode.spec(), display.supportedModes.map"))
    }

    private fun source(): String =
        File("src/main/java/com/mi/oruviax/seraphim/refresh/SettingsNativeRefreshRateMenu.kt").readText().replace("\r\n", "\n")
}
