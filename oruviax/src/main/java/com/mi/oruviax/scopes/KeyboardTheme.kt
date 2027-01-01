package com.mi.oruviax.scopes

import android.annotation.SuppressLint
import android.app.Application
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.drawable.Drawable
import com.mi.oruviax.scopes.Option.KeyboardBlurOpacity
import com.mi.oruviax.scopes.Option.KeyboardBlurOpacityValue
import com.mi.oruviax.scopes.Option.KeyboardMonet
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

internal object KeyboardPalette {
    private val primaryContainer = setOf("colorWaveView", "bgVoiceWhite", "bgColorVoiceBottomBlur", "colorBottomDefaultBg",
        "colorVoiceHoverBG", "colorKaomojiCategorySelected", "colorAiEmoticonCreateAlbumItemSelected",
        "colorAiEmoticonCreateGenerateButton")
    private val high = setOf("colorFloatDragBar", "colorHandwriteKeyPressed", "colorHoverBgReset",
        "colorClipItemFuncSelector", "colorEmojiPop", "colorEmojiSearchDragBar", "colorAiEmoticonItem",
        "colorAiEmoticonCreateItem", "colorAiEmoticonCreateAlbumItemNormal", "colorAiEmoticonCreateGenerateButtonDisable",
        "colorKeyPopBackground", "colorAiEmoticonCreateInput")
    val panels = setOf("bgKeyboard", "bgKeyboardMain", "bgKeyboardInner", "bgKeyboardSecondary", "bgKeyboardHeader",
        "bgKeyboardGrooves", "bgBottom")

    fun role(name: String): String? = when {
        name.contains("Shadow", true) -> null
        name in primaryContainer || name.startsWith("bgKeyPopTextSelected") || name.endsWith("SelectedBG") -> "primary_container"
        name == "colorVoiceBarMicTint" || name.startsWith("colorAiEmoticonCreateGenerateButtonText") -> "on_primary_container"
        name.contains("Segment") && !name.contains("Text") && !name.contains("Title") ->
            if (name.contains("Selected") || name.contains("Indicator")) "primary_container" else "surface_container_high"
        name in high || name.startsWith("bgKeyPop") -> "surface_container_high"
        name == "bgContainer" -> "secondary_container"
        name == "colorKeyPopStroke" || name.contains("Divider") || name.endsWith("Line") || name.endsWith("SplitBar") ->
            "outline_variant"
        name == "colorCouiContainerTheme" || name.startsWith("iconHeaderToolItem") || name.startsWith("bgHeaderIcon") ->
            if (name.contains("Pressed")) "primary_container" else "secondary_container"
        name == "colorCouiLabelTheme" || name == "colorCouiLabelPrimaryTheme" -> "primary"
        name.startsWith("bg") -> when {
            name.contains("Pressed") || name.contains("Selected") || name.contains("Focused") || name.contains("Confirm") ->
                "primary_container"
            name.contains("Item") || name.contains("Button") || name.contains("Search") || name.contains("Input") ->
                "surface_container_high"
            else -> "surface_container_low"
        }
        name == "colorNavigationBar" || name == "colorInputTopBg" || name.endsWith("DefaultBg") -> "surface_container_low"
        (name.contains("Bg", true) || name.contains("Background")) && !name.contains("Text") ||
            name.endsWith("Container") || name.endsWith("Card") -> "surface_container_high"
        name.contains("Track") -> if (name.contains("UnChecked")) "surface_container_highest" else "primary"
        name.startsWith("colorEnter") || name.startsWith("color") && name.contains("TextSelected") -> "on_primary_container"
        name.startsWith("colorFuncKey") -> "on_secondary_container"
        name.startsWith("color") || name.startsWith("icon") -> "on_surface"
        else -> null
    }

    fun color(name: String, original: Int, options: Options, resolve: (String) -> Int?): Int = when {
        options.on(KeyboardMonet) -> role(name)?.let(resolve) ?: original
        name == "bgKeyboardBlur" && options.on(KeyboardBlurOpacity) ->
            (original and 0xffffff) or ((options[KeyboardBlurOpacityValue] * 255 / 100) shl 24)
        else -> original
    }

    private val app by lazy { runCatching {
        Class.forName("android.app.ActivityThread").getDeclaredMethod("currentApplication").invoke(null) as? Application
    }.getOrNull() }
    private val ids = ConcurrentHashMap<String, Int>()
    private val resources get() = app?.resources ?: Resources.getSystem()
    val density get() = resources.displayMetrics.density

    @SuppressLint("DiscouragedApi")
    fun system(role: String): Int? = runCatching {
        val res = resources
        val dark = res.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val name = "system_${role}_${if (dark) "dark" else "light"}"
        val id = ids.getOrPut(name) { res.getIdentifier(name, "color", "android") }
        if (id == 0) null else res.getColor(id, null)
    }.getOrNull()

    private val stateMethods by lazy { runCatching {
        ColorStateList::class.java.getDeclaredMethod("getStates") to ColorStateList::class.java.getDeclaredMethod("getColors")
    }.getOrNull() }

    fun tint(original: ColorStateList, target: Int): ColorStateList {
        fun shade(color: Int) = (color and 0xff000000.toInt()) or (target and 0xffffff)
        if (!original.isStateful) return ColorStateList.valueOf(shade(original.defaultColor))
        stateMethods?.let { (states, colors) ->
            try {
                @Suppress("UNCHECKED_CAST")
                val source = states.invoke(original) as Array<IntArray>
                val values = colors.invoke(original) as IntArray
                return ColorStateList(source, IntArray(values.size) { shade(values[it]) })
            } catch (_: ReflectiveOperationException) { /* Public state queries below. */ }
        }
        val enabled = android.R.attr.state_enabled
        val states = arrayOf(intArrayOf(-enabled), intArrayOf(android.R.attr.state_pressed), intArrayOf(android.R.attr.state_checked),
            intArrayOf(android.R.attr.state_selected), intArrayOf(android.R.attr.state_focused), intArrayOf())
        return ColorStateList(states, IntArray(states.size) {
            val active = if (it == 0) intArrayOf() else intArrayOf(enabled, *states[it])
            shade(original.getColorForState(active, original.defaultColor))
        })
    }
}

private fun themeMethod(method: Method): Boolean {
    if (method.isBridge || TEXT !in method.parameterTypes) return false
    if (method.returnType == Drawable::class.java || method.returnType == ColorStateList::class.java) return true
    if (method.returnType != INT && method.returnType != Int::class.javaObjectType) return false
    // Pack lookup returns resource IDs. In 1.9.25.17 z(...) also returns an XML style/icon ID.
    return method.parameterTypes.none { it.simpleName == "ResType" } && method.name != "z"
}

internal fun AppHost.keyboardTheme() {
    val classes = (keyboardThemes + listOf(KEYBOARD + "base.theme.work.a", KEYBOARD + "base.theme.work.b"))
        .mapNotNull(::type)
    val methods = classes.flatMap { type -> runCatching { type.declaredMethods.filter(::themeMethod) }.getOrDefault(emptyList()) }
    val concrete = methods.filterNot { Modifier.isAbstract(it.modifiers) }
    check(concrete.isNotEmpty())
    concrete.forEach { method ->
        val key = method.parameterTypes.indexOf(TEXT)
        around(method) { call ->
            val source = call.proceed() ?: return@around null
            val options = prefs
            val name = call.getArg(key) as? String ?: return@around source
            when {
                source is Int -> KeyboardPalette.color(name, source, options, KeyboardPalette::system)
                !options.on(KeyboardMonet) -> source
                source is ColorStateList -> KeyboardPalette.role(name)?.let(KeyboardPalette::system)
                    ?.let { KeyboardPalette.tint(source, it) } ?: source
                source is Drawable && source !is KeyboardDrawable && (name.startsWith("icon") || name.startsWith("bg")) ->
                    KeyboardDrawable(this, source, name)
                else -> source
            }
        }
    }
    bind("keyboard theme consumers") {
        methods.flatMap { method -> runCatching { symbols.data(method).callers.toList() }.getOrDefault(emptyList()) }
            .distinctBy { it.descriptor }.filter { it.className.startsWith(KEYBOARD) && !it.isStaticInitializer }
            .forEach { data ->
                bind("keyboard theme caller ${data.name}") {
                    api.deoptimize(if (data.isConstructor) data.getConstructorInstance(loader) else reflect(data))
                }
            }
    }
    keyboardRefresh(KeyboardMonet) {
        keyboardViews { it.javaClass.name.startsWith(KEYBOARD) }.forEach { it.invalidate() }
    }
}
