package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.systemui.compat.HookConfigSnapshot
import com.mi.oruviax.systemui.compat.ModernHookRegistry
import com.mi.oruviax.systemui.compat.ModernHookRuntime
import io.github.libxposed.api.XposedInterface

internal object RetainLockscreenNotificationsSettings {
    const val KEY = "systemui_retain_lockscreen_notifications"
    fun enabledXposed() = HookConfigSnapshot.boolean(KEY, false) == true
}

internal object RetainLockscreenNotificationsHooker {
    private const val TAG = "OruviaX-LockscreenNotifications"
    private const val PROVIDER = "com.oplus.systemui.statusbar.notification.interruption.OplusKeyguardNotificationVisibilityProviderExImpl"
    private val checkingLockscreen = ThreadLocal<Boolean>()

    fun hook(loader: ClassLoader) = SystemUiHookActivation.installReversible(
        TAG, setOf(RetainLockscreenNotificationsSettings.KEY), RetainLockscreenNotificationsSettings::enabledXposed,
        legacyTarget = { it.declaringClass.name == PROVIDER && it.name == "shouldHideNotification" && it.parameterCount == 1 },
    ) {
        DiagnosticData.measure("RetainLockscreenNotificationsHooker.hook") { install(loader) }
    }

    private fun install(loader: ClassLoader) {
        runCatching {
            val entry = loader.loadClass("com.android.systemui.statusbar.notification.collection.NotificationEntry")
            val provider = loader.loadClass(PROVIDER)
            val visibility = provider.getDeclaredMethod("shouldHideNotification", entry)
            val ageCheck = loader.loadClass("com.oplus.systemui.notification.debug.OplusNotificationDebug")
                    .getDeclaredMethod("getSkipCheckPostedBeforeLock")
            require(visibility.returnType == Boolean::class.javaPrimitiveType &&
                ageCheck.returnType == Boolean::class.javaPrimitiveType)
            ModernHookRegistry.installFastMigrating("$TAG:age-check", ageCheck, 0, XposedInterface.Hooker { chain ->
                if (checkingLockscreen.get() != true) chain.proceed()
                else true
            })
            ModernHookRegistry.installFastMigrating("$TAG:visibility", visibility, 0, XposedInterface.Hooker { chain ->
                val enabled = RetainLockscreenNotificationsSettings.enabledXposed()
                val previous = checkingLockscreen.get()
                if (!enabled && previous == null) return@Hooker chain.proceed()
                checkingLockscreen.set(enabled)
                try { chain.proceed() }
                finally {
                    if (previous == null) checkingLockscreen.remove() else checkingLockscreen.set(previous)
                }
            })
            runCatching { ModernHookRuntime.requireModule().deoptimize(visibility) }
                .onFailure { HookLog.w(TAG, "Visibility deoptimization unavailable", it) }
            HookLog.i(TAG, "Lockscreen notification age check adapter installed")
        }.onFailure { HookLog.w(TAG, "Lockscreen notification age check unavailable; stock behavior retained", it) }
    }
}
