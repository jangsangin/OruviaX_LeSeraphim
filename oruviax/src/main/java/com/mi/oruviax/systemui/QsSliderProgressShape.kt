package com.mi.oruviax.systemui

import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import java.util.WeakHashMap

/** Uses the same G2 path as the QS material; the caller retains the native level clip. */
internal class QsSliderProgressShape {
    private class Shape {
        val path = Path()
        val bounds = Rect()
        var radius = Float.NaN
        var weight: Float? = null
    }

    private val shapes = WeakHashMap<Drawable, Shape>()
    // Resolve the native methods as one capability. A host can have Path.getWrapper()
    // but lack the weighted overload, or expose neither to an ordinary app process.
    private class VendorPath {
        private val wrapper = Path::class.java.getMethod("getWrapper")
        private val extension = wrapper.returnType.getMethod("getPathExt")
        private val smooth = extension.returnType.getMethod("addSmoothRoundRect16", RectF::class.java,
            FloatArray::class.java, Path.Direction::class.java, Float::class.javaPrimitiveType)

        fun draw(path: Path, rect: RectF, radius: Float, weight: Float) {
            smooth.invoke(extension.invoke(wrapper.invoke(path)), rect, FloatArray(8) { radius }, Path.Direction.CW, weight)
        }
    }
    private var vendor: VendorPath? = runCatching { VendorPath() }.getOrNull()

    fun path(drawable: Drawable, radius: Float, weight: Float?): Path {
        require(radius.isFinite() && radius >= 0f)
        val shape = shapes.getOrPut(drawable) { Shape() }
        val bounds = drawable.bounds
        if (shape.radius == radius && shape.weight == weight && shape.bounds == bounds) return shape.path
        shape.radius = Float.NaN
        replace(shape.path, RectF(bounds), radius, weight)
        check(!shape.path.isEmpty || bounds.isEmpty)
        shape.bounds.set(bounds)
        shape.radius = radius
        shape.weight = weight
        return shape.path
    }

    fun replace(path: Path, rect: RectF, radius: Float, weight: Float?) {
        require(radius.isFinite() && radius >= 0f)
        path.rewind()
        if (rect.isEmpty) return
        if (radius == 0f || weight == null || !weight.isFinite() || weight <= 0f) {
            path.addRoundRect(rect, radius, radius, Path.Direction.CW)
            return
        }
        vendor?.let { api ->
            try {
                api.draw(path, rect, radius, weight)
                if (!path.isEmpty) return
            } catch (_: ReflectiveOperationException) {
                // Do not retry unsupported vendor code on every animation frame.
            }
            vendor = null
            path.rewind()
        }
        // Both the moving mask and the painted fill use this same path on older ROMs.
        // Keep the radius within the track and preserve a horizontal/vertical tangent
        // at each join. No Compose class is loaded into the host renderer.
        val r = minOf(radius, minOf(rect.width(), rect.height()) * .5f)
        val handle = r * (.55228475f + .048f * (weight - 1f).coerceIn(0f, 3f))
        val x = rect.left
        val y = rect.top
        val right = rect.right
        val bottom = rect.bottom
        path.moveTo(x + r, y)
        path.lineTo(right - r, y)
        path.cubicTo(right - r + handle, y, right, y + r - handle, right, y + r)
        path.lineTo(right, bottom - r)
        path.cubicTo(right, bottom - r + handle, right - r + handle, bottom, right - r, bottom)
        path.lineTo(x + r, bottom)
        path.cubicTo(x + r - handle, bottom, x, bottom - r + handle, x, bottom - r)
        path.lineTo(x, y + r)
        path.cubicTo(x, y + r - handle, x + r - handle, y, x + r, y)
        path.close()
    }
}
