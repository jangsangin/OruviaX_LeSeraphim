package com.mi.oruviax.launcher.icons

import android.graphics.drawable.AdaptiveIconDrawable
import com.mi.oruviax.launcher.tryDeoptimize
import com.mi.oruviax.launcher.tryLauncherAction
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentMap
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal object PageImage {
    // These keys belong exclusively to the three ItemInfoWithIcon maps.
    private const val OFFSET = 0x4f580000
    fun key(size: PageSpan) = OFFSET + size.encode()
    fun isExtension(key: Int) = key in OFFSET..(OFFSET + 32 * 65)
    fun inset(top: Int, height: Int, icon: Int) = top.coerceIn(0, (height - icon).coerceAtLeast(0))

    fun raster(width: Int, height: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return width to height
        val scale = minOf(1.0, 2048.0 / maxOf(width, height), sqrt(1048576.0 / width / height))
        return maxOf(1, (width * scale).toInt()) to maxOf(1, (height * scale).toInt())
    }

    // The rectangular cover generators use the short side. The unknown
    // format fallback sizes everything from height.
    fun variant(width: Int, height: Int) = when {
        width > height -> PageSpan(2, 1)
        height > width -> PageSpan(1, 2)
        else -> PageSpan(2, 2)
    }

    data class Box(val left: Int, val top: Int, val width: Int, val height: Int)

    /** The shader covers the entire destination with the background bitmap.
     * Invert that scale for the foreground, including its transparent margins.
     * Rectangular covers use a 74% glyph, square covers use 49%. */
    fun foreground(width: Int, height: Int, icon: Float, layerWidth: Int, layerHeight: Int,
                   fgWidth: Int, fgHeight: Int): Box? {
        if (minOf(width, height, layerWidth, layerHeight, fgWidth, fgHeight) <= 0 ||
            !icon.isFinite() || icon <= 0f) return null
        val cover = maxOf(width.toDouble() / layerWidth, height.toDouble() / layerHeight)
        val side = minOf(width, height).toDouble()
        val glyph = maxOf(minOf(side, icon.toDouble()) * .74, side * .49)
        val fraction = if (width == height) .49 else .74
        val scale = minOf(1.0, glyph / (fraction * cover * minOf(fgWidth, fgHeight)))
        val w = (fgWidth * scale).roundToInt().coerceAtLeast(1)
        val h = (fgHeight * scale).roundToInt().coerceAtLeast(1)
        return Box((layerWidth - w) / 2, (layerHeight - h) / 2, w, h)
    }
}

/** One synchronous load, including the launcher's drawable-to-bitmap conversion. */
internal class PageRaster {
    var icon = 0f
    private var restore: (() -> Unit)? = null

    fun fit(art: AdaptiveIconDrawable, width: Int, height: Int) {
        if (restore != null || icon <= 0f || width <= 0 || height <= 0) return
        val foreground = art.foreground ?: return
        val background = art.background ?: return
        if (foreground === background) return
        val original = art.copyBounds()
        val old = foreground.copyBounds()
        val oldBackground = background.copyBounds()
        restore = {
            art.bounds = original
            background.bounds = oldBackground
            foreground.bounds = old
        }
        // Prime the exact bounds the bitmap converter will set. Repeating
        // these bounds leaves the layer positions intact for hardware draw.
        art.setBounds(0, 0, width, height)
        val layer = background.bounds
        // Framework adaptive icons may have a negative inset for parallax.
        // Only the launcher's zero-origin layers use the cover transform.
        if (layer.left != 0 || layer.top != 0) return
        val fg = foreground.bounds
        val fit = PageImage.foreground(width, height, icon, layer.width(), layer.height(), fg.width(), fg.height())
            ?: return
        foreground.setBounds(fit.left, fit.top, fit.left + fit.width, fit.top + fit.height)
    }

    fun finish() = tryLauncherAction("restore adaptive icon layers") { restore?.invoke() }
}

internal fun IconHost.installPageImages(items: PageItems, utils: Class<*>, spec: Method): ThreadLocal<PageRaster> {
    val info = require(HOME + "model.data.ItemInfoWithIcon")
    val access = ThreadLocal<PageSpan>()
    val rendering = ThreadLocal<PageRaster>()
    val maps = mapOf(
        "updateMorphIconCache" to info.slot("mMorphIconCache"),
        "updateFancyMorphIconCache" to info.slot("mFancyMorphIconCache"),
        "updateClusterIconCache" to info.slot("mClusterIconIconCache"),
    )
    val methods = info.methodsNamed("loadFromMorphIconCache", "loadFromFancyMorphIconCache",
        "hasFancyMorphConstantState", "loadClusterIconFromCache", *maps.keys.toTypedArray())
    val cacheEntry = require(HOME + "icons.IconCache").methodsNamed("applyCacheEntry").single { it.parameterCount == 2 }
    val loaders = listOf(
        utils.methodsNamed("loadMorphIcon").single { it.parameterCount == 4 },
        utils.methodsNamed("loadRestoreInstallingMorphIcon").single { it.parameterCount == 4 },
        cacheEntry,
    )
    val provider = utils.methodsNamed("getMorphIconDrawable").single { it.parameterCount == 3 }
    val request = provider.parameterTypes[1]
    val spanX = request.slot("a")
    val spanY = request.slot("d")
    val width = request.slot("b")
    val height = request.slot("c")
    check(listOf(spanX, spanY, width, height).all { it.type == spanInt })
    around(provider) { call ->
        val config = call.getArg(1) ?: return@around call.proceed()
        val original = PageSpan(spanX.getInt(config), spanY.getInt(config))
        val load = rendering.get() ?: return@around call.proceed()
        if (!original.extended) return@around call.proceed()
        val w = width.getInt(config)
        val h = height.getInt(config)
        val format = PageImage.variant(w, h)
        // This request belongs to a single icon load. Keep the pixel size,
        // cache coordinates and live ItemInfo independent of the asset variant.
        try {
            spanX.setInt(config, format.x)
            spanY.setInt(config, format.y)
            val result = call.proceed()
            if (result is AdaptiveIconDrawable) tryLauncherAction("fit extended icon foreground") {
                load.fit(result, w, h)
            }
            result
        } finally {
            spanX.setInt(config, original.x)
            spanY.setInt(config, original.y)
        }
    }
    for (loader in loaders) {
        around(loader) { call ->
            if (loader == cacheEntry) {
                val item = call.getArg(1) ?: return@around call.proceed()
                if (!items.span(item).extended || !items.accepts(item)) return@around call.proceed()
            }
            val previous = rendering.get()
            val load = PageRaster()
            rendering.set(load)
            try { call.proceed() } finally {
                if (previous == null) rendering.remove() else rendering.set(previous)
                load.finish()
            }
        }
        api.tryDeoptimize(loader)
    }
    around(spec) { call ->
        val span = PageSpan(call.getArg(0) as Int, call.getArg(1) as Int)
        when {
            !span.extended -> call.proceed()
            access.get() == span -> PageImage.key(span)
            else -> call.proceed(arrayOf(span.native.x, span.native.y))
        }
    }
    for (method in methods) {
        val index = if (method.parameterTypes.first() == spanInt) 0 else 1
        val field = maps[method.name]
        around(method) { call ->
            val span = PageSpan(call.getArg(index) as Int, call.getArg(index + 1) as Int)
            if (!span.extended) return@around call.proceed()
            val previous = access.get()
            access.set(span)
            val result = try { call.proceed() } finally {
                if (previous == null) access.remove() else access.set(previous)
            }
            if (field != null) tryLauncherAction("trim oversized icon cache") {
                val cache = field.get(call.thisObject) as? ConcurrentMap<*, *> ?: return@tryLauncherAction
                val keep = PageImage.key(span)
                if (cache.containsKey(keep)) for (key in cache.keys) {
                    if (key is Int && key != keep && PageImage.isExtension(key)) cache.remove(key)
                }
            }
            result
        }
        api.tryDeoptimize(method)
    }
    check(methods.size == 7 && installed(provider, spec, *loaders.toTypedArray(), *methods.toTypedArray()))
    return rendering
}
