package com.mi.oruviax.scopes

import com.mi.oruviax.launcher.icons.method
import java.lang.reflect.Method

internal fun AppHost.browserTabs() {
    val home = Option.BrowserHideHomeTab
    val video = Option.BrowserHideVideoTab
    val novel = Option.BrowserHideNovelTab
    group("browser tabs", home, video, novel) {
        val manager = require(BROWSER_MANAGER)
        val list = manager.declaredMethods.single {
            it.parameterCount == 0 && List::class.java.isAssignableFrom(it.returnType) && !it.isBridge
        }
        val recent = list.name == "l"
        val nativeId = if (recent) "k" else "j"
        val id = type(BROWSER + "trait.tab.d")?.declares(nativeId, INT)
        around(list) { call ->
            val tabs = call.proceed() as? List<*> ?: return@around null
            val snapshot = prefs
            if (!snapshot.on(home) && !snapshot.on(video) && !snapshot.on(novel)) return@around tabs
            val ids = tabs.map { item ->
                if (item == null) null else runCatching {
                    val read = id?.takeIf { it.declaringClass.isInstance(item) } ?: item.javaClass.declares(nativeId, INT)
                    read?.invoke(item) as? Int
                }.getOrNull()
            }
            BrowserTabs.visible(tabs, ids, snapshot.on(home), snapshot.on(video), snapshot.on(novel))
        }
        deoptimize(list)
    }
    group("browser default tab", home) {
        val item = require(BROWSER_DEFAULT + "\$b")
        val current = require(BROWSER_DEFAULT).declaredMethods.single {
            it.parameterCount == 0 && it.returnType == item && !it.isBridge
        }
        val choices = exact(BROWSER_DEFAULT, "g", List::class.java)
        val id = checkNotNull(item.declares("c", INT))
        fun alternatives(owner: Any?): List<*> = choices.invoke(owner) as List<*>
        guarded(current, home) { call ->
            val original = call.proceed()
            runCatching {
                alternatives(call.thisObject).firstOrNull { it != null && BrowserTabs.alternative(id.invoke(it) as? Int) }
            }.getOrNull() ?: original
        }
        bind("browser home preference") {
            val label = checkNotNull(item.method("b"))
            val name = checkNotNull(label.returnType.method("a"))
            guarded(exact(BROWSER_DEFAULT, "i", BOOL, TEXT), home) { call ->
                val blocked = runCatching {
                    val tabs = alternatives(call.thisObject)
                    tabs.any { BrowserTabs.alternative(id.invoke(it) as? Int) } &&
                        tabs.any { id.invoke(it) == 1 && name.invoke(label.invoke(it)) == call.args[0] }
                }.getOrDefault(false)
                if (blocked) false else call.proceed()
            }
        }
    }
    group("browser home route", home) { homeRoute() }
}

private fun AppHost.homeRoute() {
    val owner = require(BROWSER_HOME)
    // The new method names overlap the legacy ones: on 40.10.27 s2(int)
    // changes the tab index. Verify the page and action types before binding.
    val recent = type(BROWSER_MANAGER)?.declares("l", List::class.java) != null
    val getter = if (recent) "U0" else "V0"
    val page = owner.method(getter)
    val open = owner.declaredMethods.singleOrNull {
        it.name == (if (recent) "C2" else "B2") && it.parameterCount == 1 &&
            !it.parameterTypes[0].isPrimitive && it.returnType == UNIT
    }
    val change = if (page == null || open == null) null else owner.declaredMethods.singleOrNull {
        it.name == (if (recent) "u2" else "t2") && it.parameterCount == 2 &&
            it.parameterTypes[0].isAssignableFrom(page.returnType) &&
            it.parameterTypes[1] == open.parameterTypes[0] && it.returnType == UNIT
    }
    if (open != null && page != null && change != null) {
        // Forward the browser's own transition callback to the replacement page.
        val major = symbols.data(open).invokes.any {
            it.className == BROWSER_HOME && it.returnTypeName.endsWith(".major.MajorHomePage")
        }
        check(major)
        val available = owner.declares("A1", BOOL)
        redirectHome(open, page, change, available)
        // Opening the first shared tab is a second route, separate from
        // showMajorPage. Confirm its lambda before redirecting a boolean method.
        bind("browser first shared page") {
            val first = exact(BROWSER_HOME, if (recent) "x2" else "w2", BOOL)
            check(symbols.data(first).usingFields.any {
                it.field.className == BROWSER_HOME + "\$showFirstSharePage\$item\$1"
            })
            val select = exact(BROWSER_HOME, if (recent) "t2" else "s2", UNIT, change.parameterTypes[0])
            redirectHome(first, page, select, available)
        }
        return
    }
    val oldPage = checkNotNull(owner.method(if (recent) "U0" else "W0"))
    val setter = owner.declaredMethods.single {
        it.name == (if (recent) "s2" else "m2") && it.parameterCount == 1 &&
            it.parameterTypes[0].isAssignableFrom(oldPage.returnType) && !it.parameterTypes[0].isPrimitive
    }
    val actions = if (recent) listOf("x2", "C2") else listOf("s2", "p2")
    actions.forEachIndexed { arity, action ->
        owner.declaredMethods.singleOrNull {
            it.name == action && it.parameterCount == arity && (it.returnType == BOOL || it.returnType == UNIT)
        }?.let { redirectHome(it, oldPage, setter) }
    }
}

private fun AppHost.redirectHome(target: Method, getter: Method, change: Method, available: Method? = null) {
    getter.isAccessible = true
    change.isAccessible = true
    guarded(target, Option.BrowserHideHomeTab) { call ->
        val switched = runCatching {
            if (available?.invoke(call.thisObject) == false) return@runCatching false
            val page = getter.invoke(call.thisObject) ?: return@runCatching false
            if (change.parameterCount == 2) change.invoke(call.thisObject, page, call.args[0])
            else change.invoke(call.thisObject, page)
            true
        }.getOrDefault(false)
        if (!switched) call.proceed() else if (target.returnType == BOOL) true else null
    }
    deoptimize(target)
}
