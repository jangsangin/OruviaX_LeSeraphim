package com.mi.oruviax.launcher.recents

import android.content.Context
import android.view.View
import android.widget.TextView
import com.mi.oruviax.launcher.tryDeoptimize
import com.mi.oruviax.launcher.tryLauncherAction
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.WeakHashMap

private val booleanType = Boolean::class.javaPrimitiveType!!

/**
 * Follow the result back from the clear panel to the native memory manager. Older
 * launchers have a static callback with a panel argument. 17.6.3 has o(result, rtl, hi6).
 * The manager also owns a different mutable boolean for formatting the animated number.
 */
private class MemoryBinding(panel: Class<*>) {
    val bind: Method
    val manager: Class<*>
    val allowed: Field
    val detail: Field
    val singleton: Method
    val instance: Field
    val refresh: Method

    init {
        val match = panel.declaredMethods.mapNotNull { method ->
            val params = method.parameterTypes.toList()
            val static = Modifier.isStatic(method.modifiers)
            if (method.returnType != Void.TYPE || params.size != (if (static) 4 else 3) ||
                static != (panel in params) || booleanType !in params
            ) return@mapNotNull null
            val pair = params.filterNot { it == panel || it == booleanType }
            if (pair.size != 2 || pair.any { it.isPrimitive }) return@mapNotNull null
            val result = pair.singleOrNull { type ->
                type.declaredConstructors.any {
                    it.parameterTypes.contentEquals(arrayOf(String::class.java, Int::class.javaPrimitiveType))
                }
            } ?: return@mapNotNull null
            val owner = pair.single { it != result }
            if (owner.declaredMethods.none {
                    !Modifier.isStatic(it.modifiers) && it.returnType == result &&
                        it.parameterTypes.contentEquals(arrayOf(booleanType))
                }
            ) return@mapNotNull null
            method to owner
        }.single()
        bind = match.first
        manager = match.second
        manager.getDeclaredConstructor(Context::class.java)
        val methods = manager.declaredMethods
        singleton = methods.single {
            Modifier.isStatic(it.modifiers) && it.returnType == manager &&
                it.parameterTypes.contentEquals(arrayOf(Context::class.java))
        }
        instance = manager.declaredFields.single {
            Modifier.isStatic(it.modifiers) && it.type == manager
        }.apply { isAccessible = true }
        refresh = methods.single {
            !Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE && it.parameterCount == 0
        }
        val flags = manager.declaredFields.filter { !Modifier.isStatic(it.modifiers) && it.type == booleanType }
        allowed = flags.single { Modifier.isFinal(it.modifiers) }.apply { isAccessible = true }
        val mutable = flags - allowed
        detail = (mutable.singleOrNull() ?: mutable.singleOrNull { it.name == "mNeedMemoryDetail" }
            ?: mutable.single {
                it.name == "d" && allowed.name == "m" && mutable.map(Field::getName).toSet() == setOf("d", "l")
            }).apply { isAccessible = true }
    }
}

/** Re-read native policy on every refresh. Never write the device's settings or system properties. */
private class MemoryOverride(private val binding: MemoryBinding) {
    private data class Flags(val allowed: Boolean, val detail: Boolean)
    private val original = WeakHashMap<Any, Flags>()

    @Synchronized
    fun apply(owner: Any, enabled: Boolean) {
        val allowed = binding.allowed
        val detail = binding.detail
        if (!enabled) {
            val saved = original[owner] ?: return
            if (allowed.getBoolean(owner) != saved.allowed) allowed.setBoolean(owner, saved.allowed)
            detail.setBoolean(owner, saved.detail)
            original.remove(owner)
            return
        }
        if (owner !in original) original[owner] = Flags(allowed.getBoolean(owner), detail.getBoolean(owner))
        // Recents checks the allow flag before requesting an update; the panel then
        // checks the detail flag independently before scheduling its native formatter.
        try {
            if (!allowed.getBoolean(owner)) allowed.setBoolean(owner, true)
            if (!detail.getBoolean(owner)) detail.setBoolean(owner, true)
        } catch (failure: Throwable) {
            apply(owner, false)
            throw failure
        }
    }
}

internal fun RecentPanelHooks.installMemory(panel: Class<*>, settings: () -> RecentSettings) {
    val binding = MemoryBinding(panel)
    val state = MemoryOverride(binding)
    val displayed = WeakHashMap<View, Boolean>()
    after(binding.singleton) { _, owner -> if (owner != null) state.apply(owner, settings().memory) }
    hook(binding.refresh) { chain ->
        val owner = requireNotNull(chain.thisObject)
        tryLauncherAction("restore native memory flags") { state.apply(owner, false) }
        val result = chain.proceed()
        tryLauncherAction("apply recents memory settings") { state.apply(owner, settings().memory) }
        result
    }
    hook(binding.bind) { chain ->
        val owner = chain.args.firstOrNull(binding.manager::isInstance)
        val view = (chain.thisObject ?: chain.args.firstOrNull(panel::isInstance)) as? View
        val skip = runCatching {
            val active = settings().memory
            if (owner != null) state.apply(owner, active)
            if (active && view != null) displayed[view] = true
            // The launcher posts its formatted result back from a worker. Drop a stale
            // result if the user has disabled the override in the intervening frame.
            !active && owner != null && !binding.detail.getBoolean(owner)
        }.getOrDefault(false)
        if (skip) null else chain.proceed()
    }
    after(panel.getDeclaredMethod("setAlpha", Float::class.javaPrimitiveType)) { chain, _ ->
        val view = chain.thisObject as? View ?: return@after
        if (settings().memory || displayed.remove(view) == null) return@after
        val owner = binding.instance.get(null) ?: return@after
        state.apply(owner, false)
        if (!binding.detail.getBoolean(owner)) {
            // When native policy is off there is no subsequent bind to clear old text.
            val id = view.resources.getIdentifier("tv_memory_info", "id", "com.android.launcher")
            if (id != 0) view.findViewById<TextView>(id)?.let {
                it.text = ""
                it.visibility = View.GONE
            }
        }
    }
    // These callers can inline the singleton lookup, including both direct flag reads.
    val overview = panel.classLoader!!.overviewTypes().firstNotNullOfOrNull {
        runCatching { it.getDeclaredMethod("setOverviewStateEnabled", booleanType) }.getOrNull()
    }
    val readers = panel.declaredMethods.filter {
        it.name == "getIsMem" || it.parameterTypes.contentEquals(arrayOf(booleanType)) &&
            it.returnType == Void.TYPE && !it.name.startsWith("set")
    }
    (readers + listOfNotNull(overview, binding.singleton)).forEach(api::tryDeoptimize)
}
