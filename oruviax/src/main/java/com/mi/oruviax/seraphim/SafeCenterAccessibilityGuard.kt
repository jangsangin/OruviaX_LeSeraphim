package com.mi.oruviax.seraphim

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.mi.oruviax.BuildConfig
import com.mi.oruviax.seraphim.compat.ModernHookRegistry

/**
 * ColorOS SafeCenter keeps showing "accessibility service enabled for this app" for the notification panel.
 * The sheet is SafeCenter's AccessibilityGuideCloseActivity, started with extras mode (1 = one app in "pkgName",
 * else "pkgNameList"). This app's own package is taken out before the activity reads them. With no app left the
 * stock activity finishes on its own, and other apps on the same sheet are still shown.
 */
internal object SafeCenterAccessibilityGuard {
    private const val TAG = "A11yGuard"
    private const val ACTIVITY = "com.oplus.safecenter.accessibility.AccessibilityGuideCloseActivity"

    fun hook(loader: ClassLoader) {
        val activity = HostClassLookup.load(ACTIVITY, loader)
        ModernHookRegistry.installFast("$TAG:onCreate", activity.getDeclaredMethod("onCreate", Bundle::class.java)) { chain ->
            (chain.thisObject as? Activity)?.intent?.let { strip(it, "onCreate") }
            chain.proceed()
        }
        ModernHookRegistry.installFast("$TAG:onNewIntent", activity.getDeclaredMethod("onNewIntent", Intent::class.java)) { chain ->
            (chain.getArg(0) as? Intent)?.let { strip(it, "onNewIntent") }
            chain.proceed()
        }
        HookLog.i(TAG, "SafeCenter accessibility warning skips ${BuildConfig.APPLICATION_ID}")
    }

    private fun strip(intent: Intent, where: String) {
        runCatching {
            val own = BuildConfig.APPLICATION_ID
            if (intent.getIntExtra("mode", -1) == 1) {
                if (intent.getStringExtra("pkgName") == own) {
                    intent.putExtra("pkgName", "")
                    HookLog.i(TAG, "$where: accessibility warning for OruviaX skipped (showReason=${intent.getIntExtra("showReason", -1)})")
                }
            } else {
                val list = intent.getStringArrayListExtra("pkgNameList") ?: return
                if (own !in list) return
                intent.putStringArrayListExtra("pkgNameList", ArrayList(list.filter { it != own }))
                HookLog.i(TAG, "$where: OruviaX removed from the accessibility warning (${list.size - 1} other app(s) left)")
            }
        }.onFailure { HookLog.w(TAG, "Could not filter the accessibility warning", it) }
    }
}
