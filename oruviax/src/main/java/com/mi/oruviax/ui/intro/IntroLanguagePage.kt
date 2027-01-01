package com.mi.oruviax.ui.intro

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.RadioButton
import com.mi.oruviax.ui.LocalAppearance
import com.mi.oruviax.ui.LocalPalette
import com.mi.oruviax.ui.ProjectAgreement
import com.mi.oruviax.ui.Slot
import com.mi.couiopen17.CouiOpen17Checkbox
import com.mi.couiopen17.CouiOpen17TopBarButton
import com.mi.couiopen17.FlatToolIcon
import com.mi.couiopen17.FlatToolSymbol
import com.mi.couiopen17.R as CouiR
import com.mi.oruviax.R
import com.mi.oruviax.ui.AppLanguage
import com.mi.oruviax.ui.Appearance
import com.mi.oruviax.ui.UiStyle
import kotlin.math.abs

/** Logo, pages and the fill above the button follow the same reversible clock. */
@Composable
internal fun IntroPages(
    selection: AppLanguage,
    appearance: Appearance,
    progress: () -> Float,
    enabled: Boolean,
    onSelect: (AppLanguage) -> Unit,
    preview: (UiStyle) -> Appearance,
    onAppearance: (Appearance) -> Unit,
    onBack: () -> Unit,
    buttonColors: (Int, Int) -> Unit,
    agreementAccepted: Boolean,
    onAgreementChange: (Boolean) -> Unit,
    transfer: IntroTransferState = IntroTransferState(),
    chooseFile: () -> Unit = {},
    discardFile: () -> Unit = {},
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val agreementScroll = rememberScrollState()
    val visible by remember(progress) {
        derivedStateOf {
            val page = progress().coerceAtLeast(1f)
            page.toInt()..kotlin.math.ceil(page).toInt()
        }
    }
    IntroTheme(appearance, progress, buttonColors) { shown, current ->
        val interactive = enabled && current
        val palette = LocalPalette.current
        Box(Modifier.fillMaxSize()) {
            BoxWithConstraints(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(bottom = 107.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                val compact = maxHeight < 380.dp || LocalDensity.current.fontScale > 1.35f || maxWidth < 300.dp
                val extra = (maxHeight - 685.dp).coerceIn(0.dp, 28.dp)
                Column(Modifier.widthIn(max = 600.dp).fillMaxSize()
                    .padding(top = if (compact) 4.dp else 14.dp + extra * .3f)) {
                    val back = Modifier.padding(start = 12.dp).size(48.dp)
                        .entrance(progress, 240f, 520f, 8f)
                    val backLabel = stringResource(R.string.intro_back)
                    if (shown.style == UiStyle.ORUVIA) {
                        Box(back, contentAlignment = Alignment.Center) {
                            CouiOpen17TopBarButton(onClick = onBack, enabled = interactive) {
                                FlatToolIcon(FlatToolSymbol.Back, backLabel)
                            }
                        }
                    } else Box(
                        back.clip(CircleShape).clickable(enabled = interactive, role = Role.Button, onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(CouiR.drawable.coui_open_17_back), backLabel, tint = palette.foreground)
                    }
                    Box(Modifier.weight(1f)) {
                        for (index in visible) key(index) {
                            val step = IntroStep.entries[index]
                            val scrollState = if (step == IntroStep.Agreements) agreementScroll else rememberScrollState()
                            val scroll = Modifier.verticalScroll(scrollState, enabled = interactive)
                            Column(Modifier.fillMaxSize().testTag("intro-" + step.name)
                                .then(if (compact) scroll else Modifier)) {
                                Spacer(Modifier.height(if (compact) 4.dp else 6.dp + extra * .4f))
                                Column(Modifier.padding(horizontal = 24.dp)
                                    .entrance(progress, 260f, 600f, 24f)
                                    .graphicsLayer {
                                        val offset = index - progress().coerceAtLeast(1f)
                                        alpha = 1f - IntroTiming.ease(0f, .62f, abs(offset))
                                    }) {
                                    val title = when (step) {
                                        IntroStep.Language -> R.string.intro_language_title
                                        IntroStep.Theme -> R.string.intro_appearance_title
                                        IntroStep.Colors -> R.string.theme_colors
                                        IntroStep.Icons -> if (shown.supportsFeatureBackground)
                                            R.string.intro_icons_title else R.string.intro_icon_only_title
                                        IntroStep.Navigation -> R.string.intro_navigation_title
                                        IntroStep.Agreements -> R.string.about_agreements
                                        IntroStep.Transfer -> R.string.intro_transfer_title
                                        IntroStep.Permissions -> R.string.intro_permissions_title
                                        IntroStep.Mark -> error("The logo is drawn by IntroView")
                                    }
                                    BasicText(stringResource(title), Modifier.semantics { heading() },
                                        style = TextStyle(color = palette.foreground, fontSize = 32.sp,
                                            fontWeight = FontWeight.SemiBold, lineHeight = 39.sp))
                                    val summary = when (step) {
                                        IntroStep.Language -> R.string.intro_language_summary
                                        IntroStep.Theme -> R.string.intro_appearance_summary
                                        IntroStep.Colors -> if (shown.style == UiStyle.ORUVIA)
                                            R.string.intro_oruvia_colors_summary else R.string.intro_colors_summary
                                        IntroStep.Icons -> if (shown.supportsFeatureBackground)
                                            R.string.intro_icons_summary else R.string.intro_icon_only_summary
                                        IntroStep.Navigation -> R.string.intro_navigation_summary
                                        IntroStep.Transfer -> R.string.intro_transfer_summary
                                        IntroStep.Permissions -> R.string.intro_permissions_summary
                                        else -> null
                                    }
                                    if (summary != null) {
                                        Spacer(Modifier.height(7.dp))
                                        BasicText(stringResource(summary),
                                            style = TextStyle(color = palette.secondary,
                                                fontSize = 14.sp, lineHeight = 20.sp))
                                    }
                                }
                                Spacer(Modifier.height(10.dp + extra * .3f))
                                Box(Modifier.fillMaxWidth()
                                    .graphicsLayer {
                                        val offset = index - progress().coerceAtLeast(1f)
                                        translationX = offset * size.width * if (rtl) -1f else 1f
                                        scaleX = 1f - .1f * abs(offset)
                                        scaleY = scaleX
                                    }
                                    .then(if (interactive) Modifier else Modifier.pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                        }
                                    })
                                    .then(if (compact) Modifier else Modifier.weight(1f).then(scroll))
                                    .entrance(progress, 350f, 720f, 26f)) {
                                    when (step) {
                                        IntroStep.Language -> Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                                            .selectableGroup()) {
                                            LanguageChoices(selection, progress, onSelect)
                                        }
                                        IntroStep.Theme -> IntroAppearance(shown, preview, onAppearance)
                                        IntroStep.Colors -> IntroColors(shown, onAppearance)
                                        IntroStep.Icons -> IntroIcons(shown, interactive, onAppearance)
                                        IntroStep.Navigation -> IntroNavigation(shown, interactive, onAppearance)
                                        IntroStep.Transfer -> IntroTransfer(transfer, interactive, chooseFile, discardFile)
                                        IntroStep.Permissions -> IntroPermissions(transfer, interactive, discardFile)
                                        IntroStep.Agreements -> Column {
                                            ProjectAgreement(shown.style.kit)
                                            AgreementAcceptance(shown.style, agreementAccepted, interactive, onAgreementChange)
                                        }
                                        IntroStep.Mark -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
            }
            IntroProgress(progress, Modifier.align(Alignment.BottomCenter).offset(y = (-90).dp)
                .fillMaxWidth().height(8.dp))
        }
    }
}

@Composable
private fun AgreementAcceptance(style: UiStyle, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp)
            .clip(palette.shape).background(palette.card)
            .testTag("introAgreementAccept")
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // One focus target for the whole row, including the label.
        if (style.isCoui) CouiOpen17Checkbox(ToggleableState(checked), onCheckedChange = null)
        else Checkbox(checked, onCheckedChange = null)
        BasicText(stringResource(R.string.agreement_accept), Modifier.padding(start = 12.dp),
            style = TextStyle(color = palette.foreground, fontSize = 15.sp, lineHeight = 21.sp,
                fontWeight = FontWeight.Medium))
    }
}

@Composable
private fun LanguageChoices(
    selection: AppLanguage,
    progress: () -> Float,
    onSelect: (AppLanguage) -> Unit,
) {
    val system = stringResource(R.string.language_system)
    val kit = LocalAppearance.current.style.kit
    val rows: List<Slot> = AppLanguage.entries.mapIndexed { index, language ->
        @Composable {
            val checked = language == selection
            val start = 350f + index * 14f
            kit.Item(
                title = language.nativeName.ifEmpty { system },
                modifier = Modifier.entrance(progress, start, start + 310f, 14f)
                    .semantics {
                        role = Role.RadioButton
                        selected = checked
                    },
                onClick = { if (!checked) onSelect(language) },
                trailing = { IntroRadio(checked) },
            )
        }
    }
    kit.Group(title = null, items = rows, bottomPadding = 0.dp)
}

// The same timestamp drives entry, gesture scrubbing and a cancelled back gesture.
private fun Modifier.entrance(
    progress: () -> Float,
    start: Float,
    end: Float,
    distanceDp: Float,
) = graphicsLayer {
    val t = ((800f * progress() - start) / (end - start)).coerceIn(0f, 1f)
    alpha = IntroTiming.ease(0f, .78f, t).coerceIn(0f, 1f)
    val response = IntroTiming.spring(t, 8.3f, .73f)
    translationY = distanceDp.dp.toPx() * (1f - response) * (1f - IntroTiming.ease(.85f, 1f, t))
}

@Composable
internal fun IntroRadio(checked: Boolean) {
    val style = LocalAppearance.current.style
    val palette = LocalPalette.current
    if (style == UiStyle.MD3E) {
        RadioButton(checked, onClick = null, modifier = Modifier.size(24.dp))
        return
    }
    val mark = if (palette.primary.luminance() > .27f) Color.Black else Color.White
    val amount by animateFloatAsState(
        if (checked) 1f else 0f,
        tween(300, easing = CubicBezierEasing(.2f, 0f, 0f, 1f)),
        label = "introLanguageRadio",
    )
    Canvas(Modifier.size(24.dp)) {
        val scale = 1f + .08f * (1f - abs(2f * amount - 1f))
        if (amount < 1f) {
            drawCircle(palette.foreground.copy(alpha = .36f), 9.2.dp.toPx() * scale, alpha = 1f - amount,
                style = Stroke(1.3.dp.toPx()))
        }
        if (amount > 0f) {
            drawCircle(palette.primary, 10.dp.toPx() * scale, alpha = amount)
            if (style == UiStyle.COUI) {
                drawCircle(palette.onPrimary, 6.dp.toPx() * amount, alpha = amount)
                return@Canvas
            }
            val gap = 3.6.dp.toPx() * amount
            val radius = 1.25.dp.toPx() * amount
            for (y in -1..1) for (x in -1..1) {
                drawCircle(mark, radius, center + Offset(x * gap, y * gap), alpha = amount)
            }
        }
    }
}
