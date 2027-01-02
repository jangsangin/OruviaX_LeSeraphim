package com.mi.oruviax.seraphim.addon

import android.content.Context
import android.os.Bundle
import com.mi.oruviax.R
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.restartLauncher
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.restartSelected
import com.mi.oruviax.scopes.restartableProcesses
import com.mi.oruviax.seraphim.addon.SettingsAddonContract as C
import com.mi.oruviax.seraphim.glass.ColorGlassPages
import com.mi.oruviax.seraphim.glass.GlassPage
import com.mi.oruviax.seraphim.restartSystemUi
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.RestartTarget
import com.mi.oruviax.ui.optionSections
import com.mi.oruviax.ui.settingsCategories
import com.mi.oruviax.ui.systemui.ROOT
import com.mi.oruviax.ui.systemui.UiCatalog
import com.mi.oruviax.ui.systemui.UiKind

/**
 * One add-on page: its rows, and next to each row what a tap or a new value does. The provider builds the
 * page again for every call and looks the row up by key, so a row can't be shown without its effect.
 */
internal class SettingsAddonPage(val app: Context, val page: String, val title: String) {
    val rows = mutableListOf<SettingsAddonRow>()
    /** Called on the main thread. The result is an error message, or null. */
    val edits = HashMap<String, (Any?) -> String?>()
    /** The result is a message to show, or null. */
    val actions = HashMap<String, suspend () -> String?>()

    fun s(id: Int, vararg args: Any): String = app.getString(id, *args)
    private fun key(id: String) = page + SettingsAddonPages.SEPARATOR + id
    private fun refused() = s(R.string.launcher_sync_failed)

    fun section(title: Int?) { rows += SettingsAddonRow.Category(title?.let { s(it) }.orEmpty()) }
    fun section(title: String) { rows += SettingsAddonRow.Category(title) }

    fun switch(id: String, title: String, checked: Boolean, summary: String = "", enabled: Boolean = true,
        icons: List<String> = emptyList(), change: (Boolean) -> Unit) {
        rows += SettingsAddonRow.Switch(key(id), title, summary, checked, enabled, icons)
        if (enabled) edits[key(id)] = { value -> if (value is Boolean) { change(value); null } else refused() }
    }

    fun choice(id: String, title: String, labels: List<String>, selected: Int, summary: String = "", enabled: Boolean = true,
        change: (Int) -> Unit) {
        rows += SettingsAddonRow.Choice(key(id), title, summary, labels, selected, enabled)
        if (enabled) edits[key(id)] = { value ->
            val index = (value as? String)?.toIntOrNull()
            if (index != null && index in labels.indices) { change(index); null } else refused()
        }
    }

    /** A [default] outside [range] is the system's own value: it has a label instead of a number. */
    fun slider(id: String, title: String, value: Int, range: IntRange, default: Int, unit: String = "", summary: String = "",
        preview: Int = 16, step: Int = 1, divisor: Int = 1, reset: Int = default, special: Pair<Int, String>? = null,
        enabled: Boolean = true, format: ((Int) -> String)? = null, change: (Int) -> Unit) {
        val system = default !in range
        val shown = if (system) preview.coerceIn(range) else default
        rows += SettingsAddonRow.Slider(key(id), title, summary, range.first, range.last, if (value in range) value else shown, unit, shown,
            special = if (system && value !in range) shown to s(R.string.feature_slider_current_default) else special,
            step = step, divisor = divisor, reset = reset.takeIf { it != shown },
            labels = format?.let { text -> (range step step).map(text) }, enabled = enabled)
        if (enabled) edits[key(id)] = { next ->
            if (next is Int && (next in range || next == reset)) { change(next); null } else refused()
        }
    }

    fun page(target: String, title: String, summary: String = "") { rows += SettingsAddonRow.Page(target, title, summary) }
    fun link(title: String, summary: String, intent: android.content.Intent) { rows += SettingsAddonRow.Link(title, summary, intent) }
    fun info(title: String, summary: String) { rows += SettingsAddonRow.Info(title, summary) }

    fun action(id: String, title: String, summary: String = "", confirm: String? = null, enabled: Boolean = true, run: suspend () -> String?) {
        rows += SettingsAddonRow.Action(key(id), title, summary, confirm, enabled)
        if (enabled) actions[key(id)] = run
    }

    fun input(id: String, title: String, hint: String, enabled: Boolean = true, change: (String) -> Unit) {
        rows += SettingsAddonRow.Input(key(id), title, "", "", hint, enabled)
        if (enabled) edits[key(id)] = { value -> (value as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let(change); null }
    }

    /** Unlike [input], it shows the saved text and an empty one is a value too. Null from [change] means it was accepted. */
    fun text(id: String, title: String, value: String, summary: String, enabled: Boolean, change: (String) -> String?) {
        rows += SettingsAddonRow.Input(key(id), title, value.ifEmpty { summary }, value, "", enabled)
        if (enabled) edits[key(id)] = { next -> if (next is String) change(next) else refused() }
    }

    fun color(id: String, title: String, color: Int?, enabled: Boolean = true, change: (Int?) -> Unit) {
        val value = color?.let { "#%08X".format(it) }.orEmpty()
        val presets = listOf("#FFFFFFFF", "#FF000000", "#FF3478F6", "#FFFF453A", "#FF30D158", "#FFFFD60A", "#FFBF5AF2")
        rows += SettingsAddonRow.Color(key(id), title, value.ifEmpty { s(R.string.cg_default) }, value,
            listOf(s(R.string.cg_default) to "") + presets.map { it to it } + (s(R.string.settings_addon_color_custom) to C.COLOR_CUSTOM), enabled)
        if (enabled) edits[key(id)] = { next ->
            val parsed = (next as? String)?.takeIf { it.isNotEmpty() }?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() }
            if (next == "" || parsed != null) { change(parsed); null } else refused()
        }
    }

    var restart: Restart? = null

    /** The restart button of the page's title bar. [names] are what the confirmation lists. */
    class Restart(val names: List<String>, val run: suspend () -> Boolean)

    fun register(restart: Restart) {
        this.restart = restart
        actions[key(SCOPE)] = { s(if (restart.run()) R.string.launcher_restart_requested else R.string.launcher_restart_failed) }
    }

    fun bundle() = Bundle().apply {
        putString(C.TITLE, title)
        putParcelableArrayList(C.ROWS, ArrayList(rows.map(SettingsAddonMain::toBundle)))
        restart?.let {
            putString(C.SCOPE, key(SCOPE))
            putString(C.SCOPE_TITLE, s(R.string.launcher_restart_title))
            putString(C.SCOPE_LABEL, s(R.string.launcher_restart_accept))
            putString(C.SCOPE_MESSAGE, s(R.string.launcher_restart_summary, it.names.joinToString("\n")))
        }
    }

    private companion object { const val SCOPE = "scope" }
}

/** Every page of the add-on, by its name on the wire. */
internal object SettingsAddonPages {
    const val SEPARATOR = '#'

    suspend fun bundle(app: Context, page: String, ready: Boolean): Bundle? {
        if (page == C.PAGE_MAIN) return SettingsAddonMain.bundle(app)
        if (!ready) return SettingsAddonPage(app, page, app.getString(R.string.app_name)).apply {
            link(s(R.string.settings_addon_open_app), s(R.string.launcher_framework_unavailable), SettingsAddonMain.appIntent())
        }.bundle()
        return page(app, page)?.bundle()
    }

    suspend fun page(app: Context, page: String): SettingsAddonPage? {
        fun open(title: Int) = SettingsAddonPage(app, page, app.getString(title))
        val feature = ONextBoxFeature.entries.firstOrNull { C.PAGE_FEATURE + it.name == page }
        val glass = GlassPage.entries.firstOrNull { C.PAGE_GLASS + it.name == page }
        val ui = UiCatalog.sections[page.removePrefix(C.PAGE_SYSTEM_UI)]?.takeIf { page.startsWith(C.PAGE_SYSTEM_UI) && it.id != ROOT }
        val uiApps = UiCatalog.fields[page.removePrefix(C.PAGE_SYSTEM_UI_APPS)]
            ?.takeIf { page.startsWith(C.PAGE_SYSTEM_UI_APPS) && it.kind == UiKind.Apps }
        val category = settingsCategories.firstOrNull { C.PAGE_SETTINGS + it.page.name == page }
        val built = when {
            feature == ONextBoxFeature.Desktop -> open(feature.title).apply { launcherMain() }
            feature == ONextBoxFeature.SystemUi -> open(feature.title).apply { systemUi() }
            feature == ONextBoxFeature.Settings -> open(feature.title).apply { settings() }
            feature != null -> open(feature.title).apply { options(feature) }
            ui != null -> open(ui.title).apply {
                uiSection(ui)
                if (ui.id == "ControlCenter") controlCentre()
            }
            uiApps != null -> open(uiApps.title).apply { uiApps(uiApps) }
            category != null -> open(category.title).apply { options(category.optionSections()) }
            glass != null -> open(ColorGlassPages.title(glass)).apply { glass(glass) }
            page == C.PAGE_LAUNCHER_PAGES -> open(R.string.desktop_category_pages).apply { launcherPages() }
            page == C.PAGE_LAUNCHER_LAYOUT -> open(R.string.desktop_category_layout).apply { launcherLayout() }
            page == C.PAGE_LAUNCHER_ICONS -> open(R.string.desktop_category_icons).apply { launcherIcons() }
            page == C.PAGE_LAUNCHER_RECENTS -> open(R.string.feature_group_recent_tasks).apply { launcherRecents() }
            page == C.PAGE_LAUNCHER_MOTION -> open(R.string.launcher_ios_motion_title).apply { launcherMotion() }
            page == C.PAGE_LAUNCHER_HIDDEN -> open(R.string.hide_recent_apps_title).apply { launcherHidden() }
            page == C.PAGE_SERAPHIM_LAUNCHER -> open(R.string.seraphim_launcher_title).apply { seraphimLauncher() }
            page == C.PAGE_NOTI_PANEL -> open(R.string.np_app_name).apply { notiPanel() }
            page == C.PAGE_OLED -> open(R.string.oled_black_title).apply { oledBlack() }
            page == C.PAGE_ESIM -> open(R.string.feature_group_esim_diagnostics).apply { esimDiagnostics() }
            else -> return null
        }
        restart(app, page, feature, glass)?.let(built::register)
        return built
    }

    private suspend fun restart(app: Context, page: String, feature: ONextBoxFeature?, glass: GlassPage?): SettingsAddonPage.Restart? {
        fun name(title: Int, process: String) = app.getString(R.string.restart_scope_entry, app.getString(title), process)
        if (feature == ONextBoxFeature.SystemUi || glass != null || page.startsWith(C.PAGE_SYSTEM_UI) || page.startsWith(C.PAGE_SYSTEM_UI_APPS))
            return SettingsAddonPage.Restart(listOf(name(ONextBoxFeature.SystemUi.title, Hosts.Ui))) { restartSystemUi(app) }
        if (feature == ONextBoxFeature.Desktop || page.startsWith("launcher:") || page == C.PAGE_SERAPHIM_LAUNCHER)
            return SettingsAddonPage.Restart(listOf(name(ONextBoxFeature.Desktop.title, LAUNCHER_PACKAGE))) { restartLauncher(app) }
        val target = RestartTarget.entries.firstOrNull { it.feature == feature } ?: return null
        val names = restartableProcesses(app).filter { it.substringBefore(':') in target.host.names }.ifEmpty { return null }
        return SettingsAddonPage.Restart(names.map { name(target.feature.title, it) }) { restartSelected(app, names) }
    }
}
