package com.mi.oruviax.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.mi.couiopen17.CouiOpen17SettingsSlider
import com.mi.oruviax.R
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.recents.RecentSettings
import com.mi.oruviax.launcher.recents.TASK_RADIUS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun RecentTaskSettings(
    kit: UiKit, prefs: RecentSettings, ready: Boolean,
    update: UpdateRecent, openApps: () -> Unit,
) {
    val context = LocalContext.current
    val original by produceState<Int?>(null, context) {
        value = withContext(Dispatchers.IO) { launcherRadius(context) }
    }
    fun toggle(title: Int, checked: Boolean, change: RecentSettings.(Boolean) -> RecentSettings): Slot = {
        kit.FeatureSwitch(title, checked, enabled = ready) { next ->
            if (ready && next != checked) update { it.change(next) }
        }
    }
    kit.Group(stringResource(R.string.launcher_group_app_management), listOf<Slot>({
        kit.Item(stringResource(R.string.hide_recent_apps_title),
            summary = stringResource(R.string.hide_recent_apps_summary),
            onClick = openApps, trailing = { kit.Chevron() })
    }))
    kit.Group(stringResource(R.string.launcher_swipe_gesture_group), listOf<Slot>({
        kit.SwitchWithSlider(
            title = R.string.launcher_swipe_top_title, checked = prefs.simplify,
            summary = stringResource(R.string.launcher_swipe_top_summary), enabled = ready,
            change = { next -> if (ready) update { it.copy(simplify = next) } },
        ) {
            LauncherSlider(kit, R.string.launcher_float_trigger_width, prefs.width, 50..100,
                default = 100, enabled = ready, suffix = "%") { width ->
                update { it.copy(width = width) }
            }
        }
    }))
    kit.Group(stringResource(R.string.launcher_group_recent_interaction), listOf<Slot>(
        toggle(R.string.launcher_recent_memory, prefs.memory) { copy(memory = it) },
        toggle(R.string.launcher_disable_previous_task_auto_focus, prefs.disableAutoFocus) { copy(disableAutoFocus = it) },
        toggle(R.string.launcher_recent_icon_app_details, prefs.iconDetails) { copy(iconDetails = it) },
        toggle(R.string.launcher_old_clear_button, prefs.oldClear) { copy(oldClear = it) },
        toggle(R.string.launcher_hide_clear_button, prefs.hideClear) { copy(hideClear = it) },
        {
            kit.SwitchWithSlider(
                title = R.string.feature_recent_task_radius_title, checked = prefs.radiusEnabled,
                enabled = ready, change = { next -> if (ready) update { it.copy(radiusEnabled = next) } },
            ) {
                LauncherSlider(kit, R.string.feature_recent_task_radius_label, prefs.radiusDp, 0..260,
                    default = -1, systemValue = original, enabled = ready, suffix = " dp") { radius ->
                    update { it.copy(radiusDp = radius) }
                }
            }
        },
    ))
}

internal fun launcherRadius(context: Context): Int? = runCatching {
    val res = context.packageManager.getResourcesForApplication(LAUNCHER_PACKAGE)
    val id = res.getIdentifier(TASK_RADIUS, "dimen", LAUNCHER_PACKAGE)
    (res.getDimension(id) / res.displayMetrics.density).roundToInt().takeIf { it in 0..260 }
}.getOrNull()

// Edit locally throughout a drag. Only the release or explicit reset reaches the service.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LauncherSlider(
    kit: UiKit, label: Int, saved: Int, range: IntRange, default: Int,
    systemValue: Int? = null, enabled: Boolean, suffix: String, format: ((Int) -> String)? = null,
    defaultPreview: Int = 16,
    formattedTitle: String? = null,
    searchAnchor: Int = label,
    commit: (Int) -> Unit,
) {
    var draft by remember(saved, enabled) { mutableIntStateOf(saved) }
    val resolved = if (draft !in range) systemValue else draft
    val value = (resolved ?: defaultPreview.coerceIn(range)).toFloat()
    val display = resolved?.let { format?.invoke(it) ?: it.toString() + suffix }
        ?: stringResource(R.string.feature_slider_current_default)
    val bounds = range.first.toFloat()..range.last.toFloat()
    val steps = range.last - range.first - 1
    val change: (Float) -> Unit = {
        val next = it.roundToInt().coerceIn(range)
        draft = if (next == systemValue) default else next
    }
    val finish: () -> Unit = { if (enabled && draft != saved) commit(draft) }
    val reset = if (default !in range) R.string.feature_slider_reset else R.string.season_restore
    val title = formattedTitle ?: stringResource(label)
    SearchAnchor(searchAnchor) {
        val resetTitle = if (title.isEmpty()) stringResource(label) else title
        kit.SliderRow(title, display, enabled, "${stringResource(reset)} · $resetTitle", isDefault = draft == default, reset = {
            if (enabled) {
                draft = default
                finish()
            }
        }) {
            val modifier = Modifier.fillMaxWidth().testTag(when (label) {
                R.string.feature_recent_task_radius_label -> "recentRadius"
                R.string.launcher_float_trigger_width -> "recentFloatWidth"
                else -> "launcherSlider-$label"
            })
            if (LocalAppearance.current.style.isCoui) {
                CouiOpen17SettingsSlider(value, change, modifier, enabled, bounds, steps, finish)
            } else {
                val span = range.last - range.first
                val fraction = (value - range.first) / span
                val state = rememberSliderState(fraction, steps = steps)
                state.value = fraction
                Slider(state = state, onValueChange = { change(it * span + range.first) },
                    modifier = modifier, enabled = enabled,
                    onValueChangeFinished = finish,
                    track = { SliderDefaults.Track(sliderState = it, enabled = enabled, drawTick = { _, _ -> }) })
            }
        }
    }
}
