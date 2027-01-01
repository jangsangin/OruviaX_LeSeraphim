package com.mi.oruviax.scopes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.StateListDrawable
import android.view.View
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.launcher.icons.slot
import com.mi.oruviax.scopes.Option.*
import kotlin.math.min

internal fun Options.keyboardRadius(enter: Boolean, shortSide: Int): Float {
    val ratio = when {
        on(KeyboardKeyCorner) -> this[KeyboardKeyCornerValue]
        on(KeyboardMonet) -> if (enter) 100 else 45
        else -> 30
    }
    return shortSide * ratio / 200f
}

// Only drawables returned by the IME are decorated. Other host transitions never need interception.
internal class KeyboardDrawable(
    private val host: AppHost,
    val source: Drawable,
    private val name: String,
) : DrawableWrapper(source) {
    private val key = name.startsWith("key")
    private val toolbar = name == "bgHeaderItem"
    private val icon = name == "iconHeaderItem"
    private val shape = RectF()
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    private var sampled: Int? = null
    private var cachedTint: PorterDuffColorFilter? = null
    private var cachedColor: Int? = null

    private fun sample(): Int {
        sampled?.let { return it }
        if (source is ColorDrawable) return source.color
        val previous = Rect(source.bounds)
        val alpha = source.alpha
        val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        return try {
            source.alpha = 255
            source.setBounds(0, 0, bitmap.width, bitmap.height)
            source.draw(Canvas(bitmap))
            bitmap.getPixel(12, 12).also { sampled = it }
        } finally {
            source.bounds = previous
            source.alpha = alpha
            bitmap.recycle()
        }
    }

    override fun draw(canvas: Canvas) {
        val options = host.prefs
        val monet = options.on(KeyboardMonet)
        if (DiagnosticData.paused || !(monet || key && keyboardBackground.any(options::on) ||
                toolbar && keyboardTools.any(options::on) || icon && options.on(KeyboardToolbarIconAlpha))) {
            super.draw(canvas)
            return
        }
        val flat = when {
            key -> keyboardShape.any(options::on)
            toolbar -> monet || options.on(KeyboardToolbarNoShadow)
            else -> monet && name in KeyboardPalette.panels
        }
        val percent = when {
            icon && options.on(KeyboardToolbarIconAlpha) -> options[KeyboardToolbarIconAlphaValue]
            toolbar && options.on(KeyboardToolbarBgAlpha) -> options[KeyboardToolbarBgAlphaValue]
            key && options.on(KeyboardKeyAlpha) -> options[KeyboardKeyAlphaValue]
            else -> 100
        }
        val opacity = percent * (if (flat) source.alpha else 255) / 100
        if (opacity == 0) return
        shape.set(bounds)
        val saved = if (opacity < 255) canvas.saveLayerAlpha(shape, opacity) else -1
        try {
            if (flat) drawShape(canvas, options, monet) else drawNative(canvas, monet)
            if (toolbar && options.on(KeyboardToolbarOutline)) {
                val width = KeyboardPalette.density
                shape.inset(width, width)
                brush.style = Paint.Style.STROKE
                brush.color = KeyboardPalette.system("outline_variant") ?: Color.GRAY
                brush.strokeWidth = width
                brush.colorFilter = null
                if (!flat) brush.alpha = brush.alpha * source.alpha / 255
                val r = min(shape.width(), shape.height()) * .5f
                canvas.drawRoundRect(shape, r, r, brush)
            }
        } catch (_: RuntimeException) {
            super.draw(canvas)
        } finally {
            if (saved >= 0) canvas.restoreToCount(saved)
        }
    }

    private fun drawNative(canvas: Canvas, monet: Boolean) {
        val tint = if (monet) KeyboardPalette.role(name)?.let(KeyboardPalette::system) else null
        if (tint == null || source.colorFilter != null || source is KeyboardDrawable) {
            super.draw(canvas)
            return
        }
        if (tint != cachedColor) {
            cachedTint = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
            cachedColor = tint
        }
        // Mutating a live icon's color filter during draw invalidates its owner every frame.
        brush.colorFilter = cachedTint
        brush.alpha = 255
        val layer = canvas.saveLayer(shape, brush)
        try { super.draw(canvas) } finally { canvas.restoreToCount(layer) }
    }

    private fun drawShape(canvas: Canvas, options: Options, monet: Boolean) {
        val role = when {
            name.contains("Enter") || name.contains("Pressed") || toolbar && state.any {
                it == android.R.attr.state_pressed || it == android.R.attr.state_selected || it == android.R.attr.state_checked
            } -> "primary_container"
            toolbar || name.contains("Function") -> "secondary_container"
            key -> "surface_container_highest"
            else -> "surface_container_low"
        }
        brush.style = Paint.Style.FILL
        brush.color = if (monet) KeyboardPalette.system(role) ?: sample() else sample()
        brush.colorFilter = source.colorFilter
        val size = min(bounds.width(), bounds.height())
        val radius = when {
            toolbar -> size / 2f
            key -> options.keyboardRadius(name.contains("Enter"), size)
            else -> 0f
        }
        val density = KeyboardPalette.density
        if (key && !monet && !options.on(KeyboardKeyNoShadow)) {
            shape.inset(density, density)
            brush.setShadowLayer(density * .75f, 0f, density * .5f, 0x26000000)
        }
        try { canvas.drawRoundRect(shape, radius, radius, brush) } finally { brush.clearShadowLayer() }
        if (key && !monet && !options.on(KeyboardKeyNoOutline)) {
            brush.color = KeyboardPalette.system("outline_variant") ?: 0x40808080
            brush.style = Paint.Style.STROKE
            brush.strokeWidth = density / 3f
            canvas.drawRoundRect(shape, radius, radius, brush)
        }
    }
}

internal fun AppHost.keyboardToolbar() {
    val item = require(TOOL_ITEM)
    val icon = item.slot("a")
    val background = item.slot("c")
    val size = item.slot("d")
    val interactive = item.slot("l")
    val persistent = item.slot("m")
    check(icon.type == Drawable::class.java && background.type == StateListDrawable::class.java)
    check(size.type == INT && interactive.type == BOOL && persistent.type == BOOL)
    val surface = KeyboardDrawable(this, ColorDrawable(Color.WHITE), "bgHeaderItem")
    val icons = java.util.WeakHashMap<View, KeyboardDrawable>()
    val backgrounds = java.util.WeakHashMap<View, Pair<KeyboardDrawable, StateListDrawable>>()
    around(exact(TOOL_ITEM, "onDraw", UNIT, Canvas::class.java)) { call ->
        val options = prefs
        if (!keyboardTools.any(options::on)) return@around call.proceed()
        val view = call.thisObject as View
        val nativeIcon = icon.get(view) as? Drawable
        val nativeBackground = background.get(view) as? StateListDrawable
        val iconCallback = nativeIcon?.callback
        val backgroundCallback = nativeBackground?.callback
        val press = interactive.getBoolean(view)
        val always = persistent.getBoolean(view)
        val monet = options.on(KeyboardMonet)
        try {
            if (nativeIcon != null && (monet || options.on(KeyboardToolbarIconAlpha))) {
                val styled = icons[view]?.takeIf { it.source === nativeIcon }
                    ?: KeyboardDrawable(this, nativeIcon, "iconHeaderItem").also { icons[view] = it }
                styled.state = nativeIcon.state
                icon.set(view, styled)
            }
            if (monet) {
                val width = view.width - view.paddingLeft - view.paddingRight
                val height = view.height - view.paddingTop - view.paddingBottom
                val side = size.getInt(view).takeIf { it > 0 } ?: min(width, height)
                if (side > 0) {
                    val x = view.paddingLeft + (width - side) / 2
                    val y = view.paddingTop + (height - side) / 2
                    surface.setBounds(x, y, x + side, y + side)
                    surface.state = view.drawableState
                    surface.draw(call.getArg(0) as Canvas)
                    interactive.setBoolean(view, false)
                    persistent.setBoolean(view, false)
                }
            } else if (nativeBackground != null && (options.on(KeyboardToolbarBgAlpha) ||
                    options.on(KeyboardToolbarOutline) || options.on(KeyboardToolbarNoShadow))) {
                val styled = backgrounds[view]?.takeIf { it.first.source === nativeBackground } ?: run {
                    val layer = KeyboardDrawable(this, nativeBackground, "bgHeaderItem")
                    (layer to StateListDrawable().apply { addState(intArrayOf(), layer) }).also { backgrounds[view] = it }
                }
                background.set(view, styled.second)
            }
            call.proceed()
        } finally {
            if (nativeIcon != null) {
                icon.set(view, nativeIcon)
                nativeIcon.callback = iconCallback
            }
            if (nativeBackground != null) {
                background.set(view, nativeBackground)
                nativeBackground.callback = backgroundCallback
            }
            interactive.setBoolean(view, press)
            persistent.setBoolean(view, always)
        }
    }
    keyboardRefresh(*keyboardTools, KeyboardToolbarBgAlphaValue, KeyboardToolbarIconAlphaValue) {
        icons.clear()
        backgrounds.clear()
        keyboardViews(item::isInstance).forEach(View::invalidate)
    }
}
