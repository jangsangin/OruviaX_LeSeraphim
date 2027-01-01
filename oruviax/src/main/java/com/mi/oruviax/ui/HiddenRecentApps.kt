package com.mi.oruviax.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.mi.couiopen17.CouiOpen17SearchBar
import com.mi.oruviax.R
import com.mi.oruviax.launcher.recents.RecentSettings
import com.mi.oruviax.launcher.recents.validRecentPackage
import com.mi.uifoundation.SettingsListGroup
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val SEARCH_GROUP = 1

@Composable
internal fun HiddenRecentApps(
    kit: UiKit,
    settings: RecentSettings,
    enabled: Boolean,
    update: UpdateRecent,
    padding: PaddingValues = PaddingValues(),
    header: List<Slot>? = null,
    note: Int? = null,
    accepts: (String) -> Boolean = { true },
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val search = rememberTextFieldState()
    val list = rememberLazyListState()
    val query = search.text.toString().trim()
    var lastMove by remember(query) { mutableStateOf<Pair<String, Boolean>?>(null) }
    LaunchedEffect(lastMove) {
        if (lastMove != null) {
            // Drop the temporary layer once the placement spring has settled.
            delay(450)
            lastMove = null
        }
    }
    val selected = settings.packages
    val size = with(LocalDensity.current) { 36.dp.roundToPx() }
    val icons = remember(context, locale, size) { RecentIcons(context.packageManager, size) }
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(context, icons) {
        val observer = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_PACKAGE_REMOVED &&
                    intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                intent.data?.schemeSpecificPart?.let(icons::invalidate)
                revision++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        context.registerReceiver(observer, filter, Context.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(observer) }
    }
    val catalog by produceState<Result<List<RecentApp>>?>(null, context, locale, revision) {
        value = try {
            Result.success(readRecentApps(context.packageManager, locale).filter { accepts(it.pkg) })
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
    val apps = catalog?.getOrNull().orEmpty()
    // Fast scans finish inside the navigation transition. Avoid flashing a temporary card.
    var showLoading by remember { mutableStateOf(false) }
    LaunchedEffect(catalog == null) {
        if (catalog == null) {
            delay(180)
            showLoading = true
        }
    }
    val known = remember(apps) { apps.mapTo(hashSetOf()) { it.pkg } }
    // Only treat a saved package as missing once PackageManager has answered.
    val missing = remember(known, selected, catalog == null) {
        if (catalog == null) emptyList() else selected.filterNot { it in known }.map { RecentApp(it, it) }
    }
    val ordered = remember(apps, missing, locale) {
        if (missing.isEmpty()) apps else (apps + missing).sortedWith(labelOrder(locale))
    }
    val matches = remember(ordered, query) {
        if (query.isEmpty()) ordered else ordered.filter {
            it.label.contains(query, ignoreCase = true) || it.pkg.contains(query, ignoreCase = true)
        }
    }
    val rows = remember(matches, selected, query, catalog, showLoading) {
        buildList<RecentRow> {
            if (catalog == null) {
                if (showLoading) add(RecentNotice(R.string.diagnostics_loading))
                return@buildList
            }
            if (note != null && query.isEmpty()) add(RecentNotice(note))
            if (catalog?.isFailure == true) add(RecentNotice(R.string.hidden_recent_retry))
            if (query !in known && query !in selected && validRecentPackage(query) && accepts(query)) add(AddPackage(query))
            // Stable partition keeps the locale order on both sides without sorting on every tap.
            val (pinned, others) = matches.partition { it.pkg in selected }
            addAll(pinned)
            addAll(others)
            if (isEmpty()) add(RecentNotice(R.string.hidden_recent_empty))
        }
    }
    fun change(pkg: String, checked: Boolean) {
        if (enabled && checked != (pkg in selected)) {
            lastMove = pkg to checked
            // Keep the viewport here if the touched item is also LazyColumn's scroll anchor.
            val first = list.firstVisibleItemIndex
            if (list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == first }?.key == pkg) {
                list.requestScrollToItem(first, list.firstVisibleItemScrollOffset)
            }
            update { it.copy(packages = if (checked) it.packages + pkg else it.packages - pkg) }
        }
    }
    Box(Modifier.fillMaxSize().consumeWindowInsets(padding), contentAlignment = Alignment.TopCenter) {
        kit.DataList(
            modifier = Modifier.widthIn(max = kit.maxPageWidth).fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .imePadding().padding(bottom = padding.calculateBottomPadding()).testTag("hiddenRecentApps"),
            padding = PaddingValues(top = padding.calculateTopPadding() + 12.dp, bottom = 12.dp),
            state = list,
            groups = listOf(
                SettingsListGroup(header?.size ?: 1),
                SettingsListGroup(1, standalone = true),
                SettingsListGroup(rows.size, title = stringResource(R.string.hidden_recent_count, selected.size),
                    raisedKey = lastMove?.first, key = { rows[it].key }),
            ),
        ) { group, index ->
            when (group) {
                0 -> if (header != null) header[index]() else kit.FeatureSwitch(R.string.hide_recent_apps_title, settings.hideApps,
                    summary = stringResource(R.string.hide_recent_apps_summary), enabled = enabled) {
                        if (enabled && it != settings.hideApps) update { prefs -> prefs.copy(hideApps = it) }
                }
                SEARCH_GROUP -> RecentAppSearch(search)
                else -> when (val app = rows[index]) {
                    is RecentNotice -> kit.Item(stringResource(app.message),
                        onClick = if (app.message == R.string.hidden_recent_retry) ({ revision++ }) else null)
                    is AddPackage -> kit.SwitchItem(stringResource(R.string.hidden_recent_add), false,
                        summary = app.pkg, enabled = enabled) { change(app.pkg, it) }
                    is RecentApp -> {
                        val checked = app.pkg in selected
                        val toggle = kit.ToggleAction { change(app.pkg, it) }
                        kit.Item(app.label, summary = app.pkg.takeIf { it != app.label }, enabled = enabled,
                            modifier = Modifier.semantics(mergeDescendants = true) {
                                role = Role.Switch
                                toggleableState = ToggleableState(checked)
                            },
                            leading = { RecentAppIcon(kit, app.pkg, icons, revision) },
                            onClick = { toggle(!checked) },
                            trailing = { kit.Toggle(checked, enabled, toggle) })
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecentAppSearch(search: TextFieldState) {
    val hint = stringResource(R.string.hidden_recent_search)
    val clear = stringResource(R.string.feature_clear)
    if (LocalAppearance.current.style.isCoui) {
        CouiOpen17SearchBar(search, hint, clear, animateMaterialOnScroll = false, useOuterPadding = false)
    } else {
        val keyboard = LocalSoftwareKeyboardController.current
        TextField(state = search, modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
            shape = CircleShape, placeholder = { Text(hint) },
            leadingIcon = { Icon(painterResource(R.drawable.oruviax_features_search), null) },
            trailingIcon = if (search.text.isEmpty()) null else ({
                IconButton(onClick = { search.clearText() }) {
                    Icon(painterResource(R.drawable.oruviax_features_clear), clear)
                }
            }),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { keyboard?.hide() },
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ))
    }
}

internal sealed interface RecentRow { val key: String }
private data class RecentNotice(val message: Int) : RecentRow { override val key = ":notice" }
private data class AddPackage(val pkg: String) : RecentRow { override val key = ":add" }
internal data class RecentApp(val pkg: String, val label: String) : RecentRow { override val key get() = pkg }

private fun labelOrder(locale: Locale) =
    compareBy<RecentApp, String>(Collator.getInstance(locale)) { it.label }.thenBy { it.pkg }

internal suspend fun readRecentApps(pm: PackageManager, locale: Locale) = withContext(Dispatchers.IO) {
    val flags = (PackageManager.MATCH_DISABLED_COMPONENTS or
        PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS or PackageManager.MATCH_UNINSTALLED_PACKAGES).toLong()
    val launchable = pm.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.ResolveInfoFlags.of(flags),
    ).mapNotNullTo(hashSetOf()) { it.activityInfo?.packageName }
    pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(flags)).asSequence()
        .filter { (it.flags and ApplicationInfo.FLAG_INSTALLED) != 0 && validRecentPackage(it.packageName) &&
            ((it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || it.packageName in launchable) }
        .distinctBy { it.packageName }
        .map {
            ensureActive()
            val label = try { pm.getApplicationLabel(it).toString() } catch (_: Exception) { it.packageName }
            RecentApp(it.packageName, label.ifBlank { it.packageName })
        }.sortedWith(labelOrder(locale)).toList()
}

internal class RecentIcon(val image: ImageBitmap?)

/** Keep visible rows and resizes independent of the package scan. An invalidated
 * entry cannot be put back into the cache by a late load for an older APK. */
internal class RecentIcons(private val pm: PackageManager, private val size: Int) {
    private val loader = Dispatchers.IO.limitedParallelism(4)
    private val capacity = (6 * 1024 * 1024 / (size * size * 4)).coerceIn(16, 144)
    private val entries = LruCache<String, MutableState<RecentIcon?>>(capacity)

    fun entry(pkg: String) = entries.get(pkg)
        ?: mutableStateOf<RecentIcon?>(null).also { entries.put(pkg, it) }

    fun invalidate(pkg: String) { entries.remove(pkg) }

    suspend fun read(pkg: String) = withContext(loader) {
        val bitmap = try {
            pm.getApplicationIcon(pkg).toBitmap(size, size).asImageBitmap()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) { null }
        RecentIcon(bitmap)
    }
}

@Composable
internal fun RecentAppIcon(kit: UiKit, pkg: String, icons: RecentIcons, revision: Int) {
    val entry = remember(icons, pkg, revision) { icons.entry(pkg) }
    LaunchedEffect(entry) {
        if (entry.value == null) entry.value = icons.read(pkg)
    }
    val icon = entry.value
    // Reserve the space immediately. Only show a fallback if the lookup actually failed.
    val opacity by animateFloatAsState(if (icon == null) 0f else 1f, tween(100), label = "recentAppIcon")
    Box(Modifier.size(36.dp).graphicsLayer { alpha = opacity }) {
        if (icon != null) {
            val image = icon.image
            if (image != null) Image(image, null, Modifier.fillMaxSize())
            else Glyph(R.drawable.ic_tab_features, kit.palette.secondary, Modifier.fillMaxSize())
        }
    }
}
