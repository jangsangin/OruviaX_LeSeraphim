package com.mi.oruviax.seraphim.refresh

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class SettingsRefreshRateSelectionContractTest {
    @Test fun legacyReadingIsBlockedBeforeOemCanWrite144AndOtherModesUseOriginalLogic() {
        val hook = source("SettingsRefreshRateSelectionHooker")
            .substringAfter("prefix + \"default-high\"").substringBefore("prefix + \"persisted-choice\"")
        assertTrue(hook.contains("before = fun(param: HookCall)"))
        assertTrue(hook.contains("RefreshRateSettings.unlocked(), requestedMode"))
        assertTrue(hook.contains("param.result = SettingsRefreshRateSelectionRules.DEFAULT_HIGH_MODE"))
    }

    @Test fun readsPersistedChoiceWithoutWritingOverManualSelections() {
        val hook = source("SettingsRefreshRateSelectionHooker")
        assertTrue(hook.contains("if (!RefreshRateSettings.unlocked()) return"))
        assertTrue(hook.contains("Settings.Secure.getInt("))
        assertTrue(hook.contains("if (stored > 0) param.result = stored"))
        assertFalse(hook.contains("Settings.Secure.put"))
        assertFalse(hook.contains("setChoiceModeRate"))
        assertTrue(hook.contains("ModernHookRegistry.unhookPrefix(prefix)"))
    }

    private fun source(name: String): String =
        File("src/main/java/com/mi/oruviax/seraphim/refresh/$name.kt").readText().replace("\r\n", "\n")
}
