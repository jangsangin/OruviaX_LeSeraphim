package com.mi.oruviax.ui

import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.core.content.edit
import com.mi.couiopen17.CouiOpen17BottomBarAutoCollapse
import com.mi.couiopen17.CouiOpen17AccentPreset
import com.mi.oruviax.ui.coui.SwitchHaptics
import com.mi.oruviax.ui.season.EffectChoices
import com.mi.oruviax.ui.season.Holiday
import com.mi.oruviax.ui.season.HolidayRegion
import com.mi.oruviax.ui.season.SeasonDivision
import com.mi.oruviax.ui.season.SeasonMode
import com.mi.oruviax.ui.season.SeasonSettings
import com.mi.oruviax.ui.season.EffectAmount
import com.mi.oruviax.ui.season.SolarSeason
import com.mi.uifoundation.ThemePalette

internal enum class BarMode {
    Coui, LiquidGlass, Standard, Off;
    val visible get() = this != Off
    val collapsible get() = this == Coui || this == LiquidGlass
    val choices get() = when {
        collapsible -> CouiOpen17BottomBarAutoCollapse.entries.toList()
        visible -> listOf(CouiOpen17BottomBarAutoCollapse.Bottom, CouiOpen17BottomBarAutoCollapse.Off)
        else -> listOf(CouiOpen17BottomBarAutoCollapse.Off)
    }
}

private val UiStyle.defaultCouiAccent get() =
    if (this == UiStyle.ORUVIA) CouiOpen17AccentPreset.Red else CouiOpen17AccentPreset.System

internal val LocalAppearance = compositionLocalOf { Appearance() }

@Immutable
internal data class Appearance(
    val style: UiStyle = UiStyle.COUI,
    val mode: Mode = Mode.System,
    val accent: Accent = Accent.Default,
    val classicIcon: Boolean = false,
    val smoother: Boolean = false,
    val couiAccent: CouiOpen17AccentPreset = style.defaultCouiAccent,
    val couiMonet: Boolean = false,
    val couiKeyColor: Int? = null,
    val couiPalette: Int = 0,
    val couiPalette2026: ThemePalette = ThemePalette.CMF,
    val couiSpec: Int = 0,
    val materialDynamic: Boolean = true,
    val materialSeed: Long? = null,
    val materialSpec: Int = 2026,
    val materialPalette: ThemePalette = ThemePalette.TonalSpot,
    val materialPalette2026: ThemePalette = ThemePalette.CMF,
    val materialFloating: Boolean = false,
    val materialHaptics: Boolean = true,
    val materialSwitchIcons: Boolean = false,
    val homeClassicCard: Boolean = true,
    private val flowBackground: Boolean = true,
    val barMode: BarMode = BarMode.Coui,
    val preferredCollapse: CouiOpen17BottomBarAutoCollapse = CouiOpen17BottomBarAutoCollapse.Off,
    val hideLabels: Boolean = false,
    val mainSwipe: Boolean = true,
    val subSwipe: Boolean = true,
    val predictiveBack: Boolean = true,
    val switchHaptics: Boolean = true,
    val seasons: SeasonSettings = SeasonSettings(),
) {
    // The old preference was shared. Keep the user's choice for COUI across style changes.
    val supportsFeatureBackground get() = style == UiStyle.COUI
    val showsFeatureBackground get() = supportsFeatureBackground && flowBackground

    val monet get() = when (style) {
        UiStyle.COUI -> couiMonet
        UiStyle.ORUVIA -> false
        UiStyle.MD3E -> materialDynamic
    }
    // barMode belongs to COUI. A saved Off, docked or LiquidGlass mode cannot
    // change Oruvia's navigation, page padding, gesture fallback or preview.
    val collapseChoices get() = if (style == UiStyle.ORUVIA) CouiOpen17BottomBarAutoCollapse.entries else barMode.choices
    val collapse get() = preferredCollapse.takeIf { it in collapseChoices } ?: CouiOpen17BottomBarAutoCollapse.Off
    val barVisible get() = style != UiStyle.COUI || barMode.visible
    val usesCouiGlassBar get() = style == UiStyle.COUI && barMode == BarMode.Coui
    val floatingBar get() = when (style) {
        UiStyle.MD3E -> materialFloating
        UiStyle.COUI -> barMode.collapsible
        UiStyle.ORUVIA -> true
    }
    val canSwipe get() = mainSwipe || !barVisible

    // The old 2026 theme always used CMF and left the pre-2026 selection untouched.
    val activeCouiPalette get() = if (couiSpec == 2) couiPalette2026.ordinal else couiPalette
    val activeMaterialPalette get() = when {
        materialSpec == 2026 -> materialPalette2026
        materialPalette in ThemePalette.choices(materialSpec) -> materialPalette
        else -> ThemePalette.TonalSpot
    }

    fun supportedCouiSpecs(): List<Int> =
        if (ThemePalette.classic.getOrNull(couiPalette)?.supports2025 == true) listOf(0, 1, 2) else listOf(0, 2)

    // Keep the page visible when comparing palettes on the same spec.
    fun needsTransitionFrom(old: Appearance) =
        style != old.style || mode != old.mode || monet != old.monet ||
            materialDynamic != old.materialDynamic || materialSpec != old.materialSpec

    // Existing installations may still carry a trial color, palette, or wallpaper seed.
    fun fixedOruviaColors(): Appearance = if (style != UiStyle.ORUVIA) this else copy(
        accent = Accent.Default, couiAccent = CouiOpen17AccentPreset.Red, couiMonet = false,
        couiKeyColor = null, couiPalette = 0, couiPalette2026 = ThemePalette.CMF, couiSpec = 0,
    )

    fun withMode(index: Int): Appearance {
        val next = Mode.entries[index % Mode.entries.size]
        val dynamic = index >= Mode.entries.size
        return when (style) {
            UiStyle.COUI -> copy(mode = next, couiMonet = dynamic)
            UiStyle.ORUVIA -> copy(mode = next).fixedOruviaColors()
            UiStyle.MD3E -> copy(mode = next)
        }
    }
}

// Keep the keys used by the original Christmas and winter preferences.
private val Enum<*>.effectKey get() = "seasons." + name.replaceFirstChar { it.lowercaseChar() }

private inline fun <reified E : Enum<E>> Any?.enumOr(default: E) =
    enumValues<E>().firstOrNull { it.name == this } ?: default

// The previous gallery wrote a single mode and accent. Only the style that was active
// inherits those two values. Other styles start with their original defaults.
internal class AppearanceStore(private val prefs: SharedPreferences) {
    fun read(requested: UiStyle? = null): Appearance {
        val p = prefs.all
        val savedStyle = p["style"]
        val active = savedStyle.enumOr(UiStyle.COUI)
        val style = requested ?: active
        // A removed style's unscoped settings do not belong to the fallback style.
        val inheritLegacy = style == active && (savedStyle == null || savedStyle == style.name)
        fun local(key: String) = p["$style.$key"] ?: p[key].takeIf { inheritLegacy }
        fun flag(key: String, default: Boolean = false) = p[key] as? Boolean ?: default
        fun <T : Enum<T>> choices(items: List<T>) = items.fold(EffectChoices<T>()) { choices, item ->
            val mode = p[item.effectKey].enumOr(SeasonMode.Auto)
            if (mode == SeasonMode.Auto) choices else choices.choose(item, mode)
        }
        fun index(key: String, last: Int) = (p[key] as? Int)?.takeIf { it in 0..last } ?: 0
        return Appearance(
            style = style,
            mode = local("mode").enumOr(
                if (style != active) p["$active.mode"].enumOr(Mode.System) else Mode.System
            ),
            accent = local("accent").enumOr(Accent.Default),
            classicIcon = flag("classicIcon"),
            hideLabels = local("hideLabels") == true,
            smoother = flag("app_coloros17_smoother_card_corners"),
            couiAccent = p["couiAccent"].enumOr(style.defaultCouiAccent),
            couiMonet = flag("couiMonet"),
            couiKeyColor = p["couiKeyColor"] as? Int,
            couiPalette = index("couiPalette", ThemePalette.classic.lastIndex),
            couiPalette2026 = p["couiPalette2026"].enumOr(ThemePalette.CMF),
            couiSpec = index("couiSpec", 2),
            materialDynamic = flag("materialDynamic", true),
            materialSeed = p["materialSeed"] as? Long,
            materialSpec = (p["materialSpec"] as? Int)?.takeIf { it == 2021 || it == 2025 } ?: 2026,
            materialPalette = p["materialPalette"].enumOr(ThemePalette.TonalSpot),
            materialPalette2026 = p["materialPalette2026"].enumOr(ThemePalette.CMF),
            materialFloating = flag("materialFloating"),
            materialHaptics = flag("materialHaptics", true),
            materialSwitchIcons = flag("materialSwitchIcons"),
            homeClassicCard = flag("homeClassicCard", true),
            flowBackground = flag("flowBackground", true),
            barMode = p["barMode"].enumOr(BarMode.Coui),
            preferredCollapse = p[if (style == UiStyle.ORUVIA) "ORUVIA.collapse" else "collapse"]
                .enumOr(CouiOpen17BottomBarAutoCollapse.Off),
            mainSwipe = flag("mainSwipe", true),
            subSwipe = flag("subSwipe", true),
            predictiveBack = flag("predictiveBack", true),
            switchHaptics = flag(SwitchHaptics.Key, true),
            seasons = SeasonSettings(
                enabled = flag("seasons.enabled", true),
                region = p["seasons.holidayRegion"].enumOr(HolidayRegion.Korea),
                holidays = choices(Holiday.entries),
                division = p["seasons.division"].enumOr(SeasonDivision.Auto),
                ambient = choices(SolarSeason.entries),
                // Keep the original key so the existing snowfall preference applies to all seasons.
                effectAmount = p["seasons.snowAmount"].enumOr(EffectAmount.Default),
            ),
        ).fixedOruviaColors()
    }

    fun save(value: Appearance) = with(value.fixedOruviaColors()) {
        prefs.edit {
            putString("style", style.name)
            putString("$style.mode", mode.name)
            putString("$style.accent", accent.name)
            putBoolean("$style.hideLabels", hideLabels)
            putBoolean("classicIcon", classicIcon)
            putBoolean("app_coloros17_smoother_card_corners", smoother)
            if (style == UiStyle.COUI) {
                putString("couiAccent", couiAccent.name)
                putBoolean("couiMonet", couiMonet)
                if (couiKeyColor == null) remove("couiKeyColor") else putInt("couiKeyColor", couiKeyColor)
                putInt("couiPalette", couiPalette)
                putString("couiPalette2026", couiPalette2026.name)
                putInt("couiSpec", couiSpec)
                putBoolean("flowBackground", showsFeatureBackground)
            }
            putBoolean("materialDynamic", materialDynamic)
            if (materialSeed == null) remove("materialSeed") else putLong("materialSeed", materialSeed)
            putInt("materialSpec", materialSpec)
            putString("materialPalette", materialPalette.name)
            putString("materialPalette2026", materialPalette2026.name)
            putBoolean("materialFloating", materialFloating)
            putBoolean("materialHaptics", materialHaptics)
            putBoolean("materialSwitchIcons", materialSwitchIcons)
            remove("homeDeviceCard")
            putBoolean("homeClassicCard", homeClassicCard)
            if (style == UiStyle.ORUVIA) {
                putString("ORUVIA.collapse", preferredCollapse.name)
            } else if (style == UiStyle.COUI) {
                putString("barMode", barMode.name)
                putString("collapse", preferredCollapse.name)
            }
            putBoolean("mainSwipe", mainSwipe)
            putBoolean("subSwipe", subSwipe)
            putBoolean("predictiveBack", predictiveBack)
            putBoolean(SwitchHaptics.Key, switchHaptics)
            putBoolean("seasons.enabled", seasons.enabled)
            putString("seasons.holidayRegion", seasons.region.name)
            Holiday.entries.forEach { putString(it.effectKey, seasons.holidays[it].name) }
            putString("seasons.division", seasons.division.name)
            SolarSeason.entries.forEach { putString(it.effectKey, seasons.ambient[it].name) }
            putString("seasons.snowAmount", seasons.effectAmount.name)
        }
    }
}
