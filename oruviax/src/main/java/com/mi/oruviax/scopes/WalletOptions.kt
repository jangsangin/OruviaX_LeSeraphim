package com.mi.oruviax.scopes

import android.content.Context
import android.widget.RelativeLayout
import com.mi.oruviax.launcher.icons.Call
import java.lang.reflect.Method
import java.util.WeakHashMap

internal object WalletMethodBindings {
    fun feed(loader: ClassLoader): Pair<Method, Method>? {
        val base = loader.loadClass(WalletTargets.BASE)
        val factory = loader.loadClass(WalletTargets.BASE + "\$c")
        return listOf("r0" to "gf.t", "q0" to "if.t").firstNotNullOfOrNull { (name, row) ->
            val register = base.declares(name, base, INT, factory) ?: return@firstNotNullOfOrNull null
            val getType = runCatching { loader.loadClass(row).getMethod("f") }.getOrNull()
                ?.takeIf { it.returnType == INT } ?: return@firstNotNullOfOrNull null
            register to getType
        }
    }

    fun method(owner: Class<*>, current: String, legacy: String, vararg parameters: Class<*>): Method =
        checkNotNull(owner.declares(current, UNIT, *parameters) ?: owner.declares(legacy, UNIT, *parameters)) {
            "${owner.name}.$current/$legacy"
        }
}

/** installPending can run once per preference callback. Keep only one observer per process. */
private object WalletRuntime {
    private var initialized = false
    private val views by lazy { WalletViews() }

    @Synchronized fun attach(host: AppHost) {
        if (initialized) return
        initialized = true
        // Both the card catalogue and the adapter's row-type registry must see the first binding.
        host.bind("wallet artwork") { WalletImages(host).install() }
        host.bindFeature("wallet feed adapters", Option.WalletFeed) { host.walletFeed() }
    }

    fun views(host: AppHost) = views.install(host)
}

internal fun AppHost.walletOptions() {
    WalletRuntime.attach(this)
    group("wallet campaigns", Option.WalletMarketing) {
        constant(exact(WalletTargets.MARKETING, "G", BOOL, Context::class.java, TEXT), Option.WalletMarketing, false)
        constant(exact(WalletTargets.MARKETING, "w0", UNIT, Context::class.java, TEXT, Long::class.javaPrimitiveType!!, BOOL),
            Option.WalletMarketing, null)
    }
    group("wallet survey", Option.WalletSurvey) {
        bind("wallet questionnaire entry") {
            constant(exact(WalletTargets.SURVEY, "B", UNIT, require("androidx.appcompat.app.AppCompatActivity"), TEXT, TEXT),
                Option.WalletSurvey, null)
        }
        val owner = require(WalletTargets.SURVEY)
        val target = listOf("gz.a", "iz.a").firstNotNullOfOrNull { name ->
            type(name)?.let { owner.declares("X", UNIT, Context::class.java, it) }
        }
        constant(checkNotNull(target), Option.WalletSurvey, null)
    }
    group("wallet launch", Option.WalletSplash) {
        constant(exact(WalletTargets.SPLASH, "filterOut", require(WalletTargets.RESPONSE),
            List::class.java, BOOL, Map::class.java, BOOL), Option.WalletSplash, null)
    }
    group("wallet home", Option.WalletHome) {
        val channel = require(WalletTargets.CHANNEL)
        val showType = channel.getMethod("getShowType")
        bind("wallet header") {
            guarded(WalletMethodBindings.method(require(WalletTargets.HEAD), "y0", "x0", BOOL, channel), Option.WalletHome) {
                it.proceed(arrayOf(it.getArg(0), null))
            }
        }
        val owner = require(WalletTargets.INDEX)
        for ((label, parameters) in listOf(
            ("G0" to "F0") to arrayOf(List::class.java, BOOL, channel, RelativeLayout::class.java),
            ("c0" to "b0") to arrayOf(List::class.java),
        )) bind("wallet index ${label.first}") {
            guarded(WalletMethodBindings.method(owner, label.first, label.second, *parameters), Option.WalletHome) {
                it.filterWalletRows { row -> channel.isInstance(row) && showType.invoke(row) in WalletRules.promotions }
            }
        }
    }
    group("wallet swipe session", Option.WalletNfc) { WalletSwipeSessions().install(this) }
    group("wallet presentation", *WalletRules.presentation) { WalletRuntime.views(this) }
}

private inline fun Call.filterWalletRows(remove: (Any?) -> Boolean): Any? {
    val current = getArg(0) as? List<*> ?: return proceed()
    val next = runCatching { current.filterNot(remove) }.getOrNull() ?: return proceed()
    if (next.size == current.size) return proceed()
    val updated = args.toTypedArray()
    updated[0] = next
    return proceed(updated)
}

private fun AppHost.walletFeed() {
    val (register, type) = checkNotNull(WalletMethodBindings.feed(loader))
    val ads = WeakHashMap<Any, Set<Int>>()
    val factories = WeakHashMap<Class<*>, Boolean>()
    after(register) { call, _ ->
        val adapter = call.thisObject ?: return@after
        if (adapter.javaClass.name !in WalletTargets.adapters) return@after
        val factory = call.getArg(1)?.javaClass ?: return@after
        synchronized<Unit>(ads) {
            val promotion = factories.getOrPut(factory) {
                factory.declaredMethods.any { WalletRules.isPromotionHolder(it.returnType.name) }
            }
            val id = call.getArg(0) as Int
            val current = ads[adapter].orEmpty()
            if (promotion) ads[adapter] = current + id else if (id in current) ads[adapter] = current - id
        }
    }
    for (owner in WalletTargets.adapters) bind("wallet adapter $owner") {
        guarded(exact(owner, "setData", UNIT, List::class.java), Option.WalletFeed) { call ->
            val types = synchronized(ads) { ads[call.thisObject] }.orEmpty()
            if (types.isEmpty()) call.proceed()
            else call.filterWalletRows { type.declaringClass.isInstance(it) && type.invoke(it) in types }
        }
    }
}
