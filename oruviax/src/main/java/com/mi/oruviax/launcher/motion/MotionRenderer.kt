package com.mi.oruviax.launcher.motion

import android.app.ActivityManager
import android.appwidget.AppWidgetHostView
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.view.SurfaceControl
import android.view.View
import com.mi.oruviax.launcher.icons.*
import com.mi.oruviax.launcher.layout.*
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.min

private typealias Flight = SpringTracks.Flight

internal class MotionRenderer(private val host: MotionHost, private val api: SurfaceApi) {
    private class Route(spring: Any, val flight: Flight, val id: Long, var anchor: Anchor?, val widget: Boolean) {
        val key = WeakReference(spring)
        val created = System.nanoTime()
        var timing = flight.profile()
        var model = WindowMotion()
        var start = 0L
        var last = 0L
        var task = -1
        var retired = false
        var revision = 0
        var lastLeash: SurfaceControl? = null
        val landing = IconLanding()
    }

    private class Icon(
        val surface: SurfaceControl,
        val tx: Tx,
        val transform: Matrix,
        val crop: Rect,
        val bufferWidth: Int,
        val bufferHeight: Int,
    ) {
        var alpha = Float.NaN
        var captured = false
        var property: Any? = null
        var cornerLimit = 0f
        var roundingMethod: java.lang.reflect.Method? = null
        var roundingArgs: Array<Any?>? = null
    }

    private class Frame(
        val route: Route,
        val helper: Any,
        val params: Any,
        val leash: SurfaceControl,
        val tx: Tx,
        val bounds: RectF,
        val screen: Rect,
        val task: Int,
        val now: Long,
        val icon: Icon?,
    ) {
        val revision = route.revision
        var property: Any? = null
        var radiusWeight = 0f
        var limit = 0f
        var deform: SurfaceDeform? = null
        var rounding = false

        fun radius(value: Float, maxRadius: Float = limit): Float {
            if (!value.isFinite() || radiusWeight <= 0f || maxRadius <= 0f) return value
            val native = value.coerceIn(0f, maxRadius)
            return native + (maxRadius - native) * radiusWeight
        }
    }

    private class Batch(val params: Any, val now: Long = System.nanoTime()) {
        var icon: Icon? = null
        var radiusWeight = 0f
    }

    private val lock = Any()
    private val ledger = SurfaceLedger(api)
    private val geometry = SurfaceGeometry()
    private val routes = WeakHashMap<Any, Route>()
    private val origins = WeakHashMap<Any, Anchor>()
    private var sequence = 0L
    private val fromView = ThreadLocal<Anchor>()
    private val current = ThreadLocal<Frame>()
    private val batch = ThreadLocal<Batch>()
    private val writingIcon = ThreadLocal<Icon>()
    private class Hold(val route: Route, val surface: SurfaceControl)
    private val holds = WeakHashMap<Tx, Hold>()
    @Volatile private var holding = false
    private val active get() = host.renderer === this && host.enabled

    fun install() {
        host.bind("app icon bounds") { captureSources() }
        host.around(api.register) { call ->
            if (active) host.bind("bind window animation") { attach(call.thisObject, call.getArg(0)) }
            call.proceed()
        }
        host.around(api.frame) { call ->
            val frame = if (active) runCatching { prepare(call) }.getOrNull() else null
            current.scoped(frame) { call.proceed() }
        }
        properties()
        check(host.installed(api.frame, api.register, api.setMatrix))
        host.optimizeCaller(api.frame)
        if (api.supportsDeform) {
            host.bind("paired app and icon layers") { icons() }
            host.bind("surface transaction guard") { transactionGuard() }
            host.bind("surface replay") { records() }
        }
        host.bind("static wallpaper during transitions") { wallpaper() }
    }

    private fun captureSources() {
        for (type in listOfNotNull(host.helper, host.type(HELPER + "V2"))) {
            for (method in type.methodsNamed("startAppLaunchWindowAnim", "startAppCloseWindowAnim")) {
                val index = method.parameterTypes.indexOfFirst { View::class.java.isAssignableFrom(it) }
                if (index < 0) continue
                host.around(method) { call ->
                    val view = call.getArg(index) as? View
                    if (!active || view == null || !view.isAttachedToWindow)
                        return@around call.proceed()
                    if (view is AppWidgetHostView && !host.config[MotionSwitch.Widgets])
                        return@around call.proceed()
                    val anchor = runCatching {
                        val box = Rect()
                        if (view !is AppWidgetHostView) {
                            view.javaClass.method("getIconBounds", Rect::class.java)?.invoke(view, box)
                        }
                        if (box.isEmpty) box.set(0, 0, view.width, view.height)
                        val location = IntArray(2)
                        view.getLocationOnScreen(location)
                        Anchor(
                            location[0] + box.exactCenterX(),
                            location[1] + box.exactCenterY(),
                            box.width().toFloat(),
                            box.height().toFloat()
                        ).takeUnless { box.isEmpty }
                    }.getOrNull()
                    fromView.scoped(anchor) { call.proceed() }
                }
            }
        }
        for (constructor in api.transform.declaredConstructors) host.after(constructor) { call, result ->
            val anchor = fromView.get() ?: return@after
            val helper = call.thisObject ?: result ?: return@after
            synchronized(lock) { origins[helper] = anchor }
        }
    }

    private fun attach(value: Any?, listener: Any?) {
        if (value == null || listener == null) return
        val path = api.paths.firstOrNull { it.owner.isInstance(listener) } ?: return
        val helper = path.transform.get(listener) ?: return
        val trip = Trip.of(api.kind.get(helper)) ?: return
        val screen = path.screen.get(listener) as? RectF ?: return
        val anchor = synchronized(lock) { origins.remove(helper) } ?: fromView.get() ?: path.icon(listener)
        val allowWidgets = host.config[MotionSwitch.Widgets]
        val isWidget = path.isWidget(listener)
        val skip = path.excluded(listener, allowWidgets)
        val row = if (anchor == null || screen.isEmpty) null else (anchor.y.toDouble() - screen.top) / screen.height()
        val targetSize = if (anchor == null || screen.isEmpty || screen.width() <= 0f) null else {
            TargetSize.of(
                anchor.width.toDouble() / screen.width(),
                anchor.height.toDouble() / screen.width(),
                isWidget
            )
        }
        // Do not acquire the spring registry from inside the renderer lock.
        val flight = host.springs.bindRoute(value, trip, row, targetSize, isWidget, skip)
        synchronized(lock) {
            if (!active) return
            val previous = routes[helper]
            if (previous != null && previous.flight === flight && !skip && !previous.retired) {
                previous.anchor = anchor ?: previous.anchor
                previous.timing = flight.profile()
                return
            }
            if (previous != null) retire(previous)
            if (skip) return
            val route = Route(value, flight, ++sequence, anchor, isWidget || targetSize != TargetSize.Icon)
            routes[helper] = route
            watch(route)
        }
    }

    private fun watch(route: Route) {
        ledger.schedule(1200L) {
            synchronized(lock) {
                if (route.retired) return@synchronized
                val now = System.nanoTime()
                val expired = if (route.last == 0L) now - route.created > 4_000_000_000L
                    else now - route.last > 650_000_000L
                if (expired || route.key.get() == null) retire(route)
                else watch(route)
            }
        }
    }

    private fun retire(route: Route) {
        if (route.retired) return
        route.retired = true
        routes.values.remove(route)
        route.landing.report(route.timing.trip)?.let { host.note(it) }
        saved.entries.removeAll { it.value.route === route }
        ledger.retire(route.id)
    }

    fun finish(value: Any, previous: Flight, cancelled: Boolean) = synchronized(lock) {
        val matching = routes.values.filter { it.key.get() === value && it.flight === previous }
        for (route in matching) retire(route)
    }

    fun redirect(value: Any, active: Flight) = synchronized(lock) {
        for (route in routes.values) if (route.key.get() === value && route.flight === active && !route.retired) {
            route.timing = active.profile()
            route.revision++
            route.start = 0L
            saved.entries.removeAll { it.value.route === route }
        }
    }

    fun scheduleIdleSweep() {
        ledger.schedule(260L) {
            synchronized(lock) {
                val now = System.nanoTime()
                val stale = routes.values.filter { it.retired || (it.last > 0L && now - it.last > 220_000_000L) }
                stale.forEach { retire(it) }
                val activeIds = routes.values.filterNot { it.retired }.mapTo(HashSet()) { it.id }
                ledger.sweepIdle(activeIds)
            }
        }
    }

    fun reset() = synchronized(lock) {
        routes.values.forEach { it.retired = true }
        routes.clear()
        origins.clear()
        saved.clear()
        holds.clear()
        holding = false
        ledger.release(null)
    }

    private fun prepare(call: Call): Frame? {
        val helper = call.thisObject ?: return null
        val params = call.getArg(0) ?: return null
        val tx = api.transaction(call.getArg(3))
        val targets = call.getArg(1) as? Array<*>
        val target = targets?.singleOrNull { it != null && api.match.invoke(helper, call.getArg(2), it) == true }
        val leash = target?.let { api.leash.get(it) as? SurfaceControl }

        fun clearAndReturn(): Frame? {
            if (tx != null && leash != null && leash.isValid && ledger.occupied) {
                synchronized(lock) { ledger.nativeMatrix(tx, leash) }
            }
            return null
        }

        val route = synchronized(lock) { routes[helper]?.takeUnless { it.retired } } ?: return clearAndReturn()
        if (api.rotation.getBoolean(params) || abs(api.angle?.getFloat(params) ?: 0f) > .001f) return clearAndReturn()
        if (target == null || leash == null || tx == null) return null
        if (api.mode.invoke(api.window.get(target)) != 1) return clearAndReturn()
        val bounds = call.getArg(5) as? RectF ?: return clearAndReturn()
        val screen = api.viewport.invoke(helper) as? Rect ?: return clearAndReturn()
        if (!leash.isValid || screen.isEmpty || bounds.isEmpty || !bounds.centerX().isFinite() ||
            !bounds.centerY().isFinite() || !bounds.height().isFinite()) return clearAndReturn()
        val task = (api.task.get(target) as? ActivityManager.RunningTaskInfo)?.taskId ?: -1
        val group = batch.get()
        val icon = group?.icon?.takeIf {
            it.captured && it.tx === tx && it.alpha.isFinite() && !it.crop.isEmpty && !api.same(it.surface, leash)
        }
        return Frame(route, helper, params, leash, tx, bounds, screen, task, group?.now ?: System.nanoTime(), icon)
    }

    private fun properties() {
        host.after(api.setMatrix) { call, _ ->
            val frame = current.get()
            val icon = writingIcon.get()
            if (frame == null && icon == null && !ledger.occupied) return@after
            val prop = call.thisObject ?: return@after
            val surface = api.surface.get(prop) as? SurfaceControl ?: return@after
            val matrix = call.getArg(0) as? Matrix ?: return@after
            if (icon != null && api.same(icon.surface, surface) && icon.transform === matrix) {
                icon.captured = true
                icon.property = prop
                if (ledger.occupied) synchronized(lock) { ledger.nativeMatrix(icon.tx, surface) }
                return@after
            }
            synchronized(lock) {
                if (frame != null && api.same(frame.leash, surface) && matrix === api.affine.get(frame.helper)) {
                    render(frame, prop, matrix)
                } else if (ledger.occupied) {
                    api.transaction(api.holder.get(prop))?.let { ledger.nativeMatrix(it, surface) }
                }
            }
        }
        for (method in api.rounding) host.around(method) { call ->
            val frame = current.get()
            if (frame != null && frame.property === call.thisObject && frame.radiusWeight > 0f && !frame.rounding) {
                val args = call.args.toTypedArray()
                args[0] = frame.radius(args[0] as Float)
                frame.rounding = true
                return@around try { call.proceed(args) } finally { frame.rounding = false }
            }
            val icon = writingIcon.get()
            val group = batch.get()
            if (icon != null && group != null && icon.property === call.thisObject) {
                val args = call.args.toTypedArray()
                val raw = args[0] as Float
                if (raw.isFinite()) {
                    icon.roundingMethod = method
                    icon.roundingArgs = args.copyOf()
                    if (group.radiusWeight > 0f && icon.cornerLimit > 0f) {
                        val native = raw.coerceIn(0f, icon.cornerLimit)
                        args[0] = native + (icon.cornerLimit - native) * group.radiusWeight
                        return@around call.proceed(args)
                    }
                }
            }
            call.proceed()
        }
    }

    /** Called after the native affine matrix is set but before its transaction is submitted. */
    private fun render(frame: Frame, property: Any, matrix: Matrix) {
        val route = frame.route
        fun bail() {
            ledger.clearIfOwned(frame.tx, frame.leash, route.id)
            frame.icon?.let { ledger.clearIfOwned(frame.tx, it.surface, route.id) }
        }
        if (!active || route.retired || route.revision != frame.revision || frame.now < route.last ||
            !ledger.permits(frame.leash, route.id)) {
            bail()
            return
        }
        val crop = api.crop.get(frame.helper) as? Rect
        if (crop == null || crop.isEmpty) {
            bail()
            return
        }
        val timing = route.timing
        if (route.last == 0L && frame.task >= 0) {
            val previous = routes.values.filter {
                it.id < route.id && it.task == frame.task && frame.now - it.last in 0L..120_000_000L
            }.maxByOrNull { it.last }
            if (previous != null && previous.timing.opening != timing.opening) {
                route.anchor = route.anchor ?: previous.anchor
                route.model = previous.model
                retire(previous)
            }
        }
        route.task = frame.task
        route.lastLeash = frame.leash
        if (route.start == 0L) route.start = frame.now
        route.last = frame.now
        land(frame)

        val anchor = route.anchor
        val screen = frame.screen
        val width = screen.width().toDouble()
        val height = screen.height().toDouble()
        val nativeSize = api.origin.getFloat(frame.params).toDouble()
        val h = anchor?.height?.toDouble()
            ?: nativeSize.takeIf { it in 0.015 * height..0.5 * height }
            ?: (0.065 * height)
        val w = anchor?.width?.toDouble() ?: h
        if (w <= 0 || h <= 0 || w >= width || h >= height) {
            bail()
            return
        }

        val scaleProgress = (height - frame.bounds.height()) / (height - h)
        val delta = height / width - h / w
        // Fixed aspect-ratio surfaces have no useful crop signal. Follow their real height.
        val progress = if (abs(delta) > 0.15) {
            val ratio = (height / width - crop.height().toDouble() / crop.width()) / delta
            val weight = smooth((0.22 - abs(ratio - scaleProgress)) / 0.15) *
                smooth(ratio / 0.03) * smooth((1.0 - ratio) / 0.03)
            scaleProgress + weight * (ratio - scaleProgress)
        } else scaleProgress
        val minimized = progress.coerceIn(0.0, 1.0)
        val x = anchor?.x?.toDouble() ?: (screen.exactCenterX() +
            (frame.bounds.centerX() - screen.exactCenterX()) / minimized.coerceAtLeast(0.20))
        val y = anchor?.y?.toDouble() ?: (screen.exactCenterY() +
            (frame.bounds.centerY() - screen.exactCenterY()) / minimized.coerceAtLeast(0.20))
        if (!minimized.isFinite() || !x.isFinite() || !y.isFinite()) {
            bail()
            return
        }

        frame.property = property
        frame.radiusWeight = timing.cornerWeight((frame.now - route.start) * 1e-9, minimized)
        frame.limit = min(crop.width(), crop.height()) * 0.5f
        batch.get()?.radiusWeight = frame.radiusWeight
        if (!api.supportsDeform) return

        val warp = route.model.sample(
            timing, minimized, frame.now,
            (x - w * 0.5 - screen.left) / width,
            2.0 * (y - screen.exactCenterY()) / height,
            w / width, h / width
        )

        val deform: SurfaceDeform? = if (warp == null) null else if (api.warpEffect != null) {
            val bufW = surfaceDim(frame.leash, api.width, screen.width()).coerceAtLeast(crop.right)
            val bufH = surfaceDim(frame.leash, api.height, screen.height()).coerceAtLeast(crop.bottom)
            geometry.windowBezier(bufW, bufH, crop, warp)?.let { SurfaceDeform.Bezier(it) }
                ?: geometry.windowMatrix(crop, warp)?.let { SurfaceDeform.Projective(it) }
        } else {
            geometry.windowMatrix(crop, warp)?.let { SurfaceDeform.Projective(it) }
        }

        ledger.apply(frame.tx, frame.leash, route.id, deform)
        frame.deform = deform

        val icon = frame.icon ?: return
        if (!timing.opening) {
            // The launcher's icon layer comes from a pool: take back what an opening left on it, then leave it alone.
            if (ledger.permits(icon.surface, route.id)) ledger.apply(frame.tx, icon.surface, route.id, null)
            return
        }
        if (frame.radiusWeight > 0f && icon.cornerLimit > 0f) {
            val prop = icon.property
            val rMethod = icon.roundingMethod
            val rArgs = icon.roundingArgs
            if (prop != null && rMethod != null && rArgs != null) {
                val raw = rArgs[0] as? Float
                if (raw != null && raw.isFinite()) {
                    val updated = rArgs.copyOf()
                    val native = raw.coerceIn(0f, icon.cornerLimit)
                    updated[0] = native + (icon.cornerLimit - native) * frame.radiusWeight
                    try { rMethod.invoke(prop, *updated) } catch (_: Throwable) {}
                }
            }
        }
        if (!ledger.permits(icon.surface, route.id)) return
        val iconDeform: SurfaceDeform? = if (timing.bend <= 0.0 || warp == null || deform == null) null else when (deform) {
            is SurfaceDeform.Bezier -> geometry.iconBezier(
                icon.bufferWidth, icon.bufferHeight, icon.crop, icon.transform, crop, matrix, warp
            )?.let { SurfaceDeform.Bezier(it) }
            is SurfaceDeform.Projective -> geometry.iconMatrix(icon.crop, icon.transform, matrix)
                ?.let { SurfaceDeform.Projective(it) }
        }
        ledger.apply(frame.tx, icon.surface, route.id, iconDeform)
    }

    /** Count the icon layer of a closing app and ask for it to be kept on the home screen once it should be seen. */
    private fun land(frame: Frame) {
        val route = frame.route
        val icon = frame.icon
        if (!route.landing.frame(route.timing.trip, icon?.alpha, (frame.now - route.start) / 1_000_000L) || icon == null) return
        holds[frame.tx] = Hold(route, icon.surface)
        holding = true
    }

    /** The launcher hides and detaches a used icon layer with its next drawn frame. While an app covers the home screen
     * that frame comes only when the app closes, after the layer was attached again for the way back. The layer then
     * stays away until the real icon returns at the end. Attach it in the same transaction that moves it. */
    private fun keepIcon(applier: Any?, tx: Tx) {
        val hold = holds.remove(tx) ?: return
        holding = holds.isNotEmpty()
        if (hold.route.retired || !active || !hold.surface.isValid) return
        val home = applier?.let { api.applierSurface?.get(it) } as? SurfaceControl ?: return
        if (!home.isValid) return
        tx.reparent(hold.surface, home).setVisibility(hold.surface, true)
        hold.route.landing.held()
    }

    private fun surfaceDim(sc: SurfaceControl, getter: java.lang.reflect.Method?, fallback: Int): Int {
        val v = runCatching { getter?.invoke(sc) as? Int ?: 0 }.getOrDefault(0)
        return if (v > 0) v else fallback
    }

    private fun icons() {
        val dispatch = api.dispatch()
        val iconApi = api.icon()
        host.around(dispatch) { call ->
            val params = call.getArg(2)
            if (params == null || !active) call.proceed()
            else batch.scoped(Batch(params)) { call.proceed() }
        }
        host.after(api.setAlpha) { call, _ ->
            val icon = writingIcon.get()
            if (icon == null && !ledger.occupied) return@after
            val layer = api.surface.get(call.thisObject) as? SurfaceControl ?: return@after
            if (icon != null && api.same(icon.surface, layer)) icon.alpha = call.getArg(0) as Float
            if (ledger.occupied) synchronized(lock) { ledger.nativeAlpha(layer) }
        }
        host.around(iconApi.update) { call ->
            val group = batch.get()
            if (group == null || group.params !== call.getArg(0)) return@around call.proceed()
            val layer = call.getArg(3) as? SurfaceControl ?: return@around call.proceed()
            val tx = api.transaction(call.getArg(4)) ?: return@around call.proceed()
            val transform = iconApi.affine.get(call.thisObject) as? Matrix ?: return@around call.proceed()
            val crop = iconApi.crop.get(call.thisObject) as? Rect ?: return@around call.proceed()
            val icon = Icon(layer, tx, transform, crop, 0, 0).apply {
                val w0 = surfaceDim(layer, api.width, crop.width())
                val h0 = surfaceDim(layer, api.height, crop.height())
                if (w0 > 0 && h0 > 0) cornerLimit = min(w0, h0) * 0.5f
            }
            val result = writingIcon.scoped(icon) { call.proceed() }
            if (icon.captured && layer.isValid && icon.alpha.isFinite()) {
                val rect = Rect(crop)
                val w = surfaceDim(layer, api.width, rect.right.coerceAtLeast(rect.width()))
                val h = surfaceDim(layer, api.height, rect.bottom.coerceAtLeast(rect.height()))
                if (rect.isEmpty && w > 0 && h > 0) rect.set(0, 0, w, h)
                val bw = w.coerceAtLeast(rect.right)
                val bh = h.coerceAtLeast(rect.bottom)
                group.icon = Icon(layer, tx, Matrix(transform), rect, bw, bh).also {
                    it.alpha = icon.alpha
                    it.captured = true
                    it.property = icon.property
                    it.cornerLimit = min(rect.width(), rect.height()) * 0.5f
                    it.roundingMethod = icon.roundingMethod
                    it.roundingArgs = icon.roundingArgs
                }
            }
            result
        }
        host.optimizeCaller(iconApi.update)
    }

    /** Neutralize stale deferred transactions right before they are merged into RenderThread or applied. */
    private fun transactionGuard() {
        for (method in api.applierMethods) {
            host.around(method) { call ->
                if (ledger.occupied || holding) {
                    val tx = api.transaction(call.getArg(0))
                    if (tx != null) synchronized(lock) {
                        ledger.sanitize(tx)
                        keepIcon(call.thisObject, tx)
                    }
                }
                call.proceed()
            }
        }
    }

    private fun wallpaper() {
        val method = api.wallpaperAnimation ?: return
        host.around(method) { call ->
            if (active && host.config[MotionSwitch.Wallpaper]) {
                val action = call.getArg(1) as? String
                val flag = call.getArg(0) as? Boolean ?: false
                if (action == "app_launch" || action == "app_set_scale" || (action == "interrupt_anim" && flag)) {
                    return@around null
                }
            }
            call.proceed()
        }
    }

    private class Snapshot(val route: Route, val revision: Int, val deform: SurfaceDeform)
    private val saved = WeakHashMap<Any, Snapshot>()

    private fun records() {
        val history = api.history
        val write = history.function(
            FLOAT, FLOAT, FLOAT, FLOAT, FLOAT, FLOAT, Rect::class.java,
            FLOAT, INT, FLOAT, FLOAT, result = VOID
        )
        val replay = history.function(Tx::class.java, SurfaceControl::class.java, result = VOID)
        val clear = host.resolve(history, "clear", "c", "Clear the break param")
        host.after(clear) { call, _ -> synchronized(lock) { saved.remove(call.thisObject) } }
        host.around(write) { call ->
            val entry = call.thisObject ?: return@around call.proceed()
            val frame = current.get()?.takeIf { it.property != null }
            val result = if (frame == null || frame.radiusWeight <= 0f) call.proceed() else {
                val args = call.args.toTypedArray()
                args[3] = frame.radius(args[3] as Float)
                call.proceed(args)
            }
            synchronized(lock) {
                val deform = frame?.deform
                if (deform == null || frame.route.retired) saved.remove(entry)
                else saved[entry] = Snapshot(frame.route, frame.revision, deform)
            }
            result
        }
        host.after(replay) { call, _ ->
            if (!active) return@after
            val tx = call.getArg(0) as? Tx ?: return@after
            val layer = call.getArg(1) as? SurfaceControl ?: return@after
            synchronized(lock) {
                val snapshot = saved[call.thisObject] ?: return@synchronized
                val route = snapshot.route
                if (!route.retired && route.revision == snapshot.revision) {
                    ledger.apply(tx, layer, route.id, snapshot.deform)
                } else {
                    saved.remove(call.thisObject)
                    ledger.clearIfOwned(tx, layer, route.id)
                }
            }
        }
    }
}
