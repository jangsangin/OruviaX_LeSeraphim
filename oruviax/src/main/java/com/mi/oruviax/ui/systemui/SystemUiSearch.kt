package com.mi.oruviax.ui.systemui

import android.content.res.Resources
import android.os.Build
import com.mi.oruviax.R
import com.mi.oruviax.systemui.BackGestureSettings
import com.mi.oruviax.systemui.MonetSettings
import com.mi.oruviax.ui.ONextBoxFeature
import com.mi.oruviax.ui.SmartTarget
import com.mi.oruviax.ui.navigation.Page

// A single string resource can label several sizes, or both edges of the screen.
// Reserve negative anchors for these rows, leaving ordinary resource IDs intact.
internal val UiItem.searchAnchor: Int
    get() = if (titleArg != null || key.startsWith("systemui_back_gesture_right_")) {
        key.hashCode() or Int.MIN_VALUE
    } else title

internal object SystemUiSearch {
    private val targets = buildList<SmartTarget> {
        for (section in UiCatalog.sections.values) {
            if (section.id == ROOT) continue
            val page = Page.valueOf("Su" + section.id)
            val owner = UiCatalog.sections.getValue(section.parent)
            val link = owner.allItems.firstOrNull { it.kind == UiKind.Link && it.key == section.id }
            val title = link?.title ?: section.title
            val rows = section.allItems.filter {
                it.kind != UiKind.Link && it.kind != UiKind.Reset && it.supportsSdk(Build.VERSION.SDK_INT)
            }
            // A page with a namesake switch has one result, focused on that switch.
            if (rows.none { it.title == title }) {
                add(SmartTarget(
                    ONextBoxFeature.SystemUi, title, page,
                    group = owner.title.takeUnless { section.parent == ROOT },
                    summary = section.summary.takeIf { it != 0 }, aliases = aliases(section.id),
                ))
            }
            for (item in rows) {
                val group = when (section.id) {
                    "PercentageSettings" -> R.string.su_qs_slider_percentage_title
                    "SideVolumePercentageSettings" -> R.string.su_side_volume_percentage_title
                    "BackGestureArea" -> when {
                        item.key.startsWith("systemui_back_gesture_left_") -> R.string.su_back_gesture_left
                        item.key.startsWith("systemui_back_gesture_right_") -> R.string.su_back_gesture_right
                        else -> section.title
                    }
                    else -> section.title
                }
                add(SmartTarget(
                    ONextBoxFeature.SystemUi, item.title, page,
                    group = if (group == item.title) owner.title else group,
                    summary = item.summary.takeIf { it != 0 },
                    aliases = aliases(item.key),
                    parent = item.parentTitle,
                    titleArg = item.titleArg,
                    anchor = item.searchAnchor,
                    optionLabels = item.entries.map { it.second } + item.choices.map { it.second },
                ))
            }
        }
    }

    // The existing title lookup has one destination per static string. Keep the
    // remaining rows in the full index with their own page, size and focus anchor.
    val primary = targets.filter { it.titleArg == null }.distinctBy { it.title }
    val variants = targets - primary.toSet()

    fun literal(resources: Resources, query: String): SmartTarget? {
        if (query.isBlank()) return null
        if (resources.getString(ONextBoxFeature.SystemUi.title).equals(query, ignoreCase = true)) return null
        var partial: SmartTarget? = null
        for (target in targets) {
            val label = target.label(resources)
            if (label.equals(query, ignoreCase = true)) return target
            if (partial == null && label.contains(query, ignoreCase = true)) partial = target
        }
        return partial
    }
}

private fun aliases(key: String): String {
    val terms = when (key) {
        "SmallWindow" -> "浮窗|小窗|迷你窗|floating window|freeform"
        "LockScreen" -> "锁定屏幕|锁屏界面|keyguard|lock screen"
        "NavigationBar" -> "底部横条|手势条|小白条|navigation bar|gesture bar"
        "BackGesture" -> "侧滑返回|返回手势|back swipe|back gesture"
        "BackGestureArea" -> "侧滑范围|返回热区|back gesture area"
        "StatusBar" -> "顶栏|状态条|状态列|status bar"
        "StatusBarLayout" -> "状态栏布局|状态栏排列|status bar layout"
        "StatusBarNetwork" -> "状态栏信号|蜂窝信号|信号图标|network icons"
        "StatusBarSpeed" -> "实时网速|流量速度|网速显示|network speed|traffic speed"
        "StatusBarBattery" -> "电池图标|状态栏电量|battery icon"
        "StatusBarInteraction" -> "状态栏手势|顶栏操作|status bar gestures"
        "IconOrder" -> "状态栏图标位置|调整图标顺序|status icon order"
        "Clock" -> "状态栏时间|状态栏时钟|status bar clock"
        "FluidCloud" -> "流体云|灵动岛|实况窗|live alerts|dynamic island|fluid cloud"
        "NotificationCenter" -> "通知栏|通知抽屉|通知中心|notification shade"
        "NotificationRemoval" -> "清理常驻通知|移除通知|persistent notifications"
        "ControlCenter" -> "快捷开关|下拉面板|控制中心|quick settings|control centre"
        "CornerSettings" -> "磁贴圆角|控制中心圆角大小|tile corner radius"
        "PercentageSettings" -> "亮度条百分比设置|brightness percentage settings"
        "Volume" -> "音量面板|音量条|volume panel"
        "SideVolumePercentageSettings" -> "侧边音量百分比设置|volume percentage settings"
        "DynamicColor" -> "动态配色|壁纸取色|莫奈|monet|material you"
        MonetSettings.SPEC -> "莫奈取色规范|颜色规范|monet spec|spec 2026"
        MonetSettings.PALETTE -> "莫奈调色盘|动态取色修复|monet palette|Tonal Spot|TonalSpot|FruitSalad|Monochrome"
        MonetSettings.CUSTOM_SEED -> "自定义系统取色|壁纸取色|莫奈颜色|monet seed|custom system color"
        MonetSettings.SEED -> "莫奈种子色|预设颜色|自选颜色|seed color|hex|RGB"
        "Native" -> "类原生|原生风格|AOSP|stock android"
        "small_window_mute_stashed" -> "小窗静音|挂起静音|mute floating window"
        "small_window_unlimited_count" -> "多开小窗|小窗数量|multiple floating windows"
        "keyguard_shuffle_pin_keys" -> "随机数字键盘|乱序键盘|random pin keypad"
        "keyguard_swipe_pin_input" -> "滑动输密码|滑动输入|swipe pin"
        "systemui_hide_rotation_suggestion" -> "关闭旋转提示|屏幕旋转按钮|rotation suggestion"
        "navigation_handle_custom_length" -> "自定义小白条|横条宽度|gesture handle length"
        "navigation_handle_auto_hide" -> "隐藏小白条|自动隐藏手势条|auto hide gesture bar"
        "systemui_back_gesture_haptics" -> "返回振动|返回震动|back haptics"
        "systemui_back_gesture_predictive_style" -> "预测性返回|返回动画|predictive back"
        BackGestureSettings.IN_APP_FIX -> "应用内预测性返回|返回不跟手|返回预览|Navigation 3|Nav3|in-app predictive back"
        "systemui_back_gesture_left_height" -> "左侧返回区域高度|left back gesture height"
        "systemui_back_gesture_left_position" -> "左侧返回位置|left back gesture position"
        "systemui_back_gesture_right_height" -> "右侧返回区域高度|right back gesture height"
        "systemui_back_gesture_right_position" -> "右侧返回位置|right back gesture position"
        "statusbar_custom_order_enabled" -> "状态栏图标排序|信号位置|reorder status icons"
        "statusbar_custom_sim_order_enabled" -> "双卡顺序|调换卡槽|sim order"
        "statusbar_mirror_layout" -> "时间靠右|信号靠左|状态栏反转|mirror status bar"
        "statusbar_adjust_sides" -> "状态栏偏移|状态栏边距|状态栏缩放|status bar padding"
        "systemui_custom_carrier_name_enabled" -> "运营商改名|自定义运营商|carrier name"
        "systemui_large_network_type" -> "大号5G|大号4G|放大信号图标|large 5g icon"
        "systemui_large_network_type_artwork_lte" -> "4G变LTE|LTE图标|4g to lte"
        "systemui_only_data_sim_signal" -> "隐藏副卡信号|仅数据卡|data sim only"
        "systemui_hide_mobile_roaming_indicator" -> "隐藏漫游R标|漫游图标|roaming icon"
        "systemui_hide_network_activity_indicator" -> "隐藏上下箭头|网速箭头|流量箭头|network arrows"
        "systemui_hide_disconnected_bluetooth" -> "未连接隐藏蓝牙|蓝牙图标|hide bluetooth icon"
        "systemui_network_speed_hide_low_speed" -> "低速隐藏网速|hide idle traffic"
        "systemui_network_speed_refresh_second" -> "网速刷新频率|speed refresh rate"
        "statusbar_power_enabled" -> "实时功耗|电池功率|充电功率|实时瓦数|power monitor|watt meter"
        "statusbar_power_show_temperature" -> "显示电池温度|电池温度|battery temperature"
        "systemui_double_tap_scroll_to_top" -> "双击回顶|双击状态栏|double tap to top"
        "systemui_status_bar_keep_in_recents" -> "多任务状态栏|recents status bar"
        "systemui_permanent_clock_seconds" -> "时间显示秒|秒钟常驻|永久显示秒数|clock seconds|show seconds"
        "systemui_clock_lock_seconds" -> "锁定秒数|强制显示秒|lock seconds"
        "systemui_clock_period_enabled" -> "早晚时间|上午下午|AM PM"
        "systemui_clock_tabular_digits" -> "时间等宽|时钟跳动|tabular figures"
        "systemui_fluid_cloud_unified_material" -> "流体云模糊|流体云背景|live alerts blur"
        "systemui_fluid_cloud_media_blacklist_enabled" -> "屏蔽音乐流体云|流体云黑名单|media blacklist"
        CLOUD_BROWSER -> "流体云默认浏览器|识屏浏览器|default browser"
        "fluid_cloud_keep_in_recents" -> "多任务保留流体云|live alerts in recents"
        "shade_custom_notification_corners" -> "通知圆角|通知卡片圆角|notification corners"
        "systemui_hide_notification_clear" -> "隐藏清除按钮|隐藏垃圾桶|hide clear all"
        "systemui_qs_tile_corner_enabled" -> "快捷磁贴圆角|控制中心圆角|qs corners"
        "systemui_qs_slider_percentage_enabled" -> "亮度百分比|亮度条数字|brightness percentage"
        "systemui_qs_slider_percentage_size_sp" -> "亮度条百分比大小|brightness percentage size"
        "systemui_qs_slider_percentage_color" -> "亮度条百分比颜色|brightness percentage color"
        "systemui_qs_slider_percentage_offset_percent" -> "亮度条百分比偏移|brightness percentage offset"
        "audio_custom_volume_steps" -> "音量级数|音量档位|音量步长|volume steps"
        "systemui_side_volume_percentage_enabled" -> "音量百分比|音量数字|volume percentage"
        "systemui_side_volume_percentage_size_sp" -> "侧边音量百分比大小|volume percentage size"
        "systemui_side_volume_percentage_color" -> "侧边音量百分比颜色|volume percentage color"
        "systemui_side_volume_percentage_offset_percent" -> "侧边音量百分比偏移|volume percentage offset"
        "systemui_native_power_menu" -> "原生关机菜单|电源菜单|power menu"
        "systemui_aosp_volume" -> "原生音量条|原生音量面板|aosp volume panel"
        "systemui_c16_stacked_signal" -> "双卡信号合并|堆叠信号|stacked sim signal"
        "systemui_force_native_clipboard_overlay" -> "原生剪切板|剪贴板浮窗|clipboard overlay"
        else -> ""
    }
    val words = key.removePrefix("systemui_").replace('_', ' ')
    return if (terms.isEmpty()) words else "$terms|$words"
}
