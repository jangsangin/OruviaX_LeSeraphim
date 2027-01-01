package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object SideVolumePercentageVisibility {
    // Check current width as well: native flags can change at different animation callbacks.
    fun shouldDraw(enabled: Boolean, thickType: Int, hasEnlarge: Boolean, widthRatio: Float = 1f) =
        enabled && thickType == 0 && !hasEnlarge && (!widthRatio.isFinite() || widthRatio >= 0.99f)
}

/** Independent values for the volume-key popup; shares percentage attribute rules with QS. */
internal object SideVolumePercentageSettings {
    const val ENABLED = "systemui_side_volume_percentage_enabled"
    const val SIZE = "systemui_side_volume_percentage_size_sp"
    const val COLOR = "systemui_side_volume_percentage_color"
    const val OFFSET = "systemui_side_volume_percentage_offset_percent"
    val keys = setOf(ENABLED, SIZE, COLOR, OFFSET)

    fun enabledXposed() = HookConfigSnapshot.boolean(ENABLED, false) == true

    fun stateXposed() = QsSliderPercentageSettings.State(
        enabledXposed(),
        QsSliderPercentageRules.size(HookConfigSnapshot.int(SIZE, QsSliderPercentageRules.DEFAULT_SIZE_SP)
            ?: QsSliderPercentageRules.DEFAULT_SIZE_SP),
        HookConfigSnapshot.long(COLOR),
        QsSliderPercentageRules.offset(HookConfigSnapshot.int(OFFSET, QsSliderPercentageRules.DEFAULT_OFFSET)
            ?: QsSliderPercentageRules.DEFAULT_OFFSET))

    fun configurationTokenXposed(): Int? = stateXposed().takeIf { it.enabled }?.hashCode()
}
