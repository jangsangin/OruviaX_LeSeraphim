package com.mi.oruviax.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mi.oruviax.R
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.SideKeyAction
import com.mi.oruviax.scopes.SideKeyConfig
import com.mi.oruviax.scopes.SideKeyGesture
import com.mi.oruviax.scopes.SideKeyRules
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.scopes.unavailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

internal object SideKeyActionCatalog {
    val all = listOf(
        SideKeyAction.Stock to R.string.side_key_stock,
        SideKeyAction.None to R.string.side_key_none,
        SideKeyAction.WeChatScan to R.string.side_key_wechat_scan,
        SideKeyAction.WeChatPay to R.string.side_key_wechat_pay,
        SideKeyAction.AlipayScan to R.string.side_key_alipay_scan,
        SideKeyAction.AlipayPay to R.string.side_key_alipay_pay,
        SideKeyAction.AlipayTransit to R.string.side_key_alipay_transit,
        SideKeyAction.Flashlight to R.string.side_key_flashlight,
        SideKeyAction.MediaPlayPause to R.string.side_key_media_play_pause,
        SideKeyAction.MediaPrevious to R.string.side_key_media_previous,
        SideKeyAction.MediaNext to R.string.side_key_media_next,
        SideKeyAction.Notifications to R.string.side_key_notifications,
        SideKeyAction.ControlCenter to R.string.side_key_control_center,
        SideKeyAction.Screenshot to R.string.side_key_screenshot,
        SideKeyAction.LockScreen to R.string.side_key_lock_screen,
        SideKeyAction.DoNotDisturb to R.string.side_key_do_not_disturb,
        SideKeyAction.App to R.string.side_key_app,
    )

    fun forGesture(gesture: SideKeyGesture) = all.filterNot {
        gesture == SideKeyGesture.Double && it.first == SideKeyAction.Stock
    }
}

private data class LaunchableApp(val packageName: String, val label: String)

@Composable
internal fun SideKeyPage(kit: UiKit, back: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val store = context.appSettingsStore
    val state by store.state.collectAsStateWithLifecycle()
    val baseline = remember(store) { store.state.value.failures }
    LaunchedEffect(store) { if (!state.loaded) store.refresh() }
    LaunchedEffect(state.failures) {
        if (state.failures > baseline) Toast.makeText(context, R.string.side_key_save_failed, Toast.LENGTH_SHORT).show()
    }

    val apps by produceState(emptyList<LaunchableApp>(), context, locale) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val manager = context.packageManager
                val collator = Collator.getInstance(locale)
                manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                    .filter { it.activityInfo.enabled && it.activityInfo.exported }
                    .map { LaunchableApp(it.activityInfo.packageName, it.loadLabel(manager).toString()) }
                    .distinctBy { it.packageName }
                    .sortedWith { a, b ->
                        collator.compare(a.label, b.label).takeIf { it != 0 } ?: a.packageName.compareTo(b.packageName)
                    }
            }.getOrDefault(emptyList())
        }
    }

    val config = state.options.sideKey
    val available = state.editable(Option.SideKey)
    fun update(transform: (SideKeyConfig) -> SideKeyConfig) = store.changeSideKey(transform(store.state.value.options.sideKey))

    kit.Frame(stringResource(R.string.side_key_title), back, action = {}, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            kit.Group(null, listOf<Slot>({
                kit.FeatureSwitch(
                    R.string.side_key_enable,
                    config.enabled,
                    if (!state.loaded || available) stringResource(R.string.side_key_enable_summary)
                    else state.unavailable(context, Option.SideKey),
                    available,
                ) { checked -> update { it.copy(enabled = checked) } }
            }))

            val gestureRows = SideKeyGesture.entries.map<SideKeyGesture, Slot> { gesture ->
                {
                    val binding = config.binding(gesture)
                    val choices = remember(gesture) { SideKeyActionCatalog.forGesture(gesture) }
                    val choiceLabels = choices.map { stringResource(it.second) }
                    val selectedAction = choices.indexOfFirst { it.first == binding.action }.coerceAtLeast(0)
                    val titleRes = when (gesture) {
                        SideKeyGesture.Single -> R.string.side_key_single
                        SideKeyGesture.Double -> R.string.side_key_double
                        SideKeyGesture.Long -> R.string.side_key_long
                    }
                    val hasApp = binding.action == SideKeyAction.App
                    val installed = remember(apps, binding.packageName) {
                        if (binding.packageName.isNotEmpty() && apps.none { it.packageName == binding.packageName }) {
                            listOf(LaunchableApp(binding.packageName, binding.packageName)) + apps
                        } else {
                            apps
                        }
                    }
                    val duplicateLabels = remember(installed) {
                        installed.groupingBy { it.label }.eachCount().filterValues { it > 1 }.keys
                    }
                    val noneLabel = stringResource(R.string.side_key_none)
                    val appLabels = remember(installed, duplicateLabels, noneLabel) {
                        listOf(noneLabel) + installed.map { app ->
                            if (app.label in duplicateLabels) "${app.label} (${app.packageName})" else app.label
                        }
                    }
                    val selectedAppIndex = if (binding.packageName.isEmpty()) 0 else {
                        (installed.indexOfFirst { it.packageName == binding.packageName } + 1).coerceAtLeast(0)
                    }
                    kit.ExpandableRow(
                        expanded = hasApp,
                        header = {
                            kit.Dropdown(
                                title = stringResource(titleRes),
                                items = choiceLabels,
                                selected = selectedAction,
                                enabled = available,
                            ) { index ->
                                choices.getOrNull(index)?.first?.let { action ->
                                    update { it.withBinding(gesture, binding.copy(action = action)) }
                                }
                            }
                        },
                        body = {
                            kit.Dropdown(
                                title = stringResource(R.string.side_key_select_app),
                                items = appLabels,
                                selected = selectedAppIndex,
                                enabled = available && hasApp,
                                summary = binding.packageName.takeIf { it.isNotEmpty() },
                            ) { index ->
                                val pkg = if (index <= 0) "" else installed.getOrNull(index - 1)?.packageName.orEmpty()
                                update { it.withBinding(gesture, binding.copy(packageName = pkg)) }
                            }
                        },
                    )
                }
            }
            kit.Group(stringResource(R.string.side_key_bindings), gestureRows)

            val longLabels = SideKeyRules.longIntervals.map { stringResource(R.string.side_key_milliseconds, it) }
            val doubleLabels = SideKeyRules.doubleIntervals.map { stringResource(R.string.side_key_milliseconds, it) }
            kit.Group(stringResource(R.string.side_key_timing), listOf<Slot>(
                {
                    kit.Dropdown(
                        title = stringResource(R.string.side_key_long_threshold),
                        items = longLabels,
                        selected = SideKeyRules.longIntervals.indexOf(config.longMillis.toInt()).coerceAtLeast(0),
                        enabled = available,
                    ) { index ->
                        SideKeyRules.longIntervals.getOrNull(index)?.let { millis ->
                            update { it.copy(longMillis = millis.toLong()) }
                        }
                    }
                },
                {
                    kit.Dropdown(
                        title = stringResource(R.string.side_key_double_interval),
                        items = doubleLabels,
                        selected = SideKeyRules.doubleIntervals.indexOf(config.doubleMillis.toInt()).coerceAtLeast(0),
                        enabled = available && config.double.action != SideKeyAction.None,
                        summary = stringResource(R.string.side_key_double_summary),
                    ) { index ->
                        SideKeyRules.doubleIntervals.getOrNull(index)?.let { millis ->
                            update { it.copy(doubleMillis = millis.toLong()) }
                        }
                    }
                },
            ))
        }
    }
}
