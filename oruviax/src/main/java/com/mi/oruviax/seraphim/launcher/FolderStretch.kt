package com.mi.oruviax.seraphim.launcher

import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import com.mi.oruviax.launcher.icons.slot
import com.mi.oruviax.seraphim.HookLog
import java.lang.reflect.AccessibleObject
import kotlin.math.abs

/**
 * What a folder does between two sizes while its frame is dragged. Upstream's full page resize chooses and saves the
 * sizes, and steps from one to the next. Here the folder gives way to the finger on the way, and its icons move along.
 */
internal class FolderStretch private constructor(loader: ClassLoader, manager: Class<*>) {
    private val elastic = Elastic(loader, manager)

    fun begin(frame: View, folder: View, manager: Any) =
        Motion(elastic, frame, folder, manager, frame.layoutDirection == View.LAYOUT_DIRECTION_RTL)

    /** The members of a folder that the stock resize animation moves. */
    class Elastic(loader: ClassLoader, manager: Class<*>) {
        private val icon = loader.loadClass(FOLDER + "FlexibleFolderIcon")
        private val springs = loader.loadClass(FOLDER + "resizeanimaton.ResizeSpringAnimationSet")
        private val running = springs.getMethod("isRunning")
        private val parts = springs.getMethod("getAnimations")
        private val retarget = springs.declaredMethods.single {
            it.name == "restartAnimToFinalPosition" && it.parameterTypes.size == 2 && it.parameterTypes[1] == FLOAT
        }.open()
        private val animations = manager.declaredFields.filter { it.type == springs }.map { it.open() }
        private val update = icon.declaredMethods.single {
            it.name == "updateItemIconLayout" && it.parameterTypes.size == 2 && it.parameterTypes[1].isEnum
        }.open()
        private val kinds = checkNotNull(update.parameterTypes[1].enumConstants)
        private val restBounds = icon.getMethod("getItemIconBounds")
        private val shownBounds = icon.getMethod("getResizeFrameBounds")
        private val previews = icon.slot("mPreviewItemManager")
        private val shown = loader.loadClass(FOLDER + "PreviewItemManager").slot("mCurrentPageParams")
        private val rest = loader.loadClass(FOLDER + "PreviewItemManager").slot("mSaveInitParams")
        private val params = loader.loadClass(FOLDER + "PreviewItemDrawingParams")
        private val index = params.getField("index")
        private val transX = params.getField("transX")
        private val transY = params.getField("transY")
        private val info = icon.getMethod("getFolderInfo")
        private val columns = info.returnType.getMethod("getPreviewColumn")
        private val rows = info.returnType.getMethod("getPreviewRow")
        private var reported = false

        init { check(animations.isNotEmpty()) { "resize springs" } }

        fun failed(failure: Throwable) {
            if (!reported) HookLog.w(TAG, "Folder stretch failed", failure)
            reported = true
        }

        fun rest(folder: View) = restBounds.invoke(folder) as Rect
        fun shown(folder: View) = shownBounds.invoke(folder) as Rect

        fun moving(manager: Any) = animations.any { it.get(manager)?.let(running::invoke) == true }

        /** Gives the springs of a running resize another end, so that it stays one movement. False if none runs. */
        fun steer(manager: Any, left: Float?, width: Float, height: Float): Boolean {
            for (animation in animations) {
                val set = animation.get(manager) ?: continue
                if (running.invoke(set) != true) continue
                val named = parts.invoke(set) as Map<*, *>
                val spring = named["widthSpring"] ?: continue
                retarget.invoke(set, spring, width)
                named["heightSpring"]?.let { retarget.invoke(set, it, height) }
                if (left != null) named["leftSpring"]?.let { retarget.invoke(set, it, left) }
                return true
            }
            return false
        }

        fun place(folder: View, left: Float?, width: Float, height: Float) {
            if (left != null) update.invoke(folder, left, kinds[LEFT])
            update.invoke(folder, width, kinds[WIDTH])
            update.invoke(folder, height, kinds[HEIGHT])
        }

        fun moveIcons(folder: View, bounds: Rect, stretchX: Float, stretchY: Float, rtl: Boolean) {
            val manager = previews.get(folder) ?: return
            val now = shown.get(manager) as? List<*> ?: return
            val still = rest.get(manager) as? List<*> ?: return
            if (now.size != still.size) return
            val model = info.invoke(folder) ?: return
            val column = 0.4f / maxOf(1, columns.invoke(model) as Int)
            val row = 0.4f / maxOf(1, rows.invoke(model) as Int)
            for (i in now.indices) {
                val item = now[i] ?: continue
                val from = still[i] ?: continue
                if (index.getInt(item) != index.getInt(from)) continue
                val x = transX.getFloat(from)
                val y = transY.getFloat(from)
                // Each icon keeps its share of the folder's width and height.
                val shareX = ((x - bounds.left) / bounds.width() + column).coerceIn(0f, 1f)
                val shareY = ((y - bounds.top) / bounds.height() + row).coerceIn(0f, 1f)
                transX.setFloat(item, x + stretchX * if (rtl) shareX - 1f else shareX)
                transY.setFloat(item, y + stretchY * shareY)
            }
        }

        private companion object {
            // ItemResizeFrameAnimUtils.LayoutParamType: translation, left, top, width, height, radius.
            const val LEFT = 1
            const val WIDTH = 3
            const val HEIGHT = 4
        }
    }

    /**
     * The folder and its icons between two sizes. The finger only sets where they should go. They get there frame by
     * frame: stock repeats every touch of a resize animation at once when it ends, and a step for each of them made
     * the folder jump. While such an animation runs it is steered to the same place, so nothing is left to do after it.
     */
    class Motion(
        private val elastic: Elastic, private val frame: View, private val folder: View,
        private val manager: Any, private val rtl: Boolean,
    ) : Runnable {
        private var goalX = 0f
        private var goalY = 0f
        private var iconX = 0f
        private var iconY = 0f
        private var steeredX = 0f
        private var steeredY = 0f
        private var last = 0L
        private var waiting = false
        private var ending = false

        fun aim(x: Float, y: Float) {
            goalX = x
            goalY = y
            schedule()
        }

        /** A resize animation has just started, towards the folder at rest. */
        fun resized() {
            steeredX = 0f
            steeredY = 0f
            iconX = 0f
            iconY = 0f
            schedule()
        }

        /** The finger is gone. Stock only brings the folder back to rest when no animation is running. */
        fun release() {
            ending = true
            folder.removeCallbacks(this)
            waiting = false
            runCatching { steer(0f, 0f) }.onFailure(elastic::failed)
        }

        private fun schedule() {
            if (waiting || ending) return
            waiting = true
            last = SystemClock.uptimeMillis()
            folder.postOnAnimation(this)
        }

        override fun run() {
            waiting = false
            if (ending || !folder.isAttachedToWindow) return
            runCatching { if (step()) schedule() }.onFailure(elastic::failed)
        }

        private fun steer(x: Float, y: Float) {
            val rest = elastic.rest(folder)
            if (elastic.steer(manager, if (rtl) rest.left - x else null, rest.width() + x, rest.height() + y)) {
                steeredX = x
                steeredY = y
            }
        }

        /** True while there is some way left to go. */
        private fun step(): Boolean {
            if (elastic.moving(manager)) {
                if (abs(goalX - steeredX) >= 1f || abs(goalY - steeredY) >= 1f) steer(goalX, goalY)
                iconX = 0f
                iconY = 0f
                return true
            }
            val rest = elastic.rest(folder)
            if (rest.isEmpty) return false
            val now = elastic.shown(folder)
            val share = FolderStretchRules.ease(SystemClock.uptimeMillis() - last)
            fun next(from: Float, to: Float) = if (abs(to - from) < 1f) to else from + (to - from) * share
            boxX = next(if (abs(boxX - (now.width() - rest.width())) <= 1f) boxX else (now.width() - rest.width()).toFloat(), goalX)
            boxY = next(if (abs(boxY - (now.height() - rest.height())) <= 1f) boxY else (now.height() - rest.height()).toFloat(), goalY)
            iconX = next(iconX, goalX)
            iconY = next(iconY, goalY)
            elastic.place(folder, if (rtl) rest.left - boxX else null, rest.width() + boxX, rest.height() + boxY)
            elastic.moveIcons(folder, rest, iconX, iconY, rtl)
            folder.invalidate()
            frame.invalidate()
            return boxX != goalX || boxY != goalY || iconX != goalX || iconY != goalY
        }

        /** The part of the size shown that is stretch, finer than the whole pixels the folder reports. */
        private var boxX = 0f
        private var boxY = 0f
    }

    companion object {
        private const val TAG = "FolderStretch"
        private const val FOLDER = "com.android.launcher3.folder."
        private val FLOAT = Float::class.javaPrimitiveType!!

        private fun <T : AccessibleObject> T.open(): T = apply { isAccessible = true }

        /** Null on a launcher whose resize animation is built differently. Sizes still change there, without the stretch. */
        fun open(loader: ClassLoader, manager: Class<*>): FolderStretch? = runCatching { FolderStretch(loader, manager) }
            .onFailure { HookLog.w(TAG, "Folder does not stretch between sizes on this launcher", it) }.getOrNull()

        /** Pixels one side gives way when the finger asks for [want] cells, it has [now] and will get [goal]. */
        fun give(want: Float, now: Int, goal: Int, limit: Int, cell: Float): Float {
            val blocked = goal != now || (want > now && now >= limit) || (want < now && now == 1)
            return FolderStretchRules.stretch((want - now) * cell, cell, blocked)
        }
    }
}
