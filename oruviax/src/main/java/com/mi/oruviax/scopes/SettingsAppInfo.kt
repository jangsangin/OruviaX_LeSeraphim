package com.mi.oruviax.scopes

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.view.View
import com.mi.oruviax.launcher.icons.method
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

private const val DETAILS = "com.android.settings.applications.appinfo.AppInfoDashboardFragment"
private const val GROUP = "oruviax_details_information"

internal fun AppHost.settingsAppInfo() {
    group("Settings app details", Option.AppInformation) { SettingsAppDetails(this).install() }
    settingsOpenButton()
}

internal fun settingsVersion(name: String?, code: Long, unknown: String): String {
    val title = name?.trim().orEmpty()
    return when {
        code < 0 -> title.ifEmpty { unknown }
        title.isEmpty() -> code.toString()
        else -> "$title ($code)"
    }
}

internal fun settingsInstaller(pkg: String?, label: String?, unknown: String): String {
    val name = pkg?.trim()?.takeIf(String::isNotEmpty) ?: return unknown
    val title = label?.trim().orEmpty()
    return if (title.isEmpty() || title == name) name else "$title\n$name"
}

// A later resume can refer to a different profile, even with the same package name.
internal class SettingsInfoSelection {
    private var selected: Pair<String, Int>? = null
    var revision = 0L
        private set

    fun select(pkg: String, uid: Int): Boolean {
        val previous = selected
        selected = pkg to uid
        revision++
        return selected != previous
    }

    fun clear() {
        selected = null
        revision++
    }
}

/** A LayoutPreference owns the entire panel. It never installs handlers on shared, recycled
 * preference holders, so other rows cannot inherit a stale copy action after a scroll. */
private class SettingsAppDetails(private val host: AppHost) {
    private class Placement(val group: Any, val shifted: Map<Any, Int>, val panel: SettingsAppInfoPanel) {
        val selection = SettingsInfoSelection()
    }

    private val pages = WeakHashMap<Any, WeakReference<Placement>?>()
    private val main = Handler(Looper.getMainLooper())
    // Keep the fragment callbacks ready for direct launches, but defer the panel and its
    // installer lookup until an app details screen actually needs them.
    private val readers by lazy {
        ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS, LinkedBlockingQueue()) { job: Runnable ->
            Thread(job, "OruviaX-Installer")
        }
    }
    private val store by lazy {
        host.type("com.android.settings.applications.AppStoreUtil")
            ?.method("getInstallerPackageName", Context::class.java, TEXT)
    }
    private val fragment = host.require(DETAILS)
    private val screenOf = checkNotNull(fragment.method("getPreferenceScreen"))
    private val infoOf = checkNotNull(fragment.method("getPackageInfo"))
    private val pref = host.require("androidx.preference.Preference")
    private val group = host.require("androidx.preference.PreferenceGroup")
    private val category by lazy {
        (host.type("com.oplus.settings.widget.preference.SettingsPreferenceCategory")
            ?: host.require("androidx.preference.PreferenceCategory")).getConstructor(Context::class.java)
    }
    private val layout by lazy {
        host.require("com.android.settingslib.widget.LayoutPreference")
            .getConstructor(Context::class.java, View::class.java)
    }
    private val parent = pref.getMethod("getParent")
    private val context = pref.getMethod("getContext")
    private val order = pref.getMethod("getOrder")
    private val setOrder = pref.getMethod("setOrder", INT)
    private val setKey = pref.getMethod("setKey", TEXT)
    private val persist = pref.getMethod("setPersistent", BOOL)
    private val selectable = pref.getMethod("setSelectable", BOOL)
    private val find = group.getMethod("findPreference", CharSequence::class.java)
    private val count = group.getMethod("getPreferenceCount")
    private val child = group.getMethod("getPreference", INT)
    private val add = group.getMethod("addPreference", pref)
    private val remove = group.getMethod("removePreference", pref)

    fun install() {
        val lifecycle = listOfNotNull(fragment.declares("onCreatePreferences", UNIT, Bundle::class.java, TEXT),
            fragment.declares("onResume", UNIT) ?: fragment.declares("onStart", UNIT))
        check(lifecycle.isNotEmpty())
        lifecycle.forEach { method -> host.after(method) { call, _ -> call.thisObject?.let(::sync) } }
        fragment.declares("onDestroy", UNIT)?.let { destroy ->
            host.around(destroy) { call ->
                host.bind("Remove app details") { pages.remove(call.thisObject)?.get()?.let(::detach) }
                call.proceed()
            }
        }
        host.onOptionChange(Option.AppInformation) {
            main.post { pages.keys.toList().forEach { page -> host.bind("Refresh app details") { sync(page) } } }
        }
    }

    private fun sync(page: Any) {
        val previous = pages[page]?.get()
        if (previous == null) pages[page] = null
        val screen = screenOf.invoke(page)
        val active = host.enabled(Option.AppInformation) && screen != null
        val current = previous?.takeIf { active && parent.invoke(it.group) === screen }
        if (previous != null && current == null) {
            pages[page] = null
            detach(previous)
        }
        if (!active) return
        val info = infoOf.invoke(page) as? PackageInfo
        val app = info?.applicationInfo
        val pkg = info?.packageName?.takeIf(String::isNotBlank)
        if (info == null || app == null || pkg == null) {
            pages[page] = null
            current?.let(::detach)
            return
        }
        val ctx = context.invoke(screen) as? Context ?: return
        val item = current ?: insert(ctx, screen) ?: return
        val target = WeakReference(item)
        pages[page] = target
        val uid = app.uid
        val changed = item.selection.select(pkg, uid)
        item.panel.bind(info, app, changed)
        val revision = item.selection.revision
        val application = ctx.applicationContext ?: return
        readers.execute {
            // Only capture application context, immutable identifiers and a weak reference.
            val source = runCatching { installer(application, pkg, uid) }.getOrNull()
            main.post {
                val card = target.get() ?: return@post
                if (card.selection.revision == revision && host.enabled(Option.AppInformation)) {
                    host.bind("App installer") {
                        if (parent.invoke(card.group) != null) card.panel.setInstaller(source)
                    }
                }
            }
        }
    }

    private fun installer(app: Context, pkg: String, uid: Int): Pair<String, String?>? {
        val user = UserHandle.getUserHandleForUid(uid)
        val ctx = if (user == Process.myUserHandle()) app else {
            val asUser = Context::class.java.getMethod("createContextAsUser", UserHandle::class.java, INT)
            asUser.invoke(app, user, 0) as? Context ?: return null
        }
        val pm = ctx.packageManager
        val name = runCatching { store?.invoke(null, ctx, pkg) as? String }.getOrNull()?.takeIf(String::isNotBlank)
            ?: pm.getInstallSourceInfo(pkg).installingPackageName ?: return null
        val label = runCatching {
            pm.getApplicationInfo(name, PackageManager.ApplicationInfoFlags.of(0)).loadLabel(pm).toString()
        }.getOrNull()
        return name to label
    }

    private fun insert(ctx: Context, screen: Any): Placement? {
        if (find.invoke(screen, GROUP) != null) return null
        var anchor = find.invoke(screen, "key_notification_manager") ?: find.invoke(screen, "notification_settings")
            ?: return null
        while (true) {
            val owner = parent.invoke(anchor) ?: return null
            if (owner === screen) break
            anchor = owner
        }
        val orders = List(count.invoke(screen) as Int) { checkNotNull(child.invoke(screen, it)) }
            .associateWith { order.invoke(it) as Int }
        val slot = settingsSlot(1, orders.getValue(anchor), emptyList(), null, orders.values.toSet()) ?: return null
        val shifted = orders.filterValues { it in slot.order until slot.shiftUntil }
        val section = category.newInstance(ctx)
        setKey.invoke(section, GROUP)
        setOrder.invoke(section, slot.order)
        persist.invoke(section, false)
        val panel = SettingsAppInfoPanel(ctx, host)
        val row = layout.newInstance(ctx, panel.view)
        setOrder.invoke(row, -1)
        persist.invoke(row, false)
        selectable.invoke(row, false)
        val placement = Placement(section, shifted, panel)
        // Keep placement state alive only as long as the host owns this view.
        panel.view.tag = placement
        try {
            shifted.forEach { (item, n) -> setOrder.invoke(item, n + 1) }
            check(add.invoke(screen, section) == true)
            panel.models.forEach { model -> check(add.invoke(section, model) == true) }
            check(add.invoke(section, row) == true)
            return placement
        } catch (failure: Throwable) {
            runCatching { detach(placement) }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    private fun detach(item: Placement) {
        item.selection.clear()
        item.panel.view.tag = null
        host.bind("Release app details") { item.panel.release() }
        try {
            parent.invoke(item.group)?.let { remove.invoke(it, item.group) }
        } finally {
            item.shifted.forEach { (pref, n) ->
                if (order.invoke(pref) == n + 1) setOrder.invoke(pref, n)
            }
        }
    }
}
