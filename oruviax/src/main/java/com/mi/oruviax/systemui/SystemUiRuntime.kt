package com.mi.oruviax.systemui

import android.content.SharedPreferences
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.systemui.compat.ModernHookRuntime
import io.github.libxposed.api.XposedInterface

/** Runs once after the application's existing crash guard, independently of other host features. */
internal fun installSystemUiFeatures(
    host: String, api: XposedInterface, loader: ClassLoader, file: SharedPreferences, apk: String?,
    initial: Map<String, *>,
): Boolean {
    if (host != Hosts.Ui && host != Hosts.System && host != Hosts.Settings && host != LAUNCHER_PACKAGE &&
        host !in FluidCloudBrowserSettings.packages) return false
    ModernHookRuntime.attach(api, file, apk, initial)
    fun bind(name: String, action: () -> Unit) {
        try {
            DiagnosticData.measure("SystemUI/$name", action)
        } catch (failure: Throwable) {
            if (failure is VirtualMachineError || failure is ThreadDeath) throw failure
            HookLog.w("OruviaX", "SystemUI/$name unavailable", failure)
        }
    }
    when (host) {
        Hosts.System -> {
            bind("VolumeSteps") { VolumeStepsHooker.hook(loader) }
            bind("ImmersiveNavigation") { ImmersiveNavigationHooker.hookSystemServer() }
            bind("ScrollToTop") { StatusBarScrollToTopHooker.hookSystemServer(loader) }
            bind("NotificationRemoval") { NotificationRemovalHooker.hookSystemServer(loader) }
            bind("SmallWindow") { SmallWindowHooker.hookSystemServer(loader) }
        }
        Hosts.Settings -> bind("ClockSeconds") { PermanentClockSecondsHooker.hookSettings(loader) }
        LAUNCHER_PACKAGE -> bind("HomePrediction") { LauncherHomePredictionHooker.hook(loader) }
        Hosts.Ui -> {
            bind("AospSystemUi") { AospSystemUiHooker.hook(loader) }
            bind("LargeNetworkType") { LargeNetworkTypeHooker.hook(loader) }
            bind("DataSimSignal") { DataSimSignalHooker.hook(loader) }
            bind("StatusBarLayout") { StatusBarLayoutHooker.hook(loader) }
            bind("SystemUiAppearance") { SystemUiAppearanceHooker.hook(loader) }
            bind("PowerIndicator") { PowerIndicatorHooker.hook(loader) }
            bind("RotationSuggestion") { RotationSuggestionHooker.hook(loader) }
            bind("CarrierName") { CarrierNameHooker.hook(loader) }
            bind("QsTileCorner") { QsTileCornerHooker.hook(loader) }
            bind("QsSliderPercentage") { QsSliderPercentageHooker.hook(loader) }
            bind("SideVolumePercentage") { SideVolumePercentageHooker.hook(loader) }
            bind("SideVolumeAppearance") { SideVolumeAppearanceHooker.hook(loader) }
            bind("ImmersiveNavigation") { ImmersiveNavigationHooker.hookSystemUi(loader) }
            bind("AospBackPanel") { AospBackPanelHooker.hook(loader) }
            bind("BackGesture") { BackGestureHooker.hook(loader) }
            bind("AospVolume") { AospVolumeHooker.hook(loader) }
            bind("VolumeSafetyWarning") { VolumeSafetyWarningHooker.hook(loader) }
            bind("NativeLiveUpdate") { NativeLiveUpdateHooker.hook(loader) }
            bind("C16StackedSignal") { C16StackedSignalHooker.hook(loader) }
            bind("SystemUi") { SystemUiHooker.hook(Hosts.Ui, loader) }
            bind("DisconnectedBluetoothIcon") { DisconnectedBluetoothIconHooker.hook(loader) }
            bind("StatusBarScrollToTop") { StatusBarScrollToTopHooker.hookSystemUi(loader) }
            bind("FluidCloudBattery") { FluidCloudBatteryHooker.hook(loader) }
            bind("FluidCloudMaterial") { FluidCloudMaterialHooker.hook(loader) }
            bind("PermanentClockSeconds") { PermanentClockSecondsHooker.hookSystemUi(loader) }
            bind("ClockPeriod") { ClockPeriodHooker.hook(loader) }
            bind("ClockTabularDigits") { ClockTabularDigitsHooker.hook(loader) }
            bind("ClockSpacing") { ClockSpacingHooker.hook(loader) }
            bind("NotificationRemoval") { NotificationRemovalHooker.hookSystemUi(loader) }
            bind("NotificationClearButton") { NotificationClearButtonHooker.hook(loader) }
            bind("HideNotificationClear") { HideNotificationClearHooker.hook(loader) }
            bind("RetainLockscreenNotifications") { RetainLockscreenNotificationsHooker.hook(loader) }
            bind("SmallWindow") { SmallWindowHooker.hookSystemUi(loader) }
            bind("NetworkSpeed") { NetworkSpeedHooker.hook(loader) }
            bind("FaceTapUnlock") { FaceTapUnlockHooker.hook(loader) }
            bind("FaceAuthCapsule") { FaceAuthCapsuleHooker.hook(loader) }
            bind("KeyguardGestureHandle") { KeyguardGestureHandle.hook(loader) }
            bind("PasswordDialHighlight") { PasswordDialHighlightHooker.hook(loader) }
            bind("PinSwipeInput") { PinSwipeInputHooker.hook(loader) }
            bind("PinShuffleInput") { PinShuffleInputHooker.hook(loader) }
            bind("PasswordEmergency") { PasswordEmergencyHooker.hook(loader) }
            bind("FluidCloudMediaBlacklist") { FluidCloudMediaBlacklistHooker.hook(loader) }
            bind("FluidCloudRecents") { FluidCloudRecentsHooker.hook(loader) }
            bind("StatusBarKeep") { StatusBarKeepHooker.hook(loader) }
        }
        else -> bind("FluidBrowser") { FluidCloudBrowserHooker.hook(loader) }
    }
    return true
}
