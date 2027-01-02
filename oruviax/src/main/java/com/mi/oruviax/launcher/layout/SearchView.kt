package com.mi.oruviax.launcher.layout

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.mi.oruviax.launcher.icons.*
import java.lang.reflect.Modifier
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

private fun ViewGroup.bar(type: Class<*>): View? {
    for (i in 0 until childCount) getChildAt(i)?.takeIf(type::isInstance)?.let { return it }
    return null
}

/** 17.6.3 boxes these fields. Field.get/set also work on the older primitive fields. */
internal class SearchWidgetScale(widget: Class<*>) {
    private val x = widget.slot("mChildScaleX")
    private val y = widget.slot("mChildScaleY")
    init {
        check(listOf(x, y).all { (it.type == FLOAT || it.type == Float::class.javaObjectType) &&
            !Modifier.isStatic(it.modifiers) })
    }

    fun read(view: Any): Pair<Float, Float>? {
        val sx = x.get(view) as? Float ?: return null
        val sy = y.get(view) as? Float ?: return null
        return sx to sy
    }

    fun reset(view: Any) {
        x.set(view, 1f)
        y.set(view, 1f)
    }
}

internal fun LayoutHost.installSearchSize(binding: SearchBinding) {
    val container = require(CONTAINER)
    val layer = require(HOME + "OplusDragLayer")
    val root = binding.launcher.getMethod("getDragLayer")
    if (binding.google) bind("inline search width") { inlineSize(binding, container) }
    val measure = layer.getDeclaredMethod("onMeasure", INT, INT)
    around(measure) { call ->
        val scale = if (binding.active) settings.width else 100
        if (scale == 100) return@around call.proceed()
        val group = call.thisObject as ViewGroup
        val params = group.bar(container)?.layoutParams as? FrameLayout.LayoutParams ?: return@around call.proceed()
        val stock = params.width
        val available = View.MeasureSpec.getSize(call.getArg(0) as Int) - group.paddingLeft - group.paddingRight -
            params.leftMargin - params.rightMargin
        if (stock <= 0 || available <= 0) return@around call.proceed()
        // Change the measure input for this pass only. A later rotation must start at stock width.
        val width = (stock * (scale / 100f)).roundToInt().coerceIn(1, available)
        params.width = width
        try { call.proceed() } finally { params.width = stock }.also {
            // Since 17.6.3 the hotseat puts its own width back within this pass.
            val bar = group.bar(container)?.takeIf { it.visibility != View.GONE && it.measuredWidth != width } ?: return@also
            bar.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(bar.measuredHeight, View.MeasureSpec.EXACTLY))
        }
    }
    var lastWidth = 100
    val original = WeakHashMap<View, Pair<Float, Float>>()
    val widget = require(HOME + "widget.CustomLauncherAppWidgetHostView")
    val setter = checkNotNull(widget.method("setChildScale", FLOAT, FLOAT))
    val scales = SearchWidgetScale(widget)
    fun inside(view: View): Boolean {
        var node = view.parent
        while (node is View) {
            if (container.isInstance(node)) return true
            node = node.parent
        }
        return false
    }
    around(setter) { call ->
        val view = call.thisObject as View
        if (binding.active && inside(view)) {
            original[view] = (call.getArg(0) as Float) to (call.getArg(1) as Float)
            call.proceed(arrayOf(1f, 1f))
        } else {
            original.remove(view)
            call.proceed()
        }
    }
    after(widget.getDeclaredMethod("onLayout", BOOL, INT, INT, INT, INT)) { call, _ ->
        val view = call.thisObject as ViewGroup
        if (binding.active && inside(view)) {
            if (!original.containsKey(view)) {
                original[view] = scales.read(view) ?: return@after
            }
            scales.reset(view)
            view.getChildAt(0)?.let { child -> child.scaleX = 1f; child.scaleY = 1f }
        }
    }
    onRefresh { screen ->
        val next = if (binding.active) settings.width else 100
        if (lastWidth != next) (root.invoke(screen) as? ViewGroup)?.bar(container)?.requestLayout()
        lastWidth = next
        if (!binding.active) {
            val restore = original.toMap()
            original.clear()
            for ((view, values) in restore) if (inside(view)) {
                setter.invoke(view, values.first, values.second)
                view.requestLayout()
            }
        }
    }
}

private fun LayoutHost.inlineSize(binding: SearchBinding, container: Class<*>) {
    val helper = require(HOME + "hotseat.animations.HotseatResizeHelper\$Companion")
    val width = helper.getDeclaredMethod("getQsbWidgetRealWidth", Context::class.java)
    check(width.returnType == INT && Modifier.isStatic(width.modifiers))
    val dock = binding.launcher.getMethod("getHotseat")
    val holder = require(HOME + "OplusHotseat").getMethod("getInlineQsbContainer")
    around(width) { call ->
        val baseline = call.proceed() as Int
        if (baseline <= 0 || !binding.active || settings.width == 100) baseline
        else (baseline * (settings.width / 100f)).roundToInt().coerceAtLeast(1)
    }
    onRefresh { activity ->
        val seat = dock.invoke(activity)?.takeIf(holder.declaringClass::isInstance) ?: return@onRefresh
        val area = holder.invoke(seat) as? ViewGroup ?: return@onRefresh
        val view = area.bar(container) ?: return@onRefresh
        val target = width.invoke(null, activity) as Int
        val params = view.layoutParams
        if (target > 0 && target != params.width) {
            params.width = target
            view.requestLayout()
        }
    }
}

internal fun LayoutHost.installSearchMenu(binding: SearchBinding) {
    if (!binding.google) return
    val menu = HOME + "popup.OplusBaseSystemShortcut\$CustomizeSearchBoxAppearance"
    val action = require(menu)
    val info = action.slot("mItemInfo")
    val activity = action.slot("mTarget")
    fun googleItem(receiver: Any?): Any? = runCatching {
        val value = info.get(receiver) ?: return null
        val component = value.javaClass.method("getTargetComponent")?.invoke(value) as? ComponentName
        value.takeIf { component?.packageName == GOOGLE }
    }.getOrNull()
    type(menu + "Setting")?.methodsNamed("isEnabled")?.forEach { predicate ->
        around(predicate) { call ->
            if (binding.active && googleItem(call.thisObject) != null) false else call.proceed()
        }
    }
    around(action.getDeclaredMethod("onClick", View::class.java)) { call ->
        val item = if (binding.active) googleItem(call.thisObject) else null
        if (item == null) return@around call.proceed()
        val opened = runCatching {
            val screen = activity.get(call.thisObject) as Activity
            val id = item.javaClass.slot("appWidgetId").getInt(item)
            val widget = AppWidgetManager.getInstance(screen).getAppWidgetInfo(id)
            check(widget?.configure?.packageName == GOOGLE)
            val owner = screen.javaClass.getMethod("getAppWidgetHost").invoke(screen) as AppWidgetHost
            owner.startAppWidgetConfigureActivityForResult(screen, id, 0, 13, null)
        }.isSuccess
        if (!opened) return@around call.proceed()
        bind("close search menu") {
            require(HOME + "popup.PopupMenuManager").getMethod("closeOpenContainerCompat").invoke(null)
        }
        null
    }
}

internal fun LayoutHost.keepSearchGrid(binding: SearchBinding) {
    fun compatible(owner: Class<*>): Boolean {
        val fields = owner.declaredFields.filter { Modifier.isStatic(it.modifiers) }
        if (fields.none { it.type == owner } || fields.count { it.type == AtomicBoolean::class.java } < 2) return false
        val methods = owner.declaredMethods
        return owner.method("getLogTag")?.returnType == String::class.java &&
            methods.any { it.parameterTypes.singleOrNull() == binding.home && !Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE } &&
            methods.any { it.parameterTypes.singleOrNull() == ComponentName::class.java && it.returnType == BOOL } &&
            methods.any { it.parameterTypes.contentEquals(arrayOf(Context::class.java, BOOL)) &&
                Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE }
    }
    val name = sequenceOf("bu0", "nu0", "du0", "vt0").mapNotNull(::type).firstOrNull(::compatible)
        ?: symbols.find("BottomSearchCompat").filter { it.name == "getLogTag" }.mapNotNull { type(it.className) }
            .single(::compatible)
    val layout = name.declaredMethods.single {
        it.parameterTypes.singleOrNull() == binding.home && !Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE
    }
    val alert = name.declaredMethods.single {
        it.parameterTypes.contentEquals(arrayOf(Context::class.java, BOOL)) && Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE
    }
    val known = name.name in listOf("bu0", "du0", "vt0")
    val flag = AtomicBoolean::class.java.name
    val warning = if (binding.named) name.field(binding.alias("r", "q"))?.takeIf { it.type == AtomicBoolean::class.java && Modifier.isStatic(it.modifiers) }
        else symbols.data(alert).usingFields.map { it.field }.distinctBy { it.descriptor }.singleOrNull { it.typeName == flag }
            ?.getFieldInstance(loader)?.apply { isAccessible = true }
    around(layout) { if (binding.active) null else it.proceed() }
    around(alert) { if (binding.active) null else it.proceed() }
    // On 17.6 o(Context) reports actual search usage. Only older builds used it for the warning.
    if (name.name in listOf("du0", "vt0")) name.method("o", Context::class.java)?.takeIf { it.returnType == BOOL }?.let {
        around(it) { call -> if (binding.active) false else call.proceed() }
    }
    // Two checks have this shape. Only the one for the warning reads the flags.
    if (!known) name.declaredMethods.singleOrNull {
        Modifier.isStatic(it.modifiers) && it.returnType == BOOL && it.parameterTypes.contentEquals(arrayOf(Context::class.java)) &&
            symbols.data(it).usingFields.any { use -> use.field.typeName == flag }
    }?.let { needed -> around(needed) { call -> if (binding.active) false else call.proceed() } }
    onRefresh { if (binding.active) (warning?.get(null) as? AtomicBoolean)?.set(false) }
}
