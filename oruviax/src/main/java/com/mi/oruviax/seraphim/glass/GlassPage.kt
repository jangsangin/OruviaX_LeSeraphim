package com.mi.oruviax.seraphim.glass

import com.mi.oruviax.ui.navigation.Page

/** Pages of the glass feature. The first one holds the master switch. */
internal enum class GlassPage(val route: Page) {
    SoftLightGlass(Page.SeraphimGlass),
    LiquidGlass(Page.SeraphimGlassMaterial),
    GlassVolume(Page.SeraphimGlassVolume),
    GlassVolumeTone(Page.SeraphimGlassVolumeTone),
    GlassNotification(Page.SeraphimGlassNotification),
    GlassHeadsUp(Page.SeraphimGlassHeadsUp),
    GlassFluidCloud(Page.SeraphimGlassFluidCloud),
    GlassControlCenter(Page.SeraphimGlassControlCenter),
    GlassLockscreen(Page.SeraphimGlassLockscreen),
    GlassLauncher(Page.SeraphimGlassLauncher),
    GlassRecents(Page.SeraphimGlassRecents);

    companion object {
        fun of(page: Page) = entries.first { it.route == page }
    }
}
