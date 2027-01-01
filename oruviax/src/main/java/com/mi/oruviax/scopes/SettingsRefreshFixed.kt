package com.mi.oruviax.scopes

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.SparseArray
import android.view.Display
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.slot

internal data class FixedSelection(val hz: Int, val rates: List<Float>) {
    val physical = rates.toFloatArray()
}

private val sceneVotes = intArrayOf(121, 130, 140, 150)
private val limitVotes = intArrayOf(50, 60, 67, 70, 80, 110, 120)

/** Resolve all safety inputs before binding any of the rate pickers. */
internal class SettingsRefreshFixed(private val host: AppHost, private val owner: Any) {
    private val policy = owner.javaClass
    private val core = checkNotNull(policy.slot("mCore").get(owner))
    private val lock = checkNotNull(policy.slot("mLock").get(owner))
    private val info = policy.slot("mDisplayInfo")
    private val state = info.type.slot("state")
    private val votes = core.javaClass.slot("mActiveVotes")
    private val rate = host.require(REFRESH_WM + "OplusRefreshRateCore\$Vote").slot("mRefreshRate")
    private val adfr = policy.field("mAdfrV32Controller")
    private val settings = policy.slot("mSettingsObserver")
    private val pwm = settings.type.slot("mDisplayPwmStatus")
    private val pencil = settings.type.slot("mIpePencilState")
    private val dc = host.require(REFRESH_WM + "OplusRefreshRateDCController")
    private val controller = checkNotNull(dc.method("getInstance")?.invoke(null))
    private val limit = dc.slot("mLimitMaxRefrashRateId", "mLimitMaxRefreshRateId")
    private val primary = ThreadLocal<Boolean>()
    private var idle: RefreshIdle? = null
    @Volatile var selection: FixedSelection? = null
        private set

    fun select(next: FixedSelection?) {
        if (next == selection) return
        selection = next
        if (next == null) idle?.request(false)
    }

    private fun current(source: SparseArray<*>? = null): Float {
        val selected = selection ?: return 0f
        val result = synchronized(lock) {
            if (state.getInt(info.get(owner)) != Display.STATE_ON) return@synchronized 0f
            val observer = settings.get(owner) ?: return@synchronized 0f
            if (limit.getInt(controller) > 0 || pwm.getInt(observer) == 1 || pencil.getInt(observer) == 1)
                return@synchronized 0f
            val active = source ?: votes.get(core) as? SparseArray<*> ?: return@synchronized 0f
            // The panel's exact AOD, fingerprint and test modes take precedence.
            if (sceneVotes.any { active[it] != null }) return@synchronized 0f
            var cap = Float.POSITIVE_INFINITY
            for (id in limitVotes) {
                val vote = active[id] ?: continue
                val upper = rate.getFloat(vote)
                if (!upper.isFinite() || upper <= 0f) return@synchronized 0f
                cap = minOf(cap, upper)
            }
            limitedRefresh(selected.hz, selected.physical, cap)
        }
        // Never enter the external display service synchronously from the WM lock.
        if (selection !== selected) return 0f
        idle?.request(result > 0)
        return result
    }

    fun install() = with(host) {
        val pick = checkNotNull(policy.declares("getPreferredModeId", INT, FLOAT, INT))
        val perfect = checkNotNull(core.javaClass.declares("getPerfectRefreshRate", FLOAT, SparseArray::class.java, INT, BOOL))
        val min = checkNotNull(policy.declares("getPreferredMinRefreshRate", FLOAT, FLOAT))
        val max = checkNotNull(policy.declares("getPreferredMaxRefreshRate", FLOAT, FLOAT))
        around(pick) { call ->
            if (selection == null || call.thisObject !== owner) call.proceed()
            else primary.during(true) { call.proceed() }
        }
        around(perfect) { call ->
            val result = call.proceed()
            if (selection == null || primary.get() != true || call.thisObject !== core) result
            else current(call.getArg(0) as? SparseArray<*>).takeIf { it > 0 } ?: result
        }
        for (method in listOf(min, max)) around(method) { call ->
            val result = call.proceed()
            if (call.thisObject !== owner) result else current().takeIf { it > 0 } ?: result
        }
        check(installed(pick, perfect, min, max))
        policy.declares("applyVrrScene", UNIT, INT, Display.Mode::class.java, BOOL)?.let { method ->
            around(method) { call ->
                if (call.thisObject === owner && current() > 0f)
                    call.proceed(arrayOf(call.getArg(0), call.getArg(1), true))
                else call.proceed()
            }
        }
        if (adfr != null) {
            fun applies(instance: Any?) = instance != null && selection != null &&
                adfr.get(owner) === instance && current() > 0f
            adfr.type.declares("setAdfrDirectorState", UNIT, INT)?.let { method ->
                around(method) { call ->
                    if (applies(call.thisObject)) call.proceed(arrayOf(1)) else call.proceed()
                }
            }
            val mode = Display.Mode::class.java
            adfr.type.declares("adjustFrtcModeIfNeed", mode, mode, BOOL, INT)?.let { method ->
                around(method) { call ->
                    if (applies(call.thisObject)) call.proceed(arrayOf(call.getArg(0), call.getArg(1), 2))
                    else call.proceed()
                }
            }
        }
        bind("display idle output") { idle = RefreshIdle(host) { selection != null }.also { it.install() } }
    }
}

private const val VRR = "com.oplus.vrr."

/** Keep the OEM's stored state intact. Apply a copy only to the outgoing display configuration. */
private class RefreshIdle(private val host: AppHost, private val selected: () -> Boolean) {
    private val main = Handler(Looper.getMainLooper())
    private val service = host.require(VRR + "OPlusRefreshRateService")
    private val default = checkNotNull(service.method("getDefault"))
    private val external = service.slot("mExternalRefreshRateManager")
    private val manager = host.require(VRR + "OPlusExternalRefreshRateManager")
    private val screen = manager.slot("mScreenState")
    private val pause = manager.slot("mTouchIdleShouldPause")
    private val rebuild = checkNotNull(manager.method("handleTouchIdleConfig", BOOL))
    private val bean = host.require(VRR + "bean.TouchIdleBean")
    private val copy = bean.getDeclaredConstructor(bean).apply { isAccessible = true }
    private val switches = listOf("setEnable", "setHwEnable", "setSwEnable", "setAdfrEnable").map {
        checkNotNull(bean.declares(it, UNIT, BOOL))
    }
    private val sf = host.require(VRR + "OPlusSurfaceFlingerController")
    private val controller = checkNotNull(sf.method("getInstance")?.invoke(null))
    private val send = checkNotNull(sf.declares("setTouchIdleConfig", UNIT, bean))
    private val suspendIdle = checkNotNull(sf.declares("setTouchIdleShouldPause", UNIT, BOOL))
    @Volatile private var owner: Any? = null
    @Volatile private var requested = false

    private val replay = Runnable {
        host.bind("replay display idle mode") {
            val local = default.invoke(null)?.takeIf(service::isInstance) ?: return@bind
            val current = external.get(local)?.takeIf(manager::isInstance) ?: return@bind
            owner = current
            suspendIdle.invoke(controller, pause.getBoolean(current))
            rebuild.invoke(current, false)
            suspendIdle.invoke(controller, pause.getBoolean(current))
        }
    }

    private fun schedule() {
        main.removeCallbacks(replay)
        main.post(replay)
    }

    fun request(active: Boolean) {
        if (active == requested) return
        requested = active
        schedule()
    }

    private fun applies(instance: Any?): Boolean {
        val current = owner ?: return false
        return requested && selected() && instance === controller && screen.getInt(current) == Display.STATE_ON
    }

    fun install() = with(host) {
        around(send) { call ->
            val config = call.getArg(0)
            if (config == null || !applies(call.thisObject)) call.proceed()
            else {
                val clone = copy.newInstance(config)
                switches.forEach { it.invoke(clone, false) }
                call.proceed(arrayOf(clone))
            }
        }
        around(suspendIdle) { call ->
            if (applies(call.thisObject)) call.proceed(arrayOf(true)) else call.proceed()
        }
        check(installed(send, suspendIdle))
        manager.declares("screenStateChange", UNIT, INT)?.let { event ->
            after(event) { call, _ -> if (requested && call.thisObject === owner) schedule() }
        }
        service.declares("publish", UNIT, Context::class.java)?.let { event ->
            after(event) { _, _ -> if (requested) schedule() }
        }
    }
}
