package com.mi.oruviax.seraphim

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.mi.oruviax.R
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.seraphim.refresh.SettingsRefreshRateSelectionRules as Selection
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.PageColumn
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.SmartTarget
import com.mi.oruviax.ui.UiKit
import com.mi.oruviax.ui.navigation.Page

/** The refresh rate menu, in the place upstream gives it. */
@Composable
internal fun SeraphimRefreshUnlock(kit: UiKit) {
    val context = LocalContext.current.applicationContext
    rememberSeraphimRows(kit, Hosts.Settings).Switch(SeraphimKeys.RefreshUnlock, R.string.feature_settings_unlock_refresh_rate_title,
        R.string.feature_settings_unlock_refresh_rate_summary) { context.changeRefreshRate(SeraphimKeys.RefreshUnlock, it) }
}

/** What upstream does not have, below its Settings categories. */
@Composable
internal fun SeraphimRefreshRows(kit: UiKit) {
    val rows = rememberSeraphimRows(kit, Hosts.Settings)
    val context = LocalContext.current.applicationContext
    kit.Group(stringResource(R.string.feature_group_screen_refresh_rate), listOf<Slot>({
        rows.Switch(SeraphimKeys.Refresh165, R.string.feature_refresh_165_unlock_title,
            R.string.feature_refresh_165_unlock_summary) { context.changeRefreshRate(SeraphimKeys.Refresh165, it) }
    }))
}

/** Upstream's fixed rate never drops, which is what the 165 Hz switch is for. Only one of them stays on. */
internal fun Context.changeFixedRefresh(on: Boolean) {
    if (on && seraphimStore.state.value[SeraphimKeys.Refresh165]) changeRefreshRate(SeraphimKeys.Refresh165, false)
    appSettingsStore.change(Option.FixedRefresh, if (on) 1 else 0)
}

/** 165 Hz needs the menu unlock, so the two change together. */
internal fun refreshRateChanges(key: SeraphimFlag, on: Boolean): Map<String, Any?> = when {
    key == SeraphimKeys.Refresh165 && on -> mapOf(SeraphimKeys.RefreshUnlock.key to true, key.key to true)
    key == SeraphimKeys.RefreshUnlock && !on -> mapOf(key.key to false, SeraphimKeys.Refresh165.key to false)
    else -> mapOf(key.key to on)
}

/**
 * Unlocking the menu must not by itself switch the phone to the extreme rate, which a value left from
 * an earlier choice would do. Later choices are made only in the system's own menu.
 */
internal fun Context.changeRefreshRate(key: SeraphimFlag, on: Boolean) {
    val store = seraphimStore
    val state = store.state.value
    if (!state.connected) return
    val changes = refreshRateChanges(key, on)
    val first = runCatching {
        Selection.initializeOnEnable(
            wasEnabled = state[SeraphimKeys.RefreshUnlock], enabled = changes[SeraphimKeys.RefreshUnlock.key] == true,
            currentMode = Settings.Secure.getInt(contentResolver, Selection.MODE_KEY, -1),
            currentChoice = Settings.Secure.getInt(contentResolver, Selection.CHOICE_KEY, -1),
        )
    }.getOrNull()
    store.put(changes)
    if (key == SeraphimKeys.Refresh165 && on) appSettingsStore.change(Option.FixedRefresh, 0)
    if (first != null) RootShell.run(buildString {
        append("settings --user 0 put secure ${Selection.CHOICE_KEY} ${first.choiceHertz}")
        first.mode?.let { append("; settings --user 0 put secure ${Selection.MODE_KEY} $it") }
    })
}

internal val seraphimSettingsSearchTargets: List<SmartTarget> = run {
    fun row(title: Int, summary: Int, aliases: String) =
        SmartTarget(ONextBoxFeature.Settings, title, Page.PreviewSettings, R.string.feature_group_screen_refresh_rate, summary, aliases, null)
    listOf(
        row(R.string.feature_refresh_165_unlock_title, R.string.feature_refresh_165_unlock_summary, "주사율|刷新率|refresh rate|1Hz|LTPO"),
    )
}
