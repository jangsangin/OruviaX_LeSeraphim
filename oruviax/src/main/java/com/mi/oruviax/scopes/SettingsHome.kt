package com.mi.oruviax.scopes

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.seraphim.addon.SettingsAddonHost
import java.lang.ref.WeakReference
import java.util.WeakHashMap

private const val HOME = "com.oplus.settings.feature.homepage."
private const val ACCOUNT = "user_center_category"
private const val NETWORK = "connect_settings_category"
private const val ENTRY = "oruviax_home_entry_group"

/** The slot immediately before the selected group. Only displace a contiguous run
 * of occupied orders. Sparse layouts and the bottom spacer normally need no edits. */
internal data class SettingsSlot(val order: Int, val shiftUntil: Int)

internal fun settingsSlot(position: Int, network: Int, visible: List<Int>, footer: Int?,
                          occupied: Set<Int>): SettingsSlot? {
    if (network == Int.MAX_VALUE) return null
    val groups = visible.filter { it >= network && it < Int.MAX_VALUE }.distinct().sorted()
    val last = groups.lastOrNull() ?: network
    val anchor = when (position) {
        1 -> network
        2 -> groups.getOrNull(groups.size / 2) ?: network
        3 -> footer?.takeIf { it > last && it < Int.MAX_VALUE } ?: (last + 1)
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
private class Placed(group: Any, val position: Int, val style: Int, val addon: Boolean, val moves: List<Move>) {
    val group = WeakReference(group)
}

internal class SettingsHome(private val host: AppHost) {
    private val main = Handler(Looper.getMainLooper())
    private val home = host.require(HOME + "OplusTopLevelSettings")
    private val firstGroup = home.declares("updateFirstGroupCategory", UNIT)
    private val page by lazy { SettingsPage(host, home) }
    private val pages = WeakHashMap<Any, Placed?>()
    private val redraw = Runnable {
        pages.keys.toList().forEach { fragment ->
            host.bind("refresh Settings home") { render(fragment) }
        }
    }

    fun refresh() {
        main.removeCallbacks(redraw)
        main.post(redraw)
    }

    fun install() {
        // Observe even a disabled page so first enable works while Settings is in Recents.
        // Resolve preference classes and resources only when actually rendering an entry.
        val lifecycle = listOfNotNull(home.declares("onCreate", UNIT, Bundle::class.java),
            home.declares("onResume", UNIT) ?: home.declares("onStart", UNIT))
        check(lifecycle.isNotEmpty())
        lifecycle.forEach { method ->
            host.after(method) { call, _ -> call.thisObject?.let(::render) }
        }
        firstGroup?.let { method ->
            host.after(method) { call, _ ->
                val fragment = call.thisObject ?: return@after
                val group = pages[fragment]?.group?.get() ?: return@after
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

    private fun render(fragment: Any) {
        val options = host.prefs
        val position = options[Option.SettingsPosition]
        val style = options[Option.SettingsIcon]
        val addon = SettingsAddonHost.homeIntent(ENTRY_TITLE)
        val old = pages[fragment]
        if (old == null) pages[fragment] = null
        if (old == null && position == 0) return
        val screen = page.screen(fragment) ?: return
        if (old != null) {
            val group = old.group.get()
            if (old.position == position && old.style == style && old.addon == (addon != null) && group != null && page.contains(screen, group)) {
                page.spacing(screen, group)
                return
            }
            page.remove(old)
            pages[fragment] = null
            if (firstGroup != null) host.bind("restore Settings spacing") { firstGroup.invoke(fragment) }
            else page.spacing(screen, null)
        }
        if (position == 0) return
        val placed = page.insert(screen, position, style, addon) ?: return
        pages[fragment] = placed
        page.spacing(screen, placed.group.get())
        if (addon != null) page.context(screen)?.let(SettingsAddonHost::prefetch)
    }
}

/** Use the Settings APK's Preference types and overloads, never the module's AndroidX classes. */
private class SettingsPage(host: AppHost, home: Class<*>) {
    private val screenOf = checkNotNull(home.method("getPreferenceScreen"))
    private val preference = host.require("androidx.preference.Preference")
    private val group = host.require("androidx.preference.PreferenceGroup")
    private val category = host.require(HOME + "HomepageTopCategory")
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
    private val entry = SettingsEntryRow(host)

    fun context(screen: Any) = context.invoke(screen) as? Context
    fun screen(fragment: Any): Any? = screenOf.invoke(fragment)
    fun contains(screen: Any, section: Any) = find.invoke(screen, ENTRY) === section
    private fun orderOf(item: Any) = order.invoke(item) as Int
    private fun network(screen: Any): Any? {
        find.invoke(screen, NETWORK)?.let { return it }
        val anchor = find.invoke(screen, "airplane_mode") ?: find.invoke(screen, "wifi_settings") ?: return null
        return parent.invoke(anchor)
    }

    fun insert(screen: Any, position: Int, style: Int, addon: Intent?): Placed? {
        if (find.invoke(screen, ENTRY) != null) return null
        val connection = network(screen) ?: return null
        val root = parent.invoke(connection) ?: return null
        val siblings = List(count.invoke(root) as Int) { checkNotNull(child.invoke(root, it)) }
        val orders = siblings.associateWith(::orderOf)
        val groups = siblings.filter { group.isInstance(it) && visible.invoke(it) == true }
        val footer = find.invoke(screen, "empty_preference_key")?.let(orders::get)
        val slot = settingsSlot(position, orders.getValue(connection), groups.map(orders::getValue),
            footer, orders.values.toSet()) ?: return null
        val moves = orders.mapNotNull { (item, n) ->
            if (n in slot.order until slot.shiftUntil) Move(item, n) else null
        }
        val themed = context.invoke(screen) as Context
        val row = entry.create(themed, style, addon)
        val section = create.newInstance(themed, null)
        setKey.invoke(section, ENTRY)
        persistent.invoke(section, false)
        setOrder.invoke(section, slot.order)
        margin?.invoke(section, 2)
        val placed = Placed(section, position, style, addon != null, moves)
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
        val groups = listOfNotNull(find.invoke(screen, ACCOUNT), section, network(screen))
            .filter { category.isInstance(it) }
        val message = find.invoke(screen, "color_message_preference")
        val top = if (message != null && visible.invoke(message) == true) null
            else groups.filter { visible.invoke(it) == true }.minByOrNull(::orderOf)
        groups.forEach { setFirst.invoke(it, it === top) }
    }
}
