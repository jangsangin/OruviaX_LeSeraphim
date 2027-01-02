package com.mi.oruviax.seraphim.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.view.View
import android.view.ViewGroup
import com.mi.oruviax.seraphim.FeatureHost
import com.mi.oruviax.seraphim.HookLog
import com.mi.oruviax.seraphim.SeraphimKeys
import java.lang.reflect.Field

/**
 * An opened folder that closes puts its icons back where the folder on the desktop shows them.
 *
 * Stock lays the page that was open out from the first slot on and brings the real layout back in one step when the
 * animation is over. That is right for a small preview, which shows one page at a time. A free folder shows several
 * pages of the opened folder at once, so here the whole preview is the goal: the open icons fly to their own slots,
 * and the other ones, which stock lets rise from below the screen, appear at theirs.
 */
internal object FolderReturn {
    private const val TAG = "FolderReturn"
    private const val FOLDER = "com.android.launcher3.folder."

    /** Springs need some way to go, or the closing waits for an end that may never be reported. */
    private const val NUDGE = 2f
    private const val APPEAR_SCALE = 0.8f

    /** The closing animation that is being put together. Launcher main thread only. */
    private class Plan(val helper: Any, val order: IntArray, val items: Int, val waiting: List<View>)

    private var plan: Plan? = null

    fun install(host: FeatureHost) = with(host) {
        own { plan = null }
        fun enabled() = enabled(SeraphimKeys.FreeFolder)
        val previews = loader.loadClass(FOLDER + "big.BigFolderPreviewItemManager")
        val helper = loader.loadClass(FOLDER + "big.FolderOpenAnimHelper")
        val animations = loader.loadClass(FOLDER + "OplusFolderAnimationManager")
        val closing = member(loader.loadClass(FOLDER + "FolderGridOrganizer"), "doClosingAnim")
        val params = member(helper, "mCurrentAllParams")
        val owner = member(helper, "folderAnimationManager")
        val iconAlpha = loader.loadClass("com.android.launcher3.BubbleTextView").getMethod("setIconAlpha", Float::class.javaPrimitiveType)
        val springs = Springs(loader, animations)

        // The layout of the page that closes becomes the layout of the whole preview.
        around(previews.declaredMethods.single { it.name == "buildParamsForPage" && it.parameterTypes.size == 3 }) { chain ->
            val page = chain.getArg(0) as Int
            val icon = chain.thisObject?.takeIf { page != 0 && enabled() }?.let { LauncherFreeFolder.call(it, "getFolderIcon") }
            val grid = icon?.let { LauncherFreeFolder.call(it, "getPreviewVerifier") }
            if (grid == null || !closing.getBoolean(grid) || openPage(icon) != page || !returns(icon, page)) {
                return@around chain.proceed()
            }
            closing.setBoolean(grid, false)
            try {
                chain.proceed(arrayOf(0, chain.getArg(1), chain.getArg(2)))
            } finally {
                closing.setBoolean(grid, true)
            }
        }
        // What is shown afterwards is that preview as well, so there is no page to slide back from.
        around(previews.getDeclaredMethod("onFolderClose", Int::class.javaPrimitiveType)) { chain ->
            val page = chain.getArg(0) as Int
            val icon = chain.thisObject?.takeIf { page != 0 && enabled() }?.let { LauncherFreeFolder.call(it, "getFolderIcon") }
            if (icon == null || !returns(icon, page)) return@around chain.proceed()
            HookLog.d(TAG, "Folder closed from page $page onto its whole preview")
            chain.proceed(arrayOf(0))
        }

        before(helper.getDeclaredMethod("checkCurrentPreviewParams")) { plan = null }
        around(helper.declaredMethods.single { it.name == "addBubbleTextViewIfNeeded" }) { chain ->
            plan = null
            val self = chain.thisObject
            val children = chain.getArg(2) as? ViewGroup
            val manager = self?.let(owner::get)
            if (!enabled() || children == null || manager == null || LauncherFreeFolder.call(manager, "isOpening") == true) {
                return@around chain.proceed()
            }
            val icon = LauncherFreeFolder.call(manager, "getFolderIcon") ?: return@around chain.proceed()
            val page = openPage(icon)
            if (!returns(icon, page)) return@around chain.proceed()
            val info = LauncherFreeFolder.call(icon, "getFolderInfo")!!
            val contents = (member(info.javaClass, "contents").get(info) as List<*>).toList()
            @Suppress("UNCHECKED_CAST") val shown = params.get(self) as MutableList<Any?>
            val open = children.childCount
            val first = page * perPage(icon)
            val flying = List(open) { i ->
                val tag = children.getChildAt(i).tag
                contents.indexOfFirst { it === tag }.takeIf { it >= 0 } ?: (first + i)
            }
            val order = FreeFolderRules.returnOrder(flying, shown.size)
            if (page == 0 && order.size == open) return@around chain.proceed()
            // Stock adds an icon for every entry past the open ones. Those have to be the ones that are not open.
            val whole = shown.toList()
            shown.clear()
            repeat(open) { shown.add(null) }
            for (i in open until order.size) shown.add(whole[order[i]])
            try {
                chain.proceed()
            } finally {
                shown.clear()
                shown.addAll(whole)
                plan = Plan(self, order, contents.size, (open until children.childCount).map(children::getChildAt))
            }
        }
        // From here on stock counts children. Each one stands for an entry of the preview.
        for (name in listOf("addPreviewDrawableToBubble", "requireScaleChild", "getFolderAnimParma")) {
            around(helper.declaredMethods.single { it.name == name }) { chain ->
                val at = chain.args.lastIndex
                val current = plan?.takeIf { it.helper === chain.thisObject }
                val entry = current?.order?.getOrNull(chain.getArg(at) as Int) ?: return@around chain.proceed()
                val args = chain.args.toTypedArray<Any?>()
                args[at] = entry
                // Stock compares this with the slots to see whether the last one holds a stack.
                if (name == "getFolderAnimParma") args[0] = maxOf(args[0] as Int, current.items)
                chain.proceed(args)
            }
        }
        around(animations.declaredMethods.single { it.name == "getFullFolderAnimatorSet" && it.parameterTypes.size == 1 }) { chain ->
            plan = null
            try {
                chain.proceed().also {
                    val self = chain.thisObject
                    val waiting = plan?.waiting.orEmpty()
                    if (self != null && waiting.isNotEmpty()) {
                        runCatching {
                            waiting.forEach { springs.startAtGoal(self, it) }
                            // Stock shows them once in full when it starts, before their fade sets in.
                            (chain.getArg(0) as Animator).addListener(object : AnimatorListenerAdapter() {
                                override fun onAnimationStart(animation: Animator) = waiting.forEach { iconAlpha.invoke(it, 0f) }
                            })
                        }
                            .onFailure { HookLog.w(TAG, "Folder icons could not wait in their places", it) }
                    }
                }
            } finally {
                plan = null
            }
        }
        deopt(animations.name, "getFullFolderAnimatorSet")
        deopt(helper.name, "checkCurrentPreviewParams")
        deopt(FOLDER + "FlexibleFolderIcon", "onFolderClose")
    }

    /** The page the opened folder is on. */
    private fun openPage(icon: Any): Int {
        val content = LauncherFreeFolder.call(icon, "getFolder")?.let { LauncherFreeFolder.call(it, "getContent") }
        return content?.let { LauncherFreeFolder.call(it, "getCurrentPage") } as? Int ?: 0
    }

    private fun perPage(icon: Any): Int {
        val grid = LauncherFreeFolder.call(icon, "getPreviewVerifier")!!
        return member(grid.javaClass, "mMaxItemsPerPage").getInt(grid)
    }

    private fun returns(icon: Any, page: Int): Boolean {
        val info = LauncherFreeFolder.call(icon, "getFolderInfo") ?: return false
        if (LauncherFreeFolder.call(info, "hasExtendedGrids") != true) return false
        // This mode shows its first page with fewer slots.
        if (LauncherFreeFolder.call(info, "isCurrentDisplayHighLightGrid") == true) return false
        return FreeFolderRules.returnsToPreview(page, perPage(icon), LauncherFreeFolder.call(info, "getMaxPreviewIconWithStacked") as Int)
    }

    private fun member(type: Class<*>, name: String): Field = LauncherFreeFolder.field(type, name)

    /** The springs of the closing animation, which stock keeps by name. */
    private class Springs(loader: ClassLoader, animations: Class<*>) {
        private val all = member(animations, "mRtSpringAnimatorMap")
        private val wrapper = loader.loadClass(FOLDER + "RtSpringAnimatorWrapper")
        private val goal = member(wrapper, "storedfinalPosition")
        private val spring = wrapper.getMethod("getSpringAnimation")
        private var start: Field? = null

        /** Stock fades these icons in by itself. They only must not travel. */
        fun startAtGoal(manager: Any, icon: View) {
            val named = all.get(manager) as Map<*, *>
            fun find(kind: String) = named["child-${kind}Anim-${icon.hashCode()}"]
            val x = find("transX") ?: return
            val y = find("transY") ?: return
            val scale = find("scale") ?: return
            val from = start ?: startField(spring.invoke(scale)!!, icon.scaleX).also { start = it }
            val left = goal.getFloat(x) + NUDGE
            val top = goal.getFloat(y) + NUDGE
            val size = goal.getFloat(scale) * APPEAR_SCALE
            from.setFloat(spring.invoke(x), left)
            from.setFloat(spring.invoke(y), top)
            from.setFloat(spring.invoke(scale), size)
            icon.translationX = left
            icon.translationY = top
            icon.scaleX = size
            icon.scaleY = size
        }

        /** The name is obfuscated, but a spring that was just made for the icon's scale holds that scale only there. */
        private fun startField(animation: Any, scale: Float): Field = animation.javaClass.superclass!!.declaredFields
            .filter { it.type == Float::class.javaPrimitiveType && !java.lang.reflect.Modifier.isStatic(it.modifiers) }
            .onEach { it.isAccessible = true }.single { it.getFloat(animation) == scale }
    }
}
