package com.mi.oruviax

import android.os.Build
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.layout.LayoutSymbols
import com.mi.oruviax.scopes.AppMarketDexResolver
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.InstallerDexResolver
import com.mi.oruviax.scopes.ScanCardTarget
import com.mi.oruviax.ui.Appearance
import com.mi.oruviax.ui.AppearanceStore
import com.mi.oruviax.ui.DeskStorage
import com.mi.oruviax.ui.LocalDeskStorage
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.OruviaX
import com.mi.oruviax.ui.UiStyle
import com.mi.oruviax.ui.update.UpdateSession
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LightweightScopesBindingsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val desk = "test_lightweight_desk"
    private val settings = "test_lightweight_style"

    @After fun cleanup() {
        rule.activity.deleteSharedPreferences(desk)
        rule.activity.deleteSharedPreferences(settings)
    }

    private fun openPackage(pkg: String, block: LayoutSymbols.() -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = runCatching { context.packageManager.getPackageInfo(pkg, 0) }.getOrNull()
        assumeTrue("$pkg not installed", info != null)
        LayoutSymbols(context.classLoader, checkNotNull(info?.applicationInfo).sourceDir).use { it.block() }
    }

    @Test fun athenaAndSystemContracts() {
        assumeTrue(Build.MODEL == "PYB110" && Build.DISPLAY.contains("17.0.2.301"))
        val loader = InstrumentationRegistry.getInstrumentation().targetContext.classLoader
        openPackage(Hosts.SharedPower) {
            assertTrue(dex.findMethod { matcher { declaredClass = "com.oplus.athena.common.parser.a"; name = "getXmlString" } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.oplus.athena.common.parser.athena.q"; name = "setClearConfig" } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.oplus.athena.common.parser.athena.q"; name = "getClearConfig" } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.oplus.athena.systemservice.action.prockill.clear.v"; name = "I0"; paramCount = 5 } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.oplus.athena.systemservice.action.prockill.clear.i"; name = "x"; paramCount = 3 } }.isNotEmpty())
        }
        fun jar(name: String, block: LayoutSymbols.() -> Unit) {
            val file = File("/system/framework/$name.jar")
            assertTrue(file.canRead())
            LayoutSymbols(loader, file.absolutePath).use { it.block() }
        }
        jar("services") {
            assertEquals(1, dex.findMethod { matcher { declaredClass = "com.android.server.wm.ActivityStarter"; name = "execute"; paramCount = 0 } }.size)
            assertTrue(dex.findMethod { matcher { declaredClass = "com.android.server.pm.PackageManagerServiceUtils"; name = "verifySignatures"; returnType = "boolean" } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.android.server.pm.PackageManagerServiceUtils"; name = "checkDowngrade"; returnType = "void" } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.android.server.pm.ReconcilePackageUtils"; name = "reconcilePackages" } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.android.server.pm.ScanPackageUtils"; name = "assertMinSignatureSchemeIsValid" } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.android.server.pm.VerifyingSession"; name = "handleStartVerify" } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.android.server.voiceinteraction.VoiceInteractionManagerService\$VoiceInteractionManagerServiceStub"; name = "showSessionForActiveService"; paramCount = 5 } }.isNotEmpty())
        }
        jar("oplus-services") {
            assertTrue(dex.findMethod { matcher { declaredClass = "com.android.server.pm.OplusDefaultAppPolicyManager"; name = "isDefaultAppEnabled"; returnType = "boolean" } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.android.server.policy.PhoneWindowManagerExtImpl"; name = "startSpeech"; paramTypes("int", "int", "long") } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.android.server.policy.StrategyShutdown"; name = "refreshShutdownStyle" } }.isNotEmpty())
        }
    }

    @Test fun appDetailAndPackageInstallerContracts() {
        assumeTrue(Build.MODEL == "PYB110" && Build.DISPLAY.contains("17.0.2.301"))
        openPackage(Hosts.PackageInstaller) {
            val entries = dex.findMethod {
                matcher { declaredClass = "com.android.packageinstaller.InstallStart"; name = "onCreate"; paramTypes("android.os.Bundle") }
            }.single()
            val init = entries.invokes.single { call ->
                call.returnTypeName == "void" &&
                    call.paramTypeNames.singleOrNull() in setOf("android.content.Context", "android.content.ContextWrapper") &&
                    call.invokes.any { it.methodName == "isClosedSuperFirewall" }
            }
            assertNotNull(init)
            val pia = dex.findMethod {
                matcher { usingStrings("Use PIA V2"); returnType = "boolean"; paramTypes("android.content.Context") }
            }.single()
            assertTrue(pia.className.startsWith("com.android.packageinstaller."))
        }
        openPackage(Hosts.AppDetail) {
            assertTrue(
                dex.findMethod {
                    matcher {
                        declaredClass = "com.oplus.appdetail.modelv2.parsing.reository.PreloadGuideRepository\$request\$timedOut\$1"
                        name = "invokeSuspend"
                    }
                }.isNotEmpty(),
            )
            assertEquals(2, InstallerDexResolver.resolvePlain(dex).size)
            assertNotNull(InstallerDexResolver.resolveRiskAd(dex))
            val rec = InstallerDexResolver.resolveRecommend(dex)
            assertTrue(rec.skipReturnNull.isNotEmpty())
            val cancel = InstallerDexResolver.resolveCancel(dex)
            assertTrue(cancel.legacyZeroArg.size == 2 || (cancel.modernBoolGetter != null && cancel.modernStringGetter != null))
            val whiteList = dex.findMethod {
                matcher { usingStrings("ChannelWhiteListHelper", "channelStatusMap["); returnType = "boolean"; paramTypes("java.lang.String") }
            }
            assertEquals(1, whiteList.size)
            val scanCard = InstallerDexResolver.resolveScanCard(dex)
            assertTrue("Expected inlined FragmentCreateView target on 5.30.0", scanCard is ScanCardTarget.FragmentCreateView)
            assertEquals("onCreateView", (scanCard as ScanCardTarget.FragmentCreateView).method.name)
        }
    }

    @Test fun appMarketAndLauncherAssistantContracts() {
        assumeTrue(Build.MODEL == "PYB110" && Build.DISPLAY.contains("17.0.2.301"))
        openPackage(Hosts.AppMarket) {
            val splash = AppMarketDexResolver.resolveSplash(dex)
            assertEquals(AppMarketDexResolver.SPLASH_DTO_V4, splash.returnTypeName)
            val processors = AppMarketDexResolver.resolveCardDataProcessors(dex)
            assertTrue(processors.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.heytap.mspsdk.regionv3.impl.g"; returnType = "com.heytap.mspsdk.regionv3.c"; paramTypes("java.lang.String") } }.size == 1)
            assertTrue(dex.findMethod { matcher { declaredClass = "com.heytap.cdo.client.cards.page.base.adapter.CardAdapterPresenter"; paramTypes("com.nearme.platform.loader.paging.d", "com.nearme.platform.loader.paging.e") } }.isNotEmpty())
            assertTrue(dex.findMethod { matcher { declaredClass = "com.heytap.market.mine.MineFragment"; paramTypes("com.heytap.cdo.card.domain.dto.ViewLayerWrapDto", "boolean") } }.size == 1)
        }
        openPackage(LAUNCHER_PACKAGE) {
            val circleCaller = dex.findMethod { matcher { usingStrings("startCircleToSearch, type: ") } }
            assertTrue(circleCaller.isNotEmpty())
            val circleGate = circleCaller.first().invokes.distinctBy { it.descriptor }.singleOrNull {
                it.isMethod && java.lang.reflect.Modifier.isStatic(it.modifiers) &&
                    it.returnTypeName == "boolean" && it.paramCount == 0
            }
            assertNotNull("Launcher Circle to Search gate missing", circleGate)
            val handleSupport = dex.findMethod {
                matcher {
                    declaredClass = "com.android.launcher3.circlesearch.OplusHideNavHandleController\$INSTANCE"
                    name = "isSupportCircleToSearchHandle"
                }
            }.single()
            val predicates = handleSupport.invokes.distinctBy { it.descriptor }.filter {
                it.className == "com.oplus.quickstep.navigation.a" && it.returnTypeName == "boolean" && it.paramCount == 0
            }
            assertEquals("Expected 3 navigation predicates", 3, predicates.size)
        }
    }

    private fun openUi(style: UiStyle) {
        val activity = rule.activity
        val updates by activity.viewModels<UpdateSession>()
        val store = AppearanceStore(activity.getSharedPreferences(settings, 0))
        store.save(Appearance(style = style))
        val storage = DeskStorage(activity, desk, preview = true)
        rule.runOnUiThread {
            activity.setContent {
                CompositionLocalProvider(LocalDeskStorage provides storage) {
                    OruviaX(activity.window, updates, store)
                }
            }
        }
        val label = activity.getString(R.string.tab_features)
        rule.onNode(hasContentDescription(label) or (hasText(label) and isSelectable())).performClick()
        rule.onNode(hasSetTextAction(), true).performClick()
    }

    private fun back() = rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }

    private fun verifyAllFiveScopesUi(style: UiStyle) {
        openUi(style)
        val field = rule.onNode(hasSetTextAction(), true)
        val scopes = listOf(
            ONextBoxFeature.Athena to R.string.feature_athena_c17_swipe_up_protection_title,
            ONextBoxFeature.AppInstaller to R.string.installer_skip_detection_title,
            ONextBoxFeature.PackageInstaller to R.string.installer_title,
            ONextBoxFeature.AppMarket to R.string.feature_app_market_region_bypass_title,
            ONextBoxFeature.Assistant to R.string.feature_assistant_native_combined_title,
        )
        for ((feature, expectedText) in scopes) {
            field.performTextReplacement(rule.activity.getString(feature.title))
            val tile = rule.onNodeWithTag("mainFeature-${feature.name}", true)
            rule.waitUntil(5000) { tile.isDisplayed() }
            tile.performClick()
            rule.waitUntil(5000) { rule.onNodeWithText(rule.activity.getString(expectedText), useUnmergedTree = true).isDisplayed() }
            if (feature == ONextBoxFeature.AppInstaller) {
                rule.waitUntil(5000) {
                    rule.onNodeWithText(rule.activity.getString(R.string.stdsp_allow_install_title), useUnmergedTree = true).isDisplayed()
                }
            }
            if (feature == ONextBoxFeature.PackageInstaller) {
                rule.onNodeWithText(rule.activity.getString(R.string.installer_title), useUnmergedTree = true).performClick()
                rule.waitUntil(5000) { rule.onNodeWithText(rule.activity.getString(R.string.installer_enable), useUnmergedTree = true).isDisplayed() }
                back()
                rule.waitUntil(5000) { rule.onNodeWithText(rule.activity.getString(R.string.corepatch_title), useUnmergedTree = true).isDisplayed() }
                rule.onNodeWithText(rule.activity.getString(R.string.corepatch_title), useUnmergedTree = true).performClick()
                rule.waitUntil(5000) { rule.onNodeWithText(rule.activity.getString(R.string.corepatch_downgrade), useUnmergedTree = true).isDisplayed() }
                back()
            }
            back()
        }
    }

    @Test fun uiRendersInCoui() = verifyAllFiveScopesUi(UiStyle.COUI)
    @Test fun uiRendersInOruvia() = verifyAllFiveScopesUi(UiStyle.ORUVIA)
    @Test fun uiRendersInMaterial() = verifyAllFiveScopesUi(UiStyle.MD3E)
}
