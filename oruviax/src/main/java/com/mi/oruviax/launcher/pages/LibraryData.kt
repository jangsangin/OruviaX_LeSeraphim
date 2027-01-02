package com.mi.oruviax.launcher.pages

import android.content.Context
import com.mi.oruviax.launcher.icons.*
import com.mi.oruviax.launcher.layout.*
import java.lang.reflect.Modifier
import java.util.concurrent.Executor
import java.util.concurrent.ForkJoinPool
import java.util.concurrent.atomic.AtomicBoolean

internal fun Any?.member(name: String): Any? = this?.javaClass?.field(name)?.get(this)
internal fun Any?.query(name: String): Any? = this?.javaClass?.method(name)?.invoke(this)
internal fun LibraryHost.listPanel(list: Any?) = fromStore(list.member("mAllAppsStore"))

/** Bind once on the model thread. Do not make the desktop itself use drawer mode. */
internal class LibraryData(private val host: LibraryHost) {
    private val store = host.require(APPS + "OplusAllAppsStore")
    private val all = store.entry("getAllApps")
    private val current = store.entry("getApps")
    private val flags = store.slot("mModelFlags")
    private val replace = store.entry("setApps", current.returnType, INT, INT, INT)
    private val parsing = AtomicBoolean()

    private fun bindStandard() = with(host) {
        val standard = require(HOME + "model.OplusStandardLoaderResults")
        val bindApps = standard.entry("shouldBindAllAppsForTaskbar")
        val prepare = standard.entry("preBindAllApps")
        val context = Context::class.java
        val categoryMap = require(APPS + "categoryfolder.CategoryMoveHelper")
            .entry("loadCategoryMapFromDatabase", context, BOOL)
        val assets = type("s2.l")?.takeIf { it.method("q", context)?.returnType == it }
            ?: sequenceOf("rl5", "mm5", "hm5").mapNotNull(::type).singleOrNull {
                it.method("o", context)?.returnType == it && it.method("y", ArrayList::class.java)?.returnType == Void.TYPE
            }
            ?: symbols.owner("launcher_initAssetData", arguments = arrayOf(context), result = Void.TYPE)
        val instance = assets.declaredMethods.single {
            Modifier.isStatic(it.modifiers) && it.returnType == assets && it.parameterTypes.singleOrNull() == context
        }.apply { isAccessible = true }
        val update = when (assets.name) {
            "s2.l" -> assets.entry("z", ArrayList::class.java)
            "rl5", "mm5", "hm5" -> assets.entry("y", ArrayList::class.java)
            else -> symbols.dex.findMethod {
                matcher { declaredClass = assets.name; paramTypes("java.util.ArrayList"); returnType = "void"; usingStrings("") }
            }.single { !Modifier.isStatic(it.modifiers) }.getMethodInstance(loader).apply { isAccessible = true }
        }
        val colors = type(APPS + "colorfilter.DrawerIconPalette")?.method("parseAllColorDatas")
        val executor = sequenceOf("ej.a", "bk3", "xj3", "hk3").mapNotNull { type(it)?.field("a") }
            .firstOrNull { Modifier.isStatic(it.modifiers) && Executor::class.java.isAssignableFrom(it.type) }
        after(prepare) { call, _ ->
            val result = call.thisObject
            if (!enabled || result?.javaClass != standard) return@after
            val ctx = result.member("mApp").query("getContext") as? Context ?: return@after
            val data = result.member("mBgAllAppsList").member("data") as? ArrayList<*> ?: return@after
            categoryMap.invoke(null, ctx, false)
            update.invoke(instance.invoke(null, ctx), data)
            if (colors != null && parsing.compareAndSet(false, true)) {
                try {
                    val worker = executor?.get(null) as? Executor ?: ForkJoinPool.commonPool()
                    worker.execute {
                        try { if (enabled) bind("library palette") { colors.invoke(null) } }
                        finally { parsing.set(false) }
                    }
                } catch (error: Throwable) { parsing.set(false); throw error }
            }
        }
        check(installed(prepare))
        around(bindApps) { call ->
            if (enabled && call.thisObject?.javaClass == standard) true else call.proceed()
        }
        check(installed(bindApps))
        deopt(standard.name, "preBindAllApps", "bindAllApps")
    }

    fun install() = with(host) {
        val lists = apps.methodsNamed("getAppsList").single { it.parameterTypes.getOrNull(1)?.isAssignableFrom(store) == true }
        around(lists) { call ->
            creating.get()?.let { panel -> if (store.isInstance(call.getArg(1))) panel.store = call.getArg(1) }
            call.proceed()
        }
        // Timed and batched updates both reach the base store, bypassing the no-arg override.
        for (method in listOf(require(APPS + "AllAppsStore").entry("notifyUpdate"), replace)) {
            after(method) { call, _ ->
                if (enabled) for (session in sessions) session.panel?.sync(call.thisObject)
            }
        }
        store.methodsNamed("addOrUpdateApps").forEach { method ->
            around(method) { if (fromStore(it.thisObject) != null) asDrawer { it.proceed() } else it.proceed() }
        }
        deopt(store.name, "addOrUpdateApps", "setApps")
        type(APPS + "LauncherAlphabeticalAppsList")?.methodsNamed("refillCategoryAdapterItemsPredictedApps",
            "refillCategoryAdapterItemsRecentAddApps")?.filter { it.returnType == Void.TYPE }?.forEach { method ->
            around(method) { if (listPanel(it.thisObject) != null) null else it.proceed() }
        }
        type(APPS + "OplusAlphabeticalAppsList")?.methodsNamed("getTargetPredictedApps")
            ?.filter { it.parameterCount > 0 && it.returnType == List::class.java }?.forEach { method ->
                around(method) { if (fromStore(it.getArg(0)) != null) emptyList<Any>() else it.proceed() }
            }
        type(APPS + "AllAppsUtils")?.methodsNamed("isNeedRefillPredictionsApps")?.filter { it.parameterCount >= 3 }
            ?.forEach { method -> around(method) { if (listPanel(it.getArg(2)) != null) false else it.proceed() } }
        for (name in listOf(APPS + "LauncherAllAppsGridAdapter", APPS + "OplusAllAppsGridAdapter",
            SEARCH + "OplusAllAppsSearchAdapter")) {
            val adapter = type(name) ?: continue
            val field = adapter.field("mApps") ?: continue
            val count = name.endsWith(".LauncherAllAppsGridAdapter")
            adapter.methodsNamed(if (count) "getItemCount" else "getEmptyHeaderHeight").forEach { method ->
                around(method) { call ->
                    if (listPanel(field.get(call.thisObject)) == null) call.proceed()
                    else if (count) asDrawer { call.proceed() } else 0
                }
            }
        }
        check(installed(lists, replace))
        standardReady = runCatching { bindStandard() }.onFailure {
            bind("standard category loader") { throw it }
        }.isSuccess
    }

    var standardReady = false
        private set

    // Mirror only complete installation snapshots. A filter/search or a half-bound batch must never
    // empty the original drawer. The same references plus model flags make repeated notices a no-op.
    fun copy(from: Any, to: Any, toLibrary: Boolean) {
        val snapshot = all.invoke(from) as? Array<*> ?: return
        if (snapshot.any { it == null } || snapshot.isEmpty()) return
        val old = all.invoke(to) as? Array<*>
        val model = flags.getInt(from)
        if (old != null && old.size == snapshot.size && flags.getInt(to) == model &&
            snapshot.indices.all { snapshot[it] === old[it] }) return
        if (toLibrary) host.asDrawer { replace.invoke(to, snapshot, 0, snapshot.size, model) }
        else {
            // getApps() enumerates the component map in a different order on 17.6.3. Use it
            // only to check completeness, never to overwrite the order of the original drawer.
            val indexed = current.invoke(from) as? Array<*> ?: return
            if (indexed.size != snapshot.size) return
            val seen = java.util.IdentityHashMap<Any, Boolean>(indexed.size)
            for (item in indexed) if (item != null) seen[item] = true
            if (snapshot.any { !seen.containsKey(it) }) return
            host.drawing.during(false) { replace.invoke(to, snapshot, 0, snapshot.size, model) }
        }
    }

    fun ensure(panel: LibraryPanel) {
        val list = panel.apps.query("getAppsForCategory") ?: return
        if ((list.query("getCategoryAdapterItems") as? List<*>)?.isEmpty() != true) return
        if ((current.invoke(panel.store) as? Array<*>)?.isNotEmpty() != true) return
        host.asDrawer {
            list.query("invalidateCategoryDataFingerprint")
            list.javaClass.field("isNeedAnimation")?.setBoolean(list, false)
            list.query("onAppsUpdated")
        }
    }
}
