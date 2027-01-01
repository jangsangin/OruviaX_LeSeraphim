package com.mi.oruviax.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import android.graphics.Path
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.mi.couiopen17.CouiOpen17Theme
import com.mi.couiopen17.couiOpen17IconPath
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal val DeskContour.maskType: Int get() = when (this) {
    DeskContour.Smooth -> 0
    DeskContour.Oval -> 1
    DeskContour.Round -> 2
}

internal fun deskAppMask(w: Int, h: Int, radius: Float, corner: Int, native: Boolean): Path {
    val size = Size(w.toFloat(), h.toFloat())
    return when (corner) {
        1 -> Path().apply { asComposePath().deskSquircle(size) }
        2 -> Path().apply { addRoundRect(0f, 0f, size.width, size.height, radius, radius, Path.Direction.CW) }
        else -> couiOpen17IconPath(Rect(Offset.Zero, size), radius.coerceIn(0f, size.minDimension / 2f), native)
    }
}

internal class DeskBitmapMask(image: Bitmap, val contour: Path) {
    val shader = BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
}

// Publish a complete generation to the grid, drag layer and folder together.
// A compact entry retains just one bitmap until an extended size is needed.
internal class DeskIconSet(
    val single: Bitmap, val wide: Bitmap = single, val tall: Bitmap = single, val large: Bitmap = single,
    val glow: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(deskCoverColor(single)),
    val masks: Map<Bitmap, DeskBitmapMask> = emptyMap(),
) {
    val extended get() = wide !== single

    operator fun get(w: Int, h: Int) = when {
        w == 2 && h == 2 -> large
        w == 2 -> wide
        h == 2 -> tall
        else -> single
    }

    fun at(extent: Offset) = get(if (extent.x > single.width + 1) 2 else 1,
        if (extent.y > single.height + 1) 2 else 1)
}

internal fun DeskAppIcons.renderSet(
    grid: DeskMetrics, style: DeskStyle, density: Float, extended: Boolean = true,
): DeskIconSet? {
    val masks = mutableMapOf<Bitmap, DeskBitmapMask>()
    fun read(w: Int, h: Int): Bitmap? {
        val width = if (w == 2) grid.w2 else grid.side
        val height = grid.side + (h - 1) * grid.cell.height
        val corner = style.contourFor(w, h).maskType
        return load(w, h, width.roundToInt(), height.roundToInt(), style.radiusFor(w, h) * density, corner, masks)
    }
    val single = read(1, 1) ?: return null
    val glow = if (lastSource == "framework") androidx.compose.ui.graphics.Color.White
        else androidx.compose.ui.graphics.Color(deskCoverColor(single))
    if (!extended) return DeskIconSet(single, glow = glow, masks = masks)
    return DeskIconSet(single, read(2, 1) ?: return null, read(1, 2) ?: return null,
        read(2, 2) ?: return null, glow, masks)
}

internal data class DeskIconRequest(
    val version: Int, val config: Long?, val dark: Boolean, val native: Boolean, val density: Float,
    val side: Float, val wide: Float, val stride: Float, val corner: Int, val iconDp: Float,
    val manualShape: Boolean, val dots: DeskDotTone? = null, val language: String? = null,
)

// As in the original catalogue, bound the number of simultaneous drawable
// decodes. Keep package selection off the main thread, including cold starts.
private val deskIconLoader = Dispatchers.IO.limitedParallelism(2)

@Composable
internal fun rememberONextBoxTargets(tiles: List<FeatureTile>): Map<FeatureTile, DeskAppTarget> {
    val targets = remember(tiles) {
        val sources = mutableMapOf<List<String>, DeskAppTarget>()
        buildMap<FeatureTile, DeskAppTarget> {
            for (tile in tiles) {
                val packages = tile.feature?.packages?.distinct().orEmpty()
                if (packages.isEmpty()) continue
                put(tile, sources.getOrPut(packages) {
                    DeskAppTarget(packages.first(), iconPackages = packages)
                })
            }
        }
    }
    // Observe while the pager is parked too. Cached icons survive a tab switch.
    ObserveDeskPackages(targets)
    return targets
}

@Composable
private fun ObserveDeskPackages(targets: Map<FeatureTile, DeskAppTarget>) {
    if (targets.isEmpty()) return
    val app = LocalContext.current.applicationContext
    DisposableEffect(app, targets) {
        val sources = targets.values.distinct()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val pkg = intent.data?.schemeSpecificPart ?: return
                for (source in sources) if (pkg in source.iconPackages) source.iconVersion++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        app.registerReceiver(receiver, filter)
        onDispose { app.unregisterReceiver(receiver) }
    }
}

@Composable
internal fun BindDeskIcons(grid: DeskMetrics, style: DeskStyle) {
    val targets = LocalDeskTargets.current
    if (targets.isEmpty()) return
    if (targets.values.any { it.openApp != null }) ObserveDeskPackages(targets)
    val app = LocalContext.current.applicationContext
    val config = rememberDeskUxConfig()
    val density = LocalDensity.current.density
    val dark = isSystemInDarkTheme()
    val native = CouiOpen17Theme.nativeContours
    // Oruvia draws its own dot icons. Other styles keep the icons of the target apps.
    val tone = if (LocalAppearance.current.style == UiStyle.ORUVIA) DeskDotTone.onPage(deskIsDark) else null
    val language = LocalConfiguration.current.locales[0].language
    val features = remember(targets) { targets.entries.associate { it.value to it.key.feature } }
    val storage = checkNotNull(LocalDeskStorage.current)
    val manualShape = !storage.followSystem
    val desk = LocalDeskDepth.current?.editor
    // Do not parse saved folders on the first Home frame. Once the editor is
    // attached it owns the layout, including edits made before a tab switch.
    val saved = remember(storage, grid.columns) { mutableStateOf<DeskLayout?>(null) }
    val layout = if (desk != null) {
        val current = desk.layout
        SideEffect { saved.value = current }
        current
    } else {
        if (saved.value == null) LaunchedEffect(storage, grid.columns) {
            saved.value = withContext(Dispatchers.Default) { storage.load(grid.columns, storage.tiles.map { it.name }) }
        }
        saved.value ?: return
    }
    val byId = remember(targets) { targets.entries.associate { it.key.name to it.value } }
    val ordered = remember(byId, layout) {
        buildSet {
            for (item in layout.items) {
                if (item.folder) item.firstPreviewMembers().mapNotNullTo(this) { byId[it] }
                else byId[item.id]?.let { add(it) }
            }
            // Hidden folder pages follow the visible icons and their previews.
            addAll(byId.values)
        }
    }
    val enlarged = remember(byId, layout) {
        layout.items.filter { it.w > 1 || it.h > 1 }.mapNotNullTo(mutableSetOf()) { byId[it.id] }
    }
    val focused = byId[desk?.focus]
    val resizing = byId[desk?.resize?.item?.id]
    for (target in ordered) key(target) {
        val dotted = features[target]?.takeIf { tone != null && target.openApp == null }
        val request = DeskIconRequest(target.iconVersion, config, dark, native, density,
            grid.side, grid.w2, grid.cell.height, style.corner, style.iconDp, manualShape,
            tone.takeIf { dotted != null }, language.takeIf { dotted != null })
        val extended = target.openApp != null || target in enlarged || target === focused || target === resizing
        LaunchedEffect(target, request, extended) {
            val cached = target.icons
            if (request == target.rendered && cached != null) {
                if (extended == cached.extended) return@LaunchedEffect
                if (!extended) {
                    // A landing or shrink can still read the outgoing artwork.
                    delay(1200)
                    target.icons = DeskIconSet(cached.single, glow = cached.glow,
                        masks = cached.masks.filterKeys { it === cached.single })
                    return@LaunchedEffect
                }
            }
            target.icons = withContext(deskIconLoader) {
                if (dotted != null && tone != null) {
                    return@withContext dotted.renderDotSet(tone, grid, style, density, native, extended, language)
                }
                fun read(pkg: String, fallback: Boolean = false): DeskIconSet? {
                    return try {
                        DeskAppIcons(app, pkg, target.activityName, config, dark, native, fallback, manualShape)
                            .renderSet(grid, style, density, extended)
                    } catch (e: java.util.concurrent.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("DeskIcons", "Icon resources unavailable for $pkg", e)
                        null
                    }
                }
                target.iconPackages.firstNotNullOfOrNull { read(it) }
                    ?: if (target.openApp == null) read(target.packageName, fallback = true) else null
            }
            target.rendered = request
        }
    }
}
