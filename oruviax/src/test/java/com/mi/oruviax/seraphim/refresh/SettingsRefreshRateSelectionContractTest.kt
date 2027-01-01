package com.mi.oruviax.seraphim.refresh

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class SettingsRefreshRateSelectionContractTest {
    @Test fun legacyReadingIsBlockedBeforeOemCanWrite144AndOtherModesUseOriginalLogic() {
        val hook = source("SettingsRefreshRateHooker")
            .substringAfter("around(legacy144)").substringBefore("around(choice)")
        assertEquals(hook.indexOf("call.proceed()"), hook.indexOf("return@around call.proceed()") + "return@around ".length)
        assertTrue(hook.contains("app.unlocksRates(), mode"))
        assertTrue(hook.contains("{\n            SettingsRefreshRateSelectionRules.DEFAULT_HIGH_MODE\n        } else call.proceed()"))
    }

    @Test fun readsPersistedChoiceWithoutWritingOverManualSelections() {
        val hook = source("SettingsRefreshRateHooker")
        assertTrue(hook.contains("!app.unlocksRates()) return@around call.proceed()"))
        assertTrue(hook.contains("Settings.Secure.getInt("))
        assertTrue(hook.contains("if (stored > 0) stored else call.proceed()"))
        assertFalse(hook.contains("Settings.Secure.put"))
        assertFalse(hook.contains("setChoiceModeRate"))
        assertTrue(hook.contains("together { keepChosenRate(utils) }"))
    }

    private fun source(name: String): String =
        File("src/main/java/com/mi/oruviax/seraphim/refresh/$name.kt").readText().replace("\r\n", "\n")
}
