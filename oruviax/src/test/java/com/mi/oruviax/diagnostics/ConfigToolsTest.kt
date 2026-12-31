package com.mi.oruviax.diagnostics

import com.mi.oruviax.launcher.DISSOLVE_KEY
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.layout.APPLY_KEY
import com.mi.oruviax.launcher.layout.GRID_KEY
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.scopes.LEGACY_SETTINGS_ENTRY
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.seraphim.SERAPHIM_GROUP
import com.mi.oruviax.seraphim.SeraphimKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ConfigToolsTest {
    @get:Rule val folder = TemporaryFolder()
    private val packages = "launcher_hide_recent_apps_packages"
    private val home = mapOf(DISSOLVE_KEY to true, GRID_KEY to "1:4:7", packages to setOf("com.example.one", "android"))
    private val apps = mapOf(Option.SettingsPosition.key to 2, Option.SettingsIcon.key to 1)
    private val settings: ConfigGroups = mapOf(LAUNCHER_GROUP to home, APP_GROUP to apps,
        SERAPHIM_GROUP to mapOf(SeraphimKeys.ShadeTheme.key to "dark", SeraphimKeys.ControlCentre.key to true))
    private val defaults: ConfigGroups = configGroups.associateWith { emptyMap() }

    @Test fun legacySelectionsAreNormalizedAndActionsAreNeverReplayed() {
        val legacy = mapOf(Option.GameSkin.key to "genshin-hutao", Option.MtManager.key to "bin.mt.plus",
            "permission_launch_reset_once" to "previous action", "system_display_density_request" to "pending")
        val expected = mapOf(Option.GameSkin.key to 3, Option.MtManager.key to true)
        assertEquals(expected, ConfigValuesPolicy.capture(APP_GROUP, legacy))
        assertEquals(ConfigTools.receipt(APP_GROUP, expected), ConfigTools.receipt(APP_GROUP, legacy))
        assertThrows(IllegalArgumentException::class.java) {
            ConfigValuesPolicy.capture(APP_GROUP, mapOf(Option.MtManager.key to "com.example.other"))
        }
    }

    @Test fun onlyFeatureValuesAffectReceipts() {
        val extra = mapOf(APPLY_KEY to "pending command", "developer_debug" to true,
            "__session" to "private", "launcher_unknown" to 123)
        val reordered = home.toList().reversed().toMap() + (packages to linkedSetOf("android", "com.example.one"))
        assertEquals(home, ConfigValuesPolicy.capture(LAUNCHER_GROUP, home + extra))
        assertEquals(ConfigTools.receipt(LAUNCHER_GROUP, home), ConfigTools.receipt(LAUNCHER_GROUP, reordered + extra))
        assertNotEquals(ConfigTools.receipt(LAUNCHER_GROUP, home), ConfigTools.receipt(LAUNCHER_GROUP, home - packages))
        assertNotEquals(ConfigTools.receipt(APP_GROUP, apps), ConfigTools.receipt(APP_GROUP, emptyMap<String, Any>()))
        val legacy = mapOf(LEGACY_SETTINGS_ENTRY to true)
        assertEquals(legacy, ConfigValuesPolicy.capture(APP_GROUP, legacy))
    }

    @Test fun encodePreservesTypesAndExportRedactsText() {
        val actual = ConfigCodec.parse(37, ConfigCodec.document(settings, backup = true))
        assertEquals(ConfigSnapshot(37, settings, true), actual)
        val text = ConfigCodec.document(settings, backup = false, redact = true)
        assertFalse(text.contains("com.example.one"))
        assertFalse(text.contains("1:4:7"))
        assertTrue(text.contains(Option.SettingsPosition.key))
        assertThrows(IllegalArgumentException::class.java) { ConfigCodec.parse(37, text) }
    }

    @Test fun malformedOrUnknownFieldsCannotBecomeRestoreCommands() {
        for (bad in listOf(mapOf(APPLY_KEY to "migration"), mapOf("developer_test" to true),
            mapOf(GRID_KEY to "1:12:22"), mapOf(packages to setOf("not a package")))) {
            val payload = ConfigCodec.document(settings + (LAUNCHER_GROUP to bad), backup = false)
            assertThrows(IllegalArgumentException::class.java) { ConfigCodec.parse(1, payload) }
        }
        val invalid = mapOf(Option.SettingsPosition.key to 100)
        assertThrows(IllegalArgumentException::class.java) { ConfigValuesPolicy.capture(APP_GROUP, invalid) }
    }

    @Test fun archiveCapsBothManualAndAutomaticSnapshotsAndCanDelete() {
        val archive = ConfigArchive(folder.root)
        repeat(12) { archive.save(settings, backup = it == 11) }
        val saved = archive.list()
        assertEquals(10, saved.size)
        assertTrue(saved.first().backup)
        assertEquals(10, saved.map { it.id }.distinct().size)
        assertTrue(saved.all { it.values == settings })
        archive.delete(saved[1].id)
        assertEquals(saved - saved[1], archive.list())
    }

    @Test fun partialFailureAfterMutatingBothGroupsRestoresPriorValues() {
        val live = defaults.toMutableMap()
        assertThrows(IllegalStateException::class.java) {
            applyConfig(defaults, settings, false, live::getValue) { key, old, next ->
                assertEquals(old, live.put(key, next))
                if (key == APP_GROUP && next.isNotEmpty()) error("failed commit after cache update")
            }
        }
        assertEquals(defaults, live)
    }

    @Test fun stalePreviewNeverOverwritesAMoreRecentEdit() {
        val live = defaults.toMutableMap()
        val external = mapOf(Option.SettingsPosition.key to 3)
        assertThrows(ConfigChanged::class.java) {
            applyConfig(defaults, settings, false, live::getValue) { key, _, next ->
                live[key] = next
                live[APP_GROUP] = external
            }
        }
        assertEquals(defaults + (APP_GROUP to external), live)
    }

    @Test fun rollbackNeverReplacesAnotherWritersChanges() {
        val live = defaults.toMutableMap()
        val external = mapOf(DISSOLVE_KEY to false)
        assertThrows(ConfigRollbackFailed::class.java) {
            applyConfig(defaults, settings, false, live::getValue) { key, _, _ -> live[key] = external }
        }
        assertEquals(external, live[LAUNCHER_GROUP])
    }

    @Test fun resyncRepublishesOnlyWhatWasRead() {
        val touched = mutableListOf<String>()
        applyConfig(settings, settings, true, settings::getValue) { key, old, next ->
            assertEquals(old, next)
            touched += key
        }
        assertEquals(configGroups, touched)
        assertEquals(7, configDifferences(settings, defaults).size)
        assertTrue(configDifferences(settings, settings).isEmpty())
    }

    @Test fun snapshotFromBeforeTheForkGroupStillOpens() {
        val old = ConfigCodec.document(settings, backup = false).let { text ->
            val at = text.indexOf(",\"$SERAPHIM_GROUP\"")
            text.substring(0, at) + "}}"
        }
        assertEquals(settings + (SERAPHIM_GROUP to emptyMap()), ConfigCodec.parse(1, old).values)
    }
}
