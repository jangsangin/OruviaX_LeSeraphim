package com.mi.oruviax.seraphim.launcher

import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.layout.LayoutSettings
import com.mi.oruviax.launcher.layout.SearchProvider
import io.github.libxposed.api.XposedInterface

/** OruviaX's dock search bar as it was when this launcher process started; the bar itself is installed once as well. */
internal object DockSearch {
    private var settings = LayoutSettings()

    fun read(api: XposedInterface) { settings = LayoutSettings.read(api.getRemotePreferences(LAUNCHER_GROUP).all) }

    val provider: SearchProvider get() = settings.search
    val widthPercent: Int get() = settings.width
}
