package com.mi.oruviax.launcher.recents

import android.util.Log
import com.mi.oruviax.diagnostics.FeatureProbe
import com.mi.oruviax.launcher.tryDeoptimize
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

private const val VIEWS = "com.android.quickstep.views."
private const val TASK = "com.android.systemui.shared.recents.model.Task"
private const val TAG = "OruviaX-Recents"

internal fun installRecentTasks(api: XposedInterface, loader: ClassLoader, settings: () -> RecentSettings) {
    val active = settings()
    if (active.hidden.isNotEmpty()) bindTasks("hidden apps") {
        FeatureProbe.record("launcher_hide_recent_apps_enabled") {
            val task = loader.loadClass(TASK)
            val cards = RecentTaskPresentation(task)
            bindTasks("task copies") { installTaskCopies(api, loader, cards, settings) }
            bindTasks("running task") {
                installRunningGate(api, loader, java.lang.reflect.Array.newInstance(task, 0).javaClass, cards, settings)
            }
        }
    }
    if (active.iconDetails) bindTasks("icon details") {
        FeatureProbe.record("launcher_recent_icon_app_details") {
            installRecentIconPress(api, loader, loader.loadClass(TASK), settings)
        }
    }
    if (active.disableAutoFocus) bindTasks("focus") {
        // Initializing OEM static feature flags before the launcher has a context can abort startup.
        val onCreate = loader.optionalTaskType("com.android.common.LauncherApplication")
            ?.declaredMethods?.singleOrNull { it.name == "onCreate" && it.parameterCount == 0 }
        fun register() = FeatureProbe.record("launcher_disable_previous_task_auto_focus") {
            installFocus(api, loader, settings)
        }
        if (onCreate == null) {
            register()
        } else {
            recentHook(api, onCreate) { chain ->
                val result = chain.proceed()
                bindTasks("focus gate") { register() }
                result
            }
        }
    }
}

private inline fun bindTasks(name: String, block: () -> Unit) {
    runCatching(block).onFailure { Log.w(TAG, "Unable to bind $name", it) }
}

private fun ClassLoader.optionalTaskType(name: String) = runCatching { loadClass(name) }.getOrNull()

internal fun ClassLoader.overviewTypes(): List<Class<*>> {
    val launcher = optionalTaskType(VIEWS + "LauncherRecentsView")
    val hierarchy = generateSequence<Class<*>>(launcher) { it.superclass }
        .takeWhile { !it.name.startsWith("android.") }.toList()
    return (hierarchy + listOfNotNull(
        optionalTaskType(VIEWS + "OplusRecentsViewImpl"), optionalTaskType(VIEWS + "RecentsView"),
    )).distinct()
}

private fun installTaskCopies(
    api: XposedInterface,
    loader: ClassLoader,
    cards: RecentTaskPresentation,
    settings: () -> RecentSettings,
) {
    val base = listOfNotNull(
        loader.optionalTaskType("com.android.quickstep.RecentTasksList"),
        loader.optionalTaskType("com.android.quickstep.g"),
    ).first { type ->
        type.declaredMethods.any {
            !Modifier.isStatic(it.modifiers) && it.returnType == ArrayList::class.java &&
                it.parameterTypes.contentEquals(arrayOf(ArrayList::class.java))
        }
    }
    val seen = ConcurrentHashMap.newKeySet<Class<*>>()
    fun bindOwner(owner: Class<*>) {
        if (!seen.add(owner)) return
        val copies = recentTaskCopies(base, owner)
        if (copies.isEmpty()) return
        copies.forEach { copy ->
            recentHook(api, copy) { chain ->
                val result = chain.proceed()
                if (result !is List<*>) return@recentHook result
                runCatching { cards.filter(result, settings().hidden) }.getOrDefault(result)
            }
        }
        // Only invalidate presentation consumers, not database or removal callbacks.
        (base.declaredMethods + owner.declaredMethods).filter {
            it.name == "getTasks" || java.util.function.Consumer::class.java in it.parameterTypes
        }.forEach { api.refreshTaskCaller(it) }
    }
    // 17.6.3 has two siblings. Older ROMs can rename either, so also observe actual construction.
    listOf("com.android.quickstep.e", "ro7", "xp7", "wp7").mapNotNull { loader.optionalTaskType(it) }
        .filter { it.superclass == base }.forEach { bindTasks("presentation") { bindOwner(it) } }
    base.declaredConstructors.forEach { constructor ->
        api.hook(constructor).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
            val result = chain.proceed()
            if (!com.mi.oruviax.diagnostics.DiagnosticData.paused) bindTasks("task list subclass") {
                generateSequence<Class<*>>(chain.thisObject?.javaClass) { it.superclass }
                    .takeWhile { it != base && base.isAssignableFrom(it) }.forEach(::bindOwner)
            }
            result
        }
    }
}

private fun installRunningGate(
    api: XposedInterface,
    loader: ClassLoader,
    taskArray: Class<*>,
    cards: RecentTaskPresentation,
    settings: () -> RecentSettings,
) {
    val owners = loader.overviewTypes()
    val gates = owners.mapNotNull { recentStubGate(it, taskArray) }
    check(gates.isNotEmpty())
    gates.forEach { gate ->
        recentHook(api, gate) { chain ->
            val hidden = settings().hidden
            val tasks = chain.getArg(0) as? Array<*>
            if (hidden.isNotEmpty() && tasks?.any { cards.hiddenTask(it, hidden) } == true) false
            else chain.proceed()
        }
    }
    owners.flatMap { it.declaredMethods.asList() }.filter {
        it.name in setOf("showCurrentTask", "C2", "D2", "Z2") && it.parameterTypes.firstOrNull() == taskArray
    }.forEach { api.refreshTaskCaller(it) }
}

private fun installFocus(api: XposedInterface, loader: ClassLoader, settings: () -> RecentSettings) {
    val bool = java.lang.Boolean.TYPE
    val named = loader.optionalTaskType("com.android.common.util.AppFeatureUtils")
        ?.let { recentFocusGates(it) }.orEmpty()
    val focus = loader.overviewTypes().firstNotNullOfOrNull { type ->
        type.declaredMethods.singleOrNull {
            it.name == "getToRecentsFocusPage" && it.parameterCount == 0 && it.returnType == Integer.TYPE &&
                !Modifier.isStatic(it.modifiers) && !Modifier.isAbstract(it.modifiers)
        }
    }
    val owner = focus?.declaringClass
    val feature = when (owner?.name) {
        "xp7" -> "zy" to "f1"
        "er7" -> "ez" to "b1"
        "cr7" -> "gz" to "U0"
        else -> null
    }
    val modern = if (feature != null && owner != null && owner.declaredMethods.any {
            it.name == "X2" && it.returnType == bool && it.parameterTypes.singleOrNull()?.componentType?.name == TASK
        }) {
        loader.optionalTaskType(feature.first)?.let { recentFocusGates(it, feature.second).singleOrNull() }
    } else null
    val gates = named.ifEmpty { listOfNotNull(modern) }
    if (gates.isEmpty()) {
        // The unnamed older gate moves between builds. Execute the native disabled branch locally.
        val page = checkNotNull(focus)
        val next = page.declaringClass.getMethod("getNextPage").also { check(it.returnType == Integer.TYPE) }
        recentHook(api, page) { chain ->
            val current = if (settings().disableAutoFocus) runCatching { next.invoke(chain.thisObject) as? Int }.getOrNull()
                else null
            current ?: chain.proceed()
        }
        return
    }
    gates.forEach { gate ->
        recentHook(api, gate) { chain -> if (settings().disableAutoFocus) false else chain.proceed() }
    }
    focus?.let { api.refreshTaskCaller(it) }
    if (modern != null && owner != null) {
        owner.declaredMethods.filter { it.name == "W4" && it.parameterTypes.contentEquals(arrayOf(bool)) }
            .forEach { api.refreshTaskCaller(it) }
        loader.optionalTaskType("com.oplus.quickstep.gesture.c")?.declaredMethods
            ?.filter { it.name in setOf("D0", "d0", "t", "v1") }?.forEach { api.refreshTaskCaller(it) }
    }
}

private fun XposedInterface.refreshTaskCaller(method: Method) {
    if (!Modifier.isAbstract(method.modifiers)) tryDeoptimize(method)
}
