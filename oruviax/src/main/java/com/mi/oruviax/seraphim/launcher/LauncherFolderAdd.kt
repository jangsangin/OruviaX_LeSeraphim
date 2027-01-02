package com.mi.oruviax.seraphim.launcher

import android.animation.Animator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.ComponentName
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.UserHandle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.DecelerateInterpolator
import android.widget.BaseAdapter
import android.widget.Checkable
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.scopes.HostReflect
import com.mi.oruviax.seraphim.FeatureHost
import com.mi.oruviax.seraphim.HookLog
import com.mi.oruviax.seraphim.SeraphimHost
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.proceedReplacing
import com.mi.oruviax.seraphim.launcher.FolderPickRules.Entry
import java.lang.reflect.Proxy
import java.text.Collator
import java.util.WeakHashMap

/**
 * A plus button in the title row of an open folder. It opens the app drawer in the drawer's own selection mode and
 * moves all chosen apps into the folder at once. A launcher without a drawer gets a list made of the launcher's own
 * panel, rows, check boxes and texts. The icons move through the same steps as a stock drop of several icons,
 * without the drag.
 */
internal object LauncherFolderAdd {
    private const val TAG = "LauncherFolderAdd"
    private const val FOLDER = "com.android.launcher3.folder.OplusFolder"
    private const val DRAWER = "com.android.launcher3.allapps.OplusLauncherAllAppsContainerView"
    private const val DRAWER_LIST = "com.android.launcher3.allapps.OplusAlphabeticalAppsList"
    private const val DRAWER_ADAPTER = "com.android.launcher3.allapps.LauncherAllAppsGridAdapter"
    private const val LAYOUTS = "com.android.launcher.layout."
    private const val APP = 0
    private const val APP_WITH_SHORTCUTS = 225
    private const val SETTLE_MS = 350L
    private const val LAYOUT_MS = 50L
    private const val OPEN_MS = 2000L
    private const val FADE_MS = 220L
    private const val FADED_SCALE = 0.92f
    /** By then stock's opening animation has the folder's icons almost in their places. */
    private const val APPEAR_DELAY_MS = 180L
    private const val BARELY_VISIBLE = 0.01f

    /** Where an app's icon is now. */
    private sealed class Place(val info: Any) {
        class Home(info: Any, val view: View, val layout: View) : Place(info)
        class Folder(info: Any, val folder: Any) : Place(info)
        class Drawer(info: Any) : Place(info)
    }

    private val buttons = WeakHashMap<View, Plus>()
    private var open: Dialog? = null
    private var choosing: DrawerChoice? = null
    /** The folder that is being opened on its last page right now. */
    private var landing: View? = null
    /** The choice that keeps parts of the drawer out of sight, until the drawer is gone again. */
    private var covering: DrawerChoice? = null

    fun follow(app: SeraphimHost) = app.group("Folder app picker", SeraphimKeys.FolderAdd,
        idle = { open == null && choosing == null && covering == null }) {
        own {
            choosing?.let { choice -> runCatching { choice.leave() }.onFailure { HookLog.w(TAG, "Selection not closed", it) } }
            choosing = null
            covering?.uncover()
            buttons.values.toList().forEach(Plus::remove)
            buttons.clear()
        }
        install()
    }

    private fun FeatureHost.install() {
        val folder = loader.loadClass(FOLDER)
        before(folder.getDeclaredMethod("animateOpen")) { call ->
            val view = call.thisObject as? ViewGroup ?: return@before
            // The folder of hidden apps is a subclass with rules of its own.
            if (view.javaClass == folder) buttons.getOrPut(view) { Plus(view) }.opening()
        }
        // animateOpen() always starts on the first page. Stock opens on another one too, while an icon is dragged.
        val plain = folder.superclass!!
        around(plain.getDeclaredMethod("animateOpen", Int::class.javaPrimitiveType, List::class.java)) { call ->
            val view = call.thisObject as? View
            if (view == null || view !== landing) return@around call.proceed()
            val page = runCatching { lastPage(view) }.onFailure { HookLog.w(TAG, "Last page unknown", it) }.getOrDefault(0)
            call.proceedReplacing(0 to page)
        }
        deoptimize(plain.getDeclaredMethod("animateOpen"))
        // The suggested apps on top of the drawer can't be chosen. Stock greys them out, here they are not in the list.
        around(loader.loadClass(DRAWER_LIST).getDeclaredMethod("refillAdapterItemsPredictedAppsAndAllAppsDividerInject", Int::class.javaPrimitiveType)) { chain ->
            if (covering?.list === chain.thisObject) chain.getArg(0) else chain.proceed()
        }
        // Every way out of the selection mode ends here: cancel, back, home, and our own move.
        around(loader.loadClass(DRAWER_ADAPTER).getDeclaredMethod("clearSelectedViews", Boolean::class.javaPrimitiveType)) { chain ->
            val choice = choosing?.takeIf { it.isIn(chain.thisObject) }
            chain.proceed().also { if (choice != null) choice.ended() }
        }
    }

    internal fun Context.id(name: String, type: String) = resources.getIdentifier(name, type, LAUNCHER_PACKAGE)
        .also { check(it != 0) { "$type/$name" } }

    private fun Context.dp(value: Int) = Math.round(value * resources.displayMetrics.density)

    private fun launcherOf(folder: View) = checkNotNull(HostReflect.callMethod(folder, "getLauncher")) as Context

    // ── The button ──

    private class Plus(private val folder: ViewGroup) : ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
        private val context = folder.context
        private val name = HostReflect.getObjectField(folder, "mFolderName") as TextView
        private val clear = folder.findViewById<View>(context.id("folder_name_clear", "id"))
        private val settings = folder.findViewById<View>(context.id("folder_recommend_setting", "id"))
        private val button = ImageView(context)
        private var usable = false
        private var observed: ViewTreeObserver? = null

        init {
            val header = settings.parent as ViewGroup
            val size = context.dp(44)
            button.setImageDrawable(context.getDrawable(context.id("ic_system_shortcut_add", "drawable")))
            button.scaleType = ImageView.ScaleType.CENTER_INSIDE
            val inset = context.dp(10)
            button.setPadding(inset, inset, inset, inset)
            button.isForceDarkAllowed = false
            button.contentDescription = title()
            button.setOnClickListener {
                runCatching { choose(folder, title()) }.onFailure { HookLog.w(TAG, "App list unavailable", it) }
            }
            // The same constraints as the stock button at the end of this row.
            val stock = settings.layoutParams
            val copy = stock.javaClass.declaredConstructors.single { it.parameterTypes.contentEquals(arrayOf(stock.javaClass)) }
                .apply { isAccessible = true }.newInstance(stock) as ViewGroup.MarginLayoutParams
            copy.width = size
            copy.height = size
            header.addView(button, copy)
            button.addOnAttachStateChangeListener(this)
            if (button.isAttachedToWindow) onViewAttachedToWindow(button)
        }

        fun title(): String {
            val text = name.text?.toString().orEmpty()
            return if (text.isBlank()) context.getString(context.id("drawer_app_sort_select", "string"))
            else context.getString(context.id("add_to_folder", "string"), text)
        }

        /** Only on the plain home screen: while pages are edited, icons may already be picked up there. */
        fun opening() {
            usable = runCatching {
                folder === landing || inState(launcherOf(folder), "NORMAL")
            }.onFailure { HookLog.w(TAG, "Launcher state unavailable", it) }.getOrDefault(false)
            button.contentDescription = title()
            sync()
        }

        /** Follows the name field (its clear button takes this place) and the wallpaper's text colour. */
        private fun sync() {
            // Like stock dragging, which does not work on a landscape home screen either.
            val shown = usable && clear.visibility != View.VISIBLE &&
                context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
            val wanted = if (shown) View.VISIBLE else View.INVISIBLE
            if (button.visibility != wanted) button.visibility = wanted
            val color = name.currentTextColor
            if (button.imageTintList?.defaultColor != color) button.imageTintList = ColorStateList.valueOf(color)
            val margin = if (settings.visibility == View.VISIBLE) settings.width + context.dp(4) else 0
            val params = button.layoutParams as ViewGroup.MarginLayoutParams
            if (params.marginEnd != margin) {
                params.marginEnd = margin
                button.layoutParams = params
            }
        }

        override fun onPreDraw(): Boolean {
            sync()
            return true
        }

        override fun onViewAttachedToWindow(v: View) {
            observed = v.viewTreeObserver.also { it.addOnPreDrawListener(this) }
        }

        override fun onViewDetachedFromWindow(v: View) {
            observed?.takeIf { it.isAlive }?.removeOnPreDrawListener(this)
            v.viewTreeObserver.removeOnPreDrawListener(this)
            observed = null
        }

        fun remove() {
            onViewDetachedFromWindow(button)
            button.removeOnAttachStateChangeListener(this)
            (button.parent as? ViewGroup)?.removeView(button)
        }
    }

    // ── The launcher's states ──

    private fun state(launcher: Any, name: String): Any =
        HostReflect.findClass("com.android.launcher3.LauncherState", launcher.javaClass.classLoader).getField(name).get(null)!!

    private fun inState(launcher: Any, name: String) =
        HostReflect.callMethod(HostReflect.callMethod(launcher, "getStateManager"), "getState") === state(launcher, name)

    /** [arrived] runs when the transition is over, also when something else interrupted it. */
    private fun goTo(launcher: Context, name: String, arrived: () -> Unit) {
        var waiting = true
        // Stock passes null for the animation when there was nothing to animate, which a Kotlin listener refuses.
        val type = Animator.AnimatorListener::class.java
        val listener = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { self, method, args ->
            when (method.name) {
                "onAnimationEnd" -> {
                    if (waiting) launcher.mainExecutor.execute(arrived)
                    waiting = false
                    null
                }
                "equals" -> self === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(self)
                "toString" -> TAG
                else -> null
            }
        }
        HostReflect.callMethod(HostReflect.callMethod(launcher, "getStateManager"), "goToState",
            state(launcher, name), true, 0L, listener)
    }

    // ── What can be added ──

    private fun keyOf(info: Any): Pair<ComponentName, UserHandle>? {
        val component = HostReflect.callMethod(info, "getTargetComponent") as? ComponentName ?: return null
        return component to (HostReflect.getObjectField(info, "user") as? UserHandle ?: return null)
    }

    private fun labelOf(info: Any) = HostReflect.getObjectField(info, "title")?.toString().orEmpty()

    private fun contents(folderInfo: Any) = (HostReflect.getObjectField(folderInfo, "contents") as List<*>).filterNotNull()

    private fun layouts(workspace: Any) =
        (HostReflect.callMethod(workspace, "getWorkspaceAndHotseatCellLayouts") as Array<*>).filterIsInstance<ViewGroup>()

    private fun offer(launcher: Any, target: Any): List<Entry<Pair<ComponentName, UserHandle>, Place>> {
        val loader = launcher.javaClass.classLoader
        val folderType = HostReflect.findClass("com.android.launcher3.model.data.FolderInfo", loader)
        val taken = contents(target).mapNotNullTo(mutableSetOf(), ::keyOf)
        val onPages = mutableListOf<Entry<Pair<ComponentName, UserHandle>, Place>>()
        val inFolders = mutableListOf<Entry<Pair<ComponentName, UserHandle>, Place>>()
        fun MutableList<Entry<Pair<ComponentName, UserHandle>, Place>>.put(place: Place) {
            val key = keyOf(place.info) ?: return
            add(Entry(key, labelOf(place.info), place))
        }
        for (layout in layouts(checkNotNull(HostReflect.callMethod(launcher, "getWorkspace")))) {
            val icons = HostReflect.callMethod(layout, "getShortcutsAndWidgets") as? ViewGroup ?: continue
            for (index in 0 until icons.childCount) {
                val view = icons.getChildAt(index)
                val info = view.tag ?: continue
                if (folderType.isInstance(info)) {
                    if (info !== target) contents(info).filter { type(it) == APP }.forEach { inFolders.put(Place.Folder(it, info)) }
                } else when (type(info)) {
                    APP -> onPages.put(Place.Home(info, view, layout))
                    // An icon enlarged to show its shortcuts is a container. It stays where it is.
                    APP_WITH_SHORTCUTS -> HostReflect.callMethod(info, "getApplicationItem")?.let(::keyOf)?.let(taken::add)
                }
            }
        }
        // Empty without the app drawer, where every app is on the home screen.
        val store = HostReflect.callMethod(HostReflect.callMethod(launcher, "getAppsView"), "getAppsStore")
        val drawer = mutableListOf<Entry<Pair<ComponentName, UserHandle>, Place>>()
        (HostReflect.callMethod(store, "getApps") as Array<*>).filterNotNull().forEach { drawer.put(Place.Drawer(it)) }
        return FolderPickRules.offer(onPages + inFolders, drawer, taken, Collator.getInstance())
    }

    /** The launcher also keeps views without an item among the icons; their tags are of other types. */
    private fun type(info: Any) = runCatching { HostReflect.getIntField(info, "itemType") }.getOrDefault(-1)

    // ── Choosing ──

    private fun choose(folder: ViewGroup, title: String) {
        if (open?.isShowing == true || choosing != null) return
        val launcher = launcherOf(folder)
        if (layoutLocked(launcher)) {
            Toast.makeText(launcher, launcher.id("launcher_locked_toast_new", "string"), Toast.LENGTH_SHORT).show()
            return
        }
        val target = checkNotNull(HostReflect.callMethod(folder, "getInfo"))
        covering?.uncover()
        val drawer = HostReflect.callMethod(launcher, "getAppsView") as? ViewGroup
        // Without the drawer as a part of this launcher mode its store stays empty.
        val apps = drawer?.let { HostReflect.callMethod(HostReflect.callMethod(it, "getAppsStore"), "getApps") } as? Array<*>
        if (drawer?.javaClass?.name == DRAWER && !apps.isNullOrEmpty()) {
            choosing = DrawerChoice(launcher, drawer, folder, target, title).also { choice ->
                runCatching { choice.start() }.onFailure {
                    choosing = null
                    choice.uncover()
                    throw it
                }
            }
        } else showPicker(launcher, folder, target, title)
    }

    /** The drawer's own selection mode, with the folder as the place where the chosen apps go. Main thread only. */
    private class DrawerChoice(
        private val launcher: Context, private val drawer: ViewGroup, private val folder: ViewGroup,
        private val target: Any, private val title: String,
    ) {
        private var adapter: Any? = null
        private var bar: View? = null
        private var moving = false
        private val hidden = linkedMapOf<View, Int>()

        /** The list of all apps, while it goes without the suggested ones. */
        var list: Any? = null
            private set

        fun isIn(adapter: Any?) = adapter != null && adapter === this.adapter &&
            HostReflect.getObjectField(adapter, "mBatchTipButtonDialog") === bar

        /**
         * The folder fades back like the home screen does while the drawer comes up. Stock opens the drawer below an
         * open folder and its "close all" spares folders, so the folder really closes once it can't be seen any more.
         */
        fun start() {
            check(inState(launcher, "NORMAL")) { "not on the home screen" }
            val views = HostReflect.findClass("com.android.launcher3.AbstractFloatingView", launcher.javaClass.classLoader)
            HostReflect.callStaticMethod(views, "closeAllOpenViews", launcher, true)
            coverSuggestions()
            goTo(launcher, "ALL_APPS") {
                // Also when something else interrupted the drawer: a faded folder must not stay.
                putFolderAway()
                if (choosing !== this) return@goTo
                // Stock shows some of it again when the drawer has arrived.
                if (adapter == null) trySelect() else coverHeader()
            }
            // The launcher is in the drawer's state from the first frame on, so the drawer comes up in selection mode.
            if (inState(launcher, "ALL_APPS")) trySelect()
            fadeFolder()
            Handler(launcher.mainLooper).postDelayed({
                if (choosing !== this) return@postDelayed
                if (folder.isAttachedToWindow) {
                    HookLog.w(TAG, "Folder still open behind the drawer")
                    showFolder()
                    putFolderAway()
                }
                if (adapter == null) {
                    HookLog.w(TAG, "Drawer did not open, no app selection")
                    giveUp()
                }
            }, OPEN_MS)
        }

        private fun trySelect() {
            runCatching { select() }.onFailure {
                HookLog.w(TAG, "Drawer selection unavailable", it)
                giveUp()
            }
        }

        private fun giveUp() {
            if (choosing === this) choosing = null
            uncover()
        }

        /** Stock fades these parts out when the mode starts. Here they are not there to begin with. */
        private fun coverHeader() {
            covering = this
            for (name in listOf("category_tab", "all_apps_menu", "coui_fast_scroller_layout", "search_box_input", "drawer_search_container_bg")) {
                val id = launcher.resources.getIdentifier(name, "id", LAUNCHER_PACKAGE)
                val view = (if (id != 0) drawer.findViewById<View>(id) else null) ?: continue
                if (view.visibility != View.VISIBLE) continue
                hidden[view] = View.VISIBLE
                view.visibility = View.INVISIBLE
            }
        }

        private fun coverSuggestions() {
            covering = this
            runCatching {
                list = HostReflect.callMethod(drawer, "getAlphabeticalAppsList")
                refill()
            }.onFailure { HookLog.w(TAG, "Suggested apps stay in the drawer", it) }
        }

        private fun refill() {
            HostReflect.callMethod(list, "updateAdapterItems", TAG, false, false)
        }

        /** The drawer as it was, once nobody sees it. */
        fun uncover() {
            if (covering !== this) return
            covering = null
            // What stock changed meanwhile stays as stock wants it.
            for ((view, shown) in hidden) if (view.visibility == View.INVISIBLE) view.visibility = shown
            hidden.clear()
            runCatching { if (list != null) refill() }.onFailure { HookLog.w(TAG, "Suggested apps not back yet", it) }
            list = null
        }

        private fun fadeFolder() {
            // Stock uses this view again and does not reset its alpha.
            whenDetached(folder, ::showFolder)
            folder.pivotX = folder.width / 2f
            folder.pivotY = folder.height / 2f
            folder.animate().alpha(0f).scaleX(FADED_SCALE).scaleY(FADED_SCALE)
                .setDuration(FADE_MS).setInterpolator(DecelerateInterpolator()).withLayer().start()
        }

        private fun showFolder() {
            folder.animate().cancel()
            folder.alpha = 1f
            folder.scaleX = 1f
            folder.scaleY = 1f
        }

        private fun putFolderAway() {
            if (!folder.isAttachedToWindow) return
            runCatching {
                // Stock puts the home screen back to full size here. Behind the drawer it has to stay small, so that
                // it grows again on the way back.
                val small = if (inState(launcher, "ALL_APPS")) listOf("getWorkspace", "getHotseat")
                    .mapNotNull { HostReflect.callMethod(launcher, it) as? View }.map { it to it.scaleX } else emptyList()
                HostReflect.callMethod(folder, "close", false)
                for ((view, scale) in small) {
                    view.scaleX = scale
                    view.scaleY = scale
                }
            }.onFailure {
                HookLog.w(TAG, "Folder not closed", it)
                showFolder()
            }
        }

        private fun select() {
            val adapter = HostReflect.callMethod(drawer, "getActiveAdapter")
            if (!inState(launcher, "ALL_APPS") || adapter == null || adapter.javaClass.name != DRAWER_ADAPTER) {
                HookLog.i(TAG, "Drawer left before choosing, adapter=${adapter?.javaClass?.name}")
                giveUp()
                return
            }
            // The steps of "Select" in the drawer's menu.
            HostReflect.callMethod(drawer, "changeTabViewStatus", false)
            drawer.findViewById<View>(launcher.id("secondary_container", "id"))?.requestLayout()
            HostReflect.callMethod(adapter, "showSelectedViews", ArrayList<Any>())
            val bar = HostReflect.getObjectField(adapter, "mBatchTipButtonDialog") as View
            this.adapter = adapter
            this.bar = bar
            // "Add to Home screen" becomes the folder, there is nothing to uninstall here.
            bar.findViewById<View>(launcher.id("btn_remove", "id")).visibility = View.GONE
            bar.findViewById<TextView>(launcher.id("btn_form_folder", "id")).apply {
                text = title
                contentDescription = title
                setOnClickListener { confirm() }
            }
            // Stock sets its own listener here each time the mode starts.
            drawer.findViewById<View>(launcher.id("apply", "id")).setOnClickListener { confirm() }
            coverHeader()
            HookLog.i(TAG, "Choosing in the drawer")
        }

        private fun selected() = (HostReflect.callMethod(drawer, "getSelectedViewList") as List<*>).filterNotNull()

        private fun confirm() {
            if (moving) return
            runCatching {
                val keys = selected().mapNotNullTo(mutableSetOf(), ::keyOf)
                if (keys.isEmpty()) return leave()
                moving = true
                val added = runCatching { deliver(keys) }.onFailure { HookLog.w(TAG, "Apps not added", it) }.getOrDefault(false)
                // The moved icons need a layout pass before the folder can open.
                if (added) Handler(launcher.mainLooper).postDelayed({ goHome(true) }, LAYOUT_MS) else goHome(false)
            }.onFailure { HookLog.w(TAG, "Selection not finished", it) }
        }

        /**
         * The folder opens while the drawer still covers the home screen, and appears open as the drawer goes down.
         * With a folder open, stock keeps the home screen behind it out of sight and blurred.
         */
        private fun goHome(toFolder: Boolean) {
            runCatching { leave() }.onFailure { HookLog.w(TAG, "Selection not closed", it) }
            if (!inState(launcher, "ALL_APPS")) {
                uncover()
                if (toFolder) tryReopen("NORMAL")
                return
            }
            val shown = if (toFolder) tryReopen("ALL_APPS") else null
            if (shown != null) appear(shown)
            runCatching {
                goTo(launcher, "NORMAL") {
                    uncover()
                    if (toFolder && shown == null) tryReopen("NORMAL")
                }
            }.onFailure {
                HookLog.w(TAG, "Home screen not shown again", it)
                uncover()
            }
        }

        private fun tryReopen(state: String) = runCatching { reopen(launcher, target, state) }
            .onFailure { HookLog.w(TAG, "Folder not opened again", it) }.getOrNull()

        /** Not the folder's alpha, which stock sets to 1 when its own opening animation ends. */
        private fun appear(folder: View) {
            folder.transitionAlpha = BARELY_VISIBLE
            val fade = ValueAnimator.ofFloat(BARELY_VISIBLE, 1f)
            fade.startDelay = APPEAR_DELAY_MS
            fade.duration = FADE_MS
            fade.interpolator = DecelerateInterpolator()
            fade.addUpdateListener { folder.transitionAlpha = it.animatedValue as Float }
            whenDetached(folder) {
                fade.cancel()
                folder.transitionAlpha = 1f
            }
            fade.start()
        }

        /** True if the folder has new apps. */
        private fun deliver(keys: Set<Pair<ComponentName, UserHandle>>): Boolean {
            val workspace = checkNotNull(HostReflect.callMethod(launcher, "getWorkspace"))
            val there = layouts(workspace).any { layout ->
                val icons = HostReflect.callMethod(layout, "getShortcutsAndWidgets") as? ViewGroup
                icons != null && (0 until icons.childCount).any { icons.getChildAt(it).tag === target }
            }
            if (!there) {
                HookLog.w(TAG, "The folder is gone, ${keys.size} apps stay where they are")
                return false
            }
            val entries = offer(launcher, target).filter { it.key in keys }
            HookLog.i(TAG, "${keys.size} apps chosen, ${entries.size} are not in the folder yet")
            if (entries.isEmpty()) return false
            move(launcher, folder, target, entries.map { it.place })
            return true
        }

        /** Ends the selection mode in the drawer, and what stock remembers of it for dragging. */
        fun leave() {
            val adapter = adapter ?: return
            if (!isIn(adapter)) return
            if (selected().isNotEmpty()) HostReflect.callMethod(drawer, "onCancelButtonClicked")
            val folders = HostReflect.findClass("com.android.launcher3.allapps.categoryfolder.CategoryFolder", launcher.javaClass.classLoader)
            HostReflect.callStaticMethod(folders, "getOpen", launcher)?.let { HostReflect.callMethod(it, "closeQuitAllApp", true) }
            val shown = bar
            HostReflect.callMethod(adapter, "clearSelectedViews")
            (shown?.parent as? ViewGroup)?.removeView(shown)
        }

        fun ended() {
            if (choosing === this) choosing = null
            // Stock brings the tabs and the search box back, while the drawer is still on its way out.
            if (covering === this) coverHeader()
            // Whoever gives up came from the home screen.
            if (!moving) launcher.mainExecutor.execute {
                runCatching {
                    if (inState(launcher, "ALL_APPS")) goTo(launcher, "NORMAL", ::uncover)
                    else Handler(launcher.mainLooper).postDelayed(::uncover, SETTLE_MS)
                }.onFailure {
                    HookLog.w(TAG, "Home screen not shown again", it)
                    uncover()
                }
            }
        }
    }

    // ── The list, for a launcher without a drawer ──

    private fun showPicker(launcher: Context, folder: ViewGroup, target: Any, title: String) {
        val entries = offer(launcher, target)
        HookLog.i(TAG, "Offering ${entries.size} apps: ${entries.groupingBy { it.place.javaClass.simpleName }.eachCount()}")
        val panel = HostReflect.newInstance(
            HostReflect.findClass("com.coui.appcompat.panel.COUIBottomSheetDialog", launcher.javaClass.classLoader),
            launcher, launcher.id("ShelfDialogStyle", "style"),
        ) as Dialog
        val root = LayoutInflater.from(launcher).inflate(launcher.id("silde_bottom_sheet_dialog_layout", "layout"), null) as LinearLayout
        fun <T : View> part(name: String): T = root.findViewById(launcher.id(name, "id"))

        val toolbar = part<View>("toolbar")
        HostReflect.callMethod(toolbar, "setTitle", title)
        HostReflect.callMethod(toolbar, "setIsTitleCenterStyle", true)
        // The stock hint under the title is about the swipe-down gesture.
        (0 until root.childCount).map(root::getChildAt).first { it.id == View.NO_ID && it is TextView }.visibility = View.GONE

        val confirm = part<TextView>("confirm_button")
        val confirmText = confirm.text.toString()
        val chosen = linkedSetOf<Entry<Pair<ComponentName, UserHandle>, Place>>()
        fun count() {
            confirm.isEnabled = chosen.isNotEmpty()
            confirm.text = if (chosen.isEmpty()) confirmText else "$confirmText (${chosen.size})"
        }
        count()

        val stock = part<View>("select_dialog_listview")
        val list = ListView(root.context)
        val side = launcher.dp(16)
        list.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            setMargins(side, launcher.dp(8), side, side)
        }
        list.background = stock.background
        list.clipToOutline = true
        list.divider = null
        list.isNestedScrollingEnabled = true
        val rows = Rows(launcher, entries, chosen)
        list.adapter = rows
        list.setOnItemClickListener { _, row, position, _ ->
            val entry = entries[position]
            if (!chosen.remove(entry)) chosen += entry
            row.findViewById<View>(rows.checkId).let { (it as Checkable).isChecked = entry in chosen }
            count()
        }
        val place = root.indexOfChild(stock)
        root.removeViewAt(place)
        root.addView(list, place)

        part<View>("cancel_button").setOnClickListener { panel.dismiss() }
        confirm.setOnClickListener {
            confirm.isEnabled = false
            panel.dismiss()
            runCatching {
                move(launcher, folder, target, chosen.map { it.place })
                showLastPage(folder)
            }
                .onFailure { HookLog.w(TAG, "Apps not added", it) }
        }

        // The home key closes the folder under the panel.
        val closing = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) = panel.dismiss()
        }
        folder.addOnAttachStateChangeListener(closing)
        panel.setOnDismissListener {
            folder.removeOnAttachStateChangeListener(closing)
            if (open === panel) open = null
        }
        panel.setContentView(root)
        HostReflect.callMethod(panel, "setIsShowInMaxHeight", true)
        open = panel
        try {
            panel.show()
        } catch (failure: Throwable) {
            open = null
            folder.removeOnAttachStateChangeListener(closing)
            throw failure
        }
    }

    internal fun layoutLocked(launcher: Context) = runCatching {
        val prefs = HostReflect.findClass("com.android.common.util.LauncherSharedPrefs", launcher.javaClass.classLoader)
        HostReflect.callStaticMethod(prefs, "getBoolean", launcher, "is_launcher_layout_locked", false) as Boolean
    }.onFailure { HookLog.w(TAG, "Layout lock unknown", it) }.getOrDefault(false)

    private class Rows(
        private val launcher: Context, private val entries: List<Entry<Pair<ComponentName, UserHandle>, Place>>,
        private val chosen: Set<Any>,
    ) : BaseAdapter() {
        private val layout = launcher.id("coui_select_dialog_multichoice", "layout")
        private val iconId = launcher.id("alertdialog_choice_icon", "id")
        private val summaryId = launcher.id("summary_text2", "id")
        val checkId = launcher.id("checkbox", "id")
        private val size = launcher.dp(40)
        private val icons = HashMap<Int, Drawable?>()

        override fun getCount() = entries.size
        override fun getItem(position: Int) = entries[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, old: View?, parent: ViewGroup): View {
            val row = old ?: LayoutInflater.from(parent.context).inflate(layout, parent, false).also { fresh ->
                fresh.background = null
                fresh.findViewById<View>(summaryId).visibility = View.GONE
                fresh.findViewById<View>(iconId).apply {
                    visibility = View.VISIBLE
                    layoutParams = layoutParams.also { it.width = size; it.height = size }
                }
            }
            val entry = entries[position]
            row.findViewById<TextView>(android.R.id.text1).text = entry.label
            row.findViewById<ImageView>(iconId).setImageDrawable(icons.getOrPut(position) {
                runCatching { HostReflect.callMethod(entry.place.info, "newIcon", 0, launcher) as? Drawable }.getOrNull()
            })
            val check = row.findViewById<View>(checkId)
            (check as Checkable).isChecked = entry in chosen
            // A recycled row must not play the tick of another app.
            check.jumpDrawablesToCurrentState()
            return row
        }
    }

    // ── Moving ──

    private fun move(launcher: Context, folder: ViewGroup, target: Any, places: List<Place>) {
        val workspace = checkNotNull(HostReflect.callMethod(launcher, "getWorkspace"))
        val cleared = linkedSetOf<View>()
        val leaving = linkedMapOf<Any, MutableList<Any>>()
        var added = 0
        for (place in places) runCatching {
            // The home screen may have changed while the list was open.
            val item = when (place) {
                is Place.Home -> {
                    if (place.view.parent == null || place.view.tag !== place.info) return@runCatching
                    HostReflect.callMethod(workspace, "removeWorkspaceItem", place.view, false)
                    cleared += place.layout
                    place.info
                }
                is Place.Folder -> {
                    if (contents(place.folder).none { it === place.info }) return@runCatching
                    leaving.getOrPut(place.folder) { mutableListOf() } += place.info
                    place.info
                }
                is Place.Drawer -> checkNotNull(HostReflect.callMethod(place.info, "makeWorkspaceItem"))
            }
            HostReflect.callMethod(target, "add", item, contents(target).size, false, false)
            added++
        }.onFailure { HookLog.w(TAG, "${labelOf(place.info)} not added", it) }

        // Only now: a folder left with one app or none deletes itself and everything the database still has in it.
        for ((source, items) in leaving) runCatching { HostReflect.callMethod(source, "removeAll", items, false) }
            .onFailure { HookLog.w(TAG, "Old folder not updated", it) }

        runCatching { HostReflect.callMethod(target, "notifyItemsChanged", false) }
            .onFailure { HookLog.w(TAG, "Folder preview not updated", it) }
        // r8 adds a suffix to this name.
        runCatching { centre(folder) }.onFailure { HookLog.w(TAG, "Folder not placed again", it) }
        runCatching { closeGaps(launcher, workspace, cleared) }.onFailure { HookLog.w(TAG, "Gaps left on the page", it) }
        HookLog.i(TAG, "Added $added of ${places.size} apps, ${cleared.size} pages and ${leaving.size} folders changed")
        if (cleared.isNotEmpty() || leaving.isNotEmpty()) whenClosed(folder) {
            runCatching { HostReflect.callMethod(workspace, "stripEmptyScreens") }
                .onFailure { HookLog.w(TAG, "Empty pages left", it) }
        }
    }

    private fun lastPage(folder: View): Int {
        val content = checkNotNull(HostReflect.callMethod(folder, "getContent"))
        val size = HostReflect.getIntField(checkNotNull(HostReflect.getObjectField(content, "mOrganizer")), "mMaxItemsPerPage")
        return FolderPickRules.lastPage(contents(checkNotNull(HostReflect.callMethod(folder, "getInfo"))).size, size)
    }

    /** Only if nothing else happened meanwhile: the user may have left [state] or opened something. Null if not opened. */
    private fun reopen(launcher: Context, target: Any, state: String): View? {
        if (!inState(launcher, state) || (launcher as Activity).hasWindowFocus().not()) return null
        val workspace = checkNotNull(HostReflect.callMethod(launcher, "getWorkspace"))
        val icon = layouts(workspace).firstNotNullOfOrNull { layout ->
            val icons = HostReflect.callMethod(layout, "getShortcutsAndWidgets") as? ViewGroup ?: return@firstNotNullOfOrNull null
            (0 until icons.childCount).map(icons::getChildAt).firstOrNull { it.tag === target }
        } ?: return null
        val folder = HostReflect.callMethod(icon, "getFolder") as? View ?: return null
        if (folder.isAttachedToWindow) return null
        landing = folder
        try {
            HostReflect.callMethod(folder, "animateOpen")
        } finally {
            landing = null
        }
        if (!folder.isAttachedToWindow) return null
        HookLog.i(TAG, "Folder opened again on page ${lastPage(folder) + 1}")
        return folder
    }

    /** For the list, where the folder stays open below it. */
    private fun showLastPage(folder: ViewGroup) = folder.post {
        if (folder.isAttachedToWindow) runCatching {
            HostReflect.callMethod(HostReflect.callMethod(folder, "getContent"), "snapToPage", lastPage(folder))
        }.onFailure { HookLog.w(TAG, "Last page not shown", it) }
    }

    private fun centre(folder: View) {
        if (!folder.isAttachedToWindow) return
        var type: Class<*>? = folder.javaClass
        while (type != null) {
            type.declaredMethods.firstOrNull { it.name.startsWith("centerAboutIcon") && it.parameterCount == 0 }?.let {
                it.isAccessible = true
                it.invoke(folder)
                folder.requestLayout()
                return
            }
            type = type.superclass
        }
    }

    /** With stock's automatic arrangement, the icons after a removed one move up. The dock does this by itself.
     * Without stock's animation, because the folder covers the page and starts from its place there. */
    private fun closeGaps(launcher: Any, workspace: Any, pages: Set<View>) {
        val dock = HostReflect.callMethod(launcher, "getHotseat")
        val changed = pages.filter { it !== dock }
        if (changed.isEmpty() || !compact(launcher.javaClass.classLoader)) return
        for (page in changed) {
            val gap = HostReflect.callMethod(page, "findFirstEmptyCell", false)
            HostReflect.callMethod(page, "fillUpEmptyCell", gap, null, false, false)
        }
    }

    /** The holder of this setting has a name made by r8, its type does not. */
    private fun compact(loader: ClassLoader?): Boolean {
        val kind = HostReflect.findClass(LAYOUTS + "LayoutUtilsManager\$LayoutArrangementType", loader)
        for (name in 'a'..'z') {
            val holder = HostReflect.findClassIfExists(LAYOUTS + name, loader) ?: continue
            val field = holder.declaredFields.firstOrNull { it.type == kind && java.lang.reflect.Modifier.isStatic(it.modifiers) } ?: continue
            field.isAccessible = true
            return (field.get(null) as? Enum<*>)?.name == "COMPACT"
        }
        HookLog.w(TAG, "Icon arrangement unknown, gaps stay")
        return false
    }

    private fun whenClosed(folder: View, action: () -> Unit) {
        // Asked again after the wait, because the folder may have been opened in it.
        if (folder.isAttachedToWindow) whenDetached(folder) { whenClosed(folder, action) }
        else Handler(folder.context.mainLooper).postDelayed({
            if (folder.isAttachedToWindow) whenClosed(folder, action) else action()
        }, SETTLE_MS)
    }

    private fun whenDetached(folder: View, action: () -> Unit) {
        folder.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                folder.removeOnAttachStateChangeListener(this)
                action()
            }
        })
    }
}
