package com.mi.oruviax.systemui

import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import com.mi.oruviax.systemui.compat.HookConfigSnapshot
import com.mi.oruviax.systemui.compat.HookInterceptor
import com.mi.oruviax.systemui.compat.HotReloadLifecycle
import com.mi.oruviax.systemui.compat.ModernHookRegistry
import java.util.WeakHashMap

internal object PasswordEmergencyHooker {
    private const val TAG = "OruviaX-PasswordEmergency"
    private const val KEEP_TOUCH = "keyguard_emergency_keep_touch"
    private val feature = LspConfig.KeyguardFeature.HidePasswordEmergency
    private val hosts = setOf(
        "com.oplus.keyguard.security.view.OplusKeyguardPinView",
        "com.oplus.keyguard.security.view.OplusKeyguardFixedPinView",
        "com.oplus.keyguard.security.view.OplusKeyguardPasswordView",
        "com.android.keyguard.KeyguardPINView",
        "com.android.keyguard.KeyguardPasswordView",
    )

    fun hook(loader: ClassLoader) = SystemUiHookActivation.installReversible(
        TAG, setOf(feature.key, KEEP_TOUCH), ::enabled,
    ) { late -> Session(loader).install(late) }

    private fun enabled() = LspConfig.isKeyguardFeatureEnabledXposed(feature)

    private fun passwordPage(view: View): Boolean {
        var parent = view.parent
        while (parent is View) {
            if (parent.javaClass.name in hosts) return true
            parent = parent.parent
        }
        return false
    }

    private class State {
        var inCall: Boolean? = null
        val appearance = EmergencyEntryAppearance()

        fun render(view: View, hide: Boolean) {
            val alpha = appearance.alpha(view.alpha, hide)
            if (view.alpha != alpha && alpha.isFinite()) view.alpha = alpha
        }
    }

    private class Session(private val loader: ClassLoader) {
        private val buttonClass = loader.loadClass("com.android.keyguard.EmergencyButton")
        private val states = WeakHashMap<View, State>()
        private val observers = SystemUiWindowVisibilityObservers(observeLayout = true, changed = ::refresh)

        fun install(late: Boolean) {
            val attach = buttonClass.getDeclaredMethod("onAttachedToWindow")
            val detach = buttonClass.getDeclaredMethod("onDetachedFromWindow")
            val update = buttonClass.getDeclaredMethod("updateEmergencyCallButton",
                *Array(4) { Boolean::class.javaPrimitiveType!! })
            // Some releases inherit setVisibility from View. Avoid any global View hook.
            val touch = buttonClass.declaredMethods.singleOrNull {
                it.name == "onTouchEvent" && it.returnType == Boolean::class.javaPrimitiveType &&
                    it.parameterTypes.contentEquals(arrayOf(MotionEvent::class.java))
            }
            HotReloadLifecycle.register(TAG, detach = {
                observers.clear()
                states.forEach { (view, state) -> state.render(view, false) }
                states.clear()
            }, restore = { watchAttached() }, resumeAfterRejection = ::watchAttached)

            ModernHookRegistry.installFast("$TAG:attach", attach, HookInterceptor(after = { call ->
                if (call.throwable == null) (call.thisObject as? View)?.let(::watch)
            }))
            ModernHookRegistry.installFast("$TAG:detach", detach, HookInterceptor(after = { call ->
                val view = call.thisObject as? View ?: return@HookInterceptor
                observers.unwatch(view)
                states.remove(view)?.render(view, false)
            }))
            ModernHookRegistry.installFast("$TAG:update", update, HookInterceptor(after = { call ->
                val view = call.thisObject as? View ?: return@HookInterceptor
                // The system owns SIM policy, visibility, dialer routing and call state.
                // Until its first successful update, leave even a late-attached button alone.
                states.getOrPut(view, ::State).inCall =
                    if (call.throwable == null) call.argOrNull(0) as? Boolean else null
                refresh(view)
            }))
            if (touch != null) ModernHookRegistry.installFast("$TAG:touch", touch, HookInterceptor(before = { call ->
                val event = call.argOrNull(0) as? MotionEvent ?: return@HookInterceptor
                val view = call.thisObject as? View ?: return@HookInterceptor
                if (event.actionMasked == MotionEvent.ACTION_DOWN && ignoreTap(view)) call.result = false
            }))
            if (late || HotReloadLifecycle.isStaging) HotReloadLifecycle.afterCommit(::watchAttached)
        }

        private fun watchAttached() = SystemUiWindowViews.find(loader, buttonClass::isInstance).forEach(::watch)

        private fun watch(view: View) {
            if (view !in states) states[view] = State()
            if (passwordPage(view)) observers.watch(view)
            refresh(view)
        }

        private fun refresh(view: View) {
            val state = states[view] ?: return
            val hide = runCatching {
                !HotReloadLifecycle.isRetiring && view.isAttachedToWindow && view.isShown &&
                    view.windowVisibility == View.VISIBLE &&
                    EmergencyEntryRules.hide(enabled(), passwordPage(view), state.inCall)
            }.getOrDefault(false)
            state.render(view, hide)
        }

        private fun ignoreTap(view: View): Boolean {
            val keep = HookConfigSnapshot.boolean(KEEP_TOUCH, true)
            if (keep != false || view.isLongClickable || view.alpha != EmergencyEntryAppearance.HIDDEN) return false
            val hidden = EmergencyEntryRules.hide(enabled(), passwordPage(view), states[view]?.inCall)
            return EmergencyEntryRules.ignoreTap(hidden, keep, view.isLongClickable, hasAlternate(view))
        }

        // Verify the other native entry at the instant of the press. An installed dialer,
        // an invisible view on another PIN page or an SOS setting proves nothing here.
        private fun hasAlternate(primary: View): Boolean {
            val area = Rect()
            if (!primary.hasWindowFocus() || !primary.getGlobalVisibleRect(area)) return false
            val other = Rect()
            return states.any { (candidate, state) ->
                candidate !== primary && state.inCall == false && candidate is TextView &&
                    candidate.rootView === primary.rootView && !passwordPage(candidate) &&
                    candidate.isAttachedToWindow && candidate.isShown && candidate.isEnabled &&
                    candidate.isClickable && candidate.hasOnClickListeners() && candidate.text.isNotBlank() &&
                    candidate.getGlobalVisibleRect(other) && !Rect.intersects(area, other) &&
                    other.width() >= candidate.width && other.height() >= candidate.height &&
                    fullyVisible(candidate)
            }
        }

        private fun fullyVisible(view: View): Boolean {
            var current: View? = view
            while (current != null) {
                if (current.alpha != 1f) return false
                current = current.parent as? View
            }
            return true
        }
    }
}
