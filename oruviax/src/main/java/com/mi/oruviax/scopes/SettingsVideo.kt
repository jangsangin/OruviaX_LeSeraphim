package com.mi.oruviax.scopes

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.slot
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap

internal const val VIDEO_SR_OWNER = "com.android.server.display.feature.vrr.memc.OplusFeatureMEMC"
internal const val VIDEO_COLOR_OWNER = "com.android.server.display.color.feature.OplusFeatureVideoColorEnhance"
internal const val VIDEO_ASSISTANT = "com.android.server.display.color.feature.OplusFeatureVideoAssistant"
internal const val VIDEO_SETTINGS = "com.oplus.settings.utils.Iris5SwitchAndTemperatureControlObserver"

internal fun AppHost.displayEnhancements() {
    when (name) {
        Hosts.System -> VideoFrameworkController(this).attach()
        Hosts.Settings -> installVideoSettings()
    }
}

private fun AppHost.installVideoSettings() {
    val sr = Option.SuperResolution
    val color = Option.VideoColor
    group("settings display enhancement thermal", sr, color) {
        val observer = require(VIDEO_SETTINGS)
        for ((option, methodName) in listOf(
            sr to "isPowerTemperatureControlVideosr",
            color to "isPowerTemperatureControlOsie",
        )) {
            val predicate = exact(VIDEO_SETTINGS, methodName, BOOL, Context::class.java)
            constant(predicate, option, false)
            deoptimize(predicate)
        }
        val callers = listOf(
            VIDEO_SETTINGS,
            "com.oplus.settings.feature.display.video.Iris5SwitchPanelFragment",
            "com.oplus.settings.feature.display.controller.Iris5VideoSuperResolutionController",
            "com.oplus.settings.feature.display.controller.Iris5VideoDisplayEnhancementController",
            "com.oplus.settings.feature.homepage.messageentry.MessageEntryController",
            "com.oplus.settings.appfunctions.VideoColorBoostGetPreference",
        )
        for (ownerName in callers) {
            type(ownerName)?.declaredMethods?.forEach(::deoptimize)
        }
        val main = Handler(Looper.getMainLooper())
        val instanceField = observer.field("sInstance")
        val contextField = observer.field("mContext")
        val srCallbacks = observer.field("mPowerTemperatureControlVideosrCallbacks")
        val colorCallbacks = observer.field("mPowerTemperatureControlOsieCallbacks")
        fun refreshSettingsUi(srChanged: Boolean, colorChanged: Boolean) {
            if (!srChanged && !colorChanged) return
            main.post {
                bind("refresh display enhancement settings UI") {
                    val instance = instanceField?.get(null) ?: return@bind
                    // Read at dispatch time. Turning an option off must restore the current
                    // system state, including changes while this page was in the background.
                    val context = contextField?.get(instance) as? Context
                    fun refresh(option: Option, callbacks: List<*>?, name: String) {
                        if (callbacks.isNullOrEmpty()) return
                        val controlled = if (enabled(option)) false else {
                            val getter = observer.method("isPowerTemperatureControl$name", Context::class.java)
                            getter?.invoke(null, context ?: return) as? Boolean ?: return
                        }
                        callbacks.toList().filterNotNull().forEach { cb ->
                            bind("Refresh $name indicator") {
                                cb.javaClass.method("on${name}TemperatureControlChange", BOOL)?.invoke(cb, controlled)
                            }
                        }
                    }
                    if (srChanged) refresh(sr, srCallbacks?.get(instance) as? List<*>, "Videosr")
                    if (colorChanged) refresh(color, colorCallbacks?.get(instance) as? List<*>, "Osie")
                }
            }
        }
        refreshSettingsUi(enabled(sr), enabled(color))
        onConfigChange { old, next ->
            refreshSettingsUi(old.on(sr) != next.on(sr), old.on(color) != next.on(color))
        }
    }
}

private class VideoFrameworkController(private val host: AppHost) {
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var memc: MemcThermalController? = null
    private var color: VideoColorThermalController? = null
    private var assistant: VideoAssistantThermalController? = null

    fun attach() {
        installEnabled()
        host.onConfigChange { old, next ->
            val srChanged = old.on(Option.SuperResolution) != next.on(Option.SuperResolution)
            val colorChanged = old.on(Option.VideoColor) != next.on(Option.VideoColor)
            if (!srChanged && !colorChanged) return@onConfigChange
            main.post {
                synchronized(host) { installEnabled() }
                if (srChanged) host.bind("refresh MEMC thermal") { memc?.refreshAll() }
                if (colorChanged) host.bind("refresh video color thermal") { color?.refreshAll() }
                host.bind("refresh video assistant thermal") { assistant?.refreshAll() }
            }
        }
    }

    private fun installEnabled() {
        host.group("video super resolution thermal", Option.SuperResolution) {
            host.type(VIDEO_SR_OWNER)?.let { type ->
                memc = MemcThermalController(host, type).also { it.install() }
            }
        }
        host.group("video color thermal", Option.VideoColor) {
            host.type(VIDEO_COLOR_OWNER)?.let { type ->
                color = VideoColorThermalController(host, type).also { it.install() }
            }
        }
        host.group("video assistant thermal", Option.SuperResolution, Option.VideoColor) {
            host.type(VIDEO_ASSISTANT)?.let { type ->
                assistant = VideoAssistantThermalController(host, type).also { it.install() }
            }
        }
    }
}

/** Owns a separate Handler on each OEM service looper so module refreshes never touch OEM queues. */
private class OwnerQueues(
    private val host: AppHost,
    private val label: String,
    private val action: (Any) -> Unit,
) {
    private val queues = WeakHashMap<Any, Handler>()

    @Synchronized fun track(owner: Any, native: Handler?) {
        val looper = native?.looper ?: return
        val existing = queues[owner]
        if (existing?.looper === looper) return
        existing?.removeCallbacksAndMessages(null)
        queues[owner] = Handler(looper)
    }

    @Synchronized fun detach(owner: Any) {
        queues.remove(owner)?.removeCallbacksAndMessages(null)
    }

    @Synchronized fun scheduleAll() {
        queues.forEach { (instance, queue) ->
            queue.removeCallbacksAndMessages(null)
            val weak = WeakReference(instance)
            queue.post {
                val owner = weak.get() ?: return@post
                if (synchronized(this) { queues[owner] === queue }) host.bind(label) { action(owner) }
            }
        }
    }
}

private class MemcThermalController(private val host: AppHost, private val type: Class<*>) {
    private val handlerField = type.slot("mHandler")
    private val instanceField = type.field("sInstance")
    private val supported = type.slot("mOledVideoX7P_RM")
    private val screenOn = type.slot("mScreenOn")
    private val lowPower = type.slot("mLowPowerMode")
    private val splitMode = type.slot("mSplitMode")
    private val throttled = type.slot("mNeedClosePWFunctions")
    private val readThermal = checkNotNull(type.declares("getPowerTemperatureFromSettings", BOOL))
    private val refresh = checkNotNull(type.declares("handlePowerTemperatureChange", UNIT))
    private val override = VideoThermalOverride(type.slot("mHighTemperatureEnable"))
    private val applied = Collections.synchronizedMap(WeakHashMap<Any, Boolean>())
    private val queues = OwnerQueues(host, "refresh MEMC thermal", ::refreshOwner)

    fun install() = with(host) {
        require(listOf(supported, screenOn, lowPower, splitMode, throttled).all { it.type == BOOL })
        val decisionNames = setOf(
            "handleAppEnterX7PMode",
            "shouldSkipActivityEnter",
            "checkTopActivity",
            "handlePowerTemperatureChange",
        )
        val decisions = decisionNames.map { name -> type.declaredMethods.single { it.name == name } }
        around(readThermal) { call ->
            val genuine = call.proceed() as Boolean
            override.observed(call.thisObject, genuine)
        }
        for (method in decisions) {
            around(method) { call ->
                val owner = call.thisObject ?: return@around call.proceed()
                remember(owner)
                decide(owner, refreshGenuine = method == refresh) { call.proceed() }
            }
        }
        type.declares("onSetUp", UNIT, Context::class.java, INT)?.let { setup ->
            after(setup) { call, _ -> call.thisObject?.let(::remember) }
        }
        type.declares("registerCallback", UNIT)?.let { register ->
            after(register) { call, _ -> call.thisObject?.let(::remember) }
        }
        type.declares("onTearDown", UNIT)?.let { close ->
            after(close) { call, _ ->
                call.thisObject?.let { owner ->
                    queues.detach(owner)
                    applied.remove(owner)
                }
            }
        }
        val validMethods = type.declaredMethods.filter { !it.isBridge && !java.lang.reflect.Modifier.isAbstract(it.modifiers) }
        validMethods.forEach(::deoptimize)
        type(VIDEO_SR_OWNER + "\$MemcHandler")?.declaredMethods?.forEach(::deoptimize)
        discover()
    }

    private fun canBypass(owner: Any): Boolean = canBypassSuperResolution(
        supported = supported.getBoolean(owner),
        screenOn = screenOn.getBoolean(owner),
        lowPower = lowPower.getBoolean(owner),
        split = splitMode.getBoolean(owner),
        throttled = throttled.getBoolean(owner),
    )

    private fun remember(owner: Any) {
        if (!supported.getBoolean(owner)) return
        queues.track(owner, handlerField.get(owner) as? Handler)
    }

    private fun <T> decide(owner: Any, refreshGenuine: Boolean, action: () -> T): T {
        val enabled = host.enabled(Option.SuperResolution) && canBypass(owner)
        val readGenuine: (() -> Boolean)? = if (refreshGenuine) {
            { readThermal.invoke(owner) as Boolean }
        } else null
        val result = override.decide(owner, enabled, genuineAfter = readGenuine, action = action)
        applied[owner] = enabled
        return result
    }

    private fun discover() {
        runCatching { instanceField?.get(null) }.getOrNull()?.let(::remember)
    }

    private fun refreshOwner(owner: Any) {
        val enabled = host.enabled(Option.SuperResolution)
        val previous = applied[owner]
        if (previous == enabled || (previous == null && !enabled)) {
            applied[owner] = enabled
            return
        }
        if (enabled && !canBypass(owner)) return
        if (!enabled && readThermal.invoke(owner) != true && !canBypass(owner)) {
            applied[owner] = false
            return
        }
        refresh.invoke(owner)
    }

    fun refreshAll() {
        discover()
        queues.scheduleAll()
    }
}

private class VideoColorThermalController(private val host: AppHost, private val type: Class<*>) {
    private val handlerField = type.slot("mColorHandler")
    private val refresh = checkNotNull(type.declares("sendVideoColorChangedMsg", UNIT))
    private val notify = checkNotNull(type.declares("notifySFChanged", UNIT))
    private val override = VideoThermalOverride(type.slot("mTemperatureTooHigh"))
    private val applied = Collections.synchronizedMap(WeakHashMap<Any, Boolean>())
    private val queues = OwnerQueues(host, "refresh video color thermal", ::refreshOwner)

    fun install() = with(host) {
        around(notify) { call ->
            val owner = call.thisObject ?: return@around call.proceed()
            remember(owner)
            val enabled = enabled(Option.VideoColor)
            val result = override.decide(owner, enabled) { call.proceed() }
            applied[owner] = enabled
            result
        }
        type.declares("onSetUp", UNIT, Context::class.java, INT)?.let { setup ->
            after(setup) { call, _ -> call.thisObject?.let(::remember) }
        }
        type.declares("onTearDown", UNIT)?.let { close ->
            after(close) { call, _ ->
                call.thisObject?.let { owner ->
                    queues.detach(owner)
                    applied.remove(owner)
                }
            }
        }
        type(VIDEO_COLOR_OWNER + "\$VideoColorEnhanceHandler")?.declaredMethods?.forEach(::deoptimize)
        discover()
    }

    private fun remember(owner: Any) {
        queues.track(owner, handlerField.get(owner) as? Handler)
    }

    @SuppressLint("BlockedPrivateApi")
    private fun discover() {
        try {
            val local = host.type("com.android.server.LocalServices") ?: return
            val internalType = host.type("com.android.server.display.color.ColorDisplayService\$ColorDisplayServiceInternal")
                ?: return
            val internal = local.method("getService", Class::class.java)?.invoke(null, internalType) ?: return
            val service = internal.javaClass.field("this\$0")?.get(internal) ?: return
            val ext = service.javaClass.field("mCdsExt")?.get(service) ?: return
            val manager = ext.javaClass.field("mDisplayColorFeatureManager")?.get(ext) ?: return
            val features = manager.javaClass.field("mFeatures")?.get(manager) as? List<*> ?: return
            for (feature in features) {
                if (feature != null && type.isInstance(feature)) remember(feature)
            }
        } catch (_: Throwable) {
        }
    }

    private fun refreshOwner(owner: Any) {
        val enabled = host.enabled(Option.VideoColor)
        val previous = applied[owner]
        if (previous == enabled || (previous == null && !enabled)) {
            applied[owner] = enabled
            return
        }
        refresh.invoke(owner)
    }

    fun refreshAll() {
        discover()
        queues.scheduleAll()
    }
}

private class VideoAssistantThermalController(private val host: AppHost, private val type: Class<*>) {
    private class Scope(val owner: Any, val bypassSr: Boolean, val bypassColor: Boolean)

    private val handlerField = type.slot("mColorHandler")
    private val contextField = type.slot("mContext")
    private val instanceMethod = type.method("getInstance")
    private val instanceField = type.field("sInstance")
    private val switchChanged = checkNotNull(type.declares("onVaSwitchChanged", UNIT, Uri::class.java))
    private val readSwitch = checkNotNull(type.declares("getSwitchValue", INT, TEXT))
    private val scope = ThreadLocal<Scope>()
    private val queues = OwnerQueues(host, "refresh video assistant thermal", ::refreshOwner)

    fun install() = with(host) {
        around(readSwitch) { call ->
            val actual = call.proceed() as Int
            val active = scope.get()
            if (active == null || active.owner !== call.thisObject) actual
            else videoAssistantSwitchValue(call.getArg(0) as? String, actual, active.bypassSr, active.bypassColor)
        }
        around(switchChanged) { call ->
            val owner = call.thisObject ?: return@around call.proceed()
            remember(owner)
            val bypassSr = enabled(Option.SuperResolution)
            val bypassColor = enabled(Option.VideoColor)
            if ((!bypassSr && !bypassColor) || scope.get() != null) return@around call.proceed()
            val thermalActive = runCatching { readSwitch.invoke(owner, VIDEO_SR_THERMAL_KEY) == 1 }.getOrDefault(false)
            if (!thermalActive) return@around call.proceed()
            scope.during(Scope(owner, bypassSr, bypassColor)) { call.proceed() }
        }
        type.declares("onSetUp", UNIT, Context::class.java, INT)?.let { setup ->
            after(setup) { call, _ -> call.thisObject?.let(::remember) }
        }
        type.declares("onTearDown", UNIT)?.let { close ->
            after(close) { call, _ -> call.thisObject?.let(queues::detach) }
        }
        deopt(VIDEO_ASSISTANT, "onVaSwitchChanged", "resolvePreferredVaColorMode")
        type(VIDEO_ASSISTANT + "\$VideoAssistantHandler")?.declaredMethods?.forEach(::deoptimize)
        discover()
    }

    private fun remember(owner: Any) {
        queues.track(owner, handlerField.get(owner) as? Handler)
    }

    private fun discover() {
        val instance = runCatching {
            instanceMethod?.invoke(null) ?: instanceField?.get(null)
        }.getOrNull() ?: return
        if (type.isInstance(instance)) remember(instance)
    }

    private fun refreshOwner(owner: Any) {
        if (contextField.get(owner) == null) return
        switchChanged.invoke(owner, Settings.Secure.getUriFor(VIDEO_SR_THERMAL_KEY))
    }

    fun refreshAll() {
        discover()
        queues.scheduleAll()
    }
}
