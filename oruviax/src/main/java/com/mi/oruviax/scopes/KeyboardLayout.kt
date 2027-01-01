package com.mi.oruviax.scopes

import android.content.res.Configuration
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsets
import com.mi.oruviax.launcher.icons.slot
import com.mi.oruviax.scopes.Option.KeyboardBottomLiftFix
import com.mi.oruviax.scopes.Option.KeyboardHideDismiss
import java.lang.reflect.Modifier
import java.util.IdentityHashMap
import java.util.WeakHashMap

private fun View.gestures() = Settings.Secure.getInt(context.contentResolver, "navigation_mode", 0) == 2

internal fun AppHost.keyboardLift() {
    val container = require(KeyboardLayout.container(symbols).className)
    check(View::class.java.isAssignableFrom(container))
    val helper = container.declaredMethods.single {
        it.name.startsWith("getBlurDelegateAdjustHelper") && it.parameterCount == 0
    }.apply { isAccessible = true }
    val margin = reflect(KeyboardLayout.margin(symbols, helper.returnType.name))
    val layout = container.getDeclaredMethod("getKeyboardLayout").apply { isAccessible = true }
    val (delegate, update, wrap) = container.declaredFields.mapNotNull { field ->
        if (Modifier.isStatic(field.modifiers) || field.type.declaredConstructors.none {
                it.parameterTypes.contentEquals(arrayOf(container))
            }) return@mapNotNull null
        field.type.declaredMethods.mapNotNull methods@{ method ->
            if (Modifier.isStatic(method.modifiers) || method.returnType != UNIT || method.parameterCount != 1)
                return@methods null
            val compat = method.parameterTypes.single()
            val factory = compat.declaredMethods.singleOrNull {
                Modifier.isStatic(it.modifiers) && it.returnType == compat && it.parameterCount == 2 &&
                    it.parameterTypes.toSet() == setOf(View::class.java, WindowInsets::class.java)
            } ?: return@methods null
            Triple(field, method, factory)
        }.singleOrNull()
    }.single()
    delegate.isAccessible = true
    update.isAccessible = true
    wrap.isAccessible = true
    val roots = delegate.type.declaredFields.filter {
        !Modifier.isStatic(it.modifiers) && it.type.isAssignableFrom(container)
    }.onEach { it.isAccessible = true }
    val viewFirst = wrap.parameterTypes.first() == View::class.java
    fun insets(view: View): Any? = view.rootWindowInsets?.let {
        if (viewFirst) wrap.invoke(null, view, it) else wrap.invoke(null, it, view)
    }
    fun ready(view: View) = KeyboardLayout.synchronize(
        enabled(KeyboardBottomLiftFix),
        Settings.Secure.getInt(view.context.contentResolver, "keyboard_position", 0) == 1,
        view.gestures(), view.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT,
        view.isAttachedToWindow && view.isShown,
    )
    // The first call can precede delivery of WindowInsetsCompat. Never replace an inset supplied by the IME.
    guarded(update, KeyboardBottomLiftFix) { call ->
        if (call.getArg(0) != null) return@guarded call.proceed()
        val root = roots.firstNotNullOfOrNull { it.get(call.thisObject)?.takeIf(container::isInstance) as? View }
        val actual = root?.takeIf(::ready)?.let(::insets) ?: return@guarded call.proceed()
        call.proceed(arrayOf(actual))
    }
    callers(symbols.data(update))
    val pending = IdentityHashMap<View, ViewTreeObserver.OnPreDrawListener>()
    fun cancel(view: View) {
        val callback = pending.remove(view) ?: return
        view.viewTreeObserver.takeIf { it.isAlive }?.removeOnPreDrawListener(callback)
    }
    fun schedule(view: View) {
        cancel(view)
        if (!enabled(KeyboardBottomLiftFix)) return
        val observer = view.viewTreeObserver.takeIf { it.isAlive } ?: return
        val listener = ViewTreeObserver.OnPreDrawListener {
            cancel(view)
            runCatching {
                if (!ready(view)) return@runCatching true
                val actual = insets(view) ?: return@runCatching true
                val keyboard = layout.invoke(view) as? View ?: return@runCatching true
                fun bottom() = (keyboard.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin
                val previous = bottom()
                update.invoke(delegate.get(view), actual)
                margin.invoke(helper.invoke(view))
                previous == bottom()
            }.getOrDefault(true)
        }
        pending[view] = listener
        observer.addOnPreDrawListener(listener)
        view.requestApplyInsets()
        view.invalidate()
    }
    after(exact(container.name, "onDetachedFromWindow", UNIT)) { call, _ -> cancel(call.thisObject as View) }
    val service = require(IME_SERVICE)
    val root = service.onlyField(container)
    after(exact(IME_SERVICE, "onWindowShown", UNIT)) { call, _ ->
        (root.get(call.thisObject) as? View)?.let(::schedule)
    }
    keyboardRefresh(KeyboardBottomLiftFix) {
        pending.keys.toList().forEach(::cancel)
        keyboardViews(container::isInstance).forEach(::schedule)
    }
}

internal fun AppHost.keyboardDismissButton() {
    val nav = require("android.inputmethodservice.navigationbar.NavigationBarView")
    val back = nav.getDeclaredMethod("getBackButton").apply { isAccessible = true }
    val button = back.returnType
    check(button.name == "android.inputmethodservice.navigationbar.ButtonDispatcher")
    val get = exact(button.name, "getVisibility", INT)
    val set = exact(button.name, "setVisibility", UNIT, INT)
    val changed = WeakHashMap<View, Int>()
    fun refresh(view: View, native: Boolean = false, detached: Boolean = false) {
        if (view.context.packageName != Hosts.Keyboard) return
        val dispatcher = back.invoke(view) ?: return
        val current = get.invoke(dispatcher) as Int
        val stock = if (!native && current == View.INVISIBLE) changed[view] ?: current else current
        val visible = if (detached || !enabled(KeyboardHideDismiss)) stock
            else KeyboardLayout.visibility(true, view.gestures(), stock)
        if (current != visible) set.invoke(dispatcher, visible)
        if (visible != stock) changed[view] = stock else changed.remove(view)
    }
    after(exact(nav.name, "updateNavButtonIcons", UNIT)) { call, _ ->
        refresh(call.thisObject as View, native = true)
    }
    nav.declaredMethods.filter {
        it.name in setOf("setNavbarFlags", "reorient", "onConfigurationChanged", "onAttachedToWindow")
    }.forEach(::deoptimize)
    after(exact(nav.name, "onDetachedFromWindow", UNIT)) { call, _ ->
        refresh(call.thisObject as View, detached = true)
    }
    bind("keyboard system navigation controller") {
        val controller = require("android.inputmethodservice.NavigationBarController")
        val frame = controller.slot("mNavigationBarFrame")
        check(ViewGroup::class.java.isAssignableFrom(frame.type))
        fun findBackView(node: View): View? {
            if (nav.isInstance(node)) return node
            if (node is ViewGroup) for (index in 0 until node.childCount) {
                findBackView(node.getChildAt(index))?.let { return it }
            }
            return null
        }
        after(exact(controller.name, "onWindowShown", UNIT)) { call, _ ->
            (frame.get(call.thisObject) as? View)?.let(::findBackView)?.let { refresh(it) }
        }
    }
    keyboardRefresh(KeyboardHideDismiss) {
        (keyboardViews(nav::isInstance) + changed.keys).distinct().forEach { refresh(it) }
    }
}
