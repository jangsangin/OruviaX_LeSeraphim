package com.mi.oruviax.scopes

import android.content.Context
import com.mi.oruviax.launcher.icons.Call
import com.mi.oruviax.launcher.icons.LauncherHost
import com.mi.oruviax.launcher.icons.methodsNamed
import com.mi.oruviax.diagnostics.FeatureProbe
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Method
import java.lang.reflect.Modifier

internal fun AppHost.exact(owner: String, name: String, result: Class<*>, vararg args: Class<*>): Method =
    checkNotNull(require(owner).declares(name, result, *args)) { "$owner.$name" }

internal fun AppHost.guarded(target: Method, switch: Option, block: (Call) -> Any?) {
    check(!Modifier.isAbstract(target.modifiers))
    FeatureProbe.record(switch.key) {
        around(target) { call -> if (enabled(switch)) block(call) else call.proceed() }
        check(installed(target))
    }
}

/** A host binds each method once. A feature that shares a method with another one brings its own set of bindings. */
internal class SharedHost(val app: AppHost) : LauncherHost(app.api, app.loader) {
    override fun unavailable(action: String, failure: Throwable) = app.note("not available: $action", failure)

    fun guarded(target: Method, vararg switches: Option, block: (Call) -> Any?) {
        check(!Modifier.isAbstract(target.modifiers))
        FeatureProbe.record(*switches.map { it.key }.toTypedArray()) {
            around(target) { call -> if (switches.any(app::enabled)) block(call) else call.proceed() }
            check(installed(target))
        }
    }

    /** Every method of that name, because builds differ in their parameters. At least one must exist. */
    fun named(owner: String, name: String, vararg switches: Option, block: (Call) -> Any?) {
        val targets = require(owner).methodsNamed(name)
        check(targets.isNotEmpty()) { "$owner.$name" }
        targets.forEach { guarded(it, *switches, block = block) }
    }
}

/** The context an owner holds, or the one of its process. */
internal fun contextOf(owner: Any?): Context? {
    fun held(source: Any?, depth: Int): Context? {
        if (source is Context || source == null || depth > 2) return source as? Context
        var outer: Any? = null
        for (type in generateSequence(source.javaClass as Class<*>?) { it.superclass }) for (field in type.declaredFields) {
            if (Modifier.isStatic(field.modifiers) || field.type.isPrimitive) continue
            if (!Context::class.java.isAssignableFrom(field.type) && field.name != "this$0") continue
            val value = runCatching { field.isAccessible = true; field.get(source) }.getOrNull()
            if (value is Context) return value
            if (field.name == "this$0") outer = value
        }
        return held(outer, depth + 1)
    }
    return held(owner, 0) ?: runCatching {
        val threads = Class.forName("android.app.ActivityThread")
        threads.getMethod("currentApplication").invoke(null) as? Context
            ?: threads.getMethod("getSystemContext").invoke(threads.getMethod("currentActivityThread").invoke(null)) as? Context
    }.getOrNull()
}

internal fun AppHost.constant(target: Method, switch: Option, value: Any?) {
    check(when (val result = target.returnType) {
        BOOL -> value is Boolean
        INT -> value is Int
        UNIT -> value == null
        else -> !result.isPrimitive && (value == null || result.isInstance(value))
    })
    guarded(target, switch) { value }
}

internal fun AppHost.lookup(result: String, args: List<String>, vararg anchors: String): MethodData =
    symbols.find(*anchors).single { it.returnTypeName == result && it.paramTypeNames == args }

internal fun AppHost.reflect(data: MethodData): Method =
    data.getMethodInstance(loader).apply { isAccessible = true }

// Resolve only the relevant host callers while the shared DexKit session is
// open. Do not capture MethodData or retain its native bridge in a hook.
internal fun AppHost.callers(data: MethodData, depth: Int = 1) {
    bind("callers of " + data.className + "." + data.name) {
        val immediate = data.callers
        val methods = if (depth == 1) immediate else immediate + immediate.flatMap { it.callers }
        methods.distinctBy { it.descriptor }.forEach { caller ->
            if (!caller.name.startsWith("<")) runCatching { reflect(caller) }.getOrNull()?.let(::deoptimize)
        }
    }
}

internal fun <T, R> ThreadLocal<T>.during(value: T, action: () -> R): R {
    val previous = get()
    set(value)
    return try { action() } finally {
        if (previous == null) remove() else set(previous)
    }
}
