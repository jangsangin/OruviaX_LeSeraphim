package com.mi.oruviax.ui

import com.mi.oruviax.R
import com.mi.oruviax.diagnostics.configFeatureLabels
import com.mi.oruviax.scopes.*
import com.mi.oruviax.scopes.Target
import org.junit.Assert.*
import org.junit.Test

class AppCustomizationTest {
    @Test fun backgroundServicesDoNotReceivePresentationHooks() {
        assertTrue(receivesAppHooks(Hosts.Browser, Hosts.Browser, true, Hosts.Browser))
        assertFalse(receivesAppHooks(Hosts.Browser, "${Hosts.Browser}:downloads", true, Hosts.Browser))
        assertTrue(receivesAppHooks(Hosts.Wallet, Hosts.Wallet, true, Hosts.Wallet))
        assertFalse(receivesAppHooks(Hosts.Wallet, "${Hosts.Wallet}:nfchost", true, Hosts.Wallet))
        assertFalse(receivesAppHooks(Hosts.Wallet, "${Hosts.Wallet}:plugin", true, Hosts.Wallet))
        assertTrue(receivesAppHooks(Hosts.Keyboard, Hosts.Keyboard, true, Hosts.Keyboard))
        assertTrue(receivesAppHooks(Hosts.Keyboard, "${Hosts.Keyboard}:ime", true, Hosts.Keyboard))
        assertFalse(receivesAppHooks(Hosts.Keyboard, "${Hosts.Keyboard}:feedback", true, Hosts.Keyboard))
    }

    @Test fun everySwitchHasOnePageSearchResultAndScope() {
        val all = scopedSearchTargets()
        val catalog = featureOptionTitles()
        for ((feature, target, count) in listOf(
            Triple(ONextBoxFeature.Browser, Target.Browser, 24),
            Triple(ONextBoxFeature.Wallet, Target.Wallet, 10),
            Triple(ONextBoxFeature.Keyboard, Target.Keyboard, 20),
        )) {
            val rows = catalog.getValue(feature.title)
            assertEquals(count, rows.size)
            assertEquals(Option.entries.filter { target in it.needs && !it.keyboardValue }.toSet(),
                rows.map { it.first }.toSet())
            val state = AppSettingsState(connected = true, loaded = true, packages = target.names.toSet())
            for ((switch, title) in rows) {
                assertFalse(state.options.on(switch))
                assertTrue(state.editable(switch))
                assertFalse(state.copy(packages = emptySet()).editable(switch))
                val item = all.single { it.title == title }
                assertEquals(feature, item.feature)
                assertEquals(feature, item.page.preview)
                assertTrue(item.aliases.isNotBlank())
            }
        }
        assertEquals(ONextBoxFeature.Wallet, all.single { it.title == R.string.wallet_art }.feature)
    }

    @Test fun keyboardValuesStayIndependentOfSwitchesAndRestoreByKey() {
        val labels = configFeatureLabels()
        assertEquals(8, keyboardSliders.size)
        assertEquals(Option.entries.filter { it.keyboardValue }.toSet(), keyboardSliderOwners.keys)
        for ((switch, value) in keyboardSliders) {
            assertEquals(switch, keyboardSliderOwners[value])
            assertEquals(labels.getValue(switch.key), labels.getValue(value.key))
            assertTrue(value.default in value.range)
            val saved = if (value.default == value.range.last) value.range.first else value.range.last
            val options = Options.read(mapOf(switch.key to true, value.key to saved))
            assertTrue(options.on(switch))
            assertEquals(saved, options.change(switch, 0)[value])
            assertEquals(value.default, options.change(value, -1)[value])
            assertEquals(value.default, value.read(mapOf(value.key to "invalid")))
        }
    }

    @Test fun cardPhotosArePrivatePerCardAndNeverReplaceSettingsArtwork() {
        val id1 = "a".repeat(64)
        val id2 = "b".repeat(64)
        val choices = cardChoices(mapOf(id2 to "Card", id1 to "Card", "other" to "Unknown"))
        assertEquals(listOf(id1 to "Card · aaaaaa", id2 to "Card · bbbbbb"), choices)
        val photo = OtaArtwork("d068ded9-1681-42fe-af43-2c06ccc32dd1", OtaCrop(.1f, .8f, 2f))
        val key = WalletArtwork.key(id1)
        val stored = mapOf(key to photo.encode(), WalletArtwork.PREVIOUS to photo.encode(),
            WalletArtwork.key(id2) to "not a photo", "wallet_art_card_../" to photo.encode())
        val cards = WalletArtwork.read(stored)
        assertEquals(mapOf(key to photo, WalletArtwork.PREVIOUS to photo), cards)
        assertNull(Options.read(stored).artwork)
        val state = AppSettingsState(connected = true, packages = setOf(Hosts.Wallet), cardArt = cards)
        assertEquals(photo.encode(), state.extra(key))
        assertTrue(state.cardEditable(key))
        assertFalse(state.cardEditable(WalletArtwork.PREVIOUS))
        assertFalse(state.copy(savingCards = setOf(key)).cardEditable(key))
        assertTrue(state.copy(savingCards = setOf(key)).cardEditable(WalletArtwork.key(id2)))
        assertFalse(state.copy(packages = setOf(Hosts.Settings)).cardEditable(key))
    }
}
