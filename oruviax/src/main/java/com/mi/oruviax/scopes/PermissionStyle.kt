package com.mi.oruviax.scopes

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Toolbar
import com.mi.oruviax.launcher.icons.methodsNamed
import java.lang.reflect.Executable
import java.lang.reflect.Method

private const val SETTINGS_UI = "com.oplus.settings."
private const val PERMISSION_UI = "com.android.permissioncontroller.permission.ui."
private const val OEM_UI = "com.oplusos.permissioncontroller.permission.ui."
private const val MANAGE = PERMISSION_UI + "ManagePermissionsActivity"

internal fun AppHost.permissionOptions() {
    when (name) {
        Hosts.Controller, Hosts.ControllerAlt -> {
            group("permission presentation", Option.PermissionPages, Option.PermissionNative) {
                controllerPresentation()
            }
            group("permission page toolbar", Option.PermissionToolbar) { permissionToolbar() }
        }
        Hosts.Settings -> {
            settingsPermissionLinks()
            settingsSpecialPermissionRisk()
        }
        Hosts.Permission -> permissionStartDialog()
    }
}

/** Scope edition queries to the immediate UI entry points. A nested call with a
 * different scope always restores the previous state, including on an exception. */
private class UiVisit(private val host: AppHost) {
    private val visit = ThreadLocal<Option>()
    fun active(): Boolean = visit.get()?.let(host::enabled) == true

    fun watch(owner: String, option: Option, vararg names: String): Int {
        val type = host.type(owner) ?: return 0
        val entries: List<Executable> = if (names.isEmpty()) type.declaredConstructors.toList()
            else type.methodsNamed(*names)
        for (entry in entries) {
            host.around(entry) { call -> visit.during(option) { call.proceed() } }
            host.bind("permission UI caller $entry") { host.api.deoptimize(entry) }
        }
        return entries.count { host.installed(it) }
    }

    fun branch(method: Method, value: Boolean) {
        host.around(method) { call ->
            val stock = call.proceed()
            if (active()) value else stock
        }
        check(host.installed(method))
    }
}

private fun AppHost.settingsPermissionLinks() {
    val pages = Option.PermissionPages
    group("settings permission list", pages) {
        val visit = UiVisit(this)
        check(visit.watch(SETTINGS_UI + "feature.privacy.AppPermissionJumpPreferenceController",
            pages, "displayPreference", "handleClick") > 0)
        visit.branch(exact(SETTINGS_UI + "utils.CustomizeFeatureUtils", "isExpVersion", BOOL), true)
    }
    group("settings permission details", pages) {
        // The dashboard caches its edition flag. Select the UI route on the tap itself,
        // leaving the retained app-info instance intact when the user turns this off.
        val getter = exact(SETTINGS_UI + "feature.appmanager.AppInfoFeature", "getIsAndroidFuction", BOOL)
        val adaptor = type(SETTINGS_UI + "adaptor.AppInfoDashboardFragmentAdaptor")
            ?.declares("getIsAndroidFuction", BOOL)
        val visit = UiVisit(this)
        val count = visit.watch(SETTINGS_UI + "feature.appmanager.details.controller.OplusAppPermissionPreferenceController",
            pages, "handlePreferenceTreeClick")
        if (count > 0) {
            visit.branch(getter, true)
            if (adaptor != null) visit.branch(adaptor, true)
        } else {
            // Older builds expose only the dedicated dashboard permission-route getter.
            constant(adaptor ?: getter, pages, true)
        }
    }
}

private fun AppHost.settingsSpecialPermissionRisk() {
    group("settings special permission risk confirm", Option.SkipSpecialRiskConfirm) {
        val helper = require(SETTINGS_UI + "applications.specialaccess.SpecialPermRiskConfirmHelper")
        val methods = helper.methodsNamed("show").filter { method ->
            method.returnType == BOOL && method.parameterTypes.any { Runnable::class.java.isAssignableFrom(it) }
        }
        check(methods.isNotEmpty())
        for (method in methods) {
            val actionIndex = method.parameterTypes.indexOfLast { Runnable::class.java.isAssignableFrom(it) }
            guarded(method, Option.SkipSpecialRiskConfirm) { call ->
                val confirm = call.getArg(actionIndex) as? Runnable ?: return@guarded call.proceed()
                confirm.run()
                true
            }
            deoptimize(method)
        }
        deopt(SETTINGS_UI + "adaptor.ManageExternalStorageDetailsAdaptor", "showRiskConfirmBottomSheet")
        deopt(SETTINGS_UI + "feature.accessibility.a11yservice.ui.OplusUseServicePreference", "showEnableRiskConfirmPanel")
        deopt(SETTINGS_UI + "feature.accessibility.a11yservice.ui.OplusA11yServiceShortcutPreference", "showEnableRiskConfirmPanel")
    }
}

private fun AppHost.controllerPresentation() {
    val branch = exact("ka.a", "f", BOOL)
    val visit = UiVisit(this)
    val pages = Option.PermissionPages
    val prompts = Option.PermissionNative
    var count = 0
    for (owner in listOf(MANAGE, OEM_UI + "ManagePermissionsActivityTrampoline",
        PERMISSION_UI + "ReviewOngoingUsageActivity", OEM_UI + "handheld.AppPermissionFragment")) {
        count += visit.watch(owner, pages, "onCreate")
    }
    count += visit.watch(PERMISSION_UI + "model.AppPermissionViewModel", pages)
    for (owner in listOf(OEM_UI + "OplusBaseGrantPermissionsActivity", PERMISSION_UI + "ReviewPermissionsActivity",
        PERMISSION_UI + "v37.RequestLocationButtonPermissionsActivity")) {
        count += visit.watch(owner, prompts, "onCreate")
    }
    for (type in listOf("handheld.GrantPermissionsViewHandlerImpl", "model.GrantPermissionsViewModel",
        "model.ReviewPermissionsViewModel")) count += visit.watch(PERMISSION_UI + type, prompts)
    check(count > 0)
    visit.branch(branch, false)
}

private fun AppHost.permissionToolbar() {
    val wrapper = require(PERMISSION_UI + "handheld.AppPermissionWrapperFragment")
    // App, category and all-permissions wrappers share this base on both ColorOS versions.
    val base = checkNotNull(wrapper.superclass)
    val created = base.getDeclaredMethod("onActivityCreated", Bundle::class.java)
    // During onCreate the presentation query already sees the requested style.
    // Read the device's own toolbar style independently, without writing a property.
    val property = require("android.os.SystemProperties").getMethod("getBoolean", TEXT, BOOL)
    val activity = base.getMethod("getActivity")
    val view = base.getMethod("getView")
    after(created) { call, _ ->
        if (!enabled(Option.PermissionPages) || !enabled(Option.PermissionToolbar)) return@after
        val instance = call.thisObject ?: return@after
        val screen = activity.invoke(instance) as? Activity ?: return@after
        if (screen.javaClass.name != MANAGE ||
            property.invoke(null, "persist.sys.permission.enable", false) != true) return@after
        val root = view.invoke(instance) as? View ?: return@after
        fun id(name: String) = root.resources.getIdentifier(name, "id", screen.packageName)
        val appBar = root.findViewById<View>(id("app_bar")) ?: return@after
        val bar = root.findViewById<View>(id("action_bar")) as? Toolbar ?: return@after
        val background = screen.themeColors(android.R.attr.colorBackground)?.defaultColor ?: return@after
        if (Color.alpha(background) != 255) return@after
        val tint = screen.themeColors(android.R.attr.textColorPrimary) ?: return@after
        appBar.setBackgroundColor(background)
        appBar.bringToFront()
        bar.navigationIcon = bar.navigationIcon?.mutate()?.apply { setTintList(tint) }
        bar.overflowIcon = bar.overflowIcon?.mutate()?.apply { setTintList(tint) }
    }
    check(installed(created))
}
