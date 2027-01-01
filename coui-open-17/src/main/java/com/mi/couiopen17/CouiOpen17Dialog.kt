// Adapted from MiToverG422/ONextBox (ee2d691), ui/common/ColorOs17Dialog.kt
package com.mi.couiopen17

import android.graphics.Path
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.doOnLayout
import androidx.compose.ui.viewinterop.AndroidView
import com.mi.uifoundation.ProgressButtonContent

internal val LocalCouiOpen17DialogContent = staticCompositionLocalOf { false }

// Settings .301 coui_alert_dialog_builder_title_scroll_max_height, h300dp and h560dp.
internal fun dialogTitleLimit(heightDp: Int) = when {
    heightDp < 300 -> 80.dp
    heightDp < 560 -> 120.dp
    else -> 160.dp
}

private object DialogSpacing {
    val ContentInset = 24.dp
    val CustomVerticalInset = 8.dp
    val TitleTop = 24.dp
    val TitleBottom = 6.dp
    val ButtonInset = 16.dp
    val ButtonGap = 8.dp
    val ButtonCenterInset = 4.dp
    val ButtonLabelInset = 12.dp
    val ChoiceIndicator = 24.dp
    val ChoiceEndGap = 16.dp
    val ButtonTop = 4.dp
    val ButtonHeight = 44.dp
    val MultilineButtonHeight = 56.dp
    val ChoiceHighlightOutset = 8.dp
    val ChoiceHighlightVerticalInset = 2.dp
    val ChoiceHighlightRadius = 28.dp
}

/** Widths are in pixels after the two 16dp button-bar edge insets. */
internal data class DialogButtonLayout(
    val stacked: Boolean,
    val positiveMultiline: Boolean,
    val negativeMultiline: Boolean,
)

internal fun dialogButtonLayout(
    width: Int, centerInset: Int, labelInset: Int, positiveWidth: Int, negativeWidth: Int?,
): DialogButtonLayout {
    // COUIButtonBarLayout divides before subtracting the central inset; the
    // label's left and right padding are rounded separately on fractional densities.
    val half = width / 2 - centerInset - 2 * labelInset
    val full = width - 2 * labelInset
    return DialogButtonLayout(
        stacked = negativeWidth != null && (positiveWidth > half || negativeWidth > half),
        positiveMultiline = positiveWidth > full,
        negativeMultiline = negativeWidth != null && negativeWidth > full,
    )
}

/** Match the title and message scroll views without masking the material behind them. */
@Composable
private fun Modifier.dialogScroll(): Modifier {
    val scroll = rememberScrollState()
    if (scroll.maxValue !in 1 until Int.MAX_VALUE) return verticalScroll(scroll)
    return graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithCache {
            val fade = minOf(32.dp.toPx(), size.height / 2f)
            if (fade <= 0f) return@drawWithCache onDrawWithContent { drawContent() }
            val top = Brush.verticalGradient(listOf(Color.Black, Color.Transparent), endY = fade)
            val bottom = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = size.height - fade)
            onDrawWithContent {
                drawContent()
                if (scroll.canScrollBackward) {
                    drawRect(top, alpha = (scroll.value / fade).coerceIn(0f, 1f), blendMode = BlendMode.DstOut)
                }
                if (scroll.canScrollForward) {
                    drawRect(bottom, alpha = ((scroll.maxValue - scroll.value) / fade).coerceIn(0f, 1f), blendMode = BlendMode.DstOut)
                }
            }
        }.verticalScroll(scroll)
}

private data class DialogPresentation(
    val title: String?,
    val summary: String?,
    val negativeText: String,
    val positiveText: String,
    val positiveEnabled: Boolean,
    val destructive: Boolean,
    val content: (@Composable () -> Unit)?,
)

internal class CouiOpen17DialogShape(private val session: CouiOpen17RenderSession) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val rect = RectF(0f, 0f, size.width, size.height)
        val radius = with(density) { PanelCornerDp.dp.toPx() }.coerceAtMost(size.minDimension / 2f)
        return Outline.Generic(contour(rect, radius))
    }

    fun contour(rect: RectF, radius: Float): androidx.compose.ui.graphics.Path {
        val path = Path()
        if (rect.isEmpty) return path.asComposePath()
        if (session.native) {
            if (addOplusSmoothRoundRect(path, rect, radius, weight = MaterialContour.Panel.weight)) return path.asComposePath()
            path.rewind()
            session.fail(RenderCapability.PATH, "Dialog smooth contour unavailable")
        }
        MaterialContour.Panel.addTo(path, rect, radius)
        return path.asComposePath()
    }

}

@Composable
fun CouiOpen17ConfirmDialog(
    show: Boolean,
    title: String?,
    summary: String?,
    negativeText: String,
    positiveText: String,
    onDismissRequest: () -> Unit,
    onNegative: () -> Unit,
    onPositive: () -> Unit,
    onDismissFinished: (() -> Unit)?,
    content: (@Composable () -> Unit)?,
    positiveEnabled: Boolean = true,
    destructive: Boolean = false,
) {
    val darkTheme = LocalCouiOpen17Dark.current
    val density = LocalDensity.current
    val dimProgress by animateFloatAsState(if (show) 1f else 0f, tween(200), label = "C17DialogDim")
    val currentPresentation = DialogPresentation(title, summary, negativeText, positiveText, positiveEnabled, destructive, content)
    var lastVisiblePresentation by remember { mutableStateOf(currentPresentation) }
    SideEffect {
        if (show) lastVisiblePresentation = currentPresentation
    }
    // Dismissal can clear the caller's selection before the window finishes sliding out.
    val presentation = if (show) currentPresentation else lastVisiblePresentation
    // Keep the window host alive until its exit and predictive-back transitions finish.
    val titleLimit = dialogTitleLimit(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp)
    val dim = CouiOpen17Theme.colorScheme.windowDimming.alpha
    CouiOpen17Theme(colors = CouiOpen17Theme.colorScheme.copy(windowDimming = Color.Black.copy(alpha = dim))) {
        CouiOpen17DialogWindow(
            show = show,
            onDismissRequest = onDismissRequest,
            onDismissFinished = onDismissFinished,
        ) {
            val effects = LocalCouiOpen17Effects.current
            val session = LocalCouiOpen17Render.current
            val nativeGeneration = if (session.native && effects.backgroundBlur) session.generation else null
            val panelShape = remember(session, nativeGeneration) { CouiOpen17DialogShape(session) }
            CouiOpen17DialogSystemBars(darkTheme, dim * dimProgress)
            Box(Modifier.fillMaxWidth().graphicsLayer { shape = panelShape; clip = true }) {
                // The native drawable and the sampled backdrop are mutually exclusive.
                val fallback = if (darkTheme) Color(0xFF1E1E1E) else Color.White
                if (!effects.backgroundBlur) {
                    Box(Modifier.matchParentSize().background(fallback))
                } else if (nativeGeneration == null) {
                    CouiOpen17WindowBackdrop(
                        modifier = Modifier.matchParentSize(),
                        shape = panelShape,
                        contour = MaterialContour.Panel,
                        dark = darkTheme,
                        fallback = fallback,
                    )
                }
                key(session, darkTheme, density.density, effects.backgroundBlur, effects.outline) {
                    AndroidView(
                        factory = {
                            CouiOpen17DialogMaterialView(
                                it, darkTheme, CouiOpen17DialogMaterialView.Kind.Panel,
                                effects = effects, session = session, density = density.density,
                            )
                        },
                        modifier = Modifier.matchParentSize(),
                        update = { it.syncMaterial(nativeGeneration) },
                    )
                }
                val titleOnly = presentation.summary == null && presentation.content == null
                Column(Modifier.fillMaxWidth()) {
                    presentation.title?.takeIf { it.isNotBlank() }?.let {
                        Box(
                            Modifier.fillMaxWidth().padding(
                                start = DialogSpacing.ContentInset, end = DialogSpacing.ContentInset,
                                top = DialogSpacing.TitleTop,
                                bottom = DialogSpacing.TitleBottom + if (titleOnly) 16.dp else 0.dp,
                            ),
                        ) {
                            BasicText(
                                text = it,
                                modifier = Modifier.fillMaxWidth().heightIn(max = titleLimit)
                                    .dialogScroll(),
                                style = dialogTextStyle(18, if (darkTheme) Color(0xE6FFFFFF) else Color(0xE6000000), FontWeight(550), TextAlign.Center, 1.1429f),
                            )
                        }
                    }
                    Column(Modifier.weight(1f, fill = false).dialogScroll()) {
                        presentation.summary?.let {
                            var multiline by remember(it) { mutableStateOf(false) }
                            BasicText(
                                text = it,
                                modifier = Modifier.fillMaxWidth().padding(
                                    start = DialogSpacing.ContentInset, end = DialogSpacing.ContentInset,
                                    top = if (presentation.title.isNullOrBlank()) 22.dp else 0.dp,
                                    bottom = if (presentation.content == null) 16.dp else 4.dp,
                                ),
                                style = dialogTextStyle(13, if (darkTheme) Color(0x8AFFFFFF) else Color(0x8A000000), FontWeight.Normal, if (multiline) TextAlign.Start else TextAlign.Center, 1.1739f),
                                onTextLayout = { multiline = it.lineCount > 1 },
                            )
                        }
                        presentation.content?.let { customContent ->
                            Column(
                                Modifier.fillMaxWidth().padding(
                                    horizontal = DialogSpacing.ContentInset,
                                    vertical = DialogSpacing.CustomVerticalInset,
                                ).then(
                                    if (presentation.title.isNullOrBlank() && presentation.summary == null) Modifier.padding(top = 16.dp)
                                    else Modifier,
                                ),
                            ) {
                                CompositionLocalProvider(LocalCouiOpen17DialogContent provides true) {
                                    customContent()
                                }
                            }
                        }
                    }
                    CompositionLocalProvider(LocalCouiOpen17DialogContent provides true) {
                        CouiOpen17DialogButtonBar(presentation, darkTheme, onNegative, onPositive)
                    }
                }
            }
        }
    }
}

@Composable
private fun CouiOpen17DialogButtonBar(
    presentation: DialogPresentation,
    darkTheme: Boolean,
    onNegative: () -> Unit,
    onPositive: () -> Unit,
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val style = dialogTextStyle(16, Color.White, FontWeight.Medium, TextAlign.Center, 1.1579f)
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(
            start = DialogSpacing.ButtonInset, end = DialogSpacing.ButtonInset,
            top = DialogSpacing.ButtonTop,
            bottom = DialogSpacing.ButtonInset,
        ),
    ) {
        val negative = presentation.negativeText.takeIf { it.isNotBlank() }
        fun labelWidth(text: String): Int {
            val measure = textMeasurer.measure(text, style, softWrap = false)
            return if (measure.lineCount > 1) Int.MAX_VALUE else measure.size.width
        }
        val layout = dialogButtonLayout(
            width = constraints.maxWidth,
            centerInset = with(density) { DialogSpacing.ButtonCenterInset.roundToPx() },
            labelInset = with(density) { DialogSpacing.ButtonLabelInset.roundToPx() },
            positiveWidth = labelWidth(presentation.positiveText),
            negativeWidth = negative?.let(::labelWidth),
        )
        val positiveHeight = if (layout.positiveMultiline)
            DialogSpacing.MultilineButtonHeight else DialogSpacing.ButtonHeight
        @Composable fun positive(modifier: Modifier) {
            CouiOpen17Button(presentation.positiveText, true, onPositive, modifier, darkTheme, positiveHeight,
                enabled = presentation.positiveEnabled, destructive = presentation.destructive)
        }
        if (negative == null) {
            positive(Modifier.fillMaxWidth())
        } else if (presentation.destructive || layout.stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(DialogSpacing.ButtonGap)) {
                positive(Modifier.fillMaxWidth())
                CouiOpen17Button(
                    negative, false, onNegative, Modifier.fillMaxWidth(), darkTheme,
                    if (layout.negativeMultiline) DialogSpacing.MultilineButtonHeight else DialogSpacing.ButtonHeight,
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(DialogSpacing.ButtonGap)) {
                CouiOpen17Button(presentation.negativeText, false, onNegative, Modifier.weight(1f), darkTheme)
                positive(Modifier.weight(1f))
            }
        }
    }
}

private fun dialogTextStyle(size: Int, color: Color, weight: FontWeight, alignment: TextAlign, lineHeight: Float) = TextStyle(
    color = color,
    fontSize = size.sp,
    fontFamily = FontFamily.SansSerif,
    fontWeight = weight,
    textAlign = alignment,
    lineHeight = lineHeight.em,
    platformStyle = PlatformTextStyle(includeFontPadding = true),
)

@Composable
fun CouiOpen17DialogChoice(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val darkTheme = LocalCouiOpen17Dark.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val highlight = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        highlight.animateTo(if (pressed) 1f else 0f,
            tween(if (pressed) 180 else 360, easing = LinearEasing))
    }
    val pressColor = if (darkTheme) Color(0x26FFFFFF) else Color(0x14000000)
    val session = LocalCouiOpen17Render.current
    val choiceShape = remember(session, session.native) { CouiOpen17DialogShape(session) }
    Box(
        Modifier.fillMaxWidth()
            .drawWithCache {
                val outset = DialogSpacing.ChoiceHighlightOutset.toPx()
                val verticalInset = DialogSpacing.ChoiceHighlightVerticalInset.toPx()
                val rect = RectF(-outset, verticalInset, size.width + outset,
                    (size.height - verticalInset).coerceAtLeast(verticalInset))
                val radius = DialogSpacing.ChoiceHighlightRadius.toPx()
                    .coerceAtMost(rect.height() / 2f)
                val highlightPath = choiceShape.contour(rect, radius)
                onDrawBehind {
                    drawPath(highlightPath, pressColor.copy(alpha = pressColor.alpha * highlight.value))
                }
            }
            .selectable(selected = selected, role = Role.RadioButton, interactionSource = interactions,
                indication = null, onClick = onClick)
            .heightIn(min = 48.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val primary = CouiOpen17Theme.colorScheme.primary
        val textColor = if (darkTheme) Color(0xE6FFFFFF) else Color(0xE6000000)
        BasicText(
            text = title,
            modifier = Modifier.fillMaxWidth().padding(
                end = DialogSpacing.ChoiceIndicator + DialogSpacing.ChoiceEndGap,
                top = 10.dp, bottom = 10.dp,
            ).heightIn(min = 22.dp),
            style = dialogTextStyle(16, textColor,
                FontWeight.Medium, TextAlign.Start, 1.158f),
        )
        // coui_select_dialog_singlechoice reserves a 24dp radio slot in either state.
        val progress by animateFloatAsState(if (selected) 1f else 0f, tween(300), label = "DialogRadio")
        val strokeColor = if (darkTheme) Color(0x4DFFFFFF) else Color(0x42000000)
        Canvas(Modifier.align(Alignment.CenterEnd).size(DialogSpacing.ChoiceIndicator)) {
            val scale = 1f + .08f * (1f - kotlin.math.abs(2f * progress - 1f))
            drawCircle(strokeColor, 9.2.dp.toPx() * scale, alpha = 1f - progress, style = Stroke(1.3.dp.toPx()))
            drawCircle(primary, 10.dp.toPx() * scale, alpha = progress)
            drawCircle(Color.White, 6.dp.toPx() * progress, alpha = progress)
        }
    }
}

@Composable
fun CouiOpen17Button(
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = LocalCouiOpen17Dark.current,
    minimumHeight: Dp = DialogSpacing.ButtonHeight,
    enabled: Boolean = true,
    buttonModifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    useBottomBarBackdrop: Boolean = false,
    materialModifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    // An idle progress button still needs the same backdrop when progress becomes null.
    val backdrop = if (useBottomBarBackdrop) LocalBottomBarBackdrop.current else LocalButtonBackdrop.current
    val density = LocalDensity.current
    val accent = if (destructive) 0xFFCC2838.toInt() else CouiOpen17Theme.colorScheme.primary.toArgb()
    val interactive = enabled && progress == null
    val dialogLabel = LocalCouiOpen17DialogContent.current
    val effects = LocalCouiOpen17Effects.current
    val touchLight = effects.buttonSpotlight(inPanel = dialogLabel)
    // Progress only locks input. Do not switch a loading button to the disabled material.
    val blur = remember(accent, primary, darkTheme, enabled) {
        dialogButtonBlur(primary, darkTheme, enabled, accent)
    }
    // The dark container is translucent white. Resolve it on the page before tinting the track.
    val track = with(CouiOpen17Theme.colorScheme) {
        surfaceContainer.compositeOver(surface).copy(alpha = .82f).toArgb()
    }
    val holder = remember { DialogButtonMaterialHolder() }
    val motion = remember(density.density) { CouiOpen17DialogButtonMotion(density.density) }
    DisposableEffect(motion) {
        onDispose { motion.dispose() }
    }
    // Keep gesture coordinates outside the moving layer to avoid feedback while dragging.
    Box(
        propagateMinConstraints = true,
        modifier = modifier.onSizeChanged { holder.size = it }.pointerInput(holder, motion, interactive) {
            if (!interactive) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                var lastPosition = down.position
                var dragged = false
                var releasedNormally = false
                motion.begin()
                val localDown = motion.localSpotlightPosition(lastPosition, holder.size)
                holder.down(localDown)
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        lastPosition = change.position
                        tracker.addPosition(change.uptimeMillis, lastPosition)
                        if (!change.pressed || event.changes.size > 1) {
                            releasedNormally = !change.pressed && event.changes.size == 1
                            if (dragged) change.consume()
                            break
                        }
                        val delta = lastPosition - down.position
                        if (delta.getDistance() > viewConfiguration.touchSlop) dragged = true
                        if (dragged) change.consume()
                        motion.drag(delta, holder.size)
                        val local = motion.localSpotlightPosition(lastPosition, holder.size)
                        holder.move(local)
                    }
                } finally {
                    val velocity = if (releasedNormally) tracker.calculateVelocity() else null
                    motion.release(holder.size, velocity?.let { Offset(it.x, it.y) } ?: Offset.Zero)
                    val local = motion.localSpotlightPosition(lastPosition, holder.size)
                    holder.release(local)
                }
            }
        },
    ) {
        // COUIButton.applyBlurEffect gates the plain mask on blur (flag 2).
        // The moving light has its own flag 4. Neither changes the press spring.
        CouiOpen17PressSurface(
            onClick = onClick,
            enabled = interactive,
            modifier = buttonModifier.fillMaxWidth().graphicsLayer {
                translationX = motion.translationX
                translationY = motion.translationY
                scaleX = motion.scaleX
                scaleY = motion.scaleY
            },
            minHeight = minimumHeight,
            dark = darkTheme,
            drawPressTint = !effects.backgroundBlur,
        ) { pressTint ->
            // Observers of the visible capsule must be inside both the drag and press transforms.
            Box(
                Modifier.fillMaxWidth().heightIn(min = minimumHeight).then(materialModifier)
                    .graphicsLayer { shape = CircleShape; clip = true },
                contentAlignment = Alignment.Center,
            ) {
                val session = LocalCouiOpen17Render.current
                // The dialog button bar uses the drawable branch even on a native
                // window. A second background read here would blur the panel again.
                val nativeGeneration = if (session.native && effects.usesNativeButtonMaterial(dialogLabel))
                    session.generation else null
                val sample = if (nativeGeneration == null && effects.backgroundBlur && !dialogLabel) backdrop else null
                // Hold material identity across progress changes and backend rollback.
                key(session, darkTheme, density.density, accent, primary, enabled, dialogLabel, effects.backgroundBlur, effects.outline) {
                    if (sample != null) {
                        val colors = remember(blur) {
                            BlurColors(listOf(
                                BlendColorEntry(Color(blur.base), BlurBlendMode.SrcOver),
                                BlendColorEntry(Color(blur.overlay), if (primary) BlurBlendMode.Overlay else BlurBlendMode.SrcOver),
                            ))
                        }
                        // A solid first-frame fallback remains below the opaque sampled layer.
                        val fill = dialogButtonFill(primary, darkTheme, enabled, accent, inPanel = false, blur = false)
                        Box(Modifier.matchParentSize().background(Color(fill)).textureBlur(
                            backdrop = sample, shape = CircleShape,
                            blurRadius = blur.radiusPx / density.density, colors = colors,
                        ))
                    }
                    AndroidView(
                        factory = {
                            val kind = if (primary) CouiOpen17DialogMaterialView.Kind.Primary else CouiOpen17DialogMaterialView.Kind.Secondary
                            CouiOpen17DialogMaterialView(
                                it, darkTheme, kind, accent, effects,
                                session = session, density = density.density,
                                buttonEnabled = enabled, inPanel = dialogLabel, deferButtonForeground = true,
                            ).also(holder::bind)
                        },
                        modifier = Modifier.matchParentSize(),
                        update = {
                            it.syncMaterial(nativeGeneration)
                            it.setSampleBackdrop(sample != null)
                            it.setButtonSpotlight(touchLight, holder.held)
                            it.setButtonPressTint(pressTint().toArgb())
                            it.setButtonProgress(progress?.invoke() ?: 1f, track)
                        },
                    )
                }
                ProgressButtonContent(progress, Color.Transparent, minimumHeight) { remaining ->
                    val ink = when {
                        !enabled && darkTheme -> Color(0x28FFFFFF)
                        !enabled && primary -> Color(0x8AFFFFFF)
                        !enabled -> Color(0x42000000)
                        primary && !remaining -> Color.White
                        darkTheme -> Color(0xE6FFFFFF)
                        else -> Color(0xE6000000)
                    }
                    BasicText(
                        text = text,
                        modifier = Modifier.padding(
                            horizontal = DialogSpacing.ButtonLabelInset,
                            vertical = if (dialogLabel || useBottomBarBackdrop) 4.dp else 8.dp,
                        ),
                        maxLines = if (dialogLabel && !destructive) 2 else Int.MAX_VALUE,
                        overflow = if (dialogLabel) TextOverflow.Ellipsis else TextOverflow.Clip,
                        style = dialogTextStyle(16, ink, FontWeight.Medium, TextAlign.Center, 1.1579f),
                    )
                }
                // COUIButton.onDraw draws the drawable edge after the label, then
                // draw() applies the spotlight. Share the clipped moving capsule.
                Canvas(Modifier.matchParentSize()) {
                    holder.drawForeground(drawContext.canvas.nativeCanvas)
                }
            }
        }
    }
}

private class DialogButtonMaterialHolder {
    private var view by mutableStateOf<CouiOpen17DialogMaterialView?>(null)
    var held: Offset? = null
        private set
    var size: IntSize = IntSize.Zero

    fun drawForeground(canvas: android.graphics.Canvas) {
        view?.drawMaterialForeground(canvas)
    }

    fun bind(next: CouiOpen17DialogMaterialView) {
        view = next
        // A theme or effect switch can replace the material while pressed.
        if (held != null) next.doOnLayout {
            if (view === next) held?.let { last -> next.spotlightDown(last.x, last.y) }
        }
    }

    fun down(position: Offset) {
        held = position
        view?.spotlightDown(position.x, position.y)
    }

    fun move(position: Offset) {
        held = position
        view?.spotlightMove(position.x, position.y)
    }

    fun release(position: Offset) {
        held = null
        view?.spotlightUp(position.x, position.y)
    }
}
