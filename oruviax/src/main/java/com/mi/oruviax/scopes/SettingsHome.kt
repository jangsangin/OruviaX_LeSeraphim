package com.mi.oruviax.scopes

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.view.doOnPreDraw
import com.mi.oruviax.BuildConfig
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.seraphim.addon.SettingsAddonHost
import java.lang.ref.WeakReference
import java.util.WeakHashMap

internal const val SETTINGS_HOME = "com.oplus.settings.feature.homepage."
internal const val SETTINGS_ACCOUNT = "user_center_category"
private const val NETWORK = "connect_settings_category"
private const val ENTRY = "oruviax_home_entry_group"

/** The slot immediately before the selected group. Only displace a contiguous run
 * of occupied orders. Sparse layouts and the bottom spacer normally need no edits. */
internal data class SettingsSlot(val order: Int, val shiftUntil: Int)

internal fun settingsSlot(position: Int, network: Int, visible: List<Int>, footer: Int?,
                          occupied: Set<Int>): SettingsSlot? {
    if (network == Int.MAX_VALUE) return null
    val anchor = when (position) {
        1 -> network
        2 -> {
            val groups = visible.filter { it >= network && it < Int.MAX_VALUE }.distinct().sorted()
            groups.getOrNull(groups.size / 2) ?: network
        }
        3 -> {
            val last = visible.filter { it >= network && it < Int.MAX_VALUE }.maxOrNull() ?: network
            footer?.takeIf { it > last && it < Int.MAX_VALUE } ?: (last + 1)
        }
        else -> return null
    }
    if (anchor == Int.MAX_VALUE) return null
    if (anchor > Int.MIN_VALUE && anchor - 1 !in occupied) return SettingsSlot(anchor - 1, anchor - 1)
    var free = anchor
    while (free < Int.MAX_VALUE && free in occupied) free++
    return if (free == Int.MAX_VALUE) null else SettingsSlot(anchor, free)
}

private class Move(item: Any, val original: Int) {
    val item = WeakReference(item)
}

// Neither a fragment nor a preference (which holds its Activity) may be retained by the hooks.
private class Placed(group: Any, row: Any, val position: Int, var style: Int, val addon: Boolean, val moves: List<Move>) {
    val group = WeakReference(group)
    val row = WeakReference(row)
    var timing: EntryTiming? = null
}

// Only sample the first layout after insertion in development builds. A middle or bottom
// placement can be outside the viewport, so never report it as visible just because it was added.
private class EntryTiming(val source: String) {
    val start = SystemClock.elapsedRealtime()
    var rowMs = 0L
    var insertMs = 0L

    fun observe(view: View) {
        view.doOnPreDraw {
            val elapsed = SystemClock.elapsedRealtime() - start
            val matches = ArrayList<View>(1)
            view.findViewsWithText(matches, "OruviaX", View.FIND_VIEWS_WITH_TEXT)
            val visible = matches.any { it.isShown && it.getGlobalVisibleRect(android.graphics.Rect()) }
            DiagnosticData.event("startup", "Settings entry",
                "$source row=$rowMs insert=$insertMs visible=$visible", elapsed)
        }
    }
}

internal class SettingsHome(private val host: AppHost) {
    private val main = Handler(Looper.getMainLooper())
    private val home = host.require(SETTINGS_HOME + "OplusTopLevelSettings")
    private val appearance = SettingsAppearance(host, home, ::refresh)
    private val firstGroup = home.declares("updateFirstGroupCategory", UNIT)
    private val view by lazy { home.method("getView") }
    private val page by lazy { SettingsPage(host, home) }
    private val pages = WeakHashMap<Any, Placed?>()
    private val redraw = Runnable {
        pages.keys.toList().forEach { fragment ->
            host.bind("refresh Settings home") { render(fragment, "refresh") }
        }
    }

    fun refresh() {
        main.removeCallbacks(redraw)
        main.post(redraw)
    }

    fun install() {
        appearance.install()
        // Observe even a disabled page so first enable works while Settings is in Recents.
        // Resolve preference classes and resources only when actually rendering an entry.
        val lifecycle = listOfNotNull(home.declares("onCreate", UNIT, Bundle::class.java),
            home.declares("onResume", UNIT) ?: home.declares("onStart", UNIT))
        lifecycle.forEach { method ->
            host.after(method) { call, _ -> call.thisObject?.let { render(it, method.name) } }
        }
        // Some releases finish the preference hierarchy after onCreate or replace its screen.
        // Intercept the homepage's inherited factory before the native adapter snapshots the list.
        // Keep the existing lifecycle hooks independent for older ROMs without this factory.
        val adapter = host.type("androidx.preference.PreferenceScreen")?.let {
            home.method("onCreateAdapter", it)
        }
        check(lifecycle.isNotEmpty() || adapter != null)
        adapter?.let { method ->
            host.around(method) { call ->
                val fragment = call.thisObject
                val screen = call.getArg(0)
                if (fragment != null && home.isInstance(fragment) && screen != null) {
                    host.bind("Settings home adapter") { render(fragment, "adapter", screen) }
                }
                call.proceed()
            }
        }
        firstGroup?.let { method ->
            host.after(method) { call, _ ->
                val fragment = call.thisObject ?: return@after
                val group = pages[fragment]?.group?.get()
                if (!appearance.reconcile(fragment) && group == null) return@after
                page.screen(fragment)?.let { page.spacing(it, group) }
            }
        }
        home.declares("onDestroy", UNIT)?.let { method ->
            host.around(method) { call ->
                host.bind("release Settings home") {
                    pages.remove(call.thisObject)?.let { page.remove(it) }
                }
                call.proceed()
            }
        }
    }

    private fun render(fragment: Any, source: String, adapterScreen: Any? = null) {
        val options = host.prefs
        val position = options[Option.SettingsPosition]
        val style = options[Option.SettingsIcon]
        val addon = SettingsAddonHost.homeIntent(ENTRY_TITLE)
        val old = pages[fragment]
        if (old == null && !pages.containsKey(fragment)) pages[fragment] = null
        val updateSpacing = adapterScreen == null && appearance.render(fragment)
        if (old == null && position == 0) {
            if (updateSpacing) page.screen(fragment)?.let { page.spacing(it, null) }
            return
        }
        val screen = adapterScreen ?: page.screen(fragment) ?: return
        if (old != null) {
            val group = old.group.get()
            if (old.position == position && old.addon == (addon != null) && group != null && page.contains(screen, group) &&
                (old.style == style || page.restyle(screen, old, style))) {
                if (adapterScreen == null) page.spacing(screen, group)
                observe(fragment, old)
                return
            }
            page.remove(old)
            pages[fragment] = null
            if (firstGroup != null) host.bind("restore Settings spacing") { firstGroup.invoke(fragment) }
            else page.spacing(screen, null)
        }
        if (position == 0) return
        val timing = if (BuildConfig.BUILD_TYPE == "release") null else EntryTiming(source)
        val placed = page.insert(screen, position, style, addon, timing) ?: return
        pages[fragment] = placed
        page.spacing(screen, placed.group.get())
        if (addon != null) page.context(screen)?.let(SettingsAddonHost::prefetch)
        if (timing != null) {
            timing.insertMs = SystemClock.elapsedRealtime() - timing.start
            placed.timing = timing
            observe(fragment, placed)
        }
    }

    private fun observe(fragment: Any, placed: Placed) {
        val timing = placed.timing ?: return
        val root = view?.invoke(fragment) as? View ?: return
        placed.timing = null
        timing.observe(root)
    }
}

/** Use the Settings APK's Preference types and overloads, never the module's AndroidX classes. */
private class SettingsPage(host: AppHost, home: Class<*>) {
    private val screenOf = checkNotNull(home.method("getPreferenceScreen"))
    private val preference = host.require("androidx.preference.Preference")
    private val group = host.require("androidx.preference.PreferenceGroup")
    private val category = host.require(SETTINGS_HOME + "HomepageTopCategory")
    private val create = category.getConstructor(Context::class.java, AttributeSet::class.java)
    private val first = category.method("setIsFirstGroup", BOOL)
    private val margin = category.method("setMarginTopType", INT)
    private val find = group.getMethod("findPreference", CharSequence::class.java)
    private val count = group.getMethod("getPreferenceCount")
    private val child = group.getMethod("getPreference", INT)
    private val add = group.getMethod("addPreference", preference)
    private val remove = group.getMethod("removePreference", preference)
    private val parent = preference.getMethod("getParent")
    private val context = preference.getMethod("getContext")
    private val visible = preference.getMethod("isVisible")
    private val order = preference.getMethod("getOrder")
    private val setOrder = preference.getMethod("setOrder", INT)
    private val setKey = preference.getMethod("setKey", TEXT)
    private val persistent = preference.getMethod("setPersistent", BOOL)
    private val entry by lazy { SettingsEntryRow(host) }

    fun context(screen: Any) = context.invoke(screen) as? Context
    fun screen(fragment: Any): Any? = screenOf.invoke(fragment)
    fun contains(screen: Any, section: Any) = find.invoke(screen, ENTRY) === section
    private fun orderOf(item: Any) = order.invoke(item) as Int
    private fun network(screen: Any): Any? {
        find.invoke(screen, NETWORK)?.let { return it }
        val anchor = find.invoke(screen, "airplane_mode") ?: find.invoke(screen, "wifi_settings") ?: return null
        return parent.invoke(anchor)
    }

    fun restyle(screen: Any, placed: Placed, style: Int): Boolean {
        val row = placed.row.get() ?: return false
        if (!entry.updateIcon(context.invoke(screen) as Context, row, style)) return false
        placed.style = style
        return true
    }

    fun insert(screen: Any, position: Int, style: Int, addon: Intent?, timing: EntryTiming?): Placed? {
        if (find.invoke(screen, ENTRY) != null) return null
        val connection = network(screen) ?: return null
        val root = parent.invoke(connection) ?: return null
        val siblings = List(count.invoke(root) as Int) { checkNotNull(child.invoke(root, it)) }
        val orders = siblings.associateWith(::orderOf)
        val groups = if (position == 1) emptyList() else orders.mapNotNull { (item, order) ->
            order.takeIf { group.isInstance(item) && visible.invoke(item) == true }
        }
        val footer = if (position == 3) find.invoke(screen, "empty_preference_key")?.let(orders::get) else null
        val slot = settingsSlot(position, orders[connection] ?: return null, groups,
            footer, orders.values.toSet()) ?: return null
        val moves = orders.mapNotNull { (item, n) ->
            if (n in slot.order until slot.shiftUntil) Move(item, n) else null
        }
        val themed = context.invoke(screen) as Context
        val start = if (timing != null) SystemClock.elapsedRealtime() else 0L
        val row = entry.create(themed, style, addon)
        if (timing != null) timing.rowMs = SystemClock.elapsedRealtime() - start
        val section = create.newInstance(themed, null)
        setKey.invoke(section, ENTRY)
        persistent.invoke(section, false)
        setOrder.invoke(section, slot.order)
        margin?.invoke(section, 2)
        val placed = Placed(section, row, position, style, addon != null, moves)
        try {
            moves.forEach { move -> setOrder.invoke(move.item.get(), move.original + 1) }
            // PreferenceManager is available to the child only after its parent is attached.
            check(add.invoke(root, section) == true)
            check(add.invoke(section, row) == true)
            return placed
        } catch (error: Throwable) {
            runCatching { remove(placed) }.onFailure(error::addSuppressed)
            throw error
        }
    }

    fun remove(placed: Placed) {
        try {
            val section = placed.group.get() ?: return
            val root = parent.invoke(section) ?: return
            remove.invoke(root, section)
        } finally {
            for (move in placed.moves) {
                val item = move.item.get() ?: continue
                if (orderOf(item) == move.original + 1) setOrder.invoke(item, move.original)
            }
        }
    }

    fun spacing(screen: Any, section: Any?) {
        val setFirst = first ?: return
        val groups = listOfNotNull(find.invoke(screen, SETTINGS_ACCOUNT), section, network(screen))
            .filter { category.isInstance(it) }
        val message = find.invoke(screen, "color_message_preference")
        val top = if (message != null && visible.invoke(message) == true) null
            else groups.filter { visible.invoke(it) == true }.minByOrNull(::orderOf)
        groups.forEach { setFirst.invoke(it, it === top) }
    }
}
