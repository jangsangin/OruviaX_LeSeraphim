package com.mi.oruviax.launcher.layout

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.database.ContentObserver
import android.os.Bundle
import android.provider.Settings
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.Interpolator
import com.mi.oruviax.launcher.icons.*
import com.mi.oruviax.seraphim.HookLog
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap

internal const val BOTTOM = LAUNCH + "bottomsearch."
internal const val CONTAINER = BOTTOM + "BottomSearchBoxContainerView"
private const val ENGINE = "selected_search_engine_aga"
private const val SEARCH_TAG = "DockSearch"
private val CTX = Context::class.java

/** The one method of that shape. R8 renames these members in every launcher build: 17.6.3 and 17.6.5 share almost none. */
internal fun Class<*>.shaped(result: Class<*>, vararg types: Class<*>, static: Boolean = false): Method? =
    declaredMethods.filter { it.returnType == result && it.parameterTypes.contentEquals(types) && !it.isSynthetic &&
        !Modifier.isAbstract(it.modifiers) && Modifier.isStatic(it.modifiers) == static
    }.singleOrNull()?.apply { isAccessible = true }

internal fun LayoutHost.installSearch() {
    HookLog.attach(api)
    val provider = runCatching { SearchBinding(this).apply { install() } }
        .onFailure { HookLog.w(SEARCH_TAG, "Dock search unavailable", it) }.getOrThrow()
    HookLog.i(SEARCH_TAG, "Dock search installed: ${initial.search}, ${provider.selected.name} in ${provider.manager.name}")
    bind("search preference") { preference(provider) }
    bind("search size") { installSearchSize(provider) }
    bind("search menu") { installSearchMenu(provider) }
    bind("search switch") { keepSearchGrid(provider) }
    bind("search recovery") { installSearchRecovery(provider) }
}

/** These search implementations have several identical (Context) -> Boolean
 * signatures. Match both providers and the manager before using the aliases. */
internal enum class SearchProfile(
    val exported: String, val manager: String, val region: String, val listener: String,
    val dispatcher: String, val dispatch: String, val features: String, val fold: String,
    val tablet: String, val screen: String, val engine: String,
) {
    V3("e", "iu0", "rq3", "oy4", "wg1", "y", "zy", "O0", "B1", "sp9", "tl3"),
    V4("d", "iu0", "rq3", "py4", "gx2", "E", "ez", "K0", "x1", "xr9", "nl3"),
    V5("e", "uu0", "yq3", "yy4", "tx2", "y", "gz", "D0", "q1", "jr9", "wl3");

    fun matches(host: LayoutHost): Boolean {
        val domestic = host.type(BOTTOM + "c") ?: return false
        val google = host.type(BOTTOM + exported) ?: return false
        val base = domestic.superclass ?: return false
        return google.superclass == base &&
            domestic.method(if (this == V5) "k" else "p", CTX)?.returnType == BOOL &&
            google.method(if (this == V5) "s" else "t", CTX)?.returnType == Void.TYPE &&
            host.type(manager)?.method(if (this == V5) "g" else "m", CTX)?.returnType == BOOL
    }
}

/** A named implementation and the R8-inlined variant share the same native search contract.
 * Changing provider requires a launcher restart. Never replace an active widget mid-bind. */
internal class SearchBinding(private val host: LayoutHost) {
    val google = host.initial.search == SearchProvider.Google
    val active get() = host.settings.search == host.initial.search
    val launcher = host.require(LAUNCHER)
    val home = host.require(HOME + "Launcher")
    val legacy = host.type(BOTTOM + "DomesticBottomSearch")?.let {
        runCatching { it.getDeclaredConstructor() }.isSuccess && host.type(BOTTOM + "i") != null
    } == true
    val profile = if (legacy) null else SearchProfile.entries.singleOrNull { it.matches(host) }
    fun alias(previous: String, current: String) = if (profile == SearchProfile.V5) current else previous
    private val probe = when {
        legacy -> null
        profile != null -> host.require(BOTTOM + if (google) profile.exported else "c")
            .getDeclaredMethod(if (google) alias("t", "s") else alias("p", "k"), CTX)
        else -> host.symbols.find(if (google) "updateSupportQsbWidgetFlag: mSupportQsbWidgetFlag="
            else "readSupportBottomSearchFromBrowser: mBrowserSupportBottomSearch: ").single {
            it.paramTypeNames == listOf(CTX.name) && it.returnTypeName == if (google) "void" else "boolean"
        }.getMethodInstance(host.loader)
    }?.apply { isAccessible = true }
    val selected = probe?.declaringClass ?: host.require(BOTTOM + if (google) "ExportBottomSearch" else "DomesticBottomSearch")
    val base = if (legacy) host.require(BOTTOM + "e") else checkNotNull(selected.superclass)
    val manager = when {
        legacy -> host.require(BOTTOM + "i")
        profile != null -> host.require(profile.manager)
        else -> host.require(host.symbols.find("BottomSearchManager").single { it.name == "getLogTag" }.className)
    }
    private val proxy = manager.declaredFields.single {
        it.type == base && Modifier.isStatic(it.modifiers) && !Modifier.isFinal(it.modifiers)
    }.apply { isAccessible = true }
    private val save = when {
        legacy -> host.require(BOTTOM + "k").getDeclaredMethod("t", CTX, INT, BOOL)
        profile != null -> host.require(BOTTOM + "a").getDeclaredMethod(alias("q", "l"), CTX, INT, BOOL)
        else -> host.symbols.find("putInt LAUNCHER_SEARCH_SWITCH value: ").single {
            it.paramTypeNames == listOf(CTX.name, "int", "boolean")
        }.getMethodInstance(host.loader)
    }
    private val region = when {
        legacy -> null
        profile != null -> host.require(profile.region).slot("O")
        else -> host.symbols.data(save).usingFields.map { it.field }.distinctBy { it.descriptor }.single {
            it.typeName == "boolean" && Modifier.isStatic(it.modifiers) && it.className != save.declaringClass.name
        }.getFieldInstance(host.loader).apply { isAccessible = true }
    }
    /** A build whose member names are known. Any later one is matched by the shape of its members. */
    val named = legacy || profile != null
    private val toggle = checkNotNull(if (named) save.declaringClass.method(if (legacy) "o" else alias("n", "h"), CTX)
        else save.declaringClass.shaped(BOOL, CTX, static = true)) { "dock search switch" }
    /** Supported and switched on: of the manager's checks, the one that asks for the switch. */
    val enabled: Method = if (named) checkNotNull(manager.method(if (legacy) "r" else alias("m", "g"), CTX)) else {
        val switch = host.symbols.data(toggle).descriptor
        manager.declaredMethods.filter { it.returnType == BOOL && it.parameterTypes.contentEquals(arrayOf(CTX)) }
            .single { check -> host.symbols.data(check).invokes.any { it.descriptor == switch } }.apply { isAccessible = true }
    }
    val refresh = checkNotNull(if (named) selected.method(if (legacy) "o" else alias("l", "f"), home, BOOL)
        else base.shaped(Void.TYPE, home, BOOL)) { "dock search refresh" }
    val support = if (legacy) selected.method("e", CTX)?.takeIf { it.returnType == BOOL } else selected.declaredMethods.single {
        it != probe && it.returnType == BOOL && !Modifier.isStatic(it.modifiers) &&
            it.parameterTypes.contentEquals(arrayOf(CTX))
    }.apply { isAccessible = true }
    private val cached = if (legacy) null else selected.declaredFields.single {
        !Modifier.isStatic(it.modifiers) && it.type == INT
    }.apply { isAccessible = true }
    private var observing = false
    private var cachedInstance: Any? = null
    fun instance() = proxy.get(null)?.takeIf { selected.isInstance(it) }
    private val legacyDevice = if (legacy) selected.method("f", launcher)?.takeIf { it.returnType == BOOL } else null
    fun supported(impl: Any, ctx: Context): Boolean {
        if (legacyDevice != null && launcher.isInstance(ctx)) return legacyDevice.invoke(impl, ctx) == true
        if (support != null) return support.invoke(impl, ctx) == true
        return legacy && (!google || runCatching { ctx.packageManager.getApplicationInfo(GOOGLE, 0).enabled }.getOrDefault(false))
    }

    fun allocate(type: Class<*>): Any {
        val constructor = type.declaredConstructors.singleOrNull { it.parameterCount == 0 }
        if (constructor != null) return constructor.apply { isAccessible = true }.newInstance()
        return host.api.getInvoker(Any::class.java.getDeclaredConstructor()).newInstanceSpecial(type)
    }

    private fun init(context: Context): Any {
        val candidate = allocate(selected)
        if (legacy) return candidate
        fun initField(predicate: (Field) -> Boolean) {
            val field = selected.declaredFields.single { !Modifier.isStatic(it.modifiers) && predicate(it) }
            field.isAccessible = true
            field.set(candidate, field.type.getDeclaredConstructor().apply { isAccessible = true }.newInstance())
        }
        initField { it.type.name.startsWith("kotlinx.coroutines.sync.") }
        checkNotNull(cached).setInt(candidate, -1)
        if (!google) {
            initField { Interpolator::class.java.isAssignableFrom(it.type) }
        } else {
            val (shared, own) = selected.declaredFields.onEach { it.isAccessible = true }
                .partition { Modifier.isStatic(it.modifiers) }
            // The Google app's own search widget, not its second provider or Chrome's.
            val widget = shared.filter { it.type == ComponentName::class.java }.map { it.get(null) as ComponentName }
                .single { it.className == "$GOOGLE.SearchWidgetProvider" }
            own.single { it.type == ComponentName::class.java }.set(candidate, widget)
            own.single { it.type == String::class.java }.set(candidate, "ExportBottomSearch")
            // Its companion is told which engine is chosen.
            val (engine, choose) = shared.filterNot { ContentObserver::class.java.isAssignableFrom(it.type) }
                .mapNotNull { field -> field.takeIf { it.type.classLoader == selected.classLoader }
                    ?.type?.shaped(Void.TYPE, String::class.java)?.let { field to it } }.single()
            val resolver = context.contentResolver
            choose.invoke(engine.get(null), Settings.Secure.getString(resolver, ENGINE))
            if (!observing) {
                val observer = selected.declaredFields.single {
                    Modifier.isStatic(it.modifiers) && ContentObserver::class.java.isAssignableFrom(it.type)
                }.apply { isAccessible = true }.get(null) as ContentObserver
                resolver.registerContentObserver(Settings.Secure.getUriFor(ENGINE), true, observer)
                observing = true
            }
        }
        return candidate
    }

    @Synchronized private fun select(context: Context) {
        if (!active || instance() != null) return
        host.bind("native search implementation") {
            val next = cachedInstance ?: runCatching { init(context.applicationContext ?: context) }
                .onFailure { HookLog.w(SEARCH_TAG, "Dock search could not be created", it) }.getOrThrow()
                .also { cachedInstance = it }
            if (instance() == null) proxy.set(null, next)
        }
    }

    private fun available(obj: Any?, context: Context): Boolean {
        val status = checkNotNull(cached)
        if (status.getInt(obj) < 0) host.bind("probe search availability") { probe?.invoke(obj, context) }
        if (status.getInt(obj) == 1) return true
        return google && runCatching { context.packageManager.getApplicationInfo(GOOGLE, 0).enabled }.getOrDefault(false)
    }

    fun install() = with(host) {
        check(base.isAssignableFrom(selected) && enabled.returnType == BOOL && toggle.returnType == BOOL &&
            Modifier.isStatic(enabled.modifiers) && Modifier.isStatic(toggle.modifiers))
        val create = launcher.getDeclaredMethod("onCreate", Bundle::class.java)
        val init = if (legacy) require(BOTTOM + "j").getDeclaredMethod("a", CTX, String::class.java)
            else require("com.android.common.util.LauncherSharedPrefs").getDeclaredMethod("initOtaVersionUpdate", CTX)

        if (!legacy) {
            if (!google) domesticJob()
            around(checkNotNull(support)) { call ->
                val ctx = call.getArg(0) as? Context ?: activity
                if (active && ctx != null) available(call.thisObject, ctx) else call.proceed()
            }
            if (!google) (if (named) selected.method(alias("d", "n"), launcher)?.takeIf { it.returnType == BOOL }
                else selected.shaped(BOOL, launcher))?.let { method ->
                around(method) { call ->
                    if (active) supported(checkNotNull(call.thisObject), call.getArg(0) as Context) else call.proceed()
                }
            }
        }
        if (google) {
            if (!legacy) bind("Google bar touches") { leaveTouches() }
            around(enabled) { call ->
                val impl = instance()
                if (!active || impl == null) return@around call.proceed()
                val ctx = call.getArg(0) as? Context ?: return@around call.proceed()
                // Older device checks can themselves consult manager.r(). Keep the saved switch independent.
                toggle.invoke(null, ctx) == true && (legacy || supported(impl, ctx))
            }
            after(save) { call, _ ->
                if (!active || call.getArg(2) != true || region?.getBoolean(null) == true) return@after
                val impl = instance() ?: return@after
                val screen = activity ?: return@after
                main.post { bind("refresh Google search") {
                    if (active && screen === activity && impl === instance()) refresh.invoke(impl, screen, false)
                } }
            }
        }
        val gates = if (google) listOf("com.android.common.config.FeatureOption" to "getHasQsbAtBottomFeature")
            else listOf("com.android.common.util.AppFeatureUtils" to "isBottomSearchBoxEnable",
                BOTTOM + "DomesticBottomSearch\$a" to "b")
        for ((name, id) in gates) type(name)?.method(id)?.takeIf { it.returnType == BOOL }?.let { gate ->
            around(gate) { if (active) true else it.proceed() }
        }
        if (legacy) after(init) { call, _ -> select(call.getArg(0) as Context) }
        else around(init) { call ->
            // On matching firmware, keep the native constructor and observer registration.
            if (region?.getBoolean(null) != google) select(call.getArg(0) as Context)
            call.proceed()
        }
        around(create) { call ->
            select(call.thisObject as Activity)
            HookLog.i(SEARCH_TAG, "Dock search at launcher start: active=${instance()?.javaClass?.name}, " +
                "switch=${runCatching { toggle.invoke(null, call.thisObject) }.getOrNull()}, " +
                "shown=${runCatching { enabled.invoke(null, call.thisObject) }.getOrNull()}")
            call.proceed()
        }
    }

    /** In this region the container keeps taps until the widget has content and sends them to the browser search.
     * The export build leaves all of them to the Google widget. */
    private fun leaveTouches() = with(host) {
        val container = require(CONTAINER)
        around(container.getDeclaredMethod("onInterceptTouchEvent", MotionEvent::class.java)) {
            if (active) false else it.proceed()
        }
        after(container.getDeclaredConstructor(CTX, AttributeSet::class.java)) { call, _ ->
            if (active) (call.thisObject as? View)?.setOnClickListener(null)
        }
    }

    /** Newer domestic builds inline the product check in the task scheduler as well.
     * Use the existing lifecycle and the launcher's own suspend job, including its switch and cleanup. */
    private fun domesticJob() = with(host) {
        val schedule = if (profile != null) selected.getDeclaredMethod(alias("h", "a"), home, BOOL) else
            symbols.find("interruptAddOrDelete: rus force disabled, interrupt=true").single {
                it.className == selected.name && it.paramTypeNames == listOf(home.name, "boolean")
            }.getMethodInstance(loader)
        val job = require(BOTTOM + "DomesticBottomSearch\$addOrDeleteBottomSearchWidget\$2")
            .declaredConstructors.single { it.parameterCount == 4 && it.parameterTypes.take(3) == listOf(selected, home, BOOL) }
            .apply { isAccessible = true }
        val related = if (profile != null) emptyList() else symbols.data(schedule).invokes
        val dispatch = if (profile != null) require(profile.dispatcher).methodsNamed(profile.dispatch).single {
            it.parameterCount == 5 && it.parameterTypes[2].name == "kotlinx.coroutines.CoroutineStart" &&
                it.parameterTypes[3].name == "kotlin.jvm.functions.Function2" && it.parameterTypes[4] == INT
        } else
            related.single { it.paramCount == 5 && it.paramTypeNames.takeLast(3) ==
                listOf("kotlinx.coroutines.CoroutineStart", "kotlin.jvm.functions.Function2", "int") }.getMethodInstance(loader)
        val scope = if (profile != null) require("androidx.lifecycle.b").methodsNamed("a").single { it.parameterCount == 1 }
            else related.single { it.paramCount == 1 && it.className.startsWith("androidx.lifecycle.") &&
                dispatch.parameterTypes[0].isAssignableFrom(require(it.returnTypeName)) }.getMethodInstance(loader)
        val lifecycle = home.getMethod("getLifecycle")
        check(Modifier.isStatic(dispatch.modifiers) && Modifier.isStatic(scope.modifiers) &&
            dispatch.parameterTypes[0].isAssignableFrom(scope.returnType) && dispatch.parameterTypes[3].isAssignableFrom(job.declaringClass))
        around(schedule) { call ->
            val screen = call.getArg(0) as? Activity ?: return@around call.proceed()
            if (!active || !launcher.isInstance(screen)) return@around call.proceed()
            if (call.getArg(1) == true || supported(checkNotNull(call.thisObject), screen)) {
                val owner = scope.invoke(null, lifecycle.invoke(screen))
                val work = job.newInstance(call.thisObject, screen, call.getArg(1), null)
                dispatch.invoke(null, owner, null, null, work, 3)
            }
            null
        }
    }
}

private fun LayoutHost.preference(binding: SearchBinding) {
    val fragment = require(LAUNCH + "settings." + if (binding.legacy) "LauncherSettingsFragment" else "c")
    val entry = require("androidx.preference.Preference")
    val category = require("androidx.preference.PreferenceCategory")
    val key = entry.getMethod("getKey")
    val entries = fragment.declaredFields.filter { !Modifier.isStatic(it.modifiers) && entry.isAssignableFrom(it.type) }
        .onEach { it.isAccessible = true }
    // Field letters move between builds and then name another entry. The preference keys stay.
    fun find(owner: Any, name: String, field: String): Any? =
        entries.firstNotNullOfOrNull { slot -> slot.get(owner)?.takeIf { key.invoke(it) == name } }
            ?: fragment.field(field)?.get(owner)
    fun local(owner: Any) = find(owner, "launcher_search_style_setting_entry", "mOpenBottomSearchBoxEntry")
    fun exported(owner: Any) = find(owner, "key_dock_search_settings", "mDockSearchBoxForQSB")
    val parent = entry.getMethod("getParent")
    val enable = entry.getMethod("setEnabled", BOOL)
    val selectable = entry.method("setSelectable", BOOL)
    fun change(vararg names: String) = names.firstNotNullOf { name ->
        category.method(name, entry)?.takeIf { it.returnType == BOOL || it.returnType == Void.TYPE }
    }
    val remove = change("removePreference", if (binding.legacy) "f" else "j")
    val add = change("addPreference", if (binding.legacy) "b" else "g")
    val held = Collections.newSetFromMap(WeakHashMap<Any, Boolean>())
    val listener = if (!binding.google || binding.legacy) null else runCatching {
        if (binding.profile != null) require(binding.profile.listener) else {
            val target = symbols.find("jumpToTaskBarSearchPage: error=").single { it.returnTypeName == "void" }
            val owner = target.callers.single { method ->
                method.returnTypeName == "boolean" && method.paramTypeNames == listOf(entry.name) &&
                    (method.usingFields.any { it.field.className == fragment.name } ||
                        method.invokes.any { it.className == fragment.name })
            }
            require(owner.className)
        }
    }.getOrNull()

    around(remove) { call ->
        if (binding.active && call.getArg(0) in held) {
            if (remove.returnType == BOOL) false else null
        } else call.proceed()
    }
    around(enable) { call ->
        if (binding.active && call.thisObject in held && call.getArg(0) == false) call.proceed(arrayOf(true)) else call.proceed()
    }
    fragment.methodsNamed("onCreatePreferences", "onResume").forEach { method ->
        after(method) { call, _ ->
            if (!binding.active) return@after
            val owner = call.thisObject ?: return@after
            val group = find(owner, "category_launcher_layout", "mLauncherCategory") ?: return@after
            val wanted = (if (binding.google) exported(owner) else local(owner)) ?: return@after
            val other = if (binding.google) local(owner) else exported(owner)
            if (listener != null && entry.getMethod("getOnPreferenceClickListener").invoke(wanted) == null) {
                val click = binding.allocate(listener)
                listener.declaredFields.single { !Modifier.isStatic(it.modifiers) && it.type in listOf(fragment, Any::class.java) }
                    .apply { isAccessible = true }.set(click, owner)
                entry.methods.single { it.name == "setOnPreferenceClickListener" && it.parameterTypes.singleOrNull()?.isInstance(click) == true }
                    .invoke(wanted, click)
            }
            if (parent.invoke(wanted) !== group) {
                add.invoke(group, wanted)
                if (parent.invoke(wanted) !== group) return@after
            }
            if (other != null && parent.invoke(other) === group) remove.invoke(group, other)
            held.add(wanted)
            enable.invoke(wanted, true)
            selectable?.invoke(wanted, true)
        }
    }
}
