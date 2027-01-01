package com.mi.oruviax.scopes

import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.ui.RestartTarget
import com.mi.oruviax.ui.ScopeAction
import com.mi.oruviax.ui.featureOptionTitles
import com.mi.oruviax.ui.scopeActionNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiScopeTest {
    private val candidates = scopedAppPackages + setOf(Hosts.Ui, Hosts.System, Hosts.Telephony,
        Hosts.SharedPower, "com.heytap.speechassist", "unknown")

    @Test fun everyPageCoversItsOptionsOrdinaryAppHosts() {
        val protected = setOf(Target.Framework, Target.Ui, Target.Telephony, Target.Athena)
        for ((title, rows) in featureOptionTitles()) {
            val required = rows.flatMap { (option, _) -> option.needs.toList() }.toSet() - protected
            if (required.isEmpty()) continue
            val page = RestartTarget.entries.single { it.feature.title == title }
            assertEquals("Unmapped hosts for $page", emptySet<Target>(), required - page.hostsFor("OnePlus").toSet())
        }
    }

    @Test fun bothActionsFollowTheActualHostsOfEachPage() {
        val groups = mapOf(
            RestartTarget.Permission to listOf(Hosts.Permission, Hosts.SafeCenter, Hosts.Controller,
                Hosts.ControllerAlt, Hosts.Settings),
            RestartTarget.Updater to listOf(Hosts.Updater, Hosts.SystemFiles),
            RestartTarget.Wallpapers to listOf(Hosts.Wallpapers, Hosts.ColorEngine),
            RestartTarget.AppInstaller to listOf(Hosts.AppDetail, Hosts.Stdsp),
            RestartTarget.QuickApp to listOf(Hosts.QuickApp, LAUNCHER_PACKAGE, Hosts.AssistantScreen),
            RestartTarget.Assistant to listOf(Hosts.GoogleApp, Hosts.Settings, LAUNCHER_PACKAGE),
            RestartTarget.Esim to listOf(Hosts.Esim, Hosts.EsimAlt),
        )
        for (action in ScopeAction.entries) {
            for ((page, expected) in groups) {
                assertEquals(expected, scopeActionNames(page, action, candidates, "ONEPLUS"))
                for (pkg in expected) {
                    assertEquals(listOf(pkg), scopeActionNames(page, action, setOf(pkg, Hosts.Ui), "OnePlus"))
                }
            }
            assertEquals(listOf(Hosts.Wallpapers, Hosts.ColorEngine, LAUNCHER_PACKAGE),
                scopeActionNames(RestartTarget.Wallpapers, action, candidates, "OPPO"))
        }
    }

    @Test fun sharedHostsAreConfirmedOnceAndNoUnrelatedPackagesAreAdded() {
        for (action in ScopeAction.entries) {
            val names = scopeActionNames(null, action, candidates)
            val expected = if (action == ScopeAction.Restart) scopedAppPackages else scopedApkPackages
            assertEquals(expected, names.toSet())
            assertEquals(expected.size, names.size)
            assertTrue(scopeActionNames(RestartTarget.Permission, action, setOf(Hosts.Ui, Hosts.System)).isEmpty())
            assertEquals(listOf(Hosts.Settings), scopeActionNames(RestartTarget.Settings, action, candidates))
            assertEquals(listOf(LAUNCHER_PACKAGE), scopeActionNames(RestartTarget.Desktop, action, candidates))
        }
    }

    @Test fun systemUiIsRestartedOnlyByAnExplicitPageRequest() {
        val expected = listOf(Hosts.Ui, Hosts.Settings, LAUNCHER_PACKAGE, Hosts.Direct, Hosts.Metis)
        for (action in ScopeAction.entries) {
            assertEquals(expected, scopeActionNames(RestartTarget.SystemUi, action, candidates))
            for (pkg in expected) assertEquals(listOf(pkg),
                scopeActionNames(RestartTarget.SystemUi, action, setOf(pkg, Hosts.System, Hosts.Telephony)))
        }
        val uiOnly = setOf(Hosts.Ui, Hosts.System)
        assertTrue(scopeActionNames(null, ScopeAction.Restart, uiOnly).isEmpty())
        assertEquals(listOf(Hosts.Ui), scopeActionNames(null, ScopeAction.Reoptimize, uiOnly))
        assertTrue(RestartTarget.entries.filter { it != RestartTarget.SystemUi }.all {
            scopeActionNames(it, ScopeAction.Restart, uiOnly).isEmpty()
        })
    }

    @Test fun onlyTheBatteryUiProcessCanStandInForAnApkAndOnlyForRestart() {
        val names = setOf(Hosts.BatteryUi, "${Hosts.Settings}:background", Hosts.SharedPower)
        assertEquals(listOf(Hosts.BatteryUi), scopeActionNames(null, ScopeAction.Restart, names))
        assertTrue(scopeActionNames(null, ScopeAction.Reoptimize, names).isEmpty())
    }
}
