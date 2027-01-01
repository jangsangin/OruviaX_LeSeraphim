package com.mi.oruviax.systemui

import com.mi.oruviax.systemui.compat.HookInterceptor
import com.mi.oruviax.systemui.compat.HookCall
import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot
import com.mi.oruviax.systemui.compat.ModernHookRegistry
import com.mi.oruviax.systemui.compat.ModernHookRuntime
import com.mi.oruviax.systemui.compat.ModernReflect

internal object RotationSuggestionSettings {
    const val KEY = "systemui_hide_rotation_suggestion"
    fun enabledXposed() = HookConfigSnapshot.boolean(KEY, false) == true
}

internal object RotationSuggestionHooker {
    private const val TAG = "OruviaX-RotationSuggestion"
    private const val CONTROLLER = "com.android.systemui.shared.rotation.RotationButtonController"

    fun hook(loader: ClassLoader) = SystemUiHookActivation.installReversible(
        "rotation:suggestion", setOf(RotationSuggestionSettings.KEY), RotationSuggestionSettings::enabledXposed,
        legacyTarget = { it.declaringClass.name == CONTROLLER && it.name == "setRotateSuggestionButtonState" },
    ) {
        runCatching {
            val type = ModernReflect.findClass(CONTROLLER, loader)
            val method = type.getDeclaredMethod("setRotateSuggestionButtonState", Boolean::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType)
            require(method.returnType == Void.TYPE)
            ModernHookRegistry.installFastMigrating("$TAG:visibility", method, 0, HookInterceptor(
                before = fun(param: HookCall) {
                    if (RotationSuggestionSettings.enabledXposed()) {
                        // Keep native hide/animation cleanup instead of dropping the entire callback.
                        param[0] = false
                        param[1] = true
                    }
                },
            ))
            // The vendor inlines FloatingRotationButton.show into this controller.
            // Deoptimize its local callers rather than intercepting global orientation policy.
            type.declaredMethods.forEach {
                runCatching { ModernHookRuntime.requireModule().deoptimize(it) }
                    .onFailure { error -> HookLog.w(TAG, "Rotation UI deoptimization unavailable: ${it.name}", error) }
            }
            HookLog.i(TAG, "Rotation suggestion visibility hook installed")
        }.onFailure { HookLog.w(TAG, "Rotation suggestion adapter unavailable; stock behavior retained", it) }
    }
}
