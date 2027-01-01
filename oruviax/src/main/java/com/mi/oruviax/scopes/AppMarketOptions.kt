package com.mi.oruviax.scopes

import android.app.Activity
import android.util.Log
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.ArrayList
import java.util.HashMap
import java.util.Locale

private const val MARKET_TAG = "OruviaX-AppMarket"

internal object AppMarketCleanupRules {
    enum class Page { UPDATE, DOWNLOAD }

    const val LEGACY_ALL_KEY = "app_market_remove_recommendations"
    const val LEGACY_UPDATE_DOWNLOAD_KEY = "app_market_remove_update_download_recommendations"

    val searchHomeRecommendationCodes = setOf(40118, 40119, 100004, 100203)
    val searchResultRecommendationCodes = searchHomeRecommendationCodes + setOf(531, 40017, 40033, 40163, 100211)
    val searchResultRecommendationKeys = setOf(56432, 56433)
    val detailRecommendationCodes = setOf(173, 197, 40003, 40004, 40005, 40074)
    val detailRecommendationKeys = setOf(57963, 54067)

    val searchRecommendationMarkers = listOf(
        "人气热搜", "人气搜索", "人气精选", "精品推荐", "精品随心选",
        "潮流app尽在掌握", "本周热门", "热门app合集", "大家都在搜", "搜索结果页相关推荐",
    )
    val detailRecommendationMarkers = searchRecommendationMarkers + listOf(
        "同类推荐", "相似应用", "相关推荐", "你可能还喜欢", "猜你喜欢",
    )

    fun enabled(override: Boolean?, legacy: Boolean): Boolean = override ?: legacy

    fun page(classNames: Sequence<String>): Page? {
        for (name in classNames) {
            if (name.startsWith("com.heytap.market.appmanage.core.upgrade.") &&
                name.substringAfterLast('.') in setOf(
                    "AppUpdateFragment", "AppUpdateActivity", "UpdateListAdapter", "ExpUpdateListAdapter",
                )
            ) return Page.UPDATE
            if (name.startsWith("com.heytap.market.appmanage.core.download.") &&
                name.substringAfterLast('.') in setOf(
                    "DownloadManageFragment", "DownloadManageActivity", "DownloadListAdapter",
                )
            ) return Page.DOWNLOAD
        }
        return null
    }

    fun isSearchHomeRecommendation(code: Int?, title: String?): Boolean =
        code in searchHomeRecommendationCodes || containsMarker(title, searchRecommendationMarkers)

    fun isSearchResultRecommendation(code: Int?, key: Int?, title: String?): Boolean =
        code in searchResultRecommendationCodes || key in searchResultRecommendationKeys ||
            containsMarker(title, searchRecommendationMarkers)

    fun isDetailRecommendation(code: Int?, key: Int?, title: String?): Boolean =
        code in detailRecommendationCodes || key in detailRecommendationKeys ||
            containsMarker(title, detailRecommendationMarkers)

    fun containsMarker(title: String?, markers: List<String>): Boolean {
        val normalized = title?.replace(" ", "")?.lowercase(Locale.ROOT) ?: return false
        return markers.any { marker -> normalized.contains(marker.replace(" ", "").lowercase(Locale.ROOT)) }
    }
}

internal object AppMarketDexResolver {
    const val SPLASH_DTO_V4 = "com.heytap.cdo.splash.domain.dto.v4.SplashDtoV4"

    fun resolveSplash(dex: DexKitBridge): MethodData = dex.findMethod {
        matcher {
            returnType = SPLASH_DTO_V4
            paramTypes("boolean")
        }
    }.single { !Modifier.isAbstract(it.modifiers) }

    fun resolveCardDataProcessors(dex: DexKitBridge): List<MethodData> = dex.findMethod {
        matcher {
            name = "processData"
            returnType = "java.util.List"
            paramCount = 4
        }
    }.filter { !Modifier.isAbstract(it.modifiers) }
}

private const val REGION_CHECKER_CLASS = "com.heytap.mspsdk.regionv3.impl.g"
private const val REGION_RESULT_CLASS = "com.heytap.mspsdk.regionv3.c"
private const val COUNTRY_SWITCH_WORKER_CLASS =
    "com.heytap.mspsdk.regionv3.switcher.ui.fragment.SelectCountryFragment\$f"
private const val SWITCH_TIPS_ACTIVITY_CLASS =
    "com.heytap.mspsdk.regionv3.switcher.ui.activity.SwitchDialogTipsActivity"
private const val SWITCH_RUNTIME_CLASS = "com.heytap.mspsdk.regionv3.switcher.a"
private const val SWITCH_UI_MANAGER_CLASS = "com.heytap.mspsdk.regionv3.switcher.ui.manager.a"
private const val CARD_ADAPTER_PRESENTER_CLASS =
    "com.heytap.cdo.client.cards.page.base.adapter.CardAdapterPresenter"
private const val CARD_API_ADAPTER_CLASS = "com.heytap.card.api.listener.CardApiRecycleViewAdapter"
private const val SEARCH_ACTIVITY_CLASS = "com.heytap.market.search.core.activity.SearchActivity"
private const val SEARCH_HOME_ADAPTER_PRESENTER_CLASS =
    "com.heytap.market.search.core.fragment.home.SearchHomeCardAdapterPresenter"
private val SEARCH_RESULT_RESPONSE_CLASSES = listOf(
    "com.heytap.market.search.core.fragment.result.child.SearchResultRefreshControlLoader",
    "com.heytap.market.search.core.fragment.result.child.SearchResultDefaultChildPagingLoader",
    "com.heytap.market.search.core.fragment.result.group.b\$a",
)
private const val PAGING_RESPONSE_CLASS = "com.nearme.platform.loader.paging.e"
private const val NETWORK_RESPONSE_CLASS = "com.nearme.platform.loader.network.d"
private const val DETAIL_CONTENT_VIEW_CLASS =
    "com.heytap.cdo.client.detail.cn.app.tabcontent.detail.TabDetailContentView"
private const val DETAIL_RECOMMEND_CONTENT_VIEW_CLASS =
    "com.heytap.cdo.client.detail.cn.app.tabcontent.recommend.TabRecommendContentView"
private const val DETAIL_REPO_CLASS =
    "com.heytap.cdo.client.detail.cn.app.tabcontent.detail.TabDetailRepo"
private val DETAIL_CARD_ADAPTER_CLASSES = listOf(
    "com.heytap.card.api.listener.CardApiRecyclerViewAdapterProxy",
    "com.nearme.cards.adapter.RecyclerViewCardAdapter",
)
private const val MINE_FRAGMENT_CLASS = "com.heytap.market.mine.MineFragment"
private const val VIEW_LAYER_WRAP_DTO_CLASS = "com.heytap.cdo.card.domain.dto.ViewLayerWrapDto"
private const val MANAGEMENT_PREFIX = "com.heytap.market.appmanage.core.upgrade.upgrademgr."
private val MANAGEMENT_FRAGMENTS = listOf("BaseRecyclerViewDownloadFragment", "BaseDownloadFragment")
private val MANAGEMENT_ADAPTERS = listOf("UpdateListAdapter", "ExpUpdateListAdapter")

internal fun AppHost.appMarketOptions() {
    group("app market region bypass", Option.AppMarketRegion) {
        installMarketRegion()
    }
    group("app market splash recommendations", Option.AppMarketSplash) {
        val data = AppMarketDexResolver.resolveSplash(symbols.dex)
        val target = reflect(data)
        guarded(target, Option.AppMarketSplash) { null }
        callers(data, depth = 1)
    }
    group(
        "app market management recommendations",
        Option.AppMarketUpdate,
        Option.AppMarketDownload,
        Option.AppMarketSearchHome,
    ) {
        installMarketCardProcessor()
        installMarketManagement()
    }
    group("app market search home recommendations", Option.AppMarketSearchHome) {
        installMarketSearchHome()
    }
    group("app market search result recommendations", Option.AppMarketSearchResult) {
        installMarketSearchResult()
    }
    group("app market detail recommendations", Option.AppMarketDetail) {
        installMarketDetail()
    }
    group("app market mine recommendations", Option.AppMarketMine) {
        installMarketMine()
    }
}

private fun AppHost.installMarketRegion() {
    val checkerClass = require(REGION_CHECKER_CLASS)
    val resultClass = require(REGION_RESULT_CLASS)
    val resultCtor = resultClass.getDeclaredConstructor().apply { isAccessible = true }
    val setCode = resultClass.declaredMethods.singleOrNull {
        !it.isBridge && it.returnType == UNIT && it.parameterTypes.contentEquals(arrayOf(INT))
    }?.apply { isAccessible = true } ?: checkNotNull(resultClass.method("\u052f", INT))
    val setMessage = resultClass.declaredMethods.singleOrNull {
        !it.isBridge && it.returnType == UNIT && it.parameterTypes.contentEquals(arrayOf(TEXT))
    }?.apply { isAccessible = true } ?: checkNotNull(resultClass.method("\u0588", TEXT))
    val setExtras = resultClass.declaredMethods.singleOrNull {
        !it.isBridge && it.returnType == UNIT && it.parameterTypes.contentEquals(arrayOf(HashMap::class.java))
    }?.apply { isAccessible = true } ?: checkNotNull(resultClass.method("\u0560", HashMap::class.java))
    val isAllowed = resultClass.declaredMethods.singleOrNull {
        !it.isBridge && it.returnType == BOOL && it.parameterCount == 0
    }?.apply { isAccessible = true } ?: checkNotNull(resultClass.method("\u052e"))

    val checkerMethod = checkerClass.declaredMethods.singleOrNull {
        !it.isBridge && it.returnType == resultClass && it.parameterTypes.contentEquals(arrayOf(TEXT))
    } ?: checkNotNull(checkerClass.method("\u0560", TEXT))

    guarded(checkerMethod, Option.AppMarketRegion) { call ->
        val region = (call.args.firstOrNull() as? String)?.trim()?.uppercase(Locale.ROOT)
        if (region == null || !region.matches(Regex("[A-Z]{2}"))) return@guarded call.proceed()
        val success = resultCtor.newInstance()
        setCode.invoke(success, 0)
        setMessage.invoke(success, "success")
        Log.i(MARKET_TAG, "Allowed service-region switch to $region")
        success
    }

    type(COUNTRY_SWITCH_WORKER_CLASS)?.let { workerClass ->
        val targets = workerClass.declaredMethods.filter {
            !it.isBridge && it.parameterTypes.contains(resultClass)
        }
        for (target in targets) {
            around(target) { call ->
                if (enabled(Option.AppMarketRegion)) {
                    val result = call.args.firstOrNull { resultClass.isInstance(it) }
                    if (result != null) {
                        val alreadyAllowed = runCatching { isAllowed.invoke(result) == true }.getOrDefault(false)
                        if (!alreadyAllowed) {
                            runCatching {
                                setCode.invoke(result, 0)
                                setMessage.invoke(result, "success")
                            }
                        }
                    }
                }
                call.proceed()
            }
        }
    }

    val tipsClass = type(SWITCH_TIPS_ACTIVITY_CLASS) ?: return
    val runtimeClass = type(SWITCH_RUNTIME_CLASS) ?: return
    val managerClass = type(SWITCH_UI_MANAGER_CLASS) ?: return

    val getRuntime = runtimeClass.declaredMethods.singleOrNull {
        !it.isBridge && Modifier.isStatic(it.modifiers) && it.parameterCount == 0 && it.returnType == runtimeClass
    }?.apply { isAccessible = true } ?: runtimeClass.method("\u052b")
    val deliverResult = runtimeClass.declaredMethods.singleOrNull {
        !it.isBridge && it.returnType == UNIT && it.parameterTypes.contentEquals(arrayOf(resultClass))
    }?.apply { isAccessible = true } ?: runtimeClass.method("\u052e", resultClass)
    val clearRuntime = runtimeClass.declaredMethods.singleOrNull {
        !it.isBridge && !Modifier.isStatic(it.modifiers) && it.returnType == UNIT && it.parameterCount == 0
    }?.apply { isAccessible = true } ?: runtimeClass.method("\u0528")
    val closeDialogs = managerClass.declaredMethods.singleOrNull {
        !it.isBridge && Modifier.isStatic(it.modifiers) && it.returnType == UNIT && it.parameterCount == 0
    }?.apply { isAccessible = true } ?: managerClass.method("\u0528")
    val getOriginalRegion = checkerClass.declaredMethods.singleOrNull {
        !it.isBridge && Modifier.isStatic(it.modifiers) && it.returnType == TEXT &&
            it.parameterTypes.contentEquals(arrayOf(android.content.Context::class.java))
    }?.apply { isAccessible = true } ?: checkerClass.method("\u058f", android.content.Context::class.java)
    val regionMapField = runtimeClass.declaredFields.firstOrNull {
        !Modifier.isStatic(it.modifiers) && Map::class.java.isAssignableFrom(it.type)
    }?.apply { isAccessible = true } ?: runtimeClass.field("\u0529")

    if (getRuntime == null || deliverResult == null || clearRuntime == null || closeDialogs == null || regionMapField == null) {
        return
    }
    tipsClass.declaredMethods.filter { !it.isBridge && it.name == "onCreate" }.forEach { onCreate ->
        after(onCreate) { call, _ ->
            if (!enabled(Option.AppMarketRegion)) return@after
            val activity = call.thisObject as? Activity ?: return@after
            val targetName = activity.intent?.getStringExtra("targetRegion")?.trim()
                ?.takeIf { it.isNotEmpty() } ?: return@after
            runCatching {
                val runtime = getRuntime.invoke(null) ?: return@runCatching
                val regions = regionMapField.get(runtime) as? Map<*, *>
                val targetCode = regions?.entries?.firstOrNull { (_, name) -> name?.toString() == targetName }
                    ?.key?.toString()?.trim()?.uppercase(Locale.ROOT)
                    ?.takeIf { it.matches(Regex("[A-Z]{2}")) } ?: return@runCatching
                val originalRegion = runCatching { getOriginalRegion?.invoke(null, activity) as? String }.getOrNull().orEmpty()
                val success = resultCtor.newInstance()
                setCode.invoke(success, 0)
                setMessage.invoke(success, "User selected region")
                setExtras.invoke(
                    success,
                    HashMap<String, String>().apply {
                        put("selectedRegionCode", targetCode)
                        put("selectedRegionName", targetName)
                        put("originalRegion", originalRegion)
                    },
                )
                deliverResult.invoke(runtime, success)
                closeDialogs.invoke(null)
                clearRuntime.invoke(runtime)
                Log.i(MARKET_TAG, "Resumed native switch flow for region $targetCode")
            }.onFailure { Log.w(MARKET_TAG, "Failed to resume rejected region switch", it) }
        }
    }
}

private fun AppHost.installMarketCardProcessor() {
    val processors = AppMarketDexResolver.resolveCardDataProcessors(symbols.dex)
    check(processors.isNotEmpty()) { "App Market processData methods not found" }
    for (data in processors) {
        val target = reflect(data)
        around(target) { call ->
            val result = call.proceed()
            val hideUpdate = enabled(Option.AppMarketUpdate)
            val hideDownload = enabled(Option.AppMarketDownload)
            val hideSearchHome = enabled(Option.AppMarketSearchHome)
            if (!hideUpdate && !hideDownload && !hideSearchHome) return@around result

            if (hideUpdate || hideDownload) {
                val page = AppMarketCleanupRules.page(
                    Thread.currentThread().stackTrace.asSequence().map { it.className },
                )
                if ((page == AppMarketCleanupRules.Page.UPDATE && hideUpdate) ||
                    (page == AppMarketCleanupRules.Page.DOWNLOAD && hideDownload)
                ) return@around emptyList<Any>()
            }
            if (hideSearchHome && result is List<*>) {
                val filtered = result.filterNot { card ->
                    marketCardCode(card) in AppMarketCleanupRules.searchHomeRecommendationCodes
                }
                if (filtered.size != result.size) return@around ArrayList(filtered)
            }
            result
        }
    }
}

private fun AppHost.installMarketManagement() {
    MANAGEMENT_FRAGMENTS.forEach { name ->
        val base = type(MANAGEMENT_PREFIX + name) ?: return@forEach
        val target = base.declaredMethods.singleOrNull { method ->
            !method.isBridge && method.returnType == UNIT &&
                method.parameterTypes.map { it.name } == listOf("java.lang.Object", VIEW_LAYER_WRAP_DTO_CLASS, "java.lang.String")
        } ?: return@forEach
        around(target) { call ->
            val fragment = call.thisObject
            if (fragment != null) {
                val hierarchy = generateSequence(fragment.javaClass as Class<*>?) { it.superclass }.map { it.name }
                val page = AppMarketCleanupRules.page(hierarchy)
                val active = when (page) {
                    AppMarketCleanupRules.Page.UPDATE -> enabled(Option.AppMarketUpdate)
                    AppMarketCleanupRules.Page.DOWNLOAD -> enabled(Option.AppMarketDownload)
                    null -> false
                }
                if (active) {
                    call.args.getOrNull(1)?.let { dto -> filterMarketViewLayer(dto) { true } }
                }
            }
            call.proceed()
        }
        base.declaredClasses.flatMap { it.declaredMethods.toList() }.forEach { caller ->
            if (!caller.isBridge && !Modifier.isAbstract(caller.modifiers)) deoptimize(caller)
        }
    }

    MANAGEMENT_ADAPTERS.forEach { name ->
        val adapter = type(MANAGEMENT_PREFIX + "recyclerview." + name) ?: return@forEach
        val target = adapter.declaredMethods.singleOrNull { method ->
            !method.isBridge && method.name == "addDataAndNotifyChanged" &&
                method.parameterTypes.contentEquals(arrayOf(List::class.java))
        } ?: return@forEach
        around(target) { call ->
            if (enabled(Option.AppMarketUpdate)) {
                val args = call.args.toTypedArray()
                args[0] = emptyList<Any>()
                call.proceed(args)
            } else {
                call.proceed()
            }
        }
    }
}

private fun AppHost.installMarketSearchHome() {
    val presenter = require(SEARCH_HOME_ADAPTER_PRESENTER_CLASS)
    val target = presenter.declaredMethods.single { method ->
        !method.isBridge && method.returnType == UNIT &&
            method.parameterCount == 2 && List::class.java.isAssignableFrom(method.parameterTypes[1])
    }
    guarded(target, Option.AppMarketSearchHome) { call ->
        val cards = call.args.getOrNull(1) as? List<*> ?: return@guarded call.proceed()
        val filtered = filterMarketCards(cards) { card ->
            AppMarketCleanupRules.isSearchHomeRecommendation(marketCardCode(card), marketCardTitle(card))
        }
        if (filtered === cards) call.proceed() else {
            val args = call.args.toTypedArray()
            args[1] = filtered
            call.proceed(args)
        }
    }
}

private fun AppHost.installMarketSearchResult() {
    val pagingResponse = type(PAGING_RESPONSE_CLASS)
    val responseDataGetter = resolveResponseDataGetter(pagingResponse)

    if (pagingResponse != null && responseDataGetter != null) {
        for (className in SEARCH_RESULT_RESPONSE_CLASSES) {
            val owner = type(className) ?: continue
            owner.declaredMethods.filter { !it.isBridge && it.parameterTypes.contains(pagingResponse) }.forEach { method ->
                around(method) { call ->
                    if (enabled(Option.AppMarketSearchResult)) {
                        val response = call.args.firstOrNull { pagingResponse.isInstance(it) }
                        val dto = response?.let { runCatching { responseDataGetter.invoke(it) }.getOrNull() }
                        if (dto != null) {
                            filterMarketViewLayer(dto) { card ->
                                AppMarketCleanupRules.isSearchResultRecommendation(
                                    marketCardCode(card),
                                    marketCardKey(card),
                                    marketCardTitle(card),
                                )
                            }
                        }
                    }
                    call.proceed()
                }
            }
        }
    }

    val presenter = require(CARD_ADAPTER_PRESENTER_CLASS)
    val targets = presenter.declaredMethods.filter { method ->
        !method.isBridge && method.returnType == UNIT &&
            method.parameterCount == 2 &&
            (pagingResponse != null && method.parameterTypes[1] == pagingResponse)
    }.ifEmpty {
        presenter.declaredMethods.filter { !it.isBridge && it.name == "\u078e" }
    }
    check(targets.isNotEmpty()) { "CardAdapterPresenter response boundary not found" }
    val dataGetter = responseDataGetter ?: resolveResponseDataGetter(type(NETWORK_RESPONSE_CLASS))
    for (target in targets) {
        around(target) { call ->
            if (enabled(Option.AppMarketSearchResult) && dataGetter != null) {
                val instance = call.thisObject
                if (instance != null && instance.javaClass.name != SEARCH_HOME_ADAPTER_PRESENTER_CLASS) {
                    val context = findMarketAdapterContext(instance)
                    if (context?.javaClass?.name == SEARCH_ACTIVITY_CLASS) {
                        val response = call.args.getOrNull(1)
                        val dto = response?.let { runCatching { dataGetter.invoke(it) }.getOrNull() }
                        if (dto != null) {
                            filterMarketViewLayer(dto) { card ->
                                AppMarketCleanupRules.isSearchResultRecommendation(
                                    marketCardCode(card),
                                    marketCardKey(card),
                                    marketCardTitle(card),
                                )
                            }
                        }
                    }
                }
            }
            call.proceed()
        }
    }
}

private fun AppHost.installMarketDetail() {
    val dtoClass = require(VIEW_LAYER_WRAP_DTO_CLASS)
    val networkResponse = type(NETWORK_RESPONSE_CLASS)
    val dataGetter = resolveResponseDataGetter(networkResponse)

    if (networkResponse != null && dataGetter != null) {
        type(DETAIL_REPO_CLASS)?.declaredMethods
            ?.filter { !it.isBridge && it.parameterTypes.firstOrNull() == networkResponse }
            ?.forEach { method ->
                around(method) { call ->
                    if (enabled(Option.AppMarketDetail)) {
                        val response = call.args.firstOrNull()
                        val dto = response?.let { runCatching { dataGetter.invoke(it) }.getOrNull() }
                        if (dto != null) {
                            filterMarketViewLayer(dto) { card ->
                                AppMarketCleanupRules.isDetailRecommendation(
                                    marketCardCode(card),
                                    marketCardKey(card),
                                    marketCardTitle(card),
                                )
                            }
                        }
                    }
                    call.proceed()
                }
            }
    }

    type(DETAIL_RECOMMEND_CONTENT_VIEW_CLASS)?.let { recommendView ->
        recommendView.declaredMethods.mapNotNull { method ->
            if (method.isBridge || method.returnType != UNIT || method.parameterCount != 1) return@mapNotNull null
            val payload = method.parameterTypes[0]
            if (payload.isPrimitive || payload == dtoClass || payload.name.startsWith("android.") || payload.name.startsWith("java.")) {
                return@mapNotNull null
            }
            val getter = payload.declaredMethods.singleOrNull {
                !it.isBridge && it.parameterCount == 0 && it.returnType == dtoClass
            }?.apply { isAccessible = true } ?: return@mapNotNull null
            method to getter
        }.forEach { (method, getter) ->
            around(method) { call ->
                if (enabled(Option.AppMarketDetail)) {
                    val payload = call.args.firstOrNull()
                    val dto = payload?.let { runCatching { getter.invoke(it) }.getOrNull() }
                    if (dto != null) filterMarketViewLayer(dto) { true }
                }
                call.proceed()
            }
        }
    }

    DETAIL_CARD_ADAPTER_CLASSES.forEach { className ->
        type(className)?.declaredMethods?.filter {
            !it.isBridge && it.name == "addDataAndNotifyChanged" &&
                it.parameterCount == 1 && List::class.java.isAssignableFrom(it.parameterTypes[0])
        }?.forEach { method ->
            around(method) { call ->
                if (!enabled(Option.AppMarketDetail)) return@around call.proceed()
                val stack = Thread.currentThread().stackTrace
                val fromRecommend = stack.any { it.className == DETAIL_RECOMMEND_CONTENT_VIEW_CLASS }
                if (fromRecommend) {
                    val args = call.args.toTypedArray()
                    args[0] = ArrayList<Any?>()
                    return@around call.proceed(args)
                }
                val fromDetail = stack.any { it.className == DETAIL_CONTENT_VIEW_CLASS }
                if (!fromDetail) return@around call.proceed()
                val cards = call.args.firstOrNull() as? List<*> ?: return@around call.proceed()
                val filtered = filterMarketCards(cards) { card ->
                    AppMarketCleanupRules.isDetailRecommendation(
                        marketCardCode(card),
                        marketCardKey(card),
                        marketCardTitle(card),
                    )
                }
                if (filtered === cards) call.proceed() else {
                    val args = call.args.toTypedArray()
                    args[0] = filtered
                    call.proceed(args)
                }
            }
        }
    }

    type(DETAIL_CONTENT_VIEW_CLASS)?.declaredMethods
        ?.filter { !it.isBridge && it.returnType == UNIT && it.parameterTypes.contains(dtoClass) }
        ?.forEach { method ->
            around(method) { call ->
                if (enabled(Option.AppMarketDetail)) {
                    val dto = call.args.firstOrNull { dtoClass.isInstance(it) }
                    if (dto != null) {
                        filterMarketViewLayer(dto) { card ->
                            AppMarketCleanupRules.isDetailRecommendation(
                                marketCardCode(card),
                                marketCardKey(card),
                                marketCardTitle(card),
                            )
                        }
                    }
                }
                call.proceed()
            }
        }
}

private fun AppHost.installMarketMine() {
    val mine = require(MINE_FRAGMENT_CLASS)
    val dtoClass = require(VIEW_LAYER_WRAP_DTO_CLASS)
    val target = mine.declaredMethods.single { method ->
        !method.isBridge && method.returnType == UNIT &&
            method.parameterTypes.contentEquals(arrayOf(dtoClass, BOOL))
    }
    around(target) { call ->
        if (enabled(Option.AppMarketMine)) {
            val dto = call.args.firstOrNull()
            if (dto != null) {
                runCatching {
                    val getCards = dto.javaClass.method("getCards") ?: return@runCatching
                    val setCards = dto.javaClass.method("setCards", List::class.java) ?: return@runCatching
                    val cards = getCards.invoke(dto) as? List<*> ?: return@runCatching
                    if (cards.size > 1) setCards.invoke(dto, ArrayList(cards.take(1)))
                }
            }
        }
        call.proceed()
    }
}

private fun resolveResponseDataGetter(clazz: Class<*>?): Method? {
    var owner = clazz
    while (owner != null && owner != Any::class.java) {
        owner.declaredMethods.singleOrNull {
            !it.isBridge && !Modifier.isStatic(it.modifiers) &&
                it.parameterCount == 0 && it.returnType == Any::class.java
        }?.let { return it.apply { isAccessible = true } }
        owner.method("\u037f")?.let { return it }
        owner = owner.superclass
    }
    return null
}

private fun findMarketAdapterContext(presenter: Any): Any? {
    var owner: Class<*>? = presenter.javaClass
    while (owner != null && owner != Any::class.java) {
        val adapterField = owner.declaredFields.firstOrNull { it.type.name == CARD_API_ADAPTER_CLASS }
        if (adapterField != null) {
            return runCatching {
                adapterField.isAccessible = true
                val adapter = adapterField.get(presenter) ?: return@runCatching null
                adapter.javaClass.method("getContext")?.invoke(adapter)
            }.getOrNull()
        }
        owner = owner.superclass
    }
    return null
}

private fun AppHost.filterMarketViewLayer(dto: Any, shouldRemove: (Any?) -> Boolean) {
    val getCards = dto.javaClass.method("getCards")
    val setCards = dto.javaClass.method("setCards", List::class.java)
    if (getCards != null && setCards != null) {
        val cards = runCatching { getCards.invoke(dto) as? List<*> }.getOrNull()
        if (cards != null) {
            val filtered = filterMarketCards(cards, shouldRemove)
            if (filtered !== cards) runCatching { setCards.invoke(dto, filtered) }
        }
    }
    val foot = runCatching { dto.javaClass.method("getViewFoot")?.invoke(dto) }.getOrNull() ?: return
    val footGet = foot.javaClass.method("getCards") ?: return
    val footSet = foot.javaClass.method("setCards", List::class.java) ?: return
    val footCards = runCatching { footGet.invoke(foot) as? List<*> }.getOrNull() ?: return
    val filteredFoot = filterMarketCards(footCards, shouldRemove)
    if (filteredFoot !== footCards) runCatching { footSet.invoke(foot, filteredFoot) }
}

private fun AppHost.filterMarketCards(cards: List<*>, shouldRemove: (Any?) -> Boolean): List<*> {
    var removed = false
    val kept = ArrayList<Any?>(cards.size)
    for (card in cards) {
        if (shouldRemove(card)) removed = true else kept.add(card)
    }
    if (removed) note("removed ${cards.size - kept.size} of ${cards.size} market cards")
    return if (removed) kept else cards
}

private fun marketCardInt(card: Any?, name: String): Int? = card?.let {
    runCatching { (it.javaClass.method(name)?.invoke(it) as? Number)?.toInt() }.getOrNull()
}

private fun marketCardCode(card: Any?): Int? = marketCardInt(card, "getCode")
private fun marketCardKey(card: Any?): Int? = marketCardInt(card, "getKey")
private fun marketCardTitle(card: Any?): String? = card?.let {
    runCatching { it.javaClass.method("getTitle")?.invoke(it) as? String }.getOrNull()
}
