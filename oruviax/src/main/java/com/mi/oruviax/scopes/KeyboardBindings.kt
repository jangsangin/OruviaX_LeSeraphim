package com.mi.oruviax.scopes

import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.View
import android.view.inputmethod.EditorInfo
import com.mi.oruviax.launcher.layout.LayoutSymbols
import com.mi.oruviax.scopes.Option.*
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier

internal const val KEYBOARD = "com.oplus.keyboard."
internal const val IME_SERVICE = KEYBOARD + "service.ImeService"
internal const val TOOL_ITEM = KEYBOARD + "input.view.head.ToolItemView"

internal val keyboardThemes = listOf("a", "b", "work.e", "work.pack.d", "work.marker.b").map { KEYBOARD + "base.theme." + it }

internal object KeyboardLayout {
    fun container(symbols: LayoutSymbols) = symbols.find("registerKbPositionRaiseObserver failed").single {
        it.name == "onAttachedToWindow" && it.paramCount == 0 && it.returnTypeName == "void"
    }

    fun margin(symbols: LayoutSymbols, helper: String) =
        symbols.find("kbPositionRaiseObserver onChange:").single {
            it.returnTypeName == "void" && it.paramTypeNames == listOf("boolean")
        }.invokes.distinctBy { it.descriptor }.single {
            it.className == helper && it.paramCount == 0 && it.returnTypeName == "void"
        }

    fun synchronize(enabled: Boolean, raised: Boolean, gestures: Boolean, portrait: Boolean, ready: Boolean) =
        enabled && raised && gestures && portrait && ready

    fun visibility(enabled: Boolean, gestures: Boolean, native: Int) =
        if (enabled && gestures && native == View.VISIBLE) View.INVISIBLE else native
}

internal object KeyboardMaterial {
    private val packagePattern = Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+")
    private val packages = setOf("com.heytap.quicksearchbox", "com.heytap.speechassist", "com.android.contacts",
        "com.android.settings", "com.heytap.market", "com.oplus.aimemory", "com.coloros.filemanager", "com.oplus.tips")

    fun packageName(candidate: Any?) = candidate is String && candidate.length <= 255 && packagePattern.matches(candidate)
    fun isMaterialList(values: List<*>) = values.all(::packageName) && values.containsAll(packages)

    fun application(symbols: LayoutSymbols) = symbols.find("applyBlurEnable pkg=").single {
        it.returnTypeName == "void" && it.paramTypeNames == listOf(EditorInfo::class.java.name, "boolean")
    }

    fun gate(apply: MethodData) = apply.invokes.distinctBy { it.descriptor }.filter {
        it.returnTypeName == "boolean" && it.paramTypeNames == listOf(EditorInfo::class.java.name) &&
            it.usingStrings.containsAll(packages)
    }

    fun legacyList(apply: MethodData) = apply.usingFields.map { it.field }.distinctBy { it.descriptor }.single {
        it.typeName == ArrayList::class.java.name && Modifier.isStatic(it.modifiers) && Modifier.isFinal(it.modifiers) &&
            it.writers.any { source -> source.isStaticInitializer && source.usingStrings.containsAll(packages) }
    }

    const val MANAGER = "com.oplus.view.ViewRootManager"
    const val PANEL = KEYBOARD + "input.view.blur.b"

    // 1.9.25.17 uses a separate blur delegate for the main keyboard. Its class
    // can be merged by R8 with unrelated types, so follow the container field.
    fun mainPasses(symbols: LayoutSymbols, delegate: String): List<MethodData> =
        symbols.dex.findMethod { matcher { declaredClass = delegate; paramTypes(); returnType = "void" } }
            .filter { data -> data.invokes.any { it.className == MANAGER && it.name in setOf("setBlurRadius", "setCornerRadius") } }
}

internal object KeyboardFlags {
    val flags = listOf("🇹🇼" to "台湾", "🏳️‍🌈" to "彩虹旗", "🏳️‍⚧️" to "跨性别旗")
    private fun normalize(value: String) = value.replace("\uFE0F", "").replace("\uFE0E", "")
    private val wanted = flags.map { normalize(it.first) }

    // Reuse native entries (including their variants) and never edit the source or recent emoji lists.
    fun <T : Any> supplement(original: List<T>, value: (T) -> String, create: (String, String) -> T): ArrayList<T> {
        val existing = mutableMapOf<String, T>()
        val output = ArrayList<T>(original.size + flags.size)
        var afterMacau = -1
        for (item in original) {
            val code = normalize(value(item))
            if (code in wanted) existing.putIfAbsent(code, item) else {
                output += item
                if (code == "🇲🇴" && afterMacau < 0) afterMacau = output.size
            }
        }
        output.addAll(if (afterMacau < 0) output.size else afterMacau, flags.mapIndexed { i, (code, name) ->
            existing[wanted[i]] ?: create(code, name)
        })
        return output
    }

    fun content(symbols: LayoutSymbols) = symbols.find("emojiCategory").filter {
        it.returnTypeName == "void" && it.paramTypeNames == listOf(String::class.java.name)
    }.map { it.className }.distinct()

    fun model(symbols: LayoutSymbols, prefix: String) = symbols.find(prefix).single {
        it.name == "toString" && it.paramCount == 0 && it.returnTypeName == String::class.java.name
    }.className

    fun collectors(symbols: LayoutSymbols, content: String): List<MethodData> {
        val members = symbols.dex.findMethod { matcher { declaredClass = content } }
        fun find(methods: List<MethodData>) = methods.flatMap { it.callers }.distinctBy { it.descriptor }
            .filter { it.name == "emit" && it.returnTypeName == Any::class.java.name && it.paramCount == 2 &&
                it.paramTypeNames.first() == Any::class.java.name }
        val fast = find(members.filter { it.name == "getEmojiList" || it.name == "getSubmitList" })
        return fast.ifEmpty { find(members) }
    }
}

internal object KeyboardRenderer {
    private val functions = setOf("BACK", "SHIFT", "SPACE", "SYMBOL", "LEFTSYMBOL", "CLEAR")
    fun style(code: String, pressed: Boolean): String {
        val role = when {
            "ENTER" in code -> "keyEnter"
            code in functions -> "keyFunction"
            else -> "key"
        }
        return if (pressed) role + "Pressed" else role
    }

    fun hide(type: String, options: Options) = when {
        type.startsWith("T9") -> options.on(KeyboardHideT9Marks)
        type.startsWith("QWERTY") || type.startsWith("DOUBLE_PY") -> options.on(KeyboardHideQwertyMarks)
        else -> false
    }

    fun background(symbols: LayoutSymbols) = symbols.find("bgKeyNormalBlur", "bgKeyNormal").filter {
        it.returnTypeName == Drawable::class.java.name && it.paramCount == 2 && it.paramTypeNames.last() == "boolean"
    }.single { data ->
        symbols.dex.findMethod { matcher {
            declaredClass = data.className
            returnType = "void"
            paramTypes(Canvas::class.java.name, data.paramTypeNames.first())
        } }.isNotEmpty()
    }

    fun effects(symbols: LayoutSymbols, renderer: String): List<MethodData> {
        val contract = listOf(Canvas::class.java.name, List::class.java.name, "boolean")
        // Both passes are normally called directly by onDraw. Inspect the other draw methods on older releases.
        val draw = symbols.dex.findMethod { matcher { declaredClass = renderer } }
        return draw.flatMap { it.invokes }.distinctBy { it.descriptor }.filter {
            it.returnTypeName == "void" && it.paramTypeNames == contract && Modifier.isStatic(it.modifiers)
        }
    }
}
