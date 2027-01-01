package com.mi.oruviax.scopes

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import com.mi.oruviax.launcher.icons.methodsNamed
import java.lang.reflect.Method
import java.lang.reflect.Modifier

internal const val CONTEXTUAL_SEARCH = "com.google.android.feature.CONTEXTUAL_SEARCH"
internal const val BREENO = "oplus.software.speech_assist_for_breeno"
private const val GOOGLE_ASSISTANT = "com.android.systemui.google_assistant_supported"
private const val FEATURES = "com.oplusos.systemui.common.feature."
private const val UI_ASSIST = "com.android.systemui.assist.AssistManager"

/** What started the assistant, as the system itself numbers it. */
internal const val INVOKE = "invocation_type"
internal const val FROM_CORNER = 1
internal const val FROM_POWER = 6
internal const val FROM_CIRCLE = 8
private const val FROM_CIRCLE_ALTERNATE = 1000

private fun Bundle?.source() = this?.getInt(INVOKE, 0) ?: 0

/** The user's own choices in the system settings. ColorOS and the international system each keep a copy of the first. */
internal object AssistantChoice {
    const val DOMESTIC = "quick_turn_on_voice_assistant"
    const val INTERNATIONAL = "disable_google_asssist_power_wakeup" // spelled so by ColorOS
    const val ASSISTANT = "assistant"
    const val SERVICE = "voice_interaction_service"

    /** International: 0 on, 1 off, -1 not chosen yet. */
    fun power(international: Int, domestic: Int) = when (international) { 0 -> true; 1 -> false; else -> domestic != 0 }
    fun international(context: Context) = Settings.Secure.getInt(context.contentResolver, INTERNATIONAL, -1)
    fun domestic(context: Context) = Settings.System.getInt(context.contentResolver, DOMESTIC, 1)
    fun power(context: Context?) = context != null && power(international(context), domestic(context))
    private fun gesture(context: Context?, key: String) = context != null && Settings.Secure.getInt(context.contentResolver, key, 1) == 1
    fun circle(context: Context?) = gesture(context, "circle_to_search_enable_navi")
    fun corner(context: Context?) = gesture(context, "circle_to_search_corner_assist_enable_navi")
    fun selected(context: Context) = listOf(ASSISTANT, SERVICE).any {
        ComponentName.unflattenFromString(Settings.Secure.getString(context.contentResolver, it).orEmpty()) != null
    }
}

/** ColorOS then treats the phone like one without Breeno, its domestic voice assistant. */
internal fun SharedHost.withoutBreeno(vararg switches: Option) {
    val owners = listOf("com.oplus.content.OplusFeatureConfigManager", "com.android.server.content.OplusFeatureConfigManagerService")
    for (owner in owners.mapNotNull(::type)) for (method in owner.methodsNamed("hasFeature", "hasFeatureMap")) {
        if (method.returnType != BOOL || method.parameterTypes.firstOrNull() != TEXT) continue
        guarded(method, *switches) { call -> if (call.getArg(0) == BREENO) false else call.proceed() }
    }
}

internal fun SharedHost.withContextualSearch(vararg owners: String) {
    val targets = owners.mapNotNull(::type).flatMap { it.methodsNamed("hasSystemFeature") }
        .filter { it.returnType == BOOL && it.parameterTypes.firstOrNull() == TEXT }
    check(targets.isNotEmpty())
    for (method in targets) guarded(method, Option.AssistantNativeCircle) { call ->
        if (call.getArg(0) == CONTEXTUAL_SEARCH) true else call.proceed()
    }
}

private fun SharedHost.answers(owner: String, name: String, option: Option, value: Any?) = named(owner, name, option) { value }

private fun SharedHost.force(owner: String, field: String) = bind("$owner.$field") {
    require(owner).getDeclaredField(field).apply { isAccessible = true }.setBoolean(null, true)
}

// System interface

internal fun AppHost.assistantUi() {
    val host = SharedHost(this)
    val power = Option.AssistantNativePower
    val circle = Option.AssistantNativeCircle
    group("assistant power key route", power) {
        host.withoutBreeno(power)
        host.bind("assistant shutdown option") { host.answers(FEATURES + "ShutdownFeatureOption", "isBreenoAsVoiceAssistant", power, false) }
        host.bind("assistant app feature") {
            val targets = require("com.oplus.coreapp.appfeature.AppFeatureProviderUtils").methodsNamed("getBoolean", "isFeatureSupport")
                .filter { it.returnType == BOOL && TEXT in it.parameterTypes }
            for (method in targets) host.guarded(method, power) { call -> if (GOOGLE_ASSISTANT in call.args) true else call.proceed() }
        }
        host.bind("assistant quick setting") {
            val option = FEATURES + "QSFeatureOption"
            host.force(option, "isGoogleAssistantSupport")
            host.named(option, "loadAppFeature", power) { call ->
                call.proceed().also { host.force(option, "isGoogleAssistantSupport") }
            }
        }
        host.bind("assistant guide") { assistantGuide(host) }
    }
    group("assistant circle to search", circle) {
        host.withContextualSearch("android.app.ApplicationPackageManager")
        host.bind("assistant circle option") {
            val option = FEATURES + "CustomizeFeatureOption"
            host.force(option, "sIsSupportCircleToSearch")
            host.named(FEATURES + "FeatureOption", "init", circle) { call ->
                call.proceed().also { host.force(option, "sIsSupportCircleToSearch") }
            }
        }
        // ColorOS recognises the long press and animates it. Only where it leads is changed.
        for (name in listOf("gesture.otherbusiness.SpeedChassistMainBusiness", "ocrscreen.OplusOcrScreenBusiness")) host.bind("assistant $name") {
            host.named("com.oplus.systemui.navigationbar.$name", "onLongPressed", circle) { call ->
                if (AssistantChoice.circle(contextOf(call.thisObject)) && startInsideUi()) null else call.proceed()
            }
        }
        host.bind("assistant circle interceptor") {
            host.named("com.android.systemui.navigationbar.otherbusiness.circlesearch.OplusCircleToSearchManagerEx",
                "interceptStartAssistInternal", circle) { call ->
                val source = (call.args.firstOrNull() as? Bundle).source()
                if (source != FROM_CIRCLE && source != FROM_CIRCLE_ALTERNATE) return@named call.proceed()
                val chosen = AssistantChoice.circle(contextOf(call.thisObject))
                val started = chosen && startContextualSearch()
                // Without it the system opens the plain assistant for the same gesture.
                note("circle to search, type $source: chosen=$chosen, started=$started")
                if (started) true else call.proceed()
            }
        }
    }
    group("assistant region gate", power, circle) {
        // Only the request being started sees an international system, not the rest of the interface.
        val inside = ThreadLocal<Boolean>()
        host.named(UI_ASSIST, "startAssist\$1", power, circle) { call ->
            val source = (call.args.firstOrNull() as? Bundle).source()
            val context = contextOf(call.thisObject)
            val chosen = when (source) {
                FROM_POWER -> enabled(power) && AssistantChoice.power(context)
                FROM_CORNER -> enabled(circle) && AssistantChoice.corner(context)
                FROM_CIRCLE, FROM_CIRCLE_ALTERNATE -> enabled(circle) && AssistantChoice.circle(context)
                else -> false
            }
            if (chosen) note("assistant started, type $source")
            if (chosen) inside.during(true) { call.proceed() } else call.proceed()
        }
        host.named(FEATURES + "FeatureOption", "isExpRegion", power, circle) { call -> if (inside.get() == true) true else call.proceed() }
    }
}

/** ColorOS would show the first-use guide again after every change of the power key setting. */
private fun AppHost.assistantGuide(host: SharedHost) {
    host.answers("com.oplus.systemui.shutdown.observer.AssistSettingObserver", "onChange", Option.AssistantNativePower, null)
    for (constructor in require("com.oplus.systemui.shutdown.AssistManagerImpl").declaredConstructors) host.after(constructor) { call, _ ->
        val context = contextOf(call.args.firstOrNull() ?: call.thisObject)
        val started = "op_assist_started"
        if (context != null && enabled(Option.AssistantNativePower) && AssistantChoice.domestic(context) != 0 && AssistantChoice.selected(context) &&
            Settings.Secure.getString(context.contentResolver, started) == "0") Settings.Secure.putInt(context.contentResolver, started, 1)
    }
}

private fun AppHost.startInsideUi() = runCatching {
    val dependency = require("com.android.systemui.Dependency").getDeclaredField("sDependency").apply { isAccessible = true }.get(null)
    val manager = HostReflect.callMethod(dependency, "getDependencyInner", require(UI_ASSIST))
    HostReflect.callMethod(manager, "startAssist\$1", Bundle().apply { putInt(INVOKE, FROM_CIRCLE) })
}.onFailure { note("assistant request failed", it) }.isSuccess

private fun AppHost.startContextualSearch() = runCatching {
    val binder = Class.forName("android.os.ServiceManager").getMethod("getService", TEXT).invoke(null, "contextual_search")
    val service = Class.forName("android.app.contextualsearch.IContextualSearchManager\$Stub")
        .getMethod("asInterface", android.os.IBinder::class.java).invoke(null, checkNotNull(binder) { "contextual_search is not running" })
    // Without a configuration the system uses its default one, as its public call does.
    service.javaClass.methods.single { it.name == "startContextualSearch" && it.parameterCount == 2 }.invoke(service, 1, null)
}.onFailure { note("contextual search failed", it) }.isSuccess

// Launcher

private fun staticFlag(owner: Class<*>, name: String): Method =
    checkNotNull(owner.declares(name, BOOL)).also { check(Modifier.isStatic(it.modifiers)) }

internal fun AppHost.assistantLauncher() = group("assistant launcher gestures", Option.AssistantNativeCircle) {
    val circle = Option.AssistantNativeCircle
    val host = SharedHost(this)
    host.withContextualSearch("android.app.ApplicationPackageManager")
    val service = "com.android.quickstep.TouchInteractionService"
    host.bind("assistant corner") {
        val owner = require(service)
        val targets = (listOf(owner) + owner.declaredClasses).flatMap { it.methodsNamed("onAssistantAvailable") }
            .filter { it.parameterCount == 2 && it.parameterTypes[0] == BOOL }
        check(targets.isNotEmpty())
        for (method in targets) host.guarded(method, circle) { call ->
            val context = contextOf(call.thisObject)
            if (context == null || !AssistantChoice.corner(context) || !AssistantChoice.selected(context)) call.proceed()
            else call.proceed(call.args.toTypedArray().also { it[0] = true })
        }
    }
    for (name in listOf("isSupportCircleToSearch", "isSupportGemini")) host.bind("assistant $name") {
        host.answers("com.android.common.config.FeatureOption", name, circle, true)
    }
    val complete = runCatching { hiddenHandle(host) }.onFailure { note("hidden handle route not available", it) }.isSuccess
    if (!complete) host.bind("assistant gesture entry") { gestureEntry(host) }
}

/** Keeps the launcher's own touch, animation and start of the gesture when its handle is hidden. */
private fun AppHost.hiddenHandle(host: SharedHost) {
    val circle = Option.AssistantNativeCircle
    val consumer = "com.android.quickstep.inputconsumers."
    val controller = require("com.android.launcher3.circlesearch.OplusHideNavHandleController")
    val instance = require(controller.name + "\$INSTANCE")
    val companion = require(consumer + "OplusCuiInputConsumer\$Companion")
    val listener = require(consumer + "a")
    val navigation = require("com.oplus.quickstep.navigation.a")
    val hidden = staticFlag(require("com.android.common.config.FeatureOption"), "isSupportCircleToSearchNavbarHidden")
    val handle = staticFlag(instance, "isSupportCircleToSearchHandle")
    // The whole native path must be there before either answer changes.
    controller.getDeclaredMethod("init")
    controller.getDeclaredMethod("startPressAnimation")
    controller.getDeclaredMethod("endPressAnimation", BOOL)
    listener.getDeclaredMethod("onLongPress", MotionEvent::class.java)
    companion.getDeclaredMethod("e", INT, Context::class.java)
    val holder = navigation.getDeclaredField("u0").apply { check(Modifier.isStatic(modifiers)); isAccessible = true }
    val get = holder.type.getMethod("get").apply { isAccessible = true }
    // Gesture navigation is on, its bar is hidden, circle to search is chosen.
    val states = listOf("E", "w", "q").map { checkNotNull(navigation.declares(it, BOOL)) }
    host.guarded(hidden, circle) { true }
    host.guarded(handle, circle) {
        runCatching { get.invoke(holder.get(null))?.let { current -> states.all { it.invoke(current) == true } } == true }.getOrDefault(false)
    }
    for (owner in listOf(controller, instance, companion, listener, require(consumer + "OplusCuiInputConsumer"),
        require("com.android.quickstep.OplusBaseTouchInteractionService")))
        owner.declaredMethods.filterNot { Modifier.isNative(it.modifiers) || Modifier.isAbstract(it.modifiers) }.forEach(::deoptimize)
}

private fun AppHost.gestureEntry(host: SharedHost) {
    val entry = checkNotNull(require("com.android.quickstep.inputconsumers.OplusCuiInputConsumer\$Companion")
        .declares("e", UNIT, INT, Context::class.java))
    fun static(owner: String, name: String) = require(owner).getDeclaredField(name).apply { isAccessible = true }.get(null)
    host.guarded(entry, Option.AssistantNativeCircle) { call ->
        val context = call.getArg(1) as? Context
        if (!AssistantChoice.circle(context)) return@guarded call.proceed()
        val source = if (call.getArg(0) == 93) FROM_CIRCLE else FROM_CIRCLE_ALTERNATE
        val start = Runnable {
            host.bind("assistant start from the launcher") {
                val proxy = HostReflect.callMethod(static("com.android.quickstep.pb", "T"), "get", context)
                HostReflect.callMethod(proxy, "startAssistant", Bundle().apply { putInt(INVOKE, source) })
            }
        }
        // Like the launcher itself, wait for the end of a running recents animation.
        val waits = runCatching {
            if (static("com.android.quickstep.s5", "f19468r") != false) return@runCatching false
            val running = static("com.android.quickstep.OplusBaseTouchInteractionService", "f18246c0") ?: return@runCatching false
            val state = HostReflect.callMethod(running, "t") ?: return@runCatching false
            HostReflect.callMethod(state, "x", start)
            true
        }.getOrDefault(false)
        if (!waits) start.run()
        null
    }
}

// Settings

internal fun AppHost.assistantSettings() {
    val host = SharedHost(this)
    val power = Option.AssistantNativePower
    val circle = Option.AssistantNativeCircle
    val customized = "com.oplus.settings.utils.CustomizeFeatureUtils"
    group("assistant settings entries", power, circle) {
        host.withoutBreeno(power, circle)
        host.bind("assistant navigation setting") {
            host.named("com.oplus.settings.utils.FeatureUtils", "isSupportSpeechAssist", power, circle) { false }
        }
    }
    group("assistant circle setting", circle) {
        host.withContextualSearch("android.app.ApplicationPackageManager")
        host.bind("assistant circle category") { host.answers(customized, "isSupportCircleToSearch", circle, true) }
        host.bind("assistant hidden handle setting") {
            host.guarded(staticFlag(require(customized), "isSupportCircleToSearchNavbarHidden"), circle) { true }
            // Its dialogs would otherwise turn circle to search off together with the handle.
            require("com.oplus.settings.feature.navbar.NavigationBarSettingsFragment").declaredMethods
                .filter { it.name.startsWith("needShow") || it.name.startsWith("lambda\$") }.forEach(::deoptimize)
        }
    }
    group("assistant power setting", power) { powerMenuSettings(host) }
}

private fun AppHost.powerMenuSettings(host: SharedHost) {
    val power = Option.AssistantNativePower
    host.bind("assistant power menu entry") {
        host.named("com.oplus.settings.feature.convenient.PowerMenuPreferenceController", "lambda\$displayPreference\$0", power) { call ->
            val context = contextOf(call.thisObject) ?: return@named call.proceed()
            context.startActivity(Intent().setComponent(ComponentName(Hosts.Settings, "com.android.settings.SubSettings"))
                .putExtra(":settings:show_fragment", "com.android.settings.gestures.PowerMenuSettings").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            null
        }
    }
    fun choose(context: Context, assistant: Boolean): Boolean {
        val resolver = context.contentResolver
        Settings.System.putInt(resolver, AssistantChoice.DOMESTIC, if (assistant) 1 else 0)
        Settings.Secure.putInt(resolver, AssistantChoice.INTERNATIONAL, if (assistant) 0 else 1)
        Settings.Global.putInt(resolver, "power_button_long_press", if (assistant) 5 else 1)
        if (assistant) Settings.Global.putInt(resolver, "key_chord_power_volume_up", 2)
        return true
    }
    val answers = mapOf<String, (Context) -> Boolean>(
        "isLongPressPowerSettingAvailable" to { true },
        "isLongPressPowerForAssistantEnabled" to { AssistantChoice.power(it) },
        "setLongPressPowerForAssistant" to { choose(it, true) },
        "setLongPressPowerForPowerMenu" to { choose(it, false) },
    )
    for ((name, answer) in answers) host.bind("assistant $name") {
        host.named("com.android.settings.gestures.PowerMenuSettingsUtils", name, power) { call ->
            (call.args.firstOrNull() as? Context)?.let(answer) ?: call.proceed()
        }
    }
}
