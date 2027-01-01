package com.mi.oruviax.seraphim.launcher

import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import com.mi.oruviax.seraphim.FeatureHost
import com.mi.oruviax.seraphim.HookLog
import dev.glass.soundbar.NativeLauncherGlass

/**
 * The line of the resize frame around a glass folder.
 *
 * Stock draws it with the corner of its own folder panel, which is squarer than the corner of our glass. The line then
 * leaves the folder at each corner and looks like a second outline. With the glass on it follows the glass instead.
 */
internal object FolderFrameCorner {
    private const val TAG = "FolderFrameCorner"

    /** The folder whose frame is being drawn. Drawing happens on the main thread only. */
    private var folder: View? = null
    private var reported = false

    fun install(host: FeatureHost) = with(host) {
        val icon = require("com.android.launcher3.folder.FolderIcon")
        val manager = require("com.android.launcher3.util.SmoothRoundedManager")
        val bounds = icon.getMethod("getResizeFrameBounds")
        val frameRadius = icon.getMethod("getResizeFrameRadius")
        val panelRadius = icon.getMethod("getItemRadius")
        val info = icon.getMethod("getFolderInfo")
        val spanX = info.returnType.getMethod("getSpanX")
        val spanY = info.returnType.getMethod("getSpanY")
        // A default method of the interface that every resizable item shares.
        val frame = icon.methods.single { it.name == "drawResizeFrame" && it.parameterTypes.lastOrNull() == View::class.java }
        val outlines = manager.declaredMethods.filter {
            (it.name == "createIconFolderClipPath" || it.name == "createNormalPath" || it.name == "createSmoothPath") &&
                it.parameterTypes.size >= 2 && it.parameterTypes[0] == Path::class.java && it.parameterTypes[1] == RectF::class.java
        }
        check(outlines.isNotEmpty()) { "frame outline" }
        /** The stock radius stays for 1×1, as in the glass itself. */
        fun smallRadius(view: View): Float? {
            val model = info.invoke(view)
            return if (spanX.invoke(model) == 1 && spanY.invoke(model) == 1) panelRadius.invoke(view) as Float else null
        }
        fun failed(failure: Throwable) {
            if (!reported) HookLog.w(TAG, "Resize frame keeps the stock corner", failure)
            reported = true
        }

        together {
            around(frame) { call ->
                val view = call.args.lastOrNull() as? View
                if (!icon.isInstance(view) || !NativeLauncherGlass.isLauncherGlassEnabled(view?.context)) return@around call.proceed()
                folder = view
                try { call.proceed() } finally { folder = null }
            }
            for (outline in outlines) around(outline) { call ->
                val view = folder ?: return@around call.proceed()
                runCatching {
                    val path = call.getArg(0) as Path
                    val line = call.getArg(1) as RectF
                    val panel = bounds.invoke(view) as Rect
                    val corner = NativeLauncherGlass.folderCorner(view, panel.width(), panel.height(), smallRadius(view))
                    // The line runs a little outside the glass, in parallel to it.
                    trace(path, line, corner[0] + (line.width() - panel.width()) / 2f, corner[1])
                }.onFailure {
                    failed(it)
                    return@around call.proceed()
                }
                null
            }
            // The handle is an arc with this radius.
            around(frameRadius) { call ->
                val view = folder?.takeIf { it === call.thisObject } ?: return@around call.proceed()
                runCatching {
                    val panel = bounds.invoke(view) as Rect
                    NativeLauncherGlass.folderRadius(view, panel.width(), panel.height(), smallRadius(view))
                }.onFailure(::failed).getOrNull() ?: call.proceed()
            }
        }
        deoptimize(frame)
        Unit
    }

    /** [exponent] of the superellipse in the corner, 0 for a plain arc. */
    private fun trace(path: Path, box: RectF, extent: Float, exponent: Float) {
        val side = extent.coerceIn(0f, minOf(box.width(), box.height()) / 2f)
        if (exponent <= 2f) {
            path.addRoundRect(box, side, side, Path.Direction.CCW)
            return
        }
        val points = FreeFolderRules.corner(exponent)
        fun turn(x: Float, y: Float, signX: Int, signY: Int, back: Boolean, first: Boolean) {
            for (i in points.indices) {
                val (a, b) = points[if (back) points.lastIndex - i else i]
                val px = x + signX * side * a
                val py = y + signY * side * b
                if (first && i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
        }
        turn(box.right - side, box.top + side, 1, -1, back = false, first = true)
        turn(box.left + side, box.top + side, -1, -1, back = true, first = false)
        turn(box.left + side, box.bottom - side, -1, 1, back = false, first = false)
        turn(box.right - side, box.bottom - side, 1, 1, back = true, first = false)
        path.close()
    }
}
