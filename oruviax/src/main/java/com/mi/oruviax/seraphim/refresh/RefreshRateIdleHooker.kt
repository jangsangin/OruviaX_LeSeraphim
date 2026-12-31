package com.mi.oruviax.seraphim.refresh

import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.MotionEvent
import com.mi.oruviax.seraphim.HookLog
import com.mi.oruviax.seraphim.SystemUiHookActivation
import com.mi.oruviax.seraphim.compat.HotReloadLifecycle
import com.mi.oruviax.seraphim.compat.ModernHookRegistry
import com.mi.oruviax.seraphim.compat.ModernHookRuntime
import com.mi.oruviax.seraphim.compat.ModernReflect
import com.mi.oruviax.seraphim.compat.SafeModeRuntime
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/** Temporarily replace the OEM default-display 165 Hz pick while the screen is idle. */
internal object RefreshRateIdleHooker {
    private const val TAG = "RefreshRateIdle"
    private const val POLICY = "com.android.server.wm.OplusRefreshRatePolicyImpl"
    private const val PICK = "defaultPickPreferredId"
    private const val LISTENER = "android.view.WindowManagerPolicyConstants\$PointerEventListener"
    private const val OWNER = "system:165-idle"
    private const val BINDING = "$OWNER:display"
    private const val REASON = "oruviax-165-idle"

    fun observe(loader: ClassLoader?) {
        SystemUiHookActivation.installReversible(
            OWNER, setOf(RefreshRateSettings.UNLOCK, RefreshRateSettings.UNLOCK_165),
            enabled = { !SafeModeRuntime.blocked && RefreshRateSettings.active165() },
        ) { Runtime(loader).install() }
    }

    private class Runtime(loader: ClassLoader?) {
        private val policyType = ModernReflect.findClass(POLICY, loader)
        private val displayId = generateSequence<Class<*>>(policyType) { it.superclass }
            .mapNotNull { runCatching { it.getDeclaredField("mDisplayId") }.getOrNull() }.first()
            .apply { isAccessible = true }
        private val update = ModernReflect.findMethodExact(policyType, "requestUpadate", arrayOf(String::class.java))
        private val main = Handler(Looper.getMainLooper())
        @Volatile private var running = false
        @Volatile private var wanted: Any? = null
        @Volatile private var binding: Binding? = null
        private val bind = Runnable {
            HotReloadLifecycle.withHook({}) {
                runCatching(::replaceBinding).onFailure { HookLog.w(TAG, "Could not transfer the display listener", it) }
            }
        }

        fun install() {
            val pick = ModernReflect.findMethodExact(policyType, PICK, emptyArray())
            check(pick.returnType == Int::class.javaPrimitiveType)
            ModernHookRegistry.installFast("refresh-165-idle:pick", pick, XposedInterface.Hooker { chain ->
                val raw = chain.proceed()
                val policy = chain.thisObject
                if (raw !is Int || policy == null || !running) return@Hooker raw
                val current = binding
                if (current != null && current.policy === policy) return@Hooker current.input.pick(raw)
                if (wanted !== policy && displayId.getInt(policy) == Display.DEFAULT_DISPLAY) {
                    remember(policy)
                }
                raw
            })
            for (name in listOf("getPreferredModeIdInternal", "getPreferredModeId")) {
                runCatching {
                    val caller = ModernReflect.findMethodExact(policyType, name,
                        arrayOf(Float::class.javaPrimitiveType!!, Int::class.javaPrimitiveType!!))
                    check(ModernHookRuntime.requireModule().deoptimize(caller))
                }.onFailure { HookLog.w(TAG, "Could not deoptimize OEM caller $name", it) }
            }
            HotReloadLifecycle.register(BINDING, capture = { wanted }, detach = ::stop,
                restore = ::start, resumeAfterRejection = { start(wanted) })
            HotReloadLifecycle.afterCommit { start(wanted) }
        }

        @Synchronized private fun remember(policy: Any) {
            if (!running || wanted === policy) return
            wanted = policy
            main.removeCallbacks(bind)
            main.post(bind)
        }

        @Synchronized private fun start(saved: Any?) {
            running = true
            if (wanted == null) wanted = saved
            main.removeCallbacks(bind)
            if (wanted != null) main.post(bind)
        }

        // Registration runs on main, outside the window-policy lock. Detach/restore use the
        // same thread, so a queued bind can never register after its generation is detached.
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
        private val handler = ModernReflect.getObjectField(policy, "mHandler") as Handler
        private val display = checkNotNull(ModernReflect.getObjectField(policy, "mDisplayContent"))
        private val type = Class.forName(LISTENER, false, display.javaClass.classLoader)
        private val register = ModernReflect.findMethodExact(display.javaClass, "registerPointerEventListener", arrayOf(type))
        private val unregister = ModernReflect.findMethodExact(display.javaClass, "unregisterPointerEventListener", arrayOf(type))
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
