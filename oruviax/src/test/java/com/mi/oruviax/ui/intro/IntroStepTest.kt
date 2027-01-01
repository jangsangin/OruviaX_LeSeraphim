package com.mi.oruviax.ui.intro

import com.mi.oruviax.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroStepTest {
    @Test fun routesAndFractionsMatchTheEightPages() {
        val pages = listOf(IntroStep.Language, IntroStep.Theme, IntroStep.Colors,
            IntroStep.Icons, IntroStep.Navigation, IntroStep.Agreements, IntroStep.Transfer, IntroStep.Permissions)
        var last = IntroStep.Mark
        for ((i, step) in pages.withIndex()) {
            assertEquals(step, last.next)
            assertEquals(last, step.previous)
            assertEquals((i + 1) / 8f, step.position / IntroStep.Permissions.position, 0f)
            assertEquals(step, IntroStep.restore(step.name, false))
            last = step
        }
        assertNull(last.next)
    }

    @Test fun oldInterruptedLanguagePageResumesWithoutSkippingOtherSteps() {
        assertEquals(IntroStep.Language, IntroStep.restore(null, true))
        assertEquals(IntroStep.Mark, IntroStep.restore(null, false))
        assertEquals(IntroStep.Mark, IntroStep.restore("unknown", false))
        assertEquals(IntroStep.Theme, IntroStep.restore("Theme", true))
    }

    @Test fun staleConsentCannotResumeEitherSensitivePage() {
        for (page in listOf(IntroStep.Transfer, IntroStep.Permissions)) {
            assertEquals(IntroStep.Agreements, page.withAgreement(false))
            assertEquals(page, page.withAgreement(true))
        }
    }

    @Test fun skipAndReplayNeverResurrectAnUnconfirmedImport() {
        IntroStep.entries.forEach { page ->
            val preview = IntroTransferState.restore(true, page, 3) { error("Replay touched disk") }
            assertTrue(preview.preview)
            assertFalse(preview.selected)
        }
        val skipped = IntroTransferState.restore(false, IntroStep.Permissions, null) { error("Read stale file") }
        assertEquals(R.string.intro_transfer_skip, skipped.transferLabel)
        assertFalse(skipped.selected)
        val missing = IntroTransferState.restore(false, IntroStep.Permissions, 4) { null }
        assertEquals(ImportPhase.Invalid, missing.phase)
        val changed = IntroTransferState.restore(false, IntroStep.Permissions, 4) { 3 }
        assertFalse(changed.selected)
        val restored = IntroTransferState.restore(false, IntroStep.Permissions, 4) { 4 }
        assertTrue(restored.selected)
        assertEquals(R.string.intro_next, restored.transferLabel)
        assertEquals(R.string.intro_finish, restored.finalLabel)
    }

    @Test fun fileOperationsBlockDoubleTapsAndFailedImportsCanRetry() {
        val ready = IntroTransferState.restore(false, IntroStep.Transfer, null) { 12 }
        assertTrue(ready.selected)
        assertEquals(12, ready.count)
        assertTrue(ready.copy(phase = ImportPhase.Reading).busy)
        assertTrue(ready.copy(phase = ImportPhase.Applying).busy)
        val failed = ready.copy(phase = ImportPhase.Failed)
        assertTrue(failed.selected)
        assertFalse(failed.busy)
        assertEquals(R.string.intro_transfer_retry, failed.finalLabel)
        assertFalse(ready.copy(phase = ImportPhase.Applied).selected)
    }
}
