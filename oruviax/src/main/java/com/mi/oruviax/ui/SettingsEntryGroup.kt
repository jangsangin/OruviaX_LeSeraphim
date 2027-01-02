package com.mi.oruviax.ui

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mi.oruviax.R
import com.mi.oruviax.moduleIconHidden
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.scopes.unavailable
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.rememberSeraphimRows
import com.mi.oruviax.setModuleIconHidden
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SettingsEntryGroup(kit: UiKit) {
    val context = LocalContext.current
    val store = context.appSettingsStore
    val state by store.state.collectAsStateWithLifecycle()
    var failures by remember(store) { mutableIntStateOf(store.state.value.failures) }
    LaunchedEffect(store) { if (!state.loaded) store.refresh() }
    LaunchedEffect(state.failures) {
        if (state.failures > failures) {
            Toast.makeText(context, R.string.setting_settings_home_entry_save_failed, Toast.LENGTH_SHORT).show()
        }
        failures = state.failures
    }

    val position = state.options[Option.SettingsPosition]
    val editable = state.editable(Option.SettingsPosition)
    val unavailable = if (state.loaded && !editable) state.unavailable(context, Option.SettingsPosition) else null
    // Keep state and the resume observer above the interchangeable group rows. A read
    // must never disable the switch or reset it to an unchecked placeholder.
    val app = context.applicationContext
    val icon = remember(app) { ModuleIconState(app.moduleIconHidden()) }
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { icon.refresh { app.moduleIconHidden(it) } }
    kit.Group(stringResource(R.string.settings_section_system_entry), listOf<Slot>({
        kit.ExpandableRow(position != 0, modifier = Modifier.testTag("settingsEntry"), header = {
            kit.Dropdown(
                title = stringResource(R.string.setting_settings_home_entry),
                items = listOf(
                    stringResource(R.string.setting_settings_home_entry_disabled),
                    stringResource(R.string.setting_settings_home_entry_top),
                    stringResource(R.string.setting_settings_home_entry_middle),
                    stringResource(R.string.setting_settings_home_entry_bottom),
                ),
                selected = position,
                enabled = editable,
                summary = unavailable ?: stringResource(R.string.setting_settings_home_entry_summary),
            ) { store.change(Option.SettingsPosition, it) }
        }, body = {
            val rows = rememberSeraphimRows(kit, Hosts.Settings)
            kit.JoinedRows(listOf<Slot>({ kit.Dropdown(
                title = stringResource(R.string.setting_settings_home_entry_style),
                items = listOf(
                    stringResource(R.string.setting_settings_home_entry_style_system),
                    stringResource(R.string.setting_settings_home_entry_style_app),
                ),
                selected = state.options[Option.SettingsIcon],
                enabled = position != 0 && state.editable(Option.SettingsIcon),
                summary = unavailable,
            ) { index ->
                if (store.state.value.options[Option.SettingsPosition] != 0) {
                    store.change(Option.SettingsIcon, index)
                }
            } }, { rows.Switch(SeraphimKeys.SettingsAddon, R.string.setting_settings_home_entry_addon,
                R.string.setting_settings_home_entry_addon_summary) }))
        })
    }, {
        kit.SwitchItem(stringResource(R.string.setting_hide_module_icon), icon.hidden) { requested ->
            scope.launch {
                val saved = icon.change(requested) {
                    withContext(Dispatchers.IO) { app.setModuleIconHidden(requested) }
                }
                if (!saved) Toast.makeText(app, R.string.setting_hide_module_icon_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }))
}

internal class ModuleIconState(initial: Boolean) {
    var hidden by mutableStateOf(initial)
        private set
    private var saving = false

    fun refresh(read: (Boolean) -> Boolean) {
        if (!saving) hidden = read(hidden)
    }

    suspend fun change(requested: Boolean, write: suspend () -> Boolean): Boolean {
        if (saving || requested == hidden) return true
        saving = true
        return try {
            write().also { if (it) hidden = requested }
        } finally {
            saving = false
        }
    }
}
