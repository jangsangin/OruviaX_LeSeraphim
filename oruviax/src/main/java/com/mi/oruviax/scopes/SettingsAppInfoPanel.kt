package com.mi.oruviax.scopes

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.drawable.GradientDrawable
import android.text.format.DateFormat
import android.transition.TransitionManager
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Toast
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mi.oruviax.BuildConfig
import com.mi.oruviax.R
import com.mi.oruviax.launcher.icons.method
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal fun settingsTime(time: Long, formatter: SimpleDateFormat, unknown: String): String =
    if (time <= 0) unknown else formatter.format(Date(time))

internal enum class InfoField(val label: Int) {
    Name(R.string.settings_app_info_name),
    Package(R.string.settings_app_info_package),
    Version(R.string.settings_app_info_version),
    Sdk(R.string.settings_app_info_sdk),
    Installed(R.string.settings_app_info_first_installed),
    Updated(R.string.settings_app_info_last_updated),
    Installer(R.string.settings_app_info_installer),
}

internal interface AppInfoSurface {
    val view: LinearLayout
    val models: List<Any> get() = emptyList()
    fun update(field: InfoField, value: String)
    fun collapse()
    fun release()
}

internal class SettingsAppInfoPanel(private val ctx: Context, private val host: AppHost) {
    private val strings = ctx.createPackageContext(BuildConfig.APPLICATION_ID, 0)
        .createConfigurationContext(ctx.resources.configuration)
    private val unknown = strings.getString(R.string.settings_app_info_unknown)
    private val values = InfoField.entries.associateWith { unknown }.toMutableMap()
    private val surface: AppInfoSurface = runCatching { SettingsNativeAppInfoPanel(ctx, host, strings, ::bindCopy) }
        .getOrElse { failure ->
            host.bind("Native app information card") { throw failure }
            CompatibleAppInfoPanel(ctx, host, strings, ::bindCopy)
        }
    val view get() = surface.view
    val models get() = surface.models

    private fun set(field: InfoField, value: String) {
        if (values[field] == value) return
        surface.update(field, value)
        values[field] = value
    }

    fun bind(info: PackageInfo, app: ApplicationInfo, changed: Boolean) {
        if (changed) {
            surface.collapse()
            setInstaller(null)
        }
        set(InfoField.Name, runCatching { app.loadLabel(ctx.packageManager).toString() }
            .getOrNull()?.takeIf(String::isNotBlank) ?: info.packageName)
        set(InfoField.Package, info.packageName)
        set(InfoField.Version, settingsVersion(info.versionName, info.longVersionCode, unknown))
        fun api(level: Int) = if (level > 0) level.toString() else unknown
        set(InfoField.Sdk, strings.getString(R.string.settings_app_info_sdk_value,
            api(app.minSdkVersion), api(app.targetSdkVersion)))
        val locale = ctx.resources.configuration.locales[0] ?: Locale.getDefault()
        val format = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "yyyyMMddHHmmss"), locale)
        set(InfoField.Installed, settingsTime(info.firstInstallTime, format, unknown))
        set(InfoField.Updated, settingsTime(info.lastUpdateTime, format, unknown))
    }

    fun setInstaller(source: Pair<String, String?>?) {
        set(InfoField.Installer, settingsInstaller(source?.first, source?.second, unknown))
    }

    private fun bindCopy(root: View, field: InfoField) {
        root.findViewById<TextView>(android.R.id.summary)?.apply {
            setSingleLine(false)
            maxLines = Int.MAX_VALUE
            ellipsize = null
        }
        root.setOnLongClickListener(object : View.OnLongClickListener {
            override fun onLongClick(v: View): Boolean {
                if (!host.enabled(Option.AppInformation)) return false
                val clipboard = ctx.getSystemService(ClipboardManager::class.java) ?: return false
                val clip = ClipData.newPlainText(strings.getString(field.label), values.getValue(field))
                if (runCatching { clipboard.setPrimaryClip(clip) }.isFailure) return false
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                Toast.makeText(ctx, strings.getString(R.string.ota_details_copied), Toast.LENGTH_SHORT).show()
                return true
            }

            // View.performLongClick would otherwise vibrate again after our callback.
            override fun onLongClickUseDefaultHapticFeedback(v: View) = false
        })
    }

    fun release() = surface.release()
}

/** Some older Settings variants omit the expandable widget or its row layouts. */
@SuppressLint("DiscouragedApi")
private class CompatibleAppInfoPanel(
    private val ctx: Context,
    private val host: AppHost,
    private val strings: Context,
    private val bindCopy: (View, InfoField) -> Unit,
) : AppInfoSurface, View.OnAttachStateChangeListener {
    private val native = host.type("com.coui.appcompat.cardlist.COUICardListSelectedItemLayout")
    override val view = runCatching {
        native?.getConstructor(Context::class.java)?.newInstance(ctx) as? LinearLayout
    }.getOrNull() ?: LinearLayout(ctx)
    private val body = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val header = row(view, R.string.settings_app_info_card_title, header = true)
    private val indicator = header.findViewById<View>(resource("expand_list_item_indicator", "id"))
        ?: header.findViewById<View>(android.R.id.icon)
    private val rotate = indicator?.javaClass?.method("setExpanded", BOOL, BOOL)
    private var expanded = false

    private val dividerColor by lazy {
        val attr = resource("couiColorDivider", "attr")
        if (attr == 0) return@lazy 0x23808080
        val values = ctx.obtainStyledAttributes(intArrayOf(attr))
        try { values.getColor(0, 0x23808080) } finally { values.recycle() }
    }
    private val fields = InfoField.entries.associateWith { field ->
        value(field).apply { text = strings.getString(R.string.settings_app_info_unknown) }
    }

    init {
        view.orientation = LinearLayout.VERTICAL
        view.isClickable = false
        view.isSaveFromParentEnabled = false
        host.bind("Settings details surface") {
            view.javaClass.method("setPositionInGroup", INT)?.invoke(view, 4)
            view.javaClass.method("consumeDispatchingEventForState", BOOL)?.invoke(view, false)
            view.javaClass.method("setBackgroundAnimationEnabled", BOOL)?.invoke(view, false)
        }
        view.addView(body, MATCH_PARENT, WRAP_CONTENT)
        view.addOnAttachStateChangeListener(this)
        header.setOnClickListener {
            if (host.enabled(Option.AppInformation)) host.bind("Expand app details") { expand(!expanded, true) }
        }
        expand(false, false)
    }

    override fun update(field: InfoField, value: String) { fields.getValue(field).text = value }
    override fun collapse() = expand(false, false)

    private fun resource(name: String, type: String) = ctx.resources.getIdentifier(name, type, Hosts.Settings)
    private fun dp(n: Int) = (n * ctx.resources.displayMetrics.density).roundToInt()

    private fun row(parent: LinearLayout, label: Int, header: Boolean): View {
        val layout = if (header) "settings_professional_mode_preference_layout"
            else "jump_preference_simple_layout_summary_vertical"
        val id = resource(layout, "layout")
        val nativeRow = if (id == 0) null else runCatching {
            LayoutInflater.from(ctx).inflate(id, parent, false)
        }.getOrNull()
        val row = nativeRow?.takeIf {
            it.findViewById<View>(android.R.id.title) is TextView &&
                if (header) it.findViewById<View>(resource("expand_list_item_indicator", "id")) != null
                else it.findViewById<View>(android.R.id.summary) is TextView
        } ?: fallback(header)
        checkNotNull(row.findViewById<TextView>(android.R.id.title)).text = strings.getString(label)
        row.isClickable = true
        row.isFocusable = true
        val press = row.javaClass.method("setBackgroundAnimationEnabled", BOOL)
        if (press != null) {
            row.javaClass.method("setPositionInGroup", INT)?.invoke(row, 2)
            row.background = null
            row.javaClass.method("consumeDispatchingEventForState", BOOL)?.invoke(row, false)
            press.invoke(row, true)
        } else {
            val attrs = ctx.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
            try { row.background = attrs.getDrawable(0) } finally { attrs.recycle() }
        }
        parent.addView(row, MATCH_PARENT, WRAP_CONTENT)
        return row
    }

    // Older hosts may omit the professional-mode template or use different view IDs.
    private fun fallback(header: Boolean): View = LinearLayout(ctx).apply {
        orientation = if (header) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dp(16), dp(12), dp(16), dp(12))
        minimumHeight = dp(56)
        val title = TextView(ctx).apply {
            id = android.R.id.title
            setTextAppearance(android.R.style.TextAppearance_Material_Subhead)
        }
        if (header) {
            addView(title, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            val icon = resource("coui_component_expand_arrow_drop_down", "drawable")
            addView(ImageView(ctx).apply {
                id = android.R.id.icon
                setImageResource(icon.takeUnless { it == 0 } ?: android.R.drawable.arrow_down_float)
            }, dp(24), dp(24))
        } else {
            addView(title)
            addView(TextView(ctx).also { it.id = android.R.id.summary })
        }
    }

    private fun value(field: InfoField): TextView {
        val line = View(ctx).apply { setBackgroundColor(dividerColor) }
        body.addView(line, LinearLayout.LayoutParams(MATCH_PARENT, 1).apply {
            marginStart = header.paddingStart
            marginEnd = header.paddingEnd
        })
        val container = row(body, field.label, header = false)
        container.findViewById<View>(android.R.id.icon)?.visibility = View.GONE
        container.findViewById<View>(resource("coui_jump", "id"))?.visibility = View.GONE
        val text = checkNotNull(container.findViewById<TextView>(android.R.id.summary))
        text.visibility = View.VISIBLE
        bindCopy(container, field)
        return text
    }

    private fun expand(open: Boolean, animate: Boolean) {
        expanded = open
        if (animate && view.isLaidOut) TransitionManager.beginDelayedTransition(view)
        header.stateDescription = strings.getString(
            if (open) R.string.settings_app_info_expanded else R.string.settings_app_info_collapsed)
        indicator?.let { arrow ->
            arrow.animate().cancel()
            val rotated = rotate?.let { method -> runCatching { method.invoke(arrow, open, animate) }.isSuccess }
            if (rotated == true) return@let
            val angle = if (open) 180f else 0f
            if (animate) arrow.animate().rotation(angle).setDuration(220).start() else arrow.rotation = angle
        }
        body.visibility = if (expanded) View.VISIBLE else View.GONE
    }

    override fun onViewAttachedToWindow(v: View) {
        host.bind("Settings details theme") {
            val page = (v.parent as? View)?.context ?: ctx
            val card = resource("couiColorCardBackground", "attr")
            val values = page.obtainStyledAttributes(intArrayOf(if (card == 0) android.R.attr.colorBackground else card))
            val color = try { values.getColor(0, 0) } finally { values.recycle() }
            val update = v.javaClass.method("refreshCardBg", INT)
            if (update != null) update.invoke(v, color) else v.background = GradientDrawable().apply {
                setColor(color)
                cornerRadius = dp(18).toFloat()
            }
        }
    }

    override fun onViewDetachedFromWindow(v: View) = TransitionManager.endTransitions(view)

    override fun release() {
        view.removeOnAttachStateChangeListener(this)
        header.setOnClickListener(null)
        expand(false, false)
    }
}
