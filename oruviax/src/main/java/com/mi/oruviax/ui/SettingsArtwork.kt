package com.mi.oruviax.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.OtaArtwork
import com.mi.oruviax.scopes.OtaCrop
import com.mi.oruviax.scopes.WalletArtwork
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ArtworkDraft(
    val original: OtaArtwork?,
    val temp: File?,
    preview: Drawable? = null,
    initialCrop: OtaCrop = if (temp == null) original?.crop ?: OtaCrop() else OtaCrop()
) {
    var image by mutableStateOf(preview)
    var crop by mutableStateOf(initialCrop)

    fun snapshot() = listOf(original?.encode().orEmpty(), temp?.name.orEmpty(),
        crop.x.toString(), crop.y.toString(), crop.zoom.toString())

    fun dispose(recreating: Boolean) {
        (image as? Animatable)?.stop()
        if (!recreating) temp?.delete()
    }

    companion object {
        private val stagedName = Regex("ota-[a-zA-Z0-9_-]+[.]image")

        fun restore(cacheDir: File, values: List<String>): ArtworkDraft? {
            if (values.size != 5) return null
            val original = if (values[0].isEmpty()) null else OtaArtwork.parse(values[0]) ?: return null
            val temp = if (values[1].isEmpty()) null else {
                if (!stagedName.matches(values[1])) return null
                File(cacheDir, values[1])
            }
            if (original == null && temp == null) return null
            val x = values[2].toFloatOrNull()?.takeIf { it in 0f..1f } ?: return null
            val y = values[3].toFloatOrNull()?.takeIf { it in 0f..1f } ?: return null
            val zoom = values[4].toFloatOrNull()?.takeIf { it in 1f..4f } ?: return null
            return ArtworkDraft(original, temp, initialCrop = OtaCrop(x, y, zoom))
        }
    }
}

@Composable
internal fun ArtworkSection(
    kit: UiKit, state: AppSettingsState, store: AppSettingsStore,
    cardKey: String? = null, hide: Slot? = null,
) {
    val context = LocalContext.current
    val saved = if (cardKey != null) state.cardArt[cardKey] else state.options.artwork
    val previous = if (cardKey != null) state.cardArt[WalletArtwork.PREVIOUS] else null
    val choose = if (cardKey != null) R.string.wallet_choose else R.string.ota_art_choose
    fun artworkFile(id: String) = if (cardKey != null) WalletArtwork.file(context, id) else OtaArtwork.file(context, id)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val activity = LocalActivity.current
    val saver = remember(context) {
        listSaver<ArtworkDraft?, String>(
            save = { it?.snapshot().orEmpty() },
            restore = { ArtworkDraft.restore(context.cacheDir, it) }
        )
    }
    var editor by rememberSaveable(stateSaver = saver) { mutableStateOf<ArtworkDraft?>(null) }
    val available = if (cardKey != null) state.cardEditable(cardKey) else state.editable(Option.OtaArtwork)
    val editable = available && !busy && editor == null
    fun error() = Toast.makeText(context, R.string.ota_art_error, Toast.LENGTH_LONG).show()

    fun edit(uri: Uri?, reuse: OtaArtwork? = null) {
        if (!editable) return
        busy = true
        scope.launch {
            var temp: File? = null
            try {
                val image = withContext(Dispatchers.IO) {
                    val source = when {
                        uri != null -> OtaArtwork.stage(context, uri).also { temp = it }
                        reuse != null -> {
                            val staged = File.createTempFile("ota-", ".image", context.cacheDir).also { temp = it }
                            artworkFile(reuse.id).copyTo(staged, overwrite = true)
                        }
                        else -> artworkFile(checkNotNull(saved).id)
                    }
                    OtaArtwork.preview(source)
                }
                editor = ArtworkDraft(saved, temp, image).also { if (reuse != null) it.crop = reuse.crop }
                temp = null
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                error()
            } finally {
                temp?.delete()
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) edit(uri)
    }
    val pickImage: Slot = {
        SearchAnchor(choose) {
            kit.Item(stringResource(choose), enabled = editable,
                summary = if (state.loaded && !available && cardKey !in state.savingCards)
                    stringResource(R.string.launcher_framework_unavailable) else null,
                onClick = { runCatching { picker.launch("image/*") }.onFailure { error() } },
                trailing = { kit.Chevron() })
        }
    }
    kit.Group(if (cardKey == null) stringResource(R.string.ota_art_section) else null, buildList<Slot> {
        add {
            kit.ExpandableRow(saved != null, header = pickImage, body = {
                kit.JoinedRows(listOf<Slot>(
                    { kit.Item(stringResource(R.string.ota_art_crop), enabled = editable,
                        onClick = { edit(null) }, trailing = { kit.Chevron() }) },
                    { kit.Item(stringResource(R.string.ota_art_restore), enabled = editable, onClick = {
                        if (cardKey == null) store.changeArtwork(null)
                        else if (!store.changeCardArt(cardKey, saved, null)) error()
                    }) }
                ))
            })
        }
        if (previous != null) add { kit.Item(stringResource(R.string.wallet_previous_art), enabled = editable,
            onClick = { edit(null, previous) }, trailing = { kit.Chevron() }) }
        if (hide != null) add(hide)
    })

    val active = editor
    LaunchedEffect(active) {
        if (active == null || active.image != null) return@LaunchedEffect
        try {
            active.image = withContext(Dispatchers.IO) {
                OtaArtwork.preview(active.temp ?: artworkFile(checkNotNull(active.original).id))
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            if (editor === active) editor = null
            error()
        }
    }
    DisposableEffect(active) {
        onDispose {
            active?.dispose(recreating = editor === active && activity?.isChangingConfigurations == true)
        }
    }
    val image = active?.image
    kit.Dialog(if (active == null || image == null || !state.loaded) null else {
        DialogSpec(
            title = stringResource(R.string.ota_art_crop), summary = stringResource(R.string.ota_art_help),
            accept = stringResource(android.R.string.ok), cancel = stringResource(android.R.string.cancel),
            dismiss = { if (!busy) editor = null },
            confirm = {
                if (!busy && editor === active) {
                    busy = true
                    scope.launch {
                        var unclaimed: File? = null
                        try {
                            val crop = active.crop
                            val art = withContext(Dispatchers.IO) {
                                active.temp?.let { file ->
                                    val newArt = if (cardKey != null) WalletArtwork.store(context, file, crop)
                                        else OtaArtwork.store(context, file, crop)
                                    newArt.also { unclaimed = artworkFile(it.id) }
                                } ?: checkNotNull(active.original).copy(crop = crop)
                            }
                            val latest = store.state.value
                            if (cardKey != null) {
                                if (store.changeCardArt(cardKey, active.original, art)) unclaimed = null else error()
                            } else if (latest.editable(Option.OtaArtwork) && latest.options.artwork == active.original) {
                                store.changeArtwork(art)
                                unclaimed = null
                            } else error()
                            editor = null
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            error()
                        } finally {
                            unclaimed?.delete()
                            busy = false
                        }
                    }
                }
            },
            content = { ArtworkPreview(active, image, state.options.on(Option.AboutLayout), cardKey != null) }
        )
    })
}

private fun cardRatio(context: Context, width: Int, classic: Boolean): Float {
    val fallback = (width - 32).coerceAtLeast(1) / 234f
    if (classic) return fallback
    return runCatching {
        val host = context.packageManager.getResourcesForApplication(Hosts.Settings)
        fun dp(key: String) = host.getDimension(host.getIdentifier(key, "dimen", Hosts.Settings)) / host.displayMetrics.density
        (width - dp("preference_card_margin_start") - dp("preference_card_margin_end")) / dp("about_device_ota_item_height")
    }.getOrNull()?.takeIf { it.isFinite() && it > 0f } ?: fallback
}

@Composable
private fun ArtworkPreview(editor: ArtworkDraft, image: Drawable, classic: Boolean, wallet: Boolean) {
    val context = LocalContext.current
    val width = LocalConfiguration.current.screenWidthDp
    val ratio = remember(context, width, classic, wallet) { if (wallet) 1.586f else cardRatio(context, width, classic) }
    val w = image.intrinsicWidth
    val h = image.intrinsicHeight
    AndroidView(
        modifier = Modifier.fillMaxWidth().aspectRatio(ratio).pointerInput(editor) {
            detectTransformGestures { center, pan, factor, _ ->
                editor.crop = editor.crop.transform(size.width, size.height, w, h, center.x, center.y, pan.x, pan.y, factor)
            }
        },
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.MATRIX
                setImageDrawable(image)
                (image as? Animatable)?.start()
                addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyCrop(editor.crop) }
            }
        },
        update = { it.applyCrop(editor.crop) }
    )
}

private fun ImageView.applyCrop(crop: OtaCrop) {
    val w = drawable.intrinsicWidth
    val h = drawable.intrinsicHeight
    if (minOf(width, height, w, h) <= 0) return
    val factor = maxOf(width.toFloat() / w, height.toFloat() / h) * crop.zoom
    imageMatrix = Matrix().apply {
        setScale(factor, factor)
        postTranslate((width - factor * w) * crop.x, (height - factor * h) * crop.y)
    }
}
