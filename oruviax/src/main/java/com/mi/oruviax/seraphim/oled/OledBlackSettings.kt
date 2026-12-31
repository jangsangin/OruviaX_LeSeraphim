package com.mi.oruviax.seraphim.oled

import com.mi.oruviax.seraphim.compat.HookConfigSnapshot

/** OLED black (jangsangin/oledblack): almost black solid backgrounds become pure black in the chosen apps. */
internal object OledBlackSettings {
    const val ENABLED = "oled_black_enabled"
    const val PACKAGES = "oled_black_packages"

    /** Hook side. */
    fun selectedXposed(packageName: String): Boolean =
        HookConfigSnapshot.boolean(ENABLED, false) == true && !OledBlackRules.isExcluded(packageName) &&
            packageName in HookConfigSnapshot.stringSet(PACKAGES, emptySet()).orEmpty()
}
