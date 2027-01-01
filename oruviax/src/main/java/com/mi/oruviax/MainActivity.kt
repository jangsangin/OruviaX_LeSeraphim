package com.mi.oruviax

import android.app.LocaleManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.PixelFormat
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.mi.oruviax.access.FrameworkState
import com.mi.oruviax.access.activation
import com.mi.oruviax.launcher.launcherController
import com.mi.oruviax.launcher.rootSettings
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.seraphim.seraphimStore
import com.mi.oruviax.ui.intro.IntroActivity
import com.mi.oruviax.ui.LocalAccess
import com.mi.oruviax.ui.AppearanceStore
import com.mi.oruviax.ui.OruviaX
import com.mi.oruviax.ui.removeRetiredAppLocales
import com.mi.oruviax.ui.update.UpdateSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// Match the Settings surface for full-screen pages. Dialogs and menus keep their translucent windows.
internal val ComponentActivity.supportsWideGamutSurface: Boolean
    get() = packageManager.hasSystemFeature("oplus.software.display.wcg_2.0_support")

internal fun ComponentActivity.configureWideGamutSurface() {
    window.colorMode = ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
    window.setFormat(PixelFormat.OPAQUE)
}

internal val LocalLaunchIconVisible = compositionLocalOf { false }

class MainActivity : ComponentActivity() {
    private val updates by viewModels<UpdateSession>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Restoring a task may skip Launcher. Never compose the app behind the gate.
        if (!activation.completed) {
            startActivity(Intent(this, IntroActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
            finish()
            return
        }
        // Use the Activity lifecycle, not the page's later RESUMED event after the icon
        // animation. A return from the manager can change scope without changing the API.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                activation.access.snapshot.map { it.framework }.distinctUntilChanged().collectLatest { framework ->
                    when (framework) {
                        FrameworkState.Checking -> Unit
                        is FrameworkState.Connected -> {
                            launcherController.refresh()
                            appSettingsStore.refresh()
                            seraphimStore.refresh()
                            // LSPosed may finish saving a changed scope, or reconnect, just after the return.
                            for (wait in longArrayOf(1_000, 3_000)) {
                                delay(wait)
                                rereadScope()
                            }
                        }
                        else -> {
                            launcherController.frameworkUnavailable()
                            appSettingsStore.disconnected()
                            seraphimStore.disconnected()
                        }
                    }
                }
            }
        }
        getSystemService(LocaleManager::class.java)?.removeRetiredAppLocales()
        var launchIconVisible by mutableStateOf(false)
        val wideGamut = supportsWideGamutSurface
        if (savedInstanceState == null && !wideGamut) {
            installLaunchIconAnimation { launchIconVisible = it }
        }
        enableEdgeToEdge()
        com.mi.oruviax.diagnostics.DiagnosticData.firstDraw(window.decorView)
        val store = AppearanceStore(getSharedPreferences("appearance", MODE_PRIVATE))
        if (savedInstanceState != null) updates.reloadPreferences()
        val icons = AppIconSwitcher(this)
        icons.restore(store.read().icons)
        setContent {
            CompositionLocalProvider(LocalLaunchIconVisible provides launchIconVisible,
                LocalAccess provides activation.access) {
                OruviaX(window, updates, store, icons::switchTo)
            }
        }
        if (wideGamut) {
            configureWideGamutSurface()
            if (savedInstanceState == null) fadeFromSystemSplash { launchIconVisible = it }
        }
    }

    /** With LSPosed in a floating window or split screen this activity stays resumed, and only the focus returns. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || isFinishing || !activation.completed) return
        rereadScope()
        if (activation.access.snapshot.value.framework is FrameworkState.Connected) launcherController.ensureLoaded()
    }

    private fun rereadScope() {
        if (activation.access.snapshot.value.framework !is FrameworkState.Connected) return
        appSettingsStore.refresh()
        seraphimStore.refresh()
    }

    override fun onResume() {
        super.onResume()
        if (!isFinishing && activation.completed) com.mi.oruviax.diagnostics.CrashReports.refreshEnvironment(this)
    }

    override fun onStart() {
        super.onStart()
        com.mi.oruviax.diagnostics.DiagnosticData.trace("App", "MainActivity started")
        if (!isFinishing && activation.completed) {
            activation.access.refreshAfterActivation()
            // Start all three reads before navigation and independently of the framework.
            rootSettings.refresh()
        }
    }
}
