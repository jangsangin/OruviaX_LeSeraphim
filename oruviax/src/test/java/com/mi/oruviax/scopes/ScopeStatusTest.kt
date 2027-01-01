package com.mi.oruviax.scopes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScopeStatusTest {
    private fun state(vararg packages: String, connected: Boolean = true) =
        AppSettingsState(loaded = true, connected = connected, packages = packages.toSet())

    @Test fun namesTheAppThatIsNotTicked() {
        assertEquals(ScopeProblem.NotTicked(listOf(Hosts.AppDetail)), state(Hosts.Verifier).problem(Option.DetailAds))
        assertNull(state(Hosts.AppDetail).problem(Option.DetailAds))
    }

    @Test fun aLostConnectionIsNotReportedAsAScope() {
        assertEquals(ScopeProblem.NotConnected, state(Hosts.AppDetail, connected = false).problem(Option.DetailAds))
    }

    @Test fun regionalVariantsAreAlternativesAndNeedsAreCumulative() {
        assertNull(state(Hosts.ThemeAlt).problem(Option.Vip))
        assertEquals(ScopeProblem.NotTicked(listOf(Hosts.System)), state(Hosts.Clones).problem(Option.CloneApps))
    }

    @Test fun agreesWithEditableForEveryOption() {
        for (packages in listOf(emptyArray(), arrayOf(Hosts.System), Option.entries.flatMap { it.needs.toList() }.flatMap { it.names.toList() }.toTypedArray()))
            for (key in Option.entries) assertEquals(key.key, state(*packages).editable(key), state(*packages).problem(key) == null)
    }
}
