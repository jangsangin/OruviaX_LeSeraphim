package com.mi.oruviax.ui

import com.mi.oruviax.R
import com.mi.oruviax.ui.navigation.Page

/** A child points to the nearest control that can reveal it, without changing any preference. */
private class LauncherSection(
    private val targets: MutableList<SmartTarget>,
    private val page: Page,
    private val category: Int,
) {
    fun row(title: Int, aliases: String, summary: Int? = null, parent: Int? = null) {
        targets.add(SmartTarget(ONextBoxFeature.Desktop, title, page, category, summary, aliases, parent))
    }
}

internal val launcherSmartTargets: List<SmartTarget> = buildList {
    fun section(page: Page, title: Int, aliases: String, rows: LauncherSection.() -> Unit) {
        if (!page.available) return
        add(SmartTarget(ONextBoxFeature.Desktop, title, page, aliases = aliases))
        LauncherSection(this, page, title).rows()
    }

    section(Page.LauncherPages, R.string.desktop_category_pages,
        "桌面页面|主屏页面|桌面左右滑动|桌面左右两屏|home pages|launcher pages|left and right screens") {
        row(R.string.event_page_tool_title,
            "负一屏|负1屏|左一屏|最左屏|桌面右滑|桌面左侧页面|关闭负一屏|换掉负一屏|一加速览|切换到Shelf|Shelf|OnePlus Shelf|minus one|leftmost page|left screen|disable shelf|swipe right on home screen",
            R.string.event_page_tool_summary)
        row(R.string.launcher_rightmost_categories,
            "资源库|应用库|应用资源库|应用分类|桌面最后一页|最右屏|桌面左滑|苹果资源库|仿苹果应用库|最后一页自动分类|app library|iOS library|app categories|rightmost page|swipe past last page",
            R.string.launcher_rightmost_categories_summary)
    }

    section(Page.LauncherLayout, R.string.desktop_category_layout,
        "桌面布局|桌面排版|桌面设置|主屏布局|桌面小组件|home layout|home screen settings|launcher layout|widgets") {
        row(R.string.feature_launcher_layout_unlock_title,
            "解除布局限制|桌面解锁|锁定布局|桌面被锁定|图标拖不动|图标不能移动|无法编辑桌面|怎么解锁桌面|unlock home screen|unlock layout|locked layout|move icons|can't move icons|edit home screen",
            R.string.feature_launcher_layout_unlock_summary)
        row(R.string.launcher_custom_grid_title,
            "桌面网格|桌面行列|图标排列|主屏网格|桌面密度|桌面多放几个图标|一屏放更多应用|自定义行列数|5x6|5x7|6x7|6x8|6x10|launcher grid|home grid|icon grid|grid size|more icons per screen|change rows and columns")
        row(R.string.launcher_custom_grid_columns,
            "桌面列数|图标列数|一行几个图标|每排应用数量|横向格数|桌面五列|桌面六列|grid columns|home screen columns|icons per row|icons across|six columns",
            parent = R.string.launcher_custom_grid_title)
        row(R.string.launcher_custom_grid_rows,
            "桌面行数|图标行数|桌面放几排|竖向格数|桌面七行|桌面八行|桌面十行|grid rows|home screen rows|rows of icons|icons per column|rows per page",
            parent = R.string.launcher_custom_grid_title)
        row(R.string.feature_launcher_hide_widget_labels_title,
            "隐藏小组件名称|去掉小组件文字|小部件无字|桌面插件名字|隐藏卡片标题|小组件下面的字|桌面卡片不要文字|widget text|widget names|widget titles|remove widget labels|hide card names|nameless widgets",
            R.string.feature_launcher_hide_widget_labels_summary)
        row(R.string.feature_launcher_taskbar_search_box_title,
            "桌面搜索栏|底部搜索框|底栏搜索|桌面搜索框不见了|打开搜索条|关闭桌面搜索|国行搜索|中国版搜索栏|国际版搜索栏|谷歌搜索框|Google搜索栏|home search bar|dock search|taskbar search|global search bar|Google search widget|restore search box|disable launcher search",
            R.string.feature_launcher_taskbar_search_box_summary)
        row(R.string.launcher_search_width_china,
            "国行搜索栏长度|国内版搜索框宽度|中国版搜索条大小|桌面搜索框太长|china search width|resize Chinese search bar|CN search bar length",
            parent = R.string.feature_launcher_taskbar_search_box_title)
        row(R.string.launcher_search_width_google,
            "谷歌搜索栏长度|国际版搜索框宽度|Google搜索条大小|谷歌搜索框太长|google search width|resize Google search bar|global search bar length",
            parent = R.string.feature_launcher_taskbar_search_box_title)
        row(R.string.feature_launcher_search_compatibility_title,
            "平板搜索框|折叠屏搜索栏|横屏搜索框消失|转屏丢失搜索栏|内外屏切换搜索框没了|平板旋转后搜索条不见了|foldable search bar|tablet search bar|search bar missing after rotation|restore search on unfold",
            R.string.feature_launcher_search_compatibility_summary, R.string.feature_launcher_taskbar_search_box_title)
        row(R.string.page_indicator_tap_title,
            "桌面小圆点|点击桌面页码|分页点搜索|页面指示器改成谷歌|小布|小布助手|Breeno|谷歌搜索|Google搜索|点桌面下面的点打开搜索|tap page dots|page indicator action|home screen dots|tap to search|Google Search|Breeno shortcut",
            R.string.page_indicator_tap_summary)
        row(R.string.launcher_dock,
            "Dock|底部托盘|底栏背景|桌面底座|桌面底部背景|常驻栏|程序坞|显示Dock背景|苹果底栏|home dock|dock background|bottom bar background|app dock|iOS dock|show dock",
            R.string.launcher_dock_summary)
        row(R.string.launcher_dock_blur,
            "底栏模糊|底座毛玻璃|程序坞模糊|Dock毛玻璃|桌面底部磨砂|底部托盘虚化|blur dock|frosted dock|dock glass|blur bottom bar|dock background blur",
            R.string.launcher_dock_blur_summary, R.string.launcher_dock)
        row(R.string.launcher_dock_corners,
            "Dock形状|底栏圆角|程序坞圆角|底座圆角|Dock跟随图标|底栏跟随桌面图标圆角|rounded dock|dock shape|match icon corners|dock corner style|bottom bar corners",
            parent = R.string.launcher_dock)
        row(R.string.launcher_dock_custom_radius,
            "Dock圆角大小|自定义Dock圆角|底栏圆角半径|手动调节程序坞圆角|dock radius|custom dock corners|adjust dock corner radius|square dock",
            parent = R.string.launcher_dock_corners)
        row(R.string.launcher_force_blur_title,
            "桌面模糊|强制模糊|桌面毛玻璃|背景虚化|桌面高斯模糊|开启桌面模糊效果|桌面动效没有模糊|launcher blur|home screen blur|force blur|wallpaper blur|blur animation|gaussian blur")
    }

    section(Page.LauncherIcons, R.string.desktop_category_icons,
        "桌面图标|应用图标|桌面文件夹|图标设置|文件夹设置|launcher icons|app icons|folder settings|home screen folders") {
        row(R.string.custom_desktop_icon_size,
            "桌面图标大小|应用图标尺寸|图标缩放|放大图标|缩小图标|图标太大|桌面图标怎么变小|resize icons|app icon size|bigger icons|smaller icons|scale home screen icons",
            R.string.custom_desktop_icon_size_restart_summary)
        row(R.string.launcher_full_page_apps,
            "扩展应用图标|桌面大图标|拉伸图标|整页图标|full page app icons|stretch app icons",
            R.string.launcher_full_page_summary)
        row(R.string.custom_icon_size,
            "图标大小调节|图标大小百分比|图标缩放比例|图标尺寸微调|icon scale|icon size slider|icon size percentage",
            parent = R.string.custom_desktop_icon_size)
        row(R.string.launcher_disable_icon_menu_title,
            "图标长按菜单|二级选单|长按快捷菜单|去掉图标二级菜单|关闭长按子菜单|disable icon submenu|icon shortcuts menu|remove secondary menu|long press menu",
            R.string.launcher_disable_icon_menu_summary)
        row(R.string.launcher_widgets_menu_title,
            "长按图标添加小组件|小部件入口|长按应用找不到小组件|桌面插件菜单|原生小组件选择器|long press widgets|widget shortcuts|widget picker|show widgets on long press|add widget from icon",
            R.string.launcher_widgets_menu_summary)
        row(R.string.launcher_icon_label_spacing_title,
            "图标文字间隔|图标和名字的距离|图标下方文字|应用名离图标太远|图标与标题间距|icon text gap|icon label gap|app name spacing|distance between icon and label|label padding",
            R.string.launcher_icon_label_spacing_summary)
        row(R.string.launcher_icon_label_spacing_offset,
            "文字偏移|图标文字上下距离|名字上下偏移|图标标签位置|label offset|icon text offset|move app label|vertical label spacing",
            parent = R.string.launcher_icon_label_spacing_title)
        row(R.string.launcher_hide_shortcut_badge,
            "隐藏角标|快捷方式小图标|桌面快捷方式角标|快捷图标右下角|快捷方式去标|删除快捷方式上的应用图标|shortcut badge|shortcut overlay|hide shortcut icon badge|remove shortcut marker|pinned shortcut badge",
            R.string.launcher_hide_shortcut_badge_summary)
        row(R.string.launcher_hide_work_badge,
            "隐藏角标|公文包|小公文包|公文包角标|手提包图标|工作角标|工作资料图标|工作空间小标|工作配置文件标记|桌面图标那个小公文包|去掉图标右下角的小包|briefcase|briefcase icon|work badge|work profile|hide work profile badge|remove briefcase from app icon",
            R.string.launcher_hide_work_badge_summary)
        row(R.string.launcher_hide_clone_badge,
            "隐藏角标|分身角标|分身标志|双开图标|双开小标|去掉微信分身角标|分身应用右下角|clone badge|clone icon|dual app marker|hide dual app badge|remove app cloner badge|parallel apps badge",
            R.string.launcher_hide_clone_badge_summary)
        row(R.string.launcher_hide_update_dot,
            "更新小蓝点|安装圆点|新装应用小点|去掉更新标记|应用名称旁边的点|隐藏新应用提示|应用更新后有个小圆点|update dot|blue dot|new app indicator|installation dot|remove dots next to app names|hide updated app dots",
            R.string.launcher_hide_update_dot_summary)
        row(R.string.launcher_colorful_notification_dot,
            "通知角标颜色|彩色角标|数字角标取色|未读小红点|通知红点变色|消息角标跟随图标颜色|colored badges|adaptive notification dots|badge color|unread count color|match badge to icon|colorful notification badges",
            R.string.launcher_colorful_notification_dot_summary)
        row(R.string.launcher_notification_dot_shadow,
            "角标阴影|通知投影|消息红点阴影|未读圆点阴影|原生通知圆点|AOSP角标|badge shadow|notification badge shadow|dot drop shadow|AOSP notification dots",
            R.string.launcher_notification_dot_shadow_summary)
        row(R.string.launcher_full_page_folders,
            "扩展文件夹|桌面大文件夹|拉伸文件夹|整页文件夹|full page folders|stretch folders",
            R.string.launcher_full_page_summary)
        row(R.string.custom_folder_layout,
            "文件夹网格|文件夹排列|文件夹行列|文件夹一页放更多应用|文件夹展开几行几列|folder grid|folder layout|folder dimensions|more icons in folders|expanded folder grid",
            R.string.custom_folder_layout_restart_summary)
        row(R.string.custom_folder_columns,
            "文件夹列数|文件夹横向数量|文件夹一行几个图标|folder columns|icons per folder row|folder grid columns",
            parent = R.string.custom_folder_layout)
        row(R.string.custom_folder_rows,
            "文件夹行数|文件夹竖向数量|文件夹一页几排|folder rows|rows per folder|folder grid rows",
            parent = R.string.custom_folder_layout)
        row(R.string.launcher_folder_icon_size,
            "文件夹图标尺寸|文件夹内图标缩放|放大文件夹里的图标|文件夹里面图标太小|folder icon size|resize icons inside folder|folder icon scale|larger icons in folders")
        row(R.string.launcher_folder_return_home,
            "退出应用关闭文件夹|从文件夹打开应用|退出后不回文件夹|返回桌面自动关闭文件夹|上滑回桌面别停在文件夹|close folder on exit|return home from folder|auto close folders|don't reopen folder")
        row(R.string.launcher_hide_folder_background,
            "透明文件夹|文件夹无底色|去掉文件夹底板|文件夹背景透明|隐藏文件夹底色|transparent folders|remove folder background|clear folder backdrop|no folder background")
        row(R.string.launcher_hide_folder_indicator,
            "文件夹小圆点|文件夹页码|文件夹底部小点|隐藏文件夹分页点|去掉文件夹下面的点|folder page dots|hide folder dots|remove folder page indicator|folder pagination")
        row(R.string.launcher_block_folder_indicator_touch,
            "文件夹指示器误触|文件夹底部点不了|禁用分页点点击|关闭文件夹指示器触摸|ignore folder dot taps|disable folder indicator touch|folder touch area|folder indicator misclick",
            R.string.launcher_block_folder_indicator_touch_summary, R.string.launcher_hide_folder_indicator)
        row(R.string.launcher_unlimited_folder_input,
            "文件夹名字太长|文件夹字数限制|文件夹超长名称|文件夹重命名限制|文件夹名字打不下|long folder names|folder name character limit|unlimited folder name|rename folder length",
            R.string.launcher_unlimited_folder_input_summary)
        row(R.string.launcher_folder_dissolve,
            "文件夹解散|文件夹消失动画|文件夹散开动画|文件夹拆分动画|桌面文件夹散开没动画|拖出最后一个图标没有动画|解散文件夹动画没了|folder dissolve|folder breakup animation|missing folder animation|folder removal animation|fix folder dissolution")
    }

    section(Page.LauncherRecents, R.string.feature_group_recent_tasks,
        "多任务|后台|后台管理|最近应用|后台卡片|任务切换器|多任务界面|recents|recent apps|multitasking|app switcher|task view|overview screen") {
        row(R.string.launcher_swipe_top_title,
            "上滑手势|移除分屏入口|关闭上滑分屏|顶部手势区域|上滑小窗|上滑到顶部别分屏|扩大浮窗触发区|swipe up|swipe to float|hide split screen shortcut|disable swipe up split screen|top gesture area",
            R.string.launcher_swipe_top_summary)
        row(R.string.launcher_float_trigger_width,
            "小窗触发宽度|浮窗热区|上滑小窗范围|调整浮窗手势区域|小窗太难触发|floating window area|mini window trigger|swipe up hot zone|floating gesture width",
            parent = R.string.launcher_swipe_top_title)
        row(R.string.launcher_recent_memory,
            "显示运存|剩余内存|后台可用内存|多任务显示内存|后台运存信息|查看剩余运行内存|RAM|free RAM|available memory|show RAM in recents|memory usage|recents RAM indicator")
        row(R.string.launcher_disable_previous_task_auto_focus,
            "后台焦点|取消自动切换|上个应用|多任务停留当前卡片|最近任务不要跳到上一个应用|后台默认选中当前应用|disable auto focus|previous app|stay on current task|stop switching to previous app|keep current card centered")
        row(R.string.launcher_recent_icon_app_details,
            "长按后台图标|多任务应用信息|最近任务应用详情|长按图标进入应用管理|后台打开应用设置|app info|long press recent icon|open app details in recents|app settings shortcut")
        row(R.string.launcher_old_clear_button,
            "恢复清理按钮|经典清除键|旧版一键清理|老版清后台按钮|多任务清除按钮旧样式|classic clear all|old clear button|restore clear all button|legacy close all")
        row(R.string.launcher_hide_clear_button,
            "隐藏清理按钮|隐藏清除键|移除一键清理|去掉清后台按钮|多任务不显示全部清除|hide clear all|remove clear button|hide close all button|disable clear all button")
        row(R.string.feature_recent_task_radius_title,
            "多任务圆角|后台卡片圆角|任务卡片边角|修改最近应用卡片形状|后台卡片直角|recents corners|rounded task cards|recent apps radius|app switcher corners|square recent cards")
        row(R.string.feature_recent_task_radius_label,
            "后台圆角大小|任务卡片圆角半径|最近任务圆角数值|recent card radius|adjust task corner radius|recents corner size",
            parent = R.string.feature_recent_task_radius_title)
    }
    add(SmartTarget(
        ONextBoxFeature.Desktop, R.string.hide_recent_apps_title, Page.LauncherHiddenApps,
        group = R.string.feature_group_recent_tasks, summary = R.string.hide_recent_apps_summary,
        aliases = "隐藏后台应用|多任务隐藏|隐藏最近应用|后台不显示某个应用|隐藏后台卡片|按包名隐藏最近任务|不在最近任务里显示|hide from recents|exclude from recent apps|hide recent cards|hide apps in app switcher|recent apps blacklist",
    ))

    section(Page.LauncherMotion, R.string.launcher_ios_motion_title,
        "iOS|iOS27|仿苹果动画|苹果动效|桌面动画|应用开合动画|启动退出动效|iPhone动画|iOS animations|iPhone transitions|app animations|launcher animations|open and close animations") {
        row(R.string.launcher_ios_motion_enable,
            "开启iOS动画|打开应用动画|应用启动动画|退出应用动画|从图标展开|收回图标|开启苹果转场|应用开关动效|enable iOS animations|launch animation|app opening effect|minimize into icon|expand from app icon",
            R.string.launcher_ios_motion_summary)
        row(R.string.launcher_ios_genie,
            "神灯|神灯动画|窗口变形|窗口扭曲|图标形变|跟手形变|应用收缩到图标|窗口吸入图标|genie|genie effect|window morph|icon morphing|bend toward icon|window distortion",
            R.string.launcher_ios_genie_summary)
        row(R.string.launcher_ios_opening_apps,
            "启动形变|展开时扭曲|打开应用变形|开启启动神灯|打开应用时弯曲|opening morph|bend on open|launch distortion|genie on launch",
            parent = R.string.launcher_ios_genie)
        row(R.string.launcher_ios_closing_apps,
            "退出形变|收起时扭曲|关闭应用变形|退出神灯动画|回桌面时弯曲|closing morph|bend on close|exit distortion|genie on exit",
            parent = R.string.launcher_ios_genie)
        row(R.string.launcher_ios_bend,
            "形变程度|窗口弯曲程度|扭曲幅度|神灯强度|动画弧度|调节窗口变形力度|bend strength|morph intensity|genie strength|distortion amount|window curvature",
            parent = R.string.launcher_ios_closing_apps)
        row(R.string.launcher_ios_droplet_corners,
            "水滴圆角|转场圆角|动画圆角|应用打开时圆角变化|窗口圆角跟随动画|droplet corners|animated window radius|transition corners|smooth corner animation",
            R.string.launcher_ios_droplet_corners_summary, R.string.launcher_ios_motion_enable)
        row(R.string.launcher_ios_widgets,
            "小组件转场|小组件形变|桌面小组件动画|卡片转场|小部件变形|桌面插件神灯|widget transition|widget morph|bend widgets|home widget animation",
            R.string.launcher_ios_widgets_summary, R.string.launcher_ios_motion_enable)
        row(R.string.launcher_ios_static_wallpaper,
            "壁纸静止|禁止壁纸缩放|壁纸不放大|桌面壁纸不动|关闭壁纸缩放动画|静态壁纸转场|static wallpaper|disable wallpaper zoom|keep wallpaper still|no wallpaper scale",
            R.string.launcher_ios_static_wallpaper_summary, R.string.launcher_ios_motion_enable)
        row(R.string.launcher_ios_open_speed,
            "打开应用速度|启动动画速度|展开速度|开启动画太慢|加快打开应用动画|open speed|launch animation speed|faster app opening|slow down launch animation")
        row(R.string.launcher_ios_close_speed,
            "退出应用速度|关闭动画速度|收回速度|返回桌面太慢|加快退出动画|close speed|exit animation speed|return home speed|faster closing animation")
        row(R.string.launcher_ios_bounce,
            "回桌面弹跳|返回桌面回弹|图标弹一下|退出应用弹簧动画|上滑回弹|窗口回弹|home bounce|spring animation|icon bounce|bounce on exit|spring back to icon",
            R.string.launcher_ios_bounce_summary)
        row(R.string.launcher_ios_bounce_strength,
            "回弹强度|弹簧力度|桌面弹性|图标弹跳幅度|动画太弹|bounce strength|spring stiffness|bounce amount|spring force|reduce bounce",
            parent = R.string.launcher_ios_bounce)
        row(R.string.launcher_ios_slow_motion,
            "动画倍率|动效时长|动画速度|过渡动画缩放|转场倍速|慢动作|加速桌面动画|整体动画太快|animation scale|animation duration|transition speed|slow motion|playback speed|speed up animations")
    }
}

// Group headings and dropdown choices lead to a real page or control in every locale.
internal val launcherAlternateTitles = mapOf(
    R.string.event_page_tool_title to listOf(R.string.feature_group_minus_one, R.string.event_shelf_option,
        R.string.event_disable_option, R.string.event_default_option),
    R.string.launcher_rightmost_categories to listOf(R.string.launcher_group_pages),
    R.string.desktop_category_layout to listOf(R.string.feature_group_layout),
    R.string.feature_launcher_hide_widget_labels_title to listOf(R.string.launcher_group_widgets),
    R.string.feature_launcher_taskbar_search_box_title to listOf(R.string.desktop_category_search,
        R.string.feature_launcher_search_bar_mode_china, R.string.feature_launcher_search_bar_mode_international,
        R.string.feature_launcher_search_bar_mode_off),
    R.string.page_indicator_tap_title to listOf(R.string.launcher_group_page_indicator,
        R.string.page_indicator_tap_breeno, R.string.page_indicator_tap_google_search),
    R.string.launcher_dock to listOf(R.string.launcher_group_dock),
    R.string.launcher_dock_corners to listOf(R.string.custom_system_default, R.string.launcher_dock_follow_icon_radius),
    R.string.launcher_force_blur_title to listOf(R.string.launcher_group_effects),
    R.string.desktop_category_icons to listOf(R.string.launcher_icon_interaction_group, R.string.launcher_group_badges,
        R.string.launcher_group_folder),
    R.string.feature_group_recent_tasks to listOf(R.string.launcher_group_recent_interaction),
    R.string.hide_recent_apps_title to listOf(R.string.launcher_group_app_management),
    R.string.launcher_swipe_top_title to listOf(R.string.launcher_swipe_gesture_group),
    R.string.launcher_ios_genie to listOf(R.string.launcher_ios_shape_group),
    R.string.launcher_ios_motion_title to listOf(R.string.launcher_ios_motion_apps),
    R.string.launcher_ios_slow_motion to listOf(R.string.launcher_ios_timing_group),
).filterKeys { title -> launcherSmartTargets.any { it.title == title } }
