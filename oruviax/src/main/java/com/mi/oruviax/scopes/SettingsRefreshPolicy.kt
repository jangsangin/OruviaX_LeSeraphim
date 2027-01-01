package com.mi.oruviax.scopes

import android.content.Context
import android.database.ContentObserver
import android.graphics.Point
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.slot
import kotlin.math.abs

internal const val REFRESH_WM = "com.android.server.wm."
private const val RESOLUTION = "oplus_customize_screen_resolution_adjust"
private const val EXTREME = 8

internal fun AppHost.observeRefreshPolicy() {
    val policy = require(REFRESH_WM + "OplusRefreshRatePolicyImpl")
    val ready = checkNotNull(policy.declares("onSystemReady", UNIT))
    val display = policy.slot("mDisplayId")
    val context = policy.slot("mContext")
    var observer: RefreshObserver? = null
    after(ready) { call, _ ->
        val owner = call.thisObject ?: return@after
        if (display.getInt(owner) != Display.DEFAULT_DISPLAY) return@after
        val ctx = context.get(owner) as? Context ?: return@after
        val main = Handler(Looper.getMainLooper())
        main.post {
            if (observer?.owner === owner) return@post
            bind("primary refresh policy") {
                observer?.stop()
                observer = RefreshObserver(this, owner, ctx, main).also { it.start() }
            }
        }
    }
    check(installed(ready))
    // Register once at host attachment. UI writes and OEM mode changes have independent sources.
    onConfigChange { old, next ->
        if (old.on(Option.UnlockRefresh) != next.on(Option.UnlockRefresh) ||
            old.on(Option.FixedRefresh) != next.on(Option.FixedRefresh)) {
            val reset = !old.on(Option.UnlockRefresh) && next.on(Option.UnlockRefresh)
            Handler(Looper.getMainLooper()).post { observer?.update(reset) }
        }
    }
}

private class RefreshObserver(
    private val host: AppHost,
    val owner: Any,
    context: Context,
    private val main: Handler,
) : ContentObserver(main) {
    private val resolver = context.contentResolver
    private val policy = owner.javaClass
    private val info = policy.slot("mDisplayInfo")
    private val service = policy.slot("sService")
    private val modes = info.type.slot("supportedModes")
    private val displayState = info.type.slot("state")
    private val resolutionUri = Settings.Secure.getUriFor(RESOLUTION)
    private val refresh = Runnable { update() }
    private val settle = Runnable { update() }
    private var listening = false
    private var closed = false
    private var extreme: ExtremeRefresh? = null
    private var fixed: SettingsRefreshFixed? = null

    fun start() = update()

    override fun onChange(selfChange: Boolean, uri: Uri?) {
        if (closed) return
        main.removeCallbacks(refresh)
        main.post(refresh)
        if (uri == resolutionUri) {
            // The display service finishes the physical switch later than Settings.Secure.
            main.removeCallbacks(settle)
            main.postDelayed(settle, 1500)
        }
    }

    fun stop() {
        closed = true
        main.removeCallbacks(refresh)
        main.removeCallbacks(settle)
        if (listening) resolver.unregisterContentObserver(this)
        fixed?.select(null)
        extreme?.target = null
    }

    private fun watch(active: Boolean) {
        if (listening == active) return
        if (active) {
            try {
                for (uri in listOf(Settings.Global.getUriFor("low_power"), Settings.Secure.getUriFor(REFRESH_MODE),
                        Settings.Secure.getUriFor(REFRESH_CHOICE), resolutionUri)) {
                    resolver.registerContentObserver(uri, false, this)
                }
            } catch (error: Throwable) {
                resolver.unregisterContentObserver(this)
                throw error
            }
        } else resolver.unregisterContentObserver(this)
        listening = active
    }

    private fun initialize() {
        val mode = Settings.Secure.getInt(resolver, REFRESH_MODE, -1)
        val choice = Settings.Secure.getInt(resolver, REFRESH_CHOICE, -1)
        val change = initialRefreshChoice(mode, choice) ?: return
        if (!host.enabled(Option.UnlockRefresh)) return
        if (choice != change.choice && !Settings.Secure.putInt(resolver, REFRESH_CHOICE, change.choice)) return
        change.mode?.let { if (Settings.Secure.getInt(resolver, REFRESH_MODE, -1) == mode)
            Settings.Secure.putInt(resolver, REFRESH_MODE, it) }
    }

    private fun physicalRates(): FloatArray {
        val display = info.get(owner) ?: return floatArrayOf()
        val controller = service.get(owner) ?: return floatArrayOf()
        val size = controller.javaClass.method("getCurrentResolution")?.invoke(controller) as? Point
            ?: return floatArrayOf()
        val supported = modes.get(display) as? Array<*> ?: return floatArrayOf()
        return supported.filterIsInstance<Display.Mode>()
            .filter { it.physicalWidth == size.x && it.physicalHeight == size.y }
            .map { it.refreshRate }.distinct().sorted().toFloatArray()
    }

    fun update(reset: Boolean = false) {
        if (closed) return
        val unlock = host.enabled(Option.UnlockRefresh)
        val pin = host.enabled(Option.FixedRefresh)
        var extremeTarget: RefreshTarget? = null
        var fixedTarget: FixedSelection? = null
        host.bind("refresh mode selection") {
            watch(unlock || pin)
            if (!listening) return@bind
            if (unlock && reset) host.bind("refresh selection reset") { initialize() }
            if (Settings.Global.getInt(resolver, "low_power", 0) != 0) return@bind
            val mode = Settings.Secure.getInt(resolver, REFRESH_MODE, -1)
            val hz = selectedRefresh(mode, Settings.Secure.getInt(resolver, REFRESH_CHOICE, -1))
            if (hz <= 0 || !(pin || mode == EXTREME)) return@bind
            val rates = physicalRates()
            if (!rates.supportsRefresh(hz)) return@bind
            if (unlock && mode == EXTREME && hz > 120) host.bind("extreme rate ID") {
                if (extreme == null) host.bindFeature("extreme rate slots", Option.UnlockRefresh) {
                    extreme = ExtremeRefresh(host, owner) {
                        displayState.getInt(info.get(owner)) == Display.STATE_ON
                    }.also { it.install() }
                }
                extremeTarget = extreme?.resolve(hz)
            }
            if (pin) {
                if (fixed == null) host.bindFeature("fixed physical rate", Option.FixedRefresh) {
                    fixed = SettingsRefreshFixed(host, owner).also { it.install() }
                }
                fixedTarget = FixedSelection(hz, rates.toList())
            }
        }
        val changed = extreme?.target != extremeTarget || fixed?.selection != fixedTarget
        extreme?.target = extremeTarget
        fixed?.select(fixedTarget)
        if (changed) host.bind("reapply refresh policy") {
            val configs = policy.slot("mConfigs").get(owner) ?: return@bind
            val listener = configs.javaClass.method("getConfigListChangeListener")?.invoke(configs) ?: return@bind
            listener.javaClass.method("onConfigListChange")?.invoke(listener)
        }
    }
}

private data class RefreshTarget(val id: Int, val hz: Float, val lower: Set<Int>)

private class ExtremeRefresh(private val host: AppHost, private val owner: Any, private val awake: () -> Boolean) {
    private val utils = host.require(REFRESH_WM + "OplusRefreshRateUtils")
    private val idByRate = checkNotNull(utils.declares("getRefreshRateIdByRate", INT, FLOAT))
    private val rateById = checkNotNull(utils.declares("getRefreshRateById", FLOAT, INT))
    private val index = checkNotNull(utils.declares("getSettingModeIndex", INT, INT)).invoke(null, EXTREME) as Int
    @Volatile var target: RefreshTarget? = null

    fun resolve(hz: Int): RefreshTarget? {
        if (index !in 1..7) return null
        val id = idByRate.invoke(null, hz.toFloat()) as Int
        if (id <= 0) return null
        val official = rateById.invoke(null, id) as Float
        if (!official.isFinite() || official <= 120f || abs(official - hz) >= 1f) return null
        val lower = (1..8).filterTo(linkedSetOf()) {
            val other = runCatching { rateById.invoke(null, it) as Float }.getOrNull()
            other != null && other >= 120 && other + .5f < official
        }
        return RefreshTarget(id, official, lower)
    }

    fun install() = with(host) {
        val configs = require(REFRESH_WM + "OplusRefreshRateConfigs")
        val primaryConfigs = owner.javaClass.slot("mConfigs").get(owner)
        val defaults = checkNotNull(configs.declares("getDefaultRateId", INT, INT))
        val maximum = checkNotNull(configs.declares("getDefaultMaxRate", FLOAT))
        val preferred = require(REFRESH_WM + "OplusRefreshRateConstants\$PreferredRefreshRateData")
        val choices = listOfNotNull(preferred.declares("getPreferredRefreshRateId", INT, INT),
            preferred.declares("getPreferredRefreshRateId", INT, INT, INT))
        check(choices.isNotEmpty())
        for (method in choices) around(method) { call ->
            val original = call.proceed()
            val choice = target ?: return@around original
            if (call.getArg(method.parameterCount - 1) == index &&
                (method.parameterCount == 1 || call.getArg(0) == 0) &&
                original is Int && original in choice.lower) choice.id else original
        }
        around(defaults) { call ->
            val original = call.proceed()
            val choice = target ?: return@around original
            if (call.thisObject === primaryConfigs && call.getArg(0) == EXTREME &&
                original is Int && original in choice.lower) choice.id else original
        }
        around(maximum) { call ->
            val original = call.proceed()
            val choice = target ?: return@around original
            if (call.thisObject === primaryConfigs && original is Float && original < choice.hz)
                choice.hz else original
        }
        check(installed(defaults, maximum, *choices.toTypedArray()))
        bind("visible lock screen refresh") {
            val pick = require(REFRESH_WM + "OplusRefreshRatePolicyImpl\$PickRefreshRateData")
            val keyguard = pick.slot("mFocusFromKeyguard")
            val parent = pick.slot("this\$0")
            val last = pick.slot("mLastPickPreferredId")
            around(checkNotNull(pick.declares("getNormalModePickPreferredId", INT, INT))) { call ->
                val original = call.proceed()
                val choice = target ?: return@around original
                val data = call.thisObject
                if (original is Int && original in choice.lower && parent.get(data) === owner &&
                    keyguard.getBoolean(data) && awake()) {
                    last.setInt(data, choice.id)
                    choice.id
                } else original
            }
        }
    }
}
