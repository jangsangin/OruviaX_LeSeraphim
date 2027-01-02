package com.mi.oruviax.ui.systemui

import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mi.oruviax.R
import com.mi.oruviax.scopes.AppSettingsState
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.seraphim.SeraphimControlCentreRows
import com.mi.oruviax.seraphim.SeraphimSystemUiRows
import com.mi.oruviax.systemui.MonetSettings
import com.mi.oruviax.ui.*
import com.mi.oruviax.ui.navigation.Page
import kotlinx.coroutines.delay

private data class Warning(val item: UiItem, val desired: Boolean)

@Composable
internal fun SystemUiPage(kit: UiKit, page: Page, open: (Page) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val store = context.appSettingsStore
    val state by store.state.collectAsStateWithLifecycle()
    val baseline = remember(store) { store.state.value.failures }
    LaunchedEffect(store) { if (!state.loaded) store.refresh() }
    LaunchedEffect(state.failures) {
        if (state.failures > baseline) Toast.makeText(context, R.string.launcher_sync_failed, Toast.LENGTH_SHORT).show()
    }

    SystemUiContent(kit, page, open, back, state, store::changeUi)
}

@Composable
internal fun SystemUiContent(
    kit: UiKit, page: Page, open: (Page) -> Unit, back: () -> Unit, state: AppSettingsState,
    commit: (UiItem, Any?) -> Unit,
) {
    val context = LocalContext.current
    val id = if (page == Page.PreviewSystemUi) ROOT else page.name.removePrefix("Su")
    val section = UiCatalog.sections.getValue(id)
    val groups = remember(section, state.systemUi) { section.rows(state.systemUi) }
    val metrics by produceState(emptyMap<String, Int>(), id, LocalConfiguration.current) {
        if (id == "NavigationBar") value = navigationHandleDefaults(context)
    }
    var editing by remember { mutableStateOf<UiItem?>(null) }
    var warning by remember { mutableStateOf<Warning?>(null) }
    fun change(item: UiItem, desired: Any?) {
        if (requiresWarning(item.key, desired)) warning = Warning(item, desired as Boolean)
        else commit(item, desired)
    }

    kit.Frame(stringResource(section.title), back, action = {
        ScopeRestartAction(kit, RestartTarget.SystemUi, RestartTarget.SystemUi.available(state))
    }, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            Column(Modifier.testTag(if (id == ROOT) "featurePreview-SystemUi" else "systemUi-$id")) {
                for (group in groups) {
                    val rows = group.rows.filter { it.item.supportsSdk(Build.VERSION.SDK_INT) }
                    if (rows.isEmpty()) continue
                    key(group.title, rows.first().item.key) {
                        val card: Slot = {
                            val title = group.title.takeIf { it != 0 }?.let { stringResource(it) }
                            kit.Group(title, rows.slots(kit, group.visible) { item, active ->
                                RowContent(kit, item, state, metrics[item.key], active,
                                    navigate = { if (active) open(Page.valueOf("Su" + item.key)) },
                                    edit = { if (active) editing = item },
                                    save = { if (active) change(item, it) })
                            })
                        }
                        if (group.conditional) ExpandableBody(group.visible, card) else card()
                    }
                }
                if (id == ROOT) SeraphimSystemUiRows(kit, open)
                if (id == "ControlCenter") SeraphimControlCentreRows(kit)
            }
        }
    }
    EmergencyWarning(kit, warning, dismiss = { warning = null }) { pending ->
        warning = null
        if (state.connected && pending.item.granted(state.packages) &&
            (pending.item.key != KEEP_TOUCH || state.systemUi[HIDE_EMERGENCY] == true)) {
            commit(pending.item, pending.desired)
        }
    }
    editing?.let { item ->
        UiEditor(item, state.systemUi[item.key], close = { editing = null }) { value ->
            editing = null
            change(item, value)
        }
    }
}

// Keep separators, card corners and the expanding height under the same kit's control.
// The row following a switch keeps its slot even when several nested settings change.
private fun List<UiRow>.slots(
    kit: UiKit, active: Boolean, render: @Composable (UiItem, Boolean) -> Unit,
): List<Slot> = map { row ->
    {
        key(row.item.key) {
            val header: Slot = {
                if (row.item.kind == UiKind.Slider) render(row.item, active)
                else SearchAnchor(row.item.searchAnchor) { render(row.item, active) }
            }
            when {
                row.children.isEmpty() -> header()
                row.alternate.isEmpty() -> kit.ExpandableRow(row.expanded, header, body = {
                    kit.JoinedRows(row.children.slots(kit, active && row.expanded, render))
                })
                else -> kit.ExpandableRow(true, header, body = {
                    AnimatedContent(
                        targetState = row.expanded, contentAlignment = Alignment.TopStart,
                        transitionSpec = {
                            (fadeIn(tween(160, delayMillis = 80)) togetherWith fadeOut(tween(100)))
                                .using(SizeTransform { _, _ -> tween(260) })
                        }, label = "SystemUI dependent options",
                    ) { current ->
                        val options = if (current) row.children else row.alternate
                        kit.JoinedRows(options.slots(kit, active && current == row.expanded, render))
                    }
                })
            }
        }
    }
}

@Composable
private fun RowContent(kit: UiKit, item: UiItem, state: AppSettingsState, native: Int?,
                       active: Boolean,
                       navigate: () -> Unit, edit: () -> Unit, save: (Any?) -> Unit) {
    val key = item.key
    val raw = state.systemUi[key] ?: if (key == "systemui_network_speed_font_size_dp")
        state.systemUi["systemui_network_speed_font_size_sp"] else null
    val value = raw?.takeIf(item::valid) ?: item.default
    val available = item.kind == UiKind.Link || state.connected && item.granted(state.packages)
    val enabled = active && available
    val summary = if (state.loaded && !available) stringResource(R.string.launcher_framework_unavailable)
        else item.summary.takeIf { it != 0 }?.let { stringResource(it) }
    val title = if (item.titleArg != null) stringResource(item.title, item.titleArg) else stringResource(item.title)
    val tag = Modifier.testTag("systemUiItem-$key")
    if (key == MonetSettings.SEED) {
        MonetSeedPicker(kit, tag, title, state.systemUi, enabled, edit, save)
        return
    }
    when (item.kind) {
        UiKind.Link -> kit.Item(title, tag, summary = summary, enabled = enabled, onClick = navigate, trailing = { kit.Chevron() })
        UiKind.Toggle -> kit.SwitchItem(title, value == true, summary, enabled, save)
        UiKind.Choice -> kit.Dropdown(title, item.choices.map { stringResource(it.second) },
            item.choices.indexOfFirst { it.first == value }.coerceAtLeast(0), enabled, summary = summary) {
            save(item.choices[it].first)
        }
        UiKind.Slider -> {
            val step = item.step
            val range = item.range.first / step..item.range.last / step
            val defaultLabel = item.defaultLabel.takeIf { it != 0 }?.let { stringResource(it) }
            val default = item.default as Int
            LauncherSlider(kit, item.title, (value as Int) / step, range, default / step,
                systemValue = native?.coerceIn(item.range), enabled = enabled, suffix = item.unit,
                formattedTitle = title, searchAnchor = item.searchAnchor, format = { tick ->
                    val actual = tick * step
                    if (actual == default && defaultLabel != null) defaultLabel
                    else {
                        val number = if (actual % item.divisor == 0) (actual / item.divisor).toString()
                            else (actual / item.divisor.toDouble()).toString()
                        number + item.unit
                    }
                }) { save(it * step) }
        }
        UiKind.Reset -> kit.Item(title, tag, summary = summary, enabled = enabled, onClick = { save(null) })
        else -> {
            val detail = if (!enabled) summary else when (item.kind) {
                UiKind.Text -> (value as? String)?.takeIf { it.isNotEmpty() } ?: summary
                UiKind.Color -> (value as? Long)?.takeIf { it != 0L }?.let { "#%08X".format(it and 0xffffffffL) }
                    ?: stringResource(R.string.su_custom_system_default)
                UiKind.Apps -> (value as? Set<*>)?.size?.toString()
                else -> summary
            }
            kit.Item(title, tag, summary = detail, enabled = enabled, onClick = edit, trailing = { kit.Chevron() })
        }
    }
}

@Composable
private fun EmergencyWarning(kit: UiKit, warning: Warning?, dismiss: () -> Unit, confirm: (Warning) -> Unit) {
    val deadline = remember(warning) { SystemClock.elapsedRealtime() + 5000L }
    var remaining by remember(warning) { mutableIntStateOf(5) }
    LaunchedEffect(warning) {
        if (warning != null) while (remaining > 0) {
            delay(1000)
            remaining = ((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0) + 999).div(1000).toInt()
        }
    }
    kit.Dialog(warning?.let {
        val label = stringResource(R.string.su_warning_confirm)
        DialogSpec(
            title = stringResource(R.string.su_warning_title),
            summary = stringResource(if (it.item.key == HIDE_EMERGENCY) R.string.su_warning_hide else R.string.su_warning_touch),
            cancel = stringResource(R.string.cancel),
            accept = if (remaining > 0) "$label (${remaining}s)" else label,
            acceptEnabled = remaining == 0,
            destructive = true,
            dismiss = dismiss,
            confirm = { if (remaining == 0 && SystemClock.elapsedRealtime() >= deadline) confirm(it) },
        )
    })
}
