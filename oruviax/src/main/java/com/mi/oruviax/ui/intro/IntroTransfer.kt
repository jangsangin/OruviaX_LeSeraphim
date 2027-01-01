package com.mi.oruviax.ui.intro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mi.oruviax.R
import com.mi.oruviax.ui.LocalAppearance
import com.mi.oruviax.ui.Slot
import kotlin.math.abs
import kotlin.math.cos

@Composable
internal fun IntroTransfer(
    state: IntroTransferState,
    interactive: Boolean,
    choose: () -> Unit,
    discard: () -> Unit,
) {
    val kit = LocalAppearance.current.style.kit
    val canPick = interactive && !state.preview && !state.busy && !state.applied
    val status = when (state.phase) {
        ImportPhase.Reading -> stringResource(R.string.intro_transfer_reading)
        ImportPhase.Invalid -> stringResource(R.string.intro_transfer_invalid)
        ImportPhase.Failed -> stringResource(R.string.intro_transfer_failed)
        ImportPhase.Applied -> stringResource(R.string.intro_transfer_applied)
        ImportPhase.Preview -> stringResource(R.string.intro_transfer_preview)
        ImportPhase.Ready -> stringResource(R.string.intro_transfer_ready, checkNotNull(state.count))
        else -> null
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        TransferIllustration(state)
        kit.Group(null, listOf<Slot>({
            kit.Item(
                title = stringResource(if (state.selected) R.string.intro_transfer_replace else R.string.intro_transfer_pick),
                modifier = Modifier.testTag("introTransferChoose").semantics {
                    liveRegion = LiveRegionMode.Polite
                    if (!canPick) disabled()
                },
                summary = status, enabled = canPick, onClick = choose,
                trailing = { if (!state.preview && !state.applied) kit.Chevron() },
            )
        }), bottomPadding = 12.dp)
        IntroReveal(state.selected) {
            kit.Group(null, listOf<Slot>({
                kit.Item(stringResource(R.string.intro_transfer_cancel), Modifier.testTag("introTransferCancel"),
                    enabled = canPick, onClick = discard)
            }), bottomPadding = 0.dp)
        }
    }
}

@Composable
internal fun PendingTransfer(state: IntroTransferState, interactive: Boolean, discard: () -> Unit) {
    val kit = LocalAppearance.current.style.kit
    IntroReveal(state.selected || state.busy) {
        val summary = when (state.phase) {
            ImportPhase.Failed -> stringResource(R.string.intro_transfer_failed)
            ImportPhase.Applying -> stringResource(R.string.intro_transfer_applying)
            else -> state.count?.let { stringResource(R.string.intro_transfer_ready, it) }
        }
        kit.Group(null, listOf<Slot>({
            kit.Item(
                stringResource(R.string.intro_transfer_cancel),
                Modifier.testTag("introTransferPending").semantics { liveRegion = LiveRegionMode.Polite },
                summary = summary, onClick = discard, enabled = interactive && state.selected,
            )
        }), bottomPadding = 12.dp)
    }
}

/** The dot grid shares its proportions with the permission lock. A check replaces the arrow after validation. */
@Composable
private fun TransferIllustration(state: IntroTransferState) {
    val palette = LocalAppearance.current.style.kit.palette
    val ready = animateFloatAsState(
        if (state.selected || state.applied) 1f else 0f, tween(360, easing = IntroEasing), label = "transferReady",
    )
    val lift = animateFloatAsState(if (state.busy) 1f else 0f, tween(230), label = "transferReading")
    Canvas(Modifier.padding(horizontal = 16.dp, vertical = 18.dp)
        .widthIn(max = 350.dp).fillMaxWidth().aspectRatio(1.55f)) {
        val pitch = size.width / 39f
        val t = ready.value
        for (x in -19..19) for (y in -11..11) {
            val dx = abs(x)
            val point = center + Offset(x * pitch, y * pitch)
            val tray = dx in 8..9 && y in 1..6 || dx <= 7 && y in 7..8 || dx == 8 && y == 7
            val arrow = x == 0 && y in -9..2 || dx <= 5 && y == 2 - dx
            val check = x in -5..-2 && y == x + 3 || x in -2..6 && y == -x - 1
            when {
                tray -> drawCircle(palette.foreground, pitch * .4f, point)
                arrow || check -> {
                    if (arrow) drawCircle(palette.primary, pitch * .45f,
                        point + Offset(0f, (3f * t + 1.5f * lift.value) * pitch), 1f - t)
                    if (check) drawCircle(palette.primary, pitch * .46f,
                        point - Offset(0f, (1f - t) * pitch * 2f), t)
                }
                else -> {
                    val fade = (1f - dx / 20f) * (1f - abs(y) / 12f)
                    val wave = abs(y - 3f * cos(x * .32f))
                    drawCircle(palette.foreground, pitch * .15f, point, (.08f + .32f / (1f + wave)) * fade)
                }
            }
        }
    }
}
