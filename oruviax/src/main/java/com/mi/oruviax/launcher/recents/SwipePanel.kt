package com.mi.oruviax.launcher.recents

import android.content.Context
import android.content.res.Resources
import android.graphics.Rect
import android.view.View
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.WeakHashMap

private const val RAPID = "com.oplus.quickstep.rapidreaction."
private const val PARAMS = RAPID + "panelparams."

private class SwipeAxis(private val type: Class<*>, options: Class<*>) {
    private fun find(result: Class<*>, vararg params: Class<*>) = type.declaredMethods.single {
        !Modifier.isStatic(it.modifiers) && it.returnType == result && it.parameterTypes.contentEquals(params)
    }
    val bounds = find(Void.TYPE, Context::class.java, Integer.TYPE, Integer.TYPE)
    val choose = find(Integer.TYPE, java.lang.Float.TYPE, Integer.TYPE, Integer.TYPE, Integer.TYPE)
    val decode = find(options, Integer.TYPE)
}

private class SwipeBindings(loader: ClassLoader) {
    val panel = loader.loadClass(RAPID + "widget.MultiTriggerPanelView").asSubclass(View::class.java)
    private val options = loader.loadClass(PARAMS + "TriggerPanelParams\$SelectionOptions")
    private val values = requireNotNull(options.enumConstants).associateBy { (it as Enum<*>).name }
    val floating = values.getValue("FLOATING_WINDOW")
    val split = values.getValue("SPLIT_WINDOW")
    val none = values.getValue("NONE")

    // Require a complete pair and exact host contracts before changing either orientation.
    val axis: Method
    val orientations: List<SwipeAxis>
    init {
        val names = listOf(
            listOf(PARAMS + "TriggerPanelParams", PARAMS + "a", PARAMS + "b"),
            listOf("ohb", "s7a", "v7a"),
            listOf("qkb", "s9a", "v9a"),
            listOf("bkb", "e9a", "h9a"),
        )
        val pair = names.firstNotNullOfOrNull { profile ->
            runCatching {
                val base = loader.loadClass(profile.first())
                val map = base.declaredMethods.single {
                    !Modifier.isStatic(it.modifiers) && it.returnType == Integer.TYPE &&
                        it.parameterTypes.contentEquals(arrayOf(options))
                }.apply { isAccessible = true }
                map to profile.drop(1).map { name ->
                    val type = loader.loadClass(name)
                    check(base.isAssignableFrom(type))
                    SwipeAxis(type, options)
                }
            }.getOrNull()
        } ?: error("No complete swipe panel profile")
        axis = pair.first
        orientations = pair.second
    }
}

internal fun installSwipePanel(api: XposedInterface, loader: ClassLoader, settings: () -> RecentSettings) {
    val host = SwipeBindings(loader)
    val widths = WeakHashMap<Any, Int>()
    val clips = WeakHashMap<View, Rect?>()
    RecentPanelHooks(api).install("swipe gestures") {
        for (orientation in host.orientations) {
            after(orientation.bounds) { chain, _ ->
                val owner = chain.thisObject ?: return@after
                val width = (chain.getArg(0) as Context).resources.displayMetrics.widthPixels
                if (width > 0) synchronized(widths) { widths[owner] = width }
            }
            hook(orientation.choose) { chain ->
                val result = chain.proceed() as Int
                val owner = chain.thisObject
                val prefs = settings()
                if (!prefs.simplify || owner == null || result and 0xf0 != 0x30) return@hook result
                val rotation = chain.getArg(2) as Int
                if (rotation !in 0..3) return@hook result
                val width = synchronized(widths) { widths[owner] } ?: Resources.getSystem().displayMetrics.widthPixels
                val offset = chain.getArg(1) as Int
                val edge = width * (0.5f - prefs.width / 100f)
                val inside = if (rotation == 3) offset <= -edge else offset >= edge
                if (!inside || width <= 0) return@hook result
                val axis = runCatching { host.axis.invoke(owner, host.floating) as Int }.getOrNull()
                axis?.takeIf { it and 0xf0 == 0x30 } ?: result
            }
            hook(orientation.decode) { chain ->
                val result = chain.proceed()
                if (result === host.split && settings().simplify) host.none else result
            }
        }

        // Never intercept ViewGroup.dispatchDraw. This view still receives normal focus,
        // progress and lifecycle events, including the final gesture callback.
        val layout = host.panel.getDeclaredMethod("onLayout", java.lang.Boolean.TYPE,
            Integer.TYPE, Integer.TYPE, Integer.TYPE, Integer.TYPE)
        val visibility = host.panel.getDeclaredMethod("setVisibility", Integer.TYPE)
        for (callback in listOf(layout, visibility)) {
            after(callback) { chain, _ ->
                val panel = chain.thisObject as View
                if (settings().simplify) {
                    if (!clips.containsKey(panel)) clips[panel] = panel.clipBounds
                    if (panel.clipBounds?.isEmpty != true) panel.clipBounds = Rect()
                } else if (clips.containsKey(panel)) {
                    panel.clipBounds = clips.remove(panel)
                }
            }
        }
    }
}
