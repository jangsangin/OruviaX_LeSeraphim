package com.mi.oruviax.scopes

import org.junit.Assert.*
import org.junit.Test

class WalletRulesTest {
    @Test fun optionsAreIndependentAndDefaultToOff() {
        val wallet = Option.entries.filter { it.key.startsWith("wallet_") }
        assertEquals(10, wallet.size)
        for (option in wallet) {
            assertEquals(0, option.read(emptyMap<String, Any>()))
            assertEquals(setOf(Target.Wallet), option.needs.toSet())
            val enabled = Options.read(mapOf(option.key to true))
            assertEquals(listOf(option), wallet.filter(enabled::on))
        }
    }

    @Test fun campaignRulesPreserveNativeControlsAndResultContent() {
        assertTrue("MALL_SKU_ALBUM" in WalletRules.promotions)
        assertFalse("CARD_LIST" in WalletRules.promotions)
        val layouts = WalletRules.layouts
        assertEquals(listOf("layout_operate"), layouts.getValue("layout_nfc_consume").children)
        assertEquals(Option.WalletSwipeShortcuts, layouts.getValue("layout_nfc_consume").option)
        assertEquals(listOf("banner_image"), layouts.getValue("activity_consume_complete").children)
        assertEquals(Option.WalletSwipeAds, layouts.getValue("layout_pay_attach_result").option)
        assertEquals(Option.WalletToolbar, layouts.getValue("fragment_quick_card_pkg").option)
        assertFalse(layouts.values.any { it.option == Option.WalletFeedback })
        assertTrue(WalletRules.isPromotionHolder("com.finshell.advertisement.FeedViewHolder"))
        assertTrue(WalletRules.isPromotionHolder("com.finshell.quickcardpkg.view.list.viewhold.QcpShortVideoBig"))
        assertFalse(WalletRules.isPromotionHolder("com.finshell.wallet.CardViewHolder"))
    }

    @Test fun anonymousSwipeRowsRemainSeparateAndAmbiguousThumbnailsStayNative() {
        val group = checkNotNull(WalletDisplayId.group("2", "metro", "交通卡"))
        assertTrue(WalletDisplayId.valid(group))
        assertFalse(WalletDisplayId.valid("../$group"))
        assertNull(WalletDisplayId.group("", "", ""))
        assertNotEquals(group, WalletDisplayId.group("3", "metro", "交通卡"))
        assertEquals(group, WalletDisplayId.group("2", "metro", "交通卡 1234"))
        val first = checkNotNull(WalletDisplayId.member(group, 10))
        val second = checkNotNull(WalletDisplayId.member(group, 11))
        assertNotEquals(first, second)
        assertNull(WalletDisplayId.member(group, 0))
        assertEquals(group, WalletDisplayId.assigned(group, null, null, false))
        assertEquals(group, WalletDisplayId.assigned(group, first, null, false))
        assertEquals(group, WalletDisplayId.assigned(group, first, first, true))
        assertEquals(second, WalletDisplayId.assigned(group, second, first, false))
        assertNull(WalletDisplayId.assigned(group, null, first, true))
    }

    @Test fun onlyPublicTitlesCanLeaveThePresentationLayer() {
        assertEquals("门禁卡", WalletDisplayId.title("自定义名·门禁卡 1234"))
        assertEquals("中国银行", WalletDisplayId.title("中国银行 (**** 1234)"))
        assertEquals("", WalletDisplayId.title("my name 12345678"))
        assertEquals("", WalletDisplayId.title("personal@example.invalid"))
    }

    @Test fun nfcIsRestoredOnlyAfterAnOwnedEnableAndTheLastSwipe() {
        val state = WalletNfcState()
        val changes = mutableListOf<Boolean>()
        fun swipe(active: Boolean, status: String?, success: Boolean = true) {
            state.reconcile(active, { status }) { changes += it; success }
        }
        swipe(true, "Nfc is enabled")
        swipe(false, null)
        swipe(true, null)
        swipe(false, null)
        swipe(true, "Unknown radio")
        swipe(false, null)
        assertTrue(changes.isEmpty())
        swipe(true, "Nfc is disabled", false)
        swipe(false, null)
        assertFalse(state.changedHere)
        assertEquals(listOf(true), changes)
        changes.clear()
        swipe(true, "NFC is disabled")
        swipe(true, "NFC is disabled")
        assertTrue(state.changedHere)
        swipe(false, null, false)
        assertTrue(state.changedHere)
        swipe(false, null)
        swipe(false, null)
        assertFalse(state.changedHere)
        assertEquals(listOf(true, false, false), changes)
    }

    private class Legacy { fun b0(rows: List<*>) { check(rows.size >= 0) } }
    private class Current {
        fun b0(value: Int) { check(value >= 0) }
        fun c0(rows: List<*>) { check(rows.size >= 0) }
    }

    @Test fun obfuscatedNamesMustMatchTheEntireContract() {
        assertEquals("b0", WalletMethodBindings.method(Legacy::class.java, "c0", "b0", List::class.java).name)
        assertEquals("c0", WalletMethodBindings.method(Current::class.java, "c0", "b0", List::class.java).name)
    }
}
