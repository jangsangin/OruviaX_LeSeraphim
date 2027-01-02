package com.mi.oruviax.launcher.motion

import android.content.Intent
import android.graphics.RectF
import android.view.View
import com.mi.oruviax.launcher.icons.*
import com.mi.oruviax.launcher.layout.*
import java.lang.reflect.Field
import java.util.IdentityHashMap
import java.util.WeakHashMap

private fun RectF.area() = width().toDouble() * height()

/** Only the forces belonging to this particular rect animation may see the new profile.
 * The launcher can create unrelated springs on the same thread while initializing a transition. */
internal class SpringTracks(private val host: MotionHost) {
    private val owner = host.spring
    private val groups = owner.declaredFields.groupBy { it.type }
    private val forces = groups.entries.single { (type, fields) ->
        fields.size in 5..9 && !type.isPrimitive && type.declaredMethods.count {
            it.returnType == VOID && it.parameterTypes.singleOrNull() == FLOAT
        } == 2
    }
    private val force = forces.key
    private val group = groups.entries.singleOrNull { (type, fields) ->
        fields.size == forces.value.size && !type.isPrimitive &&
            type.declaredFields.count { it.type == String::class.java } == 1 &&
            type.declaredFields.count { it.type == force } == 1
    }
    private val axes = (group ?: forces).value.onEach { it.isAccessible = true }
    private val label = group?.key?.unique(String::class.java)
    private val link = group?.key?.unique(force)
    private val damp = host.resolve(force, "setDampingRatio", "b", "Damping ratio must be non-negative", FLOAT)
    private val stiffness = host.resolve(force, "setStiffness", "c", "Spring stiffness constant must be positive", FLOAT)
    private val position = runCatching { group?.key?.typed(FLOAT, "mValue", "value", "a") }.getOrNull()
    private val velocity = runCatching { group?.key?.typed(FLOAT, "mVelocity", "velocity", "b") }.getOrNull()
    private val goal = runCatching { force.typed(java.lang.Double.TYPE, "mFinalPosition", "finalPosition", "i") }.getOrNull()
    private val initialSpeeds = if (host.direct) listOf("k", "s", "A", "K", "S", "a0", "j0")
        .mapNotNull { owner.field(it)?.takeIf { f -> f.type == FLOAT } } else emptyList()
    private val tune = ThreadLocal<IdentityHashMap<Any, Spring>>()
    private val request = ThreadLocal<Long>()
    private val live = WeakHashMap<Any, Flight>()
    private var epoch = 0L
    @Volatile private var installed = false

    internal class Flight(val settings: MotionSettings, var trip: Trip) {
        var row = 0.5
        var targetSize = TargetSize.Icon
        var widget = false
        var stale = false
        var clearVelocity = false
        var initialized = false
        var skip = false
        var changedDirection = false
        fun profile() = Timing(settings, trip, row, !stale, targetSize, widget)
    }

    private fun route(value: Any) = Trip.of(host.kind.get(value))
    private fun rect(field: Field?, value: Any) = field?.get(value) as? RectF ?: RectF()

    private fun create(value: Any, trip: Trip): Flight {
        val flight = Flight(host.config, trip)
        val start = rect(host.current, value)
        val end = rect(host.target, value)
        val window = if (trip == Trip.Launch) end else start
        val icon = if (trip == Trip.Launch) start else end
        if (!window.isEmpty && !icon.isEmpty && icon.centerY().isFinite()) {
            flight.row = ((icon.centerY() - window.top) / window.height()).toDouble().coerceIn(0.0, 1.0)
            if (window.width() > 0f) {
                flight.targetSize = TargetSize.of(
                    icon.width().toDouble() / window.width(),
                    icon.height().toDouble() / window.width(),
                    false
                )
            }
        }
        if (trip == Trip.Swipe) {
            val creating = request.get()
            flight.stale = creating != null && creating != epoch
        }
        live[value] = flight
        return flight
    }

    @Synchronized fun bindRoute(
        value: Any,
        trip: Trip,
        row: Double?,
        targetSize: TargetSize?,
        widget: Boolean,
        skip: Boolean,
    ): Flight {
        val active = live[value] ?: create(value, trip)
        if (trip == Trip.Launch) expire(value)
        if (!active.changedDirection) active.trip = trip
        if (row != null && row.isFinite()) active.row = row.coerceIn(0.0, 1.0)
        if (targetSize != null) active.targetSize = targetSize
        active.widget = widget
        active.skip = skip
        if (active.trip == Trip.Swipe && request.get() != null) {
            active.stale = request.get() != epoch
        }
        if (active.initialized && !skip) write(value, active, false)
        return active
    }

    private inline fun channels(value: Any, timing: Timing, action: (Any, Any, Spring) -> Unit) {
        for (entry in axes) {
            val axis = entry.get(value) ?: continue
            // Older builds expose the forces directly, without the labelled axis objects.
            if (link == null || label == null) {
                action(axis, axis, timing.position)
                continue
            }
            val target = link.get(axis) ?: continue
            val spec = when (label.get(axis) as? String) {
                "centerX", "centerY", "rectY", "x", "y" -> timing.position
                "width", "height", "scale", "radio", "ratio" -> timing.size
                "radius" -> timing.warpSpring
                // Keep native alpha and rotation springs intact so window/icon handoff stays crisp.
                "alpha", "rotate", "rotation" -> continue
                else -> timing.body
            }
            action(axis, target, spec)
        }
    }

    private fun write(value: Any, state: Flight, stop: Boolean) {
        if (!state.initialized || state.skip || !host.enabled) return
        tune.scoped(null) {
            channels(value, state.profile()) { axis, force, spec ->
                damp.invoke(force, spec.damping.toFloat())
                stiffness.invoke(force, spec.stiffness)
                if (stop) velocity?.setFloat(axis, 0f)
                else if (state.trip == Trip.Launch) limitVelocity(axis, force, spec)
            }
        }
    }

    private fun limitVelocity(axis: Any, force: Any, spec: Spring) {
        val end = goal?.getDouble(force) ?: return
        val current = position?.getFloat(axis) ?: return
        val speed = velocity?.getFloat(axis) ?: return
        val max = ((end - current) * spec.omega).toFloat()
        if (!speed.isFinite() || !max.isFinite()) return
        velocity.setFloat(axis, speed.coerceIn(minOf(max, 0f), maxOf(max, 0f)))
    }

    @Synchronized private fun setup(value: Any, init: Boolean): IdentityHashMap<Any, Spring>? {
        val state = live[value] ?: create(value, route(value) ?: return null)
        if (state.skip) return null
        if (init && state.clearVelocity) {
            initialSpeeds.forEach { it.setFloat(value, 0f) }
            state.clearVelocity = false
        }
        val changes = IdentityHashMap<Any, Spring>(axes.size)
        channels(value, state.profile()) { _, target, spec -> changes[target] = spec }
        return changes
    }

    @Synchronized private fun expire(except: Any? = null) {
        epoch++
        for ((value, active) in live) {
            if (value === except || active.trip != Trip.Swipe || active.stale) continue
            active.stale = true
            write(value, active, true)
        }
    }

    @Synchronized private fun reverse(value: Any, open: Boolean, copied: Boolean) {
        val trip = if (open) Trip.Launch else Trip.Swipe
        val active = live[value] ?: create(value, trip)
        if (open) expire(value)
        active.trip = trip
        active.changedDirection = true
        active.stale = false
        active.clearVelocity = copied
        if (!copied) write(value, active, open)
        host.renderer?.redirect(value, active)
    }

    private fun handoffs() = with(host) {
        val base = spring
        for (method in base.declaredMethods) {
            val p = method.parameterTypes
            val copy = method.returnType == base && p.size >= 7 && p.take(3) == listOf(RectF::class.java, FLOAT, FLOAT)
                && p.takeLast(4).all { it == BOOL }
            val redirect = method.returnType == VOID && p.contentEquals(arrayOf(RectF::class.java, FLOAT))
            if (!copy && !redirect) continue
            around(method) { call ->
                val value = call.thisObject ?: return@around call.proceed()
                val next = call.getArg(0) as? RectF ?: return@around call.proceed()
                if (!enabled || next.isEmpty) return@around call.proceed()
                val change = synchronized(this@SpringTracks) {
                    val state = live[value]
                    val before = rect(target, value).area()
                    val original = rect(current, value).area()
                    val after = next.area()
                    when {
                        before <= 0 || original <= 0 || state?.skip == true -> null
                        (state?.trip ?: route(value)) == Trip.Swipe && after > 4 * before && after >= .75 * original -> true
                        !copy && state?.trip == Trip.Launch && after < before * .5 -> false
                        else -> null
                    }
                }
                val result = call.proceed()
                if (change != null) bind("redirect rect spring") {
                    if (!copy) reverse(value, change, false) else if (result != null) reverse(result, change, true)
                }
                result
            }
            optimizeCaller(method)
        }
        bind("in-place launch") {
            val action = names?.let { type(it.reverse) }?.takeIf { it.declaredFields.any { field -> field.type == base } }
                ?: symbols.owner("reverseToOpen, curRectF: ")
            val owner = action.unique(base)
            val run = action.getDeclaredMethod("run")
            around(run) { call ->
                if (enabled) bind("reverse closing animation") reverseCall@{
                    val value = owner.get(call.thisObject) ?: return@reverseCall
                    if (synchronized(this@SpringTracks) {
                        val state = live[value]
                        state != null && state.trip == Trip.Swipe && !state.skip
                    })
                        reverse(value, true, false)
                }
                call.proceed()
            }
        }
    }

    private fun lifecycle() = with(host) {
        for (name in listOf("SwipeToHomeAnimCreator", "SwipeToClientHomeAnimCreator")) {
            val creator = type(ANIM + "engine.creator." + name) ?: continue
            for (method in creator.methodsNamed("create").filter { it.parameterTypes.lastOrNull() == View::class.java }) {
                around(method) { call ->
                    if (!enabled) call.proceed() else request.scoped(synchronized(this@SpringTracks) { epoch }) { call.proceed() }
                }
            }
        }
        val launcher = require(LAUNCHER)
        for (method in launcher.methodsNamed("startActivitySafely", "onPause", "onStop", "onResume", "onWindowFocusChanged")) {
            val launch = method.name == "startActivitySafely"
            if (launch && method.parameterTypes.take(2) != listOf(View::class.java, Intent::class.java)) continue
            around(method) { call ->
                if (!enabled) return@around call.proceed()
                val gaining = method.name == "onResume" || method.name == "onWindowFocusChanged" && call.getArg(0) == true
                if (!gaining) bind("interrupt return bounce") { expire() }
                val result = call.proceed()
                if (method.name == "onStop") bind("sweep settled surfaces") {
                    renderer?.scheduleIdleSweep()
                }
                result
            }
        }
    }

    fun install() = with(host) {
        val init = resolve(spring, "initAllAnimations", "E", "initAllAnimations #")
        val update = resolve(spring, "updateSpringParam", "H", "updateSpringParam")
        for (method in listOf(damp, stiffness)) {
            around(method) { call ->
                val spec = tune.get()?.get(call.thisObject) ?: return@around call.proceed()
                call.proceed(arrayOf(if (method == damp) spec.damping.toFloat() else spec.stiffness))
            }
        }
        check(host.installed(damp, stiffness))
        for (method in listOf(init, update)) {
            around(method) { call ->
                val value = call.thisObject
                if (!this@SpringTracks.installed || !enabled || value == null) return@around call.proceed()
                val map = setup(value, method == init)
                val result = tune.scoped(map) { call.proceed() }
                if (method == init && map != null) bind("initialize spring velocity") {
                    synchronized(this@SpringTracks) {
                        val active = live[value] ?: return@synchronized
                        active.initialized = true
                        if (active.stale || active.trip == Trip.Launch) write(value, active, active.stale)
                    }
                }
                result
            }
            optimizeCaller(method)
        }
        check(host.installed(init, update))
        bind("transition reversal") { handoffs() }
        bind("home gesture lifecycle") { lifecycle() }
        bind("transition finish") { finishHooks() }
        this@SpringTracks.installed = true
    }

    private fun finishHooks() = with(host) {
        val cancel = resolve(spring, "cancel", "e", " request cancel")
        val forceEnd = runCatching { resolve(spring, "end", "D", " request end.") }.getOrNull()
        val end = resolve(spring, "maybeEnd", "q", " maybeEnd, animRunning: ")
        val running = spring.method("isRunning") ?: spring.method("n")?.takeIf { direct && it.returnType == BOOL }
            ?: symbols.data(end).invokes.distinctBy { it.descriptor }.single {
                it.className == spring.name && it.paramCount == 0 && it.returnTypeName == "boolean"
            }.getMethodInstance(loader).apply { isAccessible = true }
        val extra = runCatching { resolve(spring, "onAnimationEnded", "r", " onAnimationEnded") }.getOrNull()
        for (method in listOfNotNull(cancel, forceEnd, end, extra).distinct()) {
            around(method) { call ->
                val value = call.thisObject ?: return@around call.proceed()
                val previous = synchronized(this@SpringTracks) { live[value] }
                val result = call.proceed()
                if (previous != null) bind("end transition") {
                    val cancelled = method == cancel || method == forceEnd || spring.field("mIsCancel", "E0")?.get(value) == true
                    if (cancelled || running.invoke(value) != true) {
                        val release = synchronized(this@SpringTracks) {
                            if (live[value] !== previous) false else { live.remove(value); true }
                        }
                        if (release) renderer?.finish(value, previous, cancelled)
                    }
                }
                result
            }
        }
    }

    @Synchronized fun reset() { live.clear(); epoch++ }
}
