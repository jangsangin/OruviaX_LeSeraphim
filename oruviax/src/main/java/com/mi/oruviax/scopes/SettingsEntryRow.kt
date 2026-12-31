package com.mi.oruviax.scopes

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.util.AttributeSet
import android.view.Gravity
import com.mi.oruviax.BuildConfig
import com.mi.oruviax.launcher.icons.method
import org.xmlpull.v1.XmlPullParser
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
    private val themedContext = host.type("com.oplus.settings.utils.ThemeUtils")
        ?.method("getWrapperOrPrimaryContext", Context::class.java, INT)

    /** [addon] opens the pages inside Settings; without it the entry opens the app. */
    fun create(context: Context, style: Int, addon: Intent? = null): Any {
        val xml = context.resources.getIdentifier("top_level_settings_oplus", "xml", Hosts.Settings)
        if (xml != 0) context.resources.getXml(xml).use { parser ->
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG &&
                    parser.getAttributeValue(ANDROID, "key") == "wifi_settings" &&
                    parser.getAttributeValue(ANDROID, "fragment") == null &&
                    parser.getAttributeValue(ANDROID, "dependency") == null) {
                    return row(context, parser, style, addon)
                }
            }
        }
        // Some variants omit the Wi-Fi item. Keep the native jump preference's default styling.
        return row(context, null, style, addon)
    }

    private fun row(context: Context, attributes: AttributeSet?, style: Int, addon: Intent?): Any {
        val row = constructor.newInstance(context, attributes)
        val layoutId = context.resources.getIdentifier("jump_preference_simple_layout_no_summary_homepage",
            "layout", Hosts.Settings)
        if (layoutId != 0) layout.invoke(row, layoutId)
        key.invoke(row, "oruviax_home_entry")
        persistent.invoke(row, false)
        title.invoke(row, ENTRY_TITLE)
        jump?.invoke(row, true)
        val launch = Intent(Intent.ACTION_MAIN)
            .setComponent(ComponentName(MODULE, "$MODULE.ModuleSettings"))
            .addCategory("de.robv.android.xposed.category.MODULE_SETTINGS")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.invoke(row, addon ?: launch)

        val artwork = if (style == 1) {
            tint?.invoke(row, 0)
            context.packageManager.getApplicationIcon(MODULE).mutate()
        } else {
            val module = context.createPackageContext(MODULE, 0)
                .createConfigurationContext(context.resources.configuration)
            val mark = module.resources.getIdentifier("ic_launcher_monochrome", "drawable", MODULE)
            val logo = checkNotNull(module.getDrawable(mark)).mutate()
            logo.setTintList(themeColor(context, attributes))
            // Remove adaptive-icon safe space so the mark fills a normal Settings glyph.
            InsetDrawable(logo, -0.30f)
        }
        val size = (24 * context.resources.displayMetrics.density).roundToInt()
        icon.invoke(row, LayerDrawable(arrayOf(artwork)).apply {
            setLayerSize(0, size, size)
            setLayerGravity(0, Gravity.CENTER)
        })
        return row
    }

    private fun themeColor(context: Context, attributes: AttributeSet?): ColorStateList {
        val res = context.resources
        val tintType = res.getIdentifier("tintType", "attr", Hosts.Settings)
        val container = res.getIdentifier("couiColorContainerTheme", "attr", Hosts.Settings)
        val themed = if (attributes != null && tintType != 0 && themedContext != null) {
            val values = context.obtainStyledAttributes(attributes, intArrayOf(tintType))
            val id = try { values.getInt(0, 0) } finally { values.recycle() }
            runCatching { themedContext?.invoke(null, context, id) as? Context }.getOrNull()
        } else null
        val host = themed ?: context
        return host.themeColors(container) ?: host.themeColors(android.R.attr.colorAccent)
            ?: ColorStateList.valueOf(0xff267cff.toInt())
    }
}
