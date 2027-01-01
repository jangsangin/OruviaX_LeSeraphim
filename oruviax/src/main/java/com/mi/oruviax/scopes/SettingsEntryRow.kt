package com.mi.oruviax.scopes

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.content.res.XmlResourceParser
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.util.AttributeSet
import android.view.Gravity
import com.mi.oruviax.BuildConfig
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import org.xmlpull.v1.XmlPullParser
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.roundToInt

private const val ANDROID = "http://schemas.android.com/apk/res/android"
internal const val ENTRY_TITLE = "OruviaX"
private const val MODULE = BuildConfig.APPLICATION_ID

/** Create the ROM's own navigation row. Only read the Wi-Fi element's style attributes,
 * never inflate its child intent, controller or extras. */
@SuppressLint("DiscouragedApi")
internal class SettingsEntryRow(host: AppHost) {
    private val type = host.require("com.oplus.settings.widget.preference.SettingsSimpleJumpPreference")
    private val constructor = type.getConstructor(Context::class.java, AttributeSet::class.java)
    private val key = type.getMethod("setKey", TEXT)
    private val title = type.getMethod("setTitle", CharSequence::class.java)
    private val persistent = type.getMethod("setPersistent", BOOL)
    private val intent = type.getMethod("setIntent", Intent::class.java)
    private val icon = type.getMethod("setIcon", Drawable::class.java)
    private val layout = type.getMethod("setLayoutResource", INT)
    private val jump = type.method("setJumpImageVisible", BOOL)
    private val tint = type.method("setShowColorTintIcon", INT)
    private val tintPolicy = type.field("mTintIcon")?.takeIf { it.type == INT }
    private val themedContext = host.type("com.oplus.settings.utils.ThemeUtils")
        ?.method("getWrapperOrPrimaryContext", Context::class.java, INT)

    // Accessed only on the Settings UI thread. Never retain the Activity, row or open XML parser.
    private var cached: EntryResources? = null
    private class NativeTint(val policy: Int?, val type: Int?)

    private class EntryResources(res: Resources) {
        private val source = WeakReference(res)
        val config = Configuration(res.configuration)
        val xml = res.getIdentifier("top_level_settings_oplus", "xml", Hosts.Settings)
        val layout = res.getIdentifier("jump_preference_simple_layout_no_summary_homepage", "layout", Hosts.Settings)
        val tintType = res.getIdentifier("tintType", "attr", Hosts.Settings)
        val container = res.getIdentifier("couiColorContainerTheme", "attr", Hosts.Settings)
        var wifiEvent = 0
        var appIcon: Drawable.ConstantState? = null
        var monochrome: Drawable.ConstantState? = null
        val nativeTint = WeakHashMap<Any, NativeTint>()

        fun matches(res: Resources) = source.get() === res && config == res.configuration
    }

    /** [addon] opens the pages inside Settings; without it the entry opens the app. */
    fun create(context: Context, style: Int, addon: Intent? = null): Any {
        val res = context.resources
        val ids = cached?.takeIf { it.matches(res) } ?: EntryResources(res).also { cached = it }
        if (ids.xml != 0 && ids.wifiEvent >= 0) {
            // COUI needs the live binary AttributeSet. Skip earlier attribute reads on a hit,
            // but validate the target and rescan if the ROM replaced the XML in place.
            if (ids.wifiEvent > 0) res.getXml(ids.xml).use { parser ->
                repeat(ids.wifiEvent) { if (parser.next() == XmlPullParser.END_DOCUMENT) return@use }
                if (parser.isWifi()) return row(context, parser, style, ids, addon)
            }
            res.getXml(ids.xml).use { parser ->
                var event = 0
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    event++
                    if (parser.isWifi()) {
                        ids.wifiEvent = event
                        return row(context, parser, style, ids, addon)
                    }
                }
                ids.wifiEvent = -1
            }
        }
        // Some variants omit the Wi-Fi item. Keep the native jump preference's default styling.
        return row(context, null, style, ids, addon)
    }

    private fun XmlResourceParser.isWifi() = eventType == XmlPullParser.START_TAG &&
        getAttributeValue(ANDROID, "key") == "wifi_settings" &&
        getAttributeValue(ANDROID, "fragment") == null &&
        getAttributeValue(ANDROID, "dependency") == null

    private fun row(context: Context, attributes: AttributeSet?, style: Int, ids: EntryResources, addon: Intent?): Any {
        val row = constructor.newInstance(context, attributes)
        if (ids.layout != 0) layout.invoke(row, ids.layout)
        key.invoke(row, "oruviax_home_entry")
        persistent.invoke(row, false)
        title.invoke(row, ENTRY_TITLE)
        jump?.invoke(row, true)
        val launch = Intent(Intent.ACTION_MAIN)
            .setComponent(ComponentName(MODULE, "$MODULE.ModuleSettings"))
            .addCategory("de.robv.android.xposed.category.MODULE_SETTINGS")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.invoke(row, addon ?: launch)

        val tintType = if (attributes != null && ids.tintType != 0 && themedContext != null) {
            val values = context.obtainStyledAttributes(attributes, intArrayOf(ids.tintType))
            try { values.getInt(0, 0) } finally { values.recycle() }
        } else null
        val native = NativeTint(tintPolicy?.getInt(row), tintType)
        ids.nativeTint[row] = native
        applyIcon(context, row, style, ids, native)
        return row
    }

    // The host sets the native tint policy in its constructor. If it cannot be restored on
    // this ROM, let the caller rebuild the preference from XML instead of guessing a value.
    fun updateIcon(context: Context, row: Any, style: Int): Boolean {
        val ids = cached?.takeIf { it.matches(context.resources) } ?: return false
        val native = ids.nativeTint[row] ?: return false
        if (style != 1 && tint != null && native.policy == null) return false
        applyIcon(context, row, style, ids, native)
        return true
    }

    private fun applyIcon(context: Context, row: Any, style: Int, ids: EntryResources, native: NativeTint) {
        val artwork = if (style == 1) {
            val app = ids.appIcon?.newDrawable(context.resources)
                ?: context.packageManager.getApplicationIcon(MODULE).also { ids.appIcon = it.constantState }
            app.mutate()
        } else {
            val logo = ids.monochrome?.newDrawable(context.resources) ?: run {
                val base = context.createPackageContext(MODULE, 0)
                val module = if (base.resources.configuration == ids.config) base
                    else base.createConfigurationContext(ids.config)
                val mark = module.resources.getIdentifier("ic_launcher_monochrome", "drawable", MODULE)
                checkNotNull(module.getDrawable(mark)).also { ids.monochrome = it.constantState }
            }
            // Only the untinted graphic is reusable. Resolve the current COUI theme every time.
            logo.mutate().setTintList(themeColor(context, native.type, ids.container))
            // Remove adaptive-icon safe space so the mark fills a normal Settings glyph.
            InsetDrawable(logo, -0.30f)
        }
        val size = (24 * context.resources.displayMetrics.density).roundToInt()
        val policy = if (style == 1) 0 else native.policy
        if (policy != null) tint?.invoke(row, policy)
        icon.invoke(row, LayerDrawable(arrayOf(artwork)).apply {
            setLayerSize(0, size, size)
            setLayerGravity(0, Gravity.CENTER)
        })
    }

    private fun themeColor(context: Context, tintType: Int?, container: Int): ColorStateList {
        val themed = if (tintType != null) {
            runCatching { themedContext?.invoke(null, context, tintType) as? Context }.getOrNull()
        } else null
        val host = themed ?: context
        return host.themeColors(container) ?: host.themeColors(android.R.attr.colorAccent)
            ?: ColorStateList.valueOf(0xff267cff.toInt())
    }
}
