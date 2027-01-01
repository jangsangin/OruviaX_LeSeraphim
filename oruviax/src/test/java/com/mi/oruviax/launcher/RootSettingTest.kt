package com.mi.oruviax.launcher

import com.mi.oruviax.launcher.pages.LeftScreen
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class RootSettingTest {
    @Test fun providerHasPriorityAndFailedReadsFallBackOnce() {
        var reads = 0
        fun fallback(): Boolean { reads++; return true }
        assertEquals(false, readSystemSetting({ false }, ::fallback))
        assertEquals(true, readSystemSetting({ true }, ::fallback))
        assertEquals(0, reads)
        assertEquals(true, readSystemSetting({ decodeSettingFlag(null) }, ::fallback))
        assertEquals(true, readSystemSetting({ decodeSettingFlag("invalid") }, ::fallback))
        assertEquals(true, readSystemSetting({ throw SecurityException() }, ::fallback))
        assertEquals(true, readSystemSetting({ throw IllegalStateException() }, ::fallback))
        assertEquals(4, reads)
    }

    @Test(expected = CancellationException::class)
    fun cancellationNeverStartsAnotherRead() {
        readSystemSetting<Boolean>({ throw CancellationException() }) { error("unexpected fallback") }
    }

    @Test fun missingProviderValueNeedsConfirmationAndWritesRequireExactReadback() {
        assertNull(decodeSettingFlag("null"))
        assertNull(confirmedSettingFlag("", null, "null"))
        assertEquals(false, confirmedSettingFlag("null", null, "null"))
        assertEquals(true, confirmedSettingFlag("1", true, "null"))
        assertEquals(false, confirmedSettingFlag("null", false, "null"))
        assertEquals(false, confirmedSettingFlag("3", false, "3"))
        assertNull(confirmedSettingFlag("3", false, "null"))
        assertNull(confirmedSettingFlag("0", false, "3"))
        assertNull(confirmedSettingFlag("null", true, "null"))
    }

    @Test fun leftScreenNeedsBothValuesAndRecognizesExplicitlyUnsetKeys() {
        assertNull(LeftScreen.decode("0", null))
        assertNull(LeftScreen.decode("1", "bad"))
        assertNull(LeftScreen.decode("bad", "0"))
        assertNull(LeftScreen.decode(null, "1"))
        assertEquals(LeftScreen.Default, LeftScreen.decode("null", "null", fromShell = true))
        assertEquals(LeftScreen.Disabled, LeftScreen.decode("1", "0"))
        assertEquals(LeftScreen.Shelf, LeftScreen.decode("1", "1"))
        assertEquals(LeftScreen.Default, LeftScreen.decode("2", "1"))
    }
}
