package com.mi.oruviax.scopes

import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.launcher.layout.LayoutSymbols
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Reads the installed package's declarations and resources. Never starts a swipe or calls NFC. */
@RunWith(AndroidJUnit4::class)
class WalletBindingsTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun wallet5530PresentationContracts() {
        val pm = context.packageManager
        val info = runCatching {
            pm.getPackageInfo(Hosts.Wallet, PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES)
        }.getOrNull()
        assumeTrue("Wallet 5.53.0 fixture unavailable", info?.versionName == "5.53.0")
        val wallet = checkNotNull(info)
        val apk = checkNotNull(wallet.applicationInfo).sourceDir
        val processes = wallet.activities.orEmpty().associate { it.name to it.processName }
        for (activity in listOf(WALLET_SWIPE, "com.nearme.wallet.SplashActivity",
            "com.nearme.pay.business.cardpackage.ui.CardPackageActivity",
            "com.nearme.pay.business.consume.simple.SimpleConsumeActivity",
            "com.finshell.quickcardpkg.setting.QuickCardPkgSettingActivity")) {
            assertEquals(activity, Hosts.Wallet, processes[activity])
        }
        val cardService = wallet.services.orEmpty().single { it.name == "com.nearme.wallet.nfc.CardService" }
        assertEquals(Hosts.Wallet + ":nfchost", cardService.processName)
        val resources = pm.getResourcesForApplication(Hosts.Wallet)
        for ((layout, rule) in WalletRules.layouts) {
            assertNotEquals(layout, 0, resources.getIdentifier(layout, "layout", Hosts.Wallet))
            for (child in rule.children) assertNotEquals(child, 0, resources.getIdentifier(child, "id", Hosts.Wallet))
        }
        for (id in listOf("menu_item_help", "consume_help"))
            assertNotEquals(id, 0, resources.getIdentifier(id, "id", Hosts.Wallet))

        LayoutSymbols(context.classLoader, apk).use { symbols ->
            fun expect(owner: String, method: String, result: String, vararg args: String) {
                val matches = symbols.dex.findMethod {
                    matcher { declaredClass = owner; name = method; returnType = result; paramTypes(args.toList()) }
                }
                assertEquals("$owner.$method", 1, matches.size)
            }
            val string = "java.lang.String"
            val activity = "android.content.Context"
            val rows = "java.util.List"
            val view = "android.view.View"
            val card = WalletImageTargets.CARD
            val holder = WalletImageTargets.HOLDER

            expect(WalletTargets.MARKETING, "G", "boolean", activity, string)
            expect(WalletTargets.MARKETING, "w0", "void", activity, string, "long", "boolean")
            expect(WalletTargets.SURVEY, "B", "void", "androidx.appcompat.app.AppCompatActivity", string, string)
            expect(WalletTargets.SURVEY, "X", "void", activity, "gz.a")
            expect(WalletTargets.SPLASH, "filterOut", WalletTargets.RESPONSE, rows, "boolean", "java.util.Map", "boolean")
            expect(WalletTargets.HEAD, "y0", "void", "boolean", WalletTargets.CHANNEL)
            expect(WalletTargets.INDEX, "G0", "void", rows, "boolean", WalletTargets.CHANNEL, "android.widget.RelativeLayout")
            expect(WalletTargets.INDEX, "c0", "void", rows)
            expect(WalletTargets.CHANNEL, "getShowType", string)
            expect(WalletTargets.BASE, "r0", WalletTargets.BASE, "int", WalletTargets.BASE + "\$c")
            expect("gf.s", "f", "int")
            for (adapter in WalletTargets.adapters) expect(adapter, "setData", "void", rows)
            for ((bar, get, init) in WalletTargets.bars) {
                expect(bar, get, "com.finshell.finui.widget.FINUIToolbar")
                expect(bar, init, "void")
            }
            expect(WALLET_SWIPE, "onResume", "void")
            expect(WALLET_SWIPE, "onStop", "void")
            expect(WALLET_SWIPE, "onCreateOptionsMenu", "boolean", "android.view.Menu")
            expect(holder, "b0", "void", holder, WalletImageTargets.MODEL, "boolean", "int", string)
            expect(WalletImageTargets.FRAME, "onBindCommonData", "void", card, "int")
            expect(WalletImageTargets.QUICK, "createCustomCardView", view, "android.widget.FrameLayout", card)
            expect(WalletImageTargets.QUICK, "updateNfcCardViewData", "boolean", view, card)
            expect(WalletImageTargets.DRAGONFLY, "T", "void", WalletImageTargets.CIRCLE, card)
            expect(WalletImageTargets.CIRCLE, "z1", "boolean")
            for (field in listOf("getDisplayName", "getCardType", "getBizId")) expect(card, field, string)
            expect(card, "getId", "java.lang.Long")
        }
    }

    @Test fun unrelatedCallersCannotCreateOrReadCardRecords() {
        val uri = Uri.parse("content://${context.packageName}.walletartwork")
        val resolver = context.contentResolver
        val info = context.packageManager.resolveContentProvider(checkNotNull(uri.authority), 0)
        assertEquals(context.packageName, info?.packageName)
        val call = runCatching { resolver.call(uri, WalletCardCatalog.SEEN, null, null) }
        assertTrue(call.exceptionOrNull() is SecurityException)
        val open = runCatching { resolver.openFileDescriptor(uri.buildUpon().appendPath("invalid").build(), "r")?.close() }
        assertTrue(open.exceptionOrNull() is SecurityException)
    }
}
