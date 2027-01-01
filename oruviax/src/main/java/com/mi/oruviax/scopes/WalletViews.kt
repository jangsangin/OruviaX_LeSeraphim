package com.mi.oruviax.scopes

import android.app.Activity
import android.content.res.Resources
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import com.mi.oruviax.diagnostics.DiagnosticData
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Track only wallet-owned, explicitly named layouts. A network rebind may resurrect a banner. */
internal class WalletViews {
    private val main = Handler(Looper.getMainLooper())
    private val views = WeakHashMap<View, WeakReference<Row>>()
    private val help = WeakHashMap<MenuItem, Boolean>()
    private lateinit var host: AppHost
    private var ids: Map<Int, Pair<Option, IntArray>>? = null

    private fun active(option: Option) = !DiagnosticData.paused && host.enabled(option)

    private val refresh = Runnable {
        views.values.mapNotNull { it.get() }.forEach { it.onGlobalLayout() }
        help.entries.toList().forEach { (item, visible) ->
            try {
                item.isVisible = visible && !active(Option.WalletFeedback)
            } catch (_: RuntimeException) {
                // The wallet can replace a popup menu between a preference event and this frame.
                help.remove(item)
            }
        }
    }

    fun install(owner: AppHost) {
        host = owner
        host.onConfigChange { before, after ->
            if (WalletRules.presentation.any { before[it] != after[it] } && !main.hasCallbacks(refresh)) main.post(refresh)
        }
        for ((bar, getter, start) in WalletTargets.bars) host.bind("wallet toolbar $bar") {
            val getBar = host.require(bar).getDeclaredMethod(getter).apply { isAccessible = true }
            val menu = getBar.returnType.getMethod("getMenu")
            host.after(host.exact(bar, start, UNIT)) { call, _ ->
                val view = getBar.invoke(call.thisObject) as? View ?: return@after
                observe(view, Option.WalletToolbar)
                observeMenu(view.resources, menu.invoke(view) as? Menu, "menu_item_help")
            }
        }
        host.bind("wallet help") {
            host.after(host.exact(WALLET_SWIPE, "onCreateOptionsMenu", BOOL, Menu::class.java)) { call, _ ->
                observeMenu((call.thisObject as Activity).resources, call.getArg(0) as? Menu, "consume_help")
            }
        }
        host.bind("wallet layouts") {
            val inflate = LayoutInflater::class.java.getDeclaredMethod("inflate", INT, ViewGroup::class.java, BOOL)
            host.around(inflate) { call ->
                val context = (call.thisObject as LayoutInflater).context
                if (context.packageName != Hosts.Wallet || Looper.myLooper() !== Looper.getMainLooper())
                    return@around call.proceed()
                val layouts = ids ?: index(context.resources).also { ids = it }
                val entry = layouts[call.getArg(0) as Int] ?: return@around call.proceed()
                val parent = call.getArg(1) as? ViewGroup
                val before = parent?.childCount ?: 0
                val result = call.proceed()
                if (parent != null && result === parent) {
                    for (i in before until parent.childCount) apply(parent.getChildAt(i), entry)
                } else if (result is View) apply(result, entry)
                result
            }
        }
    }

    private fun index(resources: Resources) = buildMap {
        for ((layout, spec) in WalletRules.layouts) {
            val id = resources.getIdentifier(layout, "layout", Hosts.Wallet)
            if (id == 0) continue
            // A missing child is never permission to hide its parent.
            val children = spec.children.map { resources.getIdentifier(it, "id", Hosts.Wallet) }.toIntArray()
            put(id, spec.option to children)
        }
    }

    private fun apply(root: View, entry: Pair<Option, IntArray>) {
        val (option, ids) = entry
        if (ids.isEmpty()) observe(root, option)
        else for (id in ids) if (id != 0) root.findViewById<View>(id)?.let { observe(it, option) }
    }

    private fun observeMenu(resources: Resources, menu: Menu?, name: String) {
        val id = resources.getIdentifier(name, "id", Hosts.Wallet)
        if (id == 0) return
        val item = menu?.findItem(id) ?: return
        val visible = help.getOrPut(item) { item.isVisible }
        item.isVisible = visible && !active(Option.WalletFeedback)
    }

    private fun observe(view: View, option: Option) {
        if (views[view]?.get() != null) return
        val row = Row(view, option)
        views[view] = WeakReference(row)
        view.addOnAttachStateChangeListener(row)
        if (view.isAttachedToWindow) row.onViewAttachedToWindow(view)
    }

    private inner class Row(private val view: View, val option: Option) :
        View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalLayoutListener {
        private var previous: Int? = null
        private var watching = false

        override fun onViewAttachedToWindow(v: View) = onGlobalLayout()

        override fun onViewDetachedFromWindow(v: View) {
            unwatch()
            restore()
        }

        override fun onGlobalLayout() {
            if (view.isAttachedToWindow && active(option)) {
                if (!watching) {
                    view.viewTreeObserver.addOnGlobalLayoutListener(this)
                    watching = true
                }
                if (view.visibility != View.GONE) {
                    previous = view.visibility
                    view.visibility = View.GONE
                }
            } else {
                unwatch()
                restore()
            }
        }

        private fun unwatch() {
            if (watching && view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnGlobalLayoutListener(this)
            watching = false
        }

        private fun restore() {
            val visibility = previous ?: return
            previous = null
            if (view.visibility == View.GONE) view.visibility = visibility
        }
    }
}
