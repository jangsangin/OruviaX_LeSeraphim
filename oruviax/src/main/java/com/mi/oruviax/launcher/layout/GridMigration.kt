package com.mi.oruviax.launcher.layout

import android.app.Activity
import android.content.Context
import android.util.Log
import android.view.ViewGroup
import android.widget.Toast
import com.mi.oruviax.launcher.icons.HOME
import com.mi.oruviax.launcher.icons.LAUNCHER
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.methodsNamed
import com.mi.oruviax.launcher.icons.slot
import java.lang.reflect.Modifier

/** One request per explicit grid edit. Debounce consecutive column and row changes,
 * and never move icons during a drag, a desktop transition or another native migration. */
internal class GridMigration(private val host: LayoutHost) {
    private var pending: GridRequest? = null
    private var running: GridRequest? = null
    private var last: String? = null
    private var activeTask: Any? = null
    private var starting = false
    private var prepared = false
    private var api: GridApi? = null
    private var menu: GridMenu? = null
    private val check = Runnable {
        runCatching { applyLatest() }.onFailure {
            pending = null
            Log.w("OruviaX-Grid", "Skipping unavailable layout", it)
            showFailure()
        }
    }

    fun prepare() {
        if (prepared) return
        prepared = true
        val (target, menu) = try {
            val api = GridApi(host)
            api to GridMenu(host, api)
        } finally { host.symbols.close() }
        menu.install()
        host.after(target.task) { call, _ -> if (starting) activeTask = call.thisObject }
        host.after(target.completed) { call, _ ->
            if (activeTask != null && activeTask === call.thisObject) {
                val success = call.getArg(0) == true
                host.main.post { finish(target, success) }
            }
        }
        check(host.installed(target.task, target.completed))
        this.menu = menu
        api = target
    }

    fun offer(request: GridRequest?) {
        val next = request?.takeIf { it.current(System.currentTimeMillis()) && it.token != last }
        if (pending == next) return
        pending = next
        host.main.removeCallbacks(check)
        if (next != null && running == null) host.main.postDelayed(check, 650)
    }

    private fun applyLatest() {
        val request = pending ?: return
        if (running != null) return
        if (!request.current(System.currentTimeMillis()) || request.grid != host.settings.grid) {
            pending = null
            return
        }
        prepare()
        val target = checkNotNull(api)
        val activity = host.activity
        if (activity == null || menu?.editing() == true || !target.ready(activity)) {
            host.main.postDelayed(check, 500)
            return
        }
        val ack = activity.getSharedPreferences("oruvia_grid", Context.MODE_PRIVATE)
        pending = null
        last = request.token
        if (ack.getString("handled", null) == request.token) return
        if (!target.allowed()) return showFailure()
        val before = target.current(activity) ?: return showFailure()
        if (!host.stillRequested(request)) return
        // Persist the receipt before entering the native writer so process recreation can't replay it.
        if (!ack.edit().putString("handled", request.token).commit()) return showFailure()
        if (before == request.grid) return
        running = request
        starting = true
        try {
            target.invoke(activity, request.grid)
            check(target.started(activeTask))
        } catch (failure: Throwable) {
            if (!target.started(activeTask) && target.idle()) {
                runCatching { target.restorePreview(activity, before) }.onFailure { restoreError ->
                    if (restoreError !== failure) failure.addSuppressed(restoreError)
                }
            }
            running = null
            activeTask = null
            throw failure
        } finally { starting = false }
    }

    private fun finish(target: GridApi, success: Boolean) {
        val done = running ?: return
        activeTask = null
        running = null
        val result = runCatching { host.activity?.let(target::current) }.getOrNull()
        // Native onPostExecute already displays a failure message for rejected layouts.
        if (success && result != done.grid) showFailure()
        if (pending != null) host.main.postDelayed(check, 350)
    }

    private fun showFailure() {
        val activity = host.activity ?: return
        host.bind("notify grid failure") {
            val source = activity.createPackageContext("com.mi.oruviax", 0)
            val id = source.resources.getIdentifier("launcher_custom_grid_apply_failed", "string", source.packageName)
            if (id != 0) Toast.makeText(activity, source.getString(id), Toast.LENGTH_SHORT).show()
        }
    }
}

internal const val TOGGLE = LAUNCH + "togglebar."

@Suppress("DEPRECATION") // Both supported launcher contracts execute their native writer via AsyncTask.
internal class GridApi(private val host: LayoutHost) {
    private val launcher = host.require(LAUNCHER)
    private val named = host.type(TOGGLE + "LayoutSettingsHelper")
    val legacy = host.type(TOGGLE + "adapter.ToggleBarDialogLayoutAdapter") != null
    // Resolve the reader and its companion classes as one layout. In particular
    // both adapter lists have the same type but only one drives getItemCount().
    internal enum class GridNames(
        val reader: String, val adapter: String, val helper: String, val task: String,
        val wordless: String, val menu: String, val visible: String,
    ) {
        V3("rkb", "m9b", "ox5", "nx5", "z3c", "kab", "v"),
        V4("xnb", "ecb", "ny5", "my5", "r7c", "edb", "v"),
        V5("inb", "pbb", "dy5", "cy5", "d7c", "mcb", "u"),
    }
    val names = if (legacy) null else GridNames.entries.singleOrNull { entry ->
        val reader = host.type(entry.reader) ?: return@singleOrNull false
        reader.method("f")?.returnType == ArrayList::class.java && reader.method("C", INT, INT)?.returnType == BOOL &&
            reader.method("b", Context::class.java)?.returnType == IntArray::class.java &&
            host.type(entry.adapter)?.field(entry.visible)?.type == ArrayList::class.java
    }
    private val profile = names?.let { host.require(it.reader) }
    val direct get() = names != null
    val adapter = if (legacy) host.require(TOGGLE + "adapter.ToggleBarDialogLayoutAdapter")
        else names?.let { host.require(it.adapter) }
            ?: host.symbols.owner("updateLayoutConfigs : inoperable update, mAllLayoutConfigs.isEmpty()")
    private val mode = host.modeManager() ?: host.symbols.owner("change but idp is null")
    private val instance = mode.declaredMethods.single {
        it.parameterCount == 0 && it.returnType == mode && Modifier.isStatic(it.modifiers)
    }.apply { isAccessible = true }
    private val simple = mode.method("isInSimpleMode") ?: if (direct) checkNotNull(mode.method("m"))
        else host.symbols.mode(mode, "Simple")
    private val large = adapter.declaredFields.single {
        it.type == BOOL && Modifier.isStatic(it.modifiers)
    }.apply { isAccessible = true }
    private val readClass = profile ?: host.symbols.owner("layout_cellcount_x", "layout_cellcount_y",
        arguments = arrayOf(Context::class.java), result = IntArray::class.java)
    val options = if (profile != null) checkNotNull(profile.method("f"))
        else host.symbols.calledByMenu(readClass, ArrayList::class.java)
    private val read = if (profile != null) checkNotNull(profile.method("b", Context::class.java))
        else host.symbols.calledByMenu(readClass, IntArray::class.java, Context::class.java)
    val supported = if (profile != null) checkNotNull(profile.method("C", INT, INT))
        else host.symbols.caller(options, readClass, BOOL, INT, INT)
    private val helper = named ?: names?.let { host.require(it.helper) }
        ?: host.symbols.owner("applyLayoutSettings, column = ")
    private val apply = helper.methodsNamed(if (named != null) "applyLayoutSettings" else if (profile != null) "b"
        else host.symbols.methodName("applyLayoutSettings, column = ")).single {
        Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE &&
            (it.parameterTypes.contentEquals(arrayOf(launcher, INT, INT)) ||
                it.parameterTypes.contentEquals(arrayOf(launcher, INT, INT, BOOL)))
    }.apply { isAccessible = true }
    private val tasks = when {
        named != null -> named.declaredClasses.toList()
        names != null -> listOf(host.require(names.task))
        else -> host.symbols.constructorsCalledBy(apply)
    }
    val task = tasks.filter { android.os.AsyncTask::class.java.isAssignableFrom(it) }
        .flatMap { it.declaredConstructors.toList() }.single { it.parameterTypes.contentEquals(apply.parameterTypes) }
    val completed = task.declaringClass.getDeclaredMethod("onPostExecute", Any::class.java)
    private val busyFlags = if (named == null) listOf("h", "i", "j").map { name ->
        helper.slot(name).also { check(it.type == BOOL && Modifier.isStatic(it.modifiers)) }
    } else emptyList()
    private val busyCalls = if (named == null) emptyList() else listOf("getSIsSwitchingCurrentCellLayout",
        "isInApplySwitchLayout", "isCurrentCellLayoutInAdjustment").map { checkNotNull(named.method(it)) }
    private val workspace = launcher.getMethod("getWorkspace")
    private val loading = launcher.getMethod("isWorkspaceLoading")
    private val controller = launcher.getMethod("getDragController")
    private val dragging = controller.returnType.getMethod("isDragging")
    private val states = launcher.getMethod("getStateManager")
    private val moving = states.returnType.getMethod("isInTransition")
    private val state = states.returnType.getMethod("getState")
    private val normal = host.require(HOME + "LauncherState").slot("NORMAL")
    private val background = host.require(HOME + "LauncherState").field("BACKGROUND_APP")
    private val setGrid = host.require(HOME + "OplusCellLayout").method("setGridSize", INT, INT, BOOL)

    init {
        check(simple.returnType == BOOL && listOf(read, options, supported).all { Modifier.isStatic(it.modifiers) })
    }
    fun allowed() = !large.getBoolean(null) && simple.invoke(instance.invoke(null)) == false
    fun idle() = busyFlags.none { it.getBoolean(null) } && busyCalls.none { it.invoke(null) == true }
    fun started(task: Any?) = (task as? android.os.AsyncTask<*, *, *>)?.status?.let {
        it != android.os.AsyncTask.Status.PENDING
    } == true
    fun ready(activity: Activity): Boolean {
        if (!idle() || loading.invoke(activity) != false || dragging.invoke(controller.invoke(activity)) != false) return false
        if ((workspace.invoke(activity) as? ViewGroup ?: return false).childCount == 0) return false
        val manager = states.invoke(activity) ?: return false
        if (moving.invoke(manager) != false) return false
        val current = state.invoke(manager) ?: return false
        return current === normal.get(null) || current === background?.get(null)
    }
    fun current(context: Context): DesktopGrid? {
        val size = read.invoke(null, context) as? IntArray ?: return null
        if (size.size != 2 || size[0] <= 0 || size[1] <= 0) return null
        return DesktopGrid(true, size[0], size[1])
    }
    fun invoke(activity: Activity, grid: DesktopGrid) {
        if (apply.parameterCount == 4) apply.invoke(null, activity, grid.columns, grid.rows, false)
        else apply.invoke(null, activity, grid.columns, grid.rows)
    }
    fun restorePreview(activity: Activity, grid: DesktopGrid) {
        val views = workspace.invoke(activity) as? ViewGroup ?: return
        val restore = setGrid ?: return
        for (index in 0 until views.childCount) {
            val cell = views.getChildAt(index)
            if (restore.declaringClass.isInstance(cell)) restore.invoke(cell, grid.columns, grid.rows, false)
        }
    }
}
