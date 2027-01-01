package com.mi.oruviax.ui.coui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mi.couiopen17.*
import com.mi.oruviax.R
import com.mi.oruviax.ui.*
import com.mi.uifoundation.SettingsListGroup

/** Maps the shared app contract and saved preferences to the standalone component library. */
internal object CouiOpen17Kit : UiKit {
    override val maxPageWidth get() = Dp.Infinity
    override val bodyLarge @Composable get() = CouiOpen17Theme.bodyLarge
    override val bodyMedium @Composable get() = CouiOpen17Theme.bodyMedium
    override val palette: Palette
        @Composable get() = with(CouiOpen17Theme) {
            Palette(primary, onSurface, secondary, card, cardShape, onPrimary)
        }

    @Composable
    override fun Theme(dark: Boolean, accent: Accent, content: Slot) {
        CompositionLocalProvider(LocalCouiOpen17SliderPainter provides null, LocalFlatControls provides false) {
            AppTheme(dark, accent.tone, null, content)
        }
    }

    @Composable
    fun AppTheme(dark: Boolean, overrideColor: Color, surfaces: CouiOpen17Surfaces?, content: Slot) {
        val appearance = LocalAppearance.current
        val context = LocalContext.current.applicationContext
        val haptics = remember(context) { { SwitchHaptics.enabled(context) } }
        val options = CouiOpen17Options(
            smoother = appearance.smoother,
            accent = appearance.couiAccent,
            overrideColor = overrideColor,
            monet = appearance.style == UiStyle.COUI && appearance.couiMonet,
            seedColor = appearance.couiKeyColor,
            paletteIndex = appearance.activeCouiPalette,
            colorSpec = appearance.couiSpec,
            predictiveBack = appearance.predictiveBack,
            surfaces = surfaces,
            switchHaptics = haptics,
        )
        // A miniature lives inside an isolated preview host. Don't register another
        // set of system observers for every thumbnail and every outgoing frame.
        if (LocalFlatControls.current || LocalThemePreview.current) {
            CouiOpen17Theme(dark = dark, options = options, content = content)
        } else {
            AppVisualEffectsHost { effects ->
                CouiOpen17Theme(dark = dark, options = options, effects = effects, content = content)
            }
        }
    }

    @Composable
    override fun HeroSubtitle(text: String, maxLines: Int) = CouiOpen17CardSubtitle(text, maxLines)

    @Composable
    override fun NotesBody(text: String, modifier: Modifier) = CouiOpen17NotesBody(text, modifier)

    @Composable
    override fun HeroSurface(
        modifier: Modifier, color: Color, source: InteractionSource,
        decoration: (@Composable BoxScope.(CornerSize) -> Unit)?, content: Slot,
    ) {
        val pressed by source.collectIsPressedAsState()
        val scale by animateFloatAsState(
            if (pressed) .975f else 1f, spring(dampingRatio = .78f, stiffness = 520f),
            label = "home_hero_press_scale",
        )
        // Scale the entire composition, but clip only the card face to its rounded corners.
        Box(modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
            Box(Modifier.fillMaxSize().couiOpen17CardSurface(color)) {
                content()
            }
            decoration?.invoke(this, CornerSize(CouiOpen17Theme.corner))
        }
    }

    @Composable
    override fun Frame(title: String, back: (() -> Unit)?, action: Slot, bottom: Slot, navigationBar: Boolean,
                       content: @Composable (PaddingValues) -> Unit) {
        val header = if (back == null) LocalMainPageSearch.current else null
        CouiOpen17BottomBarHost(enabled = navigationBar) {
            CouiOpen17Scaffold(
                title = title, back = back, backLabel = stringResource(R.string.back),
                contentModifier = Modifier.couiOpen17BottomBarContent(),
                pageScroll = LocalMainPageScroll.current,
                search = header?.editor, searchEditing = header?.editing == true,
                searchChromeModifier = if (header == null) Modifier else Modifier.deskChrome(),
                action = action, bottom = bottom, content = content,
            )
        }
    }

    @Composable
    override fun TabBar(items: List<NavigationItem>, current: Int, select: (Int) -> Unit) = CouiOpen17TabBar(items, current, select)

    @Composable
    override fun Tool(id: Int, name: String, click: () -> Unit) {
        CouiOpen17TopBarButton(onClick = click) {
            when (id) {
                R.drawable.ic_menu -> CouiOpen17OverflowIcon(name)
                R.drawable.ic_appearance -> CouiOpen17ThemeIcon(name)
                else -> Glyph(id, palette.foreground, Modifier.size(24.dp).then(LocalCouiOpen17ChromeForeground.current), name)
            }
        }
    }

    @Composable
    override fun RefreshTool(reading: Boolean, label: String, modifier: Modifier, click: () -> Unit) =
        CouiOpen17RefreshButton(reading, label, click, modifier)

    @Composable
    override fun DataItem(title: String, summary: String, modifier: Modifier, onClick: (() -> Unit)?, trailing: Slot) =
        CouiOpen17DataItem(title, summary, modifier, onClick, trailing)

    @Composable
    override fun ActionMenu(show: Boolean, dismiss: () -> Unit, labels: List<String>, select: (Int) -> Unit) =
        CouiOpen17ActionMenu(show, dismiss, labels, select)

    @Composable
    override fun Chevron() = CouiOpen17SettingsJumpArrow()

    @Composable
    override fun ExpandArrow(expanded: Boolean) =
        com.mi.oruviax.ui.update.SettingsExpandArrow(expanded, CouiOpen17Theme.onSurfaceSecondary)

    @Composable
    override fun JumpItem(title: String, value: String, click: () -> Unit) = CouiOpen17JumpItem(title, value, click)

    @Composable
    override fun Choice(label: String, selected: Boolean, click: () -> Unit) =
        CouiOpen17DialogChoice(title = label, selected = selected, onClick = click)

    @Composable
    override fun DataList(
        modifier: Modifier, padding: PaddingValues, groups: List<SettingsListGroup>,
        state: LazyListState, row: @Composable (Int, Int) -> Unit,
    ) = CouiOpen17DataList(modifier, padding, groups, state, row)

    @Composable
    override fun Group(title: String?, items: List<Slot>, bottomPadding: Dp?) =
        CouiOpen17Group(title, items, bottomPadding)

    @Composable
    override fun JoinedRows(items: List<Slot>, modifier: Modifier) {
        Column(modifier) {
            items.forEachIndexed { index, row ->
                if (index > 0) CouiOpen17CardDivider()
                row()
            }
        }
    }

    @Composable
    override fun ExpandableRow(expanded: Boolean, header: Slot, body: Slot, modifier: Modifier) {
        Column(modifier) {
            header()
            ExpandableBody(expanded) {
                Column {
                    CouiOpen17CardDivider()
                    body()
                }
            }
        }
    }

    @Composable
    override fun Item(title: String, modifier: Modifier, summary: String?, onClick: (() -> Unit)?,
                      enabled: Boolean, trailing: Slot, leading: Slot?, below: Slot?) =
        CouiOpen17Item(title, modifier, summary, onClick, enabled, trailing, leading, below)

    @Composable
    override fun Toggle(checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) =
        CouiOpen17Toggle(checked, enabled, change)

    @Composable
    override fun SwitchItem(title: String, checked: Boolean, summary: String?, enabled: Boolean,
                            change: (Boolean) -> Unit) =
        CouiOpen17SwitchPreference(title, checked, summary, enabled, change)

    @Composable
    override fun SliderRow(title: String, displayValue: String, enabled: Boolean,
                           resetLabel: String, reset: () -> Unit, isDefault: Boolean, slider: Slot) =
        CouiOpen17SettingsSliderRow(title, displayValue, enabled, resetLabel, reset, isDefault, slider)

    @Composable
    override fun Slider(value: Float, enabled: Boolean, modifier: Modifier, change: (Float) -> Unit) =
        CouiOpen17PercentSlider(value = value, enabled = enabled, modifier = modifier, change = change)

    @Composable
    override fun Button(label: String, primary: Boolean, modifier: Modifier, click: () -> Unit) {
        CouiOpen17Button(text = label, primary = primary, onClick = click, modifier = modifier)
    }

    @Composable
    override fun ProgressButton(
        label: String, modifier: Modifier, progress: (() -> Float)?,
        materialModifier: Modifier, click: () -> Unit,
    ) {
        CouiOpen17Button(
            text = label, primary = true, onClick = click, buttonModifier = modifier,
            progress = progress, useBottomBarBackdrop = true, materialModifier = materialModifier,
        )
    }

    @Composable
    override fun ToggleAction(change: (Boolean) -> Unit) = rememberCouiOpen17HapticToggle(change)

    @Composable
    override fun Viewport(scroll: androidx.compose.foundation.ScrollState, content: Slot) =
        CouiOpen17ScrollViewport(scroll, content)

    @Composable
    override fun Dropdown(title: String, items: List<String>, selected: Int, enabled: Boolean,
                          showSwatch: Boolean, summary: String?, disabledItems: Set<Int>, select: (Int) -> Unit) =
        CouiOpen17DropdownPreference(title, items, selected, enabled, summary, disabledItems, select)

    @Composable
    override fun Dialog(dialog: DialogSpec?, onDismissFinished: (() -> Unit)?) {
        CouiOpen17ConfirmDialog(
            show = dialog != null,
            title = dialog?.title,
            summary = dialog?.summary,
            negativeText = dialog?.cancel.orEmpty(),
            positiveText = dialog?.accept.orEmpty(),
            positiveEnabled = dialog?.acceptEnabled == true,
            destructive = dialog?.destructive == true,
            onDismissRequest = { dialog?.dismiss?.invoke() },
            onNegative = { dialog?.decline?.invoke() },
            onPositive = { dialog?.confirm?.invoke() },
            onDismissFinished = onDismissFinished,
            content = dialog?.content,
        )
    }
}
