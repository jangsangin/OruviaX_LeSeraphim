package com.mi.oruviax.launcher.layout

import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.diagnostics.GuardDexCache
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Executable
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/** Used only when a stable signature cannot be resolved from the launcher class loader.
 * Never retain a mapped APK or DexKit objects in a view callback. Ambiguous matches are rejected. */
internal class LayoutSymbols(private val loader: ClassLoader, private val apk: String) : AutoCloseable {
    private var bridge: DexKitBridge? = null
    private var cache: GuardDexCache? = null
    private var started = 0L
    private var hits = 0
    private var misses = 0
    val dex: DexKitBridge get() = bridge ?: run {
        started = System.nanoTime()
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk).also { bridge = it; it.setThreadNum(1) }
    }

    override fun close() {
        val active = bridge
        bridge = null
        val session = cache
        cache = null
        try {
            active?.close()
        } finally {
            if (active != null) {
                session?.save()
                val detail = when {
                    misses > 0 -> "descriptor cache miss; targets resolved"
                    hits > 0 -> "descriptor cache hit; no scan"
                    else -> "Shared APK queries and session cleanup"
                }
                DiagnosticData.event("dex", "DexKit session", "$detail; hits=$hits; misses=$misses",
                    (System.nanoTime() - started) / 1_000_000)
            }
            hits = 0
            misses = 0
        }
    }

    private fun session() = cache?.takeIf { it.generation == DiagnosticData.cacheGeneration }
        ?: GuardDexCache.open(apk).also { cache = it }

    /** Same cache for a search that is more than its anchors, such as callers or invocations. */
    fun remember(label: String, search: () -> List<MethodData>): List<MethodData> {
        val active = dex
        val index = session().index
        // One entry holds 64 descriptors. The last one is never full, so a lost entry reads as a miss.
        val known = mutableListOf<MethodData>()
        for (part in 0 until 8) {
            val rows = index.resolve("@$label#$part") { signature ->
                active.getMethodData(signature)?.takeIf { it.descriptor == signature }
            } ?: break
            known += rows
            if (rows.size < 64) {
                hits++
                return known
            }
        }
        misses++
        val methods = search()
        if (methods.isNotEmpty() && methods.size % 64 != 0 && methods.size < 512) methods.chunked(64).forEachIndexed { part, rows ->
            runCatching { index.remember("@$label#$part", rows.map { it.descriptor }) }
        }
        return methods
    }

    fun find(vararg anchors: String): List<MethodData> {
        val active = dex
        val session = session()
        val key = anchors.joinToString("") { "${it.length}:$it" }
        DiagnosticData.trace("DexKit", "Resolving ${anchors.size} anchors · $hits cached · $misses scans")
        session.index.resolve(key) { signature ->
            active.getMethodData(signature)?.takeIf { it.descriptor == signature }
        }?.let {
            hits++
            return it
        }
        misses++
        val methods = active.findMethod { matcher { usingStrings(*anchors) } }
        if (methods.size in 1..64) runCatching { session.index.remember(key, methods.map { it.descriptor }) }
        return methods
    }

    fun owner(vararg anchors: String, arguments: Array<Class<*>>? = null, result: Class<*>? = null): Class<*> {
        val name = find(*anchors).filter { data ->
            (arguments == null || data.paramTypeNames == arguments.map { it.typeName }) &&
                (result == null || data.returnTypeName == result.typeName)
        }.map { it.className }.distinct().single()
        return loader.loadClass(name)
    }
    fun methodName(anchor: String) = find(anchor).single().name
    fun data(method: Method) = checkNotNull(dex.getMethodData(method))

    fun mode(owner: Class<*>, value: String): Method {
        val field = loader.loadClass(LAUNCH + "mode.LauncherMode").declaredFields.single {
            it.isEnumConstant && (it.get(null) as Enum<*>).name.equals(value, true)
        }
        return checkNotNull(dex.getFieldData(field)).readers.single {
            it.className == owner.name && it.returnTypeName == "boolean" && it.paramCount == 0
        }.getMethodInstance(loader).apply { isAccessible = true }
    }

    fun menu(): MethodData {
        val name = TOGGLE + "adapter.ToggleBarDialogLayoutAdapter"
        return if (runCatching { loader.loadClass(name) }.isSuccess) {
            find("selectionStateInfo").single { it.className == name && it.isConstructor }
        } else find("initToggleBarLayoutConfigs: can not find selected item for current layout[",
            "showBottomDialog : wordless desktop opened = ").single { it.paramCount == 0 && it.returnTypeName == "void" }
    }
    fun row(): MethodData = dex.findMethod {
        matcher { declaredClass = TOGGLE + "item.ToggleBarLayoutConfigItem"; paramTypes(); returnType = "int" }
    }.single { it.invokes.any { call -> call.paramCount == 0 && call.returnTypeName == "boolean" } }

    private fun List<MethodData>.match(owner: Class<*>, result: Class<*>, parameters: Array<out Class<*>>) =
        filter { it.className == owner.name && it.returnTypeName == result.typeName &&
            it.paramTypeNames == parameters.map { type -> type.typeName } }.distinctBy { it.descriptor }

    fun calledByMenu(owner: Class<*>, result: Class<*>, vararg parameters: Class<*>) =
        menu().invokes.match(owner, result, parameters).single().getMethodInstance(loader).apply { isAccessible = true }

    fun caller(options: Method, owner: Class<*>, result: Class<*>, vararg parameters: Class<*>): Method {
        val wordless = row().invokes.single { it.paramCount == 0 && it.returnTypeName == "boolean" }.descriptor
        return data(options).callers.match(owner, result, parameters).single { candidate ->
            candidate.invokes.any { it.descriptor == wordless }
        }.getMethodInstance(loader)
    }
    fun constructorsCalledBy(method: Method) = data(method).invokes.filter { it.isConstructor &&
        it.paramTypeNames == method.parameterTypes.map { type -> type.typeName } }
        .map { it.getConstructorInstance(loader).declaringClass }

    fun callers(vararg methods: Method): List<Executable> = methods.flatMap { data(it).callers }
        .distinctBy { it.descriptor }.mapNotNull { caller ->
            runCatching {
                if (caller.isConstructor) caller.getConstructorInstance(loader) else caller.getMethodInstance(loader)
            }.getOrNull()
        }
    fun listField(count: Method) = data(count).usingFields.map { it.field }.distinctBy { it.descriptor }.single {
        it.typeName == "java.util.ArrayList" && !Modifier.isStatic(it.modifiers)
    }.getFieldInstance(loader).apply { isAccessible = true }
}
