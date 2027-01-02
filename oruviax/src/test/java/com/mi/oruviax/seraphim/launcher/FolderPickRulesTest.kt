package com.mi.oruviax.seraphim.launcher

import com.mi.oruviax.seraphim.launcher.FolderPickRules.Entry
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderPickRulesTest {
    private fun app(key: String, place: String, label: String = key) = Entry(key, label, place)
    private fun offer(home: List<Entry<String, String>>, drawer: List<Entry<String, String>>, taken: Set<String> = emptySet()) =
        FolderPickRules.offer(home, drawer, taken, naturalOrder<String>()).map { it.key to it.place }

    @Test
    fun anIconOnTheHomeScreenIsMovedInsteadOfCopied() {
        assertEquals(listOf("camera" to "home", "maps" to "drawer"),
            offer(listOf(app("camera", "home")), listOf(app("maps", "drawer"), app("camera", "drawer"))))
    }

    @Test
    fun appsOfThisFolderAreNotOffered() {
        assertEquals(listOf("maps" to "drawer"),
            offer(listOf(app("camera", "home")), listOf(app("maps", "drawer"), app("camera", "drawer")), setOf("camera")))
    }

    @Test
    fun clonesStayApartAndNamelessItemsAreLeftOut() {
        assertEquals(listOf("chat/0" to "home", "chat/999" to "home"),
            offer(listOf(app("chat/0", "home", "Chat"), app("chat/999", "home", "Chat"), app("loading", "home", " ")), emptyList()))
    }

    @Test
    fun theNewestAppIsOnTheLastPage() {
        assertEquals(listOf(0, 0, 0, 1, 1, 2), listOf(0, 1, 9, 10, 18, 19).map { FolderPickRules.lastPage(it, 9) })
        assertEquals(0, FolderPickRules.lastPage(5, 0))
    }
}
