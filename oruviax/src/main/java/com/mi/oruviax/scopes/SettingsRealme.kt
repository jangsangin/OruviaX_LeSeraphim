package com.mi.oruviax.scopes

import android.app.ActivityManager
import android.os.Handler
import android.os.Looper
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import java.util.WeakHashMap

internal const val REALME = "com.oplus.settings."
private const val SPECIAL_PROCESSES = REALME + "feature.spfunction.RunningApplicationsPreferenceController"
private const val SOUND = REALME + "feature.sound."
private const val BRIGHTNESS = REALME + "feature.display.controller.IncreaseBrightnessRangePreferenceController"
private const val VOLUME_GROUP = "voice_mode_category"
private val userId by lazy { ActivityManager::class.java.method("getCurrentUser") }
internal fun realmePrimaryUser() = runCatching { userId?.invoke(null) == 0 }.getOrDefault(false)

internal fun isProcessPlacement(owner: String, method: String, parameterCount: Int, result: Class<*>) =
    owner == SPECIAL_PROCESSES && method == "getAvailabilityStatus" && parameterCount == 0 && result == INT

internal fun AppHost.settingsRealme() {
    group("process manager placement", Option.ProcessManager) {
        require(REALME + "feature.process.RunningApplicationActivity")
        val apps = exact(REALME + "feature.appmanager.controller.RunningApplicationsNewPreferenceController",
            "getAvailabilityStatus", INT)
        val special = exact(SPECIAL_PROCESSES, "getAvailabilityStatus", INT)
        // Only move the entry when both ends are present.
        guarded(apps, Option.ProcessManager) { if (installed(special)) 0 else it.proceed() }
        guarded(special, Option.ProcessManager) { if (installed(apps)) 3 else it.proceed() }
        deoptimize(apps)
        deoptimize(special)
        bind("process manager live update") {
            val page = RealmePage(this, REALME + "feature.appmanager.AppManagerDashboardFragment")
            page.observe(Option.ProcessManager) { owner, screen -> page.update(owner, screen, apps.declaringClass) }
        }
    }
    group("sound controls", Option.AppVolume, Option.DirectionalSound) {
        installSoundPage()
    }
    group("increase brightness range", Option.BrightnessRange) {
        installBrightnessEntry()
    }
    group("realme laboratory", Option.Laboratory) {
        installRealmeLab()
    }
    group("face settings layout", Option.MultipleFaces) {
        installRealmeFaces()
    }
}

/** The Settings APK owns all preference types. Only hold a weak reference to each live screen. */
internal class RealmePage(val host: AppHost, name: String) {
    val fragment = host.require(name)
    val pref = host.require("androidx.preference.Preference")
    val group = host.require("androidx.preference.PreferenceGroup")
    private val pageType = host.require("androidx.preference.PreferenceScreen")
    private val getScreen = checkNotNull(fragment.method("getPreferenceScreen"))
    private val use = checkNotNull(fragment.method("use", Class::class.java))
    private val find = group.getMethod("findPreference", CharSequence::class.java)
    val parent = pref.getMethod("getParent")
    val visible = pref.getMethod("setVisible", BOOL)
    val add = group.getMethod("addPreference", pref)
    val remove = group.getMethod("removePreference", pref)

    fun row(screen: Any, key: String): Any? = find.invoke(screen, key)
    fun controller(owner: Any, type: Class<*>): Any? = use.invoke(owner, type)
    fun update(owner: Any, screen: Any, type: Class<*>) {
        val item = controller(owner, type) ?: return
        type.method("displayPreference", pageType)?.invoke(item, screen)
        if (type.method("isAvailable")?.invoke(item) == true) {
            val key = type.method("getPreferenceKey")?.invoke(item) as? String
            key?.let { row(screen, it) }?.let { type.method("updateState", pref)?.invoke(item, it) }
        }
        type.method("checkEnable")?.invoke(item)
    }

    fun observe(vararg options: Option, render: (owner: Any, screen: Any) -> Unit) {
        val pages = WeakHashMap<Any, Boolean>()
        val main = Handler(Looper.getMainLooper())
        fun refresh(owner: Any) {
            val screen = getScreen.invoke(owner) ?: return
            val enabled = options.any(host::enabled)
            if (enabled || pages[owner] == true) render(owner, screen)
            pages[owner] = enabled
        }
        val pending = Runnable {
            pages.keys.toList().forEach { owner -> host.bind("redraw " + fragment.name) { refresh(owner) } }
        }
        // SettingsHome owns the home page's onResume. Use its complementary lifecycle callback.
        val resume = listOfNotNull(fragment.declares("onResume", UNIT), fragment.declares("onStart", UNIT))
            .first { !host.installed(it) }
        host.after(resume) { call, _ -> call.thisObject?.let(::refresh) }
        fragment.declares("onDestroy", UNIT)?.takeUnless { host.installed(it) }?.let { destroy ->
            host.after(destroy) { call, _ -> pages.remove(call.thisObject) }
        }
        host.onConfigChange { before, after ->
            if (options.any { before.on(it) != after.on(it) }) {
                main.removeCallbacks(pending)
                main.post(pending)
            }
        }
    }
}

private fun AppHost.installSoundPage() {
    val page = RealmePage(this, SOUND + "SoundSettingsFragment")
    val multi = type(SOUND + "multiappvolume.MultiAppVolumeAdjustmentPreferenceController")
    val single = type(SOUND + "multiappvolume.AppVolumeSingleAdjustPreferenceController")
    val directional = type(SOUND + "controller.DirectionalTransmitController")
    val mode = type(SOUND + "controller.VolumeModePreferenceController")
    val native = type(REALME + "utils.CustomizeFeatureUtils")?.method("isRLMDevice")
    val modeRow = mode?.field("mDialogPreference")
    val key = page.pref.getMethod("getKey")
    val status = "getAvailabilityStatus"
    var volumeBound = false
    fun selected() = volumeBound && enabled(Option.AppVolume) && realmePrimaryUser()
    bindFeature("volume control group", Option.AppVolume) {
        val primary = checkNotNull(multi?.declares(status, INT))
        val other = single?.declares(status, INT)
        val removeGroup = exact("com.android.settings.SettingsPreferenceFragment", "removePreference", BOOL, TEXT)
        guarded(removeGroup, Option.AppVolume) {
            if (it.getArg(0) == VOLUME_GROUP && page.fragment.isInstance(it.thisObject) && selected()) false
            else it.proceed()
        }
        guarded(primary, Option.AppVolume) { if (selected()) 0 else it.proceed() }
        if (other != null) guarded(other, Option.AppVolume) { if (selected()) 3 else it.proceed() }
        volumeBound = true
        deoptimize(primary)
        other?.let(::deoptimize)
        deopt(page.fragment.name, "onCreate")
    }
    bindFeature("directional sound", Option.DirectionalSound) {
        val controller = checkNotNull(directional)
        val availability = checkNotNull(controller.declares(status, INT))
        constant(availability, Option.DirectionalSound, 0)
        controller.declares("isSupportDirectionalTransmit", BOOL)?.let {
            constant(it, Option.DirectionalSound, true)
            deoptimize(it)
        }
        deoptimize(availability)
    }
    // Non-realme builds remove this whole category during creation. The native dialog row
    // still owns the detached group, so reattach that instance on a live enable.
    val restored = WeakHashMap<Any, Boolean>()
    page.observe(Option.AppVolume, Option.DirectionalSound) { owner, screen ->
        val showVolume = selected()
        if (showVolume || restored[owner] == true) bind("volume group visibility") {
            val original = native?.invoke(null) == true
            val existing = page.row(screen, VOLUME_GROUP)
            if (showVolume) {
                val dialog = mode?.let { page.controller(owner, it) }?.let { modeRow?.get(it) }
                val category = existing ?: dialog?.let { page.parent.invoke(it) }
                    ?.takeIf { key.invoke(it) == VOLUME_GROUP } ?: return@bind
                if (existing == null && page.parent.invoke(category) == null) page.add.invoke(screen, category)
                page.visible.invoke(category, true)
                if (!original && dialog != null) page.visible.invoke(dialog, false)
            } else if (native != null && !original && existing != null) {
                page.remove.invoke(screen, existing)
            }
            restored[owner] = showVolume
            multi?.let { page.update(owner, screen, it) }
            single?.let { page.update(owner, screen, it) }
        }
        directional?.let { page.update(owner, screen, it) }
    }
}

private fun AppHost.installBrightnessEntry() {
    val controller = require(BRIGHTNESS)
    val capability = checkNotNull(controller.declares("isPreferenceAvailable", BOOL))
    val available = checkNotNull(controller.declares("isAvailable", BOOL))
    val helper = controller.field("mIncreaseBrightnessRangeObserverRegisterHelper")
    // Re-evaluate via the live capability instead of using the constructor's cached flag.
    constant(capability, Option.BrightnessRange, true)
    around(available) { call ->
        runCatching { capability.invoke(null) as Boolean }.getOrNull() ?: call.proceed()
    }
    if (helper != null) controller.declares("onDestroy", UNIT)?.let { destroy ->
        after(destroy) { call, _ ->
            if (capability.invoke(null) == false) {
                val observer = helper.get(call.thisObject) ?: return@after
                observer.javaClass.method("detach")?.invoke(observer)
            }
        }
    }
    deoptimize(capability)
    deoptimize(available)
    deopt(BRIGHTNESS, "onCreate", "onDestroy", "displayPreference")
    val page = RealmePage(this, REALME + "feature.display.DisplaySettingsFragment")
    deopt(page.fragment.name, "onCreate", "initIncreaseBrightnessRangePreference")
    deopt(REALME + "feature.display.SettingsBrightnessPreference", "onBindViewHolder")
    page.observe(Option.BrightnessRange) { owner, screen -> page.update(owner, screen, controller) }
}
