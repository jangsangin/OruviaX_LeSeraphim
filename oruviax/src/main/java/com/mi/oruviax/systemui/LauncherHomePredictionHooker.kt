package com.mi.oruviax.systemui

import android.content.Context
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import com.mi.oruviax.launcher.layout.LayoutSymbols
import com.mi.oruviax.systemui.compat.HotReloadLifecycle
import com.mi.oruviax.systemui.compat.ModernHookRegistry
import com.mi.oruviax.systemui.compat.ModernHookRuntime
import io.github.libxposed.api.XposedInterface
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.WeakHashMap

internal object LauncherHomePredictionHooker {
    private const val TAG = "OruviaX-BackGesture"
    private const val KEY = "$TAG:launcherHome"
    private data class Frame(val owner: Any, val progress: Float, val edge: Int, val touchY: Float)

    fun hook(loader: ClassLoader, enabled: Boolean = true) {
        if (!enabled) return
        val gestures = java.util.Collections.newSetFromMap(WeakHashMap<Any, Boolean>())
        SystemUiHookActivation.installReversible(KEY, setOf(BackGestureSettings.PREDICTIVE),
            enabled = BackGestureSettings::usesPredictiveXposed,
            canDeactivate = { synchronized(gestures) { gestures.isEmpty() } },
        ) { install(loader, gestures) }
    }

    internal data class Playback(val type: Class<*>, val inlined: Boolean, val update: Method,
        val animator: Class<*>, val motion: Class<*>, val begin: Method, val callback: Class<*>)

    internal fun playback(loader: ClassLoader): Playback {
        val motion = loader.loadClass("android.window.BackMotionEvent")
        runCatching {
            resolve(loader.loadClass("com.android.quickstep.LauncherBackAnimationController"), motion, null)
        }.getOrNull()?.let { return it }

        // The animator and its callback move independently between launcher builds.
        // Follow the controller's typed field before opening a DEX session.
        runCatching {
            val controller = loader.loadClass("com.android.quickstep.d")
            check(controller.getDeclaredMethod("p", motion).returnType == Void.TYPE)
            val animator = controller.declaredFields.single { member ->
                member.name in setOf("Z", "Y") && member.type.declaredFields.count { it.type == motion } == 1 &&
                    member.type.declaredMethods.any { it.name == "d" && it.parameterTypes.singleOrNull() == Float::class.javaPrimitiveType }
            }.type
            val update = animator.getDeclaredMethod("d", Float::class.javaPrimitiveType)
            check(update.returnType == Void.TYPE && animator.declaredFields.count { it.type == motion } == 1)
            resolve(controller, motion, update)
        }.getOrNull()?.let { return it }

        val apk = requireNotNull(ModernHookRuntime.apk) { "Launcher source unavailable" }
        return LayoutSymbols(loader, apk).use { symbols ->
            val controller = symbols.owner("onBackProgressed touchX to progress: ",
                arguments = arrayOf(motion), result = Void.TYPE)
            val update = symbols.find("updateBackProgress, illegal appWindowToHomeMap")
                .single { it.paramTypeNames == listOf("float") && it.returnTypeName == "void" }
                .getMethodInstance(loader)
            resolve(controller, motion, update)
        }
    }

    private fun resolve(type: Class<*>, motion: Class<*>, resolvedUpdate: Method?): Playback {
        // On older builds the controller owns the animator, and passes it a callback
        // that captures the controller. R8 renamed both classes between releases.
        val animatorTypes = resolvedUpdate?.let { listOf(it.declaringClass) } ?: type.declaredFields
            .map { it.type }.distinct().filter { it.`package`?.name == type.`package`?.name }
        val begin = animatorTypes.flatMap { it.declaredMethods.asList() }.single { method ->
            method.returnType == Void.TYPE && method.parameterCount == 2 && method.parameterTypes[0] == motion &&
                method.parameterTypes[1].declaredFields.any {
                    !java.lang.reflect.Modifier.isStatic(it.modifiers) && (it.type == type || it.type == Any::class.java)
                }
        }
        val callback = begin.parameterTypes[1]
        val update = resolvedUpdate ?: callback.declaredMethods.single {
            it.returnType == Void.TYPE && it.parameterTypes.contentEquals(arrayOf(android.window.BackEvent::class.java))
        }
        return Playback(type, resolvedUpdate != null, update, begin.declaringClass, motion, begin, callback)
    }

    private fun install(loader: ClassLoader, gestures: MutableSet<Any>) {
        val (type, inlined, update, animator, motion, start, callback) = playback(loader)
        val event = if (inlined) motion else loader.loadClass("android.window.BackEvent")
        fun field(owner: Class<*>, name: String) = owner.getDeclaredField(name).apply { isAccessible = true }
        // The same-named RectF fields can represent different animation frames.
        // Choose one complete layout from the verified animator reference.
        val shifted = inlined && type.declaredFields.any { it.name == "Y" && it.type == animator }
        fun controllerField(old: String, current: String, next: String) =
            field(type, if (!inlined) old else if (shifted) next else current)
        val callbackOwner = callback.declaredFields.single {
            !java.lang.reflect.Modifier.isStatic(it.modifiers) && (it.type == type || it.type == Any::class.java)
        }.apply { isAccessible = true }
        val listenerField = if (inlined) animator.declaredFields.single { it.type == callback }
            .apply { isAccessible = true } else null
        val motionField = if (inlined) animator.declaredFields.single { it.type == motion }
            .apply { isAccessible = true } else null
        val bounds = controllerField("c", "r", "q")
        val initialTouch = controllerField("z", "F", "E")
        val current = controllerField("s", "y", "x")
        val crop = controllerField("o", "u", "t")
        val session = controllerField("q", "w", "v")
        val sessionProgress = field(session.type, "d")
        val initialRadius = controllerField("y", "E", "D")
        val currentRadius = controllerField("d0", "j0", "i0")
        val launcherReference = controllerField("w", "C", "B")
        val endRadius = type.getDeclaredMethod(if (inlined) "k" else "v").apply { isAccessible = true }
        val transform = type.declaredMethods.single { it.returnType == Void.TYPE &&
            it.parameterTypes.contentEquals(arrayOf(RectF::class.java, java.lang.Float.TYPE, Rect::class.java,
                java.lang.Float.TYPE, java.lang.Float.TYPE, java.lang.Boolean.TYPE)) }
        val finish = if (inlined) animator.getDeclaredMethod("c") else type.getDeclaredMethod("s")
        val edge = event.getDeclaredMethod("getSwipeEdge")
        val startEdge = motion.getDeclaredMethod("getSwipeEdge")
        val progress = event.getDeclaredMethod("getProgress")
        val touchY = event.getDeclaredMethod("getTouchY")
        require((callbackOwner.type == type || callbackOwner.type == Any::class.java) && bounds.type == Rect::class.java &&
            initialTouch.type == PointF::class.java && current.type == RectF::class.java && crop.type == Rect::class.java)
        require(listOf(sessionProgress, initialRadius, currentRadius).all { it.type == Float::class.javaPrimitiveType })
        require(WeakReference::class.java.isAssignableFrom(launcherReference.type))
        // Newer launchers keep the live listener and motion on the native animator itself.
        val frame = ThreadLocal<Frame>()
        var marginResources: android.content.res.Resources? = null
        var marginId = 0
        var logged = false
        fun owner(listener: Any?): Any? = listener?.takeIf(callback::isInstance)
            ?.let(callbackOwner::get)?.takeIf(type::isInstance)

        val hooked = mutableSetOf<Method>()
        fun hook(method: Method, action: (XposedInterface.Chain) -> Any?) {
            ModernHookRegistry.installFast("$KEY:${method.toGenericString()}", method, XposedInterface.Hooker(action))
            hooked += method
        }
        hook(finish) { chain ->
            try { chain.proceed() } finally { synchronized(gestures) { gestures.remove(chain.thisObject) } }
        }
        hook(transform) { chain ->
            val active = frame.get()
            if (active == null || active.owner !== chain.thisObject) return@hook chain.proceed()
            val owner = active.owner
            val screen = bounds.get(owner) as Rect
            val initial = initialTouch.get(owner) as PointF
            val context = (launcherReference.get(owner) as? WeakReference<*>)?.get() as? Context
                ?: return@hook chain.proceed()
            val resources = context.resources
            if (resources !== marginResources) {
                marginId = resources.getIdentifier("swipe_back_window_scale_x_margin", "dimen", context.packageName)
                marginResources = resources
            }
            val margin = if (marginId != 0) resources.getDimension(marginId) else 8f * resources.displayMetrics.density
            val projected = BackGestureRules.homePreview(screen.width().toFloat(), screen.height().toFloat(),
                active.progress, active.edge,
                active.touchY - initial.y, margin) ?: return@hook chain.proceed()
            val radius = initialRadius.getFloat(owner).let { start ->
                start + ((endRadius.invoke(owner) as Float) - start) * projected.progress
            }
            val rect = chain.args[0] as RectF
            rect.set(screen.left + projected.left, screen.top + projected.top,
                screen.left + projected.left + projected.width, screen.top + projected.top + projected.height)
            (current.get(owner) as RectF).set(rect)
            sessionProgress.setFloat(session.get(owner), projected.progress)
            currentRadius.setFloat(owner, radius)
            // Native cancellation and icon handoff read these same rectangles and crop bounds.
            val args = chain.args.toTypedArray()
            args[1] = radius
            args[2] = crop.get(owner)
            args[3] = 1f
            args[4] = projected.progress
            chain.proceed(args).also {
                if (!logged && active.progress > 0f) {
                    logged = true
                    HookLog.i(TAG, "AOSP launcher predictive frame applied")
                }
            }
        }
        hook(update) { chain ->
            val listener = if (inlined) listenerField?.get(chain.thisObject) else chain.thisObject
            val owner = owner(listener) ?: return@hook chain.proceed()
            val gesture = if (inlined) chain.thisObject else owner
            if (!synchronized(gestures) { gesture in gestures }) return@hook chain.proceed()
            val previous = frame.get()
            val sample = (if (inlined) motionField?.get(chain.thisObject) else chain.args[0]) ?: return@hook chain.proceed()
            val fraction = if (inlined) (chain.args[0] as Float) / 100f else progress.invoke(sample) as Float
            frame.set(Frame(owner, fraction, edge.invoke(sample) as Int, touchY.invoke(sample) as Float))
            try { chain.proceed() }
            finally { if (previous == null) frame.remove() else frame.set(previous) }
        }
        hook(start) { chain ->
            marginResources = null
            val owner = owner(chain.args.getOrNull(1))
            val gesture = (if (inlined) chain.thisObject else owner) ?: return@hook chain.proceed()
            synchronized(gestures) {
                if (owner != null && BackGestureSettings.usesPredictiveXposed() && startEdge.invoke(chain.args[0]) in listOf(0, 1))
                    gestures.add(gesture)
                else gestures.remove(gesture)
            }
            try { chain.proceed() } catch (failure: Throwable) {
                synchronized(gestures) { gestures.remove(gesture) }
                throw failure
            }
        }
        fun idleOrTransferable() = inlined || synchronized(gestures) { gestures.isEmpty() }
        HotReloadLifecycle.register(KEY,
            canReload = ::idleOrTransferable, waitForGesture = true,
            capture = { synchronized(gestures) { gestures.map { arrayOf(it, listenerField?.get(it)) }.toTypedArray() } },
            detach = { synchronized(gestures) { gestures.clear() } },
            restore = { saved ->
                if (inlined && saved is Array<*> && BackGestureSettings.usesPredictiveXposed()) synchronized(gestures) {
                    saved.filterIsInstance<Array<*>>().forEach { record ->
                        val host = record.getOrNull(0) ?: return@forEach
                        if (!animator.isInstance(host)) return@forEach
                        val listener = listenerField?.get(host) ?: return@forEach
                        val sample = motionField?.get(host) ?: return@forEach
                        if (listener === record.getOrNull(1) && startEdge.invoke(sample) in listOf(0, 1)) gestures.add(host)
                    }
                }
            })
        // R8 can inline the transform into its native caller. Deoptimize each
        // method at most once, after all four hooks have installed successfully.
        listOf(type, callback, animator).forEach { hooked.addAll(it.declaredMethods) }
        val module = ModernHookRuntime.requireModule()
        hooked.forEach { method ->
            runCatching { module.deoptimize(method) }.onFailure {
                HookLog.w(TAG, "Launcher animation deoptimization unavailable: ${method.name}", it)
            }
        }
        HookLog.i(TAG, "Native launcher predictive preview adapter installed")
    }
}
