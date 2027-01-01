package com.mi.oruviax.scopes

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.methodsNamed
import java.lang.ref.WeakReference
import java.util.WeakHashMap

internal fun AppHost.settingsAbout() {
    group("About device layout", Option.AboutLayout) { AboutPage(this).install() }
    group("About device artwork", Option.AboutLayout, Option.OtaArtwork, Option.HideOtaInfo) {
        AboutOtaCard(this).install()
    }
}

internal val aboutHardwareOrder = mapOf(
    "cpu_info" to 350, "battery_and_charge_info" to 360, "ram_info" to 370,
    "camera_info" to 380, "processor_detail" to 390, "tidal_architecture" to 400,
    "game_architecture" to 401, "security_chip_info" to 410, "charge_info" to 420,
    "screen_physics_size" to 430, "device_market_name_header" to 440,
)

private const val DEVICE_INFO = "com.oplus.settings.feature.deviceinfo."
private const val CARD_LIST = "com.coui.appcompat.cardlist."

// The grid can query earlier positions repeatedly for a single scroll frame. Resolve
// the adapter method once, and compare live items so a newly visible row cannot shift the pair.
internal class AboutGrid {
    private var name: WeakReference<Any>? = null
    private var storage: WeakReference<Any>? = null
    private var adapter: WeakReference<Any>? = null
    private var itemAt: ((Any, Int) -> Any?)? = null
    val paired get() = name?.get() != null && storage?.get() != null

    fun pair(first: Any, second: Any) {
        name = WeakReference(first)
        storage = WeakReference(second)
    }

    fun bind(owner: Any, read: (Any, Int) -> Any?) {
        adapter = WeakReference(owner)
        itemAt = read
    }

    fun halfWidth(index: Int): Boolean {
        if (index < 0) return false
        val first = name?.get() ?: return false
        val second = storage?.get() ?: return false
        val owner = adapter?.get() ?: return false
        val item = runCatching { itemAt?.invoke(owner, index) }.getOrNull() ?: return false
        return item === first || item === second
    }
}

// Work with host AndroidX classes. The Settings app and module use separate loaders.
private class AboutPage(private val host: AppHost) {
    private val fragment = host.require(DEVICE_INFO + "aboutphone.DeviceInfoFragment")
    private val pref = host.require("androidx.preference.Preference")
    private val group = host.require("androidx.preference.PreferenceGroup")
    private val screenOf = checkNotNull(fragment.method("getPreferenceScreen"))
    private val keyOf = pref.getMethod("getKey")
    private val parentOf = pref.getMethod("getParent")
    private val setOrder = pref.getMethod("setOrder", INT)
    private val setVisible = pref.getMethod("setVisible", BOOL)
    private val title = pref.getMethod("getTitle")
    private val find = group.getMethod("findPreference", CharSequence::class.java)
    private val count = group.getMethod("getPreferenceCount")
    private val add = group.getMethod("addPreference", pref)
    private val remove = group.getMethod("removePreference", pref)
    private val pages = WeakHashMap<Any, AboutGrid>()
    private val lookupPages = WeakHashMap<Any, AboutGrid>()
    private val adapters = WeakHashMap<Any, AboutGrid>()
    private val active get() = host.enabled(Option.AboutLayout)

    fun install() {
        val create = checkNotNull(fragment.declares("onCreate", UNIT, Bundle::class.java))
        host.after(create) { call, _ ->
            val page = call.thisObject ?: return@after
            if (!active) return@after
            val screen = screenOf.invoke(page) ?: return@after
            pairCards(screen, pages.getOrPut(page, ::AboutGrid))
            arrangeHardware(screen)
        }
        fragment.methodsNamed("onCreateLayoutManager").filter { it.parameterCount == 0 }.forEach { factory ->
            host.after(factory) { call, manager ->
                val page = call.thisObject ?: return@after
                if (!active || manager == null) return@after
                val lookup = manager.javaClass.method("getSpanSizeLookup")?.invoke(manager) ?: return@after
                val span = lookup.javaClass.method("getSpanSize", INT) ?: return@after
                lookupPages[lookup] = pages.getOrPut(page, ::AboutGrid)
                host.around(span) { chain ->
                    val grid = lookupPages[chain.thisObject]
                    if (active && grid != null && grid.halfWidth(chain.getArg(0) as Int)) 1 else chain.proceed()
                }
                // GridLayoutManager invalidates its own index caches on adapter changes.
                for (setter in listOf("setSpanIndexCacheEnabled", "setSpanGroupIndexCacheEnabled")) {
                    lookup.javaClass.method(setter, BOOL)?.invoke(lookup, true)
                }
            }
        }
        fragment.methodsNamed("onCreateAdapter").filter { it.parameterCount == 1 }.forEach { factory ->
            host.after(factory) { call, adapter ->
                val page = call.thisObject ?: return@after
                if (adapter != null && active) {
                    val grid = pages.getOrPut(page, ::AboutGrid)
                    val getItem = adapter.javaClass.method("getItem", INT) ?: return@after
                    grid.bind(adapter) { owner, index -> getItem.invoke(owner, index) }
                    adapters[adapter] = grid
                    bindAdapter(adapter.javaClass, getItem)
                }
            }
        }
        host.type("com.coui.appcompat.preference.COUIPreferenceItemDecoration")
            ?.methodsNamed("shouldDrawDivider")?.filter {
                it.returnType == BOOL && it.parameterCount == 2 && it.parameterTypes[1] == INT &&
                    ViewGroup::class.java.isAssignableFrom(it.parameterTypes[0])
            }?.forEach { divider ->
                host.around(divider) { call ->
                    val list = call.getArg(0) as? ViewGroup
                    val row = list?.getChildAt(call.getArg(1) as Int)
                    if (active && row?.getTag(ABOUT_STATE) is AboutHardwareState) false else call.proceed()
                }
            }
    }

    private fun move(item: Any, to: Any): Boolean {
        val from = parentOf.invoke(item) ?: return false
        if (from === to) return true
        if (remove.invoke(from, item) != true) return false
        if (runCatching { add.invoke(to, item) == true }.getOrDefault(false)) return true
        add.invoke(from, item)
        return false
    }

    private fun pairCards(screen: Any, grid: AboutGrid) {
        val category = find.invoke(screen, "about_device_name_storage_category") ?: return
        val name = find.invoke(screen, "device_name") ?: return
        val storage = find.invoke(screen, "device_storage") ?: return
        // Never leave a lone half-width cell when an OEM moved or removed one of the rows.
        val from = parentOf.invoke(name) ?: return
        if (!move(name, screen)) return
        if (!move(storage, screen)) {
            move(name, from)
            return
        }
        setOrder.invoke(name, 200)
        setOrder.invoke(storage, 300)
        if (count.invoke(category) == 0) setVisible.invoke(category, false)
        grid.pair(name, storage)
    }

    private fun arrangeHardware(screen: Any) {
        val camera = find.invoke(screen, "camera_info") ?: return
        val section = parentOf.invoke(camera)?.takeUnless { it === screen } ?: return
        for ((key, order) in aboutHardwareOrder) {
            host.bind("About device $key") {
                val item = find.invoke(screen, key) ?: return@bind
                val previous = parentOf.invoke(item) ?: return@bind
                if (!move(item, section)) return@bind
                setOrder.invoke(item, order)
                if (previous !== section && previous !== screen && count.invoke(previous) == 0)
                    setVisible.invoke(previous, false)
            }
        }
        setOrder.invoke(section, 400)
        val context = pref.getMethod("getContext").invoke(camera) as? Context ?: return
        if (context.resources.modernAboutLayout())
            section.javaClass.method("setCustomTopMarginPx", INT)?.invoke(section, 0)
        if (find.invoke(screen, "charge_info") != null) return
        val charge = host.type(DEVICE_INFO + "DeviceChargeInfoItemPreference") ?: return
        val id = context.resources.getIdentifier("device_charging", "string", Hosts.Settings)
        if (id == 0) return
        val entry = charge.getConstructor(Context::class.java).newInstance(context)
        pref.getMethod("setKey", TEXT).invoke(entry, "charge_info")
        pref.getMethod("setTitle", CharSequence::class.java).invoke(entry, context.getString(id))
        pref.getMethod("setSelectable", BOOL).invoke(entry, false)
        setOrder.invoke(entry, aboutHardwareOrder.getValue("charge_info"))
        add.invoke(section, entry)
    }

    // Hook the actual adapter instance's implementation after the OEM has populated
    // its text and artwork. Never apply the layout to a different preference screen.
    private fun bindAdapter(type: Class<*>, getItem: java.lang.reflect.Method) {
        val bind = generateSequence(type) { it.superclass }.mapNotNull { owner ->
            owner.methodsNamed("onBindViewHolder").firstOrNull {
                it.parameterCount == 2 && it.parameterTypes[1] == INT && it.returnType == UNIT
            }
        }.firstOrNull() ?: return
        val itemView = bind.parameterTypes[0].field("itemView") ?: return
        if (host.installed(bind)) return
        val position = host.type(CARD_LIST + "COUICardListHelper")?.method("getPositionInGroup", pref)
        val card = host.type(CARD_LIST + "COUICardListSelectedItemLayout")
        host.around(bind) { call ->
            val grid = adapters[call.thisObject] ?: return@around call.proceed()
            val holder = call.getArg(0) ?: return@around call.proceed()
            val row = itemView.get(holder) as? LinearLayout ?: return@around call.proceed()
            val prior = row.getTag(ABOUT_STATE) as? AboutRowState
            if (prior != null) host.bind("About device restore") {
                row.setTag(ABOUT_STATE, null)
                prior.restore()
            }
            val result = call.proceed()
            if (active && card?.isInstance(row) == true && row.getTag(ABOUT_STATE) == null) {
                host.bind("About device row") {
                    val item = getItem.invoke(call.thisObject, call.getArg(1)) ?: return@bind
                    val key = keyOf.invoke(item) as? String ?: return@bind
                    when (key) {
                        "device_name", "device_storage" -> if (grid.paired)
                            row.bindAboutSquare(key == "device_name")
                        in aboutHardwareOrder -> {
                            val slot = (position?.invoke(null, item) as? Int)?.takeIf { it in 1..4 } ?: 4
                            row.bindAboutHardware(holder, item, key, title.invoke(item) as? CharSequence, slot)
                        }
                    }
                }
            }
            result
        }
    }
}
