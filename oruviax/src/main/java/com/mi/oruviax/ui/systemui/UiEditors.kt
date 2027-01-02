package com.mi.oruviax.ui.systemui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mi.couiopen17.CouiOpen17ColorPicker
import com.mi.oruviax.R
import com.mi.oruviax.systemui.CarrierNameRules
import com.mi.oruviax.systemui.FluidCloudMediaRules
import com.mi.oruviax.systemui.MonetSettings
import com.mi.oruviax.systemui.StatusBarLayoutRules
import com.mi.oruviax.systemui.StatusBarLayoutSettings
import com.mi.oruviax.ui.DialogSpec
import com.mi.oruviax.ui.Glyph
import com.mi.oruviax.ui.LocalAppearance
import com.mi.oruviax.ui.RecentApp
import com.mi.oruviax.ui.RecentAppIcon
import com.mi.oruviax.ui.RecentAppSearch
import com.mi.oruviax.ui.RecentIcons
import com.mi.oruviax.ui.UiKit
import com.mi.oruviax.ui.readRecentApps
import com.mi.uifoundation.SettingsListGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
internal fun UiEditor(item: UiItem, value: Any?, close: () -> Unit, save: (Any?) -> Unit) {
    val kit = LocalAppearance.current.style.kit
    key(item.key) {
        val initial = value ?: item.default
        when (item.kind) {
            UiKind.Text -> {
                val name = rememberTextFieldState(CarrierNameRules.normalize(initial as? String))
                kit.EditorDialog(item, close, save, { CarrierNameRules.normalize(name.text.toString()) }) { commit ->
                    val label = stringResource(item.title)
                    val max = CarrierNameRules.MAX_CODE_POINTS
                    BasicTextField(
                        state = name,
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
                            .background(kit.palette.foreground.copy(alpha = .06f), kit.palette.shape)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        inputTransformation = remember {
                            InputTransformation {
                                if (Character.codePointCount(asCharSequence(), 0, length) > max) {
                                    replace(0, length, CarrierNameRules.normalize(asCharSequence().toString()))
                                }
                            }
                        },
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = kit.bodyLarge.copy(color = kit.palette.foreground),
                        cursorBrush = SolidColor(kit.palette.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        onKeyboardAction = { commit() },
                        decorator = { input ->
                            Box {
                                if (name.text.isEmpty()) BasicText(stringResource(R.string.su_carrier_name_original),
                                    style = kit.bodyLarge.copy(color = kit.palette.secondary))
                                input()
                            }
                        },
                    )
                    val count = Character.codePointCount(name.text, 0, name.text.length)
                    Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.CenterEnd) {
                        BasicText("$count / $max", style = kit.bodyMedium.copy(color = kit.palette.secondary))
                    }
                }
            }
            UiKind.Color -> if (item.key == MonetSettings.SEED) {
                val start = MonetSettings.opaqueSeed(initial as? Long)
                val hex = rememberTextFieldState(start.rgbHex())
                val draft = hex.text.takeIf { it.length == 6 }?.toString()?.toLongOrNull(16)?.let(MonetSettings::opaqueSeed)
                kit.EditorDialog(item, close, save, { draft }, acceptEnabled = draft != null) { confirm ->
                    kit.ColorControls(draft ?: start, rgb = { kit.SeedHex(hex, confirm) }) {
                        hex.setTextAndPlaceCursorAtEnd(MonetSettings.opaqueSeed(it).rgbHex())
                    }
                }
            } else {
                var argb by rememberSaveable {
                    mutableStateOf((initial as? Number)?.toLong()?.and(0xffffffffL)?.takeUnless { it == 0L })
                }
                kit.EditorDialog(item, close, save, { argb?.takeUnless { it == 0L } }) {
                    kit.ColorControls(argb) { argb = it }
                }
            }
            UiKind.Apps -> {
                var selected by rememberSaveable {
                    mutableStateOf(FluidCloudMediaRules.normalize((initial as? Set<*>)?.filterIsInstance<String>()
                        .orEmpty().toSet()))
                }
                kit.EditorDialog(item, close, save, { selected }) {
                    kit.MediaApps(selected) { pkg, checked ->
                        selected = if (checked) selected + pkg else selected - pkg
                    }
                }
            }
            UiKind.Order -> {
                var order by rememberSaveable {
                    val parts = (initial as? String).orEmpty().split(item.separator)
                    val slots = if (item.key == StatusBarLayoutSettings.SIM_ORDER) {
                        StatusBarLayoutRules.normalizeSimOrder(parts.mapNotNull(String::toIntOrNull)).map(Int::toString)
                    } else StatusBarLayoutRules.normalizeOrder(parts)
                    mutableStateOf(slots)
                }
                kit.EditorDialog(item, close, save, { order.joinToString(item.separator) }) {
                    kit.OrderControls(item, order) { key, delta ->
                        val index = order.indexOf(key)
                        val target = index + delta
                        if (index >= 0 && target in order.indices) {
                            order = order.toMutableList().apply { add(target, removeAt(index)) }
                        }
                    }
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun UiKit.EditorDialog(
    item: UiItem, close: () -> Unit, save: (Any?) -> Unit, read: () -> Any?,
    acceptEnabled: Boolean = true,
    content: @Composable (confirm: () -> Unit) -> Unit,
) {
    // The owner removes this editor on save or cancel. Keep its window composed through the kit's exit.
    var finish by remember { mutableStateOf<(() -> Unit)?>(null) }
    val confirm: () -> Unit = {
        if (finish == null && acceptEnabled) {
            val draft = read()
            finish = { save(draft) }
        }
    }
    Dialog(if (finish != null) null else DialogSpec(
        title = stringResource(item.title), accept = stringResource(R.string.confirm),
        cancel = stringResource(R.string.cancel), dismiss = { if (finish == null) finish = close },
        confirm = confirm, acceptEnabled = acceptEnabled, content = { content(confirm) },
    ), onDismissFinished = { finish?.invoke() })
}

@Composable
private fun UiKit.SeedHex(text: TextFieldState, confirm: () -> Unit) {
    val style = bodyMedium.copy(color = palette.foreground)
    Row(Modifier.background(palette.foreground.copy(alpha = .06f), palette.shape)
        .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText("#", style = style)
        BasicTextField(state = text, modifier = Modifier.weight(1f).semantics { contentDescription = "#RRGGBB" },
            inputTransformation = remember {
                InputTransformation {
                    val raw = asCharSequence().toString()
                    val hex = raw.trim().removePrefix("#").uppercase()
                    if (hex.length > 6 || hex.any { it !in '0'..'9' && it !in 'A'..'F' }) revertAllChanges()
                    else if (raw != hex) replace(0, length, hex)
                }
            },
            lineLimits = TextFieldLineLimits.SingleLine, textStyle = style, cursorBrush = SolidColor(palette.primary),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            onKeyboardAction = { confirm() })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UiKit.ColorControls(argb: Long?, rgb: (@Composable () -> Unit)? = null, change: (Long?) -> Unit) {
    val labels = listOf(stringResource(R.string.systemui_editor_hue),
        stringResource(R.string.systemui_editor_saturation), stringResource(R.string.systemui_editor_brightness),
        stringResource(R.string.systemui_editor_alpha)).take(if (rgb == null) 4 else 3)
    val preview = Color((argb ?: 0xffffffffL).toInt())
    val update = { color: Color -> change(color.toArgb().toLong() and 0xffffffffL) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).background(preview, CircleShape))
        if (rgb != null) Box(Modifier.weight(1f).padding(horizontal = 10.dp)) { rgb() }
        else AnimatedContent(targetState = argb, contentKey = { it == null }, label = "systemUiColorMode",
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }) { shown ->
            BasicText(shown?.let { "#%08X".format(it) } ?: stringResource(R.string.custom_system_default),
                style = bodyMedium.copy(color = palette.foreground))
        }
        BasicText(stringResource(if (rgb == null) R.string.feature_slider_reset else R.string.desk_reset_confirm),
            Modifier.clickable(role = Role.Button) { change(null) }.padding(vertical = 12.dp),
            style = bodyMedium.copy(color = palette.primary))
    }
    if (LocalAppearance.current.style.isCoui) {
        CouiOpen17ColorPicker(preview, update, labels)
    } else {
        // Preserve the chosen hue even while saturation or brightness is zero.
        fun Color.channels() = FloatArray(4).apply {
            android.graphics.Color.colorToHSV(this@channels.toArgb(), this)
            this[0] /= 360f
            this[3] = this@channels.alpha
        }
        var channels by remember { mutableStateOf(preview.channels()) }
        LaunchedEffect(argb) {
            val current = Color.hsv(channels[0] * 360f, channels[1], channels[2], channels[3])
            if (argb == null || current.toArgb() != preview.toArgb()) channels = preview.channels()
        }
        labels.forEachIndexed { index, label ->
            BasicText(label, style = bodyMedium.copy(color = palette.secondary))
            val channel = rememberSliderState(channels[index])
            channel.value = channels[index]
            Slider(state = channel, modifier = Modifier.semantics { contentDescription = label },
                onValueChange = { fraction ->
                    val next = channels.copyOf().apply { this[index] = fraction }
                    channels = next
                    update(Color.hsv(next[0] * 360f, next[1], next[2], next[3]))
                })
        }
    }
}

// Both dialog implementations scroll their content. Bound the inner lazy list independently.
@Composable
private fun editorListModifier() = Modifier.fillMaxWidth()
    .heightIn(max = (LocalConfiguration.current.screenHeightDp * .42f).dp)

// SettingsDataList owns the placement spring. Keep the row being moved above the rows it crosses.
@Composable
private fun rememberRaisedRow(rows: List<*>): MutableState<String?> {
    val raised = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(raised.value, rows) {
        if (raised.value != null) {
            delay(450)
            raised.value = null
        }
    }
    return raised
}

@Composable
private fun UiKit.MediaApps(selected: Set<String>, change: (String, Boolean) -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val search = rememberTextFieldState()
    val query = search.text.toString().trim()
    val list = rememberLazyListState()
    LaunchedEffect(query) { list.scrollToItem(0) }
    val size = with(LocalDensity.current) { 36.dp.roundToPx() }
    val icons = remember(context, size) { RecentIcons(context.packageManager, size) }
    var retry by remember { mutableIntStateOf(0) }
    val catalog by produceState<Result<List<RecentApp>>?>(null, context, locale, retry) {
        value = null
        value = try {
            Result.success(readRecentApps(context.packageManager, locale))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
    val apps = remember(catalog) {
        catalog?.getOrNull().orEmpty().filter { FluidCloudMediaRules.isPackageName(it.pkg) }
    }
    val known = remember(apps) { apps.mapTo(hashSetOf()) { it.pkg } }
    val loading = catalog == null
    val manual = query.takeIf {
        !loading && it.length in 1..255 && it !in known && it !in selected && FluidCloudMediaRules.isPackageName(it)
    }
    val rows = remember(loading, selected, apps, query) {
        if (loading) return@remember emptyList<RecentApp>()
        val missing = selected.filterNot(known::contains).map { RecentApp(it, it) }
        val matches = (apps + missing).filter { app ->
            query.isEmpty() || app.pkg.contains(query, ignoreCase = true) || app.label.contains(query, ignoreCase = true)
        }
        val (pinned, others) = matches.partition { it.pkg in selected }
        pinned + others
    }
    var raised by rememberRaisedRow(rows)
    var showLoading by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        showLoading = false
        if (loading) {
            delay(180)
            showLoading = true
        }
    }
    val notice = when {
        loading -> R.string.diagnostics_loading.takeIf { showLoading }
        catalog?.isFailure == true -> R.string.hidden_recent_retry
        rows.isEmpty() && manual == null -> R.string.hidden_recent_empty
        else -> null
    }
    RecentAppSearch(search)
    AnimatedContent(targetState = selected.size, label = "systemUiAppCount",
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }) { count ->
        BasicText(stringResource(R.string.hidden_recent_count, count), Modifier.padding(vertical = 8.dp),
            style = bodyMedium.copy(color = palette.secondary))
    }
    AnimatedContent(targetState = notice, label = "systemUiAppStatus", transitionSpec = {
        (fadeIn(tween(180, delayMillis = 60)) togetherWith fadeOut(tween(120)))
            .using(SizeTransform { _, _ -> tween(280) })
    }) { message ->
        when (message) {
            null -> Unit
            R.string.hidden_recent_retry -> Item(stringResource(R.string.hidden_recent_retry), enabled = notice == message,
                onClick = { retry++ })
            else -> BasicText(stringResource(message), style = bodyMedium.copy(color = palette.secondary))
        }
    }
    AnimatedContent(targetState = manual, contentKey = { it != null }, label = "systemUiManualApp",
        transitionSpec = {
            (fadeIn(tween(180, delayMillis = 60)) togetherWith fadeOut(tween(120)))
                .using(SizeTransform { _, _ -> tween(280) })
        }) { pkg ->
        if (pkg != null) SwitchItem(stringResource(R.string.hidden_recent_add), false,
            summary = pkg, enabled = pkg == manual) { checked ->
            if (pkg == manual) change(pkg, checked)
        }
    }
    DataList(editorListModifier().animateContentSize(tween(200)), PaddingValues(0.dp),
        groups = listOf(SettingsListGroup(rows.size, raisedKey = raised, key = { rows[it].pkg })),
        state = list) { _, index ->
        val app = rows[index]
        val checked = app.pkg in selected
        val toggle = ToggleAction {
            raised = app.pkg
            change(app.pkg, it)
        }
        Item(app.label, summary = app.pkg.takeUnless { it == app.label }, onClick = { toggle(!checked) },
            modifier = Modifier.semantics(mergeDescendants = true) {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            },
            leading = { RecentAppIcon(this, app.pkg, icons, retry) },
            trailing = { Toggle(checked, true, toggle) })
    }
}

@Composable
private fun UiKit.OrderControls(item: UiItem, order: List<String>, move: (String, Int) -> Unit) {
    val labels = remember(item.entries) { item.entries.toMap() }
    var raised by rememberRaisedRow(order)
    DataList(editorListModifier(), PaddingValues(0.dp),
        groups = listOf(SettingsListGroup(order.size, raisedKey = raised, key = { order[it] }))) { _, index ->
        val slot = order[index]
        val label = labels[slot]?.let { stringResource(it) } ?: slot
        fun shift(delta: Int) {
            raised = slot
            move(slot, delta)
        }
        Item("${index + 1}. $label", trailing = {
            Row {
                MoveButton(true, index > 0) { shift(-1) }
                MoveButton(false, index < order.lastIndex) { shift(1) }
            }
        })
    }
}

@Composable
private fun UiKit.MoveButton(up: Boolean, enabled: Boolean, move: () -> Unit) {
    val label = stringResource(if (up) R.string.systemui_editor_up else R.string.systemui_editor_down)
    val alpha by animateFloatAsState(if (enabled) 1f else .3f, tween(180), label = "systemUiMoveIcon")
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = move),
        contentAlignment = Alignment.Center) {
        Glyph(R.drawable.ic_expand_more, palette.foreground.copy(alpha = alpha),
            Modifier.size(24.dp).rotate(if (up) 180f else 0f), label)
    }
}
