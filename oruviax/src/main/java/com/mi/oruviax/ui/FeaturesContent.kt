package com.mi.oruviax.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mi.couiopen17.CouiOpen17Options
import com.mi.couiopen17.CouiOpen17PageScroll
import com.mi.couiopen17.CouiOpen17Surfaces
import com.mi.couiopen17.CouiOpen17Theme
import com.mi.couiopen17.CouiOpen17SearchBar
import com.mi.couiopen17.CouiOpen17SearchHistory
import com.mi.couiopen17.CouiOpen17ToolbarMaterial
import com.mi.couiopen17.CouiOpen17TopBarButton
import com.mi.couiopen17.FlatToolIcon
import com.mi.couiopen17.FlatToolSymbol
import com.mi.couiopen17.LocalCouiOpen17ChromeForeground
import com.mi.couiopen17.LocalFlatControls
import com.mi.oruviax.R
import com.mi.oruviax.ui.coui.lightSearchMotion
import com.mi.oruviax.ui.navigation.Page
import com.mi.oruviax.ui.navigation.LocalFeatureOwner
import com.mi.oruviax.ui.navigation.featureReturnScroll
import com.mi.oruviax.ui.systemui.SystemUiSearch
import kotlin.math.PI
import kotlin.math.pow
import kotlinx.coroutines.launch

// ONextBox's search and round toolbar controls share the fixed 25px bar glass.
private val deskHeaderGlass = CouiOpen17ToolbarMaterial.BottomBar

internal data class FeatureSearchHeader(val editor: Slot, val editing: Boolean)
internal class FeaturePage(val header: FeatureSearchHeader, val actions: Slot, val body: @Composable (PaddingValues) -> Unit)

/** The main tab owns the editor. Detail pages and style switches keep the same query. */
@Composable
internal fun featurePage(
    kit: UiKit, search: TextFieldState, scroll: CouiOpen17PageScroll, active: Boolean, open: (Page) -> Unit,
): FeaturePage {
    val appearance = LocalAppearance.current
    val coui = appearance.style.isCoui
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    val editing = focused || search.text.isNotEmpty()
    val term = search.text.toString()
    // Cancel clears the editor immediately. Keep the previous results during their exit.
    var lastTerm by remember { mutableStateOf("") }
    if (editing) SideEffect { lastTerm = term }
    val input = if (!editing) lastTerm else term
    val query = input.trim()
    val storage = checkNotNull(LocalDeskStorage.current)
    val navigation = LocalSearchNavigation.current
    val resources = LocalResources.current
    val matches = if (query.isEmpty()) {
        emptyList()
    } else storage.tiles.mapNotNull { tile ->
        val match = when (tile.feature) {
            ONextBoxFeature.SystemUi -> SystemUiSearch.literal(resources, query)?.let { LiteralMatch(tile, it.title, it) }
            ONextBoxFeature.Desktop -> launcherSearchRows.firstOrNull {
                resources.getString(it).contains(query, ignoreCase = true)
            }?.let { LiteralMatch(tile, it) }
            else -> tile.feature?.scopedMatch(resources, query)?.let { LiteralMatch(tile, it) }
        }
        match ?: if (tile.label().contains(query, ignoreCase = true)) LiteralMatch(tile) else null
    }
    val smart = if (storage.tiles.any { it.feature != null }) smartResults(query, active) else emptyList()
    val content = remember(input, matches, smart) {
        val shownTiles = matches.map { it.tile.title }.toSet()
        val shownItems = matches.mapNotNull { it.target }.toSet()
        SearchContent(input, matches, smart?.filter { it.title !in shownTiles && it !in shownItems })
    }
    fun dismissEditor() {
        if (focused) {
            keyboard?.hide()
            focus.clearFocus()
        }
    }
    fun launch(page: Page, target: SmartTarget? = null) {
        dismissEditor()
        navigation?.pending = target?.takeUnless { it.isScope }
        open(page)
    }
    fun launchTile(tile: FeatureTile) = launch(tile.destination)
    fun select(match: LiteralMatch) {
        storage.recordSearch(query)
        launch(match.target?.page ?: match.tile.destination, match.target)
    }
    fun selectSmart(target: SmartTarget) {
        storage.recordSearch(query)
        launch(target.page, target)
    }
    LaunchedEffect(active) { if (!active) dismissEditor() }
    fun cancelSearch() {
        search.clearText()
        dismissEditor()
    }
    BackHandler(enabled = active && editing, onBack = ::cancelSearch)

    val hint = stringResource(R.string.feature_search_hint)
    val clear = stringResource(R.string.feature_clear)
    val owner = LocalFeatureOwner.current
    val modifier = Modifier.testTag("mainFeatureSearch").onFocusChanged { focused = it.hasFocus }.focusGroup()
        .then(if (owner != null) Modifier.onGloballyPositioned { owner.header = it } else Modifier)
    val editor: Slot = {
        if (coui) {
            CouiOpen17SearchBar(
                search, hint, clear, modifier, homeScroll = scroll,
                material = deskHeaderGlass, animateMaterialOnScroll = false, focusOnClear = true,
                onSearch = { storage.recordSearch(query) }, onCancel = { focused = false },
            )
        } else {
            MaterialFeatureSearch(search, hint, clear, modifier, editing, ::cancelSearch) {
                if (content.smart?.isEmpty() == true && matches.size == 1) select(matches.single())
                else {
                    storage.recordSearch(query)
                    dismissEditor()
                }
            }
        }
    }
    var resetRequested by rememberSaveable(active, editing) { mutableStateOf(false) }
    val lightSearch = coui && lightSearchMotion()
    val header = FeatureSearchHeader(editor, editing)
    val scopeRequest = scopeActionRequest(kit, enabled = active && !editing)
    val actions: Slot = {
        Row(horizontalArrangement = Arrangement.spacedBy(if (coui) 10.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val label = stringResource(R.string.desk_customise)
            val brush = if (editing) Modifier.clearAndSetSemantics { } else Modifier.testTag("deskStyleButton")
            val reset = stringResource(R.string.desk_reset_layout)
            val customise: () -> Unit = { open(Page.DeskStyle) }
            if (coui) {
                CouiOpen17TopBarButton(
                    onClick = customise, modifier = brush, enabled = active && !editing,
                    material = deskHeaderGlass, onLongClickLabel = reset, onLongClick = { resetRequested = true },
                ) {
                    if (LocalFlatControls.current) FlatToolIcon(FlatToolSymbol.Brush, label)
                    else Glyph(R.drawable.ic_desk_brush, kit.palette.foreground,
                        Modifier.size(24.dp).then(LocalCouiOpen17ChromeForeground.current), label)
                }
            } else {
                MaterialLongClickTool(R.drawable.ic_desk_brush, brush.semantics { contentDescription = label },
                    active && !editing, customise, reset) { resetRequested = true }
            }
            ScopeRestartButton(kit, target = null, request = scopeRequest, hidden = editing, material = deskHeaderGlass)
        }
    }
    return FeaturePage(header, actions) { padding ->
        // Keep the row in the outgoing popup while the page resolves the requested scope.
        DeskSurface(active, editing, padding, scroll, ::launchTile, onScopeAction = { target, action ->
            scopeRequest?.invoke(target, action)
        }) { desk ->
            kit.Dialog(if (!resetRequested || !active || editing) null else DialogSpec(
                title = stringResource(R.string.desk_reset_layout),
                summary = stringResource(R.string.desk_reset_layout_detail),
                cancel = stringResource(R.string.cancel),
                accept = stringResource(R.string.desk_reset_confirm),
                dismiss = { resetRequested = false },
                confirm = {
                    resetRequested = false
                    desk.resetLayout()
                },
            ))
            FeatureSearchContent(kit, padding, scroll, appearance.floatingBar, editing,
                grid = { Box(if (desk.folder == null) Modifier.featureReturnScroll() else Modifier) {
                    DeskGrid(desk, ::launchTile)
                } },
                results = { insets ->
                    FeatureSearchPanels(kit, insets, appearance.floatingBar, content, lightSearch,
                        history = { onCollapse ->
                            FeatureHistory(storage, search, onCollapse)
                        },
                        select = ::select, selectSmart = ::selectSmart,
                    )
                },
            )
        }
    }
}

@Composable
private fun FeatureHistory(storage: DeskStorage, search: TextFieldState, onCollapse: () -> Unit) {
    if (storage.searchHistory.isEmpty()) return
    val chips: Slot = {
        val resources = LocalResources.current
        CouiOpen17SearchHistory(
            terms = storage.searchHistory,
            title = stringResource(R.string.feature_history),
            clearLabel = stringResource(R.string.feature_history_clear),
            expandLabel = stringResource(R.string.feature_history_expand),
            collapseLabel = stringResource(R.string.feature_history_collapse),
            removeLabel = { resources.getString(R.string.feature_history_remove, it) },
            onSelect = { search.setTextAndPlaceCursorAtEnd(it) },
            onRemove = storage::removeSearch,
            onClear = storage::clearSearchHistory,
            onCollapse = onCollapse,
        )
    }
    if (LocalAppearance.current.style.isCoui) {
        chips()
    } else {
        // Reuse chip measurement and long-press motion with Material surface tones.
        val colors = MaterialTheme.colorScheme
        val options = remember(colors) {
            CouiOpen17Options(overrideColor = colors.primary, surfaces = CouiOpen17Surfaces(
                surface = colors.surfaceContainer, card = colors.surfaceContainerHighest, onSurface = colors.onSurface,
            ))
        }
        CompositionLocalProvider(LocalFlatControls provides true) {
            CouiOpen17Theme(deskIsDark, options, content = chips)
        }
    }
}

/** Settings HomepageImpl uses independent springs for the launcher and search result panel. */
@Composable
private fun FeatureSearchContent(
    kit: UiKit, padding: PaddingValues, scroll: CouiOpen17PageScroll, floating: Boolean,
    editing: Boolean, grid: Slot, results: @Composable (PaddingValues) -> Unit,
) {
    val progress = animateFloatAsState(
        if (editing) 1f else 0f,
        spring(dampingRatio = 1f, stiffness = (2 * PI / if (editing) .35 else .1).pow(2).toFloat(),
            visibilityThreshold = .001f),
        label = "Search results",
    )
    val coui = LocalAppearance.current.style.isCoui
    // COUI animates its header and grid together. Material owns a separate app bar.
    val gridAlpha = remember(scroll, progress, coui) {
        derivedStateOf { if (coui) scroll.searchContentAlpha else (1f - progress.value).coerceIn(0f, 1f) }
    }
    val gridVisible by remember(gridAlpha) { derivedStateOf { gridAlpha.value > 0f } }
    val resultsVisible by remember(progress) { derivedStateOf { progress.value > 0f } }
    if (!editing || gridVisible) {
        // Bring the active page to the front for hit testing too. The fading
        // result links remain inert and must never swallow a fresh desk gesture.
        Box(Modifier.fillMaxSize().zIndex(if (editing) 0f else 1f).activeSearchLayer(!editing).graphicsLayer {
            alpha = gridAlpha.value
        }) {
            kit.PageColumn(padding, scroll.content, floating, compactHeader = true) { grid() }
        }
    }
    if (editing || resultsVisible) {
        // The results are anchored to the fixed search row during the whole transition.
        val resultPadding = if (!coui) padding else PaddingValues(
            top = WindowInsets.systemBars.asPaddingValues().calculateTopPadding() + 52.dp,
            bottom = padding.calculateBottomPadding(),
        )
        Box(Modifier.fillMaxSize().activeSearchLayer(editing).graphicsLayer {
            alpha = progress.value.coerceIn(0f, 1f)
            translationY = (1f - alpha) * 108.dp.toPx()
        }) {
            results(resultPadding)
        }
    }
}

private enum class SearchPanel { History, Results, Empty }

private data class LiteralMatch(
    val tile: FeatureTile, val setting: Int? = null, val target: SmartTarget? = setting?.let(::searchTarget),
)

private data class SearchContent(
    val input: String, val matches: List<LiteralMatch>, val smart: List<SmartTarget>?,
) {
    val panel = when {
        input.isEmpty() -> SearchPanel.History
        matches.isEmpty() && smart?.isEmpty() == true -> SearchPanel.Empty
        else -> SearchPanel.Results
    }
}

// HomepageSearchFeature.startShowHideAnimation changes panels, not individual keystrokes.
// Retain each outgoing panel's own query and scroll position until its fade completes.
@Composable
private fun FeatureSearchPanels(
    kit: UiKit, padding: PaddingValues, floating: Boolean, content: SearchContent,
    light: Boolean, history: @Composable (() -> Unit) -> Unit, select: (LiteralMatch) -> Unit,
    selectSmart: (SmartTarget) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val offset = with(LocalDensity.current) { 15.dp.roundToPx() }
    val ease = CubicBezierEasing(.33f, 0f, .67f, 1f)
    val move = CubicBezierEasing(.30f, 0f, .10f, 1f)
    AnimatedContent(
        targetState = content, contentKey = { it.panel }, label = "Feature search panel",
        transitionSpec = {
            val enter = if (light) fadeIn(tween(200, easing = ease)) else fadeIn(tween(300, easing = move))
            val reveal = if (!light && targetState.panel == SearchPanel.Results) {
                enter + slideInVertically(tween(300, easing = move)) { offset }
            } else enter
            (reveal togetherWith fadeOut(tween(150, easing = ease))).using(null)
        },
    ) { page ->
        val current = page.panel == content.panel
        Box(Modifier.fillMaxSize().zIndex(if (current) 1f else 0f).activeSearchLayer(current)
            .pointerInput(keyboard) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed && !it.previousPressed }) keyboard?.hide()
                    }
                }
            }) {
            val scroll = rememberScrollState()
            val scope = rememberCoroutineScope()
            LaunchedEffect(page.input) { if (scroll.value > 0) scroll.scrollTo(0) }
            kit.PageColumn(padding, scroll, floating, compactHeader = true) {
                if (page.panel == SearchPanel.History) {
                    history {
                        if (scroll.value > 0) scope.launch { scroll.animateScrollTo(0, tween(250)) }
                    }
                } else FeatureResults(kit, page, select, selectSmart)
            }
        }
    }
}

// Alpha alone leaves an outgoing page's controls focusable and its links clickable.
private fun Modifier.activeSearchLayer(active: Boolean) = if (active) this else
    clearAndSetSemantics { }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }

private val launcherSearchRows = listOf(
    R.string.desktop_category_pages,
    R.string.event_page_tool_title,
    R.string.event_shelf_option,
    R.string.launcher_rightmost_categories,
    R.string.launcher_group_pages,
    R.string.launcher_folder_dissolve,
    R.string.feature_group_recent_tasks,
    R.string.hide_recent_apps_title,
    R.string.launcher_swipe_top_title,
    R.string.launcher_float_trigger_width,
    R.string.launcher_recent_memory,
    R.string.launcher_disable_previous_task_auto_focus,
    R.string.launcher_recent_icon_app_details,
    R.string.launcher_old_clear_button,
    R.string.launcher_hide_clear_button,
    R.string.feature_recent_task_radius_title,
) + iconFolderSearch + desktopLayoutSearch + if (Page.LauncherMotion.available) motionSearch else emptyList()

@Composable
private fun FeatureResults(
    kit: UiKit, content: SearchContent, select: (LiteralMatch) -> Unit, selectSmart: (SmartTarget) -> Unit,
) {
    val matches = content.matches
    if (matches.isNotEmpty()) {
        val heading = if (content.input.isBlank()) null else stringResource(R.string.main_feature_results, matches.size)
        kit.Group(heading, matches.map<LiteralMatch, Slot> { match -> {
            kit.Item(
                title = match.tile.label(), modifier = Modifier.testTag("mainFeature-${match.tile.name}"),
                summary = if (match.target?.titleArg != null) match.target.label(LocalResources.current)
                    else match.setting?.let { stringResource(it) },
                onClick = { select(match) }, trailing = { kit.Chevron() },
            )
        } })
    }
    // A pending index must not flash a false "no matches" card.
    val smart = content.smart ?: return
    if (smart.isNotEmpty()) {
        kit.Group(stringResource(R.string.feature_smart_search, smart.size), smart.map<SmartTarget, Slot> { target -> {
            val path = if (target.isScope) null else listOfNotNull(
                stringResource(target.feature.title), target.group?.let { stringResource(it) },
            ).joinToString(" › ")
            kit.Item(
                title = target.label(LocalResources.current), summary = path,
                modifier = Modifier.testTag("smartFeature-${target.anchor}"),
                onClick = { selectSmart(target) }, trailing = { kit.Chevron() },
            )
        } })
    } else if (matches.isEmpty()) {
        kit.Group(null, listOf<Slot>({ kit.Item(stringResource(R.string.feature_search_empty)) }))
    }
}

@Composable
private fun MaterialFeatureSearch(
    state: TextFieldState, hint: String, clear: String, modifier: Modifier,
    editing: Boolean, cancel: () -> Unit, submit: () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    TextField(
        state = state,
        modifier = modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp).fillMaxWidth()
            .semantics { contentDescription = hint },
        shape = CircleShape,
        placeholder = { Text(hint) },
        leadingIcon = {
            if (editing) IconButton(onClick = cancel) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
            } else Icon(painterResource(R.drawable.oruviax_features_search), null)
        },
        trailingIcon = if (state.text.isEmpty()) null else ({
            IconButton(onClick = { state.clearText() }) {
                Icon(painterResource(R.drawable.oruviax_features_clear), clear)
            }
        }),
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { submit() },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = surface, unfocusedContainerColor = surface,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}
