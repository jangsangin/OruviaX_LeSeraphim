package com.mi.oruviax.seraphim

import com.mi.oruviax.seraphim.controlcentre.PanelSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeraphimSettingsTest {
    @Test fun missingAndForeignValuesUseTheDefault() {
        assertEquals(false, SeraphimKeys.ControlCentre.read(emptyMap<String, Any>()))
        assertEquals(true, SeraphimKeys.TileNames.read(emptyMap<String, Any>()))
        assertEquals(false, SeraphimKeys.ControlCentre.read(mapOf(PanelSettings.ENABLED to 1)))
        assertEquals("system", SeraphimKeys.ShadeTheme.read(mapOf(PanelSettings.SHADE_THEME to "blue")))
        assertEquals("dark", SeraphimKeys.ShadeTheme.read(mapOf(PanelSettings.SHADE_THEME to "dark")))
    }

    @Test fun railIconsKeepTheStoredFormOfThePanel() {
        val default = SeraphimKeys.RailIcons.default
        assertEquals("heart,signal,dot,dot,dot", default)
        assertEquals("star,music,dot,home,dot", SeraphimKeys.RailIcons.accept("star,music,dot,home,dot"))
        assertNull(SeraphimKeys.RailIcons.accept("star,unknown"))
        assertEquals(default, SeraphimKeys.RailIcons.read(mapOf(PanelSettings.PAGE_RAIL_ICONS to "bad")))
    }
}
