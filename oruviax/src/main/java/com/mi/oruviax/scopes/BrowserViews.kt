package com.mi.oruviax.scopes

import android.os.Handler
import android.os.Looper
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewTreeObserver
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import java.util.WeakHashMap

internal fun AppHost.browserViews() {
    val options = browserWidgets.values + listOf(
        Option.BrowserHideMyMessage, Option.BrowserHideMyScan, Option.BrowserHideMyBadge,
        Option.BrowserHideMyCash, Option.BrowserHideAiLogo, Option.BrowserHideAiCorner, Option.BrowserHideHomeTab
    )
    group("browser interface", *options.toTypedArray()) {
        val views = BrowserViews(this)
        onConfigChange { old, new ->
            if (options.any { old[it] != new[it] }) views.refresh()
        }
        for ((name, option) in browserWidgets) bind("browser " + option.key) {
            afterBrowserView(name) { views.track(it, option) }
        }
        bind("browser profile controls") {
            val profile = exact(BROWSER_PROFILE, "onAttachedToWindow", UNIT)
            after(profile) { call, _ -> views.profile(call.thisObject as View) }
        }
        bind("browser account controls") {
            afterBrowserView(BROWSER_ACCOUNT) { views.account(it) }
        }
        for (method in listOf("setShowLogoView", "setShowSignButton")) bind("browser account " + method) {
            after(exact(BROWSER_ACCOUNT, method, UNIT, BOOL)) { call, _ -> views.account(call.thisObject as View) }
        }
        bind("browser AI logo") {
            afterBrowserView(BROWSER_VISION) { views.slot(it, "b", Option.BrowserHideAiLogo) }
        }
        for ((name, corner) in listOf("e" to 1, "f" to 3)) bind("browser AI corner " + name) {
            val update = require(BROWSER_AGENT).declaredMethods.single {
                it.name == name && it.parameterCount == corner + 1 && it.returnType == UNIT &&
                    View::class.java.isAssignableFrom(it.parameterTypes[corner])
            }
            after(update) { call, _ -> views.track(call.args[corner] as? View, Option.BrowserHideAiCorner) }
        }
        bind("browser home controls") {
            after(exact(BROWSER_HOME_PREFERENCES, "initView", UNIT, View::class.java)) { call, _ ->
                views.homeControls(checkNotNull(call.thisObject))
            }
        }
    }
}

private fun AppHost.afterBrowserView(name: String, handle: (View) -> Unit) {
    val owner = require(name)
    check(View::class.java.isAssignableFrom(owner))
    owner.declaredConstructors.filterNot { it.isSynthetic }.forEach { constructor ->
        after(constructor) { call, _ -> handle(call.thisObject as View) }
    }
}

// The browser can re-show controls after async profile and feed updates. Only
// observe the affected widgets' layouts, without intercepting View#setVisibility
// for every web page, dialog and animation in the process.
private class BrowserViews(private val host: AppHost) : View.OnAttachStateChangeListener,
    ViewTreeObserver.OnGlobalLayoutListener {
    private data class Entry(val option: Option, var previous: Int? = null)

    private val main = Handler(Looper.getMainLooper())
    private val views = WeakHashMap<View, Entry>()
    private val menus = WeakHashMap<MenuItem, Entry>()
    private val observers = WeakHashMap<ViewTreeObserver, Boolean>()

    fun refresh() { main.post { onGlobalLayout() } }

    fun track(view: View?, option: Option) {
        if (view == null) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { track(view, option) }
            return
        }
        val entry = views.getOrPut(view) {
            view.addOnAttachStateChangeListener(this)
            Entry(option)
        }
        if (view.isAttachedToWindow) {
            observe(view)
            apply(view, entry)
        }
    }

    private fun observe(view: View) {
        val observer = view.viewTreeObserver
        if (observer.isAlive && observers.put(observer, true) == null) observer.addOnGlobalLayoutListener(this)
    }

    override fun onViewAttachedToWindow(view: View) {
        observe(view)
        views[view]?.let { apply(view, it) }
    }

    override fun onViewDetachedFromWindow(view: View) {
        val observer = view.viewTreeObserver
        if (views.keys.none { it !== view && it.isAttachedToWindow && it.viewTreeObserver === observer }) {
            if (observer.isAlive) observer.removeOnGlobalLayoutListener(this)
            observers.remove(observer)
        }
    }

    override fun onGlobalLayout() {
        views.forEach { (view, entry) ->
            if (view.isAttachedToWindow) runCatching { apply(view, entry) }.getOrDefault(Unit)
        }
        menus.forEach { (item, entry) -> runCatching { apply(item, entry) }.getOrDefault(Unit) }
    }

    private fun apply(view: View, entry: Entry) {
        val hidden = if (entry.option == Option.BrowserHideAiLogo) View.INVISIBLE else View.GONE
        if (host.enabled(entry.option)) {
            if (view.visibility == hidden || view.visibility == View.GONE) return
            entry.previous = view.visibility
            view.visibility = hidden
        } else {
            val previous = entry.previous ?: return
            entry.previous = null
            if (view.visibility == hidden) view.visibility = previous
        }
    }

    private fun apply(item: MenuItem, entry: Entry) {
        if (host.enabled(entry.option)) {
            if (!item.isVisible) return
            entry.previous = View.VISIBLE
            item.isVisible = false
        } else if (entry.previous != null) {
            entry.previous = null
            item.isVisible = true
        }
    }

    fun slot(owner: Any, field: String, option: Option) {
        val view = runCatching { owner.javaClass.field(field)?.get(owner) as? View }.getOrNull()
        track(view, option)
    }

    fun account(view: View) {
        slot(view, "mHayTapPlateAndIcon", Option.BrowserHideMyBadge)
        slot(view, "mBtnSignIn", Option.BrowserHideMyCash)
        slot(view, "mImageBtnSignIn", Option.BrowserHideMyCash)
    }

    fun homeControls(fragment: Any) {
        // 40.10.27 moved the card from n to o, and 40.10.23 from m to n.
        // Hide its title and helper text with the card, keeping the independent
        // jump preference outside the card accessible.
        val card = fragment.javaClass.declaredFields.singleOrNull {
            it.type.simpleName == "COUICardListSelectedItemLayout"
        }
        val fields = when (card?.name) {
            "o" -> listOf("o", "r", "s")
            "n" -> listOf("n", "q", "r")
            else -> listOf("m", "n", "p", "q", "r")
        }
        fields.forEach { slot(fragment, it, Option.BrowserHideHomeTab) }
    }

    fun profile(root: View) {
        // A profile created before the first live toggle can be reattached
        // without recreating its cards. Pick up those existing views as well.
        root.javaClass.declaredFields.forEach { field ->
            val option = browserWidgets[field.type.name] ?: return@forEach
            slot(root, field.name, option)
        }
        val toolbar = runCatching { root.javaClass.field("n")?.get(root) as? View }.getOrNull()
        val menu = runCatching { toolbar?.javaClass?.method("getMenu")?.invoke(toolbar) as? Menu }.getOrNull()
        fun id(name: String) = root.resources.getIdentifier(name, "id", Hosts.Browser)
        fun control(name: String, option: Option) {
            val value = id(name)
            if (value == 0) return
            val item = menu?.findItem(value)
            if (item != null) apply(item, menus.getOrPut(item) { Entry(option) })
            else track(root.findViewById(value), option)
        }
        // Match a related profile resource first. Obfuscated identifiers from
        // an older release may still exist but now refer to unrelated views.
        val ids = when {
            id("item_msg") != 0 -> "item_msg" to "item_scan"
            toolbar != null && toolbar.id == id("e2e") && toolbar.id != 0 -> "cs2" to "cs_"
            host.type(BROWSER_MANAGER)?.declares("l", List::class.java) != null -> "cie" to "cin"
            else -> "e59" to "e4s"
        }
        control(ids.first, Option.BrowserHideMyMessage)
        control(ids.second, Option.BrowserHideMyScan)
        when (ids.first) {
            "item_msg" -> {
                control("service_container", Option.BrowserHideMyTools)
                control("button_login_sign", Option.BrowserHideMyCash)
                control("nearx_btn_sign_in", Option.BrowserHideMyCash)
                control("heytap_plate_and_icon", Option.BrowserHideMyBadge)
            }
            "cs2" -> {
                control("enz", Option.BrowserHideMyTools)
                control("aic", Option.BrowserHideMyCash)
                control("djw", Option.BrowserHideMyCash)
                control("ceg", Option.BrowserHideMyBadge)
            }
            "cie" -> {
                control("a8v", Option.BrowserHideMyCash)
                control("da3", Option.BrowserHideMyCash)
                control("c5n", Option.BrowserHideMyBadge)
                slot(root, "q", Option.BrowserHideMyTools)
            }
            else -> control("wz", Option.BrowserHideMyTools)
        }
    }
}
