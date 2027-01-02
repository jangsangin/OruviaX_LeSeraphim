package com.mi.oruviax.ui

import com.mi.oruviax.scopes.Option
import com.mi.oruviax.ui.navigation.Page

// Supplement the localized labels. Scope names qualify a query, while option terms identify its target.
internal val scopeSearchTerms: Map<ONextBoxFeature, String> = mapOf(
    ONextBoxFeature.Browser to "系统浏览器|手机浏览器|OPPO浏览器|browser|heytap browser",
    ONextBoxFeature.Wallet to "OPPO钱包|卡包|刷卡|钱包卡片|wallet|finshell|card holder",
    ONextBoxFeature.Keyboard to "小布键盘|系统输入法|键盘|IME|keyboard|input method",
    ONextBoxFeature.SystemUi to
        "系统界面|系统用户界面|系统UI|SystemUI|system ui|system interface|システム UI|시스템 UI|시스템UI|상태 표시줄|제어 센터|control center|системный интерфейс|giao diện hệ thống",
    ONextBoxFeature.Settings to "系统设置|设置首页|ColorOS 设置|시스템 설정|설정 앱|system settings|realme settings",
    ONextBoxFeature.SecurityPermission to "权限管理|权限请求|应用权限|权限弹窗|permission manager|permissions",
    ONextBoxFeature.GameAssistant to "游戏空间|游戏工具箱|游戏侧边栏|game assistant|game space|games",
    ONextBoxFeature.Wallpapers to "个性化|桌面壁纸|动态壁纸|personalization|wallpapers",
    ONextBoxFeature.MobileNetwork to "SIM卡|双卡管理|蜂窝网络|移动数据|SIM cards|mobile network",
    ONextBoxFeature.EngineerMode to "工厂模式|工程菜单|工程测试|engineer mode|hardware tests",
    ONextBoxFeature.Pictorial to "乐华锁屏|乐划锁屏|锁屏画报|pictorial|lock screen magazine",
    ONextBoxFeature.AndroidSystem to "系统框架|安卓系统|system server|android system",
    ONextBoxFeature.QuickAppServices to "快应用|小程序|quick apps|instant apps",
    ONextBoxFeature.Translation to "翻译助手|屏幕翻译|translate|translator",
    ONextBoxFeature.FileManager to "文件选择器|文件管理|文档管理|file manager|files",
    ONextBoxFeature.Esim to "电子SIM卡|虚拟SIM|euicc|embedded SIM",
    ONextBoxFeature.Gallery to "相册|照片|图库|사진첩|앨범|gallery|photos|album",
    ONextBoxFeature.Desktop to
        "桌面|主屏幕|主屏|主画面|启动器|主頁面|桌面设置|launcher|home screen|homescreen|system launcher|" +
        "ホーム画面|ランチャー|홈 화면|런처|рабочий стол|лаунчер|màn hình chính",
    ONextBoxFeature.MultiApp to
        "应用双开|软件双开|应用多开|应用克隆|平行应用|双账号|应用程式分身|app cloner|app clone|dual apps|parallel apps|" +
        "ツインアプリ|アプリ複製|듀얼 앱|клон приложения|двойные приложения|ứng dụng kép",
    ONextBoxFeature.Battery to
        "电量|电源管理|电池管理|电池设置|耗电管理|电池管家|battery manager|battery settings|power management|" +
        "電池設定|バッテリー管理|배터리 관리|аккумулятор|управление питанием|quản lý pin",
    ONextBoxFeature.SoftwareUpdate to
        "OTA|系统更新|系统升级|系统版本|固件升级|软件升级|系统更新器|system updater|system update|firmware update|OS update|" +
        "システム更新|アップデート|시스템 업데이트|обновление системы|обновление прошивки|cập nhật hệ thống",
    ONextBoxFeature.TrafficManagement to
        "流量监控|上网管理|联网管理|网络权限|联网权限|网络管理|移动数据|数据用量|data usage|network access|data manager|" +
        "データ使用量|通信管理|데이터 사용량|сетевой доступ|контроль трафика|quản lý dữ liệu",
    ONextBoxFeature.Weather to
        "天气预报|气象|天气应用|天气APP|睇天气|weather app|weather forecast|天気予報|날씨 예보|прогноз погоды|dự báo thời tiết",
    ONextBoxFeature.PhoneManager to
        "安全中心|手机安全|系统管家|安全管家|手机管理器|phone manager|security center|security centre|フォンマネージャー|" +
        "휴대폰 관리자|диспетчер телефона|trình quản lý điện thoại",
    ONextBoxFeature.SecurePay to
        "支付安全|支付保护|支付防护|付款安全|secure pay|safe payment|payment protection|決済保護|결제 보호|защита платежей|bảo vệ thanh toán",
    ONextBoxFeature.ThemeStore to
        "主题|主题商城|主题市场|主题中心|主题APP|主题商场|theme shop|themes|theme market|theme store|" +
        "テーマショップ|테마 스토어|магазин тем|cửa hàng chủ đề",
    ONextBoxFeature.OShare to
        "OPPO互传|一加互传|文件互传|近距离传输|无线传输|互傳檔案|oshare|OPPO share|OnePlus share|file sharing|" +
        "ファイル共有|파일 공유|обмен файлами|chia sẻ tệp",
    ONextBoxFeature.PhotoPicker to
        "图片选择器|相册选择器|选图|相片选取器|视频选择器|photo picker|image picker|media picker|video picker|" +
        "フォトピッカー|사진 선택기|выбор фото|trình chọn ảnh",
    ONextBoxFeature.Screenshot to
        "截屏|屏幕截图|截取屏幕|屏幕撷取|截圖|截圖功能|screen capture|screen shot|screenshot|スクショ|화면 캡처|скрин|chụp màn hình",
    ONextBoxFeature.ScreenRecording to
        "屏幕录制|录制屏幕|屏幕录像|萤幕录影|录荧幕|screen recorder|screen record|screencast|" +
        "画面収録|화면 녹화|запись с экрана|quay màn hình",
    ONextBoxFeature.SmartSidebar to
        "侧边栏|侧栏|侧边工具栏|侧滑栏|智能侧栏|边缘面板|sidebar|side bar|edge panel|smart sidebar|" +
        "サイドバー|사이드바|боковая панель|thanh bên",
    ONextBoxFeature.Aod to
        "AOD|息屏|熄屏显示|息屏时钟|熄屏时钟|常亮显示|全天候显示|待机显示|always on|always on display|ambient display|" +
        "常時表示|常時点灯|항상 표시|постоянное отображение|màn hình luôn bật",
    ONextBoxFeature.Athena to "Athena|雅典娜|后台策略|后台保护|划卡清理|background protection|athena policy",
    ONextBoxFeature.AppInstaller to "应用安装器|앱 설치|安全安装|跳过扫描|StdSP|app installer|appdetail|installer cleanup",
    ONextBoxFeature.PackageInstaller to "软件包安装程序|패키지 설치 관리자|原生安装器|替换安装器|核心破解|package installer|native installer|corepatch",
    ONextBoxFeature.AppMarket to "软件商店|앱 마켓|스토어|app store|应用商店|可可商店|换区|app market|heytap market|market recommendations",
    ONextBoxFeature.Assistant to "语音助手|智能助手|小布|即圈即搜|음성 비서|제미나이|구글 어시스턴트|Breeno|Gemini|Hey Google|voice assistant|circle to search|digital assistant",
)

private const val AD_REMOVAL =
    "去广告|去除广告|移除广告|屏蔽广告|关闭广告|广告拦截|去除推广|开屏广告|启动广告|打开就有广告|唔想睇广告|" +
    "adblock|ad blocker|remove ads|block ads|disable ads|no ads|ad free|splash ads|launch ads|startup ads|" +
    "広告を消す|広告ブロック|광고 차단|убрать рекламу|блокировка рекламы|chặn quảng cáo"

internal val scopedSearchTerms: Map<Option, String> = mapOf(
    Option.BrowserRemoveAds to "去广告|浏览器净化|开屏广告|信息流广告|摇一摇|穿山甲|splash ads|browser ads|ad sdk|ad free",
    Option.BrowserWebAdblock to "网页去广告|网站广告|网页过滤|网页净化|adblock|ad blocker|web ads",
    Option.BrowserHidePushGuide to "通知权限弹窗|消息推送|通知提醒|开通知|push reminder|notification nag",
    Option.BrowserHideAdblockToast to "广告已拦截|拦截弹窗|拦截气泡|adblock toast|block notification",
    Option.BrowserHideVideoGuide to "视频教程|视频浮窗|左滑|自动播放|video tips|swipe tutorial|autoplay",
    Option.BrowserSimpleMode to "极简首页|清爽模式|纯净首页|简约模式|简洁菜单|simple mode|minimal browser",
    Option.BrowserHideHomeTab to "信息流首页|底部首页|默认AI视界|起始页|home tab|start page|news feed",
    Option.BrowserHideVideoTab to "底部视频|视频底栏|video tab",
    Option.BrowserHideNovelTab to "小说源|自定义小说|底部小说|books tab|novel tab",
    Option.BrowserHideMyMessage to "我的消息|消息入口|消息按钮|message center|inbox",
    Option.BrowserHideMyScan to "扫描入口|扫码|二维码|qr scanner|scan button",
    Option.BrowserHideMyBadge to "账号勋章|头像徽章|主题勋章|account badge|profile emblem",
    Option.BrowserHideMyCash to "现金签到|领红包|领钱|签到按钮|cash rewards|check in",
    Option.BrowserHideMyFunctions to "个人页功能区|我的功能|功能面板|profile features",
    Option.BrowserHideMyNight to "夜间模式入口|无图模式|快捷工具|night mode shortcut|quick tools",
    Option.BrowserHideMyCard to "推荐卡片|活动横幅|福利广告|promo banner|campaign card",
    Option.BrowserHideMyNovel to "阅读历史|小说阅读|书架卡片|reading history|bookshelf",
    Option.BrowserHideMyTools to "服务工具|文档卡片|我的文档|工具入口|services and tools|documents",
    Option.BrowserHideDlClean to "垃圾清理|下载页推荐|清理空间|storage cleaner|download cleanup",
    Option.BrowserHideAiCorner to "资源帮找|AI推广标记|AI角标|ai badge",
    Option.BrowserHideAiInput to "底部问AI|问答入口|ask ai|ai query",
    Option.BrowserHideAiLogo to "搜索框上方|AI头图|AI装饰图片|ai logo|vision banner",
    Option.BrowserPureSearch to "默认搜索|必应|百度|谷歌|Bing|Google|Baidu|search engines",
    Option.BrowserReplaceTopChannel to "搜索结果顶栏|搜索频道|搜索引擎切换|多引擎|search tabs|result channels",
    Option.WalletMarketing to "钱包活动|活动弹窗|浮动广告|悬浮推广|wallet promotions|marketing",
    Option.WalletHome to "首页净化|钱包商城|理财推荐|福利中心|wallet home|finance ads",
    Option.WalletSurvey to "问卷调查|评分提示|反馈邀请|rate app|questionnaire|survey prompt",
    Option.WalletSwipeAds to "刷卡页广告|支付结果推荐|开卡横幅|card ads|payment banner",
    Option.WalletSwipeShortcuts to "更换皮肤|更多服务|卡片快捷入口|card shortcuts|change skin",
    Option.WalletToolbar to "刷卡页面顶部|卡包顶栏|顶部操作|swipe toolbar|card toolbar",
    Option.WalletFeedback to "刷卡帮助|卡包帮助|帮助反馈|card help|feedback button",
    Option.WalletFeed to "赞助卡片|卡包广告|推广视频|双击电源键|quick wallet|sponsored cards",
    Option.WalletNfc to "自动打开NFC|刷卡自动开关|临时开启NFC|退出关闭NFC|刷公交|temporary nfc|auto nfc",
    Option.WalletSplash to "开屏广告|钱包启动广告|splash ads|startup promotion",
    Option.KeyboardMonet to "输入法取色|键盘主题色|壁纸配色|动态取色|monet|material you|dynamic colors",
    Option.KeyboardMaterialUnlock to "键盘毛玻璃|输入法材质|应用白名单|模糊材质|keyboard blur|frosted glass",
    Option.KeyboardBlurRadius to "键盘模糊半径|模糊程度|blur radius|blur strength",
    Option.KeyboardBlurOpacity to "键盘蒙版|遮罩透明度|材质不透明度|blur opacity|overlay alpha",
    Option.KeyboardBlurCorner to "键盘边角|键盘外框圆角|keyboard corner radius",
    Option.KeyboardBottomLiftFix to "键盘抬高|底部留白|首次弹出高度|keyboard raise|bottom lift",
    Option.KeyboardHideDismiss to "收起箭头|隐藏键盘按钮|左下角箭头|dismiss button|hide keyboard arrow",
    Option.KeyboardToolbarIconAlpha to "工具栏图标不透明度|图标透明|toolbar icon alpha|toolbar icon opacity",
    Option.KeyboardToolbarBgAlpha to "工具条背景|工具栏底色|toolbar background opacity|toolbar bg alpha",
    Option.KeyboardToolbarOutline to "工具栏图标边框|工具栏描边|toolbar outline|toolbar stroke",
    Option.KeyboardToolbarNoShadow to "工具栏阴影|浮起效果|toolbar shadow",
    Option.KeyboardKeyCorner to "键帽圆角|按键弧度|key radius|key corner",
    Option.KeyboardKeyAlpha to "键帽透明|键盘按键透明度|key alpha|key opacity",
    Option.KeyboardKeyFontScale to "按键字号|键盘字体|字符缩放|key size|key font scale",
    Option.KeyboardKeyNoOutline to "键帽描边|按键边框|key outline|key border",
    Option.KeyboardKeyNoShadow to "键盘按键阴影|按键投影|key shadow",
    Option.KeyboardHideT9Marks to "九宫格角标|九键副字符|T9辅助符号|t9 marks|t9 secondary labels",
    Option.KeyboardHideQwertyMarks to "双拼角标|全键辅助字符|26键|QWERTY|double pinyin|qwerty marks",
    Option.KeyboardCenterMarks to "角标居中|角标对齐|辅助符号居中|center secondary labels|center marks",
    Option.KeyboardFlagEmoji to "旗帜表情|台湾旗|彩虹旗|跨性别旗|emoji flags|rainbow flag|transgender flag",
    Option.HideAccount to "设置首页账号|隐藏账号卡片|HeyTap|hide account banner",
    Option.HideSafetyGuide to "云服务建议|安全建议|cloud guide",
    Option.HideUpdateReminder to "系统更新提醒|去掉更新卡片|hide update reminder",
    Option.ResizeAccount to "头像大小|账号卡片高度|account card size",
    Option.AccountPercent to "账号卡片比例|头像缩放|account scale",
    Option.CollapseTitle to "收起大标题|设置标题栏|collapse title",
    Option.LockTitle to "锁定小标题|固定收起|lock collapsed title",
    Option.SuperResolution to "解除画质超清增强温控限制|画质超清增强|视频超分|超分温控|video super resolution|thermal limit",
    Option.VideoColor to "解除视频色彩增强温控限制|视频色彩增强|视频超画|色彩温控|OSIE|video color enhancement|thermal limit",
    Option.UnlockRefresh to "주사율|高刷|165hz|144hz|90hz|刷新率解锁|unlock refresh rate",
    Option.FixedRefresh to "LTPO|LTPS|固定刷新率|禁止降频|固定高刷|fixed refresh",
    Option.AppInformation to "包名|应用版本|安装来源|SDK|安装时间|app info card",
    Option.AppOpen to "归档按钮|恢复打开|open app button",
    Option.ShowMonitor to "开发者选项|禁止权限监控|禁止系统优化|show permission monitor",
    Option.SkipSpecialRiskConfirm to "跳过特殊权限风险提醒|特殊权限风险弹窗|无障碍风险弹窗|所有文件访问风险确认|skip special permission risk warning|risk confirmation",
    Option.OtaArtwork to "OTA背景|系统更新图片|裁剪|关于本机背景|ota card image",
    Option.HideOtaInfo to "隐藏版本号|隐藏OTA文字|hide OTA info|更新卡片图片|关于手机背景|系统版本卡片|휴대전화 정보 카드|업데이트 카드 사진|OTA 이미지|about phone card",
    Option.AboutLayout to "关于手机|关于本机|ColorOS15|C15|旧版布局|about device",
    Option.ShowGoogle to "谷歌入口|显示谷歌|google settings|设置谷歌入口|谷歌设置|구글 설정|구글 메뉴|Google settings entry",
    Option.International to "国际版设置|海外版|global settings",
    Option.ShowAutoStart to "应用自启|关联启动|auto launch",
    Option.ShowWallet to "钱包与付款|wallet and payments",
    Option.DomesticAbout to "官方保养|认证信息|共创者|domestic about",
    Option.ShowSmartLock to "智能解锁|Smart Lock",
    Option.DomesticAuxiliary to "国行辅助功能|辅助功能|special features",
    Option.ProcessManager to "进程管理|正在运行的服务|process manager",
    Option.AppVolume to "应用音量|单独调节|分应用音量|app volume",
    Option.DirectionalSound to "定向发声|定向声音|directional sound",
    Option.BrightnessRange to "扩展亮度|亮度范围|brightness range",
    Option.MultipleFaces to "多人脸|多个人脸录入|multiple faces",
    Option.Laboratory to "真我实验室|realme lab",
    Option.DcDimming to "DC调光|低亮无频闪|dc dimming",
    Option.DualMusic to "双耳机|双模音乐|dual music",
    Option.SleepCapsule to "入眠胶囊|睡眠胶囊|sleep capsule",
    Option.HeartRate to "心率检测|心跳|heart rate",
    Option.PermissionPages to "国际版权限|原生权限管理|应用权限详情|permission manager|international permissions",
    Option.PermissionToolbar to "权限顶栏|权限工具栏|toolbar|permission toolbar",
    Option.PermissionNative to "原生权限|授权弹窗|Android权限弹窗|native permissions|permission dialog",
    Option.PermissionOld to "老版跳转|旧版启动|legacy launch dialog",
    Option.PermissionAlways to "永久允许跳转|允许30天|应用互相跳转|always allow launch",
    Option.PermissionClear to "清空允许记录|清除跳转|重置应用跳转|clear launch choices",
    Option.PermissionUnlockRestricted to "受限设置|解除授权限制|无障碍限制|通知访问限制|restricted settings|enhanced confirmation|ECM",
    Option.PermissionNoMalicious to "恶意拦截|风险应用拦截|恶意风险拦截|跳过风险拦截|malicious intercept|risk app block",
    Option.AppLockDelay to "应用锁|应用锁延时|延时锁定|锁定时间|1分钟|5分钟|app lock delay|relock delay",
    Option.GamePromotions to "游戏广告|游戏工具推广|游戏福利|game promotions|game ads",
    Option.GameStartup to "真我GT动画|GT模式动画|GT启动|realme animation|GT animation",
    Option.GameSidebar to "游戏侧栏|游戏空间数量|添加更多游戏工具|unlimited game sidebar",
    Option.GameMusic to "游戏音乐|音乐控制|音乐卡片|game music|music player",
    Option.GameBlockRoot to "游戏Root检测|游戏助手Root|屏蔽Root|滤镜Root|game root detection|block root",
    Option.GameTemperature to "电池温度|游戏温度|性能面板温度|temperature|game temperature",
    Option.GameToolbarTemperature to "游戏工具栏温度|看温度|toolbar temperature",
    Option.GameDeveloper to "游戏调试|游戏开发者|game developer|game debugging",
    Option.GameSkins to "游戏助手主题|游戏换肤|皮肤选择|game skin|game theme",
    Option.GameSkin to "赛博竞技|精准狙击|胡桃|香菱|刻晴|神里绫华|火影忍者|game skin style",
    Option.Wallpaper3D to "动态壁纸|立体壁纸|3D效果|3d wallpaper",
    Option.WallpaperMotion to "壁纸晃动|3D动态效果|wallpaper motion|parallax",
    Option.WallpaperPercent to "壁纸幅度|陀螺仪灵敏度|tilt sensitivity",
    Option.WallpaperRed to "红一|时钟红1|一加时钟|red one|red 1",
    Option.OperatorIdentity to "国家与运营商|运营商名称|双卡地区|号码归属地|SIM 1|SIM 2|MCC|MNC|carrier name|mobile country code|operator country|SIM region",
    Option.MobileNumber to "手机号打码|隐藏本机号码|SIM卡号码|hide phone number|hide SIM number",
    Option.CarrierOptions to "运营商设置|运营商网络|carrier options",
    Option.LinkBoost to "AI网络加速|LinkBoost|AI link boost",
    Option.RoamingService to "国际漫游|境外上网|roaming service",
    Option.DataSim to "流量卡广告|大流量卡|data sim",
    Option.EngineerHidden to "工程模式菜单|工厂测试|隐藏菜单|engineering menu|hidden tests",
    Option.EngineerStatus to "显示Key状态|工程模式显示|key display|key status|RPMB|SOTER|Widevine|HDCP|Attestation|IFAA|FIDO|RKP|StrongBox",
    Option.PictorialWatermark to "锁屏水印|乐华壁纸|乐划下载|wallpaper watermark",
    Option.PictorialSync to "锁屏同步|桌面跟随锁屏|sync wallpaper",
    Option.PictorialColor to "锁屏时钟颜色|时钟变色|clock color",
    Option.PictorialOff to "息屏换壁纸|锁屏后更换|screen off wallpaper",
    Option.PictorialClock to "固定时钟|时钟不变|keep clock",
    Option.Density to "分辨率|DPI|系统缩放|屏幕密度|屏幕缩放|density",
    Option.DensityValue to "调整DPI|显示大小|display density|dpi value",
    Option.DensityKeep to "保存DPI|重启DPI|keep dpi",
    Option.GmsRegion to "谷歌服务|谷歌框架|GMS|Google services",
    Option.SystemBlockRoot to "系统Root检测|Heimdall|屏蔽Root|Root状态|system root detection|hide root",
    Option.ScreenCapture to "截图限制|录屏限制|解除截图限制|安全窗口|FLAG_SECURE|screenshot restriction|screen capture|allow secure capture",
    Option.SideKey to "侧键|侧键扩展|独立侧键|快捷键|微信扫码|微信付款码|支付宝扫码|支付宝付款码|乘车码|手电筒|side key|action button|plus key",
    Option.Express to "快递卡片|查快递|快应用服务|快递跳转|express|mini program",
    Option.TranslationFloat to "悬浮窗翻译|分屏翻译|floating translation",
    Option.TranslationBlacklist to "翻译黑名单|应用黑名单|全屏翻译黑名单|translation blacklist|app blacklist",
    Option.TranslationRestrictedPages to "翻译特定界面|通话界面翻译|权限界面翻译|全屏翻译限制|restricted screens|restricted pages",
    Option.TranslationLandscape to "横屏翻译|游戏翻译|landscape translation",
    Option.TranslationBrowser to "网页翻译|浏览器翻译|browser translation|web translation",
    Option.FileTip to "隐藏访问提示|文件安全提示|file access tip",
    Option.MtManager to "MT管理器|MT文件选择|MT manager",
    Option.FilePicker to "原生文件选择|系统文件选择|Android文件选择|native file picker",
    Option.EsimRegion to "eSIM地区|eSIM下载|esim download",
    Option.EsimCount to "eSIM配置|套餐数量|esim profiles",
    Option.EsimConfirmation to "eSIM确认码|运营商确认|esim confirmation",
    // App Cloner
    Option.CloneApps to
        "双开|多开|微信双开|应用分身白名单|分身应用列表|分身总数|所有应用分身|更多应用分身|这个软件不能双开|点解分身唔到|" +
        "clone any app|clone more apps|dual messenger|all apps cloner|app clone whitelist|remove total clone limit|" +
        "複製できないアプリ|모든 앱 복제|клонировать любое приложение|nhân bản mọi ứng dụng",
    Option.CloneSlots to
        "单应用多开|同一个应用多开|分身数量|分身上限|多个分身|一个软件能开几个|微信多开|十开|10开|10个分身|分身唔止一个|" +
        "multiple clones|clone slots|per app limit|10 clones|ten copies|clone the same app twice|" +
        "同じアプリを複数|복제 개수|количество клонов|số bản sao",

    // Battery
    Option.Cycles to
        "电池循环|充电循环|循环计数|充放电次数|充电次数|电池充了多少次|电池循环了几次|充咗几多次电|" +
        "battery cycles|charge cycles|charging cycles|cycle counter|how many charge cycles|" +
        "充放電回数|충전 횟수|циклы зарядки|số chu kỳ sạc",
    Option.Health to
        "电池健康|健康度|电池寿命|电池损耗|电池老化|健康百分比|电池还健康吗|电池健康点睇|" +
        "battery health|SOH|state of health|battery condition|battery wear|battery degradation|" +
        "バッテリーの状態|배터리 수명|износ аккумулятора|độ chai pin",
    Option.Full to
        "满充容量|满电容量|完全充电容量|满电毫安时|电池充满有多少毫安|充满有几多电|" +
        "FCC|full charge|full battery capacity|fully charged capacity|full charge mAh|" +
        "満充電容量|완충 용량|ёмкость при полной зарядке|dung lượng sạc đầy",
    Option.Rated to
        "电池额定|额定电量|额定毫安时|标称容量|电池标定容量|rated battery capacity|rated mAh|nominal capacity|" +
        "定格容量|정격 용량|номинальная ёмкость|dung lượng định mức",
    Option.Typical to
        "电池典型值|典型电量|典型毫安时|电池宣传容量|电池典型容量是多少|typical battery capacity|typical mAh|typ capacity|" +
        "標準容量|일반 용량|типичная ёмкость|dung lượng điển hình",
    Option.CapacityPercent to
        "电池实际容量|实际容量怎么算|电池实际容量怎么算|计算电池容量|估算容量|真实容量|可用容量|容量比|电池容量还有多少|" +
        "电池现在还能装多少毫安时|电池实际有几多毫安|actual battery capacity|real capacity|calculated capacity|estimated mAh|usable capacity|" +
        "実容量|실제 배터리 용량|реальная ёмкость|dung lượng thực tế",
    Option.BatteryAgent to
        "电池AI|电池智能助手|智能电池助手|电池助理|AI电量助手|电池助手入口|搵唔到电池助手|" +
        "battery AI|battery assistant|AI battery helper|AI power assistant|バッテリーアシスタント|배터리 도우미|помощник батареи|trợ lý pin",
    Option.LowPower to
        "超级省电|超省电|低电量省电|低电量自动省电|电量低别自动开省电|取消超级省电|冇电唔好自动省电|" +
        "super power saver|ultra power saving|extreme battery saver|disable automatic battery saver|low battery auto saver|" +
        "超省電力モード|초절전 모드|суперэнергосбережение|siêu tiết kiệm pin",
    Option.RestrictPlugin to
        "电池限制插件|禁用限制插件|电池管控插件|禁止电池插件启动|阻止限制插件加载|battery restrict plugin|battery restriction module|" +
        "disable restriction plugin|電池制限プラグイン|배터리 제한 플러그인|плагин ограничения батареи|tiện ích giới hạn pin",
    Option.DefaultIdle to
        "默认电池白名单|内置白名单|系统待机白名单|待机豁免|电池优化默认名单|Doze白名单|还原默认电池优化名单|" +
        "default battery whitelist|stock allowlist|Doze exemptions|device idle whitelist|標準の除外リスト|기본 예외 목록|" +
        "стандартный белый список|danh sách ngoại lệ mặc định",
    Option.KeepIdle to
        "白名单重置|白名单自动恢复|保留电池优化设置|开机恢复白名单|锁定待机白名单|重启后电池白名单变了|重开机唔好重设白名单|" +
        "keep battery whitelist|prevent whitelist reset|stop restoring Doze whitelist|allowlist resets after reboot|" +
        "除外リストのリセット防止|예외 목록 초기화 방지|запретить сброс белого списка|giữ danh sách ngoại lệ",

    // Software update
    Option.HideRoot to
        "更新Root状态|OTA Root检测|系统更新Root检查|更新器Root查询|updater root status|OTA root check|root detection|" +
        "更新時のRoot検出|업데이트 루팅 감지|проверка root при обновлении|kiểm tra root khi cập nhật",
    Option.HideBootloader to
        "更新BL状态|OTA BL检测|引导加载程序状态|更新器锁定状态|Bootloader检测|更新器BL检查|OTA bootloader status|BL check|bootloader detection|" +
        "ブートローダーの状態|부트로더 상태|состояние загрузчика|trạng thái bootloader",
    Option.LocalUpdate to
        "本地升级|本地更新|本地安装选项|手动选包|本地安装入口不见了|更新菜单没有本地安装|搵唔到本地更新|" +
        "local update|local upgrade|local install missing|choose update package|manual update menu|" +
        "ローカル更新|로컬 업데이트|локальное обновление|cập nhật cục bộ",
    Option.StopVersions to
        "关闭系统更新|禁止系统升级|禁用OTA|屏蔽OTA|停止检测更新|禁止检查新版本|不想收到系统更新|不想升级系统|唔想更新系统|" +
        "disable OTA|stop system updates|block OTA updates|turn off OS updates|disable update checks|stop checking for updates|" +
        "システム更新を止める|시스템 업데이트 차단|отключить обновления системы|chặn cập nhật hệ thống",
    Option.StopFiles to
        "系统文件升级|系统文件检查|停用系统文件更新|关闭系统文件更新|屏蔽文件更新|唔好更新系统文件|" +
        "disable system file updates|block system files update|stop file update checks|" +
        "システムファイル更新停止|시스템 파일 업데이트 차단|запрет обновлений системных файлов|chặn cập nhật tệp hệ thống",
    Option.NoAutoDownload to
        "自动下载更新包|关闭后台下载|禁止自动下载|系统偷偷下载更新|别自动下载升级包|唔好自动下载更新|" +
        "OTA auto download|stop background downloads|disable automatic update downloads|prevent downloading updates|" +
        "自動ダウンロード停止|자동 다운로드 끄기|отключить автозагрузку обновлений|tắt tự động tải bản cập nhật",
    Option.NoOvernight to
        "夜间更新|夜间升级|夜里自动安装|凌晨自动更新|半夜自动升级|别在晚上更新|唔好半夜更新|" +
        "overnight update|nightly installation|disable scheduled updates|stop installing updates at night|" +
        "夜間アップデート停止|야간 업데이트 차단|ночное обновление|cập nhật ban đêm",
    Option.NoAutoPrompt to
        "自动更新建议|推荐开启自动更新|自动下载推荐|夜间安装建议|老是提示开启自动更新|唔好再叫我开自动更新|" +
        "auto update prompt|hide auto update suggestions|automatic updates nag|stop recommending overnight installs|" +
        "自動更新のおすすめ|자동 업데이트 추천|предложения автообновления|đề xuất cập nhật tự động",
    Option.NoUpdatePrompt to
        "更新提醒|升级弹窗|更新提示|新版本通知|下载提醒|发现新版本弹窗|系统更新老弹窗|唔想见到更新提示|" +
        "update popup|update nag|new version alert|hide update reminder|stop update notifications|" +
        "更新のお知らせ|업데이트 알림 숨기기|убрать уведомление об обновлении|ẩn thông báo cập nhật",
    Option.UpdateInfo to
        "更新包信息|升级包详情|OTA详情|固件下载地址|更新包直链|复制下载链接|提取更新链接|浏览器下载更新包|更新包大小|更新包MD5|更新包喺边下载|" +
        "OTA link|OTA URL|firmware download link|update package info|copy update URL|open OTA in browser|package checksum|" +
        "更新パッケージのリンク|업데이트 다운로드 링크|ссылка на прошивку|liên kết tải bản cập nhật",

    // Data usage
    Option.GoogleAccess to
        "谷歌联网|谷歌服务联网|谷歌商店网络权限|Google Play联网|GMS联网|谷歌断网|管理Play商店流量|" +
        "Google network access|GMS data usage|Play Store data permissions|Google Play services network|" +
        "Googleの通信制限|구글 네트워크 권한|доступ Google к сети|quyền truy cập mạng Google",
    Option.UpdateAccess to
        "OTA断网|禁用更新联网|系统更新联网权限|软件更新断网|更新器联网开关|禁止软件更新上网|唔畀软件更新上网|" +
        "OTA network access|updater internet permission|block updater network|disable internet for software update|" +
        "更新アプリの通信制限|업데이트 네트워크 권한|доступ обновлений к сети|quyền truy cập mạng của trình cập nhật",
    Option.Preinstalled to
        "预装应用联网|预装软件流量|联网列表缺少系统应用|内置应用网络权限|显示预装软件|网络管理搵唔到预装应用|" +
        "preinstalled app network|built in apps data usage|show filtered system apps|missing system apps|" +
        "プリインストールアプリの通信|기본 앱 데이터 사용|трафик предустановленных приложений|dữ liệu ứng dụng cài sẵn",
    Option.NoCloudRules to
        "云端联网规则|联网黑名单|禁联网名单|关闭云控名单|拦截云端下发|联网规则云同步|" +
        "cloud network rules|cloud blacklist|network blocklist sync|disable cloud rules|クラウド通信ルール|클라우드 차단 목록|" +
        "облачный список блокировки|danh sách chặn đám mây",
    Option.VisibleRules to
        "隐藏的联网开关|显示联网权限|找不到后台流量开关|显示后台数据设置|后台联网设置|后台流量选项唔见咗|" +
        "hidden network controls|missing background data switch|show data permissions|unhide network settings|" +
        "非表示の通信設定|숨겨진 데이터 설정|скрытые настройки сети|hiện cài đặt mạng bị ẩn",
    Option.Roaming to
        "漫游限制|限制漫游流量|仅漫游禁用后台|漫游后台数据|只在漫游时禁用流量|漫游先限制后台|" +
        "data roaming|restrict while roaming|roaming only|roaming background data|ローミング時のみ|로밍 중에만|" +
        "только в роуминге|chỉ khi chuyển vùng",
    Option.DataLimit to
        "流量上限|流量限制|取消流量限额|默认100G|100GB限制|一百G流量|流量套餐限额|点样取消100G上限|" +
        "data cap|mobile data limit|100 GB cap|remove data quota|disable default data limit|" +
        "データ上限解除|데이터 한도 해제|убрать лимит трафика|bỏ giới hạn dữ liệu",

    // Weather
    Option.WeatherAds to AD_REMOVAL +
        "|天气去广告|天气推荐|天气推广卡片|天气首页广告|天气净化|天气唔要广告|weather ads|weather promotions|hide weather recommendations",
    Option.WeatherBrowser to
        "天气跳转|浏览器跳转|停止跳转网页|天气老是跳转浏览器|点天气卡片时别再打开浏览器|天气自动打开网页|禁止外部浏览器|天气成日弹浏览器|" +
        "browser redirect|weather opens browser|stop opening links|disable external browser|stop weather opening web pages|" +
        "ブラウザが勝手に開く|브라우저 자동 실행 차단|не открывать браузер|không mở trình duyệt",
    Option.WeatherVideo to
        "央视天气|天气视频|视频天气预报|央视预报卡片|隐藏CCTV|关闭天气预报视频|天气首页唔要条片|" +
        "CCTV forecast|weather video|hide forecast video|remove TV forecast card|天気予報動画|날씨 동영상|" +
        "убрать видеопрогноз|ẩn video dự báo",
    Option.WeatherDays to
        "15天天气|十五天天气预报|未来十五天|半个月天气|天气预报天数|看两周天气|睇未来十五日天气|" +
        "15 day weather|15 days forecast|fifteen day forecast|two week forecast|extended forecast|" +
        "15日間の天気|15일 날씨|погода на 15 дней|thời tiết 15 ngày",

    // Phone Manager and Secure Payment
    Option.Countdown to
        "白名单倒计时|弹窗倒数|加入白名单等待|免等待确认|跳过倒数|为什么要等几秒才能确认|加白名单唔使等|" +
        "skip countdown|remove dialog timer|allowlist countdown|whitelist delay|confirm immediately|" +
        "カウントダウンをスキップ|카운트다운 건너뛰기|пропустить отсчёт|bỏ qua đếm ngược",
    Option.PhoneCard to
        "风险应用提醒|风险软件通知|风险应用灵动岛|关闭管家流体云|风险应用胶囊|改为普通风险通知|风险应用唔好出流体云|" +
        "risky app alert|risk app live alerts|app risk capsule|phone manager fluid cloud|ordinary risk notification|" +
        "危険なアプリの通知|위험 앱 알림|уведомление об опасном приложении|cảnh báo ứng dụng rủi ro",
    Option.PayCard to
        "支付风险提醒|支付流体云|支付风险灵动岛|付款风险胶囊|支付安全提示|支付风险唔好出流体云|" +
        "payment alert|payment risk warning|payment fluid cloud|secure pay capsule|payment live alerts|" +
        "決済リスク通知|결제 위험 알림|уведомление о риске платежа|cảnh báo rủi ro thanh toán",

    // Theme Store
    Option.Vip to
        "主题会员|商店会员|VIP功能|会员选项|会员功能|theme VIP|theme membership|VIP features|member features|" +
        "テーマ会員|테마 멤버십|функции VIP|tính năng VIP",
    Option.Ads to AD_REMOVAL +
        "|主题去广告|主题商店老是弹广告|去掉主题商店开屏广告|弹窗广告|悬浮广告|小悬浮广告|浮窗广告|广告卡片|营销弹窗|悬浮推广|" +
        "同款手机壳|右上角手机壳|主题商店成日弹广告|theme store ads|floating ads|pop up ads|ad cards|phone case promotion",
    Option.Night to
        "暗色主题|夜间主题|黑暗模式|深色图标|暗黑模式主题|深色模式主题失效|晚上主题图标变回默认|夜晚用唔到主题|" +
        "night theme|dark theme icons|theme missing in dark mode|night mode icons|dark mode resources|" +
        "ダークモードのアイコン|다크 모드 아이콘|значки в тёмной теме|biểu tượng chế độ tối",

    // Sharing and capture
    Option.Visible to
        "互传一直可见|所有人可见|永久接收|互传十分钟|取消互传时间限制|互传不要自动关闭|互传唔好十分钟就关|" +
        "always visible|visible to everyone|everyone for 10 minutes|unlimited visibility|share timeout|" +
        "常に全員に公開|모든 사용자에게 항상 표시|всегда видно всем|luôn hiển thị với mọi người",
    Option.Picker to
        "原生选图|系统选图器|安卓照片选择器|原生图库选择|原生视频选择|相片选取器|用返原生拣相|" +
        "Android photo picker|stock image picker|native media picker|system video picker|Android標準の写真選択|" +
        "기본 사진 선택기|стандартный выбор фото|bộ chọn ảnh gốc",
    Option.HideWindows to
        "截图隐藏浮窗|截屏不显示小窗|截图去掉悬浮窗|截图排除悬浮层|小窗不要截进去|截图不要截到画中画|截图时别把画中画也截进去|" +
        "画中画|子母画面|截图唔好影到浮窗|PiP|hide floating window|exclude overlays|hide PiP in screenshots|screenshot without picture in picture|" +
        "スクショに小窓を映さない|캡처할 때 팝업 숨기기|скриншот без плавающих окон|ẩn cửa sổ nổi khi chụp màn hình",
    Option.DozeShot to
        "息屏截图|熄屏截图|息屏怎么截屏|息屏时钟截图|截取息屏画面|点样截息屏画面|" +
        "screen off screenshot|capture AOD|screenshot always on display|ambient display screenshot|" +
        "常時表示のスクショ|AOD 화면 캡처|скриншот AOD|chụp màn hình AOD",
    Option.Recording to
        "息屏录屏|熄屏录屏|关屏录像|灭屏继续录制|锁屏后继续录屏|一锁屏录屏就停了|锁屏后继续录影|" +
        "screen off recording|record with screen off|keep recording when locked|screen recorder stops on lock|" +
        "画面オフでも録画|화면 꺼져도 녹화|запись при выключенном экране|ghi hình khi tắt màn hình",

    // Smart Sidebar
    Option.AddApps to
        "侧边栏添加应用|侧边栏加不了软件|侧边栏应用列表|所有应用加入侧边栏|侧边栏找不到应用|侧栏加唔到App|" +
        "add any app to sidebar|missing sidebar apps|sidebar app list|cannot add app|サイドバーにアプリを追加|" +
        "사이드바 앱 추가|добавить приложение на боковую панель|thêm ứng dụng vào thanh bên",
    Option.ShowBar to
        "侧边栏无法呼出|侧边栏拉不出来|应用内侧边栏|所有界面显示侧边栏|允许侧边栏显示|侧栏拉唔出|" +
        "sidebar not showing|open sidebar anywhere|sidebar in all apps|cannot swipe out sidebar|サイドバーが出ない|" +
        "사이드바가 안 보여요|не открывается боковая панель|không mở được thanh bên",

    // Always-on display
    Option.Brightness to
        "息屏亮度调节|熄屏亮度|息屏太暗|息屏太亮|息屏看不清|调亮息屏时钟|息屏唔够光|" +
        "adjust AOD brightness|AOD too dim|AOD too bright|brighter always on display|常時表示が暗い|AOD 밝기 조절|" +
        "яркость AOD|chỉnh độ sáng AOD",
    Option.Dark to
        "暗光亮度|暗处息屏亮度|弱光环境|低光亮度|夜间息屏亮度|关灯后息屏亮度|熄灯后几光|" +
        "AOD in low light|dark room brightness|night AOD brightness|dim ambient light|暗い場所の明るさ|어두운 곳 밝기|" +
        "яркость в темноте|độ sáng khi trời tối",
    Option.Bright to
        "亮光亮度|强光亮度|高亮环境|白天息屏亮度|户外息屏亮度|阳光下息屏|日头息屏几光|" +
        "bright room brightness|daylight AOD|outdoor brightness|AOD in sunlight|明るい場所の明るさ|밝은 곳 밝기|" +
        "яркость на солнце|độ sáng ngoài trời",
    Option.Gain to
        "亮度倍数|自动亮度增益|息屏亮度倍率|息屏自动调光|息屏亮度翻倍|自适应亮度倍率|息屏光度加倍|" +
        "brightness multiplier|AOD brightness gain|adaptive brightness scale|double AOD brightness|自動輝度の倍率|자동 밝기 배율|" +
        "множитель яркости|hệ số độ sáng tự động",
    Option.AllDay to
        "全景息屏|全天息屏|息屏常亮|全天候息屏|24小时息屏|息屏一直显示|全景息屏唔好熄|" +
        "panoramic always on display|all day AOD|24 hour AOD|keep AOD on|always show panoramic AOD|" +
        "一日中表示|AOD 항상 표시|круглосуточный AOD|luôn hiển thị AOD",
    Option.IgnoreTap to
        "息屏单击|单击亮屏|点击唤醒|轻触唤醒|关闭单击唤醒|息屏误触|点一下不要亮屏|掂一下唔好着屏|" +
        "tap to wake|disable single tap|AOD accidental touch|turn off tap wake|タップで起動しない|한 번 탭하여 깨우기 끄기|" +
        "отключить пробуждение касанием|tắt chạm để đánh thức",

    // Gallery and Circle to Search
    Option.GalleryRetouch to "AI修图|修图助手|AI 리터치|AI 보정|AI retouch|photo retouch",
    Option.GalleryCountdown to "删除倒计时|永久删除等待|삭제 카운트다운|완전 삭제 대기|delete countdown",
    Option.GalleryAiEliminate to "AI消除|路人消除|AI 지우개|object eraser",
    Option.GalleryAiEliminateLocal to "本地消除|离线消除|오프라인 지우개|offline eraser",
    Option.GalleryAiMatting to "智能抠图|抠图|누끼|오려내기|cutout",
    Option.GalleryAiDeblur to "AI去模糊|흐린 사진 복원|unblur",
    Option.GalleryAiDereflection to "去反光|去倒影|유리 반사|remove reflections",
    Option.GalleryAiLighting to "人像补光|打光|인물 조명|relight",
    Option.GalleryAiLightingLocal to "本地补光|离线打光|오프라인 조명|offline relight",
    Option.GalleryAiBestTake to "最佳表情|闭眼修复|눈 감은 사진|best face",
    Option.GalleryAiComposition to "智能构图|구도 추천|auto crop",
    Option.GalleryAiQuality to "画质增强|超清|화질 개선|upscale",
    Option.GalleryAiIdPhoto to "证件照|증명 사진|passport photo",
    Option.GalleryPortraitBlur to "人像虚化|背景虚化|아웃포커스|bokeh",
    Option.GalleryAiRealmeEliminate to "真我消除|리얼미 지우개|realme eraser",
    Option.GalleryAiRealmeDeblur to "真我去模糊|리얼미 흐림|realme deblur",
    Option.GalleryCreationTab to "创作页|만들기|create tab",
    Option.GalleryGradientBlur to "渐变模糊|그라데이션 블러|progressive blur",
    Option.GalleryGradientStroke to "渐变描边|외곽선|outline",
    Option.GalleryBeverageSticker to "饮品贴纸|음료 스티커|drink stickers",
    Option.GalleryBlur to "模糊编辑|블러|blur tool",
    Option.GalleryCaption to "照片说明|写字|사진 글|photo text",
    Option.GalleryCollageLive to "实况拼图|라이브 콜라주|live collage",
    Option.GalleryCollageLiveSticker to "拼图实况贴纸|콜라주 스티커|collage sticker",
    Option.GalleryCollageMultilayer to "多层贴纸|여러 스티커|layered stickers",
    Option.GalleryCollagePopout to "出框拼图|튀어나오는 콜라주|3d collage",
    Option.GalleryCollageDirection to "出框方向|팝아웃 방향|popout direction",
    Option.GalleryCollageVideo to "视频拼图|동영상 콜라주|video collage",
    Option.GalleryLiveSticker to "动态贴纸|움직이는 스티커|animated stickers",
    Option.GalleryPalette to "调色盘|컬러 팔레트|palette",
    Option.GalleryProjectSave to "保存编辑工程|이어서 편집|resume editing",
    Option.GallerySidePane to "侧栏布局|사이드 패널|side panel",
    Option.GalleryLightTheme to "浅色看图|밝은 뷰어|light viewer",
    Option.GalleryThumbLine to "缩略图条|아래 썸네일|filmstrip",
    Option.GalleryMultiView to "时间轴视图|타임라인|timeline",
    Option.GalleryVideoWallpaper to "视频壁纸|영상 배경화면|set video as wallpaper",
    Option.GalleryPlaybackSpeed to "倍速播放|배속|speed up video",
    Option.GalleryGif to "制作动图|움짤|make GIF",
    Option.GalleryLiveCreation to "实况创作|라이브 만들기|make live photo",
    Option.GalleryLiveEdit to "实况编辑|라이브 편집|edit live photo",
    Option.GalleryLiveSlow to "实况慢动作|슬로우|slow motion",
    Option.GalleryLive4k to "4K实况|고화질 라이브|4K live",
    Option.GalleryLiveCover to "实况封面|라이브 표지|cover frame",
    Option.GalleryLiveDuration to "实况时长|라이브 길이|live duration",
    Option.GalleryVideoToLive to "视频转实况|동영상을 라이브로|video to live photo",
    Option.GalleryRawEdit to "RAW调整|로우 편집|DNG",
    Option.GalleryLiveHeif to "实况格式|고효율 라이브|HEIC live",
    Option.AssistantNativeCircle to "圈选搜索|一圈即搜|圈定搜索|서클투서치|동그라미 검색|circle to search",

    // Athena
    Option.AthenaSwipeUp to
        "划卡后台保护|上划保活|VPN保活|前台服务保活|最近任务清理保护|Athena 7.0|swipe away protection|VPN keep alive|foreground service protection",

    // App Installer & Package Installer
    Option.AppDetailSkipScan to
        "跳过安装检测|跳过安全扫描|隐藏扫描卡片|免检测安装|skip installation checks|skip appdetail scan|설치 검사|보안 검사 건너뛰기",
    Option.AppDetailRemoveAds to
        "移除安装广告|安装器推荐|安装完成推荐|取消安装推荐|remove installation ads|installer recommendations|설치 화면 광고",
    Option.AppDetailHideCollectionNotice to
        "移除安装信息收集提醒|隐藏信息收集弹窗|安装隐私提示|hide collection reminder|collection notice|정보 수집 알림",
    Option.AppDetailBlockNetwork to
        "安装器禁止联网|安装器断网|离线安装|block installer network|disable appdetail network|설치 관리자 인터넷",
    Option.StdspAllowInstall to
        "阻止StdSP拦截|StdSP放行安装|StdSP Core|prevent stdsp blocking|설치 차단",
    Option.InstallerNativeUi to
        "原生安装器|Android原生安装界面|绕过客制化安装器|use native installer|stock package installer",
    Option.InstallerRedirect to
        "启用安装重定向|默认安装器|重定向APK安装|拦截卸载请求|拦截会话安装|redirect installations|default installer redirect|설치 프로그램 바꾸기|시스템 설치 관리자|PUI|InstallerX",

    // CorePatch
    Option.CorePatchDowngrade to
        "降级安装|覆盖安装旧版本|allow downgrade|bypass downgrade",
    Option.CorePatchMinSdk to
        "绕过最低SDK|忽略minSdk|bypass minSdk|minimum SDK check",
    Option.CorePatchVerification to
        "禁用签名验证|忽略APK修改|篡改应用安装|bypass verification|disable signature verification",
    Option.CorePatchResourceArsc to
        "resources.arsc对齐|4字节对齐|未对齐APK|bypass resource arsc|arsc alignment",
    Option.CorePatchDigest to
        "不同签名覆盖安装|禁用APK签名验证|bypass digest|reinstall different signature",
    Option.CorePatchExactSig to
        "禁用唯一签名匹配|分包不同签名|split APK signatures|exact signature match",
    Option.CorePatchPrevSig to
        "始终使用已装签名|沿用旧签名|use previous signatures|keep installed signature",
    Option.CorePatchHiddenApi to
        "系统应用隐藏API|非平台签名系统应用|allow hidden apis|hidden API whitelist",
    Option.CorePatchSharedUser to
        "绕过共享用户签名|sharedUserId|bypass shared user|shared user verification",
    Option.CorePatchDisableVerify to
        "禁用安装包验证代理|关闭Play保护验证|disable verification agent|Play Protect",
    Option.CorePatchBypassBlock to
        "绕过安装黑名单|安装禁止列表|bypass blocklist|installation blocklist",

    // App Market
    Option.AppMarketRegion to
        "软件商店换区|解除国家地区切换限制|应用商店地区限制|market region switch|bypass region restriction|앱 마켓 지역 제한|해외에서 앱 마켓",
    Option.AppMarketSplash to
        "软件商店开屏|商店启动推荐|跳过商店开屏|market launch splash|skip market splash",
    Option.AppMarketUpdate to
        "更新页推荐|应用更新列表推荐|hide update recommendations|market update page",
    Option.AppMarketDownload to
        "下载页推荐|下载管理推荐|hide download recommendations|market download page",
    Option.AppMarketMine to
        "我的页面推荐|商店我的页清理|hide mine recommendations|market my page|앱 마켓 광고|추천 앱 숨기기",
    Option.AppMarketSearchHome to
        "搜索首页推荐|热搜精选应用|hide search home recommendations|market search home",
    Option.AppMarketSearchResult to
        "搜索结果推荐|搜索推广卡片|hide search result recommendations|market search results",
    Option.AppMarketDetail to
        "应用详情推荐|同类应用推荐|猜你喜欢|hide app detail recommendations|market detail page",

    // Assistant
    Option.AssistantNativePower to
        "国际版智能助手|原生语音助手|手势条即圈即搜|Google镜头|Circle to Search|international smart assistant|Google Lens|전원 버튼 제미나이|브리노",
    Option.AssistantPowerChord to
        "国际版关机组合键|电源键加音量加|关机菜单快捷键|international power chord|power volume up|전원 음량 조합|전원 메뉴",
    Option.AssistantOkGoogle to
        "Hey Google|Ok Google|语音唤醒|Google助手热词|hotword wake up|Ok Google compatibility|헤이 구글|오케이 구글",
).filterKeys { it != Option.SideKey || Page.SideKey.available }
