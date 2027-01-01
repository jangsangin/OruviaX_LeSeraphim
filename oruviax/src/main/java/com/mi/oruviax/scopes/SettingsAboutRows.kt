package com.mi.oruviax.scopes

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.TextView
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import kotlin.math.roundToInt

// A private, non-resource tag on the holder view ties the undo log to its lifetime.
internal const val ABOUT_STATE = 0x7e417843
private const val ABOUT_HARDWARE_CACHE = 0x7e417844
internal fun View.aboutDp(amount: Int) = (amount * resources.displayMetrics.density).roundToInt()
internal fun Resources.aboutId(name: String, type: String = "id") = getIdentifier(name, type, Hosts.Settings)
internal fun View.aboutView(name: String): View? =
    resources.aboutId(name).takeIf { it != 0 }?.let { findViewById<View>(it) }
internal val ViewGroup.aboutChildren get() = List(childCount, ::getChildAt)

internal open class AboutRowState {
    private val undo = ArrayList<() -> Unit>()
    fun remember(action: () -> Unit) { undo.add(action) }

    fun saveBounds(view: View) {
        val params = view.layoutParams
        val margins = params as? ViewGroup.MarginLayoutParams
        val edges = margins?.let { intArrayOf(it.marginStart, it.topMargin, it.marginEnd, it.bottomMargin) }
        val height = params?.height
        val minimum = view.minimumHeight
        val clip = view.clipToOutline
        val start = view.paddingStart
        val end = view.paddingEnd
        val top = view.paddingTop
        val bottom = view.paddingBottom
        remember {
            view.setPaddingRelative(start, top, end, bottom)
            view.minimumHeight = minimum
            view.clipToOutline = clip
            if (margins != null && edges != null) {
                margins.marginStart = edges[0]
                margins.topMargin = edges[1]
                margins.marginEnd = edges[2]
                margins.bottomMargin = edges[3]
            }
            if (params != null && height != null) {
                params.height = height
                view.layoutParams = params
            }
        }
    }

    fun saveCard(card: LinearLayout) {
        saveBounds(card)
        val direction = card.orientation
        val gravity = card.gravity
        val children = card.aboutChildren.associateWith { it.visibility }
        remember {
            card.orientation = direction
            card.gravity = gravity
            children.forEach { (child, visibility) -> child.visibility = visibility }
        }
    }

    fun insert(container: ViewGroup, child: View, index: Int = container.childCount) {
        container.addView(child, index)
        remember { container.removeView(child) }
    }

    fun relocate(child: View, target: ViewGroup, index: Int, params: LayoutParams) {
        val parent = child.parent as ViewGroup
        val position = parent.indexOfChild(child)
        val original = child.layoutParams
        remember {
            (child.parent as? ViewGroup)?.removeView(child)
            parent.addView(child, position.coerceAtMost(parent.childCount), original)
        }
        parent.removeView(child)
        target.addView(child, index.coerceAtMost(target.childCount), params)
    }

    fun restore() {
        var failure: Throwable? = null
        for (restore in undo.asReversed()) {
            try { restore() } catch (error: Exception) {
                if (failure == null) failure = error else failure.addSuppressed(error)
            }
        }
        undo.clear()
        failure?.let { throw it }
    }
}

internal class AboutHardwareState : AboutRowState()

private inline fun LinearLayout.mutate(state: AboutRowState, block: AboutRowState.() -> Unit) {
    state.saveCard(this)
    try {
        state.block()
        setTag(ABOUT_STATE, state)
    } catch (error: Throwable) {
        state.restore()
        throw error
    }
}

private fun vertical(margin: Int = 0) = LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = margin }

internal fun LinearLayout.bindAboutSquare(name: Boolean) {
    val card = this
    val margins = layoutParams as? ViewGroup.MarginLayoutParams ?: return
    val title = findViewById<View>(android.R.id.title) as? TextView ?: return
    val summary = findViewById<View>(android.R.id.summary) as? TextView ?: return
    val content = title.parent as? LinearLayout ?: return
    if (summary.parent !== content || content.parent !== card) return
    val bar = aboutView("card_view")?.takeIf { !name && it.parent === card }
    if (!name && bar == null) return
    val phone = (findViewById<View>(android.R.id.icon) as? ImageView)?.takeIf { name && it.parent === content }
    val divider = aboutChildren.firstOrNull {
        it.javaClass == View::class.java && it.id == View.NO_ID && it.layoutParams.width == MATCH_PARENT
    }
    val end = aboutView(if (name) "verify_error_icon" else "device_storage_jump")?.takeIf { it.parent === content }
    // Some C16 builds lack the trailing indicator. Select the layout by its actual children.
    val modern = resources.modernAboutLayout() && if (name) divider != null else end is ImageView
    mutate(AboutRowState()) {
        saveCard(content)
        val titleParams = title.layoutParams
        val summaryParams = summary.layoutParams
        val titleLines = title.maxLines
        val summaryLines = summary.maxLines
        val textGravity = summary.gravity
        val alignment = summary.textAlignment
        val icon: Drawable? = phone?.drawable
        val horizontal = card.javaClass.method("getMarginHorizontal")?.invoke(card) as? Int
        val setMargin = card.javaClass.method("setMarginHorizontal", INT)
        remember {
            title.layoutParams = titleParams
            summary.layoutParams = summaryParams
            title.maxLines = if (titleLines < 0) Int.MAX_VALUE else titleLines
            summary.maxLines = if (summaryLines < 0) Int.MAX_VALUE else summaryLines
            summary.gravity = textGravity
            summary.textAlignment = alignment
            phone?.setImageDrawable(icon)
            if (horizontal != null) setMargin?.invoke(card, horizontal)
        }
        if (horizontal != null) setMargin?.invoke(card, 0)
        card.javaClass.method("setPositionInGroup", INT)?.invoke(card, 4)
        margins.marginStart = aboutDp(if (name) 16 else 5)
        margins.marginEnd = aboutDp(if (name) 5 else 16)
        layoutParams = margins
        minimumHeight = aboutDp(112)
        gravity = Gravity.TOP or Gravity.START
        setPaddingRelative(aboutDp(16), aboutDp(12), aboutDp(16), aboutDp(16))
        content.orientation = LinearLayout.VERTICAL
        content.gravity = Gravity.START
        content.layoutParams = vertical()
        if (modern) {
            content.setPaddingRelative(0, 0, 0, 0)
            divider?.visibility = View.GONE
            title.maxLines = 2
        }
        title.layoutParams = vertical()
        summary.gravity = Gravity.START
        summary.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        if (!name) summary.maxLines = 2
        if (modern && end != null) {
            val row = LinearLayout(context).apply {
                layoutParams = vertical(aboutDp(4))
                gravity = Gravity.CENTER_VERTICAL
                isBaselineAligned = false
            }
            insert(content, row, content.indexOfChild(summary))
            relocate(summary, row, 0, LayoutParams(0, WRAP_CONTENT, 1f))
            relocate(end, row, 1, LayoutParams(aboutDp(if (name) 18 else 12), aboutDp(if (name) 18 else 24))
                .apply { marginStart = aboutDp(5) })
            if (!name) end.visibility = View.GONE
        } else summary.layoutParams = vertical(aboutDp(4))
        if (phone != null) {
            resources.aboutId("device_market_name_phone_icon", "drawable").takeIf { it != 0 }?.let(phone::setImageResource)
            relocate(phone, content, 0, LayoutParams(aboutDp(20), aboutDp(20)).apply {
                topMargin = aboutDp(6)
                bottomMargin = aboutDp(6)
            })
        }
        if (bar != null) relocate(bar, card, 0, LayoutParams(MATCH_PARENT, aboutDp(10)).apply {
            topMargin = aboutDp(if (modern) 11 else 10)
            bottomMargin = aboutDp(if (modern) 11 else 12)
        })
    }
}

internal fun aboutDetails(key: String, title: String, read: (String) -> String?): List<String> {
    fun values(vararg fields: String) = fields.mapNotNull { read(it)?.trim()?.takeIf(String::isNotBlank) }
    return when (key) {
        "cpu_info", "processor_detail" -> values("assignment")
        "battery_and_charge_info" -> listOf(values("battery_capacity_number", "battery_capacity_unit").joinToString(" "))
        "charge_info" -> values("text_wired_charging", "text_wireless_charging")
        "ram_info" -> {
            val base = read("coui_statusText1")?.trim()?.takeIf(String::isNotEmpty)
            val extra = read("expand_ram")?.trim()?.takeIf(String::isNotEmpty)
            if (base == null || extra == null) listOfNotNull(base, extra)
            else listOf(base + (if (base.endsWith('+') || extra.startsWith('+')) " " else " + ") + extra)
        }
        "camera_info" -> values("device_camera_info_front_content", "device_camera_info_back_content")
        "security_chip_info" -> values("device_independent_chip_info_content", "device_nfc_chip_info_content")
        "screen_physics_size" -> listOf(
            values("text_screen_size_number_int", "text_screen_size_number_dot",
                "text_screen_size_number_decimal", "text_screen_size_unit").joinToString(""),
            values("text_screen_description_part_1", "text_screen_description_part_2",
                "text_screen_description_part_3").joinToString(" ").ifEmpty { read("text_screen_description").orEmpty() }
        )
        "tidal_architecture" -> values("tidal_architecture_headline").filterNot { it == title }
        "game_architecture" -> values("assignment_fengchi", "assignment_gameing_three_cores", "assignment_high_brush")
        "device_market_name_header" -> values("device_model_badge")
        else -> emptyList()
    }.filter { it.isNotBlank() }
}

private class DividerAccess(type: Class<*>, side: String) {
    private val read = type.method("isDividerAllowed$side")
    private val write = type.method("setDividerAllowed$side", BOOL)

    fun apply(state: AboutRowState, holder: Any, allowed: Boolean) {
        val setter = write ?: return
        val old = read?.invoke(holder) as? Boolean
        if (old == allowed) return
        if (old != null) state.remember { setter.invoke(holder, old) }
        setter.invoke(holder, allowed)
    }
}

// Only keep detached views in the owning card's tag between bindings. No adapter,
// preference or holder instance is retained, and the OEM binds its original children.
private class HardwareCache(card: LinearLayout, val holderType: Class<*>, val modern: Boolean) {
    val configuration = Configuration(card.resources.configuration)
    val setPosition = card.javaClass.method("setPositionInGroup", INT)
    val above = DividerAccess(holderType, "Above")
    val below = DividerAccess(holderType, "Below")
    val layout = card.resources.aboutId("oplus_device_info_item_preference", "layout")
    private var modelType: Class<*>? = null
    private var modelField: java.lang.reflect.Field? = null
    private var template: HardwareTemplate? = null
    private var divider: View? = null

    fun model(item: Any): String? {
        if (modelType !== item.javaClass) {
            modelType = item.javaClass
            modelField = item.javaClass.field("mDeviceModel")
        }
        return (modelField?.get(item) as? CharSequence)?.toString()?.takeIf(String::isNotBlank)
    }

    fun row(card: LinearLayout): HardwareTemplate {
        template?.takeIf { it.row.parent == null }?.let { return it }
        return HardwareTemplate(card, layout, modern).also { template = it }
    }

    fun divider(card: LinearLayout): View? {
        divider?.takeIf { it.parent == null }?.let { return it }
        val color = card.resources.aboutId("coui_color_divider", "color")
        val height = card.resources.aboutId("coui_list_divider_height", "dimen")
        if (color == 0 || height == 0) return null
        return View(card.context).apply {
            setBackgroundColor(context.getColor(color))
            layoutParams = LayoutParams(MATCH_PARENT, resources.getDimensionPixelSize(height).coerceAtLeast(1))
        }.also { divider = it }
    }
}

private class HardwareTemplate(card: LinearLayout, layout: Int, private val modern: Boolean) {
    val row: LinearLayout
    private val title: TextView
    private val value: TextView
    private val jump: ImageView
    private val defaultGravity: Int

    init {
        val template = LayoutInflater.from(card.context).inflate(layout, null) as ViewGroup
        row = template.getChildAt(0) as LinearLayout
        title = checkNotNull(row.findViewById<TextView>(android.R.id.title))
        value = row.aboutView("assignment") as TextView
        jump = row.aboutView("img_jump") as ImageView
        template.removeView(row)
        // Avoid colliding with an OEM field found by ID during a later refresh.
        listOf(row, title, value, jump).forEach { it.id = View.NO_ID }
        defaultGravity = (title.layoutParams as? LayoutParams)?.gravity ?: -1
        if (modern) {
            title.maxLines = 2
            title.ellipsize = TextUtils.TruncateAt.END
            title.layoutParams = LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = card.aboutDp(16) }
            value.layoutParams = LayoutParams(0, WRAP_CONTENT, 1f)
            value.gravity = Gravity.END or Gravity.CENTER_VERTICAL
            value.textAlignment = View.TEXT_ALIGNMENT_VIEW_END
        }
        row.layoutParams = vertical()
        row.minimumHeight = card.aboutDp(48)
        row.gravity = Gravity.CENTER_VERTICAL
        row.isBaselineAligned = false
    }

    fun bind(card: LinearLayout, key: String, name: CharSequence, lines: List<String>, arrow: Boolean) {
        val camera = key == "camera_info"
        if (title.text != name) title.text = name
        val text = lines.joinToString("\n")
        if (value.text != text) value.text = text
        val limit = if (camera) Int.MAX_VALUE else lines.size.coerceIn(2, 3)
        if (value.maxLines != limit) value.maxLines = limit
        value.ellipsize = if (camera) null else TextUtils.TruncateAt.END
        value.setLineSpacing(if (camera && !modern) card.aboutDp(4).toFloat() else 0f, 1f)
        jump.visibility = if (arrow) View.VISIBLE else View.GONE
        if (modern) {
            val available = (card.width.takeIf { it > 0 } ?: card.resources.displayMetrics.widthPixels) - card.aboutDp(64)
            val bound = (available * .38f).roundToInt().coerceAtLeast(1)
            if (title.maxWidth != bound) title.maxWidth = bound
        } else {
            val params = title.layoutParams as? LayoutParams
            val gravity = if (camera) Gravity.TOP or Gravity.START else defaultGravity
            if (params != null && params.gravity != gravity) {
                params.gravity = gravity
                title.layoutParams = params
            }
        }
        val padding = when (key) {
            "camera_info", "ram_info", "screen_physics_size", "security_chip_info" -> card.aboutDp(12)
            else -> if (modern) card.aboutDp(12) else 0
        }
        row.setPaddingRelative(0, padding, 0, padding)
    }
}

internal fun LinearLayout.bindAboutHardware(holder: Any, item: Any, key: String, label: CharSequence?, position: Int) {
    val card = this
    val modern = resources.modernAboutLayout()
    val cache = (getTag(ABOUT_HARDWARE_CACHE) as? HardwareCache)?.takeIf {
        it.holderType === holder.javaClass && it.modern == modern && it.configuration == resources.configuration
    } ?: HardwareCache(card, holder.javaClass, modern).also { setTag(ABOUT_HARDWARE_CACHE, it) }
    val nativeCharge = !modern && key == "charge_info"
    val titleId = when (key) {
        "battery_and_charge_info" -> resources.aboutId("battery_capacity_equivalence_new", "string")
        "device_market_name_header" -> resources.aboutId("device_info_show_model_num", "string")
        else -> 0
    }
    val name = if (titleId != 0) context.getString(titleId) else label ?: if (nativeCharge) "" else return
    val lines = if (nativeCharge) emptyList() else aboutDetails(key, name.toString()) { field ->
        val text = aboutView(field) as? TextView
        if (modern && field == "device_model_badge") {
            cache.model(item) ?: text?.text?.toString()
        } else text?.takeIf { it.visibility == View.VISIBLE }?.text?.toString()
    }
    if (!nativeCharge && lines.isEmpty() && key != "tidal_architecture") return
    val arrow = !nativeCharge && (aboutView("img_jump")?.visibility == View.VISIBLE ||
        aboutView("jump_mark")?.visibility == View.VISIBLE)
    if (!nativeCharge && cache.layout == 0) return
    val head = position == 1 || position == 4
    val tail = position == 3 || position == 4
    mutate(if (modern) AboutHardwareState() else AboutRowState()) {
        cache.setPosition?.invoke(card, position)
        (card.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            val top = if (head) aboutDp(16) else 0
            if (it.topMargin != top || it.bottomMargin != 0) {
                it.topMargin = top
                it.bottomMargin = 0
                card.layoutParams = it
            }
        }
        cache.above.apply(this, holder, !modern && !head)
        cache.below.apply(this, holder, !modern && !tail)
        if (nativeCharge) return@mutate
        val template = cache.row(card)
        template.bind(card, key, name, lines, arrow)
        aboutChildren.forEach { it.visibility = View.GONE }
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = aboutDp(48)
        setPaddingRelative(aboutDp(32), 0, aboutDp(32), 0)
        insert(card, template.row)
        if (!tail && (modern || key != "camera_info")) cache.divider(card)?.let { insert(card, it) }
    }
}
