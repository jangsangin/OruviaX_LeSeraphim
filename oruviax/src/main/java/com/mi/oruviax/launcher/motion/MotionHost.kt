package com.mi.oruviax.launcher.motion

import com.mi.oruviax.diagnostics.FeatureProbe

import android.animation.ValueAnimator
import android.content.SharedPreferences
import android.graphics.RectF
import android.util.Log
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.icons.*
import com.mi.oruviax.launcher.layout.*
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier

internal const val ANIM = HOME + "anim."
internal const val HELPER = ANIM + "OplusLauncherAppTransitionHelper"
internal val VOID = Void.TYPE

internal fun Class<*>.typed(type: Class<*>, vararg names: String): Field {
    for (name in names) field(name)?.takeIf { it.type == type && !Modifier.isStatic(it.modifiers) }?.let { return it }
    error("Missing ${this.name}.${names.first()}")
}
internal fun Class<*>.unique(type: Class<*>) = declaredFields.single {
    it.type == type && !Modifier.isStatic(it.modifiers)
}.apply { isAccessible = true }
internal fun Class<*>.function(vararg args: Class<*>, result: Class<*>? = null) = declaredMethods.single {
    !it.isBridge && !Modifier.isStatic(it.modifiers) && it.parameterTypes.contentEquals(args) &&
        (result == null || result == it.returnType)
}.apply { isAccessible = true }

internal inline fun <T : Any, R> ThreadLocal<T>.scoped(value: T?, block: () -> R): R {
    val prev = get()
    if (value != null) set(value) else remove()
    return try { block() } finally { if (prev != null) set(prev) else remove() }
}

internal fun installMotion(api: XposedInterface, loader: ClassLoader, apk: String) {
    runCatching {
        val remote = api.getRemotePreferences(LAUNCHER_GROUP)
        if (!remote.getBoolean(MotionSwitch.Enabled.key, false)) return
        FeatureProbe.record(MotionSwitch.Enabled.key) {
            LayoutSymbols(loader, apk).use { symbols -> MotionHost(api, loader, symbols, remote).install() }
        }
    }.onFailure { Log.w("OruviaX-Motion", "Native launcher transitions retained", it) }
}

internal class MotionHost(
    api: XposedInterface, loader: ClassLoader, val symbols: LayoutSymbols, private val prefs: SharedPreferences
) : LauncherHost(api, loader), SharedPreferences.OnSharedPreferenceChangeListener {
    val helper = require(HELPER)
    val spring = helper.slot("mAppTransitionAnim").type
    val animationType = require("com.oplus.animation.core.controller.AnimationType")
    val kind = spring.unique(animationType)
    val current = spring.field("mStartRectF", "mStartRect", "startRectF", "d")?.takeIf { it.type == RectF::class.java }
    val target = spring.field("mTargetRectF", "mTargetRect", "targetRectF", "e")?.takeIf { it.type == RectF::class.java }
    internal enum class SpringNames(val spring: String, val params: String, val reverse: String, val icon: String, val dispatch: String) {
        V3("vk2", "n79", "kk2", "rp4", "nvb"),
        V4("ck2", "g99", "tj2", "up4", "m7c"),
        V5("pk2", "r99", "fk2", "dq4", "bua"),
    }
    val names = SpringNames.entries.singleOrNull { it.spring == spring.name }?.takeIf {
        spring.field("v0") == kind &&
            spring.method("E")?.returnType == VOID && spring.method("H")?.returnType == VOID
    }
    val direct get() = names != null
    @Volatile var config = MotionSettings.read(prefs.all)
        private set
    val enabled get() = config.enabled && ValueAnimator.areAnimatorsEnabled()
    val springs = SpringTracks(this)
    @Volatile var renderer: MotionRenderer? = null
        private set

    /** Shown in the LSPosed log, unlike the logcat lines of the bindings. */
    fun note(message: String) {
        runCatching { api.log(Log.INFO, "OruviaX-Motion", message) }
    }

    fun optimizeCaller(method: Method) = bind("motion caller ${method.name}") { api.deoptimize(method) }

    /** Prefer stable names. For obfuscated builds resolve only an unambiguous member on the owning type. */
    fun resolve(owner: Class<*>, name: String, alias: String, anchor: String, vararg args: Class<*>): Method {
        owner.method(name, *args)?.takeIf { it.returnType == VOID }?.let { return it }
        if (direct) owner.method(alias, *args)?.takeIf { it.returnType == VOID }?.let { return it }
        return symbols.dex.findMethod {
            matcher { declaredClass = owner.name; returnType = "void"; usingStrings(anchor) }
        }.single { it.paramTypeNames == args.map { type -> type.name } }.getMethodInstance(loader)
            .apply { isAccessible = true }
    }

    override fun unavailable(action: String, failure: Throwable) = note("$action unavailable: $failure")

    fun install() {
        springs.install()
        bind("app transition projection") {
            val controller = MotionRenderer(this, SurfaceApi(this))
            controller.install()
            renderer = controller
            note("Window shapes ready")
        }
        bind("motion preference listener") { prefs.registerOnSharedPreferenceChangeListener(this) }
        onSharedPreferenceChanged(prefs, null)
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        if (key != null && !key.startsWith("launcher_ios_")) return
        config = runCatching { MotionSettings.read(prefs.all) }.getOrDefault(MotionSettings())
        if (!config.enabled) {
            springs.reset()
            renderer?.reset()
        }
    }
}
