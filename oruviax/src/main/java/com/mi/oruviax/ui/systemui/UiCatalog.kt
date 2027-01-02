package com.mi.oruviax.ui.systemui

import com.mi.oruviax.R
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.systemui.BackGestureRules
import com.mi.oruviax.systemui.BackGestureSettings

internal const val HIDE_EMERGENCY = "keyguard_hide_password_emergency"
internal const val KEEP_TOUCH = "keyguard_emergency_keep_touch"
internal const val CLOUD_BROWSER = "fluid_cloud_default_browser_enabled"
internal const val HIDE_CHARGING = "statusbar_power_hide_charging"
internal const val ONLY_CHARGING = "statusbar_power_only_charging"
internal const val ROOT = "Root"

internal enum class UiKind { Toggle, Choice, Slider, Link, Reset, Text, Order, Color, Apps }

internal data class UiItem(
    val key: String, val title: Int, val kind: UiKind,
    val summary: Int = 0, val default: Any? = null, val needs: Set<String> = setOf(Hosts.Ui),
    val range: IntRange = 0..0, val unit: String = "", val step: Int = 1, val divisor: Int = 1,
    val choices: List<Pair<Int, Int>> = emptyList(), val titleArg: String? = null, val defaultLabel: Int = 0,
    val entries: List<Pair<String, Int>> = emptyList(), val separator: String = ",", val resetKeys: List<String> = emptyList(),
    val parentTitle: Int? = null,
) {
    fun supportsSdk(sdk: Int): Boolean = when {
        key == BackGestureSettings.IN_APP_FIX -> BackGestureRules.supportsInAppFix(sdk)
        key.startsWith("systemui_aosp_charging_") -> sdk >= 37
        else -> true
    }
    fun granted(packages: Set<String>): Boolean = when (key) {
        CLOUD_BROWSER -> needs.any { it in packages }
        "systemui_permanent_clock_seconds", "systemui_clock_lock_seconds" -> Hosts.Ui in packages
        else -> needs.all { it in packages }
    }
    fun valid(value: Any?): Boolean = when (kind) {
        UiKind.Toggle -> value is Boolean
        UiKind.Choice -> choices.any { it.first == value }
        UiKind.Slider -> value is Int && (value == default || value in range)
        UiKind.Color -> value is Long && value in Int.MIN_VALUE.toLong()..0xffffffffL
        UiKind.Apps -> value is Set<*> && value.all { it is String && it.length in 1..255 }
        UiKind.Order -> value is String && value.split(separator).let { ids ->
            ids.size == ids.toSet().size && ids.all { id -> entries.any { id == it.first } }
        }
        UiKind.Text -> value is String && value.codePointCount(0, value.length) <= 32 && value.none(Char::isISOControl)
        else -> false
    }
}
// A switch and its dependent settings occupy one stable slot in the surrounding card.
// Keep both branches available while the previous one animates out.
internal data class UiRow(
    val item: UiItem,
    val expanded: Boolean = false,
    val children: List<UiRow> = emptyList(),
    val alternate: List<UiRow> = emptyList(),
)

internal class UiGroup(val title: Int, private val condition: Boolean? = null) {
    val conditional get() = condition != null
    val visible get() = condition != false
    val rows = mutableListOf<UiRow>()
    val items get() = flatten(includeHidden = false)

    fun flatten(includeHidden: Boolean): List<UiItem> = buildList {
        fun collect(entries: List<UiRow>) {
            for (row in entries) {
                add(row.item)
                if (includeHidden || row.expanded) collect(row.children)
                if (includeHidden || !row.expanded) collect(row.alternate)
            }
        }
        if (visible || includeHidden) collect(rows)
    }
}

internal class UiRows(private val values: Map<String, *>, private val parentTitle: Int? = null) {
    val groups = mutableListOf<UiGroup>()
    fun group(title: Int = 0) { groups.add(UiGroup(title)) }
    private fun add(item: UiItem) {
        if (groups.isEmpty()) group()
        groups.last().rows.add(UiRow(if (parentTitle == null) item else item.copy(parentTitle = parentTitle)))
    }
    fun checked(key: String, default: Boolean = false) = values[key] as? Boolean ?: default
    fun number(key: String, default: Int = 0) = values[key] as? Int ?: default
    fun whenVisible(condition: Boolean, otherwise: (UiRows.() -> Unit)? = null, body: UiRows.() -> Unit) {
        val rows = groups.last().rows
        val header = rows.last()
        check(header.children.isEmpty())
        fun children(block: UiRows.() -> Unit) = UiRows(values, header.item.title).apply(block).groups.single().rows
        rows[rows.lastIndex] = header.copy(expanded = condition, children = children(body),
            alternate = otherwise?.let(::children).orEmpty())
    }

    fun dependentGroups(condition: Boolean, body: UiRows.() -> Unit) {
        val owner = groups.last().rows.last().item.title
        UiRows(values, owner).apply(body).groups.forEach { group ->
            groups.add(UiGroup(group.title, condition).also { it.rows.addAll(group.rows) })
        }
    }
    fun toggle(key: String, title: Int, summary: Int = 0, default: Boolean = false, needs: Set<String> = setOf(Hosts.Ui)) =
        add(UiItem(key, title, UiKind.Toggle, summary, default, needs))
    fun slider(key: String, title: Int, min: Int, max: Int, default: Int, unit: String = "", step: Int = 1,
               divisor: Int = 1, summary: Int = 0, needs: Set<String> = setOf(Hosts.Ui), titleArg: String? = null, defaultLabel: Int = 0) =
        add(UiItem(key, title, UiKind.Slider, summary, default, needs, min..max, unit, step, divisor,
            titleArg = titleArg, defaultLabel = defaultLabel))
    fun choice(key: String, title: Int, items: List<Pair<Int, Int>>, default: Int = 0, summary: Int = 0,
               needs: Set<String> = setOf(Hosts.Ui)) =
        add(UiItem(key, title, UiKind.Choice, summary, default, needs, choices = items))
    fun text(key: String, title: Int, summary: Int = 0, default: String = "", needs: Set<String> = setOf(Hosts.Ui)) =
        add(UiItem(key, title, UiKind.Text, summary, default, needs))
    fun order(key: String, title: Int, items: List<Pair<String, Int>>, separator: String = ",", needs: Set<String> = setOf(Hosts.Ui)) =
        add(UiItem(key, title, UiKind.Order, default = items.joinToString(separator) { it.first },
            needs = needs, entries = items, separator = separator))
    fun apps(key: String, title: Int, summary: Int = 0, needs: Set<String> = setOf(Hosts.Ui)) =
        add(UiItem(key, title, UiKind.Apps, summary, emptySet<String>(), needs))
    fun color(key: String, title: Int, default: Int, summary: Int = 0, needs: Set<String> = setOf(Hosts.Ui)) =
        add(UiItem(key, title, UiKind.Color, summary, default.toLong(), needs))
    fun link(pageId: String, title: Int, summary: Int = 0) = add(UiItem(pageId, title, UiKind.Link, summary))
    fun reset(title: Int, keys: List<String>) = add(UiItem("reset.$title", title, UiKind.Reset, resetKeys = keys))
}

internal class UiSection(val id: String, val title: Int, val summary: Int, val parent: String,
                         private val content: UiRows.() -> Unit) {
    val allItems by lazy {
        UiRows(emptyMap<String, Any>()).apply(content).groups.flatMap { it.flatten(includeHidden = true) }
    }
    fun rows(values: Map<String, *>): List<UiGroup> {
        val builder = UiRows(values).apply(content)
        if (allItems.none { it.kind == UiKind.Link }) {
            UiCatalog.sections.values.filter { it.parent == id }.forEach { builder.link(it.id, it.title, it.summary) }
        }
        return builder.groups.filter { it.rows.isNotEmpty() }
    }
}
internal object UiCatalog {
    val sections = linkedMapOf<String, UiSection>()
    fun page(id: String, title: Int, summary: Int = 0, parent: String = ROOT, body: UiRows.() -> Unit) {
        sections[id] = UiSection(id, title, summary, parent, body)
    }
    init {
        page(ROOT, R.string.onextbox_section_lsp, parent = "") {}
        gesturePages()
        statusPages()
        panelPages()
    }
    val fields by lazy { sections.values.flatMap { it.allItems }.filter { it.kind != UiKind.Link && it.kind != UiKind.Reset }
        .associateBy(UiItem::key) }
}

/** Edits that must land in a single remote commit, even under rapid toggling. */
internal fun systemUiEdits(item: UiItem, value: Any?): Map<String, Any?>? {
    if (item.kind == UiKind.Reset) return item.resetKeys.associateWith { null }
    if (value == null && item.kind != UiKind.Color || value != null && !item.valid(value)) return null
    return buildMap {
        put(item.key, value)
        when (item.key) {
            HIDE_CHARGING -> if (value == true) put(ONLY_CHARGING, false)
            ONLY_CHARGING -> if (value == true) put(HIDE_CHARGING, false)
            HIDE_EMERGENCY -> put(KEEP_TOUCH, true)
        }
    }
}

internal fun requiresWarning(key: String, value: Any?) =
    key == HIDE_EMERGENCY && value == true || key == KEEP_TOUCH && value == false
