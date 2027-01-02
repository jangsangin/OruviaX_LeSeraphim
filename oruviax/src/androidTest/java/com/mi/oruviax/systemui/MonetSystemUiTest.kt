package com.mi.oruviax.systemui

import android.app.WallpaperColors
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.systemui.MonetSettings.Palette
import com.mi.oruviax.systemui.MonetSettings.Spec
import com.mi.oruviax.ui.systemui.monetPreview
import com.mi.oruviax.ui.systemui.monetSeeds
import dalvik.system.PathClassLoader
import java.io.File
import java.util.Optional
import java.util.function.Function
import java.util.stream.Stream
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MonetSystemUiTest {
    private val loader by lazy {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.packageManager.getApplicationInfo("com.android.systemui",
            PackageManager.ApplicationInfoFlags.of(PackageManager.GET_SHARED_LIBRARY_FILES.toLong()))
        val paths = listOf(info.sourceDir) + info.splitSourceDirs.orEmpty() + info.sharedLibraryFiles.orEmpty()
        PathClassLoader(paths.joinToString(File.pathSeparator), ClassLoader.getSystemClassLoader())
    }

    @Test fun systemUiAcceptsEachFrameworkStyle() {
        val controller = loader.loadClass("com.android.systemui.theme.ThemeOverlayController")
        assertEquals(Integer.TYPE, controller.getDeclaredMethod("fetchThemeStyleFromSetting").returnType)
        val styles = MonetStyles(loader)
        val ids = Palette.entries.map { checkNotNull(styles[it]) { it.name } }
        assertEquals(ids.size, ids.distinct().size)
        assertEquals(0, styles[Palette.SPRITZ])
        assertEquals(1, styles[Palette.TONAL_SPOT])
    }

    @Test fun customSeedReachesBothThemeInputsAndRestoresFilteredNeutralsOnlyInScope() {
        val binding = MonetSeedBinding(loader)
        val overlays = checkNotNull(binding.overlays) { "createOverlays" }
        val google = checkNotNull(binding.googleColors) { "calculateGoogleColors" }
        assertNotNull("Low-chroma filter", binding.filter)
        val colors = loader.loadClass("com.android.systemui.monet.ColorScheme")
        val create = colors.getConstructor(Integer.TYPE, Boolean::class.javaPrimitiveType,
            Integer.TYPE, Double::class.javaPrimitiveType)
        val material = colors.getMethod("getMaterialScheme")
        val sources = loader.loadClass(MonetSchemeBinding.SCHEME).getField("sourceColorHctList")
        val argb = loader.loadClass("com.google.ux.material.libmonet.hct.Hct").getDeclaredField("argb")
            .apply { isAccessible = true }
        for (seed in listOf(0xff006756, 0xff000000, 0xffffffff, 0xff808080).map { it.toInt() }) {
            val original = listOf(0xff123456.toInt())
            val args = checkNotNull(binding.arguments(overlays, original, seed))
            assertEquals(0xff123456.toInt(), original.single())
            assertEquals(seed, args.single())
            val wallpaper = checkNotNull(binding.arguments(google, listOf(null, 3), seed))
            assertEquals(seed, (wallpaper[0] as WallpaperColors).primaryColor.toArgb())
            assertEquals(3, wallpaper[1])
            val scheme = material.invoke(create.newInstance(args.single(), false, 1, 0.0))
            val actual = (sources.get(scheme) as List<*>).first()
            assertSame(actual, binding.restoreNeutral(actual))
            binding.withSeed(seed) {
                assertEquals(seed, argb.getInt(binding.restoreNeutral(actual)))
            }
            assertSame(actual, binding.restoreNeutral(actual))
        }
    }

    // Run the same post-filter callback on the host's seed stream in this isolated test process.
    // A direct ColorScheme(Int, ...) call would turn gray into blue before creating the palettes.
    private class TestSeeds(seed: Int, val binding: MonetSeedBinding) : ArrayList<Int>(listOf(seed)) {
        override fun stream(): Stream<Int> {
            val original = super.stream()
            return object : Stream<Int> by original {
                @Suppress("UNCHECKED_CAST")
                override fun <R> map(mapper: Function<in Int, out R>): Stream<R> {
                    if (mapper.javaClass != binding.filter?.declaringClass) return original.map(mapper)
                    return original.map { binding.restoreNeutral(mapper.apply(it)) as R }
                }
            }
        }
    }

    @Test fun forcedSpecRetainsTheSelectedPalettesInLightAndDarkSchemes() {
        val styles = MonetStyles(loader)
        val colors = loader.loadClass("com.android.systemui.monet.ColorScheme")
        val seeds = MonetSeedBinding(loader)
        val createStyle = colors.getConstructor(List::class.java, Boolean::class.javaPrimitiveType,
            Integer.TYPE, Double::class.javaPrimitiveType)
        val material = colors.getMethod("getMaterialScheme")
        val scheme = loader.loadClass(MonetSchemeBinding.SCHEME)
        val constructor = scheme.declaredConstructors.single(MonetSchemeBinding::matches)
        val binding = MonetSchemeBinding(constructor)
        val fields = listOf("sourceColorHctList", "variant", "isDark", "contrastLevel", "platform", "specVersion",
            "primaryPalette", "secondaryPalette", "tertiaryPalette", "neutralPalette", "neutralVariantPalette",
            "errorPalette").map { scheme.getField(it) }
        val roles = listOf("getPrimary", "getPrimaryContainer", "getSurface", "getOnSurface",
            "getOnPrimaryContainer", "getTertiaryContainer", "getSurfaceContainer").map { scheme.getMethod(it) }
        val differences = mutableListOf<String>()
        for (seed in monetSeeds + 0xff3467b9L) for (dark in listOf(false, true)) {
            val results = mutableMapOf<Palette, List<Int>>()
            for (palette in Palette.entries) {
                val style = checkNotNull(styles[palette]) { palette.name }
                val native = seeds.withSeed(seed.toInt()) {
                    material.invoke(createStyle.newInstance(TestSeeds(seed.toInt(), seeds), dark, style, 0.0))
                }
                val source = fields.map { it.get(native) }.toMutableList()
                source[11] = Optional.of(source[11]!!)
                for (spec in Spec.entries) {
                    val args = binding.arguments(spec, source) ?: source.toTypedArray()
                    val result = constructor.newInstance(*args)
                    val label = "$palette/$spec dark=$dark #${seed.toString(16)}"
                    assertEquals(label, spec.name, (fields[5].get(result) as Enum<*>).name)
                    for (index in 6..11) assertSame(label, fields[index].get(native), fields[index].get(result))
                    val argb = roles.map { it.invoke(result) as Int }
                    assertTrue(label, argb.all { it ushr 24 == 255 })
                    val preview = monetPreview(seed.toInt(), dark, spec, palette)
                    val local = listOf(preview.primary, preview.primaryContainer, preview.surface, preview.onSurface,
                        preview.onPrimaryContainer, preview.tertiaryContainer, preview.surfaceContainer)
                    if (argb != local) {
                        val changed = roles.indices.filter { argb[it] != local[it] }.joinToString { roles[it].name }
                        differences += "$label $changed"
                    }
                    if (spec == Spec.SPEC_2026) results[palette] = argb
                }
            }
            assertNotEquals(results[Palette.CMF], results[Palette.TONAL_SPOT])
            assertNotEquals(results[Palette.CMF], results[Palette.MONOCHROMATIC])
        }
        assertTrue("${differences.size} preview mismatches\n" + differences.take(20).joinToString("\n"),
            differences.isEmpty())
    }
}
