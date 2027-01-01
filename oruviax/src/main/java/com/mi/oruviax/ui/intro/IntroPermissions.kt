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
import androidx.compose.ui.unit.dp
import com.mi.oruviax.ui.LocalAppearance
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.accessControls
import com.mi.oruviax.access.RootState
import com.mi.oruviax.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/** The open shackle and Finish action follow the same two live checks. */
@Composable
internal fun IntroPermissions(
    transfer: IntroTransferState = IntroTransferState(),
    interactive: Boolean = true,
    discardFile: () -> Unit = {},
) {
    val kit = LocalAppearance.current.style.kit
    val access = accessControls(kit)
    val unlocked = animateFloatAsState(if (access.status.ready) 1f else 0f, tween(260), label = "accessLock")
    val ink = kit.palette.foreground
    val accent = kit.palette.primary
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.padding(horizontal = 24.dp, vertical = 18.dp)
            .widthIn(max = 350.dp).fillMaxWidth().aspectRatio(1.45f)) {
            val pitch = size.width / 39f
            for (x in -19..19) for (y in -12..12) {
                val dx = abs(x)
                val point = center + Offset(x * pitch, y * pitch)
                val bow = if (y < -5) hypot(x.toFloat(), y + 5f) in 3.3f..5.4f
                    else dx in 4..5 && y <= -2
                val body = dx <= 7 && y in -1..9 && !(dx == 7 && (y == -1 || y == 9))
                val key = (x * x + (y - 3) * (y - 3) <= 2) || (x == 0 && y in 4..6)
                when {
                    key -> drawCircle(accent, pitch * .421f, point)
                    body -> drawCircle(ink, pitch * .405f, point)
                    bow -> drawCircle(ink, pitch * .405f,
                        point - Offset(0f, pitch * unlocked.value * ((x + 5f) * .28f + .25f)))
                    else -> {
                        val wave = abs(y - 3.5f * cos(x * .32f))
                        val fade = (1f - abs(y) / 13f) * (1f - dx / 20f)
                        drawCircle(ink, pitch * .15f, point, (.075f + .31f / (1f + wave)) * fade)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            PendingTransfer(transfer, interactive, discardFile)
            kit.Group(null, listOf<Slot>(
                { kit.Item(stringResource(R.string.intro_root_title), Modifier.testTag("introRoot"),
                    summary = access.rootLabel, enabled = access.status.root != RootState.Checking,
                    onClick = access.showRoot, trailing = { kit.Chevron() }) },
                { kit.Item(stringResource(R.string.intro_lsp_title), Modifier.testTag("introFramework"),
                    summary = access.frameworkLabel, onClick = access.showFramework, trailing = { kit.Chevron() }) },
            ), bottomPadding = 0.dp)
        }
    }
}
