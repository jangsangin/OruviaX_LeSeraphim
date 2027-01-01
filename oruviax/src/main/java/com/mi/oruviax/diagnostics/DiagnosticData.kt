package com.mi.oruviax.diagnostics

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import com.mi.oruviax.BuildConfig
import com.mi.oruviax.access.RootState
import com.mi.oruviax.access.activation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal const val CONTROL_GROUP = "oruvia_developer"
internal const val MANUAL = "developer_safe_mode"
internal const val AUTO = "developer_auto_safe_mode"
internal const val DEBUG_LOGS = "developer_debug_logging"
internal const val CACHE_REVISION = "developer_dex_cache_generation"
internal const val UNTIL = "developer_trace_until"
internal const val TAGS = "developer_trace_tags"
internal const val FPS = "show_fps_monitor"
internal const val DIAG_TAG = "OruviaX-Diag"

internal data class DeveloperState(
    val manual: Boolean = false, val automatic: Boolean = true, val debug: Boolean = false,
    val cache: Int = 0, val until: Long = 0L, val tags: Set<String> = emptySet(),
) {
    fun detailed(tag: String, now: Long) = debug ||
        (until > now && until - now in 1..900_000L && ("*" in tags || tag in tags))

    companion object {
        fun read(map: Map<String, *>) = DeveloperState(
            map[MANUAL] == true, map[AUTO] != false, map[DEBUG_LOGS] == true,
            map[CACHE_REVISION] as? Int ?: 0, map[UNTIL] as? Long ?: 0L,
            (map[TAGS] as? Set<*>)?.filterIsInstance<String>()?.toSet().orEmpty(),
        )
    }
}

internal data class DiagEvent(
    val time: Long, val generation: Long, val process: String, val kind: String, val name: String,
    val detail: String, val ms: Long,
) {
    fun line() = JSONObject().put("time", time).put("gen", generation).put("process", process)
        .put("kind", kind).put("name", name).put("detail", detail).put("ms", ms).toString()

    companion object {
        fun parse(line: String): DiagEvent? = runCatching {
            val row = JSONObject(line)
            DiagEvent(row.getLong("time"), row.getLong("gen"), row.getString("process"),
                row.getString("kind"), row.getString("name"), row.getString("detail"), row.getLong("ms"))
        }.getOrNull()
    }
}

internal fun List<DiagEvent>.latestProcesses(): List<DiagEvent> {
    val generations = groupBy { it.process }.mapValues { it.value.maxOf(DiagEvent::generation) }
    return filter { generations[it.process] == it.generation }
}

/** Diagnostic data stays local. No framework calls, disk reads or shell work in a crash callback. */
internal object DiagnosticData {
    private val bootTime = SystemClock.elapsedRealtime()
    private val firstFrame = AtomicBoolean()
    private val generation = System.currentTimeMillis()
    private val buffer = ArrayDeque<DiagEvent>()
    private val observed = LinkedHashSet<DiagEvent>()
    private val listeners = mutableMapOf<String, SharedPreferences.OnSharedPreferenceChangeListener>()
    private val lastReceipt = mutableMapOf<String, String>()
    private val seen = mutableSetOf<String>()
    private var process = "system"
    @Volatile private var controls = DeveloperState()
    @Volatile private var pauseListener: (() -> Unit)? = null
    val paused get() = controls.manual
    val automatic get() = controls.automatic
    val cacheGeneration get() = controls.cache

    fun appStarted(context: Context) {
        process = context.packageName
        controls = DeveloperState.read(context.getSharedPreferences(CONTROL_GROUP, Context.MODE_PRIVATE).all)
        event("startup", "Application", BuildConfig.VERSION_NAME)
    }

    fun firstDraw(view: View) {
        if (firstFrame.get()) return
        val observer = view.viewTreeObserver
        observer.addOnDrawListener(object : ViewTreeObserver.OnDrawListener {
            override fun onDraw() {
                if (!firstFrame.compareAndSet(false, true)) return
                event("startup", "First draw", ms = SystemClock.elapsedRealtime() - bootTime)
                view.post { if (observer.isAlive) observer.removeOnDrawListener(this) }
            }
        })
    }

    fun onPauseChanged(listener: () -> Unit) { pauseListener = listener }

    fun update(state: DeveloperState) {
        val changed = controls.manual != state.manual
        controls = state
        if (changed) pauseListener?.invoke()
    }

    fun host(name: String, prefs: SharedPreferences) {
        process = name
        observe(CONTROL_GROUP, prefs) { update(DeveloperState.read(it)) }
    }

    fun track(group: String, file: SharedPreferences) {
        observe(group, file) { values ->
            val current = ConfigTools.receipt(group, values)
            if (lastReceipt.put(group, current) != current) {
                event("config", group, current)
                trace("Config", "$group · ${values.size} keys")
            }
        }
    }

    @Synchronized private fun observe(group: String, file: SharedPreferences, read: (Map<String, *>) -> Unit) {
        if (group in listeners) return
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ ->
            synchronized(this) { runCatching { read(prefs.all) }.onFailure { failure(group, it) } }
        }
        listeners[group] = listener
        runCatching { file.registerOnSharedPreferenceChangeListener(listener) }.onFailure { failure(group, it) }
        read(file.all)
    }

    fun event(kind: String, name: String, detail: String = "", ms: Long = 0) {
        runCatching {
            val record = DiagEvent(System.currentTimeMillis(), generation, process, kind, name.take(160),
                if (kind == "config" || detail.isEmpty()) detail else redact(detail.take(720)), ms)
            synchronized(buffer) {
                if (buffer.size >= 500) buffer.removeFirst()
                buffer.addLast(record)
            }
            Log.i(DIAG_TAG, record.line())
        }.getOrNull()
    }

    fun trace(name: String, message: String) {
        val now = System.currentTimeMillis()
        if (controls.detailed(name, now) || controls.detailed(process, now)) event("log", name, message)
    }

    fun installed(target: java.lang.reflect.Executable) {
        FeatureProbe.installed()
        val name = target.declaringClass.name + "." + target.name.substringAfterLast('.')
        val now = System.currentTimeMillis()
        val detail = if (controls.detailed(process, now) || controls.detailed("Hooks", now)) target.toString() else ""
        event("installed", name, detail)
    }

    fun failure(name: String, error: Throwable) {
        FeatureProbe.failed(error)
        if (synchronized(seen) { seen.size < 120 && seen.add(name) })
            event("failure", name, error.javaClass.name + " " + error.message.orEmpty())
    }

    inline fun measure(name: String, block: () -> Unit) {
        val start = SystemClock.elapsedRealtime()
        try {
            block()
            event("initialization", name, ms = SystemClock.elapsedRealtime() - start)
        } catch (t: Throwable) {
            failure(name, t)
            throw t
        }
    }

    fun environment(context: Context): String = buildString {
        appendLine("OruviaX ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("${Build.BRAND} ${Build.MODEL} / ${Build.DEVICE}")
        appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) / ${Build.DISPLAY}")
        appendLine("${Build.FINGERPRINT} / ${Build.VERSION.SECURITY_PATCH}")
        appendLine("ABI ${Build.SUPPORTED_ABIS.joinToString()} / ${System.getProperty("os.version")}")
        runCatching { context.activation.access.snapshot.value }.getOrNull()?.let {
            appendLine("Root ${it.root} ${it.rootVersion.orEmpty()}")
            appendLine("Framework ${it.framework}")
        }
    }

    private fun local() = synchronized(buffer) { buffer.toList() }
    fun recentLog() = local().joinToString("\n") { "${it.time} ${it.kind} ${it.name} ${it.detail} ${it.ms}ms" }

    suspend fun events(context: Context): List<DiagEvent> = withContext(Dispatchers.IO) {
        val granted = context.activation.access.snapshot.value.root == RootState.Granted
        val remote = if (granted) readModuleLog() else emptyList()
        synchronized(observed) {
            if (!granted) observed.clear()
            observed.addAll(remote)
            val iterator = observed.iterator()
            while (observed.size > 2000 && iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
            (observed + local()).sortedBy { it.time }.takeLast(2000)
        }
    }

    suspend fun receipts(context: Context): Map<String, Map<String, String>> = events(context)
        .latestProcesses().filter { it.kind == "config" }.groupBy { it.process }.mapValues { (_, records) ->
            records.associate { it.name to it.detail }
        }

    // Limit reads to this module's own structured tag. A stalled root manager must not hang a page.
    private fun readModuleLog(): List<DiagEvent> {
        val child = runCatching {
            // logcat -t limits all system messages before tag selection. Apply the limit after filtering.
            ProcessBuilder("su", "-c", "/system/bin/logcat -b main -d -v raw -s OruviaX-Diag:I '*:S' | /system/bin/tail -n 3000").start()
        }.getOrNull() ?: return emptyList()
        val rows = ArrayList<DiagEvent>()
        val reader = thread(name = "OruviaX diagnostic reader", isDaemon = true) {
            runCatching { child.inputStream.bufferedReader().useLines { lines ->
                lines.take(3000).filter { it.startsWith('{') }.mapNotNull(DiagEvent::parse).forEach(rows::add)
            } }.onFailure { rows.clear() }
        }
        return try {
            if (!child.waitFor(3, TimeUnit.SECONDS)) return emptyList()
            reader.join(500)
            if (reader.isAlive || child.exitValue() != 0) emptyList() else rows
        } finally { child.destroyForcibly() }
    }

    fun redact(text: String) = DiagnosticPrivacy.redact(text)
}

internal object DiagnosticPrivacy {
    private val privateData by lazy { listOf(
        Regex("""(?i)\b(?:token|cookie|authorization|password|account|access_token|secret|imei|imsi|serial|android_id)\b["']?\s*[:=]\s*[^\r\n]+"""),
        Regex("""(?i)\b(?:https?://|content://|file://)\S+|[\w.+-]{1,64}@[\w.-]{1,253}\.\w+"""),
        Regex("""/(?:data/(?:data|user(?:_de)?|media)|storage|sdcard)/[^\s,;]+"""),
        Regex("""(?<![\w])(?:\+?\d[\d -]{8,16}\d|(?:\d{1,3}\.){3}\d{1,3}|(?:[\da-fA-F]{2}:){5}[\da-fA-F]{2})(?![\w])""")
    ) }
    fun redact(text: String) = privateData.fold(text) { result, pattern -> pattern.replace(result, "[…]") }
}
