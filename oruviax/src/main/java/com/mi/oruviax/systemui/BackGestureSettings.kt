package com.mi.oruviax.systemui

import android.content.Context
import com.mi.oruviax.systemui.compat.HookConfigSnapshot

internal object BackGestureSettings {
    const val AOSP = "systemui_aosp_back_panel"
    const val STYLE = "systemui_back_gesture_style"
    const val HAPTICS = "systemui_back_gesture_haptics"
    const val RELEASE = "systemui_back_gesture_release_haptic"
    const val PREDICTIVE = "systemui_back_gesture_predictive_style"
    const val IN_APP_FIX = "systemui_back_gesture_in_app_progress_fix"
    const val AREA = "systemui_back_gesture_custom_area"
    const val LEFT_HEIGHT = "systemui_back_gesture_left_height"
    const val LEFT_POSITION = "systemui_back_gesture_left_position"
    const val RIGHT_HEIGHT = "systemui_back_gesture_right_height"
    const val RIGHT_POSITION = "systemui_back_gesture_right_position"
    val booleans = setOf(AOSP, RELEASE, AREA, IN_APP_FIX)
    val integers = mapOf(STYLE to 1, HAPTICS to -1, PREDICTIVE to 0,
        LEFT_HEIGHT to 100, LEFT_POSITION to 50, RIGHT_HEIGHT to 100, RIGHT_POSITION to 50)
    val keys = booleans + integers.keys
    val panelKeys = setOf(AOSP, STYLE)
    val feedbackKeys = panelKeys + HAPTICS

    data class State(val aosp: Boolean = false, val haptics: Int = -1,
        val release: Boolean = false, val predictive: Int = 0, val area: Boolean = false,
        val leftHeight: Int = 100, val leftPosition: Int = 50, val rightHeight: Int = 100, val rightPosition: Int = 50,
        val inAppFix: Boolean = false) {
        val selectedStyle: Int get() = if (aosp) 0 else 1
        val selectedHaptics: Int get() = if (haptics in 0..1) haptics else if (aosp) 0 else 1
        val hapticHooks: Boolean get() = selectedHaptics == 0
        val colorOsPanelHaptics: Boolean get() = aosp && selectedHaptics == 1
        val gestureHooks: Boolean get() = release || area
        val predictiveHooks: Boolean get() = predictive == 1
        val active: Boolean get() = aosp || hapticHooks || gestureHooks || predictiveHooks || inAppFix
    }

    fun xposed(): State = State(LspConfig.isAospBackPanelEnabledXposed(),
        HookConfigSnapshot.int(HAPTICS, -1) ?: -1,
        HookConfigSnapshot.boolean(RELEASE, false) == true, (HookConfigSnapshot.int(PREDICTIVE, 0) ?: 0).coerceIn(0, 1),
        HookConfigSnapshot.boolean(AREA, false) == true, HookConfigSnapshot.int(LEFT_HEIGHT, 100) ?: 100,
        HookConfigSnapshot.int(LEFT_POSITION, 50) ?: 50, HookConfigSnapshot.int(RIGHT_HEIGHT, 100) ?: 100,
        HookConfigSnapshot.int(RIGHT_POSITION, 50) ?: 50, HookConfigSnapshot.boolean(IN_APP_FIX, false) == true)

    fun usesAospHapticsXposed(): Boolean {
        val configured = HookConfigSnapshot.int(HAPTICS, -1) ?: -1
        return when (configured) {
            0 -> true
            1 -> false
            else -> LspConfig.isAospBackPanelEnabledXposed()
        }
    }

    fun usesPredictiveXposed(): Boolean = (HookConfigSnapshot.int(PREDICTIVE, 0) ?: 0).coerceIn(0, 1) == 1

}
