package com.mi.oruviax.seraphim

import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.seraphim.controlcentre.PanelSettings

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

/** Marks of the panels on the control centre rail, stored as one comma list. */
internal data object SeraphimRailIcons : SeraphimKey<String> {
    override val key get() = PanelSettings.PAGE_RAIL_ICONS
    override val host get() = Hosts.Ui
    override val default: String get() = PanelSettings.formatRailIcons(emptyList())
    override fun accept(value: Any?) = (value as? String)?.takeIf { it == PanelSettings.formatRailIcons(it.split(',')) }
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

    /** Everything a backup may hold. A new key belongs here too. */
    val all: Map<String, SeraphimKey<*>> = listOf(
        ControlCentre, TileNames, StockTileSize, ShadeTheme, FolderTileSize, LockScreenActions, PageRail, RailIcons,
    ).associateBy { it.key }
}
