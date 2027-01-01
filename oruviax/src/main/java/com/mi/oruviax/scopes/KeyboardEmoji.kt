package com.mi.oruviax.scopes

import android.view.View
import com.mi.oruviax.scopes.Option.KeyboardFlagEmoji
import java.lang.reflect.Modifier
import java.util.WeakHashMap

internal class KeyboardEmojiModels(emoji: Class<*>, group: Class<*>, pair: Class<*>) {
    private val newEmoji = emoji.getDeclaredConstructor(TEXT, TEXT, java.lang.Long.TYPE).apply { isAccessible = true }
    private val newGroup = group.getDeclaredConstructor(List::class.java).apply { isAccessible = true }
    private val newPair = pair.getDeclaredConstructor(Any::class.java, Any::class.java).apply { isAccessible = true }
    private val entries = group.onlyField(List::class.java)
    private val value = newEmoji.newInstance("🏁", "flag", 0L).let { sample ->
        emoji.declaredFields.single {
            !Modifier.isStatic(it.modifiers) && it.type == TEXT && it.apply { isAccessible = true }.get(sample) == "🏁"
        }
    }
    private val parts = newPair.newInstance("left", "right").let { sample ->
        val fields = pair.declaredFields.filterNot { Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }
        listOf("left", "right").map { label -> fields.single { it.get(sample) == label } }
    }

    fun plusFlags(source: List<*>): ArrayList<Any> = KeyboardFlags.supplement(source.requireNoNulls(), { group ->
        val entry = (entries.get(group) as List<*>).first()
        value.get(entry) as String
    }) { code, name -> newGroup.newInstance(arrayListOf(newEmoji.newInstance(code, name, 0L))) }

    fun update(pair: Any?) = newPair.newInstance(plusFlags(parts[0].get(pair) as List<*>),
        plusFlags(parts[1].get(pair) as List<*>))
}

internal fun AppHost.keyboardFlags() {
    val (content, collector, owner) = KeyboardFlags.content(symbols).mapNotNull(::type).filter {
        View::class.java.isAssignableFrom(it) && it.declaredFields.count { field ->
            !Modifier.isStatic(field.modifiers) && List::class.java.isAssignableFrom(field.type)
        } >= 2
    }.flatMap { content ->
        KeyboardFlags.collectors(symbols, content.name).mapNotNull { data ->
            val method = runCatching { reflect(data) }.getOrNull() ?: return@mapNotNull null
            if (!method.parameterTypes[1].isInterface) return@mapNotNull null
            val field = method.declaringClass.declaredFields.singleOrNull {
                !Modifier.isStatic(it.modifiers) && View::class.java.isAssignableFrom(it.type) &&
                    it.type.isAssignableFrom(content)
            } ?: return@mapNotNull null
            Triple(content, method, field.apply { isAccessible = true })
        }
    }.single()
    val category = content.declaredMethods.filter { method ->
        method.parameterCount == 0 && method.returnType.isInterface && !Modifier.isStatic(method.modifiers) &&
            method.returnType.methods.any { it.name == "getValue" && it.parameterCount == 0 && it.returnType == Any::class.java }
    }.let { methods -> methods.singleOrNull { it.name == "getCategory" } ?: methods.single() }.apply { isAccessible = true }
    val current = category.returnType.getMethod("getValue").apply { isAccessible = true }
    fun flags(view: Any?) = content.isInstance(view) && current.invoke(category.invoke(view)) == "flags"
    val models = KeyboardEmojiModels(require(KeyboardFlags.model(symbols, "Emoji(value=")),
        require(KeyboardFlags.model(symbols, "EmojiList(emojis=")), require("kotlin.Pair"))
    val data = symbols.data(collector)
    callers(data)
    // New panels render both native lists through a common method, which also lets an
    // already open panel roll back on a preference change. Older panels only expose emit.
    val list = content.declares("getEmojiList", List::class.java)
    val submitted = content.declares("getSubmitList", List::class.java)
    val render = data.invokes.distinctBy { it.descriptor }.singleOrNull {
        it.className == content.name && it.paramCount == 0 && it.returnTypeName == "void"
    }?.let { runCatching { reflect(it) }.getOrNull() }
    if (list == null || submitted == null || render == null) {
        guarded(collector, KeyboardFlagEmoji) { call ->
            if (!flags(owner.get(call.thisObject))) return@guarded call.proceed()
            val pair = runCatching { models.update(call.getArg(0)) }.getOrNull() ?: return@guarded call.proceed()
            call.proceed(call.args.toTypedArray().apply { this[0] = pair })
        }
        return
    }
    deoptimize(collector)
    val originals = WeakHashMap<View, List<List<Any>>>()
    @Suppress("UNCHECKED_CAST")
    fun sync(view: View) {
        if (!flags(view)) {
            originals.remove(view)
            return
        }
        val live = listOf(list.invoke(view), submitted.invoke(view)).map { it as MutableList<Any> }
        val original = originals[view] ?: live.map { it.toList() }
        val next = if (enabled(KeyboardFlagEmoji)) {
            original.map(models::plusFlags).also { originals[view] = original }
        } else originals.remove(view) ?: return
        live.forEachIndexed { index, target ->
            if (target != next[index]) { target.clear(); target.addAll(next[index]) }
        }
    }
    around(collector) { call ->
        val view = owner.get(call.thisObject) as? View
        if (view != null && content.isInstance(view)) originals.remove(view)
        call.proceed()
    }
    around(render) { call ->
        bind("keyboard flag rows") { sync(call.thisObject as View) }
        call.proceed()
    }
    keyboardRefresh(KeyboardFlagEmoji) {
        keyboardViews(content::isInstance).filter(::flags).forEach { render.invoke(it) }
    }
}
