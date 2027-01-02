package com.mi.oruviax.seraphim.launcher

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

@Suppress("unused", "UNUSED_PARAMETER")
class LauncherFolderDeleteTest {
    private class Info

    /** Launcher 17.6.5 has both: the one without a result only takes the view away after its animation. */
    private class Launcher {
        fun c1(view: View?, info: Info?, end: Runnable?, reason: String?, caller: String?, a: Boolean, b: Boolean, c: Boolean) = Unit
        fun s1(view: View?, info: Info?, end: Runnable?, reason: String?, caller: String?, a: Boolean, b: Boolean, c: Boolean) = true
        fun a0(view: View?, info: Info?) = Unit
    }

    private class Ambiguous {
        fun a(view: View?, info: Info?, end: Runnable?, reason: String?, caller: String?, a: Boolean, b: Boolean, c: Boolean) = true
        fun b(view: View?, info: Info?, end: Runnable?, reason: String?, caller: String?, a: Boolean, b: Boolean, c: Boolean) = true
    }

    @Test
    fun theRemovalIsFoundWithoutItsName() {
        assertEquals("s1", LauncherFolderDelete.removal(Launcher::class.java, Info::class.java).name)
    }

    @Test
    fun aGuessIsNeverCalled() {
        assertThrows(IllegalArgumentException::class.java) {
            LauncherFolderDelete.removal(Ambiguous::class.java, Info::class.java)
        }
    }
}
