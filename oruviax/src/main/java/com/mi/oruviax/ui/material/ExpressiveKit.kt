@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.mi.oruviax.ui.material

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.mi.oruviax.R
import com.mi.oruviax.ui.*
import com.mi.uifoundation.ProgressButtonContent
import com.mi.uifoundation.SettingsListGroup
import kotlin.math.abs

// ONextBox ecbd94f, Material3ExpressiveSettingsPageSurface and Material3ExpressiveBottomNavigationBar.
internal object ExpressiveKit : UiKit {
    override val clipPageCorners = true
    override val bodyLarge @Composable get() = MaterialTheme.typography.bodyLarge
    override val bodyMedium @Composable get() = MaterialTheme.typography.bodyMedium
    override val palette: Palette
        @Composable get() = with(MaterialTheme.colorScheme) {
            Palette(primary, onSurface, onSurfaceVariant, surfaceBright, MaterialTheme.shapes.large, onPrimary = onPrimary)
        }

    @Composable
    override fun Theme(dark: Boolean, accent: Accent, content: Slot) {
        MaterialExpressiveTheme(colorScheme = rememberExpressiveColors(dark, accent), motionScheme = MotionScheme.expressive(), content = content)
    }

    @Composable
    override fun HeroSubtitle(text: String, maxLines: Int) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = .7f),
            maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }

    @Composable
    override fun NotesBody(text: String, modifier: Modifier) {
        Text(text, modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            style = MaterialTheme.typography.bodyMedium, color = palette.secondary)
    }

    @Composable
    override fun HeroSurface(
        modifier: Modifier, color: Color, source: InteractionSource,
        decoration: (@Composable BoxScope.(CornerSize) -> Unit)?, content: Slot,
    ) {
        val shape = MaterialTheme.shapes.large
        Box(modifier) {
            Surface(modifier = Modifier.fillMaxSize(), shape = shape, color = color, contentColor = Color.White) {
                Box(Modifier.fillMaxSize().indication(source, ripple())) { content() }
            }
            decoration?.invoke(this, if (LocalLayoutDirection.current == LayoutDirection.Ltr) shape.topEnd else shape.topStart)
        }
    }

    @Composable
    override fun Frame(title: String, back: (() -> Unit)?, action: Slot, bottom: Slot, navigationBar: Boolean,
                       content: @Composable (PaddingValues) -> Unit) {
        val header = if (back == null) LocalMainPageSearch.current else null
        val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val surface = MaterialTheme.colorScheme.surfaceContainer
        val colors = TopAppBarDefaults.topAppBarColors(containerColor = surface, scrolledContainerColor = surface)
        Scaffold(
            modifier = if (back == null) Modifier.nestedScroll(behavior.nestedScrollConnection) else Modifier,
            topBar = {
                if (header != null) {
                    val insets = TopAppBarDefaults.windowInsets
                    Column(Modifier.deskChrome().background(surface)
                        .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                        AnimatedVisibility(!header.editing) {
                            LargeFlexibleTopAppBar(title = { Text(title) }, actions = { action() },
                                colors = colors, scrollBehavior = behavior, windowInsets = WindowInsets(0.dp))
                        }
                        header.editor()
                    }
                } else if (back == null) {
                    LargeFlexibleTopAppBar(title = { Text(title) }, actions = { action() },
                        colors = colors, scrollBehavior = behavior)
                } else {
                    TopAppBar(
                        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                        navigationIcon = { Tool(R.drawable.ic_back, stringResource(R.string.back), back) },
                        actions = { action() }, colors = colors,
                    )
                }
            },
            containerColor = surface, bottomBar = bottom, content = content,
        )
    }

    @Composable
    override fun TabBar(items: List<NavigationItem>, current: Int, select: (Int) -> Unit) {
        val view = LocalView.current
        val appearance = LocalAppearance.current
        ExpressiveTabBar(items, current, appearance.materialFloating, appearance.hideLabels) { index ->
            if (current == index) return@ExpressiveTabBar
            if (appearance.materialHaptics) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            select(index)
        }
    }

    @Composable
    override fun Tool(id: Int, name: String, click: () -> Unit) {
        IconButton(onClick = click, shapes = IconButtonDefaults.shapes()) {
            Icon(painterResource(id), name, tint = MaterialTheme.colorScheme.onSurface)
        }
    }

    @Composable
    override fun RefreshTool(reading: Boolean, label: String, modifier: Modifier, click: () -> Unit) {
        IconButton(
            onClick = click, enabled = !reading, shapes = IconButtonDefaults.shapes(),
            modifier = modifier.semantics { contentDescription = label },
        ) {
            if (reading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else Icon(painterResource(com.mi.uifoundation.R.drawable.oruviax_refresh), null, Modifier.size(24.dp))
        }
    }

    @Composable
    fun Menu(show: Boolean, dismiss: () -> Unit, content: Slot) {
        DropdownMenuPopup(expanded = show, onDismissRequest = dismiss) {
            DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1),
                modifier = Modifier.menuScroll()) { content() }
        }
    }

    @Composable
    override fun ActionMenu(show: Boolean, dismiss: () -> Unit, labels: List<String>, select: (Int) -> Unit) {
        Menu(show, dismiss) {
            labels.forEachIndexed { index, label ->
                val shape = if (labels.size == 1) MenuDefaults.standaloneGroupShape
                    else MenuDefaults.itemShape(index, labels.size).shape
                DropdownMenuItem(text = { Text(label) }, shape = shape, onClick = { select(index) })
            }
        }
    }

    @Composable
    override fun DataList(
        modifier: Modifier, padding: PaddingValues, groups: List<SettingsListGroup>,
        state: LazyListState, row: @Composable (Int, Int) -> Unit,
    ) = ExpressiveDataList(modifier, padding, groups, state, row)

    @Composable
    override fun Group(title: String?, items: List<Slot>, bottomPadding: Dp?) =
        ExpressiveGroup(title, items, bottomPadding)

    @Composable
    override fun GroupContent(content: Slot) = ExpressiveCard(content)

    @Composable
    override fun JoinedRows(items: List<Slot>, modifier: Modifier) = ExpressiveJoinedRows(items, modifier)

    @Composable
    override fun ExpandableRow(expanded: Boolean, header: Slot, body: Slot, modifier: Modifier) =
        ExpressiveExpandableRow(expanded, header, body, modifier)

    @Composable
    override fun ExpandArrow(expanded: Boolean) {
        Box(Modifier.padding(start = 8.dp)) { RoundedExpandArrow(expanded, palette.secondary) }
    }

    @Composable
    override fun Item(title: String, modifier: Modifier, summary: String?, onClick: (() -> Unit)?,
                      enabled: Boolean, trailing: Slot, leading: Slot?, below: Slot?) {
        ExpressivePreferenceRow(title, modifier, summary, onClick, enabled, trailing, leading, below)
    }

    @Composable
    override fun JumpItem(title: String, value: String, click: () -> Unit) {
        Item(title, onClick = click, trailing = {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Chevron()
        })
    }

    @Composable
    override fun Chevron() {
        Icon(painterResource(R.drawable.ic_arrow), null, Modifier.padding(start = 8.dp).size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    @Composable
    override fun ToggleAction(change: (Boolean) -> Unit): (Boolean) -> Unit {
        val view = LocalView.current
        val haptics = LocalAppearance.current.switchHaptics
        return { checked ->
            if (haptics) view.performHapticFeedback(
                if (checked) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
            )
            change(checked)
        }
    }

    @Composable
    override fun Toggle(checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
        // The row owns accessibility, but Switch still needs its own callback for thumb dragging.
        val showIcon = LocalAppearance.current.materialSwitchIcons && (checked || enabled)
        Switch(
            checked = checked, onCheckedChange = change, enabled = enabled,
            modifier = Modifier.clearAndSetSemantics { },
            thumbContent = if (!showIcon) null else ({
                if (checked) {
                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize))
                } else {
                    val color = LocalContentColor.current
                    Canvas(Modifier.size(SwitchDefaults.IconSize)) {
                        val delta = Offset(size.width * .25f, size.height * .25f)
                        val inverted = Offset(delta.x, -delta.y)
                        drawLine(color, center - delta, center + delta, size.width / 12f, StrokeCap.Round)
                        drawLine(color, center - inverted, center + inverted, size.width / 12f, StrokeCap.Round)
                    }
                }
            }),
            colors = SwitchDefaults.colors(
                checkedIconColor = MaterialTheme.colorScheme.primary,
                uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
        )
    }

    @Composable
    override fun SliderRow(title: String, displayValue: String, enabled: Boolean, resetLabel: String,
                           reset: () -> Unit, isDefault: Boolean, slider: Slot) {
        ExpressiveSliderRow(title, displayValue, enabled, resetLabel, reset, isDefault, slider)
    }

    @Composable
    override fun Slider(value: Float, enabled: Boolean, modifier: Modifier, change: (Float) -> Unit) {
        val view = LocalView.current
        val state = rememberSliderState(value, steps = 99)
        state.value = value
        androidx.compose.material3.Slider(
            state = state, enabled = enabled, modifier = modifier.fillMaxWidth(),
            onValueChange = { next ->
                if (enabled && abs(next - value) > .0001f) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    change(next)
                }
            },
            // Keep 1% accessibility increments without painting a hundred overlapping ticks.
            track = { SliderDefaults.Track(sliderState = it, enabled = enabled, drawTick = { _, _ -> }) },
        )
    }

    @Composable
    override fun Button(label: String, primary: Boolean, modifier: Modifier, click: () -> Unit) {
        val shapes = ButtonDefaults.shapes()
        if (primary) Button(onClick = click, shapes = shapes, modifier = modifier) { Text(label) }
        else FilledTonalButton(onClick = click, shapes = shapes, modifier = modifier) { Text(label) }
    }

    @Composable
    override fun ProgressButton(
        label: String, modifier: Modifier, progress: (() -> Float)?,
        materialModifier: Modifier, click: () -> Unit,
    ) {
        val colors = palette
        Button(
            onClick = click, enabled = progress == null, modifier = modifier.then(materialModifier),
            shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(0.dp),
            colors = ButtonDefaults.buttonColors(disabledContainerColor = colors.primary),
        ) {
            ProgressButtonContent(progress, colors.card) { remaining ->
                Text(label, Modifier.padding(ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight)),
                    color = if (remaining) colors.foreground else colors.onPrimary)
            }
        }
    }

    @Composable
    override fun Dropdown(title: String, items: List<String>, selected: Int, enabled: Boolean,
                          showSwatch: Boolean, summary: String?, disabledItems: Set<Int>, select: (Int) -> Unit) {
        ExpressiveDropdown(title, items, selected, enabled, showSwatch, summary, disabledItems, select)
    }

    @Composable
    override fun Choice(label: String, selected: Boolean, click: () -> Unit) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected, role = Role.RadioButton, onClick = click),
            verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Text(label, modifier = Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
        }
    }

    @Composable
    override fun Dialog(dialog: DialogSpec?, onDismissFinished: (() -> Unit)?) {
        if (onDismissFinished != null) {
            // AlertDialog leaves the composition immediately. Navigate only after that change is applied.
            val wasVisible = remember { mutableStateOf(false) }
            val visible = dialog != null
            LaunchedEffect(visible) {
                val closed = wasVisible.value && !visible
                wasVisible.value = visible
                if (closed) onDismissFinished()
            }
        }
        if (dialog == null) return
        AlertDialog(
            onDismissRequest = dialog.dismiss,
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(.90f),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            title = { Text(dialog.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    dialog.summary?.let { Text(it) }
                    if (dialog.summary != null && dialog.content != null) Spacer(Modifier.height(12.dp))
                    dialog.content?.invoke()
                }
            },
            confirmButton = {
                if (dialog.destructive) {
                    val warning = Color(0xFFCC2838)
                    // One slot prevents AlertDialog's flow layout from moving the actions when the timer ends.
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = dialog.confirm, modifier = Modifier.fillMaxWidth(), enabled = dialog.acceptEnabled,
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.buttonColors(containerColor = warning, contentColor = Color.White,
                                disabledContainerColor = warning.copy(alpha = .36f), disabledContentColor = Color.White.copy(alpha = .65f))
                        ) { Text(dialog.accept, textAlign = TextAlign.Center) }
                        dialog.cancel?.let { label ->
                            FilledTonalButton(onClick = dialog.decline, modifier = Modifier.fillMaxWidth(),
                                shapes = ButtonDefaults.shapes()) { Text(label, textAlign = TextAlign.Center) }
                        }
                    }
                } else TextButton(onClick = dialog.confirm, enabled = dialog.acceptEnabled,
                    shapes = ButtonDefaults.shapes()) { Text(dialog.accept) }
            },
            dismissButton = dialog.cancel?.takeUnless { dialog.destructive }?.let { label ->
                { TextButton(onClick = dialog.decline, shapes = ButtonDefaults.shapes()) { Text(label) } }
            },
        )
    }
}

/** Android normally skips its edge stretch when every row fits. In that case only,
 * forward unused drag distance to the platform effect without creating a fake scroll range. */
@Composable
private fun Modifier.menuScroll(): Modifier {
    val scroll = rememberScrollState()
    if (scroll.maxValue > 0) return verticalScroll(scroll)
    val stretch = rememberOverscrollEffect() ?: return verticalScroll(scroll)
    val edges = remember(stretch) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                return stretch.applyToScroll(Offset(0f, available.y), source) { Offset.Zero }
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                stretch.applyToFling(Velocity(0f, available.y)) { Velocity.Zero }
                return Velocity.Zero
            }
        }
    }
    return overscroll(stretch).nestedScroll(edges).verticalScroll(scroll, overscrollEffect = null)
}
