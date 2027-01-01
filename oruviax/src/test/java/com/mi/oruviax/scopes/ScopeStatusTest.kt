package com.mi.oruviax.scopes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScopeStatusTest {
    private fun state(vararg packages: String, connected: Boolean = true) =
        AppSettingsState(loaded = true, connected = connected, packages = packages.toSet())

    @Test fun namesTheAppThatIsNotTicked() {
        assertEquals(ScopeProblem.NotTicked(listOf(Hosts.AppDetail)), state(Hosts.Stdsp).problem(Option.AppDetailRemoveAds))
        assertNull(state(Hosts.AppDetail).problem(Option.AppDetailRemoveAds))
    }

    @Test fun aLostConnectionIsNotReportedAsAScope() {
        assertEquals(ScopeProblem.NotConnected, state(Hosts.AppDetail, connected = false).problem(Option.AppDetailRemoveAds))
    }

    @Test fun regionalVariantsAreAlternativesAndNeedsAreCumulative() {
        assertNull(state(Hosts.ThemeAlt).problem(Option.Vip))
        assertEquals(ScopeProblem.NotTicked(listOf(Hosts.System)), state(Hosts.Clones).problem(Option.CloneApps))
    }

    @Test fun agreesWithEditableForEveryOption() {
        for (packages in listOf(emptyArray(), arrayOf(Hosts.System), Option.entries.flatMap { it.needs.toList() }.flatMap { it.names.toList() }.toTypedArray()))
            // An option without a target is a root setting and never goes through LSPosed.
            for (key in Option.entries.filter { it.needs.isNotEmpty() }) assertEquals(key.key, state(*packages).editable(key), state(*packages).problem(key) == null)
    }
}
