package com.mi.oruviax.launcher.pages

import android.animation.Animator
import android.app.Activity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.mi.oruviax.launcher.icons.*
import com.mi.oruviax.launcher.layout.BOOL
import java.lang.reflect.Modifier

internal fun LibraryHost.installStateRoutes() {
    val handlers = states.entry("getStateHandlers")
    val start = states.entry("onStateTransitionStart", stateType)
    val end = states.entry("onStateTransitionEnd", stateType)
    after(handlers) { call, value -> fromManager(call.thisObject)?.panel?.remap(value) }
    for (method in listOf(start, end)) {
        around(method) { call ->
            val session = fromManager(call.thisObject)?.takeIf { it.active } ?: return@around call.proceed()
            val dest = call.getArg(0)
            if (method == start) bind("native state start") { session.nativeState(dest, true) }
            val result = if (dest === allApps) asDrawer { call.proceed() } else call.proceed()
            if (method == end) bind("native state end") { session.nativeState(dest, false) }
            result
        }
    }
    check(installed(handlers, start, end))
    val home = states.method("goToState", stateType, BOOL, java.lang.Long.TYPE, Animator.AnimatorListener::class.java)
    val routes = states.methodsNamed("createAnimationToNewWorkspace", "createAnimationToNewWorkspaceInternal",
        "goToStateAnimated", "goToToggleStateWithSpringStart").filter { it.parameterTypes.firstOrNull() == stateType }
    for (method in routes + listOfNotNull(home)) {
        around(method) { call ->
            val session = fromManager(call.thisObject)?.takeIf { it.active } ?: return@around call.proceed()
            when (call.getArg(0)) {
                normal -> when {
                    session.returning -> {
                        val args = call.args.toTypedArray()
                        args[0] = allApps
                        asDrawer { call.proceed(args) }
                    }
                    method == home && call.getArg(1) == true &&
                        session.back(call.getArg(3) as? Animator.AnimatorListener) -> null
                    else -> call.proceed()
                }
                allApps -> asDrawer { call.proceed() }
                else -> call.proceed()
            }
        }
    }
    states.method("getRestState")?.let { method ->
        around(method) { if (fromManager(it.thisObject)?.returning == true) allApps else it.proceed() }
    }
    val transitions = controller.methodsNamed("uninterested", "setState", "setStateWithAnimation")
    for (method in transitions) {
        around(method) { call ->
            val session = sessions.firstOrNull { it.active && it.panel?.controller === call.thisObject }
                ?: return@around call.proceed()
            if (method.name == "setStateWithAnimation" && session.transitioning) null else asDrawer { call.proceed() }
        }
    }
    check(transitions.any { it.name == "setStateWithAnimation" && installed(it) })
    type(HOME + "statemanager.StateManagerInjector")?.method("injectReapplyState")?.let { method ->
        val activity = method.declaringClass.slot("mActivity")
        around(method) { call ->
            val session = fromActivity(activity.get(call.thisObject))
            if (session?.active == true && session.state === allApps) asDrawer { call.proceed() } else call.proceed()
        }
    }
    apps.method("resetToMainPageWhenSupportCategory")?.let { method ->
        around(method) { if (fromView(it.thisObject) != null) null else it.proceed() }
    }
    val launching = apps.entry("onStartingActivity", require(BUBBLE))
    deopt(launching.declaringClass.name, launching.name)
    around(launching) { call ->
        val panel = fromView(call.thisObject)?.takeIf { it.active } ?: return@around call.proceed()
        val session = fromActivity(panel.screen)
        bind("library origin") { session?.starting(call.getArg(0) as? View) }
        try { asDrawer { call.proceed() } } catch (error: Throwable) { session?.releaseReturn(); throw error }
    }
    launcher.methodsNamed("getFirstMatchForAppClose").forEach { method ->
        around(method) { call ->
            val session = fromActivity(call.thisObject)?.takeIf { it.active } ?: return@around call.proceed()
            bind("app close target") { session.panel?.layout?.prepareReturn(session.returningFolder) }
            asDrawer { call.proceed() }
        }
        bind("library app return") { api.deoptimize(method) }
    }
    launcher.method("isBackToAllApps")?.let { method ->
        around(method) { if (fromActivity(it.thisObject)?.returning == true) true else it.proceed() }
    }
    bind("quickstep library return") {
        val target = require("com.android.quickstep.GestureState\$GestureEndTarget")
        val owner = sequenceOf("com.android.quickstep.r3", "xj5", "pk5", "rk5").mapNotNull(::type).firstOrNull { t ->
            t.declaredMethods.any { it.parameterTypes.singleOrNull() == target && stateType.isAssignableFrom(it.returnType) }
        } ?: symbols.owner("resetFullscreenProgress, state =")
        val resolve = owner.declaredMethods.single {
            !it.isBridge && it.parameterTypes.singleOrNull() == target && stateType.isAssignableFrom(it.returnType)
        }
        val activity = owner.declaredMethods.single { Modifier.isStatic(it.modifiers) && it.parameterCount == 0 &&
            Activity::class.java.isAssignableFrom(it.returnType) }.apply { isAccessible = true }
        around(resolve) { call ->
            if ((call.getArg(0) as? Enum<*>)?.name == "HOME" &&
                fromActivity(activity.invoke(null))?.returning == true) allApps else call.proceed()
        }
    }
}

internal fun LibraryHost.installTouchGuards() {
    type(APPS + "OplusDrawerCanBeBlockedUtilsKt")?.methodsNamed("isDrawerOpenGestureAtCollapsedProgress")
        ?.filter { it.parameterCount > 0 && it.returnType == BOOL }?.forEach { method ->
            around(method) { if (fromActivity(it.getArg(0))?.active == true) false else it.proceed() }
        }
    val controllers = HOME + "uioverrides.touchcontrollers."
    for (name in listOf(controllers + "OplusPortraitStatesTouchController", controllers + "PortraitStatesTouchController",
        controllers + "NavBarToHomeTouchController", HOME + "touch.AllAppsSwipeController")) {
        val touch = type(name) ?: continue
        val owner = touch.field("mLauncher") ?: continue
        for (method in touch.methodsNamed("canInterceptTouch\$2", "canInterceptTouch", "onControllerInterceptTouchEvent")) {
            if (method.returnType != BOOL || method.parameterTypes.singleOrNull() != MotionEvent::class.java) continue
            around(method) { if (fromActivity(owner.get(it.thisObject))?.active == true) false else it.proceed() }
        }
    }
    for (name in listOf("OplusCategoryPagedView", "OplusAllAppsRecyclerView")) {
        val methods = if (name.endsWith("PagedView")) listOf("onInterceptTouchEvent", "onTouchEvent")
            else listOf("shouldInterceptBeyondTopAndBottom")
        for (method in type(APPS + name)?.methodsNamed(*methods.toTypedArray()).orEmpty()) {
            if (method.returnType != BOOL || method.parameterTypes.singleOrNull() != MotionEvent::class.java) continue
            around(method) { if (fromView(it.thisObject)?.active == true) false else it.proceed() }
        }
    }
}

internal fun LibraryPanel.ownsFolder(folder: ViewGroup) = active && contains(folder.member("mFolderIcon"))

private fun ViewGroup.iconNodes(bubble: Class<*>): Set<View> {
    val icons = linkedSetOf<View>()
    fun visit(v: View) {
        if (bubble.isInstance(v)) icons.add(v)
        if (v is ViewGroup) for (index in 0 until v.childCount) visit(v.getChildAt(index))
    }
    visit(this)
    val manager = member("sOPlusFolderExtV2").member("mFolderAninatorManager")
    val animating = manager.member("mAllAnimIconBubbleTextView") as? List<*>
    animating?.forEach { if (it is View && bubble.isInstance(it)) icons.add(it) }
    return icons
}

internal fun LibraryPanel.closeFolders(force: Boolean) {
    val layer = screen.query("getDragLayer") as? ViewGroup ?: return
    val folders = (0 until layer.childCount).mapNotNull { layer.getChildAt(it) as? ViewGroup }
        .filter { it.javaClass.name == CATEGORY && ownsFolder(it) && (force || it.query("isOpen") != true) }
    if (folders.isEmpty()) return
    host.asDrawer {
        for (folder in folders) {
            folder.query("resetFolderAnimator")
            if (folder.parent != null) folder.javaClass.method("close", BOOL)?.invoke(folder, false)
        }
    }
}

internal fun LibraryHost.installFolders() {
    val category = require(CATEGORY)
    val bubble = require(BUBBLE)
    val nodes = bubble.method("setMultiNodeEnable", BOOL, BOOL, BOOL)
    val clear = bubble.methodsNamed("setOriginFancyDrawable").singleOrNull { it.parameterCount == 1 }
        ?.apply { isAccessible = true }
    category.method("closeQuitAllApp", BOOL)?.let { method ->
        around(method) { call ->
            if (sessions.any { it.returning && it.returningFolder === call.thisObject }) null else call.proceed()
        }
    }
    around(category.entry("closeComplete", BOOL)) { call ->
        val folder = call.thisObject as ViewGroup
        val session = sessions.firstOrNull { it.panel?.ownsFolder(folder) == true } ?: return@around call.proceed()
        val icons = runCatching { folder.iconNodes(bubble) }.getOrDefault(emptySet())
        val result = asDrawer { call.proceed() }
        if (session.returningFolder === folder) session.releaseReturn()
        bind("release library folder") {
            for (icon in icons) {
                nodes?.invoke(icon, false, false, false)
                clear?.invoke(icon, null as Any?)
            }
            if (folder.query("isOpen") != true) (folder.parent as? ViewGroup)?.removeView(folder)
            session.panel?.layout?.restoreFolder()
        }
        result
    }
    for (owner in listOf(HOME + "Launcher", LAUNCHER)) deopt(owner, "onNewIntent", "closeOpenFolder")
}
