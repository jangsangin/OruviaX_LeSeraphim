package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object LargeNetworkTypeSettings {
    const val KEY = "systemui_large_network_type"
    const val FONT_KEY = "systemui_large_network_type_system_font"
    const val BOLD_KEY = "systemui_large_network_type_bold"
    const val ARTWORK_KEY = "systemui_large_network_type_artwork"
    // New key: do not resurrect the old, ineffective LTE text preference.
    const val LTE_KEY = "systemui_large_network_type_artwork_lte"
    const val POSITION_KEY = "systemui_large_network_type_position"
    fun positionXposed() = LargeNetworkPositionRules.normalize(
        HookConfigSnapshot.int(POSITION_KEY, LargeNetworkPositionRules.RIGHT) ?: LargeNetworkPositionRules.RIGHT)
    fun usesArtworkXposed() = enabledXposed() && HookConfigSnapshot.boolean(ARTWORK_KEY, false) == true
    fun usesLteXposed() = usesArtworkXposed() && HookConfigSnapshot.boolean(LTE_KEY, false) == true
    fun usesBoldXposed() = HookConfigSnapshot.boolean(BOLD_KEY, false) == true
    fun followsSystemFontXposed() = HookConfigSnapshot.boolean(FONT_KEY, false) == true
    fun enabledXposed() = HookConfigSnapshot.boolean(KEY, false) == true
}
