package com.mi.oruviax.scopes

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.view.View
import android.view.inputmethod.EditorInfo
import com.mi.oruviax.launcher.icons.slot
import com.mi.oruviax.scopes.Option.*
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.IdentityHashMap
import java.util.WeakHashMap
import kotlin.math.min

private fun AppHost.backgroundMethod() = reflect(KeyboardRenderer.background(symbols)).also {
    check(View::class.java.isAssignableFrom(it.declaringClass))
}

private fun AppHost.keyCodes(): Map<Int, String> = runCatching {
    val codes = require(KEYBOARD + "base.enums.KeyCode")
    val value = codes.getDeclaredMethod("getValue")
    codes.enumConstants.orEmpty().associate { value.invoke(it) as Int to (it as Enum<*>).name }
}.getOrDefault(emptyMap())

internal fun AppHost.keyboardKeyBackground() {
    val background = backgroundMethod()
    val code = background.parameterTypes.first().slot("a")
    check(code.type == INT)
    val codes = keyCodes()
    val cache = IdentityHashMap<Drawable, MutableMap<String, KeyboardDrawable>>()
    around(background) { call ->
        val original = call.proceed() as? Drawable ?: return@around null
        if (!keyboardBackground.any(prefs::on)) return@around original
        val role = KeyboardRenderer.style(codes[code.getInt(call.getArg(0))].orEmpty(), call.getArg(1) == true)
        val native = (original as? KeyboardDrawable)?.source ?: original
        synchronized(cache) {
            if (cache.size >= 96) cache.clear()
            cache.getOrPut(native) { mutableMapOf() }.getOrPut(role) { KeyboardDrawable(this, native, role) }
        }
    }
    callers(symbols.data(background))
    keyboardRefresh(*keyboardBackground, KeyboardKeyCornerValue, KeyboardKeyAlphaValue) { synchronized(cache) { cache.clear() } }
}

private fun edgeField(type: Class<*>) = type.declaredFields.singleOrNull {
    Modifier.isStatic(it.modifiers) && Drawable::class.java.isAssignableFrom(it.type) &&
        it.type.methods.any { method -> method.name == "setEdgeEnable" }
}?.apply { isAccessible = true }

private fun AppHost.effects(renderer: Class<*>) = KeyboardRenderer.effects(symbols, renderer.name)
    .mapNotNull { runCatching { reflect(it) }.getOrNull() }

internal fun AppHost.keyboardAmbientShadow() {
    val renderer = backgroundMethod().declaringClass
    val ambient = effects(renderer).single { edgeField(it.declaringClass) == null }
    around(ambient) { call ->
        if (enabled(KeyboardKeyNoShadow) || enabled(KeyboardMonet)) null else call.proceed()
    }
    callers(symbols.data(ambient))
}

private class EdgeKeys(type: Class<*>, private val codes: Map<Int, String>) {
    private val code = type.slot("a")
    private val left = type.slot("b")
    private val right = type.slot("c")
    private val top = type.slot("d")
    private val bottom = type.slot("e")
    private val eligible = type.slot("E")

    init {
        check(listOf(code, left, right, top, bottom).all { it.type == INT } && eligible.type == BOOL)
    }

    fun next(iterator: Iterator<*>, prefs: Options): Float? {
        while (iterator.hasNext()) {
            val key = iterator.next() ?: continue
            if (!eligible.getBoolean(key)) continue
            val size = min(right.getInt(key) - left.getInt(key), bottom.getInt(key) - top.getInt(key))
            if (size > 0) return prefs.keyboardRadius(codes[code.getInt(key)]?.contains("ENTER") == true, size)
        }
        return null
    }
}

private data class EdgeFrame(val canvas: Canvas, val options: Options, val iterator: Iterator<*>?)

internal fun AppHost.keyboardEdges() {
    val background = backgroundMethod()
    val (pass, field) = effects(background.declaringClass).mapNotNull { method ->
        edgeField(method.declaringClass)?.let { method to it }
    }.single()
    val type = field.type
    val corner = type.getMethod("setCornerRadius", FLOAT)
    val edge = type.getMethod("setEdgeEnable", BOOL)
    val shadow = type.getMethod("setShadowEnable", BOOL)
    val draw = exact(type.name, "draw", UNIT, Canvas::class.java)
    val keys = runCatching { EdgeKeys(background.parameterTypes.first(), keyCodes()) }.getOrNull()
    val frame = ThreadLocal<EdgeFrame>()
    around(pass) { call ->
        val options = prefs
        if (!keyboardShape.any(options::on)) return@around call.proceed()
        val iterator = if (options.on(KeyboardKeyCorner) || options.on(KeyboardMonet))
            (call.getArg(1) as? List<*>)?.iterator() else null
        frame.during(EdgeFrame(call.getArg(0) as Canvas, options, iterator)) { call.proceed() }
    }
    around(draw) { call ->
        val current = frame.get() ?: return@around call.proceed()
        val effect = call.thisObject ?: return@around call.proceed()
        if (effect !== field.get(null) || call.getArg(0) !== current.canvas) return@around call.proceed()
        val radius = current.iterator?.let { keys?.next(it, current.options) }
        val noEdge = current.options.on(KeyboardKeyNoOutline)
        val noShadow = current.options.on(KeyboardKeyNoShadow)
        try {
            if (radius != null) corner.invoke(effect, radius)
            if (noEdge) edge.invoke(effect, false)
            if (noShadow) shadow.invoke(effect, false)
            call.proceed()
        } finally {
            if (radius != null) corner.invoke(effect, 8f * KeyboardPalette.density)
            if (noEdge) edge.invoke(effect, true)
            if (noShadow) shadow.invoke(effect, true)
        }
    }
    callers(symbols.data(pass))
    deoptimize(pass)
}

private class KeyMarks(renderer: Class<*>, key: Class<*>, private val maps: List<Field>) {
    private val secondary = key.slot("t")
    private val left = key.slot("b")
    private val right = key.slot("c")
    private val type = renderer.declaredFields.single {
        it.type.name == KEYBOARD + "base.enums.KeyboardType"
    }.apply { isAccessible = true }

    init { check(secondary.type == TEXT && left.type == INT && right.type == INT) }

    fun resolve(owner: Any?, key: Any?, options: Options): Mark? {
        val name = (type.get(owner) as? Enum<*>)?.name.orEmpty()
        val hide = KeyboardRenderer.hide(name, options)
        if (!hide && !options.on(KeyboardCenterMarks)) return null
        val text = (secondary.get(key) as? String)?.takeIf { it.isNotEmpty() } ?: return null
        val mapped = maps.firstNotNullOfOrNull { (it.get(null) as? Map<*, *>)?.get(text) as? String }
        return Mark(text, mapped, hide, (left.getInt(key) + right.getInt(key)) / 2f)
    }
}

private data class Mark(val raw: String, val mapped: String?, val hide: Boolean, val center: Float)
private data class LabelFrame(val canvas: Canvas, val mark: Mark?, val scale: Int)

private fun AppHost.labelMaps(renderer: Class<*>) = renderer.declaredMethods.filter { Canvas::class.java in it.parameterTypes }
    .flatMap { method -> runCatching { symbols.data(method).usingFields.map { it.field } }.getOrDefault(emptyList()) }
    .distinctBy { it.descriptor }.filter { Modifier.isStatic(it.modifiers) }.mapNotNull { data ->
        runCatching {
            data.getFieldInstance(loader).takeIf { Map::class.java.isAssignableFrom(it.type) }?.apply { isAccessible = true }
        }.getOrNull()
    }

internal fun AppHost.keyboardLabels() {
    val background = backgroundMethod()
    val renderer = background.declaringClass
    val key = background.parameterTypes.first()
    val draws = renderer.declaredMethods.filter {
        it.returnType == UNIT && it.parameterTypes.contentEquals(arrayOf(Canvas::class.java, key))
    }
    check(draws.isNotEmpty())
    val marks = runCatching { KeyMarks(renderer, key, labelMaps(renderer)) }.getOrNull()
    check(marks != null || enabled(KeyboardKeyFontScale))
    val frame = ThreadLocal<LabelFrame>()
    // A frame exists only for the native, static keycaps. Restrict the paint adjustment to their
    // own canvas and restore it even if the IME throws. No editor or candidate text is inspected.
    draws.forEach { method ->
        around(method) { call ->
            val options = prefs
            if (!keyboardText.any(options::on)) return@around call.proceed()
            val mark = marks?.resolve(call.thisObject, call.getArg(1), options)
            val scale = if (options.on(KeyboardKeyFontScale)) options[KeyboardKeyFontScaleValue] else 100
            frame.during(LabelFrame(call.getArg(0) as Canvas, mark, scale)) { call.proceed() }
        }
    }
    val text = Canvas::class.java.getDeclaredMethod("drawText", TEXT, FLOAT, FLOAT, Paint::class.java)
    around(text) { call ->
        val active = frame.get() ?: return@around call.proceed()
        if (call.thisObject !== active.canvas) return@around call.proceed()
        val mark = active.mark?.takeIf { call.getArg(0) == it.raw || call.getArg(0) == it.mapped }
        if (mark?.hide == true) return@around null
        if (mark == null && active.scale == 100) return@around call.proceed()
        val paint = call.getArg(3) as Paint
        val original = paint.textSize
        try {
            if (active.scale != 100) paint.textSize = original * active.scale / 100f
            if (mark == null) call.proceed() else {
                val word = call.getArg(0) as String
                call.proceed(call.args.toTypedArray().apply { this[1] = mark.center - paint.measureText(word) / 2f })
            }
        } finally {
            if (active.scale != 100) paint.textSize = original
        }
    }
}

internal fun AppHost.keyboardRefreshKeys() {
    val renderer = backgroundMethod().declaringClass
    val refresh = exact(renderer.name, "setDrawRefresh", UNIT, BOOL)
    val seen = WeakHashMap<View, Options>()
    fun invalidate(view: View) {
        refresh.invoke(view, true)
        seen[view] = prefs
        view.invalidate()
    }
    around(exact(renderer.name, "onDraw", UNIT, Canvas::class.java)) { call ->
        val view = call.thisObject as View
        if (seen.put(view, prefs) !== prefs) refresh.invoke(view, true)
        call.proceed()
    }
    renderer.declaredMethods.filter { Canvas::class.java in it.parameterTypes }.forEach(::deoptimize)
    keyboardRefresh(*keyboardBackground, *keyboardText, KeyboardKeyAlphaValue, KeyboardKeyCornerValue, KeyboardKeyFontScaleValue) {
        keyboardViews(renderer::isInstance).forEach(::invalidate)
    }
    bind("keyboard input view refresh") {
        val start = require(IME_SERVICE).declares("onStartInputView", UNIT, EditorInfo::class.java, BOOL)
            ?: exact("android.inputmethodservice.InputMethodService", "onStartInputView", UNIT, EditorInfo::class.java, BOOL)
        after(start) { _, _ ->
            if (keyboardBackground.any(prefs::on) || keyboardText.any(prefs::on)) {
                seen.keys.toList().filter { it.isAttachedToWindow }.forEach { it.invalidate() }
            }
        }
    }
}
