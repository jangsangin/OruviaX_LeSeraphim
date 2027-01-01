package com.mi.oruviax

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import android.view.ViewGroup
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.edit
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.access.AccessController
import com.mi.oruviax.access.Activation
import com.mi.oruviax.access.FrameworkState
import com.mi.oruviax.access.RootState
import com.mi.oruviax.diagnostics.ConfigTransfer
import com.mi.oruviax.ui.AGREEMENT_REVISION
import com.mi.oruviax.ui.intro.IntroActivity
import com.mi.oruviax.ui.intro.IntroView
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivationGateTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val app = runner.targetContext.applicationContext as IsolatedApplication
    private val store = app.getSharedPreferences("activation_test_only", 0)
    private val original = app.getSharedPreferences("welcome", 0).all
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var framework = false
    private var root = RootState.Granted
    private var calls = 0
    private lateinit var signal: (Boolean) -> Unit
    private val checks = AccessController(scope,
        probe = { calls++; root },
        watch = { callback ->
            signal = { framework = it; callback(it) }
            signal(framework)
            true
        },
        read = { if (framework) FrameworkState.Connected(102, "Test", "1") else FrameworkState.Unbound })
    private val gate = Activation(store, checks)

    @Before fun setUp() {
        org.junit.Assume.assumeFalse(File(app.noBackupFilesDir, "setup-config.pending").exists())
        store.edit { clear() }
        app.fixture = gate
    }

    @After fun clean() {
        app.fixture = null
        scope.cancel()
        app.deleteSharedPreferences("activation_test_only")
        assertEquals(original, app.getSharedPreferences("welcome", 0).all)
    }

    private fun IntroActivity.finishButton() =
        (findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as IntroView).getChildAt(1)

    private fun acceptAndContinue(intro: IntroActivity) {
        rule.onNodeWithTag("projectAgreement").assertIsDisplayed()
        rule.runOnIdle {
            assertFalse(intro.finishButton().isEnabled)
            intro.finishButton().performClick()
            assertEquals(0, calls)
        }
        rule.onNodeWithTag("introRoot").assertDoesNotExist()
        rule.onNodeWithTag("introAgreementAccept").performScrollTo().assertIsOff().performClick().assertIsOn()
        assertFalse(gate.completed)
        rule.runOnIdle {
            assertTrue(intro.finishButton().isEnabled)
            intro.finishButton().performClick()
        }
        rule.waitUntil(5000) { rule.runOnUiThread {
            intro.finishButton().isEnabled &&
                intro.finishButton().contentDescription == intro.getString(R.string.intro_transfer_skip)
        } }
        rule.onNodeWithTag("introTransferChoose").assertIsDisplayed()
        rule.onNodeWithTag("introRoot").assertDoesNotExist()
        intro.accessShot("setup-transfer-ready")
        assertEquals("Transfer", store.getString("intro_step", null))
        assertEquals(AGREEMENT_REVISION, store.getString(Activation.AGREEMENT_DRAFT, null))
        rule.runOnIdle { intro.finishButton().performClick() }
        rule.waitUntil(5000) { rule.onAllNodesWithTag("introTransferChoose").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("introRoot").assertIsDisplayed()
        assertEquals(AGREEMENT_REVISION, store.getString(Activation.AGREEMENT_DRAFT, null))
    }

    @Test fun legacySkipCannotEnterEvenThroughDirectActivityAndBack() {
        store.edit { putBoolean("intro_watched", true) }
        assertTrue(IntroActivity.pending(app))
        val monitor = runner.addMonitor(IntroActivity::class.java.name, null, false)
        try {
            app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val intro = checkNotNull(runner.waitForMonitorWithTimeout(monitor, 5000) as? IntroActivity)
            acceptAndContinue(intro)
            rule.onNodeWithTag("homeRoot").assertDoesNotExist()
            rule.runOnIdle {
                assertFalse(intro.finishButton().isEnabled)
                intro.finishButton().performClick()
                assertEquals(0, calls)
                intro.onBackPressedDispatcher.onBackPressed()
            }
            rule.waitUntil(5000) { rule.runOnUiThread { intro.finishButton().isEnabled } }
            rule.onNodeWithTag("introTransferChoose").assertIsDisplayed()
            rule.runOnIdle { intro.onBackPressedDispatcher.onBackPressed() }
            rule.waitUntil(5000) { rule.runOnUiThread { intro.finishButton().isEnabled } }
            rule.onNodeWithTag("introAgreementAccept").assertIsOn().performClick().assertIsOff()
            assertFalse(store.contains(Activation.AGREEMENT_DRAFT))
            rule.runOnIdle { intro.onBackPressedDispatcher.onBackPressed() }
            rule.waitUntil(5000) { intro.isDestroyed }
            assertFalse(gate.completed)
        } finally {
            runner.removeMonitor(monitor)
        }
    }

    @Test fun selectedLegacyDocumentSurvivesRecreationUntilExplicitCancellation() {
        store.edit {
            putString("intro_step", "Transfer")
            putString(Activation.AGREEMENT_DRAFT, AGREEMENT_REVISION)
        }
        // Return a private, temporary document through the actual picker callback.
        val dir = File(app.cacheDir, "updates").apply { mkdirs() }
        val file = File.createTempFile("transfer-", ".json", dir)
        try {
            file.writeText("""{"version":1,"packageName":"com.mi.onextbox","preferences":{
              "onextbox_prefs":{"app_language":{"type":"string","value":"zh-TW"}},
              "lsp_features":{"browser_remove_ads":{"type":"boolean","value":true},
              "launcher_taskbar_search_box":{"type":"boolean","value":true},
              "obsolete_setting":{"type":"int","value":9}}}}""")
            val uri = FileProvider.getUriForFile(app, app.packageName + ".updates", file)
            val filter = IntentFilter(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                addDataType("*/*")
            }
            val result = Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(uri))
            val monitor = runner.addMonitor(filter, result, true)
            try {
                ActivityScenario.launch(IntroActivity::class.java).use { scenario ->
                    rule.onNodeWithTag("introTransferChoose").performClick()
                    rule.waitUntil(5000) {
                        rule.onAllNodesWithTag("introTransferCancel").fetchSemanticsNodes().isNotEmpty()
                    }
                    assertEquals(1, monitor.hits)
                    assertEquals(2, ConfigTransfer.staged(app))
                    scenario.recreate()
                    lateinit var host: IntroActivity
                    scenario.onActivity { host = it }
                    rule.onNodeWithText(host.getString(R.string.intro_transfer_ready, 2)).assertIsDisplayed()
                    host.accessShot("setup-transfer-selected")
                    rule.onNodeWithTag("introTransferCancel").performScrollTo().performClick()
                    rule.onNodeWithTag("introTransferCancel").assertDoesNotExist()
                    assertNull(ConfigTransfer.staged(app))
                    assertEquals(0, calls)
                    assertFalse(gate.completed)
                }
            } finally {
                runner.removeMonitor(monitor)
            }
        } finally {
            ConfigTransfer.discard(app)
            file.delete()
        }
    }

    @Test fun onlyConfirmedCurrentDraftCanResumePermissions() {
        store.edit {
            putString("intro_step", "Permissions")
            putString(Activation.AGREEMENT_DRAFT, "old")
        }
        ActivityScenario.launch(IntroActivity::class.java).use { scenario ->
            lateinit var host: IntroActivity
            scenario.onActivity { host = it }
            acceptAndContinue(host)
        }
        ActivityScenario.launch(IntroActivity::class.java).use {
            rule.onNodeWithTag("introRoot").assertIsDisplayed()
            assertFalse(gate.completed)
            assertEquals(0, calls)
        }
    }

    @Test fun restoredDraftRequiresBothChecksAndRechecksBeforeSaving() {
        store.edit { putString("intro_step", "Permissions") }
        ActivityScenario.launch(IntroActivity::class.java).use { scenario ->
            lateinit var host: IntroActivity
            scenario.onActivity { host = it }
            fun button(enabled: Boolean) = rule.waitUntil(5000) {
                rule.runOnUiThread { host.finishButton().isShown && host.finishButton().isEnabled == enabled }
            }
            acceptAndContinue(host)
            rule.onNodeWithTag("introFramework").assertIsDisplayed()
            button(false)
            rule.runOnIdle { signal(true) }
            button(false)
            scenario.recreate()
            scenario.onActivity { host = it }
            rule.onNodeWithTag("introRoot").assertIsDisplayed()
            button(false)
            rule.runOnIdle { signal(false) }
            // This action uses the test-only application and a local fake probe.
            check(app.activation.access === checks)
            rule.onNodeWithTag("introRoot").performClick()
            rule.onNodeWithText(host.getString(R.string.access_verify)).performClick()
            rule.onNodeWithText(host.getString(R.string.home_status_root_granted)).assertIsDisplayed()
            button(false)
            rule.runOnIdle { signal(true) }
            button(true)
            rule.runOnIdle { signal(false) }
            button(false)
            rule.runOnIdle { signal(true) }
            button(true)
            rule.runOnIdle {
                framework = false // loss between drawing the enabled button and the final read
                host.finishButton().performClick()
                host.finishButton().performClick()
            }
            button(false)
            assertFalse(gate.completed)
            rule.runOnIdle { signal(true) }
            button(true)
            val monitor = runner.addMonitor(MainActivity::class.java.name, null, false)
            try {
                scenario.onActivity { it.finishButton().performClick() }
                val home = checkNotNull(runner.waitForMonitorWithTimeout(monitor, 5000) as? MainActivity)
                try {
                    rule.onNodeWithTag("homeRoot").assertIsDisplayed()
                    assertTrue(gate.completed)
                    assertFalse(store.contains("intro_step"))
                    assertFalse(store.contains(Activation.AGREEMENT_DRAFT))
                    assertEquals(1, calls)
                } finally {
                    rule.runOnUiThread { home.finish() }
                }
            } finally {
                runner.removeMonitor(monitor)
            }
        }
    }

    @Test fun completedSetupRefreshesDeniedStatusWithoutForcingAnotherIntroduction() {
        store.edit { putBoolean("intro_watched", true); putInt("activation_version", Activation.VERSION) }
        root = RootState.Denied
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            rule.onNodeWithTag("homeRoot").assertIsDisplayed()
            rule.onNodeWithText(app.getString(R.string.access_root_denied)).assertIsDisplayed()
            scenario.recreate()
            rule.onNodeWithTag("homeFramework").assertIsDisplayed()
            assertTrue(gate.completed)
            assertEquals(1, calls)
        }
    }
}
