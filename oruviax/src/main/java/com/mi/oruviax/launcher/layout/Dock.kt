package com.mi.oruviax.launcher.layout

import android.content.Context
import android.database.ContentObserver
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.View
import com.mi.oruviax.launcher.icons.*
import java.lang.reflect.Modifier
import java.util.WeakHashMap

internal const val MATERIAL = HOME + "uioverrides.states.blurdrawable."
private const val ICON_SETTING = "key_ux_icon_config"

internal class ScopedCall {
    private val depth = ThreadLocal<Int>()
    val inside get() = depth.get() != null
    fun run(call: Call): Any? {
        val old = depth.get()
        depth.set((old ?: 0) + 1)
        return try { call.proceed() } finally { if (old == null) depth.remove() else depth.set(old) }
    }
}

private data class DockState(val width: Int, val height: Int, val radius: Float?, val blur: Boolean, val mode: DockCorners)

internal fun LayoutHost.installDock() {
    val seat = require(HOME + "OplusHotseat")
    val render = checkNotNull(seat.method("setDockerBackground"))
    val update = checkNotNull(seat.method("updateDockerBgIfNecessary"))
    val surface = seat.slot("mDockerBackgroundDrawable")
    val children = seat.getMethod("getShortcutsAndWidgets")
    val views = WeakHashMap<View, DockState>()
    val creating = ScopedCall()
    val folder = runCatching { folderFraction(seat) }.getOrNull()
    var config = -1L
    var registered = false

    fun state(view: View): DockState {
        val options = settings
        val height = (children.invoke(view) as? View)?.measuredHeight?.takeIf { it > 0 } ?: view.measuredHeight
        val pixels = when (options.corners) {
            DockCorners.System -> null
            DockCorners.Custom -> options.radius * view.resources.displayMetrics.density
            DockCorners.Icon -> {
                val icon = iconRadius(config)
                val ratio = if (icon == .5f) icon else runCatching { folder?.invoke(view) }.getOrNull()
                    ?.takeIf { it.isFinite() && it >= 0f } ?: icon
                ratio?.times(height)
            }
        }
        return DockState(view.measuredWidth, height, pixels?.takeIf { height > 0 }?.coerceIn(0f, height * .5f),
            options.dockBlur, options.corners)
    }

    fun refresh(view: View, force: Boolean = false) {
        if (creating.inside || view.measuredWidth <= 0 || view.measuredHeight <= 0) return
        if (!settings.dock) {
            if (views.remove(view) != null) {
                update.invoke(view)
                view.invalidate()
            }
            return
        }
        if (!force && surface.get(view) != null && views[view] == state(view)) return
        render.invoke(view)
        view.invalidate()
    }

    fun observe(view: View) {
        if (registered || settings.corners != DockCorners.Icon) return
        val resolver = view.context.applicationContext.contentResolver
        fun read() { config = Settings.System.getLong(resolver, ICON_SETTING, -1L) }
        read()
        resolver.registerContentObserver(Settings.System.getUriFor(ICON_SETTING), false, object : ContentObserver(main) {
            override fun onChange(selfChange: Boolean) = bind("update Dock shape") {
                read()
                if (settings.dock && settings.corners == DockCorners.Icon) {
                    views.keys.toList().filter { it.isAttachedToWindow }.forEach { refresh(it, true) }
                }
            }
        })
        registered = true
    }

    bind("Dock blur") {
        val names = listOf("OplusBlurProperties\$Companion", "OplusBlurProperties")
        val available = names.firstNotNullOf { type(MATERIAL + it)?.method("isSupportNewBlur", Context::class.java) }
        val large = type("com.android.common.util.ScreenUtils")?.method("hasLargeDisplayFeatures")
            ?: sequenceOf("sp9", "xr9", "jr9").mapNotNull(::type).singleOrNull {
                it.method("v")?.returnType == BOOL && it.method("x")?.returnType == BOOL && it.method("d")?.returnType == BOOL
            }?.method("d")
            ?: run {
                val screen = symbols.owner("ScreenUtils#setCurrentDisplayRotation rotation=")
                symbols.data(render).invokes.single {
                    it.className == screen.name && it.paramCount == 0 && it.returnTypeName == "boolean"
                }.getMethodInstance(loader)
            }
        check(Modifier.isStatic(large.modifiers) && large.returnType == BOOL && available.returnType == BOOL)
        deopt(seat.name, render.name)
        around(available) { if (creating.inside && !settings.dockBlur) false else it.proceed() }
        around(large) { if (creating.inside && settings.dockBlur) true else it.proceed() }
    }
    bind("Dock material") { materialCorners() }
    seat.method("updateBlurParams", FLOAT)?.let { params ->
        around(params) { call ->
            val view = call.thisObject as? View
            val radius = if (view != null && settings.dock) state(view).radius else null
            if (radius == null) call.proceed() else call.proceed(arrayOf(radius))
        }
    }
    around(render) { call ->
        val view = call.thisObject as? View ?: return@around call.proceed()
        if (!settings.dock) return@around call.proceed()
        bind("observe icon radius") { observe(view) }
        val result = creating.run(call)
        bind("Dock appearance") {
            val current = state(view)
            val background = surface.get(view)
            if (current.radius != null && background is GradientDrawable) {
                (background.mutate() as GradientDrawable).cornerRadius = current.radius
            }
            views[view] = current
        }
        result
    }
    around(update) { call ->
        val view = call.thisObject as? View ?: return@around call.proceed()
        if (!settings.dock) return@around call.proceed()
        if (surface.get(view) == null && !creating.inside) render.invoke(view)
        null
    }
    seat.methodsNamed("onMeasure", "onWallpaperBrightnessChanged").forEach { method ->
        after(method) { call, _ -> refresh(call.thisObject as View, method.name != "onMeasure") }
    }
    val hotseat = checkNotNull(require(LAUNCHER).method("getHotseat"))
    onRefresh { screen -> (hotseat.invoke(screen) as? View)?.takeIf(seat::isInstance)?.let { refresh(it) } }
}

private fun iconRadius(bits: Long): Float? {
    val theme = (bits ushr 4 and 15).toInt()
    if ((bits ushr 12 and 15) != 0L || theme !in 2..3 && theme !in 6..9) return null
    val value = (bits ushr 48 and 4095).toInt()
    return when {
        value <= 75 -> value / 150f
        value and 0xf00 == 0x100 -> .31f
        else -> null
    }
}

private fun LayoutHost.folderFraction(seat: Class<*>): (View) -> Float {
    val activity = seat.slot("mLauncher")
    val profile = activity.type.getMethod("getDeviceProfile")
    val icons = profile.returnType.slot("mIconParam")
    val getter = icons.type.method("getIconSizePx")
    val pixels = icons.type.field("d")
    val radius = listOf("IconUtils", "i6").firstNotNullOf { owner ->
        type("com.android.common.util." + owner)?.methodsNamed("getFolderIconRadius", "w")?.singleOrNull {
            Modifier.isStatic(it.modifiers) && it.returnType == FLOAT &&
                it.parameterTypes.contentEquals(arrayOf(Context::class.java, FLOAT, INT, INT, BOOL))
        }
    }.apply { isAccessible = true }
    return { view ->
        val metrics = icons.get(profile.invoke(activity.get(view)))
        val size = ((getter?.invoke(metrics) ?: pixels?.get(metrics)) as Number).toFloat()
        if (size <= 0) Float.NaN else (radius.invoke(null, view.context, size, 2, 1, true) as Float) / size
    }
}

private fun LayoutHost.materialCorners() {
    val info = require(ITEM)
    val shape = require(MATERIAL + "BlurTransitionDrawable").methodsNamed("resolveCornerTypeAndWeight").single {
        it.parameterCount == 2 && INT in it.parameterTypes && info in it.parameterTypes
    }
    val sample = info.getConstructor().newInstance()
    info.getMethod("setSpanXY", INT, INT).invoke(sample, 2, 1)
    val index = shape.parameterTypes.indexOf(INT)
    for (type in listOf("LayerBlurDrawable", "RenderEffectDrawable")) deopt(MATERIAL + type, "setCornerRadius")
    around(shape) { call ->
        if (call.getArg(index) != 4 || !settings.dock) return@around call.proceed()
        val scene = when (settings.corners) {
            DockCorners.System -> return@around call.proceed()
            DockCorners.Icon -> 16
            DockCorners.Custom -> 9
        }
        val item = sample.takeIf { scene == 16 }
        call.proceed(if (index == 0) arrayOf(scene, item) else arrayOf(item, scene))
    }
}
