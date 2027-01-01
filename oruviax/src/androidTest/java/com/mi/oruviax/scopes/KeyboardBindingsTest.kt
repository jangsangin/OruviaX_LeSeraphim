package com.mi.oruviax.scopes

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.launcher.layout.LayoutSymbols
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipFile

/** Inspect the installed keyboard (or an optional factory archive) without starting an IME or entering text. */
@RunWith(AndroidJUnit4::class)
class KeyboardBindingsTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun keyboardRenderingAndMaterial() {
        val installed = runCatching { context.packageManager.getApplicationInfo(Hosts.Keyboard, 0).sourceDir }.getOrNull()
        val apk = InstrumentationRegistry.getArguments().getString("keyboardApk") ?: installed
        assumeTrue("Keyboard package unavailable", apk != null)
        LayoutSymbols(context.classLoader, checkNotNull(apk)).use { symbols ->
            fun methods(type: String) = symbols.dex.findMethod { matcher { declaredClass = type } }
            fun field(type: String, member: String) = symbols.dex.findField {
                matcher { declaredClass = type; name = member }
            }.single().typeName
            val background = KeyboardRenderer.background(symbols)
            val key = background.paramTypeNames.first()
            val renderer = methods(background.className)
            assertTrue(renderer.any { it.name == "setDrawRefresh" && it.paramTypeNames == listOf("boolean") })
            assertTrue(renderer.any { it.returnTypeName == "void" && it.paramTypeNames == listOf("android.graphics.Canvas", key) })
            listOf("a", "b", "c", "d", "e").forEach { assertEquals("int", field(key, it)) }
            assertEquals("boolean", field(key, "E"))
            assertEquals("java.lang.String", field(key, "t"))
            val effects = KeyboardRenderer.effects(symbols, background.className)
            assertEquals(2, effects.size)
            assertEquals(1, effects.count { pass -> pass.invokes.any { it.name == "setResolution" } })
            assertTrue(keyboardThemes.any { type -> methods(type).any {
                it.returnTypeName == "java.lang.Integer" && "java.lang.String" in it.paramTypeNames
            } })
            assertEquals("android.graphics.drawable.Drawable", field(TOOL_ITEM, "a"))
            assertEquals("android.graphics.drawable.StateListDrawable", field(TOOL_ITEM, "c"))
            assertEquals("int", field(TOOL_ITEM, "d"))
            listOf("l", "m").forEach { assertEquals("boolean", field(TOOL_ITEM, it)) }
            assertEquals("android.view.View", field(KeyboardMaterial.PANEL, "a"))
            assertEquals(KeyboardMaterial.MANAGER, field(KeyboardMaterial.PANEL, "b"))

            val apply = KeyboardMaterial.application(symbols)
            val candidates = KeyboardMaterial.gate(apply)
            if (candidates.isEmpty()) assertTrue(KeyboardMaterial.legacyList(apply).readers.isNotEmpty())
            else assertEquals(1, candidates.size)
            val root = KeyboardLayout.container(symbols)
            val helper = methods(root.className).single { it.name.startsWith("getBlurDelegateAdjustHelper") }
            assertEquals(helper.returnTypeName, KeyboardLayout.margin(symbols, helper.returnTypeName).className)
            assertTrue(methods(IME_SERVICE).any { it.name == "onWindowShown" })
            val passes = root.usingFields.map { it.field }.filter { it.className == root.className }
                .map { it.typeName }.distinct().filter { it.contains('.') && !it.startsWith("java.") }
                .flatMap { KeyboardMaterial.mainPasses(symbols, it) }
            val updates = passes.flatMap { it.invokes }.filter { it.className == KeyboardMaterial.MANAGER }
            assertTrue(updates.any { it.name == "setCornerRadius" })
            assertTrue(updates.any { it.name == "setBlurRadius" })

            val collectors = KeyboardFlags.content(symbols).flatMap { KeyboardFlags.collectors(symbols, it) }
            assertEquals(1, collectors.distinctBy { it.descriptor }.size)
            assertTrue(methods(KeyboardFlags.model(symbols, "Emoji(value=")).any {
                it.isConstructor && it.paramTypeNames == listOf("java.lang.String", "java.lang.String", "long")
            })
            assertTrue(methods(KeyboardFlags.model(symbols, "EmojiList(emojis=")).any {
                it.isConstructor && it.paramTypeNames == listOf("java.util.List")
            })
        }
    }

    @Test fun imeNavigationBindings() {
        val framework = File("/system/framework/framework.jar")
        assumeTrue(framework.canRead() && ZipFile(framework).use { it.getEntry("classes.dex") != null })
        LayoutSymbols(context.classLoader, framework.absolutePath).use { symbols ->
            fun expect(owner: String, vararg expected: String) {
                val names = symbols.dex.findMethod { matcher { declaredClass = "android.inputmethodservice." + owner } }
                    .map { it.name }
                assertTrue(owner, names.containsAll(expected.toList()))
            }
            expect("navigationbar.NavigationBarView", "getBackButton", "updateNavButtonIcons", "onDetachedFromWindow")
            expect("navigationbar.ButtonDispatcher", "setVisibility", "getVisibility")
            expect("NavigationBarController", "onWindowShown")
        }
    }
}
