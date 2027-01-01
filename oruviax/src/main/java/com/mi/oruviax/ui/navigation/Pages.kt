package com.mi.oruviax.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import com.mi.oruviax.FeatureAvailability
import com.mi.oruviax.ui.FeatureTile
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.LauncherIcon
import com.mi.oruviax.ui.LocalPalette
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.UiKit
import com.mi.oruviax.ui.winter.BarSnowLayer
import kotlinx.serialization.Serializable

@Serializable
internal enum class Page(val preview: ONextBoxFeature? = null) : NavKey {
    Main, AppSettings, Contributors, References, Agreements, Update, Notes, Settings, Display,
    DeviceDetails, DeviceBattery, DeviceMemory, DeviceScreen, HolidaysAndSeasons, ONextBoxSnapshot, ChannelsAndGroups,
    Donation, DeskStyle, LauncherRecents, LauncherHiddenApps, LauncherIcons, LauncherLayout, LauncherPages, LauncherMotion,

    // Each window needs its own persistent key for icon launch, re-entry and return.
    PreviewDesktop(ONextBoxFeature.Desktop),
    PreviewSystemUi(ONextBoxFeature.SystemUi),
    PreviewSettings(ONextBoxFeature.Settings),
    PreviewSecurityPermission(ONextBoxFeature.SecurityPermission),
    PreviewPhoneManager(ONextBoxFeature.PhoneManager),
    PreviewSecurePay(ONextBoxFeature.SecurePay),
    PreviewGameAssistant(ONextBoxFeature.GameAssistant),
    PreviewThemeStore(ONextBoxFeature.ThemeStore),
    PreviewCamera(ONextBoxFeature.Camera),
    PreviewGallery(ONextBoxFeature.Gallery),
    PreviewMultiApp(ONextBoxFeature.MultiApp),
    PreviewOShare(ONextBoxFeature.OShare),
    PreviewSoftwareUpdate(ONextBoxFeature.SoftwareUpdate),
    PreviewFileManager(ONextBoxFeature.FileManager),
    PreviewBattery(ONextBoxFeature.Battery),
    PreviewTrafficManagement(ONextBoxFeature.TrafficManagement),
    PreviewKeyboard(ONextBoxFeature.Keyboard),
    PreviewBrowser(ONextBoxFeature.Browser),
    PreviewWeather(ONextBoxFeature.Weather),
    PreviewPhotoPicker(ONextBoxFeature.PhotoPicker),
    PreviewEngineerMode(ONextBoxFeature.EngineerMode),
    PreviewPictorial(ONextBoxFeature.Pictorial),
    PreviewWallpapers(ONextBoxFeature.Wallpapers),
    PreviewMobileNetwork(ONextBoxFeature.MobileNetwork),
    PreviewAod(ONextBoxFeature.Aod),
    PreviewScreenshot(ONextBoxFeature.Screenshot),
    PreviewScreenRecording(ONextBoxFeature.ScreenRecording),
    PreviewAssistant(ONextBoxFeature.Assistant),
    PreviewTranslation(ONextBoxFeature.Translation),
    PreviewSmartSidebar(ONextBoxFeature.SmartSidebar),
    PreviewAppInstaller(ONextBoxFeature.AppInstaller),
    PreviewPackageInstaller(ONextBoxFeature.PackageInstaller),
    PreviewAndroidSystem(ONextBoxFeature.AndroidSystem),
    PreviewEsim(ONextBoxFeature.Esim),
    PreviewAppMarket(ONextBoxFeature.AppMarket),
    PreviewWallet(ONextBoxFeature.Wallet),
    PreviewQuickAppServices(ONextBoxFeature.QuickAppServices),
    PreviewAthena(ONextBoxFeature.Athena),
    Developer, DexCache, Injection, AppPermissions, DiagnosticsZip, HookDetails,
    ConfigSync, Snapshots, Measurements, TraceLog, EsimDiagnostics, SideKey, Installer, CorePatch,
    ReferenceDetail, ReferenceLicense,
    SuSmallWindow, SuLockScreen, SuNavigationBar, SuBackGesture, SuBackGestureArea,
    SuStatusBar, SuStatusBarLayout, SuIconOrder, SuStatusBarNetwork, SuStatusBarSpeed,
    SuStatusBarPower, SuStatusBarBattery, SuStatusBarInteraction, SuClock, SuFluidCloud,
    SuNotificationCenter, SuNotificationRemoval, SuControlCenter, SuCornerSettings, SuPercentageSettings,
    SuVolume, SuSideVolumePercentageSettings, SuDynamicColor, SuNative,
    SettingsAppearance, SettingsApps, SettingsPermissions, SettingsAboutDevice, SettingsRegion, SettingsRealme,
    SeraphimNotiPanel,
    SeraphimGlass, SeraphimGlassMaterial, SeraphimGlassVolume, SeraphimGlassVolumeTone, SeraphimGlassNotification,
    SeraphimGlassHeadsUp, SeraphimGlassFluidCloud, SeraphimGlassControlCenter, SeraphimGlassLockscreen,
    SeraphimGlassLauncher, SeraphimGlassRecents, SeraphimLauncher, SeraphimOledBlack;

    val available: Boolean get() = when (this) {
        LauncherMotion -> FeatureAvailability.launcherMotion
        SideKey -> FeatureAvailability.sideKey
        else -> true
    }
}

/** The outer and inner stacks share ONextBox's physical page motion and predictive back. */
@Composable
internal fun UiKit.Pages(
    start: Page,
    stack: NavBackStack<NavKey> = rememberNavBackStack(start),
    bottomBar: Slot? = null,
    content: @Composable (page: Page, open: (Page) -> Unit, pop: () -> Unit) -> Unit,
) {
    val host = rememberLaunchHost(stack)
    val entries = rememberDecoratedNavEntries(
        backStack = stack,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
        entryProvider = { key ->
            NavEntry(key) {
                val page = key as Page
                // A task restored from a previous build can still have a suspended page on top.
                if (!page.available) {
                    LaunchedEffect(stack.last()) { if (stack.last() == key) host.pop() }
                    return@NavEntry
                }
                val body: Slot = {
                    content(page, { next ->
                        if (next.available && stack.last() == key && next != key) stack.add(next)
                    }, {
                        if (stack.last() == key) host.pop()
                    })
                }
                // The update action lives in the inner navigator. Its notes and
                // settings must not inherit the bank of the outer Update entry.
                val inlineBar = when (page) {
                    Page.Main -> bottomBar == null
                    Page.Update -> start == Page.Update
                    else -> false
                }
                if (inlineBar) BarSnowLayer(page, interactive = stack.last() == key, content = body)
                else body()
            }
        }
    )
    // Only MD3E rounds the leading edge of a moving page. COUI draws its
    // toolbar all the way through the status bar.
    RootNavDisplay(entries, host, clipPageCorners = clipPageCorners, bottomBar = bottomBar)
}

/** Only a launch from the feature grid has a source. The same routes opened from
 * search, About, or a subpage keep normal page motion across activity recreation. */
@Composable
private fun rememberLaunchHost(stack: NavBackStack<NavKey>): FeatureLaunchHost {
    val resolver = LocalContext.current.contentResolver
    val saver = Saver<FeatureLaunchHost, String>(
        save = { host ->
            host.flight?.takeIf { it.source == Page.Main.name &&
                stack.getOrNull(1)?.toString() == it.target }?.target?.toString()
        },
        restore = { name ->
            val tile = FeatureTile.entries.firstOrNull { it.destination.name == name }
            if (tile == null || stack.firstOrNull() != Page.Main ||
                stack.getOrNull(1) != tile.destination) null
            else FeatureLaunchHost(stack).apply {
                val anchor = FeatureOwner(this, Page.Main.name).anchorFor(tile.destination)
                // The starting rectangle is irrelevant at full expansion. The
                // recreated grid measures a fresh return target before drawing.
                flights.add(FeatureFlight(
                    anchor, name, Rect(0f, 0f, 1f, 1f), readFeatureSpeed(resolver),
                    icon = { LauncherIcon(tile, LocalPalette.current.primary, floating = true,
                        spanX = anchor.spanX, spanY = anchor.spanY) },
                    restored = true,
                ))
            }
        },
    )
    return rememberSaveable(stack, saver = saver) { FeatureLaunchHost(stack) }
}
