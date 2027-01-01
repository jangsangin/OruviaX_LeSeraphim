package com.mi.oruviax.scopes

import com.mi.oruviax.launcher.layout.LayoutSymbols
import org.luckypray.dexkit.result.MethodData

internal const val BROWSER = Hosts.Browser + "."
private const val BASE = BROWSER + "platform.settings.BaseSettings"
private const val WEB_ADS = "key_block_advertisement"
private const val TOAST = "key_block_advertisement_toast"
private const val PUSH = "checkOpenPushPermissionDialog allSceneUserDialogCount=%s"

internal data class BrowserFlag(val key: String, val option: Option, val value: Boolean)

internal val browserFlags = listOf(
    BrowserFlag("pref_setting_simple_mode", Option.BrowserSimpleMode, true),
    BrowserFlag("pref.key.advertisement.splash", Option.BrowserRemoveAds, false),
    BrowserFlag("pref.key.advertisement.iflow", Option.BrowserRemoveAds, false),
    BrowserFlag("pref.key.advertisement.shake", Option.BrowserRemoveAds, false),
    BrowserFlag(WEB_ADS, Option.BrowserWebAdblock, true),
    BrowserFlag(TOAST, Option.BrowserHideAdblockToast, false),
    BrowserFlag("preference.key.video_floating_hint", Option.BrowserHideVideoGuide, false),
    BrowserFlag("preference.key.video_slide_left_guide", Option.BrowserHideVideoGuide, false),
    BrowserFlag("pref_key_mix_auto_play_guide_shown", Option.BrowserHideVideoGuide, true),
    BrowserFlag(PUSH, Option.BrowserHidePushGuide, false)
)

private fun MethodData.isBrowserFlag() = className == BASE && paramCount == 0 && returnTypeName == "boolean"

internal fun LayoutSymbols.browserFlagTarget(key: String): MethodData {
    val matches = find(key).filter { key in it.usingStrings }
    if (key == PUSH) return matches.single { it.paramCount == 4 && it.returnTypeName == "boolean" }
    val raw = matches.single { it.isBrowserFlag() }
    // Override the final reader where the browser caches preferences. Changing
    // the initializer instead would leave the cache stale after a live toggle.
    return when (key) {
        WEB_ADS -> find("isBlockAdvertisementEnabled: %b")
            .filter { it.className == BROWSER + "api.webpage.web.q" }
            .flatMap { it.invokes }.filter { it.isBrowserFlag() }
            .distinctBy { it.descriptor }.singleOrNull() ?: raw
        TOAST -> {
            // In 40.10.23/27 the first branch in this listener refreshes the
            // toast field. V1, a getter on old builds, now controls video hints.
            val listener = matches.singleOrNull {
                it.className == BASE && it.name == "onSharedPreferenceChanged" &&
                    it.usingStrings.firstOrNull() == key &&
                    it.invokes.firstOrNull { call -> call.isBrowserFlag() }?.descriptor == raw.descriptor
            }
            val state = listener?.usingFields?.firstOrNull { it.field.className == BASE }?.field
            state?.readers?.singleOrNull {
                it.isBrowserFlag() && it.usingFields.size == 1 && it.invokes.isEmpty()
            } ?: raw
        }
        else -> raw
    }
}

internal const val BROWSER_MANAGER = BROWSER + "trait.tab.BottomTabManager"
internal const val BROWSER_DEFAULT = BROWSER + "platform.settings.DefaultTabSetting"
internal const val BROWSER_HOME = BROWSER + "main.home.normal.NormalHome"

internal object BrowserTabs {
    fun alternative(id: Int?) = id == 4 || id == 9

    fun <T> visible(tabs: List<T>, ids: List<Int?>, home: Boolean, video: Boolean, novel: Boolean): List<T> {
        if (tabs.size != ids.size) return tabs
        val canHideHome = home && ids.any(::alternative)
        val visible = tabs.filterIndexed { index, _ ->
            when (ids[index]) {
                1 -> !canHideHome
                2 -> !video
                5, 8 -> !novel
                else -> true
            }
        }
        return if (visible.isEmpty() || visible.size == tabs.size) tabs else visible
    }
}

internal const val BROWSER_ENGINES = BROWSER + "search.impl.engine.DefaultSearchEngines"
internal const val BROWSER_ENGINE = BROWSER + "api.search.engine.c"
internal const val BROWSER_CHANNELS = BROWSER + "ai.page.multi.ui.channel.MultiSearchTabLayout"
internal const val BROWSER_MULTI = BROWSER + "ai.page.multi.MultiSearchInnerPage"

internal object BrowserSearch {
    val keys = listOf("bing_ov", "google", "baidu")
    val channels = listOf("baidu", "bing_ov", "google")

    fun current(key: String?) = key?.takeIf { it in keys } ?: keys.first()
    fun channel(key: String?, index: Int?) = key?.takeIf { it in channels }
        ?: index?.takeIf { it == 1 || it == 2 }?.let(channels::get)
}

private const val MY = BROWSER + "usercenter.my."
private const val AI = BROWSER + "ai.page.ai."
internal const val BROWSER_PROFILE = MY + "MyProfileView"
internal const val BROWSER_ACCOUNT = "com.platform.sdk.center.widget.HeyTapAccountInfoView"
internal const val BROWSER_HOME_PREFERENCES = BROWSER + "settings.homepage.HomeTabPreferenceFragment"
internal const val BROWSER_VISION = AI + "vision.AiVisionMainViewContainer"
internal const val BROWSER_AGENT = AI + "vision.agent.b"

internal val browserWidgets = mapOf(
    MY + "MyProfileBrowserFunctionContainer" to Option.BrowserHideMyFunctions,
    MY + "DefaultFunctionContainer" to Option.BrowserHideMyNight,
    MY + "banner.MyProfileBanners" to Option.BrowserHideMyCard,
    MY + "bookshelf.MyBookshelfHistoryCard" to Option.BrowserHideMyNovel,
    MY + "documentation.MyDocCard" to Option.BrowserHideMyTools,
    BROWSER + "download.ui.downloadlist.view.StorageCleanView" to Option.BrowserHideDlClean,
    AI + "view.AiQueryButtonView" to Option.BrowserHideAiInput
)
