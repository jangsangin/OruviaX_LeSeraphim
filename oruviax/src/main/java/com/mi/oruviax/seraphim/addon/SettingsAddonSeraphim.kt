package com.mi.oruviax.seraphim.addon

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import com.mi.oruviax.R
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.seraphim.RootShell
import com.mi.oruviax.seraphim.SeraphimChoice
import com.mi.oruviax.seraphim.SeraphimFlag
import com.mi.oruviax.seraphim.SeraphimKeys as Keys
import com.mi.oruviax.seraphim.SeraphimNumber
import com.mi.oruviax.seraphim.addon.SettingsAddonContract as C
import com.mi.oruviax.seraphim.changeRefreshRate
import com.mi.oruviax.seraphim.controlcentre.PanelSettings
import com.mi.oruviax.seraphim.folderTileSizeLabel
import com.mi.oruviax.seraphim.glass.ColorGlassPages
import com.mi.oruviax.seraphim.glass.GlassPage
import com.mi.oruviax.seraphim.glass.GlassRow
import com.mi.oruviax.seraphim.glass.sendHeadsUpTest
import com.mi.oruviax.seraphim.notipanel.A11yService
import com.mi.oruviax.seraphim.notipanel.NotiListenerService
import com.mi.oruviax.seraphim.notipanel.OverlayService
import com.mi.oruviax.seraphim.notipanel.PermissionFixer
import com.mi.oruviax.seraphim.notipanel.Prefs
import com.mi.oruviax.seraphim.oled.OledBlackRules
import com.mi.oruviax.seraphim.oled.requestScope
import com.mi.oruviax.seraphim.railIconLabel
import com.mi.oruviax.seraphim.seraphimStore
import com.mi.oruviax.seraphim.shadeThemeLabel
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.RecentApp
import com.mi.oruviax.ui.readRecentApps
import com.mi.oruviax.ui.settingsCategories
import com.mi.oruviax.ui.systemui.ROOT
import com.mi.oruviax.ui.systemui.UiCatalog
import dev.glass.soundbar.PanelSettings as GlassSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

// The pages of this fork's own features. Texts and order are the ones of the app's pages.

private val SettingsAddonPage.state get() = app.seraphimStore.state.value

private fun SettingsAddonPage.text(host: String, summary: Int?) =
    state.unavailable(app, host) ?: summary?.let { s(it) }.orEmpty()

internal fun SettingsAddonPage.flag(key: SeraphimFlag, title: Int, summary: Int? = null,
    change: (Boolean) -> Unit = { app.seraphimStore.change(key, it) }) =
    switch(key.key, s(title), state[key], text(key.host, summary), state.editable(key.host), change = change)

private fun SettingsAddonPage.pick(key: SeraphimChoice, title: Int, summary: Int, label: (String) -> Int) =
    choice(key.key, s(title), key.values.map { s(label(it)) }, key.values.indexOf(state[key]), text(key.host, summary),
        state.editable(key.host)) { app.seraphimStore.change(key, key.values[it]) }

private fun SettingsAddonPage.number(key: SeraphimNumber, title: Int) =
    slider(key.key, s(title), state[key], key.range, key.default, "%", enabled = state.editable(key.host)) { app.seraphimStore.change(key, it) }

/** Below upstream's rows on its control centre page. */
internal fun SettingsAddonPage.controlCentre() {
    section(R.string.control_centre_grid_title)
    flag(Keys.ControlCentre, R.string.control_centre_grid_title, R.string.control_centre_grid_summary)
    if (state[Keys.ControlCentre]) {
        flag(Keys.TileNames, R.string.control_centre_grid_tile_names_title, R.string.control_centre_grid_tile_names_summary)
        flag(Keys.StockTileSize, R.string.control_centre_grid_stock_size_title, R.string.control_centre_grid_stock_size_summary)
        pick(Keys.ShadeTheme, R.string.control_centre_grid_shade_theme_title, R.string.control_centre_grid_shade_theme_summary, ::shadeThemeLabel)
        pick(Keys.FolderTileSize, R.string.control_centre_grid_folder_tile_size_title,
            R.string.control_centre_grid_folder_tile_size_summary, ::folderTileSizeLabel)
        flag(Keys.LockScreenActions, R.string.control_centre_grid_lock_screen_actions_title,
            R.string.control_centre_grid_lock_screen_actions_summary)
        flag(Keys.PageRail, R.string.control_centre_grid_page_rail_title, R.string.control_centre_grid_page_rail_summary)
        if (state[Keys.PageRail]) {
            val icons = PanelSettings.parseRailIcons(state[Keys.RailIcons])
            for (panel in 0 until PanelSettings.RAIL_ICON_PAGES) choice("rail$panel",
                if (panel == 0) s(R.string.control_centre_grid_page_rail_icon_main) else s(R.string.control_centre_grid_page_rail_icon_title, panel),
                PanelSettings.RAIL_ICONS.map { s(railIconLabel(it)) }, PanelSettings.RAIL_ICONS.indexOf(icons[panel]),
                enabled = state.editable(Hosts.Ui)) { index ->
                val next = icons.toMutableList().also { it[panel] = PanelSettings.RAIL_ICONS[index] }
                app.seraphimStore.change(Keys.RailIcons, PanelSettings.formatRailIcons(next))
            }
        }
    }
}

internal fun SettingsAddonPage.systemUi() {
    uiSection(UiCatalog.sections.getValue(ROOT))
    section(null)
    page(C.PAGE_NOTI_PANEL, s(R.string.np_app_name), s(R.string.np_entry_summary))
    page(C.PAGE_GLASS + GlassPage.SoftLightGlass.name, s(R.string.soft_light_glass_title), s(R.string.soft_light_glass_summary))
    page(C.PAGE_OLED, s(R.string.oled_black_title), s(R.string.oled_black_enable_summary))
    section(R.string.cg_light_effects)
    flag(Keys.GlassLightSpread, R.string.cg_light_spread)
    flag(Keys.GlassSparkles, R.string.cg_slider_sparkles)
    flag(Keys.GlassPlane, R.string.cg_plane_flight)
}

internal fun SettingsAddonPage.settings() {
    for (category in settingsCategories) page(C.PAGE_SETTINGS + category.page.name, s(category.title), s(category.summary))
    section(R.string.feature_group_screen_refresh_rate)
    flag(Keys.Refresh165, R.string.feature_refresh_165_unlock_title,
        R.string.feature_refresh_165_unlock_summary) { app.changeRefreshRate(Keys.Refresh165, it) }
}

/** In the place upstream gives it, see SeraphimRefreshUnlock. */
internal fun SettingsAddonPage.refreshUnlock() =
    flag(Keys.RefreshUnlock, R.string.feature_settings_unlock_refresh_rate_title,
        R.string.feature_settings_unlock_refresh_rate_summary) { app.changeRefreshRate(Keys.RefreshUnlock, it) }

internal fun SettingsAddonPage.seraphimLauncher() {
    flag(Keys.HomeRotation, R.string.launcher_home_rotation, R.string.launcher_home_rotation_summary)
    flag(Keys.Library, R.string.seraphim_library_title, R.string.seraphim_library_summary)
    flag(Keys.FolderAdd, R.string.launcher_folder_add_apps, R.string.launcher_folder_add_apps_summary)
    flag(Keys.FolderDelete, R.string.launcher_folder_delete, R.string.launcher_folder_delete_summary)
    flag(Keys.AllNumberBadge, R.string.launcher_all_number_badge, R.string.launcher_all_number_badge_summary)
    section(R.string.launcher_hyper_motion_title)
    flag(Keys.HyperMotion, R.string.launcher_hyper_motion_enable, R.string.launcher_hyper_motion_summary)
    if (!state[Keys.HyperMotion]) return
    section(R.string.launcher_hyper_stack_group)
    flag(Keys.HyperStack, R.string.launcher_hyper_stack, R.string.launcher_hyper_stack_summary)
    if (state[Keys.HyperStack]) {
        flag(Keys.HyperStackBlur, R.string.launcher_hyper_stack_blur, R.string.launcher_hyper_stack_blur_summary)
        number(Keys.HyperStackAmount, R.string.launcher_hyper_stack_amount)
    }
    section(R.string.launcher_hyper_app_group)
    flag(Keys.HyperDepth, R.string.launcher_hyper_depth, R.string.launcher_hyper_depth_summary)
    if (state[Keys.HyperDepth]) number(Keys.HyperDepthScale, R.string.launcher_hyper_depth_scale)
    flag(Keys.HyperWindow, R.string.launcher_hyper_window, R.string.launcher_hyper_window_summary)
    if (state[Keys.HyperDepth] || state[Keys.HyperWindow]) number(Keys.HyperSpeed, R.string.launcher_hyper_speed)
}

/** The app's glass page, from the same row list. */
internal fun SettingsAddonPage.glass(mode: GlassPage) {
    val editable = state.editable(Hosts.Ui)
    if (mode == GlassPage.SoftLightGlass || !state[Keys.Glass])
        flag(Keys.Glass, R.string.soft_light_glass_title, R.string.soft_light_glass_summary)
    if (!state[Keys.Glass]) return
    val settings = GlassSettings.fromPreferences(state.values)
    fun save(next: GlassSettings) = app.seraphimStore.put(GlassSettings.changes(settings, next))
    for (row in ColorGlassPages(app, settings).rows(mode)) when (row) {
        is GlassRow.Section -> section(row.title)
        is GlassRow.Toggle -> {
            switch(row.key, row.title, row.checked, row.summary, editable) { save(row.update(it)) }
            // A stock switch row has no second tap target, so its page follows as a row of its own.
            row.page?.let { page(C.PAGE_GLASS + it.name, s(R.string.cg_details, row.title)) }
        }
        is GlassRow.Slider -> slider(row.key, row.title, row.value, row.range, row.default, row.unit, row.summary,
            divisor = row.divisor, reset = row.reset, special = if (row.zeroIsDefault) 0 to s(R.string.cg_default) else null,
            enabled = editable && row.enabled) { save(row.update(if (it == row.default) row.reset else it)) }
        is GlassRow.Choice -> choice(row.key, row.title, row.labels, row.selected, enabled = editable) { save(row.update(it)) }
        is GlassRow.Color -> color(row.key, row.title, row.color, editable) { save(row.update(it)) }
        is GlassRow.Page -> page(C.PAGE_GLASS + row.mode.name, row.title, row.summary)
        is GlassRow.Action -> action(row.key, row.title, confirm = row.confirm, enabled = editable) {
            withContext(Dispatchers.Main.immediate) { save(row.update()) }
            null
        }
        is GlassRow.TextInput -> input(row.key, row.title, row.hint, editable) { save(row.update(it)) }
        // The permission request needs an activity, so a blocked app is only reported here.
        is GlassRow.HeadsUpTest -> action("test", row.title) { if (sendHeadsUpTest(app)) null else s(R.string.cg_heads_up_test_denied) }
    }
}

internal fun SettingsAddonPage.notiPanel() {
    val prefs = Prefs.get(app)
    val overlay = Settings.canDrawOverlays(app)
    fun put(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    fun toggle(key: String, title: Int, summary: Int?, checked: Boolean, enabled: Boolean = true) =
        switch(key, s(title), checked, summary?.let { s(it) }.orEmpty(), enabled) { put(key, it) }
    fun amount(key: String, title: Int, summary: Int?, range: IntRange, default: Int, value: Int, unit: String = "%") =
        slider(key, summary?.let { s(title) + " · " + s(it) } ?: s(title), value.coerceIn(range), range, default, unit) {
            prefs.edit().putInt(key, it).apply()
        }

    switch(Prefs.KEY_ENABLED, s(R.string.np_set_enable), Prefs.enabled(app) && overlay,
        s(if (overlay) R.string.np_footer_howto else R.string.np_toast_need_overlay), overlay) { on ->
        put(Prefs.KEY_ENABLED, on)
        if (on) OverlayService.start(app) else OverlayService.stop(app)
    }
    action("test", s(R.string.np_set_show5), s(R.string.np_set_show5_sub)) {
        withContext(Dispatchers.Main.immediate) {
            val panel = OverlayService.instance
            panel?.testShow()
            if (panel == null) s(R.string.np_toast_enable_first) else null
        }
    }

    section(R.string.np_sec_perm)
    fun permission(title: Int, granted: Boolean, on: Int, off: Int, action: String, uri: Uri? = null, summary: Int? = null) =
        link(s(title), listOfNotNull(s(if (granted) on else off), summary?.let { s(it) }).joinToString(" · "),
            Intent(action, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    permission(R.string.np_perm_overlay, overlay, R.string.np_allowed, R.string.np_need_allow,
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", app.packageName, null))
    permission(R.string.np_perm_listener, NotiListenerService.hasAccess(app), R.string.np_allowed, R.string.np_need_allow,
        Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    permission(R.string.np_perm_a11y, A11yService.isEnabledInSettings(app), R.string.np_state_on, R.string.np_state_off,
        Settings.ACTION_ACCESSIBILITY_SETTINGS, summary = R.string.np_perm_a11y_sub)
    action("fix", s(R.string.np_perm_fix), s(R.string.np_perm_fix_sub)) {
        val done = suspendCancellableCoroutine { wait -> PermissionFixer.restore(app) { if (wait.isActive) wait.resume(it) } }
        s(if (done) R.string.np_toast_fix_ok else R.string.np_toast_fix_fail)
    }

    section(R.string.np_sec_look)
    val button = Prefs.buttonMode(app)
    choice(Prefs.KEY_BUTTON_MODE, s(R.string.np_sec_look), listOf(s(R.string.np_mode_bar), s(R.string.np_mode_button)), if (button) 1 else 0,
        s(if (button) R.string.np_mode_button_info else R.string.np_mode_bar_info)) { put(Prefs.KEY_BUTTON_MODE, it == 1) }
    toggle(Prefs.KEY_SIDE_LEFT, R.string.np_set_left, null, Prefs.sideLeft(app), !button)

    section(R.string.np_sec_display)
    choice(Prefs.KEY_SHOW_NOTI_ONLY, s(R.string.np_sec_display), listOf(s(R.string.np_show_always), s(R.string.np_show_noti_only)),
        if (Prefs.showNotiOnly(app)) 1 else 0, s(R.string.np_footer_noti_only)) { put(Prefs.KEY_SHOW_NOTI_ONLY, it == 1) }

    section(R.string.np_sec_sidebar)
    toggle(Prefs.KEY_AUTO_TONE, R.string.np_auto_tone, R.string.np_auto_tone_sub, Prefs.autoTone(app))
    amount(Prefs.KEY_OPACITY, R.string.np_opacity, null, 50..100, 100, Prefs.opacity(app))
    amount(Prefs.KEY_BAR_POS, R.string.np_position, R.string.np_position_sub, 5..95, 73, Prefs.barPos(app))
    amount(Prefs.KEY_BAR_LEN, R.string.np_length, R.string.np_length_sub, 3..30, 10, Prefs.barLen(app))
    amount(Prefs.KEY_BAR_W, R.string.np_thickness, null, 2..14, 5, Prefs.barW(app), "dp")

    section(R.string.np_sec_panel)
    toggle(Prefs.KEY_STACK, R.string.np_stack, R.string.np_stack_sub, Prefs.stackOn(app))
    toggle(Prefs.KEY_HIDE_ONGOING, R.string.np_hide_ongoing, R.string.np_hide_ongoing_sub, Prefs.hideOngoing(app))

    section(R.string.np_sec_blur)
    // Only one of the two may be on. Both keys change in one write, so the panel never sees them together.
    val live = Prefs.sysBlur(app)
    val capture = Prefs.panelShot(app) && !live
    fun blur(live: Boolean, capture: Boolean) =
        prefs.edit().putBoolean(Prefs.KEY_SYS_BLUR, live).putBoolean(Prefs.KEY_PANEL_SHOT, capture).apply()
    switch(Prefs.KEY_SYS_BLUR, s(R.string.np_sys_blur), live, s(R.string.np_sys_blur_sub)) { blur(it, capture && !it) }
    switch(Prefs.KEY_PANEL_SHOT, s(R.string.np_panel_shot), capture, s(R.string.np_panel_shot_sub)) { blur(live && !it, it) }
    amount(Prefs.KEY_CARD, R.string.np_card_dark, R.string.np_card_dark_sub, 0..100, 0, Prefs.cardDark(app))
    amount(Prefs.KEY_BLUR, R.string.np_panel_blur, null, 0..150, 80, Prefs.blur(app), "")
    amount(Prefs.KEY_CLEAR, R.string.np_panel_clear, R.string.np_panel_clear_sub, 0..100, 45, Prefs.panelClear(app))

    section(R.string.np_sec_status)
    val works = app.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
    info(s(if (works) R.string.np_blur_ok else R.string.np_blur_off), A11yService.status(app))
}

/** Every app as a switch with its icon, chosen apps first, like the app's list. */
internal suspend fun SettingsAddonPage.appList(selected: Set<String>, enabled: Boolean, accepts: (String) -> Boolean = { true },
    change: (String, Boolean) -> Unit) {
    val labels = installedApps(app).filter { accepts(it.pkg) }.associate { it.pkg to it.label }
    val (pinned, others) = (labels.keys + selected).partition { it in selected }
    section(s(R.string.hidden_recent_count, selected.size))
    for (pkg in pinned + others)
        switch("app.$pkg", labels[pkg] ?: pkg, pkg in selected, pkg, enabled, listOf(pkg)) { change(pkg, it) }
}

@Volatile private var scanned: Pair<Long, List<RecentApp>>? = null

/** One change reads the list twice within moments. */
private suspend fun installedApps(app: android.content.Context): List<RecentApp> {
    val now = android.os.SystemClock.elapsedRealtime()
    scanned?.takeIf { now - it.first < 10_000 }?.let { return it.second }
    return readRecentApps(app.packageManager, app.resources.configuration.locales[0]).also { scanned = now to it }
}

internal suspend fun SettingsAddonPage.oledBlack() {
    val store = app.seraphimStore
    val selected = state[Keys.OledPackages]
    val editable = state.editable(Hosts.Ui)
    fun select(packages: Set<String>) {
        store.change(Keys.OledPackages, packages.filterNotTo(sortedSetOf(), OledBlackRules::isExcluded))
        requestScope(packages - selected)
    }
    flag(Keys.OledBlack, R.string.oled_black_enable, R.string.oled_black_enable_summary)
    action("all", s(R.string.oled_black_select_all), s(R.string.oled_black_select_all_summary), enabled = editable) {
        // Only apps already in the scope: an app that detects hooks stays as the user left it.
        val listed = installedApps(app).mapTo(hashSetOf()) { it.pkg }
        withContext(Dispatchers.Main.immediate) { select(selected + listed.intersect(state.packages)) }
        null
    }
    action("none", s(R.string.oled_black_select_none), enabled = editable) {
        withContext(Dispatchers.Main.immediate) { select(emptySet()) }
        null
    }
    action("restart", s(R.string.oled_black_restart), s(R.string.oled_black_restart_summary), enabled = editable) {
        if (selected.isEmpty()) s(R.string.oled_black_none_selected)
        else withContext(Dispatchers.IO) {
            // Every stored name passed the package name check, so it holds no shell characters.
            val ran = RootShell.exec(selected.joinToString("; ") { "am force-stop $it" }) != null
            s(if (ran) R.string.launcher_restart_requested else R.string.launcher_restart_failed)
        }
    }
    info(s(R.string.oled_black_notice), "")
    appList(selected, editable, { !OledBlackRules.isExcluded(it) }) { pkg, on -> select(if (on) selected + pkg else selected - pkg) }
}

