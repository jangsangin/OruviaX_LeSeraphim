package com.mi.oruviax.seraphim.refresh

import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.MotionEvent
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.launcher.icons.slot
import com.mi.oruviax.seraphim.FeatureHost
import com.mi.oruviax.seraphim.HookLog
import com.mi.oruviax.seraphim.SeraphimHost
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.scopes.HostReflect
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/** Temporarily replace the OEM default-display 165 Hz pick while the screen is idle. */
internal object RefreshRateIdleHooker {
    private const val TAG = "RefreshRateIdle"
    private const val POLICY = "com.android.server.wm.OplusRefreshRatePolicyImpl"
    private const val PICK = "defaultPickPreferredId"
    private const val LISTENER = "android.view.WindowManagerPolicyConstants\$PointerEventListener"
    private const val REASON = "oruviax-165-idle"

    fun follow(app: SeraphimHost) = app.group("165 Hz idle", SeraphimKeys.RefreshUnlock, SeraphimKeys.Refresh165,
        wanted = { !DiagnosticData.paused && app.allows165() }) { Runtime(this).install() }

    private class Runtime(private val host: FeatureHost) {
        private val policyType = HostReflect.findClass(POLICY, host.loader)
        private val displayId = policyType.slot("mDisplayId")
        private val update = HostReflect.findMethodExact(policyType, "requestUpadate", arrayOf(String::class.java))
        private val main = Handler(Looper.getMainLooper())
        @Volatile private var running = false
        @Volatile private var wanted: Any? = null
        @Volatile private var binding: Binding? = null
        private val bind = Runnable {
            if (!DiagnosticData.paused) runCatching(::replaceBinding)
                .onFailure { HookLog.w(TAG, "Could not transfer the display listener", it) }
        }

        fun install() {
            val pick = HostReflect.findMethodExact(policyType, PICK, emptyArray())
            check(pick.returnType == Int::class.javaPrimitiveType)
            host.around(pick) { call ->
                val raw = call.proceed()
                val policy = call.thisObject
                if (raw !is Int || policy == null || !running) return@around raw
                val current = binding
                if (current != null && current.policy === policy) return@around current.input.pick(raw)
                if (wanted !== policy && displayId.getInt(policy) == Display.DEFAULT_DISPLAY) remember(policy)
                raw
            }
            for (name in listOf("getPreferredModeIdInternal", "getPreferredModeId")) {
                runCatching {
                    val caller = HostReflect.findMethodExact(policyType, name,
                        arrayOf(Float::class.javaPrimitiveType!!, Int::class.javaPrimitiveType!!))
                    check(host.deoptimize(caller))
                }.onFailure { HookLog.w(TAG, "Could not deoptimize OEM caller $name", it) }
            }
            host.own(::stop)
            host.onMain(::start)
        }

        @Synchronized private fun remember(policy: Any) {
            if (!running || wanted === policy) return
            wanted = policy
            main.removeCallbacks(bind)
            main.post(bind)
        }

        @Synchronized private fun start() {
            running = true
            main.removeCallbacks(bind)
            if (wanted != null) main.post(bind)
        }

        // Registration runs on main, outside the window-policy lock. Switching off uses the
        // same thread, so a queued bind can never register after the feature is switched off.
        private fun replaceBinding() {
            val policy = wanted ?: return
            if (!running || binding?.policy === policy) return
            binding?.close()
            binding = null
            runCatching {
                val next = Binding(policy, update)
                binding = next
                next.open()
            }.onFailure { error ->
                binding?.close()
                binding = null
                HookLog.w(TAG, "Could not bind idle touch to the primary display", error)
            }
        }

        private fun stop() {
            synchronized(this) {
                running = false
                wanted = null
                main.removeCallbacks(bind)
            }
            binding?.close()
            binding = null
        }
    }

    private class Binding(val policy: Any, update: Method) {
        private val handler = HostReflect.getObjectField(policy, "mHandler") as Handler
        private val display = checkNotNull(HostReflect.getObjectField(policy, "mDisplayContent"))
        private val type = Class.forName(LISTENER, false, display.javaClass.classLoader)
        private val register = HostReflect.findMethodExact(display.javaClass, "registerPointerEventListener", arrayOf(type))
        private val unregister = HostReflect.findMethodExact(display.javaClass, "unregisterPointerEventListener", arrayOf(type))
        // The last native re-pick can run after detach; it holds only the host method and policy.
        private val repick = nativeUpdate(update, policy)
        val input = RefreshRateIdleInput(
            arm = { handler.postDelayed(it, RefreshRateIdleRules.IDLE_DELAY_MS) },
            cancel = handler::removeCallbacks,
            update = { handler.post(repick) },
        )
        private var registered = false
        private val listener = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
            when (method.name) {
                "onPointerEvent" -> {
                    when ((args?.firstOrNull() as? MotionEvent)?.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> input.touch()
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> input.release()
                    }
                    null
                }
                "equals" -> proxy === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "OruviaX165IdleListener"
                else -> null
            }
        }

        fun open() {
            register.invoke(display, listener)
            registered = true
            input.start()
        }

        fun close() {
            if (!registered) return
            input.stop()
            handler.removeCallbacks(repick)
            unregister.invoke(display, listener)
            registered = false
            handler.post(repick)
        }
    }

    private fun nativeUpdate(method: Method, policy: Any) = Runnable {
        runCatching { method.invoke(policy, REASON) }
            .onFailure { HookLog.w(TAG, "Could not request an OEM refresh-rate update", it) }
    }
}
