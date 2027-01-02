package com.mi.oruviax.ui.systemui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import com.mi.oruviax.R
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.systemui.BackGestureSettings
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SYSTEM_DEFAULT = -1
private const val HANDLE_LENGTH = "navigation_handle_length_dp"
private const val HANDLE_THICKNESS = "navigation_handle_thickness"
private const val HANDLE_BOTTOM = "navigation_handle_bottom_margin"
private const val HANDLE_RADIUS = "navigation_handle_corner_radius"
private const val HANDLE_OPACITY = "navigation_handle_opacity"
private const val BACK_STYLE = "systemui_back_gesture_style"

internal fun UiCatalog.gesturePages() {
    val framework = setOf(Hosts.System)
    val uiAndFramework = setOf(Hosts.Ui, Hosts.System)
    page("SmallWindow", R.string.su_small_window_title, R.string.su_small_window_entry_summary) {
        group(R.string.su_small_window_group_behavior)
        toggle("small_window_hide_recents", R.string.su_small_window_hide_recents,
            R.string.su_small_window_hide_recents_summary, needs = framework)
        toggle("small_window_mute_stashed", R.string.su_small_window_mute_stashed,
            R.string.su_small_window_mute_stashed_summary, needs = framework)

        group(R.string.su_small_window_group_performance)
        toggle("small_window_unlimited_count", R.string.su_small_window_unlimited_count,
            R.string.su_small_window_unlimited_count_summary, needs = framework)
        toggle("small_window_unlimited_frame_rate", R.string.su_small_window_unlimited_frame_rate,
            R.string.su_small_window_unlimited_frame_rate_summary, needs = framework)
        toggle("small_window_keep_running", R.string.su_small_window_keep_running,
            R.string.su_small_window_keep_running_summary, needs = framework)

        // Zoom draws the edge handle in SystemUI, Flexible draws it in system_server.
        group(R.string.su_small_window_group_edge)
        toggle("small_window_white_bar", R.string.su_small_window_white_bar,
            R.string.su_small_window_white_bar_summary, needs = uiAndFramework)
        toggle("small_window_safe_edge_inset", R.string.su_small_window_safe_inset,
            R.string.su_small_window_safe_inset_summary, needs = uiAndFramework)

        group(R.string.su_small_window_group_layout)
        toggle("small_window_landscape_ratio", R.string.su_small_window_landscape_ratio,
            R.string.su_small_window_landscape_ratio_summary, needs = framework)
        toggle("small_window_larger_size", R.string.su_small_window_larger_size,
            R.string.su_small_window_larger_size_summary, needs = framework)
        toggle("small_window_compact_caption", R.string.su_small_window_compact_caption,
            R.string.su_small_window_compact_caption_summary, needs = framework)
    }

    page("LockScreen", R.string.su_keyguard_page_title, R.string.su_keyguard_page_entry_summary) {
        group(R.string.su_keyguard_display_group)
        toggle("keyguard_face_auth_capsule", R.string.su_keyguard_face_capsule_title,
            R.string.su_keyguard_face_capsule_summary)
        toggle("keyguard_gesture_handle", R.string.su_keyguard_gesture_handle_title)

        group(R.string.su_keyguard_fingerprint_group)
        toggle("keyguard_face_tap_unlock", R.string.su_keyguard_face_tap_title,
            R.string.su_keyguard_face_tap_summary)
        whenVisible(checked("keyguard_face_tap_unlock")) {
            toggle("keyguard_face_tap_animation", R.string.su_keyguard_face_tap_animation_title,
                R.string.su_keyguard_face_tap_animation_summary)
        }

        group(R.string.su_keyguard_password_group)
        toggle("keyguard_shuffle_pin_keys", R.string.su_keyguard_shuffle_pin_title,
            R.string.su_keyguard_shuffle_pin_summary)
        toggle("keyguard_swipe_pin_input", R.string.su_keyguard_swipe_pin_title,
            R.string.su_keyguard_swipe_pin_summary)
        toggle("keyguard_block_password_highlight", R.string.su_keyguard_block_password_highlight_title,
            R.string.su_keyguard_block_password_highlight_summary)
        toggle("keyguard_hide_password_emergency", R.string.su_keyguard_hide_emergency_title,
            R.string.su_keyguard_hide_emergency_summary)
        whenVisible(checked("keyguard_hide_password_emergency")) {
            toggle("keyguard_emergency_keep_touch", R.string.su_emergency_keep_touch,
                R.string.su_emergency_keep_touch_summary, default = true)
        }
    }

    page("NavigationBar", R.string.su_feature_group_navigation_bar,
        R.string.su_feature_system_ui_navigation_bar_entry_summary) {
        group()
        toggle("systemui_hide_rotation_suggestion", R.string.su_rotation_suggestion_hide_title,
            R.string.su_rotation_suggestion_hide_summary)
        toggle("navigation_handle_custom_length", R.string.su_feature_navigation_handle_length_title)
        whenVisible(checked("navigation_handle_custom_length")) {
            slider(HANDLE_LENGTH, R.string.su_feature_navigation_handle_length_label,
                40, 200, SYSTEM_DEFAULT, "dp", defaultLabel = R.string.su_custom_system_default)
            slider(HANDLE_THICKNESS, R.string.su_nav_geometry_thickness,
                1, 12, SYSTEM_DEFAULT, "dp", defaultLabel = R.string.su_custom_system_default)
            slider(HANDLE_BOTTOM, R.string.su_nav_geometry_bottom,
                0, 16, SYSTEM_DEFAULT, "dp", defaultLabel = R.string.su_custom_system_default)
            slider(HANDLE_RADIUS, R.string.su_nav_geometry_radius,
                0, 12, SYSTEM_DEFAULT, "dp", defaultLabel = R.string.su_custom_system_default)
            slider(HANDLE_OPACITY, R.string.su_feature_navigation_handle_opacity_label,
                0, 100, SYSTEM_DEFAULT, "%", defaultLabel = R.string.su_custom_system_default)
        }
        toggle("immersive_navigation", R.string.su_feature_immersive_navigation_title,
            R.string.su_feature_immersive_navigation_summary, needs = uiAndFramework)
        toggle("navigation_handle_auto_hide", R.string.su_feature_navigation_handle_auto_hide_title,
            R.string.su_feature_navigation_handle_auto_hide_summary,
            needs = if (checked("immersive_navigation")) uiAndFramework else setOf(Hosts.Ui))
    }

    page("BackGesture", R.string.su_back_gesture_title, R.string.su_back_gesture_summary) {
        val styles = listOf(0 to R.string.su_aosp, 1 to R.string.su_coloros)
        // Older profiles used a boolean, then stored 2 for another ColorOS variant.
        val style = when (number(BACK_STYLE, -1)) {
            0 -> 0
            1, 2 -> 1
            else -> if (checked("systemui_aosp_back_panel")) 0 else 1
        }
        group(R.string.su_back_gesture_indicator_group)
        choice(BACK_STYLE, R.string.su_back_gesture_style, styles, default = style)
        group(R.string.su_back_gesture_feedback_group)
        choice("systemui_back_gesture_haptics", R.string.su_back_gesture_haptics, styles, default = style)
        toggle("systemui_back_gesture_release_haptic", R.string.su_back_gesture_release,
            R.string.su_back_gesture_release_summary)
        group(R.string.su_back_gesture_animation_group)
        choice("systemui_back_gesture_predictive_style", R.string.su_back_gesture_predictive_style,
            listOf(0 to R.string.su_coloros, 1 to R.string.su_aosp), needs = setOf(Hosts.Ui, LAUNCHER_PACKAGE))
        toggle(BackGestureSettings.IN_APP_FIX, R.string.su_back_gesture_in_app_fix,
            R.string.su_back_gesture_in_app_fix_summary)
        group(R.string.su_back_gesture_area_group)
        link("BackGestureArea", R.string.su_back_gesture_area, R.string.su_back_gesture_area_summary)
    }
    page("BackGestureArea", R.string.su_back_gesture_area, R.string.su_back_gesture_area_summary,
        parent = "BackGesture") {
        group()
        toggle("systemui_back_gesture_custom_area", R.string.su_back_gesture_area_custom,
            R.string.su_back_gesture_area_custom_summary)
        dependentGroups(checked("systemui_back_gesture_custom_area")) {
            group(R.string.su_back_gesture_left)
            slider("systemui_back_gesture_left_height", R.string.su_back_gesture_area_height, 0, 100, 100, "%")
            slider("systemui_back_gesture_left_position", R.string.su_back_gesture_area_position, 0, 100, 50, "%")
            group(R.string.su_back_gesture_right)
            slider("systemui_back_gesture_right_height", R.string.su_back_gesture_area_height, 0, 100, 100, "%")
            slider("systemui_back_gesture_right_position", R.string.su_back_gesture_area_position, 0, 100, 50, "%")
        }
    }
}

/** Keep the stored value at -1 so rotation and ROM changes can supply new defaults. */
@SuppressLint("DiscouragedApi")
internal suspend fun navigationHandleDefaults(context: Context): Map<String, Int> = withContext(Dispatchers.IO) {
    val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val resources = runCatching { context.packageManager.getResourcesForApplication(Hosts.Ui) }.getOrNull()
    fun dp(name: String, owner: String = Hosts.Ui): Int? {
        val res = resources ?: return null
        return runCatching {
            val id = res.getIdentifier(name, "dimen", owner)
            if (id == 0 || res.displayMetrics.density <= 0f) return null
            (res.getDimension(id) / res.displayMetrics.density).takeIf { it.isFinite() && it >= 0f }?.roundToInt()
        }.getOrNull()
    }
    val width = if (landscape) "navigation_gesture_view_landscape_width" else "navigation_gesture_view_width"
    buildMap {
        put(HANDLE_LENGTH, dp(width, "oplus")?.takeIf { it > 0 }
            ?: dp("navigation_home_handle_width")?.takeIf { it > 0 } ?: 92)
        put(HANDLE_OPACITY, 100)
        dp("navigation_handle_height")?.let { put(HANDLE_THICKNESS, it) }
        dp("navigation_handle_bottom")?.let { put(HANDLE_BOTTOM, it) }
        dp("navigation_handle_radius")?.let { put(HANDLE_RADIUS, it) }
    }
}
