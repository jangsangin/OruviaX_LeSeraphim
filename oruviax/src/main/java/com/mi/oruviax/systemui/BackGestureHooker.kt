package com.mi.oruviax.systemui

import android.content.Context
import android.graphics.Point
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import com.mi.oruviax.systemui.compat.HotReloadLifecycle
import com.mi.oruviax.systemui.compat.ModernHookRegistry
import com.mi.oruviax.systemui.compat.ModernHookRuntime
import com.mi.oruviax.systemui.compat.ModernHotReloadSession
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.WeakHashMap

internal object BackGestureHooker {
    private const val TAG = "OruviaX-BackGesture"
    private const val DETECTOR = "com.oplus.systemui.navigationbar.gesture.sidegesture.SideGestureDetector"
    private const val MANAGER = "com.oplus.systemui.navigationbar.gesture.sidegesture.view.SideGestureViewManager"
    private const val O15_MANAGER = "com.oplus.systemui.navigationbar.gesture.sidegesture.SideGestureViewManager"
    private const val CONFIG = "com.oplus.systemui.navigationbar.gesture.sidegesture.SideGestureConfiguration"
    private const val NAV_VIEW = "com.oplus.systemui.navigationbar.gesture.sidegesture.view.SideGestureNavView"
    private const val LEGACY_NAV_VIEW = "com.oplus.systemui.navigationbar.gesture.sidegesture.SideGestureNavView"
    private const val VIBRATION = "com.oplus.systemui.navigationbar.gesture.VibrationHelper"
    private const val POINT = "com.android.systemui.navigationbar.GesturePointContainerEx"
    private const val GESTURES = "$TAG:gestures"
    private val areaGetters = mapOf("getSideGestureAreaWidthLeft" to true, "getSideGestureAreaWidthRight" to false)

    private class Session(val settings: BackGestureSettings.State, val manager: Any?, val point: NativePoint?) {
        var accepted = false
        var side = 0
    }
    private data class Frame(val detector: Any, val event: MotionEvent, val session: Session)
    private val frames = ThreadLocal<Frame>()
    private val feedback = ThreadLocal<View>()
    private val emitting = ThreadLocal<Boolean>()
    fun hook(loader: ClassLoader, state: BackGestureSettings.State? = null) {
        if (state != null && !state.gestureHooks && !state.hapticHooks && !state.predictiveHooks && !state.inAppFix) return
        val current = { state ?: BackGestureSettings.xposed() }
        if (BackGestureRules.supportsInAppFix(Build.VERSION.SDK_INT)) {
            SystemUiHookActivation.installReversible(
                "$TAG:inAppProgress", setOf(BackGestureSettings.IN_APP_FIX), { current().inAppFix },
            ) { installInAppProgress(loader) }
        }
        val motion = MotionRouting(loader, current)
        val oldAosp = HotReloadLifecycle.hasRestoredState(AospBackPanelHooker.visualStateKey(loader))
        // In old builds the AOSP indicator installed first on these two shared host methods.
        val legacySlot = if (oldAosp) 1 else 0
        SystemUiHookActivation.installReversible(
            GESTURES, setOf(BackGestureSettings.AREA, BackGestureSettings.RELEASE),
            { current().gestureHooks }, canDeactivate = motion::canDetach,
        ) { motion.install(legacySlot) }
        SystemUiHookActivation.installReversible(
            "$TAG:area", setOf(BackGestureSettings.AREA), { current().area },
            legacyTarget = { it.declaringClass.name == CONFIG && it.name in areaGetters && it.parameterCount == 0 },
        ) { installArea(loader) }
        SystemUiHookActivation.installReversible(
            "$TAG:release", setOf(BackGestureSettings.RELEASE), { current().release },
            legacyTarget = {
                isFinishTarget(it) &&
                    (ModernHotReloadSession.current?.previousTargets?.count(::isFinishTarget) ?: 0) > legacySlot
            },
            canDeactivate = motion::canDetach,
        ) { installRelease(loader, legacySlot) }
        SystemUiHookActivation.installReversible(
            "$TAG:haptics", BackGestureSettings.feedbackKeys, { current().hapticHooks },
            legacyTarget = {
                (it.declaringClass.name == NAV_VIEW || it.declaringClass.name == LEGACY_NAV_VIEW) &&
                    it.name == "onUpdateGestureView" &&
                    it.parameterTypes.singleOrNull()?.name == POINT || it.declaringClass.name == VIBRATION &&
                    (it.name == "performKeyboardTouchFeedback" && it.parameterCount == 0 ||
                        it.name == "doVibrateCustomized" && it.parameterTypes.contentEquals(
                            arrayOf(Context::class.java, Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
                        ))
            },
            canDeactivate = motion::canDetach,
        ) { haptics(loader) { state?.hapticHooks ?: BackGestureSettings.usesAospHapticsXposed() } }
        BackGesturePrediction.register(loader, current)
    }

    private fun installInAppProgress(loader: ClassLoader) {
        val controller = loader.loadClass("com.android.wm.shell.back.BackAnimationController")
        val info = loader.loadClass("android.window.BackNavigationInfo")
        val tracker = loader.loadClass("android.window.BackTouchTracker")
        val received = controller.getDeclaredMethod("onBackNavigationInfoReceived", info, tracker)
        val start = controller.getDeclaredMethod("startBackNavigation", tracker)
        val edge = field(tracker, "mSwipeEdge")
        val currentInfo = field(controller, "mBackNavigationInfo")
        val allowed = controller.getDeclaredMethod("isAppProgressGenerationAllowed").apply { isAccessible = true }
        val type = info.getDeclaredMethod("getType")
        val animated = info.getDeclaredMethod("isAnimationCallback")
        val remote = info.getDeclaredMethod("isPrepareRemoteAnimation")
        val disable = info.getDeclaredMethod("disableAppProgressGenerationAllowed")
        require(received.returnType == Void.TYPE && disable.returnType == Void.TYPE &&
            edge.type == Integer.TYPE && allowed.returnType == java.lang.Boolean.TYPE)

        // ColorOS intercepts edge touches before DecorView can generate progress. Transfer
        // just this callback gesture to Shell before it decides who will send progress.
        ModernHookRegistry.installFast("$TAG:inAppProgress", received) { chain ->
            val owner = chain.thisObject
            val navigation = chain.args[0]
            val touch = chain.args[1]
            if (owner != null && navigation != null && touch != null) {
                try {
                    if (currentInfo.get(owner) === navigation && BackGestureRules.needsShellProgress(
                            type.invoke(navigation) as Int, edge.getInt(touch),
                            animated.invoke(navigation) as Boolean, remote.invoke(navigation) as Boolean,
                            allowed.invoke(owner) as Boolean,
                        )) {
                        disable.invoke(navigation)
                    }
                } catch (failure: Exception) {
                    HookLog.w(TAG, "Unable to transfer in-app back progress to Shell", failure)
                }
            }
            chain.proceed()
        }
        // The private receiver can be inlined into its caller.
        runCatching { ModernHookRuntime.requireModule().deoptimize(start) }
            .onFailure { HookLog.w(TAG, "Back navigation deoptimization unavailable", it) }
    }

    private fun isFinishTarget(target: Executable): Boolean =
        (target.declaringClass.name == MANAGER || target.declaringClass.name == O15_MANAGER) &&
        target.name == "onGestureFinished" && target.parameterTypes.singleOrNull()?.name == POINT

    private fun managerType(loader: ClassLoader): Class<*> =
        runCatching { loader.loadClass(MANAGER) }.getOrElse { loader.loadClass(O15_MANAGER) }

    private fun install(method: Method, legacySlot: Int = 0, hook: (XposedInterface.Chain) -> Any?) {
        ModernHookRegistry.installFastMigrating(
            "$TAG:${method.toGenericString()}", method, legacySlot, XposedInterface.Hooker(hook),
        )
        runCatching { ModernHookRuntime.requireModule().deoptimize(method) }
            .onFailure { HookLog.w(TAG, "Gesture deoptimization unavailable: ${method.name}", it) }
    }

    private fun field(type: Class<*>, name: String): Field = type.getDeclaredField(name).apply { isAccessible = true }

    private fun installArea(loader: ClassLoader) {
        val detector = loader.loadClass(DETECTOR)
        val config = loader.loadClass(CONFIG)
        val configuration = field(detector, "mSideGestureConfiguration")
        val size = field(detector, "mDisplaySize")
        for ((name, left) in areaGetters) {
            val getter = config.getDeclaredMethod(name)
            require(getter.returnType == Int::class.javaPrimitiveType)
            install(getter) { chain ->
                val frame = frames.get()
                if (frame == null || !frame.session.settings.area || frame.event.actionMasked != MotionEvent.ACTION_DOWN ||
                    configuration.get(frame.detector) !== chain.thisObject) return@install chain.proceed()
                val bounds = size.get(frame.detector) as Point
                val settings = frame.session.settings
                if (BackGestureRules.areaAllows(frame.event.y, bounds.y,
                    if (left) settings.leftHeight else settings.rightHeight,
                    if (left) settings.leftPosition else settings.rightPosition)) chain.proceed() else -1
            }
        }
    }

    private class NativePoint(loader: ClassLoader) {
        val type = loader.loadClass(POINT)
        val state = type.getDeclaredMethod("getState")
        val side = type.getDeclaredMethod("getSide")
    }

    private fun installRelease(loader: ClassLoader, legacySlot: Int) {
        val finished = managerType(loader).getDeclaredMethod("onGestureFinished", loader.loadClass(POINT))
        install(finished, legacySlot) { chain ->
            recordFinished(chain.thisObject, chain.args.firstOrNull())
            chain.proceed()
        }
    }

    // AOSP visual routing may consume the terminal visual callback before the next interceptor.
    fun recordFinished(manager: Any?, point: Any?) {
        val frame = frames.get() ?: return
        val native = frame.session.point ?: return
        if (point == null || frame.session.manager !== manager || frame.event.actionMasked != MotionEvent.ACTION_UP) return
        runCatching {
            frame.session.accepted = native.state.invoke(point) == 2
            frame.session.side = (native.side.invoke(point) as? Int ?: 0).coerceIn(0, 1)
        }.onFailure { frame.session.accepted = false }
    }

    private class MotionRouting(private val loader: ClassLoader, private val current: () -> BackGestureSettings.State) {
        private val sessions = WeakHashMap<Any, Session>()
        private val detector by lazy { loader.loadClass(DETECTOR) }
        private val manager by lazy { managerType(loader) }
        private val owner by lazy { field(detector, "mSideGestureViewManager") }
        private val allowed by lazy { field(detector, "mAllowGesture") }
        private val leftNav by lazy { field(manager, if (manager.name == O15_MANAGER) "mNavLeftView" else "navLeftView") }
        private val rightNav by lazy { field(manager, if (manager.name == O15_MANAGER) "mNavRightView" else "navRightView") }
        private val nativePoint by lazy {
            runCatching { NativePoint(loader) }
                .onFailure { HookLog.w(TAG, "Gesture release contract unavailable", it) }.getOrNull()
        }
        private val nativeFeedback by lazy { runCatching { NativeReleaseFeedback(loader) }.getOrNull() }
        private var lastReleaseInput = 0L

        fun install(legacySlot: Int) {
            val input = runCatching {
                detector.getDeclaredMethod("onMotionEventImpl", MotionEvent::class.java, Map::class.java)
            }.getOrElse { detector.getDeclaredMethod("onMotionEventImpl", MotionEvent::class.java) }
            check(input.returnType == Void.TYPE)
            BackGestureHooker.install(input, legacySlot) { chain ->
                val host = chain.thisObject ?: return@install chain.proceed()
                val event = chain.args.firstOrNull() as? MotionEvent ?: return@install chain.proceed()
                val action = event.actionMasked
                val session = synchronized(sessions) {
                    if (action != MotionEvent.ACTION_DOWN) {
                        sessions[host]?.also { lastReleaseInput = SystemClock.uptimeMillis() }
                    } else {
                        sessions.remove(host)
                        val settings = current()
                        if (!settings.gestureHooks || event.pointerCount != 1 ||
                            !event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN) ||
                            event.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER) return@synchronized null

                        val point = if (settings.release) nativePoint else null
                        val viewManager = if (point == null) null else owner.get(host)
                        Session(settings, viewManager, point).also {
                            if (viewManager != null) {
                                lastReleaseInput = SystemClock.uptimeMillis()
                                sessions[host] = it
                            }
                        }
                    }
                } ?: return@install chain.proceed()
                val previous = frames.get()
                frames.set(Frame(host, event, session))
                var completed = false
                try {
                    chain.proceed().also { completed = true }
                } finally {
                    try {
                        if (completed && session.manager != null && BackGestureRules.releaseHaptic(
                                session.settings.release, action, session.accepted, event.pointerCount,
                            )) {
                            val view = (if (session.side == 0) leftNav else rightNav).get(session.manager) as View
                            val scheme = session.settings.selectedHaptics
                            emit(view, scheme, release = true, native = if (scheme == 0) null else nativeFeedback)
                        }
                    } catch (error: Exception) {
                        HookLog.w(TAG, "Release feedback unavailable", error)
                    } finally {
                        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL || event.pointerCount != 1)
                            synchronized(sessions) { sessions.remove(host) }
                        if (previous == null) frames.remove() else frames.set(previous)
                    }
                }
            }
            HotReloadLifecycle.register(GESTURES, canReload = ::canDetach, waitForGesture = true,
                detach = { synchronized(sessions) { sessions.clear() } })
        }

        fun canDetach(): Boolean = synchronized(sessions) {
            sessions.keys.none { runCatching { allowed.getBoolean(it) }.getOrDefault(true) } &&
                SystemClock.uptimeMillis() - lastReleaseInput >= 700L
        }
    }

    private fun withFeedback(view: View, aospSelected: () -> Boolean, action: () -> Any?): Any? {
        val enabled = frames.get()?.session?.settings?.hapticHooks ?: aospSelected()
        if (!enabled) return action()
        val previous = feedback.get()
        feedback.set(view)
        return try { action() } finally { if (previous == null) feedback.remove() else feedback.set(previous) }
    }

    private fun haptics(loader: ClassLoader, aospSelected: () -> Boolean) {
        val helper = loader.loadClass(VIBRATION)
        val side = runCatching { loader.loadClass(NAV_VIEW) }.getOrElse { loader.loadClass(LEGACY_NAV_VIEW) }
        val point = loader.loadClass(POINT)
        val modern = helper.declaredMethods.filter {
            it.name == "performKeyboardTouchFeedback" && it.parameterCount == 0 ||
                it.name == "doVibrateCustomized" && it.parameterTypes.contentEquals(
                    arrayOf(Context::class.java, Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType))
        }
        val methods = modern.ifEmpty { listOf(helper.getDeclaredMethod("onPerformHapticFeedback")) }
        check(methods.all { it.returnType == Void.TYPE })
        install(side.getDeclaredMethod("onUpdateGestureView", point)) { chain ->
            withFeedback(chain.thisObject as View, aospSelected) { chain.proceed() }
        }
        for (method in methods) {
            install(method) { chain ->
                val current = feedback.get()
                if (emitting.get() == true || current == null) chain.proceed()
                else if (emit(current, 0, false)) null else chain.proceed()
            }
        }
        HookLog.i(TAG, "AOSP haptic adapter installed")
    }

    private class NativeReleaseFeedback(loader: ClassLoader) {
        private val helper = loader.loadClass(VIBRATION)
        private val instance = helper.getDeclaredMethod("getInstance", Context::class.java)
        private val perform = helper.getDeclaredMethod("onPerformHapticFeedback")

        fun emit(view: View): Boolean {
            perform.invoke(instance.invoke(null, view.context))
            return true
        }
    }

    private fun emit(view: View, scheme: Int, release: Boolean, native: NativeReleaseFeedback? = null): Boolean {
        if (!view.isAttachedToWindow || !view.isHapticFeedbackEnabled ||
            Settings.System.getInt(view.context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return false
        val previous = emitting.get()
        emitting.set(true)
        return try {
            if (scheme == 0) view.performHapticFeedback(if (release) HapticFeedbackConstants.GESTURE_END else 23)
            else native?.emit(view) ?: false
        } catch (error: Exception) {
            HookLog.w(TAG, "Native haptic feedback unavailable", error)
            false
        } finally { if (previous == null) emitting.remove() else emitting.set(previous) }
    }

}
