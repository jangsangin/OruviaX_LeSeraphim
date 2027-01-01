package com.mi.oruviax.scopes

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.slot

private const val LAB_GROUP = "oruviax_realme_lab_features"
private const val DUAL = REALME + "doubleears.controller.DoubleEarPageJumpController"
private const val DC = REALME + "feature.display.controller.DcDimmingModePreferenceController"

internal fun AppHost.installRealmeLab() {
    val page = RealmePage(this, LAB + "LaboratorySettingsFragment")
    val blocked = type(REALME + "custom.SettingsCustomUtils")
        ?.declares("isWellBeingDisableTimeChange", BOOL, Context::class.java)
    fun available(context: Context) = enabled(Option.Laboratory) && realmePrimaryUser() &&
        (blocked == null || blocked.invoke(null, context) == false)
    bind("native laboratory home entry") {
        val controller = require(SETTINGS_HOME + "TopLevelLaboratoryPreferenceController")
        val context = controller.slot("mContext")
        val status = checkNotNull(controller.declares("getAvailabilityStatus", INT))
        guarded(status, Option.Laboratory) { call ->
            val ctx = context.get(call.thisObject) as? Context
            if (ctx != null && available(ctx)) 0 else call.proceed()
        }
        controller.declares("getAvailabilitySupport", BOOL, Context::class.java)?.let {
            guarded(it, Option.Laboratory) { call ->
                val ctx = call.getArg(0) as? Context
                if (ctx != null && available(ctx)) true else call.proceed()
            }
            deoptimize(it)
        }
        val observer = controller.field("mWellBeingObserver")
        if (observer != null) controller.declares("onDestroy", UNIT)?.let {
            after(it) { call, _ ->
                val ctx = context.get(call.thisObject) as? Context ?: return@after
                // The OEM unregisters only if the page is still available during teardown.
                if (status.invoke(call.thisObject) != 0) {
                    val subscription = observer.get(call.thisObject) as? ContentObserver ?: return@after
                    ctx.contentResolver.unregisterContentObserver(subscription)
                }
            }
        }
        deoptimize(status)
        deopt(controller.name, "onCreate", "onDestroy", "displayPreference")
        val home = RealmePage(this, SETTINGS_HOME + "OplusTopLevelSettings")
        home.observe(Option.Laboratory) { owner, screen -> home.update(owner, screen, controller) }
    }
    for ((option, type) in listOf(Option.DcDimming to DC, Option.DualMusic to DUAL)) {
        bindFeature("laboratory " + option.name, option) {
            val status = exact(type, "getAvailabilityStatus", INT)
            guarded(status, option) { if (realmePrimaryUser()) 0 else it.proceed() }
            deoptimize(status)
        }
    }
    val rows = LabRows(page)
    val context = page.pref.getMethod("getContext")
    val checkDc = page.fragment.method("checkRmDC")
    val dual = type(DUAL)
    page.observe(Option.Laboratory, *labChildren.toTypedArray()) { owner, screen ->
        val ctx = context.invoke(screen) as Context
        val active = available(ctx)
        checkDc?.invoke(owner)
        rows.refresh(screen, ctx, active)
        if (dual != null) page.update(owner, screen, dual)
    }
}

/** Some builds ship a completely empty laboratory_settings.xml. Add only missing rows,
 * in one module-owned group. Never replace a native category. */
private class LabRows(private val page: RealmePage) {
    private val host = page.host
    private val category = host.require(REALME + "widget.preference.SettingsPreferenceCategory")
        .getConstructor(Context::class.java)
    private val jump = host.require(REALME + "widget.preference.SettingsSimpleJumpPreference")
        .getConstructor(Context::class.java)
    private val count = page.group.getMethod("getPreferenceCount")
    private val setKey = page.pref.getMethod("setKey", TEXT)
    private val setOrder = page.pref.getMethod("setOrder", INT)
    private val setPersistent = page.pref.getMethod("setPersistent", BOOL)
    private val setTitle = page.pref.getMethod("setTitle", CharSequence::class.java)
    private val setFragment = page.pref.getMethod("setFragment", TEXT)
    private val setIntent = page.pref.getMethod("setIntent", Intent::class.java)

    private fun insert(parent: Any, row: Any, key: String, position: Int): Any {
        setKey.invoke(row, key)
        setPersistent.invoke(row, false)
        setOrder.invoke(row, position)
        check(page.add.invoke(parent, row) == true)
        return row
    }

    fun refresh(screen: Any, context: Context, active: Boolean) {
        var group = page.row(screen, LAB_GROUP)
        if (!active) {
            group?.let { page.remove.invoke(screen, it) }
            return
        }
        realmeLabEntries.forEachIndexed { index, entry ->
            host.bind("laboratory " + entry.key) {
                val own = group?.let { page.row(it, entry.key) }
                val selected = host.enabled(entry.option)
                if (own == null) {
                    val native = page.row(screen, entry.key)
                    if (native != null) {
                        if (selected && entry.option == Option.DcDimming) page.visible.invoke(native, true)
                        return@bind
                    }
                }
                val launch = if (selected) entry.app?.let(context::labIntent) else null
                val target = selected && (launch != null || entry.fragment?.let(host::type) != null)
                val id = if (target) context.resources.getIdentifier(entry.title, "string", Hosts.Settings) else 0
                if (id == 0) {
                    if (own != null) page.remove.invoke(group, own)
                    return@bind
                }
                val row = own ?: jump.newInstance(context)
                setTitle.invoke(row, context.getString(id))
                entry.fragment?.let { setFragment.invoke(row, it) }
                launch?.let { setIntent.invoke(row, it) }
                if (own == null) {
                    val parent = group ?: insert(screen, category.newInstance(context), LAB_GROUP, 0).also { group = it }
                    insert(parent, row, entry.key, index)
                }
                page.visible.invoke(row, true)
            }
        }
        group?.let { if (count.invoke(it) == 0) page.remove.invoke(screen, it) }
    }
}
