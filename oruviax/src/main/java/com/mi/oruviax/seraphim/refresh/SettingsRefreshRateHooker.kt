package com.mi.oruviax.seraphim.refresh

import android.content.Context
import android.provider.Settings
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.methodsNamed
import com.mi.oruviax.seraphim.FeatureHost
import com.mi.oruviax.seraphim.HookLog
import com.mi.oruviax.seraphim.SeraphimHost
import com.mi.oruviax.seraphim.SeraphimKeys
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "SettingsRefreshRate"
private const val DISPLAY = "com.oplus.settings.feature.display."
private val nativeExtremeRates = setOf(144, 165, 185)

internal fun SeraphimHost.unlocksRates() = enabled(SeraphimKeys.RefreshUnlock)

/** The 165 Hz switch builds on the menu unlock, so it does nothing without it. */
internal fun SeraphimHost.allows165() = unlocksRates() && enabled(SeraphimKeys.Refresh165)

/** Unlocks native refresh-rate choices while retaining the ColorOS preference UI and writer. */
internal fun SeraphimHost.refreshRateMenu() = group("Refresh rate menu", SeraphimKeys.RefreshUnlock) {
    val utils = type(DISPLAY + "ScreenRefreshUtils")
    if (utils == null) {
        HookLog.w(TAG, "ColorOS refresh-rate utility unavailable")
        return@group
    }
    runCatching { together { keepChosenRate(utils) } }
        .onFailure { HookLog.w(TAG, "native default-high selection guards unavailable", it) }
    runCatching { extremeRate(utils) }
        .onFailure { HookLog.w(TAG, "native refresh-rate hook registration failed", it) }
    runCatching { together { native90Menu(utils) } }
        .onFailure { HookLog.w(TAG, "native 90 Hz menu hooks unavailable", it) }
    runCatching { together { extremeRateLabel() } }
        .onFailure { HookLog.w(TAG, "extreme-rate label hooks unavailable", it) }
}

private fun FeatureHost.extremeRate(utils: Class<*>) {
    val advertised = checkNotNull(utils.method("getGameExceedRefreshRate")) { "getGameExceedRefreshRate" }
    val reported = AtomicBoolean()
    val targets = utils.methodsNamed("getExtremeRefreshLevelRate")
    for (target in targets) around(target) { call ->
        val configured = call.proceed()
        if (configured !is Int || configured > 120 || !app.unlocksRates()) return@around configured
        // ColorOS advertises the game's extreme rate separately from the disabled menu capability.
        // Reuse that OEM value as the gate.
        val rate = runCatching { advertised.invoke(null) as? Int }.getOrNull()
        if (rate !in nativeExtremeRates) return@around configured
        if (reported.compareAndSet(false, true)) HookLog.i(TAG, "native ColorOS extreme option enabled: $rate Hz")
        rate
    }
    if (targets.isEmpty()) HookLog.w(TAG, "getExtremeRefreshLevelRate unavailable")
    else HookLog.i(TAG, "native ColorOS extreme-rate capability hook installed")
}

/** Keep native default high refresh separate from the newly exposed extreme choice. */
private fun FeatureHost.keepChosenRate(utils: Class<*>) {
    val int = Int::class.javaPrimitiveType!!
    val legacy144 = require(DISPLAY + "ScreenRefreshRateController")
        .getDeclaredMethod("get144hzRateMode", Context::class.java, int)
    val choice = utils.getDeclaredMethod("getChoiceModeRate", Context::class.java)
    check(legacy144.returnType == int && choice.returnType == int)
    around(legacy144) { call ->
        val mode = call.getArg(1) as? Int ?: return@around call.proceed()
        // OEM's legacy getter writes mode 4 while reading mode 3 on some devices.
        // The native menu has a separate, explicit confirmation path for extreme.
        if (SettingsRefreshRateSelectionRules.keepDefaultHighMode(app.unlocksRates(), mode)) {
            SettingsRefreshRateSelectionRules.DEFAULT_HIGH_MODE
        } else call.proceed()
    }
    around(choice) { call ->
        val context = call.getArg(0) as? Context
        if (context == null || !app.unlocksRates()) return@around call.proceed()
        val stored = Settings.Secure.getInt(context.contentResolver, SettingsRefreshRateSelectionRules.CHOICE_KEY, -1)
        // The module's initialization happens in another process. The OEM cache is
        // not invalidated by an external write and must not resurrect an old choice.
        if (stored > 0) stored else call.proceed()
    }
    HookLog.i(TAG, "native default-high selection guards installed")
}
