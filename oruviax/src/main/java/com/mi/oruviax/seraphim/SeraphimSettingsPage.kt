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
import com.mi.oruviax.seraphim.refresh.SettingsRefreshRateSelectionRules as Selection
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.OptionGroups
import com.mi.oruviax.ui.PageColumn
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.SmartTarget
import com.mi.oruviax.ui.UiKit
import com.mi.oruviax.ui.navigation.Page

/** Features of this fork inside the system Settings app. */
@Composable
internal fun SeraphimSettingsPage(kit: UiKit, open: (Page) -> Unit, back: () -> Unit) {
    val rows = rememberSeraphimRows(kit, Hosts.Settings)
    val context = LocalContext.current.applicationContext
    kit.Frame(stringResource(ONextBoxFeature.Settings.title), back, action = {}, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            Column(Modifier.testTag("featurePreview-${ONextBoxFeature.Settings.name}")) {
                kit.Group(stringResource(R.string.feature_group_screen_refresh_rate), listOf<Slot>({
                    rows.Switch(SeraphimKeys.RefreshUnlock, R.string.feature_settings_unlock_refresh_rate_title,
                        R.string.feature_settings_unlock_refresh_rate_summary) { context.changeRefreshRate(SeraphimKeys.RefreshUnlock, it) }
                }, {
                    rows.Switch(SeraphimKeys.Refresh165, R.string.feature_refresh_165_unlock_title,
                        R.string.feature_refresh_165_unlock_summary) { context.changeRefreshRate(SeraphimKeys.Refresh165, it) }
                }))
                OptionGroups(kit, ONextBoxFeature.Settings, open)
            }
        }
    }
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
    if (first != null) RootShell.run(buildString {
        append("settings --user 0 put secure ${Selection.CHOICE_KEY} ${first.choiceHertz}")
        first.mode?.let { append("; settings --user 0 put secure ${Selection.MODE_KEY} $it") }
    })
}

internal val seraphimSettingsSearchTargets: List<SmartTarget> = run {
    fun row(title: Int, summary: Int, aliases: String) =
        SmartTarget(ONextBoxFeature.Settings, title, Page.PreviewSettings, R.string.feature_group_screen_refresh_rate, summary, aliases, null)
    listOf(
        row(R.string.feature_settings_unlock_refresh_rate_title, R.string.feature_settings_unlock_refresh_rate_summary,
            "주사율|刷新率|refresh rate|144Hz|90Hz"),
        row(R.string.feature_refresh_165_unlock_title, R.string.feature_refresh_165_unlock_summary, "주사율|刷新率|refresh rate|1Hz|LTPO"),
    )
}
