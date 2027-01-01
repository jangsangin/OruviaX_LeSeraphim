package com.mi.oruviax.scopes

import android.app.Activity
import com.mi.oruviax.launcher.icons.methodsNamed
import com.mi.oruviax.seraphim.compat.ModernReflect
import java.util.Locale

// Names of the current market build. Its obfuscator uses Greek and Armenian letters.
private const val REGION = "com.heytap.mspsdk.regionv3."
private const val REGION_CHECKER = REGION + "impl.g"
private const val BODY = "\u037f"
private const val SET_CODE = "\u052f"
private const val SET_MESSAGE = "\u0588"
private const val MARKET = "com.heytap.market."
private const val MANAGE = MARKET + "appmanage.core.upgrade.upgrademgr."
private const val LAYER = "com.heytap.cdo.card.domain.dto.ViewLayerWrapDto"
private const val TABS = "com.heytap.cdo.client.detail.cn.app.tabcontent."
private const val DETAIL_VIEW = TABS + "detail.TabDetailContentView"
private const val RECOMMEND_VIEW = TABS + "recommend.TabRecommendContentView"
private const val SEARCH_HOME = MARKET + "search.core.fragment.home.SearchHomeCardAdapterPresenter"
private val LIST = List::class.java

/** Cards that advertise other apps. Codes come from the market's own card factory. */
internal enum class MarketCards(private val codes: Set<Int>, private val keys: Set<Int>, private val titles: List<String>) {
    // Popular searches, featured apps, popular collections, trending searches.
    SearchHome(setOf(40118, 40119, 100004, 100203), emptySet(), searchTitles),
    SearchResult(setOf(40118, 40119, 100004, 100203, 531, 40017, 40033, 40163, 100211), setOf(56432, 56433), searchTitles),
    Detail(setOf(173, 197, 40003, 40004, 40005, 40074), setOf(57963, 54067),
        searchTitles + listOf("同类推荐", "相似应用", "相关推荐", "你可能还喜欢", "猜你喜欢"));

    fun matches(code: Int?, key: Int?, title: String?): Boolean {
        if (code in codes || key in keys) return true
        val text = title?.replace(" ", "")?.lowercase(Locale.ROOT) ?: return false
        return titles.any(text::contains)
    }
}

private val searchTitles = listOf("人气热搜", "人气搜索", "人气精选", "精品推荐", "精品随心选", "潮流app尽在掌握",
    "本周热门", "热门app合集", "大家都在搜", "搜索结果页相关推荐")

/** The update and download pages have no cards of their own, so every card there is a recommendation. */
internal fun marketManagementPage(classNames: Sequence<String>) = classNames.any { name ->
    val simple = name.substringAfterLast('.')
    name.startsWith(MARKET + "appmanage.core.upgrade.") &&
        simple in setOf("AppUpdateFragment", "AppUpdateActivity", "UpdateListAdapter", "ExpUpdateListAdapter") ||
        name.startsWith(MARKET + "appmanage.core.download.") &&
        simple in setOf("DownloadManageFragment", "DownloadManageActivity", "DownloadListAdapter")
}

private fun read(owner: Any?, getter: String): Any? = owner?.let { runCatching { ModernReflect.callMethod(it, getter) }.getOrNull() }

private fun promoted(card: Any?, kind: MarketCards) = kind.matches((read(card, "getCode") as? Number)?.toInt(),
    (read(card, "getKey") as? Number)?.toInt(), read(card, "getTitle") as? String)

private fun AppHost.filter(cards: List<*>, where: String, remove: (Any?) -> Boolean): List<*> {
    val kept = cards.filterNot(remove)
    if (kept.size == cards.size) return cards
    note("removed ${cards.size - kept.size} cards: $where")
    return ArrayList(kept)
}

private fun AppHost.filterLayer(layer: Any?, where: String, remove: (Any?) -> Boolean) {
    // Search sends a second recommendation in the footer.
    for (part in listOf(layer, read(layer, "getViewFoot"))) {
        val cards = read(part, "getCards") as? List<*> ?: continue
        val kept = filter(cards, where, remove)
        if (kept !== cards) ModernReflect.callMethod(part, "setCards", kept)
    }
}

internal fun AppHost.marketOptions() {
    val clean = Option.MarketClean
    group("market splash", clean) {
        val splash = require("com.heytap.cdo.splash.domain.dto.v4.SplashDtoV4")
        val target = listOf("a.a.a.w4f", "a.a.a.zwe", "a.a.a.npf").firstNotNullOf { name ->
            type(name)?.declaredMethods?.singleOrNull { it.returnType == splash && it.parameterTypes.contentEquals(arrayOf(BOOL)) }
        }
        constant(target, clean, null)
    }
    group("market update and download pages", clean) { managementCards() }
    group("market search home", clean) {
        val submit = require(SEARCH_HOME).declaredMethods.single {
            it.returnType == UNIT && it.parameterCount == 2 && LIST.isAssignableFrom(it.parameterTypes[1])
        }
        guarded(submit, clean) { call ->
            val args = call.args.toTypedArray()
            (args[1] as? List<*>)?.let { cards -> args[1] = filter(cards, "search home") { promoted(it, MarketCards.SearchHome) } }
            call.proceed(args)
        }
    }
    group("market search results", clean) { searchResults() }
    group("market app details", clean) { detailCards() }
    group("market my page", clean) {
        val submit = require(MARKET + "mine.MineFragment").declaredMethods.single {
            it.returnType == UNIT && it.parameterTypes.contentEquals(arrayOf(require(LAYER), BOOL))
        }
        guarded(submit, clean) { call ->
            // The first card is the account and service header.
            val cards = read(call.getArg(0), "getCards") as? List<*>
            if (cards != null && cards.size > 1) ModernReflect.callMethod(call.getArg(0), "setCards", ArrayList(cards.take(1)))
            call.proceed()
        }
    }
    group("market service region", Option.MarketRegion) { regionSwitch() }
}

private fun AppHost.managementCards() {
    val clean = Option.MarketClean
    bind("market card processor") {
        val process = listOf("a.a.a.wo2", "a.a.a.sl2", "a.a.a.tk2", "a.a.a.xp2").firstNotNullOf { name ->
            type(name)?.declaredMethods?.singleOrNull { it.name == "processData" && it.parameterCount == 4 && LIST.isAssignableFrom(it.returnType) }
        }
        guarded(process, clean) { call ->
            val result = call.proceed()
            if (marketManagementPage(Thread.currentThread().stackTrace.asSequence().map { it.className })) emptyList<Any>()
            else (result as? List<*>)?.let { cards -> filter(cards, "card pipeline") { card ->
                MarketCards.SearchHome.matches((read(card, "getCode") as? Number)?.toInt(), null, null)
            } } ?: result
        }
    }
    val layer = require(LAYER)
    for (name in listOf("BaseRecyclerViewDownloadFragment", "BaseDownloadFragment")) bind("market $name") {
        val base = require(MANAGE + name)
        val response = base.declaredMethods.single {
            it.returnType == UNIT && it.parameterTypes.contentEquals(arrayOf(Any::class.java, layer, TEXT))
        }
        guarded(response, clean) { call ->
            val hierarchy = generateSequence(call.thisObject?.javaClass as Class<*>?) { it.superclass }.map { it.name }
            // Updates and downloads themselves come from local task models, not from this answer.
            if (marketManagementPage(hierarchy)) filterLayer(call.getArg(1), name) { true }
            call.proceed()
        }
        // The response callbacks can inline this small method.
        base.declaredClasses.flatMap { it.declaredMethods.toList() }.forEach(::deoptimize)
    }
    for (name in listOf("UpdateListAdapter", "ExpUpdateListAdapter")) bind("market $name") {
        guarded(exact(MANAGE + "recyclerview." + name, "addDataAndNotifyChanged", UNIT, LIST), clean) { call ->
            call.proceed(arrayOf(emptyList<Any>()))
        }
    }
}

private fun AppHost.searchResults() {
    val clean = Option.MarketClean
    val remove = { card: Any? -> promoted(card, MarketCards.SearchResult) }
    bind("market result responses") {
        val response = require("com.nearme.platform.loader.paging.e")
        val prefix = MARKET + "search.core.fragment.result."
        val targets = listOf("child.SearchResultRefreshControlLoader", "child.SearchResultDefaultChildPagingLoader", "group.b\$a")
            .mapNotNull { type(prefix + it) }.flatMap { owner -> owner.declaredMethods.filter { response in it.parameterTypes } }
        check(targets.isNotEmpty())
        for (target in targets) {
            val index = target.parameterTypes.indexOf(response)
            guarded(target, clean) { call ->
                filterLayer(read(call.getArg(index), BODY), "search result", remove)
                call.proceed()
            }
        }
    }
    bind("market result cards") {
        val presenter = require("com.heytap.cdo.client.cards.page.base.adapter.CardAdapterPresenter")
        val targets = presenter.methodsNamed("\u078e").filter { it.parameterCount > 1 }
        check(targets.isNotEmpty())
        for (target in targets) guarded(target, clean) { call ->
            val owner = call.thisObject
            if (owner != null && owner.javaClass.name != SEARCH_HOME &&
                read(cardAdapter(owner), "getContext")?.javaClass?.name == MARKET + "search.core.activity.SearchActivity")
                filterLayer(read(call.getArg(1), BODY), "search result", remove)
            call.proceed()
        }
    }
}

private fun cardAdapter(presenter: Any): Any? = generateSequence(presenter.javaClass as Class<*>?) { it.superclass }
    .firstNotNullOfOrNull { owner -> owner.declaredFields.firstOrNull { it.type.name == "com.heytap.card.api.listener.CardApiRecycleViewAdapter" } }
    ?.let { runCatching { it.isAccessible = true; it.get(presenter) }.getOrNull() }

private fun AppHost.detailCards() {
    val clean = Option.MarketClean
    val layer = require(LAYER)
    val remove = { card: Any? -> promoted(card, MarketCards.Detail) }
    bind("market detail response") {
        val response = require("com.nearme.platform.loader.network.d")
        val targets = require(TABS + "detail.TabDetailRepo").declaredMethods.filter { it.parameterTypes.firstOrNull() == response }
        check(targets.isNotEmpty())
        for (target in targets) guarded(target, clean) { call ->
            filterLayer(read(call.getArg(0), BODY), "app detail", remove)
            call.proceed()
        }
    }
    // The Recommend tab keeps its place and its animation, only its content is empty.
    bind("market detail recommend page") {
        val targets = require(RECOMMEND_VIEW).declaredMethods.filter { it.returnType == UNIT }.mapNotNull { method ->
            val payload = method.parameterTypes.singleOrNull()?.takeIf { it.name in setOf("a.a.a.sn2", "a.a.a.tm2", "a.a.a.zr2") }
            payload?.declaredMethods?.singleOrNull { it.parameterCount == 0 && it.returnType == layer }
                ?.let { getter -> method to getter.apply { isAccessible = true } }
        }
        check(targets.isNotEmpty())
        for ((target, getter) in targets) guarded(target, clean) { call ->
            filterLayer(call.getArg(0)?.let(getter::invoke), "detail recommend page") { true }
            call.proceed()
        }
    }
    bind("market detail submit") {
        val targets = require(DETAIL_VIEW).declaredMethods.filter { it.returnType == UNIT && layer in it.parameterTypes }
        check(targets.isNotEmpty())
        for (target in targets) {
            val index = target.parameterTypes.indexOf(layer)
            guarded(target, clean) { call ->
                filterLayer(call.getArg(index), "app detail", remove)
                call.proceed()
            }
        }
    }
    // Several asynchronous and cached paths meet only in the card adapter.
    bind("market detail cards") {
        val targets = listOf("com.heytap.card.api.listener.CardApiRecyclerViewAdapterProxy", "com.nearme.cards.adapter.RecyclerViewCardAdapter")
            .mapNotNull(::type).flatMap { it.methodsNamed("addDataAndNotifyChanged") }
            .filter { it.parameterCount == 1 && LIST.isAssignableFrom(it.parameterTypes[0]) }
        check(targets.isNotEmpty())
        for (target in targets) guarded(target, clean) { call ->
            val cards = call.getArg(0) as? List<*>
            val callers = Thread.currentThread().stackTrace.mapTo(HashSet()) { it.className }
            when {
                cards == null -> call.proceed()
                RECOMMEND_VIEW in callers -> call.proceed(arrayOf(ArrayList<Any?>()))
                DETAIL_VIEW in callers -> call.proceed(arrayOf(filter(cards, "detail cards", remove)))
                else -> call.proceed()
            }
        }
    }
}

private val regionCode = Regex("[A-Z]{2}")
internal fun marketRegion(value: Any?): String? = value?.toString()?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.matches(regionCode) }

private fun AppHost.regionSwitch() {
    val option = Option.MarketRegion
    val checker = require(REGION_CHECKER)
    val result = require(REGION + "c")
    fun allow(answer: Any, message: String): Any = answer.also {
        ModernReflect.callMethod(it, SET_CODE, 0)
        ModernReflect.callMethod(it, SET_MESSAGE, message)
    }
    bind("market region check") {
        val checks = checker.methodsNamed("\u0560").also { check(it.isNotEmpty()) }
        for (method in checks) guarded(method, option) { call ->
            val region = marketRegion(call.args.firstOrNull() as? String)
            if (region == null) call.proceed() else {
                note("allowed switch to $region")
                allow(ModernReflect.newInstance(result), "success")
            }
        }
    }
    // Compiled code can skip the small static check. Its answer always passes through this worker.
    bind("market region result") {
        val targets = require(REGION + "switcher.ui.fragment.SelectCountryFragment\$f").methodsNamed(BODY).also { check(it.isNotEmpty()) }
        for (method in targets) guarded(method, option) { call ->
            call.args.firstOrNull(result::isInstance)?.takeIf { read(it, "\u052e") != true }?.let {
                allow(it, "success")
                note("allowed switch at the result")
            }
            call.proceed()
        }
    }
    bind("market region rejection") {
        val runtimeType = require(REGION + "switcher.a")
        val manager = require(REGION + "switcher.ui.manager.a")
        val targets = require(REGION + "switcher.ui.activity.SwitchDialogTipsActivity").methodsNamed("onCreate").also { check(it.isNotEmpty()) }
        for (method in targets) after(method) { call, _ ->
            val activity = call.thisObject as? Activity ?: return@after
            val target = activity.intent?.getStringExtra("targetRegion")?.trim().orEmpty()
            if (!enabled(option) || target.isEmpty()) return@after
            val runtime = checkNotNull(ModernReflect.callStaticMethod(runtimeType, "\u052b"))
            val regions = ModernReflect.getObjectField(runtime, "\u0529") as? Map<*, *>
            val code = checkNotNull(marketRegion(regions?.entries?.firstOrNull { it.value?.toString() == target }?.key))
            val original = runCatching { ModernReflect.callStaticMethod(checker, "\u058f", activity) as? String }.getOrNull().orEmpty()
            val answer = allow(ModernReflect.newInstance(result), "User selected region")
            ModernReflect.callMethod(answer, "\u0560", hashMapOf("selectedRegionCode" to code,
                "selectedRegionName" to target, "originalRegion" to original))
            ModernReflect.callMethod(runtime, "\u052e", answer)
            ModernReflect.callStaticMethod(manager, "\u0528")
            ModernReflect.callMethod(runtime, "\u0528")
            note("continued a rejected switch to $code")
        }
    }
}
