package com.mi.oruviax.scopes

import android.content.Context
import com.mi.oruviax.launcher.icons.field
import java.lang.reflect.Modifier

// Resolve the browser's own engine factory once. Reuse the native resources,
// locales, encoders and URL builders. The module never constructs search URLs.
private class BrowserEngineFactory(host: AppHost) {
    val owner = host.require(BROWSER_ENGINES)
    val engine = host.require(BROWSER_ENGINE)
    private val resources = host.require(BROWSER + "search.impl.engine.m")
    private val singleton = checkNotNull(resources.field("a"))
    private val resource = host.exact(resources.name, "c", host.require(BROWSER + "api.search.engine.e"), TEXT)
    private val create = host.exact(owner.name, "T", engine, resource.returnType)
    private val key = checkNotNull(engine.declares("getKey", TEXT))

    fun keyOf(item: Any?): String? = if (item == null) null else key.invoke(item) as? String
    fun build(owner: Any?, id: String): Any {
        val config = checkNotNull(resource.invoke(singleton.get(null), id))
        val built = checkNotNull(create.invoke(owner, config))
        check(keyOf(built) == id)
        return built
    }

    fun defaultInstance(): () -> Any {
        val field = owner.declaredFields.single {
            Modifier.isStatic(it.modifiers) && it.type.name.startsWith(BROWSER_ENGINES + "\$")
        }.apply { isAccessible = true }
        // The companion exposes both b() and its lazy backing getter c().
        val lookup = field.type.declares("b", owner) ?: field.type.declaredMethods.single {
            !it.isBridge && it.parameterCount == 0 && it.returnType == owner
        }.apply { isAccessible = true }
        return { checkNotNull(lookup.invoke(field.get(null))) }
    }
}

internal fun AppHost.browserSearch() {
    val pure = Option.BrowserPureSearch
    group("browser native engines", pure) {
        val factory = BrowserEngineFactory(this)
        bind("browser engine choices") {
            val choices = factory.owner.declaredMethods.single {
                !it.isBridge && it.parameterTypes.contentEquals(arrayOf(BOOL)) && it.returnType == List::class.java
            }
            guarded(choices, pure) { call ->
                runCatching { BrowserSearch.keys.map { factory.build(call.thisObject, it) } }
                    .getOrElse { call.proceed() }
            }
            deoptimize(choices)
        }
        bind("browser selected engine") {
            val current = exact(BROWSER_ENGINES, "J", factory.engine)
            val selected = factory.owner.declares("i", TEXT) ?: exact(BROWSER_ENGINES, "G", TEXT)
            guarded(current, pure) { call ->
                runCatching {
                    val key = BrowserSearch.current(selected.invoke(call.thisObject) as? String)
                    factory.build(call.thisObject, key)
                }.getOrElse { call.proceed() }
            }
            deoptimize(current)
        }
    }
    val channels = Option.BrowserReplaceTopChannel
    group("browser top channels", channels) {
        val factory = BrowserEngineFactory(this)
        val instance = factory.defaultInstance()
        val layout = require(BROWSER_CHANNELS).declaredMethods.single {
            it.returnType == UNIT && it.parameterTypes.contentEquals(arrayOf(List::class.java, BOOL, Context::class.java))
        }
        guarded(layout, channels) { call ->
            val list = runCatching {
                val manager = instance()
                BrowserSearch.channels.map { factory.build(manager, it) }
            }.getOrNull() ?: return@guarded call.proceed()
            call.proceed(call.args.toTypedArray().also { it[0] = list })
        }
        bind("browser channel selection") {
            val page = require(BROWSER_MULTI)
            val route = page.declaredMethods.single {
                it.returnType == TEXT && it.parameterTypes.contentEquals(arrayOf(factory.engine, TEXT, TEXT, TEXT))
            }
            val tab = page.field("b")
            val index = tab?.type?.declares("getIndex", INT)
            guarded(route, channels) { call ->
                // Only replace the engine. Keep every argument after it opaque
                // and delegate all request processing to the browser.
                val replacement = runCatching {
                    val key = factory.keyOf(call.args[0])
                    val position = if (key in BrowserSearch.channels || tab == null) null
                        else index?.invoke(tab.get(call.thisObject)) as? Int
                    BrowserSearch.channel(key, position)?.let { factory.build(instance(), it) }
                }.getOrNull() ?: return@guarded call.proceed()
                call.proceed(call.args.toTypedArray().also { it[0] = replacement })
            }
        }
    }
}
