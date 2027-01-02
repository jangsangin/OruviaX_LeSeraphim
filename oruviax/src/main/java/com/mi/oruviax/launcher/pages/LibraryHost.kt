package com.mi.oruviax.launcher.pages

import com.mi.oruviax.diagnostics.FeatureProbe

import android.app.Activity
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import android.view.View
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.LIBRARY_KEY
import com.mi.oruviax.launcher.icons.*
import com.mi.oruviax.launcher.layout.*
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Modifier
import java.util.concurrent.CopyOnWriteArrayList

internal const val APPS = HOME + "allapps."
internal const val CATEGORY = APPS + "categoryfolder.CategoryFolder"
internal const val SEARCH = APPS + "search."
internal const val TAG = "OruviaX-Pages"
internal fun Class<*>.entry(name: String, vararg args: Class<*>) =
    checkNotNull(method(name, *args)) { "${this.name}.$name" }

internal fun <T : Any, R> ThreadLocal<T>.during(value: T, block: () -> R): R {
    val prior = get()
    set(value)
    return try { block() } finally { if (prior == null) remove() else set(prior) }
}

internal fun installLibrary(api: XposedInterface, loader: ClassLoader, apk: String) {
    runCatching {
        val prefs = api.getRemotePreferences(LAUNCHER_GROUP)
        if (!prefs.getBoolean(LIBRARY_KEY, false)) return
        FeatureProbe.record(LIBRARY_KEY) {
            LayoutSymbols(loader, apk).use { LibraryHost(api, loader, prefs, it).install() }
        }
    }.onFailure { Log.w(TAG, "App Library unavailable, keeping the native desktop", it) }
}

/** A separate all-apps container is attached only after an unambiguous edge swipe.
 * The real drawer remains the owner of its own search, category order and scroll position. */
internal class LibraryHost(
    api: XposedInterface, loader: ClassLoader, private val prefs: SharedPreferences, val symbols: LayoutSymbols
) : LauncherHost(api, loader), SharedPreferences.OnSharedPreferenceChangeListener {
    val launcher = require(LAUNCHER)
    val home = require(HOME + "Launcher")
    val apps = require(APPS + "OplusLauncherAllAppsContainerView")
    val states = require(HOME + "statemanager.StateManager")
    val stateType = require(HOME + "statemanager.BaseState")
    val controller = require(APPS + "OplusAllAppsTransitionController")
    val sessions = CopyOnWriteArrayList<LibrarySession>()
    val creating = ThreadLocal<LibraryPanel>()
    val drawing = ThreadLocal<Boolean>()
    val main = Handler(Looper.getMainLooper())
    @Volatile var enabled = false
        private set
    private val unavailable = java.util.WeakHashMap<Activity, Boolean>()
    private val knownMode = modeManager()
    private val mode = knownMode ?: symbols.owner("change but idp is null")
    private val getMode = mode.declaredMethods.single {
        Modifier.isStatic(it.modifiers) && it.parameterCount == 0 && it.returnType == mode
    }.apply { isAccessible = true }
    private fun predicate(name: String, short: String, value: String) = mode.method(name)
        ?: if (knownMode != null) mode.entry(short) else symbols.mode(mode, value)
    private val drawer = predicate("isInDrawerMode", "l", "Drawer")
    private val standard = predicate("isStandardMode", "o", "Standard")
    val state = states.entry("getState")
    val floating = require(HOME + "AbstractFloatingView").entry("getTopOpenView", require(HOME + "views.ActivityContext"))
    private val types = require(HOME + "LauncherState")
    val normal by lazy { checkNotNull(types.slot("NORMAL").get(null)) }
    val allApps by lazy { checkNotNull(types.slot("ALL_APPS").get(null)) }
    val overview by lazy { types.field("OVERVIEW")?.get(null) }
    val playback = PlaybackApi(this)
    val data = LibraryData(this)

    fun supports(): Boolean {
        val instance = getMode.invoke(null)
        return drawer.invoke(instance) == true || data.standardReady && standard.invoke(instance) == true
    }

    fun fromActivity(value: Any?) = sessions.firstOrNull { it.screen === value }
    fun fromManager(value: Any?) = sessions.firstOrNull { it.manager === value }
    fun fromView(value: Any?): LibraryPanel? {
        if (value !is View) return null
        return sessions.firstNotNullOfOrNull { it.panel?.takeIf { panel -> panel.contains(value) } }
    }
    fun fromStore(value: Any?): LibraryPanel? {
        if (value == null) return null
        return creating.get()?.takeIf { it.store === value } ?: sessions.firstNotNullOfOrNull {
            it.panel?.takeIf { panel -> panel.store === value }
        }
    }
    fun <T> asDrawer(block: () -> T) = drawing.during(true, block)

    fun install() {
        val touch = launcher.getDeclaredMethod("dispatchTouchEvent", MotionEvent::class.java)
        val back = launcher.entry("onBackPressed")
        val lifecycle = listOf(launcher.entry("onPause"), launcher.entry("onDestroy"),
            launcher.entry("onConfigurationChanged", Configuration::class.java))
        check((lifecycle + back).all { it.declaringClass.classLoader == launcher.classLoader })
        check(standard.returnType == BOOL && drawer.returnType == BOOL && touch.returnType == BOOL)
        around(standard) { if (drawing.get() == true) false else it.proceed() }
        around(drawer) { if (drawing.get() == true) true else it.proceed() }
        check(installed(standard, drawer))
        installStateRoutes()
        data.install()
        bind("category order") { installOrdering() }
        bind("category folders") { installFolders() }
        bind("library search") { installSearchLayout() }
        bind("library gestures") { installTouchGuards() }
        lifecycle.forEach { method ->
            around(method) { call ->
                val screen = call.thisObject as? Activity ?: return@around call.proceed()
                val session = fromActivity(screen)
                if (method.name == "onPause") session?.pause()
                else {
                    if (method.name == "onConfigurationChanged" && session?.ownsTouch == true) unavailable[screen] = true
                    else unavailable.remove(screen)
                    session?.let { close(it, method.name == "onDestroy") }
                }
                call.proceed()
            }
        }
        around(back) { call ->
            val session = fromActivity(call.thisObject)
            if (session != null && session.back()) null else call.proceed()
        }
        check(installed(back, *lifecycle.toTypedArray()))
        around(touch, ::dispatch)
        check(installed(touch))
        bind("library preference listener") { prefs.registerOnSharedPreferenceChangeListener(this) }
        onSharedPreferenceChanged(prefs, LIBRARY_KEY)
    }

    private fun dispatch(call: Call): Any? {
        val screen = call.thisObject as? Activity ?: return call.proceed()
        val event = call.getArg(0) as? MotionEvent ?: return call.proceed()
        val start = event.actionMasked == MotionEvent.ACTION_DOWN
        val end = event.actionMasked == MotionEvent.ACTION_CANCEL || event.actionMasked == MotionEvent.ACTION_UP
        if (start) unavailable.remove(screen)
        val prior = unavailable[screen]
        if (prior != null) {
            if (end) unavailable.remove(screen)
            return if (prior) true else call.proceed()
        }
        if (!enabled) return call.proceed()
        var sentCancel = false
        val handled = try {
            val session = fromActivity(screen) ?: if (start) LibrarySession(this, screen).also(sessions::add)
                else return call.proceed()
            session.touch(event) {
                val cancel = MotionEvent.obtain(event)
                try {
                    cancel.action = MotionEvent.ACTION_CANCEL
                    sentCancel = true
                    call.proceed(arrayOf(cancel))
                } finally { cancel.recycle() }
            }
        } catch (error: Throwable) {
            val session = fromActivity(screen)
            val claimed = sentCancel || session?.ownsTouch == true
            if (!end) unavailable[screen] = claimed
            session?.let { close(it, false) }
            bind("category gesture") { throw error }
            claimed
        }
        return if (handled || sentCancel) true else call.proceed()
    }

    private fun close(session: LibrarySession, destroying: Boolean) {
        try { bind("dispose library") { session.dispose(destroying) } } finally { sessions.remove(session) }
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        if (key != null && key != LIBRARY_KEY) return
        enabled = runCatching { prefs.getBoolean(LIBRARY_KEY, false) }.getOrDefault(false)
        if (!enabled) main.post {
            if (!enabled) for (session in sessions) {
                if (session.ownsTouch) unavailable[session.screen] = true
                close(session, false)
            }
        }
    }
}

/** Reflect once before taking touch ownership. The animation is the launcher's own ALL_APPS
 * transition; only its vertical panel track is replaced while the edge swipe is running. */
internal class PlaybackApi(private val host: LibraryHost) {
    private val config = host.require(HOME + "states.StateAnimationConfig")
    private val player = host.require(HOME + "anim.AnimatorPlaybackController")
    private val create = host.states.entry("createAnimationToNewWorkspace", host.stateType, config)
    private val constructor = config.getDeclaredConstructor().apply { isAccessible = true }
    private val duration = config.slot("duration")
    private val controlled = config.slot("userControlled")
    val start = player.entry("dispatchOnStart")
    val cancel = player.entry("dispatchOnCancel")
    val finish = player.entry("dispatchOnEnd")
    val seek = player.entry("setPlayFraction", FLOAT)
    private val go = host.states.entry("goToState", host.stateType, BOOL)
    private val apply = listOf(emptyArray(), arrayOf(INT, BOOL), arrayOf(BOOL), arrayOf(BOOL, INT))
        .firstNotNullOf { args -> host.states.method("reapplyState", *args) }
    private val defaults = Array<Any>(apply.parameterCount) { if (apply.parameterTypes[it] == BOOL) false else 0 }

    fun create(manager: Any, destination: Any): Any {
        val spec = constructor.newInstance()
        duration.setLong(spec, 360L)
        controlled.setBoolean(spec, true)
        return checkNotNull(create.invoke(manager, destination, spec))
    }
    fun commit(manager: Any, destination: Any) {
        go.invoke(manager, destination, false)
        apply.invoke(manager, *defaults)
        check(host.state.invoke(manager) === destination)
    }
}
