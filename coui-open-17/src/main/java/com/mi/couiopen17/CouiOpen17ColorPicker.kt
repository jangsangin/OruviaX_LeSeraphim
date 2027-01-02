package com.mi.couiopen17

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** ONextBox SettingsColorPicker's default HSV editor. Keep hue when changing
 * a grey or black swatch, even when several positions map to one ARGB value. */
private data class Channels(val h: Float, val s: Float, val v: Float, val a: Float) {
    fun color() = Color.hsv(h * 360f, s, v, a)
}

private fun Color.channels(): Channels {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    return Channels(hsv[0] / 360f, hsv[1], hsv[2], alpha)
}

@Composable
fun CouiOpen17ColorPicker(
    color: Color,
    onColorChange: (Color) -> Unit,
    channelLabels: List<String>,
    modifier: Modifier = Modifier,
) {
    require(channelLabels.size in 3..4)
    var channels by remember { mutableStateOf(color.channels()) }
    // An externally reset draft should replace the knob positions, but a
    // round trip through 8-bit storage should not quantize an active gesture.
    LaunchedEffect(color) {
        if (channels.color().toArgb() != color.toArgb()) channels = color.channels()
    }
    val c = channels
    fun apply(next: Channels) {
        channels = next
        onColorChange(next.color())
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.fillMaxWidth().height(26.dp).clip(CircleShape)) {
            checkerboard()
            drawRect(c.color())
        }
        ChannelBar(c.h, channelLabels[0], (0..6).map { Color.hsv(it * 60f, 1f, 1f) }) {
            apply(c.copy(h = it))
        }
        ChannelBar(c.s, channelLabels[1], listOf(c.copy(s = 0f, a = 1f).color(), c.copy(s = 1f, a = 1f).color())) {
            apply(c.copy(s = it))
        }
        ChannelBar(c.v, channelLabels[2], listOf(Color.Black, c.copy(v = 1f, a = 1f).color())) {
            apply(c.copy(v = it))
        }
        if (channelLabels.size == 4) {
            ChannelBar(c.a, channelLabels[3], listOf(c.color().copy(alpha = 0f), c.color().copy(alpha = 1f))) {
                apply(c.copy(a = it))
            }
        }
    }
}

private fun DrawScope.checkerboard() {
    val cell = 6.dp.toPx()
    drawRect(Color.White)
    for (row in 0..(size.height / cell).toInt()) {
        for (col in (row % 2)..(size.width / cell).toInt() step 2) {
            drawRect(Color.LightGray, Offset(col * cell, row * cell), Size(cell, cell))
        }
    }
}

@Composable
private fun ChannelBar(value: Float, title: String, colors: List<Color>, change: (Float) -> Unit) {
    val update by rememberUpdatedState(change)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val view = LocalView.current
    Canvas(Modifier.fillMaxWidth().height(26.dp).clip(CircleShape)
        .semantics {
            contentDescription = title
            progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
            setProgress { v ->
                val target = v.coerceIn(0f, 1f)
                if (target == value) false else { change(target); true }
            }
        }
        .pointerInput(rtl) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val rim = size.height / 2f
                var lastEnd = false
                fun set(x: Float) {
                    val fraction = ((x - rim) / (size.width - 2 * rim).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val end = fraction == 0f || fraction == 1f
                    if (end && !lastEnd) view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
                    lastEnd = end
                    update(if (rtl) 1f - fraction else fraction)
                }
                // A hue drag belongs to its original finger. Never continue
                // it at a second finger's coordinates or ignore the final UP.
                down.consume()
                set(down.position.x)
                while (true) {
                    val move = awaitPointerEvent().changes.singleOrNull() ?: break
                    if (move.id != down.id || move.isConsumed) break
                    move.consume()
                    set(move.position.x)
                    if (!move.pressed) break
                }
            }
        }) {
        val rim = size.height / 2
        if (colors.first().alpha < 1f) checkerboard()
        val width = (size.width - size.height).coerceAtLeast(1f)
        drawRect(Brush.horizontalGradient(if (rtl) colors.reversed() else colors, rim, rim + width))
        val knob = Offset(rim + width * (if (rtl) 1 - value else value), center.y)
        drawCircle(Color(0x33000000), 10.dp.toPx(), knob, style = Stroke(1.dp.toPx()))
        drawCircle(Color.White, 8.5.dp.toPx(), knob, style = Stroke(3.dp.toPx()))
    }
}
