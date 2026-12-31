package com.mi.oruviax.seraphim.addon

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.mi.oruviax.R
import com.mi.oruviax.seraphim.addon.SettingsAddonContract as C
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.hasSettings

/** Rows as data; [SettingsAddonMain.toBundle] writes them for the Settings process. */
internal sealed interface SettingsAddonRow {
    data class Category(val title: String, val compact: Boolean = false) : SettingsAddonRow
    data class Switch(val key: String, val title: String, val summary: String, val checked: Boolean, val enabled: Boolean = true,
        val icons: List<String> = emptyList()) : SettingsAddonRow
    data class Input(val key: String, val title: String, val summary: String, val value: String, val hint: String = "",
        val enabled: Boolean = true) : SettingsAddonRow
    /** [choices]: label to "#AARRGGBB", "" for the default or [C.COLOR_CUSTOM]. */
    data class Color(val key: String, val title: String, val summary: String, val value: String,
        val choices: List<Pair<String, String>>, val enabled: Boolean = true) : SettingsAddonRow
    data class Choice(val key: String, val title: String, val summary: String, val labels: List<String>, val selected: Int,
        val enabled: Boolean = true) : SettingsAddonRow
    /** [special]: one value shown as a label. [reset]: what the reset icon stores when it isn't [default]. */
    data class Slider(val key: String, val title: String, val summary: String, val min: Int, val max: Int, val value: Int,
        val unit: String, val default: Int, val special: Pair<Int, String>? = null, val step: Int = 1, val divisor: Int = 1,
        val reset: Int? = null, val labels: List<String>? = null, val enabled: Boolean = true) : SettingsAddonRow
    data class Page(val target: String, val title: String, val summary: String, val icons: List<String> = emptyList()) : SettingsAddonRow
    data class Link(val title: String, val summary: String, val intent: Intent) : SettingsAddonRow
    data class Action(val key: String, val title: String, val summary: String, val confirm: String? = null,
        val enabled: Boolean = true) : SettingsAddonRow
    data class Info(val title: String, val summary: String) : SettingsAddonRow
}

/**
 * The add-on main page and the row wire format. Kept apart from [SettingsAddonPages] so the Settings process can
 * build the main page itself from the module's code and resources: it is fixed navigation, so opening the entry
 * never waits for the OruviaX app to start. Nothing here reads preferences or uses root.
 */
internal object SettingsAddonMain {
    /** [context] must carry the module's resources. */
    fun bundle(context: Context): Bundle = Bundle().apply {
        putString(C.TITLE, context.getString(R.string.app_name))
        putParcelableArrayList(C.ROWS, ArrayList(rows(context).map(::toBundle)))
    }

    private val ported = setOf(ONextBoxFeature.Desktop, ONextBoxFeature.SystemUi, ONextBoxFeature.Settings)

    /** The app's grid in its order, without the apps that have no options yet. */
    val features: List<ONextBoxFeature> get() = ONextBoxFeature.entries.filter { it in ported || it.hasSettings() }

    fun rows(context: Context): List<SettingsAddonRow> =
        listOf(SettingsAddonRow.Category(context.getString(R.string.tab_features))) +
            features.map { SettingsAddonRow.Page(C.PAGE_FEATURE + it.name, context.getString(it.title), "", it.packages.toList()) } +
            SettingsAddonRow.Category(context.getString(R.string.settings_addon_module)) +
            SettingsAddonRow.Link(context.getString(R.string.settings_addon_open_app),
                context.getString(R.string.settings_addon_open_app_summary), appIntent())

    fun appIntent(): Intent = Intent(Intent.ACTION_MAIN).setComponent(ComponentName(C.MODULE, "com.mi.oruviax.ModuleSettings"))
        .addCategory("de.robv.android.xposed.category.MODULE_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun toBundle(row: SettingsAddonRow): Bundle = Bundle().apply {
        when (row) {
            is SettingsAddonRow.Category -> {
                putString(C.TYPE, C.TYPE_CATEGORY); putString(C.TITLE, row.title)
                if (row.compact) putBoolean(C.COMPACT, true)
            }
            is SettingsAddonRow.Switch -> {
                putString(C.TYPE, C.TYPE_SWITCH); putString(C.KEY, row.key); putString(C.TITLE, row.title)
                putString(C.SUMMARY, row.summary); putBoolean(C.VALUE, row.checked); putBoolean(C.ENABLED, row.enabled)
                if (row.icons.isNotEmpty()) putStringArray(C.ICONS, row.icons.toTypedArray())
            }
            is SettingsAddonRow.Input -> {
                putString(C.TYPE, C.TYPE_INPUT); putString(C.KEY, row.key); putString(C.TITLE, row.title)
                putString(C.SUMMARY, row.summary); putString(C.VALUE, row.value); putString(C.HINT, row.hint)
                putBoolean(C.ENABLED, row.enabled)
            }
            is SettingsAddonRow.Color -> {
                putString(C.TYPE, C.TYPE_COLOR); putString(C.KEY, row.key); putString(C.TITLE, row.title)
                putString(C.SUMMARY, row.summary); putString(C.VALUE, row.value)
                putStringArray(C.LABELS, row.choices.map { it.first }.toTypedArray())
                putStringArray(C.VALUES, row.choices.map { it.second }.toTypedArray())
                putBoolean(C.ENABLED, row.enabled)
            }
            is SettingsAddonRow.Choice -> {
                putString(C.TYPE, C.TYPE_CHOICE); putString(C.KEY, row.key); putString(C.TITLE, row.title)
                putString(C.SUMMARY, row.summary); putStringArray(C.LABELS, row.labels.toTypedArray())
                putStringArray(C.VALUES, row.labels.indices.map { it.toString() }.toTypedArray())
                putString(C.VALUE, row.selected.toString()); putBoolean(C.ENABLED, row.enabled)
            }
            is SettingsAddonRow.Slider -> {
                putString(C.TYPE, C.TYPE_SLIDER); putString(C.KEY, row.key); putString(C.TITLE, row.title)
                putString(C.SUMMARY, row.summary); putInt(C.MIN, row.min); putInt(C.MAX, row.max); putInt(C.VALUE, row.value)
                putString(C.UNIT, row.unit); putInt(C.DEFAULT, row.default); putBoolean(C.ENABLED, row.enabled)
                putInt(C.STEP, row.step); putInt(C.DIVISOR, row.divisor); putBoolean(C.TRIM, true)
                row.reset?.let { putInt(C.RESET, it) }
                row.labels?.let { putStringArray(C.VALUE_LABELS, it.toTypedArray()) }
                row.special?.let { (value, label) -> putInt(C.SPECIAL_VALUE, value); putString(C.SPECIAL_LABEL, label) }
            }
            is SettingsAddonRow.Page -> {
                putString(C.TYPE, C.TYPE_PAGE); putString(C.TARGET, row.target); putString(C.TITLE, row.title)
                putString(C.SUMMARY, row.summary)
                if (row.icons.isNotEmpty()) putStringArray(C.ICONS, row.icons.toTypedArray())
            }
            is SettingsAddonRow.Link -> {
                putString(C.TYPE, C.TYPE_LINK); putString(C.TITLE, row.title); putString(C.SUMMARY, row.summary)
                putParcelable(C.INTENT, row.intent)
            }
            is SettingsAddonRow.Action -> {
                putString(C.TYPE, C.TYPE_ACTION); putString(C.KEY, row.key); putString(C.TITLE, row.title)
                putString(C.SUMMARY, row.summary); row.confirm?.let { putString(C.CONFIRM, it) }
                putBoolean(C.ENABLED, row.enabled)
            }
            is SettingsAddonRow.Info -> {
                putString(C.TYPE, C.TYPE_INFO); putString(C.TITLE, row.title); putString(C.SUMMARY, row.summary)
            }
        }
    }
}
