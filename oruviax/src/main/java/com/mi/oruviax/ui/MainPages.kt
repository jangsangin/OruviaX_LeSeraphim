package com.mi.oruviax.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.mi.couiopen17.BottomBarHostHeight
import com.mi.couiopen17.CouiOpen17NavigationLayer
import com.mi.couiopen17.CouiOpen17PageScroll
import com.mi.couiopen17.LocalCouiOpen17ChromeFocus
import com.mi.couiopen17.LocalCouiOpen17ChromeShadowProgress
import com.mi.oruviax.R
import com.mi.oruviax.ui.coui.CouiOpen17BottomBarHost
import com.mi.oruviax.ui.coui.couiOpen17BottomBarContent
import com.mi.oruviax.ui.navigation.Page
import com.mi.oruviax.ui.navigation.LocalBottomBarRouteAlpha
import com.mi.oruviax.ui.navigation.LocalFeatureOwner
import com.mi.oruviax.ui.navigation.Pages
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal enum class MainTab(val title: Int, val icon: Int, val selectedIcon: Int) {
    Features(R.string.tab_features, R.drawable.ic_tab_features, R.drawable.ic_tab_features_on),
    Home(R.string.tab_home, R.drawable.ic_tab_home, R.drawable.ic_tab_home_on),
    About(R.string.tab_about, R.drawable.ic_tab_about, R.drawable.ic_tab_about_on),
}

internal val LocalActiveMainTab = compositionLocalOf<MainTab?> { null }
internal val LocalMainPageScroll = compositionLocalOf<CouiOpen17PageScroll?> { null }
internal val LocalMainPageSearch = compositionLocalOf<FeatureSearchHeader?> { null }

@Composable
internal fun UiKit.MainTabBar(selected: MainTab, select: (Int) -> Unit) {
    val tabs = MainTab.entries.map { tab ->
        NavigationItem(stringResource(tab.title), if (tab == selected) tab.selectedIcon else tab.icon)
    }
    TabBar(tabs, selected.ordinal, select)
}

@Composable
internal fun MainNavigation(
    kit: UiKit,
    stack: NavBackStack<NavKey>,
    pager: PagerState,
    scrolls: Map<MainTab, CouiOpen17PageScroll>,
    search: TextFieldState,
    dark: Boolean,
    toggleHomeCard: () -> Unit,
    detail: @Composable (Page, (Page) -> Unit, () -> Unit) -> Unit,
) {
    val appearance = LocalAppearance.current
    val coui = appearance.style.isCoui
    val managed = appearance.barVisible && (coui || appearance.materialFloating)
    val scope = rememberCoroutineScope()
    var barHeight by remember(appearance.style, appearance.barMode, managed) { mutableIntStateOf(0) }
    fun selectTab(index: Int) {
        if (stack.size == 1 && index != pager.targetPage) scope.launch {
            pager.animateScrollToPage(index, animationSpec = tween(300, easing = EaseInOut))
        }
    }
    // Keep the sampler and the bar alive when the home entry is parked or removed.
    // Record only the pager, never the outgoing page, snow or the glass lens itself.
    val context = LocalContext.current.applicationContext
    val storage = LocalDeskStorage.current ?: remember(context) { DeskStorage(context, preview = true) }
    val deskStyle = if (storage.followSystem) {
        storage.effectiveStyle(LocalDeskSystemStyle.current ?: rememberDeskSystemLayout())
    } else storage.style
    val provided = LocalDeskTargets.current
    val targets = if (provided.isEmpty()) rememberONextBoxTargets(storage.tiles)
        else provided
    val depth = LocalDeskDepth.current ?: remember { DeskDepth() }
    val c17Bar = appearance.usesCouiGlassBar
    val routeAlpha = remember(managed) { Animatable(if (stack.size == 1) 1f else 0f) }
    // Native HWUI drops the outer light under a translucent parent. Capture the
    // pager only while blending, and read the per-frame value in the glass alone.
    val routeFading by remember(routeAlpha) {
        derivedStateOf { routeAlpha.value > 0f && routeAlpha.value < 1f }
    }
    val barShadow = remember(depth, c17Bar, routeAlpha) {
        if (c17Bar) ({ depth.chromeVisibility() * routeAlpha.value.coerceIn(0f, 1f) })
        else depth.chromeVisibility
    }
    CompositionLocalProvider(LocalDeskStorage provides storage, LocalDeskTargets provides targets,
        LocalSearchNavigation provides remember { SearchNavigation() },
        LocalDeskStyle provides deskStyle,
        LocalBottomBarRouteAlpha provides routeAlpha,
        LocalDeskDepth provides depth, LocalCouiOpen17ChromeFocus provides depth.chromeFocus) {
        CouiOpen17BottomBarHost(enabled = coui) {
            CouiOpen17NavigationLayer(c17Bar || (appearance.style == UiStyle.COUI && depth.id != null),
                fading = depth.folderMotion != null || (c17Bar && routeFading)) { source ->
                val bar: Slot = {
                    Box(
                        Modifier.fillMaxWidth().deskChrome(hotseat = true)
                            .onSizeChanged { barHeight = it.height }.testTag("mainBottomRouteLayer"),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        CompositionLocalProvider(
                            LocalCouiOpen17ChromeShadowProgress provides barShadow,
                        ) {
                            kit.MainTabBar(MainTab.entries[pager.targetPage], ::selectTab)
                        }
                    }
                }
                kit.Pages(Page.Main, stack, bottomBar = bar.takeIf { managed }) { page, open, pop ->
                    if (page == Page.Main) {
                        val height = when {
                            !managed -> null
                            barHeight == 0 -> BottomBarHostHeight
                            else -> with(LocalDensity.current) { barHeight.toDp() }
                        }
                        val active = stack.size == 1 && LocalFeatureOwner.current?.host?.flight == null
                        MainPager(kit, pager, scrolls, search, active, dark, source, height,
                            ::selectTab, toggleHomeCard, open)
                    } else SearchDestination(page) { detail(page, open, pop) }
                }
            }
        }
    }
}

@Composable
private fun MainPager(
    kit: UiKit,
    pager: PagerState,
    scrolls: Map<MainTab, CouiOpen17PageScroll>,
    search: TextFieldState,
    active: Boolean,
    dark: Boolean,
    modifier: Modifier,
    reservedHeight: Dp?,
    selectTab: (Int) -> Unit,
    toggleHomeCard: () -> Unit,
    open: (Page) -> Unit,
) {
    val appearance = LocalAppearance.current
    val host = LocalFeatureOwner.current?.host
    BackHandler(enabled = active && pager.currentPage != MainTab.Home.ordinal) {
        // A click and BACK can be delivered before the pager handler is disabled.
        if (host?.flight != null) host.pop() else selectTab(MainTab.Home.ordinal)
    }
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
            if (reservedHeight != null) {
                Spacer(Modifier.height(reservedHeight))
            } else if (appearance.barVisible) {
                Box(Modifier.deskChrome(hotseat = true)) {
                    kit.MainTabBar(MainTab.entries[pager.targetPage], selectTab)
                }
            }
        },
    ) { navigation ->
        // Match PageColumn's horizontal insets before the lazy pager creates Features.
        // This empty measurement has no pixels or touch target. Only one loader owns
        // each bitmap through a tab change, search or an interrupted swipe.
        if (LocalDeskTargets.current.isNotEmpty()) {
            BoxWithConstraints(Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                val spec = deskGridSpec()
                BindDeskIcons(spec.metrics, spec.style)
            }
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize().testTag("mainPages")
                .couiOpen17BottomBarContent().then(modifier),
            userScrollEnabled = active && appearance.canSwipe && LocalDeskDepth.current?.editor?.let {
                !it.editing && it.folder == null && it.drag == null && it.resize == null
            } != false,
            verticalAlignment = Alignment.Top,
            key = { MainTab.entries[it].name },
        ) { index ->
            val tab = MainTab.entries[index]
            val visible = active && index == pager.currentPage
            val scroll = scrolls.getValue(tab)
            RestoreTabPosition(scroll.content)
            val features = if (tab == MainTab.Features) featurePage(kit, search, scroll, visible, open) else null
            CompositionLocalProvider(
                LocalActiveMainTab provides tab.takeIf { visible },
                LocalMainPageScroll provides scroll,
                LocalMainPageSearch provides features?.header,
                LocalCouiOpen17ChromeShadowProgress provides
                    if (features?.header != null) LocalDeskDepth.current?.chromeVisibility else null,
            ) {
                kit.Frame(
                    title = stringResource(tab.title), back = null, action = features?.actions ?: {},
                    navigationBar = false, bottom = {},
                ) { insets ->
                    val padding = PaddingValues(
                        top = insets.calculateTopPadding(),
                        bottom = maxOf(insets.calculateBottomPadding(), navigation.calculateBottomPadding()),
                    )
                    Box(Modifier.fillMaxSize().testTag("main-${tab.name}")) {
                        if (features != null) {
                            features.body(padding)
                        } else {
                            kit.PageColumn(padding, scroll.content, appearance.floatingBar) {
                                if (tab == MainTab.Home) HomeContent(kit, dark, toggleHomeCard, open)
                                else AboutContent(kit, open)
                            }
                        }
                    }
                }
            }
        }
    }
}

// On activity recreation the first layout can lack both system insets and the measured
// navigation bar. ScrollState clamps its saved position to that temporarily shorter range.
@Composable
private fun RestoreTabPosition(scroll: ScrollState) {
    val target = remember(scroll) { if (scroll.maxValue == Int.MAX_VALUE) scroll.value else 0 }
    if (target == 0) return
    LaunchedEffect(scroll) {
        var clamped = target
        snapshotFlow { if (scroll.isScrollInProgress) null else scroll.value to scroll.maxValue }
            .first { range ->
                if (range == null) return@first true
                val (current, max) = range
                if (max == Int.MAX_VALUE) return@first false
                if (current >= target || current < minOf(clamped, max)) return@first true
                clamped = minOf(target, max)
                if (current < clamped) scroll.scrollTo(clamped)
                clamped == target
            }
    }
}

@Composable
internal fun AppSettingsPage(kit: UiKit, open: (Page) -> Unit, back: () -> Unit) {
    kit.Frame(stringResource(R.string.app_settings), back, action = {}, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            kit.Group(stringResource(R.string.app_settings_general), buildList<Slot> {
                add { kit.LanguagePreference() }
                add { kit.JumpItem(stringResource(R.string.display_theme), "") { open(Page.Display) } }
                add { kit.JumpItem(stringResource(R.string.holidays_and_seasons), "") { open(Page.HolidaysAndSeasons) } }
            })
            SettingsEntryGroup(kit)
            ConfigTransferGroup(kit)
            kit.Group(stringResource(R.string.dev_other), listOf<Slot>({
                kit.JumpItem(stringResource(R.string.dev_options), "") { open(Page.Developer) }
            }))
        }
    }
}

