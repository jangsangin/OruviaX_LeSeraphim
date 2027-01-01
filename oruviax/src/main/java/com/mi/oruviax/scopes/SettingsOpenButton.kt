package com.mi.oruviax.scopes

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.view.View
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.methodsNamed
import com.mi.oruviax.launcher.icons.slot

internal fun settingsCanOpen(
    packageName: String, target: String?, flags: Int, enabled: Boolean, archived: Boolean?
): Boolean = packageName == target && enabled && archived == false &&
    flags and ApplicationInfo.FLAG_INSTALLED != 0 && flags and ApplicationInfo.FLAG_SUSPENDED == 0

private class OpenButtonTarget(controller: Class<*>, dashboard: Class<*>) {
    private val launch = controller.slot("mAppLaunchIntent")
    private val fragment = controller.slot("mFragment")
    private val currentPackage = controller.slot("mPackageInfo")
    private val entry = dashboard.slot("mAppEntry")
    private val info = entry.type.slot("info")
    private val archived = ApplicationInfo::class.java.field("isArchived")

    // Settings can keep an old entry while switching profiles or restoring an app.
    // Check both the launch controller and the same entry the restore UI reads.
    fun matches(owner: Any?): Boolean = runCatching {
        val intent = launch.get(owner) as? Intent ?: return@runCatching false
        val target = intent.component?.packageName ?: intent.`package`
        val app = (currentPackage.get(owner) as? PackageInfo)?.applicationInfo ?: return@runCatching false
        val row = info.get(entry.get(fragment.get(owner))) as? ApplicationInfo ?: return@runCatching false
        app.uid == row.uid && app.canOpen(target) && row.canOpen(target)
    }.getOrDefault(false)

    private fun ApplicationInfo.canOpen(target: String?) =
        settingsCanOpen(packageName, target, flags, enabled, archived?.getBoolean(this))
}

internal fun AppHost.settingsOpenButton() {
    group("Settings open button", Option.AppOpen) {
        val feature = require("com.oplus.settings.feature.appmanager.AppInfoFeature")
        val controller = require("com.android.settings.applications.appinfo.AppButtonsPreferenceController")
        val target = OpenButtonTarget(controller, require("com.android.settings.applications.appinfo.AppInfoDashboardFragment"))
        val open = feature.slot("mOpenButton")
        val recover = feature.slot("mRecoverButton")
        val exp = feature.declares("isExpArchiveUiEnabled", BOOL)
        val predicate = exp ?: checkNotNull(feature.declares("isSupportArchingFeature", BOOL))
        val perform = feature.declares("performOpenButton", BOOL, Intent::class.java, controller)
        val renderers = if (exp != null && perform != null) listOf(perform) else {
            feature.methodsNamed("performOpenButton", "displayPreference", "refreshUi")
                .filter { controller in it.parameterTypes || it.name == "performOpenButton" }
        }
        val updates = feature.methodsNamed("updateAppArchiveAndRestoreButtonStatus")
            .filter { it.returnType == UNIT && (it.parameterCount == 0 || controller in it.parameterTypes) }
        check(renderers.isNotEmpty() && updates.isNotEmpty())

        val render = ThreadLocal<Any>()
        // Modern Settings also calls these checks from install progress and
        // force-stop callbacks. Only select the stock Open branch during rendering.
        guarded(predicate, Option.AppOpen) { call ->
            if (call.thisObject != null && render.get() === call.thisObject) false else call.proceed()
        }
        val updating = ThreadLocal<Any>()
        // Legacy versions pass only an intent or no arguments. Keep the owner
        // for that synchronous binding only, never across screens or profiles.
        if ((renderers + updates).any { controller !in it.parameterTypes }) {
            controller.methodsNamed("updateOpenButton", "refreshUi", "refreshArchiveAndRestoreButton").forEach { update ->
                guarded(update, Option.AppOpen) { call ->
                    updating.during(checkNotNull(call.thisObject)) { call.proceed() }
                }
            }
        }
        renderers.forEach { method ->
            val index = method.parameterTypes.indexOf(controller)
            val intent = method.parameterTypes.indexOf(Intent::class.java)
            guarded(method, Option.AppOpen) { call ->
                val owner = call.args.getOrNull(index) ?: updating.get()
                if ((intent >= 0 && call.getArg(intent) == null) || !target.matches(owner)) call.proceed()
                else render.during(checkNotNull(call.thisObject)) { call.proceed() }
            }
        }
        // Let Settings finish its binding cleanup first. An archive refresh can
        // also arrive independently from the normal refreshUi sequence.
        updates.forEach { method ->
            val index = method.parameterTypes.indexOf(controller)
            guarded(method, Option.AppOpen) { call ->
                val result = call.proceed()
                val button = open.get(call.thisObject) as? View
                if (button?.visibility == View.VISIBLE && button.isEnabled && button.hasOnClickListeners() &&
                    target.matches(call.args.getOrNull(index) ?: updating.get())) {
                    (recover.get(call.thisObject) as? View)?.visibility = View.GONE
                }
                result
            }
        }
        deopt(feature.name, "performOpenButton", "displayPreference", "refreshUi")
        deopt(controller.name, "refreshUi", "updateOpenButton", "refreshArchiveAndRestoreButton")
        deopt("com.oplus.settings.adaptor.AppButtonsPreferenceControllerAdaptor",
            "performOpenButton", "displayPreference", "refreshUi", "updateAppArchiveAndRestoreButton")
    }
}
