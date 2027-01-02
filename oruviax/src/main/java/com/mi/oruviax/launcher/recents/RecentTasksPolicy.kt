package com.mi.oruviax.launcher.recents

import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

/** Limit filtering to overrides of the launcher's presentation methods, never its task cache. */
internal fun recentTaskCopies(base: Class<*>, owner: Class<*>): List<Method> {
    if (base == owner || !base.isAssignableFrom(owner)) return emptyList()
    val overrides = owner.declaredMethods.filter { method ->
        !method.isBridge && !Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            base.declaredMethods.any {
                it.name == method.name && !Modifier.isStatic(it.modifiers) && !Modifier.isPrivate(it.modifiers) &&
                    it.returnType == method.returnType && it.parameterTypes.contentEquals(method.parameterTypes)
            }
    }
    val copy = overrides.singleOrNull {
        it.returnType == ArrayList::class.java && it.parameterTypes.contentEquals(arrayOf(ArrayList::class.java))
    } ?: return emptyList()
    val panorama = overrides.singleOrNull { it.parameterCount == 0 && it.returnType == List::class.java }
    return listOfNotNull(copy, panorama)
}

internal fun recentStubGate(owner: Class<*>, arrayType: Class<*>): Method? =
    owner.declaredMethods.singleOrNull {
        it.name in setOf("shouldAddStubTaskView", "W2", "X2") && !Modifier.isStatic(it.modifiers) &&
            !Modifier.isAbstract(it.modifiers) && it.returnType == Boolean::class.javaPrimitiveType &&
            it.parameterTypes.contentEquals(arrayOf(arrayType))
    }

internal fun recentFocusGates(owner: Class<*>, alias: String? = null): List<Method> {
    val bool = java.lang.Boolean.TYPE
    val name = alias ?: "isSupportAutoFocusToNextPageInOverviewState"
    return owner.declaredMethods.filter {
        it.name == name && Modifier.isStatic(it.modifiers) && it.returnType == bool &&
            ((alias == null && it.parameterCount == 0) || it.parameterTypes.contentEquals(arrayOf(bool)))
    }
}

internal class RecentTaskPresentation(private val task: Class<*>) {
    private val packageName = task.getMethod("getPackageName").also {
        require(it.returnType == String::class.java && !Modifier.isStatic(it.modifiers))
    }
    private val members = ConcurrentHashMap<Class<*>, List<Field>>()

    fun hiddenTask(value: Any?, hidden: Set<String>): Boolean {
        if (value == null || !task.isInstance(value)) return false
        val name = runCatching { packageName.invoke(value) as? String }.getOrNull()
        return !name.isNullOrEmpty() && name in hidden
    }

    private fun hiddenGroup(value: Any?, hidden: Set<String>): Boolean {
        if (value == null || task.isInstance(value)) return hiddenTask(value, hidden)
        val fields = members.getOrPut(value.javaClass) {
            generateSequence<Class<*>>(value.javaClass) { it.superclass }
                .flatMap { it.declaredFields.asSequence() }
                .filter { it.type == task && !Modifier.isStatic(it.modifiers) }
                .onEach { it.isAccessible = true }
                .toList()
        }
        // A split pair is one card. Showing the other half would expose its original screenshot.
        return fields.any { hiddenTask(it.get(value), hidden) }
    }

    fun filter(input: List<*>, hidden: Set<String>): List<*> {
        if (hidden.isEmpty()) return input
        var output: ArrayList<Any?>? = null
        input.forEachIndexed { index, card ->
            if (runCatching { hiddenGroup(card, hidden) }.getOrDefault(false)) {
                if (output == null) output = ArrayList<Any?>(input.size).apply { addAll(input.subList(0, index)) }
            } else {
                output?.add(card)
            }
        }
        return output ?: input
    }
}

/** All distances are screen pixels, matching the coordinates of a task's visible header. */
internal class RecentIconPress(val x: Float, val y: Float, private val slop: Int) {
    fun withinSlop(newX: Float, newY: Float): Boolean {
        val dx = newX - x
        val dy = newY - y
        return dx * dx + dy * dy <= slop.toFloat() * slop
    }
}
