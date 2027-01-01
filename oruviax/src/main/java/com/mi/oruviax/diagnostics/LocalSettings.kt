package com.mi.oruviax.diagnostics

import com.mi.couiopen17.CouiOpen17AccentPreset
import com.mi.couiopen17.CouiOpen17BottomBarAutoCollapse
import com.mi.oruviax.ui.Accent
import com.mi.oruviax.ui.BarMode
import com.mi.oruviax.ui.DeskCodec
import com.mi.oruviax.ui.DeskLayout
import com.mi.oruviax.ui.DeskStyle
import com.mi.oruviax.ui.Mode
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.UiStyle
import com.mi.oruviax.ui.coui.AppVisualEffect
import com.mi.oruviax.ui.coui.SwitchHaptics
import com.mi.oruviax.ui.coui.VisualEffectMode
import com.mi.oruviax.ui.season.EffectAmount
import com.mi.oruviax.ui.season.Holiday
import com.mi.oruviax.ui.season.HolidayRegion
import com.mi.oruviax.ui.season.SeasonDivision
import com.mi.oruviax.ui.season.SeasonMode
import com.mi.oruviax.ui.season.SolarSeason
import com.mi.oruviax.ui.update.UpdateChannel
import com.mi.uifoundation.ThemePalette
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Only portable UI choices. A caller must edit these keys individually, never clear the whole file. */
internal object LocalSettings {
    private const val APPEARANCE = "appearance"
    private const val DESK = "feature_desk"
    private const val UPDATES = "software_updates"
    private const val CORNERS = "app_coloros17_smoother_card_corners"
    private const val LEGACY_BLUR = "blur_effect_enabled"
    val groups: Set<String> = setOf(APPEARANCE, DESK, UPDATES)

    private val switches = buildSet {
        addAll(listOf("classicIcon", "hideLabels", CORNERS, "couiMonet", "materialDynamic",
            "materialFloating", "materialHaptics", "materialSwitchIcons", "homeClassicCard",
            "flowBackground", "mainSwipe", "subSwipe", "predictiveBack", SwitchHaptics.Key,
            "seasons.enabled", LEGACY_BLUR))
        UiStyle.entries.forEach { add("$it.hideLabels") }
    }
    private val choices = buildMap<String, Set<String>> {
        fun choice(key: String, entries: List<Enum<*>>) {
            put(key, entries.mapTo(mutableSetOf()) { it.name })
        }
        choice("style", UiStyle.entries)
        // Older OruviaX builds used unscoped fallbacks for the active interface.
        choice("mode", Mode.entries)
        choice("accent", Accent.entries)
        for (style in UiStyle.entries) {
            choice("$style.mode", Mode.entries)
            choice("$style.accent", Accent.entries)
        }
        choice("couiAccent", CouiOpen17AccentPreset.entries)
        choice("couiPalette2026", ThemePalette.entries)
        choice("materialPalette", ThemePalette.classic)
        choice("materialPalette2026", ThemePalette.entries)
        choice("barMode", BarMode.entries)
        choice("collapse", CouiOpen17BottomBarAutoCollapse.entries)
        choice("ORUVIA.collapse", CouiOpen17BottomBarAutoCollapse.entries)
        choice("seasons.holidayRegion", HolidayRegion.entries)
        choice("seasons.division", SeasonDivision.entries)
        choice("seasons.snowAmount", EffectAmount.entries)
        for (season in Holiday.entries + SolarSeason.entries)
            choice("seasons." + season.name.replaceFirstChar { it.lowercaseChar() }, SeasonMode.entries)
        AppVisualEffect.entries.forEach { choice(it.preferenceKey, VisualEffectMode.entries) }
    }

    private fun appearance(key: String, value: Any?): Any? = when {
        key in switches -> value as? Boolean
        key in choices -> (value as? String)?.takeIf { it in choices.getValue(key) }
        key == "couiKeyColor" -> (value as? Int)?.takeIf { (it ushr 24) == 255 }
        key == "couiPalette" -> (value as? Int)?.takeIf { it in ThemePalette.classic.indices }
        key == "couiSpec" -> (value as? Int)?.takeIf { it in 0..2 }
        key == "materialSeed" -> (value as? Long)?.takeIf { it in 0xFF000000L..0xFFFFFFFFL }
        key == "materialSpec" -> (value as? Int)?.takeIf { it == 2021 || it == 2025 || it == 2026 }
        else -> null
    }

    fun capture(group: String, raw: Map<String, *>): ConfigValues = buildMap {
        for ((key, stored) in raw) {
            val value = when (group) {
                APPEARANCE -> appearance(key, stored)
                DESK -> (stored as? String)?.let { desk(key, it) }
                UPDATES -> when (key) {
                    "channel" -> (stored as? String)?.takeIf { name -> UpdateChannel.entries.any { it.name == name } }
                    "startup" -> stored as? Boolean
                    else -> null
                }
                else -> null
            }
            if (value != null) put(key, value)
        }
    }.toSortedMap()

    /** Translate onextbox_prefs only. Absent old choices must not reset unrelated OruviaX styles. */
    fun convert(raw: ConfigValues): ConfigGroups {
        val theme = buildMap<String, Any> {
            fun copy(from: String, key: String = from) {
                appearance(key, raw[from])?.let { put(key, it) }
            }

            if (raw["app_ui_style"] == "ColorOs" || raw["app_ui_style"] == "ColorOs16") put("style", "COUI")
            val mode = listOf("coloros_theme_mode", "app_theme_mode").firstNotNullOfOrNull { key ->
                (raw[key] as? String)?.takeIf { value -> Mode.entries.any { it.name == value.removePrefix("Monet") } }
            }
            if (mode != null) {
                put("COUI.mode", mode.removePrefix("Monet"))
                put("couiMonet", mode.startsWith("Monet"))
            }
            (raw["app_theme_key_color"] as? Long)?.takeIf { it in 0xFF000000L..0xFFFFFFFFL }?.let {
                put("couiKeyColor", it.toInt())
            }
            copy("app_coui_accent", "couiAccent")
            copy("app_theme_palette_style", "couiPalette")
            copy("app_theme_color_spec", "couiSpec")
            if (get("couiSpec") == 2) put("couiPalette2026", ThemePalette.CMF.name)
            copy(CORNERS)
            copy(SwitchHaptics.Key)
            copy("bottom_bar_hide_labels", "COUI.hideLabels")
            copy("main_page_swipe_enabled", "mainSwipe")
            copy("sub_page_swipe_enabled", "subSwipe")
            when (raw["feature_background_style"]) {
                0 -> put("flowBackground", false)
                1, 2 -> put("flowBackground", true)
            }

            val bar = when (raw["floating_bottom_bar_mode"]) {
                "coui" -> BarMode.Coui
                "liquid_glass" -> BarMode.LiquidGlass
                "standard" -> BarMode.Standard
                "off" -> BarMode.Off
                else -> (raw["liquid_glass_bottom_bar"] as? Boolean)?.let {
                    if (it) BarMode.LiquidGlass else BarMode.Coui
                }
            }
            if (bar != null) put("barMode", bar.name)
            CouiOpen17BottomBarAutoCollapse.entries.firstOrNull {
                it.name.lowercase() == raw["bottom_bar_auto_collapse"]
            }?.let { put("collapse", it.name) }

            AppVisualEffect.entries.forEach { copy(it.preferenceKey) }
            val blurKey = AppVisualEffect.BackgroundBlur.preferenceKey
            if (blurKey !in this && raw[LEGACY_BLUR] is Boolean)
                put(blurKey, if (raw[LEGACY_BLUR] == false) VisualEffectMode.Off.name else VisualEffectMode.FollowSystem.name)
        }
        val updates = buildMap<String, Any> {
            when (raw["update_channel"]) {
                "Ci", "GitHubCi" -> put("channel", UpdateChannel.Ci.name)
                "Release" -> put("channel", UpdateChannel.Release.name)
            }
            (raw["launch_update_prompt"] as? Boolean)?.let { put("startup", it) }
        }
        return buildMap {
            if (theme.isNotEmpty()) put(APPEARANCE, theme.toSortedMap())
            if (updates.isNotEmpty()) put(UPDATES, updates.toSortedMap())
        }
    }

    @Serializable private data class LayoutSnapshot(val version: Int, val layout: DeskLayout)

    private val explicitStyle = Json { encodeDefaults = true }
    private val shortcuts = setOf("Display", "Update", "AppSettings")
    private val features = ONextBoxFeature.entries.mapTo(linkedSetOf()) { it.name }
    private val folderId = Regex("folder:[1-9][0-9]{0,4}")

    private fun desk(key: String, raw: String): String? {
        if (raw.length > 32 * 1024) return null
        return try {
            when (key) {
                "styleMode" -> raw.takeIf { it == "Follow" || it == "Manual" }
                "style" -> {
                    val style = Json.decodeFromString<DeskStyle>(raw).normalised()
                    // An explicit zero corner distinguished a legacy manual style from following the OS.
                    val codec = if (DeskCodec.hasExplicitCorner(raw)) explicitStyle else Json
                    codec.encodeToString(style)
                }
                "layout" -> layout(raw, shortcuts)
                "layout_onextbox" -> layout(raw, features)
                else -> null
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun layout(raw: String, catalog: Set<String>): String? {
        val (version, layout) = Json.decodeFromString<LayoutSnapshot>(raw)
        if (version != 1 || layout.columns !in 1..16 || layout.items.size !in 1..128) return null
        val seen = mutableSetOf<String>()
        val items = layout.items.mapNotNull { tile ->
            if (tile.w !in 1..minOf(2, layout.columns) || tile.h !in 1..2 ||
                tile.x !in 0..layout.columns - tile.w || tile.y !in 0..1024 - tile.h ||
                tile.style !in 0..2 || tile.members.size !in 1..128) return null
            if (tile.folder && !folderId.matches(tile.id)) return@mapNotNull null
            val members = tile.members.filter { it in catalog && seen.add(it) }
            if (members.isEmpty()) return@mapNotNull null
            // Keep only catalogue IDs and coordinates. User-entered folder labels never leave the device.
            tile.copy(members = members, title = "")
        }
        if (items.isEmpty()) return null
        return DeskCodec.encode(DeskLayout(layout.columns, items).fit(layout.columns, seen.toList()))
    }
}
