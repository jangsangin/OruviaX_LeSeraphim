package com.mi.oruviax.launcher.icons

import android.content.SharedPreferences
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import android.widget.TextView
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.diagnostics.FeatureProbe
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.tryDeoptimize
import com.mi.oruviax.launcher.tryLauncherAction
import com.mi.oruviax.seraphim.SERAPHIM_GROUP
import com.mi.oruviax.seraphim.SeraphimKeys
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

internal typealias Call = XposedInterface.Chain
internal const val HOME = "com.android.launcher3."
internal const val LAUNCHER = "com.android.launcher.Launcher"
internal const val FOLDER = HOME + "folder."
internal const val BUBBLE = HOME + "BubbleTextView"
internal const val OP_BUBBLE = HOME + "OplusBubbleTextView"
internal const val ITEM = HOME + "model.data.ItemInfo"
private const val TAG = "OruviaX-Icons"

private class LiveIcons(private val file: SharedPreferences, private val fork: SharedPreferences?) : SharedPreferences.OnSharedPreferenceChangeListener {
    @Volatile var value = read()
        private set

    /** Until the app is opened after the update, the free folder switch of older builds still counts. */
    private fun read(): IconSettings {
        val settings = IconSettings.read(file.all)
        val free = runCatching { fork?.let { SeraphimKeys.FreeFolder.read(it.all) } }.getOrNull() == true
        return if (free) settings.with(IconOption.FullPageFolders, true) else settings
    }

    init {
        tryLauncherAction("observe icon preferences") { file.registerOnSharedPreferenceChangeListener(this) }
        onSharedPreferenceChanged(file, null)
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        if (key == null || key.startsWith("launcher_")) {
            value = runCatching { read() }.getOrElse { IconSettings() }
        }
    }
}

internal class IconHost(api: XposedInterface, loader: ClassLoader) : LauncherHost(api, loader) {
    private val source = LiveIcons(api.getRemotePreferences(LAUNCHER_GROUP),
        runCatching { api.getRemotePreferences(SERAPHIM_GROUP) }.getOrNull())
    val settings get() = source.value
    fun active(vararg options: IconOption) = options.any { settings[it] }

    // LauncherHost deliberately binds each method only once. These two phases
    // must share that one binding regardless of which options were installed.
    private var measureIcon: ((TextView) -> Unit)? = null
    private var finishBounds: ((View, Drawable) -> Unit)? = null

    fun bindIconBounds(method: Method, before: ((TextView) -> Unit)? = null,
                       after: ((View, Drawable) -> Unit)? = null) {
        if (before != null) measureIcon = before
        if (after != null) finishBounds = after
        if (installed(method)) return
        around(method) { call ->
            val view = call.thisObject as TextView
            measureIcon?.invoke(view)
            val result = call.proceed()
            val drawable = call.getArg(0) as? Drawable
            if (drawable != null && finishBounds != null) tryLauncherAction("finish desktop icon bounds") {
                finishBounds?.invoke(view, drawable)
            }
            result
        }
    }
}

internal open class LauncherHost(val api: XposedInterface, val loader: ClassLoader) {
    private val bound = ConcurrentHashMap.newKeySet<Executable>()
    private val reported = ConcurrentHashMap.newKeySet<String>()

    fun type(name: String): Class<*>? = runCatching { loader.loadClass(name) }.getOrNull()
    fun require(name: String) = checkNotNull(type(name)) { name }

    /** Told once about each binding that this version of the app does not allow. */
    protected open fun unavailable(action: String, failure: Throwable) = Unit

    // The active mode and previous mode are adjacent fields of the same type.
    // Check the complete manager contract before using any obfuscated predicate.
    fun modeManager(): Class<*>? = type("com.android.launcher.mode.LauncherModeManager")
        ?: sequenceOf("gr5", "as5", "mr5").mapNotNull(::type).singleOrNull { owner ->
            owner.declaredFields.count { it.type.name == "com.android.launcher.mode.LauncherMode" } == 2 &&
                owner.method("c")?.let { Modifier.isStatic(it.modifiers) && it.returnType == owner } == true &&
                listOf("l", "m", "o").all { owner.method(it)?.returnType == Boolean::class.javaPrimitiveType }
        }

    fun bind(action: String, block: () -> Unit) {
        runCatching(block).onFailure {
            if (reported.add(action)) {
                DiagnosticData.failure(action, it)
                Log.w(TAG, "Native binding unavailable: $action", it)
                unavailable(action, it)
            }
        }
    }

    open fun around(member: Executable, handle: (Call) -> Any?) {
        if (Modifier.isAbstract(member.modifiers) || !bound.add(member)) return
        bind(member.toString()) {
            try {
                api.hook(member).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept { if (DiagnosticData.paused) it.proceed() else handle(it) }
                DiagnosticData.installed(member)
            } catch (failure: Throwable) {
                bound.remove(member)
                throw failure
            }
        }
    }

    fun installed(vararg members: Executable) = members.all { it in bound }

    open fun after(member: Executable, inspect: (Call, Any?) -> Unit) = around(member) { call ->
        val result = call.proceed()
        runCatching { inspect(call, result) }.onFailure {
            if (reported.add(member.name)) {
                DiagnosticData.failure(member.name, it)
                Log.w(TAG, "Skipping ${member.name}", it)
            }
        }
        result
    }

    fun deopt(name: String, vararg names: String) {
        type(name)?.methodsNamed(*names)?.forEach(api::tryDeoptimize)
    }
}

internal fun Class<*>.methodsNamed(vararg names: String): List<Method> =
    declaredMethods.filter { it.name in names && !it.isBridge && !Modifier.isAbstract(it.modifiers) }

internal fun Class<*>.field(vararg names: String): Field? {
    var owner: Class<*>? = this
    while (owner != null && owner != Any::class.java) {
        for (name in names) {
            try { return owner.getDeclaredField(name).apply { isAccessible = true } }
            catch (_: NoSuchFieldException) { }
        }
        owner = owner.superclass
    }
    return null
}

internal fun Class<*>.slot(vararg names: String): Field =
    checkNotNull(field(*names)) { "$name.${names.first()}" }

internal fun Class<*>.method(name: String, vararg types: Class<*>): Method? {
    var owner: Class<*>? = this
    while (owner != null && owner != Any::class.java) {
        try { return owner.getDeclaredMethod(name, *types).apply { isAccessible = true } }
        catch (_: NoSuchMethodException) { owner = owner.superclass }
    }
    // A number of group-view contracts inherit getters from another interface.
    return runCatching { getMethod(name, *types).apply { isAccessible = true } }.getOrNull()
}

internal fun installIconOptions(api: XposedInterface, loader: ClassLoader) {
    val host = runCatching { IconHost(api, loader) }.getOrElse { Log.w(TAG, "Cannot read launcher options", it); return }
    with(host) {
        fun feature(label: String, vararg options: IconOption, install: () -> Unit) {
            val current = settings
            val keys = options.filter { current[it] }.map { it.key }
            if (keys.isNotEmpty()) bind(label) { FeatureProbe.record(*keys.toTypedArray(), install = install) }
        }
        if (active(IconOption.Size, IconOption.Grid, IconOption.FolderSize)) bind("dimensions") {
            // Folder grid has separate, version-specific hooks after the common dimensions.
            val resize = listOf(IconOption.Size, IconOption.FolderSize).filter { settings[it] }.map { it.key }
            FeatureProbe.record(*resize.toTypedArray()) { installDimensions() }
        }
        feature("labels", IconOption.LabelGap) { installLabelSpacing() }
        feature("shortcut grouping", IconOption.FlatMenu) { installFlatMenu() }
        feature("widgets", IconOption.Widgets) { installWidgetMenu() }
        feature("badging", IconOption.Shortcut, IconOption.Work, IconOption.Clone) { installBadges() }
        feature("updates", IconOption.Updates) { installUpdateDots() }
        feature("dot paint", IconOption.Color, IconOption.Shadow) { installDotPaint() }
        feature("folder surfaces", IconOption.Background) { installFolderSurfaces() }
        feature("folder indicators", IconOption.Indicator) { installFolderIndicators() }
        feature("folder close", IconOption.ReturnHome) { installFolderReturn() }
        feature("folder names", IconOption.LongNames) { installFolderNames() }
        feature("full page resize", IconOption.FullPageApps, IconOption.FullPageFolders) { installFullPageResize() }
    }
}
