package com.mi.oruviax.ui

import android.view.Window
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import com.mi.oruviax.ui.navigation.Page
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation3.runtime.rememberNavBackStack
import com.mi.couiopen17.rememberCouiOpen17PageScroll
import com.mi.oruviax.AppIcons
import com.mi.oruviax.R
import com.mi.oruviax.icons
import com.mi.oruviax.seraphim.SeraphimLauncherPage
import com.mi.oruviax.seraphim.SeraphimNotiPanelPage
import com.mi.oruviax.seraphim.glass.GlassPage
import com.mi.oruviax.seraphim.glass.SeraphimGlassPage
import com.mi.oruviax.seraphim.oled.OledBlackPage
import com.mi.oruviax.diagnostics.DeveloperPage
import com.mi.oruviax.diagnostics.DeveloperTool
import com.mi.oruviax.diagnostics.FpsMonitor
import com.mi.oruviax.ui.device.DeviceCategoryPage
import com.mi.oruviax.ui.device.DeviceDetailsPage
import com.mi.oruviax.ui.donation.DonationPage
import com.mi.oruviax.ui.season.Holiday
import com.mi.oruviax.ui.season.SeasonEffects
import com.mi.oruviax.ui.season.rememberSeasonCalendar
import com.mi.oruviax.ui.update.SoftwareUpdates
import com.mi.oruviax.ui.update.UpdateSession
import com.mi.oruviax.ui.winter.WinterScene
import com.mi.oruviax.ui.winter.rememberWinterState
import kotlinx.coroutines.launch

internal val LocalPalette = staticCompositionLocalOf<Palette> { error("Missing UI theme") }
internal val LocalUpdateAvailable = compositionLocalOf { false }
internal val LocalCardHoliday = compositionLocalOf<Holiday?> { null }

@Composable
internal fun OruviaX(
    window: Window, updates: UpdateSession, store: AppearanceStore,
    switchIcons: (AppIcons) -> Boolean = { true },
) {
    var settings by remember(store) { mutableStateOf(store.read()) }
    // A replay may have changed the UI kit or theme in the separate intro window.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { settings = store.read() }
    val effects = settings.seasons.resolve(rememberSeasonCalendar())
    val displayScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val transition = remember { AppAppearanceTransitionState() }
    // A change of design system replaces the theme subtree. Keep the current route above it.
    // An older saved stack may contain a removed enum ordinal. Start a fresh stack on upgrade.
    val pages = key("mainRoutesV2") { rememberNavBackStack(Page.Main) }
    val pager = rememberPagerState(initialPage = MainTab.Home.ordinal) { MainTab.entries.size }
    val tabScrolls = MainTab.entries.associateWith { key(it) { rememberCouiOpen17PageScroll() } }
    val search = rememberTextFieldState()

    fun apply(next: Appearance) {
        if (transition.isChanging || settings == next) return
        if (settings.icons != next.icons && !switchIcons(next.icons)) {
            Toast.makeText(window.context, R.string.classic_icon_switch_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val animate = next.needsTransitionFrom(settings)
        val commit = {
            store.save(next)
            settings = next
        }
        if (animate) scope.launch { transition.change(commit) } else commit()
    }

    fun select(style: UiStyle) {
        if (transition.isChanging) return
        if (style != settings.style) store.save(settings)
        apply(store.read(style))
    }

    val dark = when (settings.mode) {
        Mode.System -> isSystemInDarkTheme()
        Mode.Light -> false
        Mode.Dark -> true
    }
    SideEffect {
        val bars = WindowInsetsControllerCompat(window, window.decorView)
        bars.isAppearanceLightStatusBars = !dark
        bars.isAppearanceLightNavigationBars = !dark
    }

    val style = settings.style
    val kit = style.kit
    CompositionLocalProvider(LocalAppearance provides settings, LocalUpdateAvailable provides updates.available,
        LocalDeskDepth provides remember { DeskDepth() }, LocalCardHoliday provides effects.holiday) {
        PageAppearance(transition, pages.last() as Page, dark, effects, canGoBack = pages.size > 1) {
            MainNavigation(kit, pages, pager, tabScrolls, search, dark,
                toggleHomeCard = { apply(settings.copy(homeClassicCard = !settings.homeClassicCard)) },
            ) { page, open, pop ->
                when (page) {
                    Page.Display -> DisplayThemePage(kit, dark, displayScroll, ::apply, ::select, pop)
                    Page.HolidaysAndSeasons -> HolidaysAndSeasonsPage(kit, effects, ::apply, pop)
                    Page.Update -> SoftwareUpdates(kit, dark, updates, onBack = pop)
                    Page.DeviceDetails -> DeviceDetailsPage(kit, open, pop)
                    Page.DeviceBattery, Page.DeviceMemory, Page.DeviceScreen -> DeviceCategoryPage(kit, page, pop)
                    Page.Main -> error("Handled by MainNavigation")
                    Page.AppSettings -> AppSettingsPage(kit, open, pop)
                    Page.Developer -> DeveloperPage(kit, open, pop)
                    Page.DexCache, Page.Injection, Page.AppPermissions, Page.DiagnosticsZip, Page.HookDetails,
                    Page.ConfigSync, Page.Snapshots, Page.Measurements, Page.TraceLog -> DeveloperTool(kit, page, pop)
                    Page.SuSmallWindow, Page.SuLockScreen, Page.SuNavigationBar, Page.SuBackGesture,
                    Page.SuBackGestureArea, Page.SuStatusBar, Page.SuStatusBarLayout, Page.SuIconOrder,
                    Page.SuStatusBarNetwork, Page.SuStatusBarSpeed, Page.SuStatusBarPower, Page.SuStatusBarBattery,
                    Page.SuStatusBarInteraction, Page.SuClock, Page.SuFluidCloud, Page.SuNotificationCenter,
                    Page.SuNotificationRemoval, Page.SuControlCenter, Page.SuCornerSettings, Page.SuPercentageSettings,
                    Page.SuVolume, Page.SuSideVolumePercentageSettings, Page.SuDynamicColor, Page.SuNative,
                    Page.PreviewSystemUi -> com.mi.oruviax.ui.systemui.SystemUiPage(kit, page, open, pop)
                    Page.SettingsAppearance, Page.SettingsApps, Page.SettingsPermissions,
                    Page.SettingsAboutDevice, Page.SettingsRegion, Page.SettingsRealme ->
                        ScopedAppPage(kit, ONextBoxFeature.Settings, pop, page, open)
                    Page.EsimDiagnostics -> EsimDiagnosticsPage(kit, pop)
                    Page.SideKey -> SideKeyPage(kit, pop)
                    Page.SeraphimNotiPanel -> SeraphimNotiPanelPage(kit, pop)
                    Page.SeraphimLauncher -> SeraphimLauncherPage(kit, pop)
                    Page.SeraphimOledBlack -> OledBlackPage(kit, pop)
                    Page.SeraphimGlass, Page.SeraphimGlassMaterial, Page.SeraphimGlassVolume, Page.SeraphimGlassVolumeTone,
                    Page.SeraphimGlassNotification, Page.SeraphimGlassHeadsUp, Page.SeraphimGlassFluidCloud,
                    Page.SeraphimGlassControlCenter, Page.SeraphimGlassLockscreen, Page.SeraphimGlassLauncher,
                    Page.SeraphimGlassRecents -> SeraphimGlassPage(kit, GlassPage.of(page), open, pop)
                    Page.Installer -> InstallerRedirectPage(kit, pop)
                    Page.CorePatch -> CorePatchPage(kit, pop)
                    Page.DeskStyle -> DeskStylePage(kit, dark, pop)
                    Page.PreviewDesktop, Page.LauncherPages, Page.LauncherLayout, Page.LauncherIcons, Page.LauncherRecents,
                    Page.LauncherHiddenApps, Page.LauncherMotion ->
                        LauncherPage(kit, page, open, pop)
                    Page.Contributors -> ContributorsPage(kit, pop)
                    Page.ChannelsAndGroups -> ChannelsAndGroupsPage(kit, pop)
                    Page.Donation -> DonationPage(kit, pop)
                    Page.References -> ReferencesPage(kit, open, pop)
                    Page.Agreements -> AgreementsPage(kit, pop)
                    Page.ONextBoxSnapshot -> ONextBoxSnapshotPage(kit, pop)
                    Page.ReferenceDetail, Page.ReferenceLicense -> error("Reference-only destination")
                    Page.Notes, Page.Settings -> error("Update-only destination")
                    else -> {
                        val feature = checkNotNull(page.preview)
                        val tile = FeatureTile.valueOf(feature.name)
                        if (feature.hasSettings()) ScopedAppPage(kit, feature, pop, open = open)
                        else kit.Frame(tile.label(), pop, action = {}, bottom = {}) { padding ->
                            Box(Modifier.fillMaxSize().padding(padding).testTag("featurePreview-${tile.name}"))
                        }
                    }
                }
            }
        }
        FpsMonitor()
    }
}

@Composable
internal fun PageAppearance(
    transition: AppAppearanceTransitionState, page: Page, dark: Boolean,
    effects: SeasonEffects, canGoBack: Boolean, content: Slot,
) {
    val settings = LocalAppearance.current
    val style = settings.style
    val kit = style.kit
    val amount = settings.seasons.effectAmount
    val winter = rememberWinterState(effects.snow, amount)
    // Always resolve from the host, even when switching styles mid-session.
    val system = LocalDensity.current
    val density = remember(style, system.density, system.fontScale) { style.pageDensity(system) }
    CompositionLocalProvider(LocalDensity provides density) {
        // Airborne particles stay in window coordinates above the cover. The snow banks
        // remain inside their own pages and follow the bottom bar's animation.
        WinterScene(
            winter, page, dark, transition.isChanging,
            Modifier.swipeBack(settings.subSwipe && canGoBack && !transition.isChanging),
            season = effects.activeSeason, amount = amount,
        ) {
            AppAppearanceTransitionHost(transition) {
                kit.Theme(dark, settings.accent) {
                    CompositionLocalProvider(LocalPalette provides kit.palette, content = content)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun UiKit.PageColumn(
    padding: PaddingValues,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    drawBehindBottomBar: Boolean = false,
    compactHeader: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Viewport(scroll) {
        Box(Modifier.fillMaxSize().consumeWindowInsets(padding), contentAlignment = Alignment.TopCenter) {
            val bottom = padding.calculateBottomPadding()
            // Let rows draw behind floating tabs, keeping the inset in the scrollable tail.
            // Focus requests still need an unobstructed viewport. Do not shrink nested scrollers.
            // A gesture handle can overlay the list, but system navigation buttons need their own strip.
            val overlap = if (drawBehindBottomBar) {
                val buttons = WindowInsets.tappableElement.asPaddingValues().calculateBottomPadding()
                (bottom - buttons).coerceAtLeast(0.dp)
            } else 0.dp
            val overlapPx = with(LocalDensity.current) { overlap.roundToPx() }
            val parentSpec = LocalBringIntoViewSpec.current
            val pageSpec = remember(parentSpec, overlapPx) {
                if (overlapPx == 0) parentSpec else object : BringIntoViewSpec {
                    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) =
                        parentSpec.calculateScrollDistance(offset, size, (containerSize - overlapPx).coerceAtLeast(1f))
                }
            }
            CompositionLocalProvider(LocalBringIntoViewSpec provides pageSpec) {
                Column(
                    // Keep the space below a short feature grid in the vertical
                    // scroll target. Otherwise only the horizontal pager sees it.
                    Modifier.widthIn(max = maxPageWidth)
                        .then(if (compactHeader) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .imePadding()
                        .padding(bottom = bottom - overlap)
                        .verticalScroll(scroll)
                        .padding(
                            top = padding.calculateTopPadding() + if (compactHeader) 0.dp else 12.dp,
                            bottom = 12.dp + overlap,
                        ),
                ) {
                    CompositionLocalProvider(LocalBringIntoViewSpec provides parentSpec) { content() }
                }
            }
        }
    }
}
