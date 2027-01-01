package com.mi.oruviax.seraphim.launcher

import android.content.pm.ApplicationInfo
import android.util.AtomicFile
import com.mi.oruviax.BuildConfig
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.seraphim.HookLog
import com.mi.oruviax.seraphim.HostClassLookup
import com.mi.oruviax.scopes.HostReflect
import org.json.JSONObject
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.FieldData
import org.luckypray.dexkit.result.MethodData
import org.luckypray.dexkit.wrap.DexField
import org.luckypray.dexkit.wrap.DexMethod
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Method

/** Obfuscated launcher members, found once per launcher APK and module build and then read from a small file. */
internal object LauncherDexResolver {
    private var path: String? = null
    private var file: File? = null
    private var identity = ""
    private var targets = JSONObject()

    @Synchronized fun bind(apk: String) {
        if (path == apk) return
        path = apk
        val source = File(apk)
        identity = listOf(apk, source.length(), source.lastModified(), BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE,
            DiagnosticData.cacheGeneration).joinToString("|")
        file = cacheDirectory()?.let { File(it, "oruviax-seraphim-targets.json") }
        val saved = file?.takeIf(File::isFile)?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }
        targets = saved?.takeIf { it.optString("identity") == identity }?.optJSONObject("targets") ?: JSONObject()
    }

    private fun cacheDirectory(): File? = runCatching {
        val thread = HostClassLookup.load("android.app.ActivityThread").getMethod("currentActivityThread").invoke(null)
            ?: return null
        val bound = HostReflect.getObjectField(thread, "mBoundApplication") ?: return null
        (HostReflect.getObjectField(bound, "appInfo") as? ApplicationInfo)?.dataDir?.let { File(it, "code_cache") }
    }.getOrNull()

    @Synchronized private fun <T : Any> resolve(key: String, query: (DexKitBridge) -> String, load: (String) -> T): T {
        val apk = requireNotNull(path) { "Launcher APK was not bound" }
        targets.optString(key).takeIf(String::isNotEmpty)?.let { saved ->
            runCatching { load(saved) }.getOrNull()?.let { return it }
            targets.remove(key)
        }
        val descriptor = scan(apk, query)
        val result = load(descriptor)
        targets.put(key, descriptor)
        save()
        HookLog.i("LauncherTargets", "$key resolved: $descriptor")
        return result
    }

    private fun save() {
        val target = file ?: return
        runCatching {
            target.parentFile?.mkdirs()
            val atomic = AtomicFile(target)
            val stream = atomic.startWrite()
            try {
                stream.write(JSONObject().put("identity", identity).put("targets", targets).toString().toByteArray())
                atomic.finishWrite(stream)
            } catch (error: Throwable) {
                atomic.failWrite(stream)
                throw error
            }
        }.onFailure { HookLog.w("LauncherTargets", "Unable to persist launcher metadata", it) }
    }

    private var sharing = false
    private var bridge: DexKitBridge? = null

    /** The first start after an update resolves many names. They share one scan, closed at the end. */
    @Synchronized fun shared(action: () -> Unit) {
        sharing = true
        try {
            action()
        } finally {
            sharing = false
            bridge?.close()
            bridge = null
        }
    }

    private fun <T> scan(apk: String, query: (DexKitBridge) -> T): T {
        if (!sharing) return scanApk(apk, query)
        return query(bridge ?: openApk(apk).also { bridge = it })
    }

    fun type(loader: ClassLoader, key: String, query: (DexKitBridge) -> String): Class<*> =
        resolve("type:$key", query) { HostClassLookup.load(it, false, loader) }

    fun method(loader: ClassLoader, key: String, query: (DexKitBridge) -> MethodData): Method =
        resolve("method:$key", { query(it).descriptor }) {
            DexMethod(it).getMethodInstance(loader).apply { isAccessible = true }
        }

    /** Where the launcher calls [target]. Constructors and static initializers are left out. */
    fun callers(loader: ClassLoader, target: Method): List<Method> =
        resolve("callers:${DexMethod(target).serialize()}", { dex ->
            dex.getMethodData(target)?.callers.orEmpty().filter { it.isMethod }.joinToString("\n") { it.descriptor }
                .ifEmpty { error("No caller of ${target.name}") }
        }) { saved -> saved.lines().map { DexMethod(it).getMethodInstance(loader) } }

    fun field(loader: ClassLoader, key: String, query: (DexKitBridge) -> FieldData): Field =
        resolve("field:$key", { query(it).descriptor }) {
            DexField(it).getFieldInstance(loader).apply { isAccessible = true }
        }
}

private fun openApk(apk: String): DexKitBridge {
    System.loadLibrary("dexkit")
    return DexKitBridge.create(apk).also { it.setThreadNum(1) }
}

/** One scan of an APK. The bridge is closed before the result is used. */
internal fun <T> scanApk(apk: String, query: (DexKitBridge) -> T): T = openApk(apk).use(query)
