package com.mi.oruviax.launcher.icons

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import com.mi.oruviax.launcher.tryLauncherAction
import java.lang.reflect.Method
import java.util.WeakHashMap

/** In both directions only the open page's real children receive springs.
 * The remaining preview icons stay on the workspace and fade with it. */
internal class PageTransition(host: IconHost, private val items: PageItems, helper: Class<*>) {
    val owner = helper.slot("folderAnimationManager")
    private val opening = owner.type.getMethod("isOpening")
    private val listeners = owner.type.slot("mChildListeners")
    private val current = helper.slot("mCurrentPageParams")
    private val params = helper.slot("mCurrentAllParams")
    private val preview = items.group.getMethod("getPreviewItemManager")
    private val page = preview.returnType.slot("mPreviewPage")
    private val build = preview.returnType.getMethod("buildParamsForPage", spanInt, ArrayList::class.java, spanBool)
    // The indexed overload can replay a cached bitmap of the entire preview,
    // including the icons that are already moving.
    private val draw = preview.returnType.getMethod("drawParams", Canvas::class.java,
        ArrayList::class.java, Boolean::class.javaObjectType)
    private val verifier = items.group.getMethod("getPreviewVerifier")
    private val closing = verifier.returnType.slot("doClosingAnim")
    private val contents = items.folder.slot("contents")
    private val id = items.info.slot("id")
    private val param = host.require(FOLDER + "PreviewItemDrawingParams")
    private val model = param.slot("item")
    private val art = param.slot("drawable")
    private val hidden = param.slot("hidden")
    private val x = param.slot("transX")
    private val y = param.slot("transY")
    private val scale = param.slot("scale")
    private val copy = param.getMethod("copy")
    private val stack = host.require(FOLDER + "big.stacked.BFPreviewItemDrawingParams")
    private val members = stack.getMethod("getCurrentStackedParams")
    private val outside = WeakHashMap<Any, Boolean>()

    fun shrink(helper: Any?, index: Int): Boolean {
        val target = (params.get(helper) as List<*>).getOrNull(index) ?: return false
        return outside[target] == true
    }

    /** Build new parameters so neither the active page nor the cached
     * desktop drawables are repurposed as temporary animation views. */
    private fun entries(renderer: Any, grid: Any, plan: PagePreview.TransitionLayout): List<Any>? {
        val full = ArrayList<Any>()
        val wasClosing = closing.getBoolean(grid)
        try {
            closing.setBoolean(grid, false)
            build.invoke(renderer, plan.page, full, false)
        } finally {
            closing.setBoolean(grid, wasClosing)
        }
        val flat = ArrayList<Any>()
        for (slot in full) {
            if (!stack.isInstance(slot)) {
                flat.add(slot)
                continue
            }
            val factor = scale.getFloat(slot)
            for (part in members.invoke(slot) as List<*>) {
                if (part == null || model.get(part) == null) continue
                val child = copy.invoke(part) ?: return null
                x.setFloat(child, x.getFloat(slot) + factor * x.getFloat(child))
                y.setFloat(child, y.getFloat(slot) + factor * y.getFloat(child))
                scale.setFloat(child, factor * scale.getFloat(child))
                flat.add(child)
            }
        }
        if (flat.size != plan.previewIds.size) return null
        for ((index, slot) in flat.withIndex()) {
            val item = model.get(slot) ?: return null
            if (id.getInt(item) != plan.previewIds[index] || hidden.getBoolean(slot) ||
                art.get(slot) == null || scale.getFloat(slot) <= 0f) return null
        }
        return flat
    }

    fun prepare(helper: Any, animator: Any, icon: View, children: ViewGroup, openPage: Int, capacity: Int) {
        if (!icon.isAttachedToWindow || icon.visibility != View.VISIBLE || icon.width <= 0 || icon.height <= 0) return
        val tag = icon.tag ?: return
        val all = contents.get(tag) as List<*>
        if (children.childCount == 0) return
        val span = items.span(tag)
        if (all.size <= minOf(capacity, span.previewColumns * span.previewRows)) return
        val ids = all.map { id.getInt(it ?: return) }
        val visible = List(children.childCount) { children.getChildAt(it).tag ?: return }
        if (visible.any { !items.info.isInstance(it) }) return
        val renderer = preview.invoke(icon) ?: return
        val sourcePage = if (opening.invoke(animator) == true) page.getInt(renderer) else null
        val plan = PagePreview(span).transitionLayout(openPage, capacity, ids, visible.map(id::getInt), sourcePage)
            ?: return
        val grid = verifier.invoke(icon) ?: return
        @Suppress("UNCHECKED_CAST")
        val targets = params.get(helper) as ArrayList<Any>
        val slots = entries(renderer, grid, plan) ?: return
        val moving = ArrayList<Any>(visible.size)
        for ((index, slot) in plan.moving.withIndex()) {
            if (slot != null) {
                moving.add(slots[slot])
            } else {
                // The helper uses requireScaleChild for an item outside the preview.
                // A null drawable keeps the real icon all the way to the stack.
                val last = copy.invoke(slots.last()) ?: return
                art.set(last, null)
                model.set(last, visible[index])
                outside[last] = true
                moving.add(last)
            }
        }
        if (moving.size > span.previewColumns * span.previewRows) {
            // The helper applies the stack transform a second time for a narrow
            // preview. Only replace the helper's list: on opening it aliases
            // the renderer's live preview. Our coordinates are already absolute.
            val local = ArrayList(current.get(helper) as List<*>)
            val identity = copy.invoke(local.lastOrNull() ?: return) ?: return
            x.setFloat(identity, 0f)
            y.setFloat(identity, 0f)
            scale.setFloat(identity, 1f)
            local[local.lastIndex] = identity
            current.set(helper, local)
        }
        if (plan.stationary.isNotEmpty()) {
            val fixed = plan.stationary.mapTo(ArrayList()) { slots[it] }
            @Suppress("UNCHECKED_CAST")
            val callbacks = listeners.get(animator) as ArrayList<AnimatorListenerAdapter>
            callbacks.add(PreviewLifetime(StaticPreview(icon, renderer, draw, fixed)))
        }
        // mCurrentAllParams belongs to the animation helper, unlike the
        // folder's preview list. The helper clears this buffer on the next animation.
        targets.clear()
        targets.addAll(moving)
    }
}

private class StaticPreview(
    val icon: View, private val renderer: Any, private val drawItems: Method, private val fixed: ArrayList<Any>,
) : Drawable() {
    private val tag = icon.tag
    val valid get() = icon.tag === tag && icon.isAttachedToWindow

    override fun draw(canvas: Canvas) {
        if (!valid) return
        val save = canvas.save()
        try {
            tryLauncherAction("draw stationary folder items") { drawItems.invoke(renderer, canvas, fixed, true) }
        } finally {
            canvas.restoreToCount(save)
        }
    }

    // The workspace owns the parent icon's alpha, scale and pivot.
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

private class PreviewLifetime(private var layer: StaticPreview?) :
    AnimatorListenerAdapter(), View.OnAttachStateChangeListener {
    private var attached = false

    override fun onAnimationStart(animation: Animator) {
        val preview = layer ?: return
        if (attached) return
        if (!preview.valid) return finish()
        val icon = preview.icon
        tryLauncherAction("attach stationary folder items") {
            preview.setBounds(0, 0, icon.width, icon.height)
            icon.overlay.add(preview)
            attached = true
            icon.addOnAttachStateChangeListener(this)
        }
    }

    override fun onAnimationEnd(animation: Animator) = finish()
    override fun onAnimationCancel(animation: Animator) = finish()
    override fun onViewDetachedFromWindow(view: View) = finish()
    override fun onViewAttachedToWindow(view: View) = Unit

    private fun finish() {
        val preview = layer ?: return
        layer = null
        if (!attached) return
        attached = false
        tryLauncherAction("detach stationary folder items") {
            preview.icon.removeOnAttachStateChangeListener(this)
            preview.icon.overlay.remove(preview)
        }
    }
}
