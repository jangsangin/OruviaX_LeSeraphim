package com.mi.oruviax.seraphim

import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.recents.validRecentPackage
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.seraphim.controlcentre.PanelSettings
import dev.glass.soundbar.PanelSettings as GlassSettings

/** Preferences of this fork's features, apart from upstream's groups so that neither touches the other. */
internal const val SERAPHIM_GROUP = "seraphim_features"

internal sealed interface SeraphimKey<T : Any> {
    val key: String
    val default: T
    /** The app that reads it, which must be in the module scope. */
    val host: String
    /** Null when the value has another type or is out of range. */
    fun accept(value: Any?): T?
    fun read(values: Map<String, *>): T = accept(values[key]) ?: default
}

internal data class SeraphimFlag(
    override val key: String, override val default: Boolean = false, override val host: String = Hosts.Ui,
) : SeraphimKey<Boolean> {
    override fun accept(value: Any?) = value as? Boolean
}

internal data class SeraphimChoice(
    override val key: String, val values: List<String>, override val default: String = values.first(),
    override val host: String = Hosts.Ui,
) : SeraphimKey<String> {
    override fun accept(value: Any?) = (value as? String)?.takeIf { it in values }
}

internal data class SeraphimNumber(
    override val key: String, val range: IntRange, override val default: Int, override val host: String = Hosts.Ui,
) : SeraphimKey<Int> {
    override fun accept(value: Any?) = (value as? Int)?.takeIf { it in range }
}

internal data class SeraphimPackages(override val key: String, override val host: String = Hosts.Ui) : SeraphimKey<Set<String>> {
    override val default get() = emptySet<String>()
    override fun accept(value: Any?) = (value as? Set<*>)?.filterIsInstance<String>()?.toSet()
        ?.takeIf { it.size == value.size && it.all(::validRecentPackage) }
}

/** Marks of the panels on the control centre rail, stored as one comma list. */
internal data object SeraphimRailIcons : SeraphimKey<String> {
    override val key get() = PanelSettings.PAGE_RAIL_ICONS
    override val host get() = Hosts.Ui
    override val default: String get() = PanelSettings.formatRailIcons(emptyList())
    override fun accept(value: Any?) = (value as? String)?.takeIf { it == PanelSettings.formatRailIcons(it.split(',')) }
}

/** One stored value of the glass engine. The engine limits the range when it reads, so only the type is checked. */
internal class SeraphimGlassValue(name: String, private val sample: Any?) : SeraphimKey<Any> {
    override val key = GlassSettings.PREFIX + name
    override val host get() = Hosts.Ui
    // Colours are absent until the user picks one.
    override val default get() = sample ?: 0
    override fun accept(value: Any?): Any? = value?.takeIf { it.javaClass == default.javaClass && (it !is Float || it.isFinite()) }
}

/** Key names are the ones ONextBox used, so ported hooks read them unchanged. */
internal object SeraphimKeys {
    val ControlCentre = SeraphimFlag(PanelSettings.ENABLED)
    val TileNames = SeraphimFlag(PanelSettings.TILE_NAMES, true)
    val StockTileSize = SeraphimFlag(PanelSettings.STOCK_TILE_SIZE)
    val ShadeTheme = SeraphimChoice(PanelSettings.SHADE_THEME, listOf("system", "dark", "light"))
    val FolderTileSize = SeraphimChoice(PanelSettings.FOLDER_TILE_SIZE, PanelSettings.FOLDER_TILE_SIZES)
    val LockScreenActions = SeraphimFlag(PanelSettings.LOCK_SCREEN_ACTIONS)
    val PageRail = SeraphimFlag(PanelSettings.PAGE_RAIL)
    val RailIcons = SeraphimRailIcons

    val Glass = SeraphimFlag(GlassSettings.MASTER_KEY)
    val GlassLightSpread = SeraphimFlag(GlassSettings.LIGHT_SPREAD_KEY)
    val GlassSparkles = SeraphimFlag(GlassSettings.SPARKLES_KEY)
    val GlassPlane = SeraphimFlag(GlassSettings.PLANE_KEY)

    val HomeRotation = launcher("launcher_home_rotation")
    val Library = launcher("launcher_rightmost_categories")
    /** Only read to carry it over: upstream's IconOption.FullPageFolders does this now, see adoptFreeFolder. */
    val FreeFolder = launcher("launcher_free_folder")
    val FolderAdd = launcher("launcher_folder_add_apps")
    val FolderDelete = launcher("launcher_folder_delete")
    val AllNumberBadge = launcher("launcher_all_number_badge")
    // The parts of the HyperOS motion do nothing without the first switch, see LauncherHyperMotionHooker.
    val HyperMotion = launcher("launcher_hyper_motion")
    val HyperStack = launcher("launcher_hyper_motion_stack", true)
    val HyperStackBlur = launcher("launcher_hyper_motion_stack_blur", true)
    val HyperDepth = launcher("launcher_hyper_motion_depth", true)
    val HyperWindow = launcher("launcher_hyper_motion_window", true)
    val HyperStackAmount = SeraphimNumber("launcher_hyper_stack_amount", 50..200, 100, LAUNCHER_PACKAGE)
    val HyperDepthScale = SeraphimNumber("launcher_hyper_depth_scale", 75..100, 85, LAUNCHER_PACKAGE)
    val HyperSpeed = SeraphimNumber("launcher_hyper_speed", 50..200, 100, LAUNCHER_PACKAGE)
    val OledBlack = SeraphimFlag("oled_black_enabled")
    val OledPackages = SeraphimPackages("oled_black_packages")

    val RefreshUnlock = SeraphimFlag("settings_unlock_refresh_rate", host = Hosts.Settings)
    val Refresh165 = SeraphimFlag("refresh_165_idle_downshift_enabled", host = Hosts.Settings)

    /** Opens the entry on the Settings home as pages inside Settings instead of this app. */
    val SettingsAddon = SeraphimFlag("settings_home_entry_addon", host = Hosts.Settings)

    private fun launcher(key: String, default: Boolean = false) = SeraphimFlag(key, default, LAUNCHER_PACKAGE)

    /** Everything a backup may hold. A new key belongs here too. */
    val all: Map<String, SeraphimKey<*>> = listOf(
        ControlCentre, TileNames, StockTileSize, ShadeTheme, FolderTileSize, LockScreenActions, PageRail, RailIcons, Glass,
        HomeRotation, Library, FreeFolder, FolderAdd, FolderDelete, AllNumberBadge, HyperMotion, HyperStack, HyperStackBlur, HyperDepth, HyperWindow,
        HyperStackAmount, HyperDepthScale, HyperSpeed, OledBlack, OledPackages, RefreshUnlock, Refresh165, SettingsAddon,
    ).plus(GlassSettings().toValues().map { (name, sample) -> SeraphimGlassValue(name, sample) }).associateBy { it.key }
}
