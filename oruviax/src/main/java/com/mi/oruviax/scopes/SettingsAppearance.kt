package com.mi.oruviax.scopes

import android.os.Handler
import android.os.Looper
import android.view.View
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.slot
import java.lang.reflect.Field
import java.util.WeakHashMap

internal val accountRows = setOf("member_sign", "usercenter_preference", "usercenter_guide")

internal fun hideSettingsRow(key: String?, account: Boolean, guide: Boolean) =
    (account && key in accountRows) || (guide && key == "usercenter_guide")

internal fun settingsUpdateMessage(owner: String?, target: String?, path: String?): Boolean {
    fun ota(pkg: String?) = pkg == "com.oplus.ota" || pkg == "com.coloros.ota"
    return ota(owner) || ota(target) || path == "ota_settings"
}

// A replacement published by the host during its own update takes precedence.
internal inline fun <R> Field.showMessages(owner: Any, original: List<*>, visible: List<*>, display: () -> R): R {
    if (visible.size == original.size) return display()
    set(owner, visible)
    return try { display() } finally {
        if (get(owner) === visible) set(owner, original)
    }
}

/** Shares the existing entry's fragment callbacks. All view work runs on the host UI thread. */
internal class SettingsAppearance(
    private val host: AppHost,
    private val home: Class<*>,
    private val redraw: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var rows: AccountRows? = null
    private var cards: SettingsCardSizer? = null
    private var messages: HomeMessages? = null
    private val view by lazy { home.method("getView") }

    fun install() {
        // Keep just the attachment observer active so first enable also reaches an open subpage.
        host.bindFeature("Settings titles", Option.CollapseTitle, Option.LockTitle) {
            SettingsTitles(host).install()
        }
        installEnabled()
        host.onConfigChange { previous, next ->
            fun changed(vararg options: Option) = options.any { previous[it] != next[it] }
            val account = changed(Option.HideAccount, Option.HideSafetyGuide)
            val reminders = changed(Option.HideUpdateReminder)
            val size = changed(Option.ResizeAccount, Option.AccountPercent)
            if (account || reminders || size) main.post {
                synchronized(host) { installEnabled() }
                redraw()
                if (size) cards?.refresh()
                // The queued redraw first picks up any controllers from already open pages.
                if (reminders) main.post { messages?.refresh() }
            }
        }
    }

    private fun installEnabled() {
        host.group("Settings account rows", Option.HideAccount, Option.HideSafetyGuide) {
            rows = AccountRows(host, home, redraw).also { it.install() }
        }
        host.group("Settings update reminder", Option.HideUpdateReminder) {
            messages = HomeMessages(host, home).also { it.install() }
        }
        host.group("Settings account card", Option.ResizeAccount) {
            cards = SettingsCardSizer(host).also { it.install() }
        }
    }

    fun reconcile(fragment: Any): Boolean {
        val account = rows ?: return false
        var spacing = false
        host.bind("Settings account visibility") { spacing = account.render(fragment) }
        return spacing
    }

    fun render(fragment: Any): Boolean {
        messages?.let { host.bind("Settings message owner") { it.track(fragment) } }
        cards?.let { sizer ->
            if (host.enabled(Option.ResizeAccount)) host.bind("Settings account view") {
                (view?.invoke(fragment) as? View)?.let(sizer::track)
            }
        }
        return reconcile(fragment)
    }
}

private class AccountRows(
    private val host: AppHost,
    home: Class<*>,
    private val redraw: () -> Unit,
) {
    private val pref = host.require("androidx.preference.Preference")
    private val group = host.require("androidx.preference.PreferenceGroup")
    private val screen = checkNotNull(home.method("getPreferenceScreen"))
    private val find = group.getMethod("findPreference", CharSequence::class.java)
    private val count = group.getMethod("getPreferenceCount")
    private val child = group.getMethod("getPreference", INT)
    private val key = pref.getMethod("getKey")
    private val visible = pref.getMethod("isVisible")
    private val setter = pref.getMethod("setVisible", BOOL)
    private val native = WeakHashMap<Any, Boolean>()
    private val siblings = WeakHashMap<Any, Boolean>()
    private val writing = ThreadLocal<Any>()

    fun install() {
        host.around(setter) { call ->
            val row = call.thisObject
            if (row == null || writing.get() === row || Looper.myLooper() !== Looper.getMainLooper()) {
                return@around call.proceed()
            }
            val request = call.getArg(0) as Boolean
            if (!native.containsKey(row)) {
                if (host.enabled(Option.HideAccount) && siblings.containsKey(row) && visible.invoke(row) != request) redraw()
                return@around call.proceed()
            }
            native[row] = request
            if (request && hidden(row)) call.proceed(arrayOf(false)) else call.proceed()
        }
        host.deopt("com.android.settingslib.core.AbstractPreferenceController", "displayPreference", "updateState")
        host.deopt(SETTINGS_HOME + "user.UserCenterSafeGuideController", "displayPreference", "updateState", "onResume")
    }

    private fun hidden(row: Any): Boolean {
        val id = key.invoke(row) as? String
        val account = host.enabled(Option.HideAccount)
        if (id != SETTINGS_ACCOUNT) return hideSettingsRow(id, account, host.enabled(Option.HideSafetyGuide))
        if (!account || !group.isInstance(row)) return false
        var other = false
        repeat(count.invoke(row) as Int) { index ->
            val item = child.invoke(row, index) ?: return@repeat
            if ((key.invoke(item) as? String) !in accountRows) {
                siblings[item] = true
                if (visible.invoke(item) == true) other = true
            }
        }
        return !other
    }

    fun render(fragment: Any): Boolean {
        val root = screen.invoke(fragment) ?: return false
        fun apply(id: String): Boolean {
            val row = find.invoke(root, id) ?: return false
            val current = visible.invoke(row) == true
            val original = native.getOrPut(row) { current }
            val desired = original && !hidden(row)
            if (current == desired) return false
            writing.during(row) { setter.invoke(row, desired) }
            return true
        }
        accountRows.forEach { apply(it) }
        return apply(SETTINGS_ACCOUNT) || host.enabled(Option.HideAccount)
    }
}

private class HomeMessages(private val host: AppHost, home: Class<*>) {
    private val prefix = SETTINGS_HOME + "messageentry."
    private val type = host.require(prefix + "MessageEntryController")
    private val ownerField = home.field("mMessageEntryController")
    private val entries = type.slot("mMessageEntries")
    private val update = checkNotNull(type.declares("updateMessageEntry", UNIT))
    private val controllers = WeakHashMap<Any, Boolean>()

    fun install() {
        check(entries.type.isAssignableFrom(ArrayList::class.java))
        host.around(update) { call ->
            val owner = call.thisObject ?: return@around call.proceed()
            controllers[owner] = true
            val original = liveList(owner) ?: return@around call.proceed()
            entries.showMessages(owner, original, original.filterNot(::isUpdate)) { call.proceed() }
        }
        type.declares("isMessageEntriesEmpty", BOOL)?.let { empty ->
            host.around(empty) { call ->
                val list = call.thisObject?.let(::liveList)
                if (list != null && list.isNotEmpty() && list.all(::isUpdate)) true else call.proceed()
            }
        }
        host.deopt(prefix + "g", "run")
        host.deopt(type.name, "refreshUI", "onResume")
        type.declares("e", UNIT, type)?.let(host::deoptimize)
        host.deopt(SETTINGS_HOME + "OplusTopLevelSettings", "updateFirstGroupCategory")
    }

    private fun liveList(owner: Any): List<*>? =
        if (host.enabled(Option.HideUpdateReminder)) entries.get(owner) as? List<*> else null

    private fun isUpdate(item: Any?): Boolean {
        if (item == null) return false
        fun text(name: String) = item.javaClass.field(name)?.get(item) as? String
        return runCatching {
            settingsUpdateMessage(text("packageName"), text("targetPackageName"), text("entrancePath"))
        }.getOrDefault(false)
    }

    fun track(fragment: Any) {
        ownerField?.get(fragment)?.takeIf(type::isInstance)?.let { controllers[it] = true }
    }

    fun refresh() {
        controllers.keys.toList().forEach { owner ->
            host.bind("Settings message redrawing") { update.invoke(owner) }
        }
    }
}
