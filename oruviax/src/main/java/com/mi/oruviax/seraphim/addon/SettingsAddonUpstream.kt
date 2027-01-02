package com.mi.oruviax.seraphim.addon

import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.mi.oruviax.FeatureAvailability
import com.mi.oruviax.R
import com.mi.oruviax.launcher.LauncherController
import com.mi.oruviax.launcher.icons.IconOption
import com.mi.oruviax.launcher.icons.IconValue
import com.mi.oruviax.launcher.icons.desktopScale
import com.mi.oruviax.launcher.launcherController
import com.mi.oruviax.launcher.layout.DockCorners
import com.mi.oruviax.launcher.layout.LayoutSettings
import com.mi.oruviax.launcher.layout.SearchProvider
import com.mi.oruviax.launcher.motion.MotionAmount
import com.mi.oruviax.launcher.motion.MotionSwitch
import com.mi.oruviax.launcher.pages.LeftScreen
import com.mi.oruviax.launcher.recents.RecentSettings
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.InstallerConfig
import com.mi.oruviax.scopes.realmeDependencyAvailable
import com.mi.oruviax.launcher.RootSettingValue
import com.mi.oruviax.launcher.canUseRootSetting
import com.mi.oruviax.launcher.rootSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import com.mi.oruviax.seraphim.changeFixedRefresh
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.scopes.clearLaunchRecords
import com.mi.oruviax.scopes.densityStatus
import com.mi.oruviax.scopes.esim.CurrentNetworkCountryGuard
import com.mi.oruviax.scopes.esim.EsimDiagnosticsStore
import com.mi.oruviax.scopes.unavailable
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.addon.SettingsAddonContract as C
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.OptionRow
import com.mi.oruviax.ui.OptionSection
import com.mi.oruviax.ui.keyboardSliders
import com.mi.oruviax.ui.systemui.*
import com.mi.oruviax.ui.gameSkinLabels
import com.mi.oruviax.ui.iconOptionGroups
import com.mi.oruviax.ui.installerApps
import com.mi.oruviax.ui.installerName
import com.mi.oruviax.ui.installerPackages
import com.mi.oruviax.ui.keyLabels
import com.mi.oruviax.ui.launcherRadius
import com.mi.oruviax.ui.operatorCatalog
import com.mi.oruviax.ui.operatorChoices
import com.mi.oruviax.ui.operatorRegions
import com.mi.oruviax.ui.optionSections
import com.mi.oruviax.ui.popularCarriers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

// OruviaX's own options. Texts, order and dependencies are the ones of the app's pages.

private val SettingsAddonPage.apps get() = app.appSettingsStore.state.value
private val SettingsAddonPage.controller: LauncherController get() = app.launcherController
private val SettingsAddonPage.launcher get() = controller.state.value

internal suspend fun SettingsAddonPage.options(feature: ONextBoxFeature) {
    if (feature == ONextBoxFeature.Esim)
        page(C.PAGE_ESIM, s(R.string.feature_group_esim_diagnostics), s(R.string.feature_esim_diagnostics_entry_summary))
    // Choosing and cutting a card's picture needs the app's own editor.
    if (feature == ONextBoxFeature.Wallet) link(s(R.string.wallet_art), s(R.string.wallet_cards_hint), SettingsAddonMain.appIntent())
    options(feature.optionSections())
    if (feature == ONextBoxFeature.PackageInstaller) info("", s(R.string.corepatch_reboot_notice))
    if (feature == ONextBoxFeature.Assistant) link(s(R.string.feature_assistant_default_settings_title),
        s(R.string.feature_assistant_default_settings_summary), Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
}

internal suspend fun SettingsAddonPage.options(parts: List<OptionSection>) {
    for (part in parts) {
        when (part.rows.first().key) {
            Option.OperatorIdentity -> operator()
            Option.Density -> density()
            else -> {
                part.heading?.let(::section)
                for (row in part.rows) {
                    val parent = row.parent
                    val shown = parent == null || apps.options.on(parent) &&
                        (parent != Option.PermissionAlways || !apps.options.on(Option.PermissionOld))
                    if (shown) option(row)
                }
            }
        }
    }
}

private suspend fun SettingsAddonPage.option(row: OptionRow) {
    val key = row.key
    val store = app.appSettingsStore
    val options = apps.options
    val editable = apps.editable(key)
    val old = key == Option.PermissionAlways && options.on(Option.PermissionOld)
    val title = s(row.title)
    val message = when {
        !editable -> apps.unavailable(app, key).orEmpty()
        old -> s(R.string.feature_permission_always_allow_old_summary)
        else -> row.summary?.let { s(it) }.orEmpty()
    }
    fun toggle(checked: Boolean = options.on(key) && !old, enabled: Boolean = editable && !old, summary: String = message) =
        switch(key.key, title, checked, summary, enabled) { store.change(key, if (it) 1 else 0) }
    when (key) {
        Option.Dark, Option.Bright, Option.Gain -> slider(key.key, title, options[key], key.range, key.default,
            if (key == Option.Gain) "×" else "", preview = when (key) { Option.Dark -> 80; Option.Bright -> 160; else -> 10 },
            divisor = if (key == Option.Gain) 10 else 1, enabled = editable) { store.change(key, it) }
        Option.WallpaperPercent, Option.AccountPercent -> slider(key.key, title, options[key] / 5 * 5, key.range, 100, "%", step = 5, enabled = editable) {
            store.change(key, it)
        }
        Option.GameSkin -> choice(key.key, title, gameSkinLabels.map { s(it) }, options[key], message, editable) { store.change(key, it) }
        Option.PermissionClear -> for (all in listOf(false, true))
            action(if (all) "clear-all" else "clear", s(if (all) R.string.feature_permission_clear_all_users_title else row.title),
                if (all) s(R.string.feature_permission_clear_all_users_summary) else message,
                s(R.string.feature_permission_clear_allow_confirm), editable) {
                s(if (clearLaunchRecords(app, all)) R.string.feature_permission_clear_allow_done
                    else R.string.feature_permission_clear_allow_failed)
            }
        Option.EsimRegion -> {
            val restricted = withContext(Dispatchers.IO) { CurrentNetworkCountryGuard.isChina(app) }
            val available = options.on(Option.EsimOverride) || !restricted
            toggle(options.on(key) && available, editable && available,
                if (editable && !available) s(R.string.feature_esim_region_bypass_unavailable_summary) else message)
        }
        // Its editor listens to the key itself, which only the app can do.
        Option.SideKey -> link(title, message, SettingsAddonMain.appIntent())
        Option.EngineerStatus -> {
            toggle()
            if (options.on(key)) {
                val labels = listOf(R.string.engineer_key_original, R.string.engineer_key_failure,
                    R.string.engineer_key_success, R.string.engineer_key_unsupported).map { s(it) }
                for ((status, label) in keyLabels)
                    choice(status.key, label, labels, options[status], enabled = apps.editable(status)) { store.change(status, it) }
            }
        }
        Option.InstallerRedirect -> {
            val config = options.installer
            toggle()
            if (config.enabled) {
                val found = withContext(Dispatchers.IO) { installerApps(app) }
                val packages = installerPackages(found, config.targetPackage)
                choice(InstallerConfig.KEY_PACKAGE, s(R.string.installer_target), packages.map { name -> installerName(app, found, name) },
                    packages.indexOf(config.targetPackage), enabled = editable) { index ->
                    store.changeInstaller { it.copy(targetPackage = packages[index]) }
                }
                fun part(id: String, name: Int, about: Int, on: Boolean, edit: InstallerConfig.(Boolean) -> InstallerConfig) =
                    switch(id, s(name), on, s(about), editable) { next -> store.changeInstaller { it.edit(next) } }
                part(InstallerConfig.KEY_UNINSTALL, R.string.installer_uninstall, R.string.installer_shared_uninstall_summary,
                    config.uninstall) { copy(uninstall = it) }
                part(InstallerConfig.KEY_SESSION, R.string.installer_session, R.string.installer_session_summary,
                    config.session) { copy(session = it) }
                part(InstallerConfig.KEY_INTERCEPT_SYSTEM, R.string.installer_intercept_system,
                    R.string.installer_intercept_system_summary, config.interceptSystem) { copy(interceptSystem = it) }
                part(InstallerConfig.KEY_REMOVE_DEFAULT_POLICY, R.string.installer_remove_default_policy,
                    R.string.installer_remove_default_policy_summary, config.removeDefaultPolicy) { copy(removeDefaultPolicy = it) }
            }
        }
        Option.OtaArtwork -> {
            // Cutting the picture needs the app's own editor.
            link(title, if (editable) "" else message, SettingsAddonMain.appIntent())
            if (options.artwork != null) action(key.key, s(R.string.ota_art_restore), enabled = editable) {
                withContext(Dispatchers.Main.immediate) { store.changeArtwork(null) }
                null
            }
        }
        Option.ShowMonitor -> {
            val monitor = app.rootSettings.monitor
            await(monitor)
            val current = monitor.state.value
            switch(key.key, title, current.value == true, message, current.editable) { monitor.set(it) }
        }
        Option.SleepCapsule, Option.HeartRate -> {
            val found = withContext(Dispatchers.IO) { runCatching { realmeDependencyAvailable(app, key) }.getOrDefault(false) }
            val needed = s(if (key == Option.SleepCapsule) R.string.settings_realme_sleep_dependency else R.string.settings_realme_heart_dependency)
            toggle(options.on(key), editable && (found || options.on(key)), when {
                !editable -> message
                found -> needed
                else -> needed + "\n" + s(R.string.settings_realme_dependency_unavailable)
            })
        }
        Option.FixedRefresh -> switch(key.key, title, options.on(key), message, editable) { app.changeFixedRefresh(it) }
        Option.CorePatchSharedUser, Option.CorePatchPrevSig -> {
            val ready = options.on(Option.CorePatchDigest) &&
                (key != Option.CorePatchPrevSig || options.on(Option.CorePatchVerification))
            toggle(options.on(key) && ready, editable && ready)
        }
        else -> {
            toggle()
            val value = keyboardSliders[key]
            if (value != null && options.on(key)) slider(value.key, title, options[value], value.range, value.default,
                if (value == Option.KeyboardBlurRadiusValue) " px" else "%", enabled = apps.editable(value)) { store.change(value, it) }
        }
    }
}

private val UiItem.text: (SettingsAddonPage) -> String get() = { page -> titleArg?.let { page.s(title, it) } ?: page.s(title) }

/** Any System UI category of upstream, from the same catalogue its own page reads. */
internal fun SettingsAddonPage.uiSection(part: UiSection) {
    for (group in part.rows(apps.systemUi)) {
        if (!group.visible) continue
        val items = group.items.filterNot { Build.VERSION.SDK_INT < 37 && it.key.startsWith("systemui_aosp_charging_") }
        if (items.isEmpty()) continue
        section(group.title.takeIf { it != 0 })
        items.forEach(::uiItem)
    }
}

private fun SettingsAddonPage.uiValue(item: UiItem): Any? {
    val raw = apps.systemUi[item.key]
        ?: if (item.key == "systemui_network_speed_font_size_dp") apps.systemUi["systemui_network_speed_font_size_sp"] else null
    return raw?.takeIf(item::valid) ?: item.default
}

private fun SettingsAddonPage.uiItem(item: UiItem) {
    val store = app.appSettingsStore
    val title = item.text(this)
    val value = uiValue(item)
    val enabled = apps.connected && item.granted(apps.packages)
    val summary = if (!enabled) s(R.string.launcher_framework_unavailable) else item.summary.takeIf { it != 0 }?.let { s(it) }.orEmpty()
    when (item.kind) {
        UiKind.Link -> page(C.PAGE_SYSTEM_UI + item.key, title, item.summary.takeIf { it != 0 }?.let { s(it) }.orEmpty())
        UiKind.Toggle -> if (enabled && requiresWarning(item.key, value != true)) action(item.key, title, summary,
            s(if (item.key == HIDE_EMERGENCY) R.string.su_warning_hide else R.string.su_warning_touch)) {
            withContext(Dispatchers.Main.immediate) { store.changeUi(item, value != true) }
            null
        } else switch(item.key, title, value == true, summary, enabled) { store.changeUi(item, it) }
        UiKind.Choice -> choice(item.key, title, item.choices.map { s(it.second) },
            item.choices.indexOfFirst { it.first == value }.coerceAtLeast(0), summary, enabled) { store.changeUi(item, item.choices[it].first) }
        UiKind.Slider -> slider(item.key, title, value as Int, item.range, item.default as Int, item.unit, summary,
            step = item.step, divisor = item.divisor, enabled = enabled,
            format = item.defaultLabel.takeIf { it != 0 }?.let { label -> { number: Int ->
                if (number == item.default) s(label) else uiNumber(number, item.divisor) + item.unit
            } }) { store.changeUi(item, it) }
        UiKind.Reset -> action(item.key, title, summary, enabled = enabled) {
            withContext(Dispatchers.Main.immediate) { store.changeUi(item, null) }
            null
        }
        UiKind.Color -> color(item.key, title, (value as? Long)?.takeIf { it != 0L }?.toInt(), enabled) { next ->
            store.changeUi(item, next?.let { it.toLong() and 0xffffffffL })
        }
        UiKind.Text -> text(item.key, title, value as? String ?: "", summary, enabled) { next ->
            if (item.valid(next)) { store.changeUi(item, next); null } else s(R.string.launcher_sync_failed)
        }
        UiKind.Apps -> page(C.PAGE_SYSTEM_UI_APPS + item.key, title, (value as? Set<*>)?.size?.toString().orEmpty())
        // A stock list can't be dragged, so each place has its own choice and the two entries swap.
        UiKind.Order -> {
            val order = (value as String).split(item.separator)
            val labels = item.entries.map { s(it.second) }
            info(title, summary)
            for (place in order.indices) choice("${item.key}.$place", "${place + 1}", labels,
                item.entries.indexOfFirst { it.first == order[place] }, enabled = enabled) { index ->
                val next = order.toMutableList()
                val other = next.indexOf(item.entries[index].first)
                if (other >= 0) next[other] = next[place]
                next[place] = item.entries[index].first
                store.changeUi(item, next.joinToString(item.separator))
            }
        }
    }
}

internal fun uiNumber(value: Int, divisor: Int) =
    if (value % divisor == 0) (value / divisor).toString() else (value / divisor.toDouble()).toString()

internal suspend fun SettingsAddonPage.uiApps(item: UiItem) {
    val selected = (uiValue(item) as? Set<*>).orEmpty().filterIsInstance<String>().toSet()
    if (item.summary != 0) info(item.text(this), s(item.summary))
    appList(selected, apps.connected && item.granted(apps.packages)) { pkg, on ->
        app.appSettingsStore.changeUi(item, if (on) selected + pkg else selected - pkg)
    }
}

private suspend fun SettingsAddonPage.operator() {
    val store = app.appSettingsStore
    val config = apps.options.operator
    val editable = apps.editable(Option.OperatorIdentity)
    section(R.string.network_identity_group)
    // The app asks before turning it on. A stock switch can't wait for an answer, so the notice is in the summary.
    switch("operator", s(R.string.network_identity_title), config.enabled, when {
        !editable -> apps.unavailable(app, Option.OperatorIdentity).orEmpty()
        config.enabled -> s(R.string.network_identity_summary)
        else -> s(R.string.network_identity_summary) + "\n" + s(R.string.network_identity_notice)
    }, editable) { on -> store.changeOperator { it.copy(enabled = on) } }
    if (!config.enabled) return
    switch("operator-region", s(R.string.network_identity_preserve_call_region), config.preserveCallRegion,
        s(R.string.network_identity_preserve_call_region_summary), editable) { on -> store.changeOperator { it.copy(preserveCallRegion = on) } }
    val catalog = withContext(Dispatchers.IO) { operatorCatalog(app) }
    for (sim in 0..1) {
        val slot = config.slot(sim)
        switch("sim$sim", "SIM ${sim + 1}", slot.enabled,
            if (slot.enabled) "${slot.name} · ${slot.numeric}" else s(R.string.network_identity_original), editable) { on ->
            store.changeOperator { it.withSlot(sim, it.slot(sim).copy(enabled = on)) }
        }
        if (!slot.enabled) continue
        choice("sim$sim-region", s(R.string.network_identity_region), operatorRegions.map { it.uppercase(java.util.Locale.ROOT) },
            operatorRegions.indexOf(slot.region), enabled = editable) { index ->
            val region = operatorRegions[index]
            if (region != slot.region) catalog.firstOrNull { it.region == region && it.numeric in popularCarriers }
                ?.let { next -> store.changeOperator { it.withSlot(sim, next.applyTo(it.slot(sim))) } }
        }
        val choices = operatorChoices(catalog, slot, showAll = true)
        choice("sim$sim-operator", s(R.string.network_identity_operator), choices.map { it.display },
            choices.indexOfFirst { it.numeric == slot.numeric }, enabled = editable && choices.isNotEmpty()) { index ->
            store.changeOperator { it.withSlot(sim, choices[index].applyTo(it.slot(sim))) }
        }
    }
}

private suspend fun SettingsAddonPage.density() {
    val store = app.appSettingsStore
    val effective = app.resources.configuration.densityDpi
    val status = if (apps.editable(Option.Density)) withContext(Dispatchers.IO) { app.densityStatus() } else null
    val on = apps.options.on(Option.Density)
    section(R.string.display_density_title)
    switch(Option.Density.key, s(R.string.display_density_title), on, when {
        status == null -> apps.unavailable(app, Option.Density) ?: s(R.string.launcher_framework_unavailable)
        !status.success -> s(R.string.launcher_sync_failed)
        else -> "$effective dpi"
    }, status != null) { store.change(Option.Density, if (it) 1 else 0) }
    if (!on || status == null) return
    val range = minOf(160, effective, status.physical)..maxOf(960, effective, status.physical)
    // Restoring closes the session, which brings back the density from before the module.
    slider(Option.DensityValue.key, s(R.string.display_density_value), effective, range, 0, " dpi", preview = status.physical) {
        if (it == 0) store.change(Option.Density, 0) else store.change(Option.DensityValue, it)
    }
    switch(Option.DensityKeep.key, s(R.string.display_density_keep), apps.options.on(Option.DensityKeep)) {
        store.change(Option.DensityKeep, if (it) 1 else 0)
    }
}

internal suspend fun SettingsAddonPage.esimDiagnostics() {
    val snapshot = withContext(Dispatchers.IO) { EsimDiagnosticsStore.read(app) }
    for ((title, summary) in esimRows(app, snapshot, apps.options)) info(title, summary)
    val updated = snapshot?.capturedAtMillis?.takeIf { it > 0L }
        ?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(it)) }
        ?: s(R.string.feature_esim_diag_unknown)
    action("refresh", s(R.string.feature_esim_diagnostics_refresh_title), s(R.string.feature_esim_diagnostics_last_update, updated)) {
        withContext(Dispatchers.IO) {
            val asked = System.currentTimeMillis()
            if (EsimDiagnosticsStore.requestRefresh(app)) for (attempt in 0 until 16) {
                delay(if (attempt == 0) 300L else 750L)
                if ((EsimDiagnosticsStore.read(app)?.capturedAtMillis ?: 0L) >= asked) break
            }
        }
        null
    }
}

internal fun SettingsAddonPage.launcherMain() {
    page(C.PAGE_LAUNCHER_PAGES, s(R.string.desktop_category_pages))
    page(C.PAGE_LAUNCHER_LAYOUT, s(R.string.desktop_category_layout))
    page(C.PAGE_LAUNCHER_ICONS, s(R.string.desktop_category_icons))
    page(C.PAGE_LAUNCHER_RECENTS, s(R.string.feature_group_recent_tasks))
    if (FeatureAvailability.launcherMotion) page(C.PAGE_LAUNCHER_MOTION, s(R.string.launcher_ios_motion_title))
    page(C.PAGE_SERAPHIM_LAUNCHER, s(R.string.seraphim_launcher_title), s(R.string.seraphim_launcher_summary))
}

private fun SettingsAddonPage.toggle(title: Int, checked: Boolean, summary: Int? = null, enabled: Boolean = launcher.editable,
    change: (Boolean) -> Unit) = switch(app.resources.getResourceEntryName(title), s(title), checked,
    if (!launcher.editable) launcher.status.unavailable(app) ?: s(R.string.launcher_framework_unavailable) else summary?.let { s(it) }.orEmpty(), enabled, change = change)

private fun SettingsAddonPage.amount(title: Int, value: Int, range: IntRange, default: Int, unit: String = "", preview: Int = 16,
    enabled: Boolean = launcher.editable, format: ((Int) -> String)? = null, change: (Int) -> Unit) =
    slider("value-" + app.resources.getResourceEntryName(title), s(title), value, range, default, unit, preview = preview,
        enabled = enabled, format = format, change = change)

/** Read from the system with root on first use. Without root there is nothing to wait for. */
private suspend fun SettingsAddonPage.await(setting: RootSettingValue<*>) {
    setting.ensureLoaded()
    if (app.canUseRootSetting()) withTimeoutOrNull(600L) { setting.state.first { it.value != null } }
}

internal suspend fun SettingsAddonPage.launcherPages() {
    val left = app.rootSettings.left.also { await(it) }
    val current = left.state.value
    section(R.string.feature_group_minus_one)
    choice("left", s(R.string.event_page_tool_title), listOf(s(R.string.event_shelf_option), s(R.string.event_disable_option),
        s(R.string.event_default_option)), (current.value ?: LeftScreen.Default).ordinal, s(R.string.event_page_tool_summary),
        launcher.editable && current.editable) { left.set(LeftScreen.entries[it]) }
    section(R.string.launcher_group_pages)
    toggle(R.string.launcher_rightmost_categories, launcher.library, R.string.launcher_rightmost_categories_summary, change = controller::setLibrary)
}

internal suspend fun SettingsAddonPage.launcherLayout() {
    val config = launcher.layout
    val ready = launcher.editable
    fun update(edit: (LayoutSettings) -> LayoutSettings) = controller.updateLayout(edit)
    val unlock = app.rootSettings.layout.also { await(it) }
    val unlocked = unlock.state.value
    section(R.string.feature_group_layout)
    toggle(R.string.feature_launcher_layout_unlock_title, unlocked.value == true, R.string.feature_launcher_layout_unlock_summary,
        ready && unlocked.editable) { unlock.set(it) }
    flag(SeraphimKeys.HomeRotation, R.string.launcher_home_rotation, R.string.launcher_home_rotation_summary)
    toggle(R.string.launcher_custom_grid_title, config.grid.enabled) { on -> update { it.copy(grid = it.grid.copy(enabled = on)) } }
    if (config.grid.enabled) {
        amount(R.string.launcher_custom_grid_columns, config.grid.columns, 3..6, 4,
            format = { s(R.string.launcher_custom_grid_columns_value, it) }) { n -> update { it.copy(grid = it.grid.copy(columns = n)) } }
        amount(R.string.launcher_custom_grid_rows, config.grid.rows, 4..10, 7,
            format = { s(R.string.launcher_custom_grid_rows_value, it) }) { n -> update { it.copy(grid = it.grid.copy(rows = n)) } }
    }
    section(R.string.launcher_group_widgets)
    toggle(R.string.feature_launcher_hide_widget_labels_title, config.hideLabels,
        R.string.feature_launcher_hide_widget_labels_summary) { on -> update { it.copy(hideLabels = on) } }

    section(R.string.desktop_category_search)
    val providers = listOf(SearchProvider.China, SearchProvider.Google, SearchProvider.Off)
    choice("search", s(R.string.feature_launcher_taskbar_search_box_title), listOf(s(R.string.feature_launcher_search_bar_mode_china),
        s(R.string.feature_launcher_search_bar_mode_international), s(R.string.feature_launcher_search_bar_mode_off)),
        providers.indexOf(config.search), s(R.string.feature_launcher_taskbar_search_box_summary), ready) { index ->
        update { it.copy(search = providers[index]) }
    }
    if (config.search != SearchProvider.Off) {
        if (config.search == SearchProvider.China)
            amount(R.string.launcher_search_width_china, config.chinaWidth, 60..120, 100, "%") { n -> update { it.copy(chinaWidth = n) } }
        else amount(R.string.launcher_search_width_google, config.googleWidth, 60..120, 100, "%") { n -> update { it.copy(googleWidth = n) } }
        toggle(R.string.feature_launcher_search_compatibility_title, config.repair,
            R.string.feature_launcher_search_compatibility_summary) { on -> update { it.copy(repair = on) } }
    }
    section(R.string.launcher_group_page_indicator)
    choice("indicator", s(R.string.page_indicator_tap_title), listOf(s(R.string.page_indicator_tap_breeno),
        s(R.string.page_indicator_tap_google_search)), if (config.googleTap) 1 else 0, s(R.string.page_indicator_tap_summary), ready) { index ->
        update { it.copy(googleTap = index == 1) }
    }
    section(R.string.launcher_group_dock)
    toggle(R.string.launcher_dock, config.dock, R.string.launcher_dock_summary) { on -> update { it.copy(dock = on) } }
    if (config.dock) {
        toggle(R.string.launcher_dock_blur, config.dockBlur, R.string.launcher_dock_blur_summary) { on -> update { it.copy(dockBlur = on) } }
        choice("corners", s(R.string.launcher_dock_corners), listOf(s(R.string.custom_system_default),
            s(R.string.launcher_dock_follow_icon_radius), s(R.string.launcher_dock_custom_radius)), config.corners.ordinal, enabled = ready) { index ->
            update { it.copy(corners = DockCorners.entries[index]) }
        }
        if (config.corners == DockCorners.Custom)
            amount(R.string.launcher_dock_custom_radius, config.radius, 0..64, 24, " dp") { n -> update { it.copy(radius = n) } }
    }
    section(R.string.launcher_group_effects)
    toggle(R.string.launcher_force_blur_title, config.forceBlur) { on -> update { it.copy(forceBlur = on) } }
}

internal fun SettingsAddonPage.launcherIcons() {
    val icons = launcher.icons
    fun value(field: IconValue, title: Int, unit: String = "", format: ((Int) -> String)? = null) =
        amount(title, icons[field], field.bounds, field.default, unit, format = format) { n -> controller.updateIcons { it.with(field, n) } }
    for ((group, options) in iconOptionGroups()) {
        section(group)
        for ((option, title, summary) in options) {
            toggle(title, icons[option], summary.takeIf { it != 0 }) { on -> controller.updateIcons { it.with(option, on) } }
            if (icons[option]) when (option) {
                IconOption.Size -> value(IconValue.Adjustment, R.string.custom_icon_size) { "$it (${(desktopScale(it) * 100).roundToInt()}%)" }
                IconOption.LabelGap -> value(IconValue.Spacing, R.string.launcher_icon_label_spacing_offset, " dp")
                IconOption.Grid -> {
                    value(IconValue.Columns, R.string.custom_folder_columns)
                    value(IconValue.Rows, R.string.custom_folder_rows)
                }
                IconOption.FolderSize -> value(IconValue.FolderPercent, title, "%")
                IconOption.Indicator -> toggle(R.string.launcher_block_folder_indicator_touch, icons[IconOption.IndicatorTouch],
                    R.string.launcher_block_folder_indicator_touch_summary) { on -> controller.updateIcons { it.with(IconOption.IndicatorTouch, on) } }
                else -> Unit
            }
        }
        if (group == R.string.launcher_group_badges)
            flag(SeraphimKeys.AllNumberBadge, R.string.launcher_all_number_badge, R.string.launcher_all_number_badge_summary)
        if (group == R.string.launcher_group_folder)
            flag(SeraphimKeys.FreeFolder, R.string.launcher_free_folder, R.string.launcher_free_folder_summary)
        if (group == R.string.launcher_group_folder)
            flag(SeraphimKeys.FolderAdd, R.string.launcher_folder_add_apps, R.string.launcher_folder_add_apps_summary)
        if (group == R.string.launcher_group_folder) toggle(R.string.launcher_folder_dissolve, launcher.enabled,
            enabled = launcher.editable && launcher.supportsDissolve, change = controller::setEnabled)
    }
}

internal suspend fun SettingsAddonPage.launcherRecents() {
    val prefs = launcher.recent
    fun update(edit: (RecentSettings) -> RecentSettings) = controller.updateRecent(edit)
    section(R.string.launcher_group_app_management)
    page(C.PAGE_LAUNCHER_HIDDEN, s(R.string.hide_recent_apps_title), s(R.string.hide_recent_apps_summary))
    section(R.string.launcher_swipe_gesture_group)
    toggle(R.string.launcher_swipe_top_title, prefs.simplify, R.string.launcher_swipe_top_summary) { on -> update { it.copy(simplify = on) } }
    if (prefs.simplify) amount(R.string.launcher_float_trigger_width, prefs.width, 50..100, 100, "%") { n -> update { it.copy(width = n) } }
    section(R.string.launcher_group_recent_interaction)
    toggle(R.string.launcher_recent_memory, prefs.memory) { on -> update { it.copy(memory = on) } }
    toggle(R.string.launcher_disable_previous_task_auto_focus, prefs.disableAutoFocus) { on -> update { it.copy(disableAutoFocus = on) } }
    toggle(R.string.launcher_recent_icon_app_details, prefs.iconDetails) { on -> update { it.copy(iconDetails = on) } }
    toggle(R.string.launcher_old_clear_button, prefs.oldClear) { on -> update { it.copy(oldClear = on) } }
    toggle(R.string.launcher_hide_clear_button, prefs.hideClear) { on -> update { it.copy(hideClear = on) } }
    toggle(R.string.feature_recent_task_radius_title, prefs.radiusEnabled) { on -> update { it.copy(radiusEnabled = on) } }
    if (prefs.radiusEnabled) {
        val original = withContext(Dispatchers.IO) { launcherRadius(app) }
        amount(R.string.feature_recent_task_radius_label, prefs.radiusDp, 0..260, -1, " dp", preview = original ?: 16) { n ->
            update { it.copy(radiusDp = if (n == original) -1 else n) }
        }
    }
}

internal fun SettingsAddonPage.launcherMotion() {
    val prefs = launcher.motion
    fun flag(key: MotionSwitch, title: Int, summary: Int? = null) =
        toggle(title, prefs[key], summary) { on -> controller.updateMotion { it.with(key, on) } }
    fun percent(key: MotionAmount, title: Int) =
        amount(title, prefs[key], key.range, 100, "%") { n -> controller.updateMotion { it.with(key, n) } }
    flag(MotionSwitch.Enabled, R.string.launcher_ios_motion_enable, R.string.launcher_ios_motion_summary)
    if (!prefs.enabled) return
    flag(MotionSwitch.Wallpaper, R.string.launcher_ios_static_wallpaper, R.string.launcher_ios_static_wallpaper_summary)
    section(R.string.launcher_ios_shape_group)
    flag(MotionSwitch.Bend, R.string.launcher_ios_genie, R.string.launcher_ios_genie_summary)
    if (prefs[MotionSwitch.Bend]) {
        flag(MotionSwitch.Open, R.string.launcher_ios_opening_apps)
        flag(MotionSwitch.Close, R.string.launcher_ios_closing_apps)
        if (prefs[MotionSwitch.Open] || prefs[MotionSwitch.Close]) percent(MotionAmount.Bend, R.string.launcher_ios_bend)
    }
    flag(MotionSwitch.Corners, R.string.launcher_ios_droplet_corners, R.string.launcher_ios_droplet_corners_summary)
    flag(MotionSwitch.Widgets, R.string.launcher_ios_widgets, R.string.launcher_ios_widgets_summary)
    section(R.string.launcher_ios_motion_apps)
    percent(MotionAmount.Open, R.string.launcher_ios_open_speed)
    percent(MotionAmount.Close, R.string.launcher_ios_close_speed)
    flag(MotionSwitch.Bounce, R.string.launcher_ios_bounce, R.string.launcher_ios_bounce_summary)
    if (prefs[MotionSwitch.Bounce]) percent(MotionAmount.Bounce, R.string.launcher_ios_bounce_strength)
    section(R.string.launcher_ios_timing_group)
    percent(MotionAmount.Time, R.string.launcher_ios_slow_motion)
}

internal suspend fun SettingsAddonPage.launcherHidden() {
    val recent = launcher.recent
    toggle(R.string.hide_recent_apps_title, recent.hideApps, R.string.hide_recent_apps_summary) { on ->
        controller.updateRecent { it.copy(hideApps = on) }
    }
    appList(recent.packages, launcher.editable) { pkg, on ->
        controller.updateRecent { it.copy(packages = if (on) it.packages + pkg else it.packages - pkg) }
    }
}
