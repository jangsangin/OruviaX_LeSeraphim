package com.mi.oruviax.launcher.layout

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import com.mi.oruviax.launcher.icons.*
import java.lang.ref.WeakReference

private data class Geometry(val parent: Int, val profile: Int, val width: Int, val height: Int, val orientation: Int)
private data class Form(val foldedDevice: Boolean, val tablet: Boolean) {
    val relevant get() = foldedDevice || tablet
}

/** Only recover on foldables and tablets. A rotation often delivers several profile and
 * layout callbacks; rebind once after two matching measurements, not once per callback. */
internal fun LayoutHost.installSearchRecovery(search: SearchBinding) {
    val features = type("com.android.common.util.AppFeatureUtils")
    val names = search.profile
    val device = names?.let { type(it.features) }
    val fold = features?.method("isFoldScreen") ?: names?.let { device?.method(it.fold) }
    val tablet = features?.method("isTablet") ?: names?.let { device?.method(it.tablet) }
    val form by lazy { Form(fold?.invoke(null) == true, tablet?.invoke(null) == true) }
    fun active() = search.active && settings.repair && form.relevant && search.instance() != null
    val layout = checkNotNull(if (search.named) search.base.method(if (search.legacy) "n" else search.alias("k", "e"), search.home)
        else search.base.shaped(BOOL, search.home, static = true))
    val knownMode = modeManager()
    val manager = knownMode ?: symbols.owner("change but idp is null")
    val getMode = manager.declaredMethods.single { it.returnType == manager && it.parameterCount == 0 &&
        java.lang.reflect.Modifier.isStatic(it.modifiers) }.apply { isAccessible = true }
    fun mode(named: String, alias: String, id: String) = manager.method(named) ?:
        if (knownMode != null) checkNotNull(manager.method(alias)) else symbols.mode(manager, id)
    val standard = mode("isStandardMode", "o", "Standard")
    val drawer = mode("isInDrawerMode", "l", "Drawer")
    val root = search.launcher.getMethod("getDragLayer")
    val dock = search.launcher.getMethod("getHotseat")
    val state = search.launcher.getMethod("getStateManager")
    val getState = state.returnType.getMethod("getState")
    val transitioning = state.returnType.getMethod("isInTransition")
    val normal = require(HOME + "LauncherState").slot("NORMAL")
    val profile = search.launcher.getMethod("getDeviceProfile")
    val container = require(CONTAINER)
    val reference = if (search.legacy) null else search.base.declaredFields.single { it.type == container }.apply { isAccessible = true }
    val getter = if (search.legacy) search.selected.method("l") else null
    val reset = if (search.legacy) search.selected.method("p", container) else null
    val size = if (search.named) search.selected.method(if (search.legacy) "d" else search.alias("b", "i"), Context::class.java)
        else search.selected.shaped(INT, Context::class.java)
    val resize = if (search.legacy) search.manager.method("v", search.home) else null
    val nativeWidth = if (names != null) search.manager.method(search.alias("h", "a"), search.home, INT) else null
    val screen = type("com.android.common.util.ScreenUtils")
    val folding = screen?.method("isChangingFoldState")
    val mismatched = listOf("isDragLayerUsingLargeScreenSize", "isDragLayerUsingSmallScreenSize")
        .mapNotNull { screen?.method(it, search.home) }
    val inline = if (search.google && names != null) type(names.screen)?.method("w", search.home) else null
    val resumed = search.launcher.method("isResumed") ?: search.launcher.method("hasBeenResumed")
    var owner = WeakReference<Activity>(null)
    var settled: Geometry? = null
    var requested: Geometry? = null
    var deadline = 0L
    fun bound(impl: Any): View? = (reference?.get(impl) ?: getter?.invoke(impl)) as? View
    fun synchronize(bar: View, dock: View) {
        if (!search.google) return
        bar.translationX = dock.translationX
        bar.translationY = dock.translationY
        bar.scaleX = dock.scaleX
        bar.scaleY = dock.scaleY
        bar.alpha = dock.alpha
        bar.visibility = dock.visibility
    }

    fun recover(activity: Activity): Boolean {
        if (!active() || activity.isFinishing || activity.isDestroyed || activity !== this.activity) return true
        if (resumed?.invoke(activity) == false || folding?.invoke(null) == true ||
            mismatched.any { it.invoke(null, activity) == true }) { settled = null; return false }
        val layer = root.invoke(activity) as? ViewGroup ?: return false
        val hotseat = dock.invoke(activity) as? View ?: return false
        val states = state.invoke(activity) ?: return false
        if (transitioning.invoke(states) == true || !layer.isAttachedToWindow || layer.isLayoutRequested ||
            layer.width <= 0 || layer.height <= 0) { settled = null; return false }
        val impl = search.instance() ?: return true
        val current = bound(impl)
        val bar = current?.takeIf { it.parent === layer && container.isInstance(it) }
        if (getState.invoke(states) !== normal.get(null)) {
            if (bar != null) synchronize(bar, hotseat)
            return true
        }
        val frame = Geometry(System.identityHashCode(layer), System.identityHashCode(profile.invoke(activity)),
            layer.width, layer.height, activity.resources.configuration.orientation)
        if (settled != frame) { settled = frame; return false }
        val usable = search.enabled.invoke(null, activity) == true && search.supported(impl, activity)
        if (!usable) return true
        if (inline?.invoke(null, activity) == true) {
            // The larger display owns an inline host. Never add a second floating copy.
            val area = hotseat.javaClass.method("getInlineQsbContainer")?.invoke(hotseat) as? ViewGroup ?: return true
            if (area.childCount == 0 && requested != frame) {
                requested = frame
                hotseat.javaClass.method("rebindHotseatForFoldStateChange")?.invoke(hotseat)
            }
            return true
        }
        if (layout.invoke(null, activity) != true) return true
        if (bar != null) {
            for (index in layer.childCount - 1 downTo 0) {
                val other = layer.getChildAt(index)
                if (container.isInstance(other) && other !== bar) layer.removeViewAt(index)
            }
            resize?.invoke(null, activity)
            val params = bar.layoutParams
            val height = size?.invoke(impl, activity) as? Int
            val count = (hotseat.javaClass.method("getShortcutsAndWidgets")?.invoke(hotseat) as? ViewGroup)?.childCount
            val width = if (count != null) nativeWidth?.invoke(null, activity, count) as? Int else null
            if (height != null && height > 0) params.height = height
            if (width != null && width > 0) params.width = width
            bar.requestLayout()
            synchronize(bar, hotseat)
            requested = null
            return true
        }
        if (requested == frame) return false
        if (current?.parent != null || (0 until layer.childCount).any { container.isInstance(layer.getChildAt(it)) }) return false
        if (current != null) {
            if (reference != null) reference.set(impl, null) else reset?.invoke(impl, null)
        }
        requested = frame
        if (search.google && search.legacy) search.selected.method("h", search.home)?.invoke(impl, activity)
        search.refresh.invoke(impl, activity, false)
        return false
    }

    val task = object : Runnable {
        override fun run() {
            val current = owner.get() ?: return
            bind("settle search view") {
                if (!recover(current) && SystemClock.uptimeMillis() < deadline && owner.get() === current) {
                    main.postDelayed(this, 60)
                }
            }
        }
    }
    fun schedule(activity: Activity) {
        main.removeCallbacks(task)
        if (!active()) return
        val now = SystemClock.uptimeMillis()
        if (now > deadline || owner.get() !== activity) requested = null
        settled = null
        owner = WeakReference(activity)
        deadline = now + 3_000L
        main.postDelayed(task, 60)
    }
    around(layout) { call ->
        if (call.proceed() == true) return@around true
        if (!active() || !form.tablet && !search.google) return@around false
        val activity = call.getArg(0) as? Activity ?: return@around false
        if (activity.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE) return@around false
        val mode = getMode.invoke(null)
        standard.invoke(mode) == true || drawer.invoke(mode) == true
    }
    if (search.legacy && search.google && search.support != null) around(search.support) { call ->
        call.proceed() == true || active() && (call.getArg(0) as? Context)?.let {
            runCatching { it.packageManager.getApplicationInfo(GOOGLE, 0).enabled }.getOrDefault(false)
        } == true
    }
    if (names != null && search.google) {
        type(names.engine)?.method(search.alias("j", "c"), search.home)?.takeIf { it.returnType == BOOL }?.let { predicate ->
            around(predicate) { call ->
                if (call.proceed() == true) return@around true
                val screen = call.getArg(0) as? Activity ?: return@around false
                if (!active() || inline?.invoke(null, screen) != true) return@around false
                val mode = getMode.invoke(null)
                (standard.invoke(mode) == true || drawer.invoke(mode) == true) && search.enabled.invoke(null, screen) == true
            }
        }
    }
    onRefresh(::schedule)
    search.launcher.methodsNamed("onConfigurationChanged", "onIdpChanged", "finishBindingItems", "onPause", "onDestroy")
        .forEach { method ->
            after(method) { call, _ ->
                val screen = call.thisObject as? Activity ?: return@after
                if (method.name == "onPause" || method.name == "onDestroy") {
                    if (owner.get() === screen) { owner.clear(); main.removeCallbacks(task) }
                } else if (screen === activity) schedule(screen)
            }
        }
    state.returnType.methodsNamed("onStateTransitionCanceled", "onStateTransitionEnd").forEach { method ->
        after(method) { call, _ ->
            val current = activity ?: return@after
            if (settings.repair && state.invoke(current) === call.thisObject) schedule(current)
        }
    }
}
