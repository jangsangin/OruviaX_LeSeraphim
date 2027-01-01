package com.mi.oruviax.ui

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.mi.oruviax.R
import com.mi.oruviax.scopes.AppSettingsState
import com.mi.oruviax.scopes.AppSettingsStore
import com.mi.oruviax.scopes.CardPicture
import com.mi.oruviax.scopes.CardPictureView
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.PictureCrop
import com.mi.oruviax.scopes.TextOption
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where one axis of a picture stands after it was moved by [motion] and scaled by [ratio] around [focus]. */
internal fun movedCrop(value: Float, extent: Float, source: Float, ratio: Float, focus: Float, motion: Float): Float {
    val spare = (source - extent).coerceAtLeast(0f)
    val next = source * ratio - extent
    return if (next <= 0f) .5f else ((value * spare * ratio + focus * (ratio - 1f) - motion) / next).coerceIn(0f, 1f)
}

/** Width to height of the system's card, so that the editor shows exactly what will be seen. */
private fun cardRatio(context: Context, width: Int) = runCatching {
    val settings = context.packageManager.getResourcesForApplication(Hosts.Settings)
    fun dp(name: String) = settings.getDimension(settings.getIdentifier(name, "dimen", Hosts.Settings)) / settings.displayMetrics.density
    (width - dp("preference_card_margin_start") - dp("preference_card_margin_end")) / dp("about_device_ota_item_height")
}.getOrNull()?.takeIf { it.isFinite() && it > .1f } ?: ((width - 32).coerceAtLeast(1) / 234f)

/** An edited picture: a fresh copy, or the one in use. */
private class Edited(val file: File, val fresh: Boolean, val start: PictureCrop)

@Composable
internal fun CardPictureSettings(kit: UiKit, title: String?, state: AppSettingsState, store: AppSettingsStore, hide: Slot) {
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val editable = state.editable(Option.SettingsUpdateCard)
    val current = state.options[TextOption.UpdatePicture]
    val saved = CardPicture.parse(current)
    var edited by remember { mutableStateOf<Edited?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun close() {
        edited?.takeIf { it.fresh }?.file?.delete()
        edited = null
    }
    fun perform(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { work() } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) {
                Toast.makeText(app, R.string.ota_art_error, Toast.LENGTH_LONG).show()
            } finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) perform { edited = Edited(withContext(Dispatchers.IO) { CardPicture.receive(app, uri) }, true, PictureCrop()) }
    }

    kit.Group(title, buildList<Slot> {
        add {
            kit.Item(stringResource(R.string.ota_art_choose), enabled = editable && !busy, trailing = { kit.Chevron() },
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
        }
        if (saved != null) {
            add {
                kit.Item(stringResource(R.string.ota_art_crop), enabled = editable && !busy, trailing = { kit.Chevron() },
                    onClick = { edited = Edited(CardPicture.file(app, saved.id), false, saved.crop) })
            }
            add {
                kit.Item(stringResource(R.string.ota_art_restore), enabled = editable && !busy,
                    onClick = { store.changeText(TextOption.UpdatePicture, "") })
            }
        }
        add(hide)
    })

    val target = edited
    var crop by remember(target) { mutableStateOf(target?.start ?: PictureCrop()) }
    val picture by produceState<Drawable?>(null, target) {
        value = null
        if (target == null) return@produceState
        try {
            value = withContext(Dispatchers.IO) { CardPicture.decode(ImageDecoder.createSource(target.file), 960) }
        } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) {
            Toast.makeText(app, R.string.ota_art_error, Toast.LENGTH_LONG).show()
            close()
        }
    }
    val width = LocalConfiguration.current.screenWidthDp
    val ratio = remember(app, width) { cardRatio(app, width) }
    kit.Dialog(if (target == null) null else DialogSpec(
        title = stringResource(R.string.ota_art_crop), summary = stringResource(R.string.ota_art_help),
        accept = stringResource(R.string.confirm), cancel = stringResource(R.string.cancel),
        dismiss = { if (!busy) close() },
        confirm = {
            if (picture != null) perform {
                val next = if (target.fresh) withContext(Dispatchers.IO) { CardPicture.keep(app, target.file, crop, current) }
                    else checkNotNull(saved).copy(crop = crop)
                store.changeText(TextOption.UpdatePicture, next.encode())
                close()
            }
        },
        content = {
            val view = remember(target) { CardPictureView(app) }
            AndroidView(factory = { view }, modifier = Modifier.fillMaxWidth().aspectRatio(ratio).pointerInput(target) {
                detectTransformGestures { center, pan, scaled, _ ->
                    val shown = view.drawable ?: return@detectTransformGestures
                    val zoom = (crop.zoom * scaled).coerceIn(1f, 4f)
                    val change = zoom / crop.zoom
                    val scale = view.displayScale(crop.zoom)
                    crop = PictureCrop(
                        movedCrop(crop.x, size.width.toFloat(), shown.intrinsicWidth * scale, change, center.x, pan.x),
                        movedCrop(crop.y, size.height.toFloat(), shown.intrinsicHeight * scale, change, center.y, pan.y), zoom)
                }
            }, update = {
                if (it.drawable !== picture) it.setImageDrawable(picture)
                it.crop = crop
            })
        },
    ))
}
