package com.mi.oruviax.ui

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mi.oruviax.R
import com.mi.oruviax.scopes.DensityStatus
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.scopes.densityResultKey
import com.mi.oruviax.scopes.densityStatus
import com.mi.oruviax.scopes.densityUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun DensityControls(kit: UiKit, enabled: Boolean, problem: String?) {
    val context = LocalContext.current.applicationContext
    val store = context.appSettingsStore
    val state by store.state.collectAsStateWithLifecycle()
    val effective = LocalConfiguration.current.densityDpi
    var status by remember(context) { mutableStateOf<DensityStatus?>(null) }
    var revision by remember(context) { mutableIntStateOf(0) }
    DisposableEffect(context, enabled) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { revision++ }
        }
        val resolver = context.contentResolver
        val uri = Settings.Global.getUriFor(densityResultKey(context.densityUser()))
        if (enabled) resolver.registerContentObserver(uri, false, observer)
        onDispose { if (enabled) resolver.unregisterContentObserver(observer) }
    }
    LaunchedEffect(context, effective, enabled, revision) {
        status = if (enabled) withContext(Dispatchers.IO) { context.densityStatus() } else null
        if (status?.success == false) store.refresh()
    }
    val ready = enabled && status != null
    val active = state.options.on(Option.Density)
    val adjusting = active && ready
    val summary = when {
        !ready -> problem ?: stringResource(R.string.launcher_framework_unavailable)
        status?.success == false -> stringResource(R.string.launcher_sync_failed)
        else -> "$effective dpi"
    }
    kit.Group(stringResource(R.string.display_density_title), listOf<Slot>({
        kit.ExpandableRow(active, header = {
            kit.FeatureSwitch(R.string.display_density_title, active, summary, ready) {
                store.change(Option.Density, if (it) 1 else 0)
            }
        }, body = {
            kit.JoinedRows(listOf<Slot>({
                val physical = status?.physical ?: effective
                val range = minOf(160, effective, physical)..maxOf(960, effective, physical)
                // Entering the editor shows the current override, including one set outside OruviaX.
                LauncherSlider(kit, R.string.display_density_value, effective, range,
                    default = 0, enabled = adjusting, suffix = " dpi") {
                    // The original reset action closes the session, restoring the pre-module value.
                    if (it == 0) store.change(Option.Density, 0) else store.change(Option.DensityValue, it)
                }
            }, {
                kit.FeatureSwitch(R.string.display_density_keep, state.options.on(Option.DensityKeep),
                    enabled = adjusting) { store.change(Option.DensityKeep, if (it) 1 else 0) }
            }))
        })
    }))
}
