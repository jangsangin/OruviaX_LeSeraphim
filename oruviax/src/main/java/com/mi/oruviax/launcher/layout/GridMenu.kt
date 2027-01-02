package com.mi.oruviax.launcher.layout

import android.graphics.Canvas
import android.util.Pair as NativePair
import android.view.View
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.slot
import com.mi.oruviax.launcher.tryDeoptimize
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.WeakHashMap

private data class Option(val x: Int, val rows: Int, val hidden: Int) {
    fun size(noLabels: Boolean) = x to if (noLabels) hidden else rows
    fun native() = NativePair(x, NativePair(rows, hidden))
}
private fun DesktopGrid.choices() = buildList {
    for (x in minOf(4, columns)..columns) for (y in minOf(6, rows)..rows) add(Option(x, y, y + 1))
    add(Option(columns, rows, rows))
}

internal class GridMenu(private val host: LayoutHost, private val api: GridApi) {
    private val adapter = api.adapter
    private val item = host.require(TOGGLE + "item.ToggleBarLayoutConfigItem")
    private val symbols = host.symbols
    private val hidden = api.names?.let { checkNotNull(host.require(it.wordless).method("h")) }
        ?: symbols.row().invokes.single { it.paramCount == 0 && it.returnTypeName == "boolean" }
            .getMethodInstance(host.loader).apply { isAccessible = true }
    private val create = if (api.legacy) item.getDeclaredConstructor().apply { isAccessible = true } else null
    private val axis = when {
        create == null -> {
            val rows = if (item.field("p")?.type == INT) listOf("p", "q") else listOf("q", "r")
            rows.map { item.slot(it).also { field -> check(field.type == INT && !Modifier.isStatic(field.modifiers)) } }
        }
        else -> {
            val row = symbols.row()
            val fields = row.usingFields.map { it.field }.distinctBy { it.descriptor }
                .filter { it.typeName == "int" && !Modifier.isStatic(it.modifiers) }
                .map { it.getFieldInstance(host.loader).apply { isAccessible = true } }
            check(fields.size == 2)
            val probe = create.newInstance()
            fields.forEachIndexed { i, f -> f.setInt(probe, i + 1) }
            val active = row.getMethodInstance(host.loader).apply { isAccessible = true }.invoke(probe) as Int
            check(active in 1..2)
            if ((active == 2) == wordless()) fields else fields.reversed()
        }
    }
    private fun Class<*>.one(type: Class<*>, skip: List<Field> = emptyList()) = declaredFields.single {
        it !in skip && it.type == type && !Modifier.isStatic(it.modifiers)
    }.apply { isAccessible = true }

    private val columns = item.one(INT, axis)
    private val checked = item.one(BOOL)
    private val visible = api.names?.let { adapter.slot(it.visible) }
        ?: symbols.listField(adapter.getDeclaredMethod("getItemCount"))
    private val all = adapter.one(ArrayList::class.java, listOf(visible))
    private val position = adapter.one(INT)
    private val refresh = if (api.direct) checkNotNull(adapter.method("g", BOOL)) else
        symbols.find("updateLayoutConfigs : inoperable update, mAllLayoutConfigs.isEmpty()")
            .single { it.className == adapter.name && it.paramTypeNames == listOf("boolean") }.getMethodInstance(host.loader)
    private val open: Executable = when {
        api.names != null -> checkNotNull(host.require(api.names.menu).method("w"))
        api.legacy -> symbols.menu().getConstructorInstance(host.loader)
        else -> symbols.menu().getMethodInstance(host.loader)
    }
    private val owner = if (api.legacy) null else open.declaringClass.one(adapter)
    private val callers = if (api.direct) listOf(open, refresh, api.supported)
        else symbols.callers(refresh, api.options, api.supported) + open
    private val pinned = WeakHashMap<Any, DesktopGrid>()
    private val recycler = adapter.method("getMRecyclerView")
    private val recyclerField = if (recycler != null) null else checkNotNull(adapter.superclass).declaredFields.single {
        it.type.name == "androidx.recyclerview.widget.RecyclerView" && !Modifier.isStatic(it.modifiers)
    }.apply { isAccessible = true }

    fun editing() = pinned.keys.any {
        val list = (recycler?.invoke(it) ?: recyclerField?.get(it)) as? View
        list?.isAttachedToWindow == true
    }

    private fun wordless() = hidden.invoke(null) == true
    private fun active() = host.settings.grid.takeIf { it.enabled && it.valid && api.allowed() }
    private fun get(item: Any) = Option(columns.getInt(item), axis[0].getInt(item), axis[1].getInt(item))
    private fun Field.items(value: Any): ArrayList<Any> {
        @Suppress("UNCHECKED_CAST")
        return get(value) as ArrayList<Any>
    }

    private fun selected(adapter: Any): Option? {
        val items = visible.items(adapter)
        return (items.firstOrNull { checked.getBoolean(it) } ?: items.getOrNull(position.getInt(adapter)))?.let(::get)
    }

    // Only append entries hidden by the stock filter if they match a user-enabled grid.
    // Prepare both collections first so a failed field lookup never empties the launcher list.
    private fun sync(obj: Any, grid: DesktopGrid, noLabels: Boolean, previous: Option?) {
        val shown = visible.items(obj)
        val full = all.items(obj)
        if (shown === full || shown.isEmpty() && full.isEmpty()) return
        val choices = grid.choices()
        val candidates = (full.ifEmpty { shown }).toMutableList()
        val indexed = candidates.associateBy(::get).toMutableMap()
        if (create != null) for (choice in choices) if (choice !in indexed) {
            val extra = create.newInstance()
            columns.setInt(extra, choice.x)
            axis[0].setInt(extra, choice.rows)
            axis[1].setInt(extra, choice.hidden)
            candidates += extra
            indexed[choice] = extra
        }
        val list = (shown + choices.mapNotNull(indexed::get)).distinctBy { get(it).size(noLabels) }
        val keys = list.map { get(it).size(noLabels) }
        val chosen = listOfNotNull(previous, selected(obj)).map { keys.indexOf(it.size(noLabels)) }
            .firstOrNull { it >= 0 } ?: return
        val entries = (candidates + list + shown)
        entries.forEach { checked.getBoolean(it) }
        entries.forEach { checked.setBoolean(it, it === list[chosen]) }
        position.setInt(obj, chosen)
        if (candidates.size != full.size) { full.clear(); full.addAll(candidates) }
        shown.clear()
        shown.addAll(list)
    }

    fun install() {
        check(Modifier.isStatic(hidden.modifiers) && hidden.returnType == BOOL)
        callers.forEach(host.api::tryDeoptimize)
        host.around(api.options) { call ->
            val native = call.proceed()
            val entries = native as? ArrayList<*> ?: return@around native
            val grid = active() ?: return@around native
            if (entries.any { it !is NativePair<*, *> || it.first !is Int || it.second !is NativePair<*, *> }) return@around native
            ArrayList<Any?>(entries).apply { for (option in grid.choices()) if (option.native() !in this) add(option.native()) }
        }
        host.around(api.supported) { call ->
            if (call.proceed() == true) return@around true
            val grid = active() ?: return@around false
            val x = call.getArg(0) as Int
            val y = call.getArg(1) as Int
            val hide = wordless()
            (x != -1 || y != -1) && grid.choices().any {
                (x == -1 || it.x == x) && (y == -1 || it.size(hide).second == y)
            }
        }
        host.around(refresh) { call ->
            val obj = call.thisObject ?: return@around call.proceed()
            val grid = pinned[obj] ?: active() ?: return@around call.proceed()
            val before = runCatching { selected(obj) }.getOrNull()
            val result = call.proceed()
            host.bind("layout selection") { sync(obj, grid, call.getArg(0) == true, before) }
            result
        }
        host.after(open) { call, _ ->
            val grid = active() ?: return@after
            val obj = if (owner != null) owner.get(call.thisObject) else call.thisObject
            if (obj != null) {
                pinned[obj] = grid
                sync(obj, grid, wordless(), null)
            }
        }
        check(host.installed(api.options, api.supported, refresh, open))
        host.bind("grid preview") { preview() }
    }

    private fun preview() {
        val view = host.require(TOGGLE + "views.ToggleBarLayoutItemPreview")
        // The preview stores consecutive integer fields after its drawing rect.
        // Resolve columns, rows, cell width/height, radius and both insets together.
        val keys = when {
            api.legacy -> "tucdpon"
            view.field("K")?.type == android.graphics.Rect::class.java -> "TULMPON"
            else -> "UVMNQPO"
        }
        val fields = keys.map { key ->
            view.slot(key.toString()).also { check(it.type == INT && !Modifier.isStatic(it.modifiers)) }
        }
        val sizes = fields.subList(2, 5)
        host.around(view.getDeclaredMethod("onDraw", Canvas::class.java)) { call ->
            val box = call.thisObject as? View ?: return@around call.proceed()
            val x = fields[0].getInt(box)
            val y = fields[1].getInt(box)
            if (!host.settings.grid.enabled || x !in 3..6 || y !in 4..11) return@around call.proceed()
            val saved = sizes.map { it.getInt(box) }
            val side = minOf(saved[0], saved[1], (box.measuredWidth - 2 * fields[5].getInt(box) - x + 1) / x,
                (box.measuredHeight - 2 * fields[6].getInt(box) - y + 1) / y)
            if (side < 1 || side == saved[0] && side == saved[1]) return@around call.proceed()
            try {
                sizes[0].setInt(box, side)
                sizes[1].setInt(box, side)
                sizes[2].setInt(box, minOf(saved[2], side / 2))
                call.proceed()
            } finally { sizes.forEachIndexed { i, f -> f.setInt(box, saved[i]) } }
        }
    }
}
