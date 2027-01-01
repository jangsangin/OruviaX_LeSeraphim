package com.mi.oruviax.scopes

import android.content.Context
import android.content.Intent

internal const val LAB = REALME + "feature.laboratory."

internal data class RealmeLabEntry(
    val option: Option, val key: String, val title: String,
    val fragment: String? = null, val app: String? = null,
)

internal val realmeLabEntries = listOf(
    RealmeLabEntry(Option.SleepCapsule, "lab_well_being", "string_well_being_title", app = "com.realme.wellbeing"),
    RealmeLabEntry(Option.HeartRate, "heart_rate_detection", "heart_rate_detection", app = "com.oplus.heartrate.detect"),
    RealmeLabEntry(Option.DcDimming, "key_dc_backlight_in_mode", "settings_dc_backlight_mode_title_new_DC",
        fragment = LAB + "RmDcDimmingFragment"),
    RealmeLabEntry(Option.DualMusic, "lab_double_ear", "dual_earphone_setting_title",
        fragment = REALME + "doubleears.DoubleEarphoneSettingFragment"),
)

internal fun Context.labIntent(pkg: String): Intent? = runCatching {
    val pm = packageManager
    if (!pm.getApplicationInfo(pkg, 0).enabled) return null
    val launch = pm.getLaunchIntentForPackage(pkg) ?: return null
    val target = pm.resolveActivity(launch, 0)?.activityInfo ?: return null
    launch.takeIf { target.enabled && target.exported && target.packageName == pkg }
}.getOrNull()

internal fun realmeDependencyAvailable(context: Context, option: Option): Boolean {
    val pkg = realmeLabEntries.firstOrNull { it.option == option }?.app ?: return true
    return context.labIntent(pkg) != null
}
