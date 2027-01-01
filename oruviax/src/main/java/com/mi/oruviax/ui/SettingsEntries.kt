package com.mi.oruviax.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mi.oruviax.R
import com.mi.oruviax.launcher.RootSettingValue
import com.mi.oruviax.launcher.RootSettings
import com.mi.oruviax.launcher.SystemValue
import com.mi.oruviax.launcher.rootSettings
import com.mi.oruviax.scopes.AppSettingsState
import com.mi.oruviax.scopes.AppSettingsStore
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.realmeDependencyAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun RealmeAppEntry(kit: UiKit, row: Setting, state: AppSettingsState, store: AppSettingsStore, message: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var available by remember(row.key) { mutableStateOf<Boolean?>(null) }
    LifecycleResumeEffect(context, row.key) {
        val job = scope.launch {
            available = withContext(Dispatchers.IO) {
                runCatching { realmeDependencyAvailable(context, row.key) }.getOrDefault(false)
            }
        }
        onPauseOrDispose { job.cancel() }
    }
    val checked = state.options.on(row.key)
    val dependency = if (row.key == Option.SleepCapsule) R.string.settings_realme_sleep_dependency
        else R.string.settings_realme_heart_dependency
    val summary = message ?: stringResource(dependency) +
        if (available == false) "\n" + stringResource(R.string.settings_realme_dependency_unavailable) else ""
    kit.FeatureSwitch(row.title, checked, summary, state.editable(row.key) && (checked || available == true)) {
        store.change(row.key, if (it) 1 else 0)
    }
}

internal val LocalRootSettings = staticCompositionLocalOf<RootSettings?> { null }

@Composable
internal fun rootControls() = LocalRootSettings.current ?: LocalContext.current.rootSettings

@Composable
internal fun <T : Any> RootSettingValue<T>.observeSetting(): SystemValue<T> {
    // Retry an unsuccessful prefetch without re-reading confirmed settings on each page.
    LaunchedEffect(this) { ensureLoaded() }
    return state.collectAsStateWithLifecycle().value
}

@Composable
internal fun MonitorEntry(kit: UiKit) {
    val setting = rootControls().monitor
    val current = setting.observeSetting()
    kit.FeatureSwitch(R.string.feature_permission_monitor_title, current.value == true,
        stringResource(R.string.feature_permission_monitor_summary), current.editable, setting::set)
}
