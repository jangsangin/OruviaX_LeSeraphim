package com.mi.oruviax.seraphim

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.diagnostics.FeatureProbe
import com.mi.oruviax.launcher.icons.Call
import com.mi.oruviax.launcher.icons.LauncherHost
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

/** One app process with this fork's features: its live settings and the groups of hooks that follow them. */
internal class SeraphimHost(api: XposedInterface, loader: ClassLoader, val name: String,
                            private val file: SharedPreferences, private val apk: String?) :
    LauncherHost(api, loader), SharedPreferences.OnSharedPreferenceChangeListener {
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val groups = mutableListOf<Group>()

    /** Replaced as a whole when a value changes, so its identity tells readers whether to parse again. */
    @Volatile var values: Map<String, *> = file.all.toMap()
        private set
    val sourceApk get() = checkNotNull(apk)

    fun enabled(flag: SeraphimFlag) = flag.read(values)
    fun <T : Any> value(key: SeraphimKey<T>): T = key.read(values)

    fun attach() {
        bind("fork options") { file.registerOnSharedPreferenceChangeListener(this) }
        refresh()
    }

    private fun refresh() {
        val next = runCatching { file.all.toMap() }.getOrNull() ?: return
        if (next != values) values = next
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        refresh()
        val affected = synchronized(groups) { groups.filter { it.follows(key) } }
        if (affected.isNotEmpty()) main.post { affected.forEach { it.update(late = true) } }
    }

    /** Only these are reported as found or missing in this app. */
    private fun switchedOn(switches: List<SeraphimKey<*>>) =
        switches.filter { it is SeraphimFlag && enabled(it) }.map { it.key }.toTypedArray()

    /** A feature without live switches of its own. A failure is logged and must not stop the next one. */
    fun feature(label: String, vararg switches: SeraphimKey<*>, install: FeatureHost.() -> Unit) {
        val owner = FeatureHost(this, label, late = false)
        try {
            FeatureProbe.record(*switchedOn(switches.asList())) { owner.install() }
        } catch (failure: Throwable) {
            DiagnosticData.failure(label, failure)
            HookLog.w("Seraphim", "$label unavailable", failure)
        }
    }

    /**
     * Hooks that exist only while [wanted]. They are added and removed in the running app, because these features
     * leave views in the host that have to go away with the switch.
     */
    fun group(
        label: String, vararg switches: SeraphimKey<*>,
        wanted: () -> Boolean = { switches.all { it !is SeraphimFlag || enabled(it) } },
        idle: () -> Boolean = { true }, lasting: Boolean = false, install: FeatureHost.() -> Unit,
    ) {
        val group = Group(label, switches.asList(), wanted, idle, lasting, install)
        synchronized(groups) { groups += group }
        group.update(late = false)
    }

    private inner class Group(
        val label: String, val switches: List<SeraphimKey<*>>, val wanted: () -> Boolean, val idle: () -> Boolean,
        val lasting: Boolean, val install: FeatureHost.() -> Unit,
    ) {
        private var current: FeatureHost? = null
        private val recheck = Runnable { update(late = true) }

        fun follows(key: String?) = key == null || switches.any { it.key == key }

        @Synchronized fun update(late: Boolean) {
            if (late) main.removeCallbacks(recheck)
            val owner = current
            when {
                wanted() -> if (owner == null) {
                    val next = FeatureHost(this@SeraphimHost, label, late)
                    current = next
                    runCatching { FeatureProbe.record(*switchedOn(switches)) { next.install() } }
                        .onSuccess { HookLog.i("Activation", "Attached feature hooks for $label") }
                        .onFailure {
                            DiagnosticData.failure(label, it)
                            HookLog.w("Activation", "Hooks unavailable for $label", it)
                            close(next)
                        }
                }
                owner == null || lasting -> Unit
                // A gesture in progress ends with the callbacks it started with.
                !idle() -> main.postDelayed(recheck, 96)
                else -> {
                    close(owner)
                    HookLog.i("Activation", "Detached feature hooks for $label")
                }
            }
        }

        private fun close(owner: FeatureHost) {
            current = null
            runCatching { owner.close() }.onFailure { HookLog.w("Activation", "Hook cleanup failed for $label", it) }
        }
    }
}

/** The hooks of one feature. They go away together, with everything given to [own]. */
internal class FeatureHost(val app: SeraphimHost, val label: String, val late: Boolean) : LauncherHost(app.api, app.loader) {
    private val cleanup = arrayListOf<() -> Unit>()
    @Volatile var active = true
        private set

    fun enabled(flag: SeraphimFlag) = app.enabled(flag)

    /** Unlike the base host, a target that cannot be hooked ends the feature's installation. */
    override fun around(member: Executable, handle: (Call) -> Any?) {
        member.isAccessible = true
        val hook = api.hook(member).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
            .intercept { if (DiagnosticData.paused || !active) it.proceed() else handle(it) }
        own { hook.unhook() }
        DiagnosticData.installed(member)
    }

    /**
     * For the control centre, whose own panels call into its hooks: these keep working while OruviaX is paused,
     * and the caller may take a part of them back.
     */
    fun hook(member: Executable, hooker: XposedInterface.Hooker): XposedInterface.HookHandle {
        member.isAccessible = true
        val hook = api.hook(member).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(hooker)
        DiagnosticData.installed(member)
        return hook
    }

    /** Every implementation with that name. Returns how many there are, for the log. */
    fun around(type: Class<*>, name: String, handle: (Call) -> Any?): Int {
        val members = named(type, name)
        members.forEach { around(it, handle) }
        return members.size
    }

    private fun named(type: Class<*>, name: String) =
        type.declaredMethods.filter { it.name == name && !Modifier.isAbstract(it.modifiers) }

    /** [inspect] sees the call first. Whatever happens there, the original still runs unchanged. */
    fun before(member: Executable, inspect: (Call) -> Unit) = around(member) { call ->
        watched("before", member) { inspect(call) }
        call.proceed()
    }

    override fun after(member: Executable, inspect: (Call, Any?) -> Unit) = around(member) { call ->
        val result = call.proceed()
        watched("after", member) { inspect(call, result) }
        result
    }

    fun before(type: Class<*>, name: String, inspect: (Call) -> Unit): Int = named(type, name).onEach { before(it, inspect) }.size
    fun after(type: Class<*>, name: String, inspect: (Call, Any?) -> Unit): Int = named(type, name).onEach { after(it, inspect) }.size

    private val reported = ConcurrentHashMap.newKeySet<String>()
    private inline fun watched(phase: String, member: Executable, action: () -> Unit) {
        runCatching(action).onFailure {
            val name = "$phase ${member.declaringClass.name}.${member.name}"
            if (reported.add(name)) {
                DiagnosticData.failure(name, it)
                HookLog.w(label, "$name callback failed", it)
            }
        }
    }

    /** All hooks of [install] or none: half of them could leave the app with a state it does not know. */
    fun together(install: () -> Unit) {
        val start = synchronized(cleanup) { cleanup.size }
        try {
            install()
        } catch (failure: Throwable) {
            val partial = synchronized(cleanup) { cleanup.subList(start, cleanup.size).toList().also { cleanup.removeAll(it) } }
            partial.asReversed().forEach { runCatching(it) }
            FeatureProbe.rolledBack()
            throw failure
        }
    }

    /** A short method may be compiled into its callers. A hook only sees it again once they are deoptimized. */
    fun deoptimize(method: Method): Boolean = api.deoptimize(method)

    fun own(dispose: () -> Unit) {
        val late = synchronized(cleanup) {
            if (active) cleanup += dispose
            !active
        }
        if (late) dispose()
    }

    /** Now when this is the main thread, otherwise as its next task, unless the feature is gone by then. */
    fun onMain(action: () -> Unit) {
        val run = { if (active) action() }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else Handler(Looper.getMainLooper()).post(run)
    }

    fun close() {
        val actions = synchronized(cleanup) {
            active = false
            cleanup.asReversed().toList().also { cleanup.clear() }
        }
        var failure: Throwable? = null
        for (dispose in actions) runCatching(dispose).onFailure { error ->
            failure?.addSuppressed(error) ?: run { failure = error }
        }
        failure?.let { throw it }
    }
}

/** Binds methods by name and says in the log which of the names this version of the app does not have. */
internal class NamedHooks(private val host: FeatureHost, private val tag: String, private val subject: String) {
    var count = 0
        private set

    fun around(type: String, name: String, handle: (Call) -> Any?) = tally(type, name) { host.around(it, name, handle) }
    fun before(type: String, name: String, inspect: (Call) -> Unit) = tally(type, name) { host.before(it, name, inspect) }
    fun after(type: String, name: String, inspect: (Call, Any?) -> Unit) = tally(type, name) { host.after(it, name, inspect) }

    fun add(more: Int) { count += more }

    private inline fun tally(type: String, name: String, bind: (Class<*>) -> Int) {
        val found = host.type(type)?.let(bind) ?: 0
        if (found == 0) HookLog.w(tag, "$subject: ${type.substringAfterLast('.')}.$name not found")
        count += found
    }
}

/** Calls the original with some arguments replaced. libxposed has a `proceedWith` of its own, for another receiver. */
internal fun Call.proceedReplacing(vararg edits: Pair<Int, Any?>): Any? {
    val changed = args.toTypedArray()
    for ((index, value) in edits) changed[index] = value
    return proceed(changed)
}

/** Lets a view see that the gesture it is following was taken away from it. */
internal fun Call.proceedCancelled(event: MotionEvent): Any? {
    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
    return try { proceedReplacing(0 to cancel) } finally { cancel.recycle() }
}

internal fun Call.argOrNull(index: Int): Any? = args.getOrNull(index)

/** Diagnostics of this fork's features. Always through the framework: these lines are read in the LSPosed log. */
internal object HookLog {
    private const val LOG_TAG = "OruviaX-Seraphim"
    @Volatile private var api: XposedInterface? = null

    fun attach(api: XposedInterface) { this.api = api }

    fun d(tag: String, message: String, throwable: Throwable? = null) = write(Log.DEBUG, LOG_TAG, "[$tag] $message", throwable)
    fun i(tag: String, message: String, throwable: Throwable? = null) = write(Log.INFO, LOG_TAG, "[$tag] $message", throwable)
    fun w(tag: String, message: String, throwable: Throwable? = null) = write(Log.WARN, LOG_TAG, "[$tag] $message", throwable)
    fun e(tag: String, message: String, throwable: Throwable? = null) = write(Log.ERROR, LOG_TAG, "[$tag] $message", throwable)

    /** For the Java classes, which log under a tag of their own. */
    @JvmStatic fun write(priority: Int, tag: String, message: String, throwable: Throwable?) {
        val framework = api
        if (framework != null && runCatching { framework.log(priority, tag, message, throwable) }.isSuccess) return
        Log.println(priority, tag, if (throwable == null) message else message + "\n" + Log.getStackTraceString(throwable))
    }
}
