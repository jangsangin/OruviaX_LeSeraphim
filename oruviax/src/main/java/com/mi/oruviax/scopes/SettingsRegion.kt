package com.mi.oruviax.scopes

import android.content.Context
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.methodsNamed
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

private const val FEATURE = "com.oplus.settings.feature."
private const val UTILS = "com.oplus.settings.utils."
private const val CUSTOMIZE = UTILS + "CustomizeFeatureUtils"
private const val WALLET = "homepage.TopLevelWalletAndPaymentPreferenceController"
private const val CN_FEATURE = "com.android.settings.cn_version"
private val typedAboutKeys = setOf("authentication_info", "key_large_model_disclosure")
private val aboutKeys = typedAboutKeys + setOf("fix_info", "contributor_info")
private val internationalPower = setOf("power_button", "shut_down_settings", "google_asssist", "google_assist")

// Only the current synchronous call chain on the Special Features page uses the CN branch.
// A power controller can nest inside onCreate, so an explicit false must mask the outer true.
private val domestic = ThreadLocal<Boolean>()

internal fun AppHost.settingsRegion() {
    group("Settings Google entry", Option.ShowGoogle) {
        showEntry("homepage.controller.GooglePreferenceController", Option.ShowGoogle)
    }
    group("Settings international", Option.International) {
        type(CUSTOMIZE)?.methodsNamed("isExpVersion")?.filter { it.returnType == BOOL }?.forEach { version ->
            guarded(version, Option.International) { !localFeatures() }
        }
        hookRegionFlag(CUSTOMIZE, "isAppFeatureSupport")
        hookRegionFlag("com.oplus.coreapp.appfeature.AppFeatureProviderUtils", "isFeatureSupport")
    }
    group("Settings auto launch", Option.ShowAutoStart) {
        for (name in listOf("AutoLaunchMgr", "AssociationLaunchMgr")) {
            bind(name) { showEntry("appmanager.controller.${name}PreferenceController", Option.ShowAutoStart) }
        }
    }
    group("Settings wallet", Option.ShowWallet) {
        showEntry(WALLET, Option.ShowWallet)
        val screen = require("androidx.preference.PreferenceScreen")
        val display = exact(FEATURE + WALLET, "displayPreference", UNIT, screen)
        after(display) { call, _ ->
            if (!enabled(Option.ShowWallet)) return@after
            val key = call.thisObject?.preferenceKey() ?: "wallet_and_payment"
            val row = call.getArg(0)?.preference(key) ?: return@after
            row.reveal()
            val context = row.javaClass.method("getContext")?.invoke(row) as? Context ?: return@after
            val name = context.resources.aboutId("wallet_wallet_name", "string")
            if (name != 0) row.javaClass.method("setTitle", CharSequence::class.java)?.invoke(row, context.getText(name))
        }
    }
    group("Settings domestic About device", Option.DomesticAbout) { domesticAbout() }
    group("Settings Smart Lock entry", Option.ShowSmartLock) {
        // C17 caches the support query in the constructor and uses that cache to
        // load the installed app's label. Older builds may expose only one check.
        val support = type(UTILS + "SettingsUtils")?.methodsNamed("isSmartLockSupport")
            .orEmpty().filter { it.returnType == BOOL }
        val controller = type(FEATURE + "password.controller.SmartLockController")
        val available = controller?.declares("isAvailable", BOOL)
        val checks = support + listOfNotNull(available)
        checks.forEach { check ->
            bind("Smart Lock ${check.name}") {
                constant(check, Option.ShowSmartLock, true)
                deoptimize(check)
            }
        }
        check(checks.any { installed(it) })
        if (support.isNotEmpty()) controller?.declaredConstructors?.forEach { constructor ->
            bind("Smart Lock label") { api.deoptimize(constructor) }
        }
    }
    group("Settings domestic auxiliary features", Option.DomesticAuxiliary) { AuxiliaryPage(this).install() }
}

private fun AppHost.localFeatures() = domestic.get() == true && enabled(Option.DomesticAuxiliary)

private fun AppHost.hookRegionFlag(owner: String, name: String) {
    type(owner)?.methodsNamed(name)?.filter { it.returnType == BOOL }?.forEach { method ->
        val indices = method.parameterTypes.indices.filter { method.parameterTypes[it] == TEXT }
        if (indices.isEmpty()) return@forEach
        guarded(method, Option.International) { call ->
            if (indices.any { call.getArg(it) == CN_FEATURE }) localFeatures() else call.proceed()
        }
    }
}

private fun AppHost.showEntry(controller: String, option: Option) =
    constant(exact(FEATURE + controller, "getAvailabilityStatus", INT), option, 0)

private fun Any.preferenceKey(): String? =
    runCatching { javaClass.method("getPreferenceKey")?.invoke(this) as? String }.getOrNull()

private fun Any.preference(key: String) = javaClass.method("findPreference", CharSequence::class.java)?.invoke(this, key)

private fun Any.reveal() {
    javaClass.method("setVisible", BOOL)?.invoke(this, true)
}

private fun AppHost.domesticAbout() {
    for (name in listOf("FixInfo", "ContributorInfo")) {
        bind(name) { showEntry("deviceinfo.controller.${name}PreferenceController", Option.DomesticAbout) }
    }
    type(FEATURE + "controller.TypedPreferenceController")?.declares("isAvailable", BOOL)?.let { available ->
        guarded(available, Option.DomesticAbout) { call ->
            if (call.thisObject?.preferenceKey() in typedAboutKeys) true else call.proceed()
        }
    }
    // The card layout owns onCreate. These rows are hidden again by the OEM onResume.
    val resume = exact(FEATURE + "deviceinfo.aboutphone.DeviceInfoFragment", "onResume", UNIT)
    after(resume) { call, _ ->
        val page = call.thisObject ?: return@after
        if (enabled(Option.DomesticAbout)) aboutKeys.forEach { key ->
            bind("Settings About device $key") { page.preference(key)?.reveal() }
        }
    }
}

private class AuxiliaryPage(private val host: AppHost) {
    private val controllers = Collections.synchronizedMap(WeakHashMap<Any, Boolean>())
    private val scanned = ConcurrentHashMap.newKeySet<Class<*>>()
    private val callbacks = arrayOf(
        "getAvailabilityStatus", "isAvailable", "displayPreference", "updateState", "onResume", "handlePreferenceTreeClick"
    )

    fun install() {
        val page = host.require(FEATURE + "spfunction.SpecialFeatureFragment")
        page.methodsNamed("onCreate", "createPreferenceControllers", "displayTile").forEach { method ->
            host.deoptimize(method)
            host.around(method) { call ->
                val result = if (host.enabled(Option.DomesticAuxiliary)) domestic.during(true) { call.proceed() }
                    else call.proceed()
                if (method.name == "createPreferenceControllers" && result is Iterable<*>) {
                    result.filterNotNull().forEach { item ->
                        host.bind("Settings auxiliary ${item.javaClass.name}") { track(item) }
                    }
                }
                result
            }
        }
        restoreAutofill()
        // The edition checks are often inlined in these helpers on ColorOS 17.
        val convenient = FEATURE + "convenient.controller."
        host.deopt(convenient + "RedEnvelopeController", "isSupport")
        host.deopt(convenient + "RedEnvelopeController\$Companion", "isSupport")
        host.deopt(convenient + "PowerButtonPreferenceController\$Companion", "isPowerButtonSupport")
        host.deopt(FEATURE + "othersettings.aipower.AiPowerSettingPreferenceController\$Companion", "isNotSupportAiPower")
        host.deopt(UTILS + "SettingsUtils", "isGoogleAsssistSupport", "isExportUpgradeProject")
    }

    private fun restoreAutofill() {
        // C17 stores the region decision in a lazy value. Keep the original user restriction.
        val users = host.type("com.oplus.settings.multiuser.MultiUserUtils") ?: return
        val secondary = users.declares("isNotSystemUser", BOOL)?.takeIf { Modifier.isStatic(it.modifiers) } ?: return
        val controller = FEATURE + "spfunction.AutofillPreferenceController"
        val companion = host.type(controller + "\$Companion")
        val hidden = companion?.declares("isHideAutofill", BOOL)
            ?: host.type(controller)?.declares("isHideAutofill", BOOL) ?: return
        host.deopt(controller, "isHideAutofill")
        host.deoptimize(hidden)
        host.around(hidden) { call ->
            if (host.localFeatures()) runCatching { secondary.invoke(null) as Boolean }.getOrElse { call.proceed() }
            else call.proceed()
        }
    }

    private fun track(controller: Any) {
        controllers[controller] = controller.preferenceKey() !in internationalPower
        // Learn the live page's controllers, including new OEM additions. Limit broad
        // AndroidX/base-class hooks to instances returned by this page's own factory.
        var owner: Class<*>? = controller.javaClass
        while (owner != null && owner != Any::class.java && scanned.add(owner)) {
            owner.methodsNamed(*callbacks).filterNot { Modifier.isStatic(it.modifiers) }.forEach { method ->
                // This placement check has its own live binding. Claiming it here
                // first would prevent a later ProcessManager toggle from moving it.
                if (isProcessPlacement(method.declaringClass.name, method.name, method.parameterCount, method.returnType))
                    return@forEach
                host.deoptimize(method)
                host.around(method) { call ->
                    if (!host.enabled(Option.DomesticAuxiliary)) return@around call.proceed()
                    val local = controllers[call.thisObject] ?: return@around call.proceed()
                    domestic.during(local) { call.proceed() }
                }
            }
            owner = owner.superclass
        }
    }
}
