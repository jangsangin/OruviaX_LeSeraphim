package com.mi.oruviax.systemui

import android.app.WallpaperColors
import android.graphics.Color
import java.lang.reflect.Method
import java.util.function.Function

/** Only replace colors used to generate theme overlays. Keep the wallpaper and its cache intact. */
internal class MonetSeedBinding(loader: ClassLoader?) {
    private fun host(name: String, loader: ClassLoader?) = runCatching { HostClassLookup.load(name, loader) }.getOrNull()

    val overlays = runCatching {
        host("com.android.systemui.theme.ThemeOverlayController", loader)
            ?.getDeclaredMethod("createOverlays", Integer.TYPE)?.takeIf { it.returnType == Void.TYPE }
    }.getOrNull()
    val googleColors = runCatching {
        host("com.android.systemui.theme.ThemeOverlayControllerExImpl", loader)
            ?.getDeclaredMethod("calculateGoogleColors", WallpaperColors::class.java, Integer.TYPE)
    }.getOrNull()

    fun arguments(target: Method, original: List<Any?>, seed: Int): Array<Any?>? {
        val replacement = when (target) {
            overlays -> seed
            googleColors -> runCatching { WallpaperColors(Color.valueOf(seed), null, null) }.getOrNull()
            else -> null
        } ?: return null
        return original.toTypedArray().also { it[0] = replacement }
    }

    // ColorScheme substitutes blue for a seed with chroma below 5. This optional adapter
    // is scoped to the two synchronous theme calls, including nested calls on the same thread.
    private val current = ThreadLocal<Int>()
    private val hct = host("com.google.ux.material.libmonet.hct.Hct", loader)
    private val create = runCatching { hct?.getDeclaredConstructor(Integer.TYPE)?.apply { isAccessible = true } }.getOrNull()
    private val argb = runCatching { hct?.getDeclaredField("argb")?.apply { isAccessible = true } }.getOrNull()
    val filter = runCatching {
        if (create == null || argb?.type != Integer.TYPE) return@runCatching null
        val type = host("com.android.systemui.monet.ColorScheme\$\$ExternalSyntheticLambda13", loader)
            ?: return@runCatching null
        if (!Function::class.java.isAssignableFrom(type) || type.getDeclaredField("f\$0").type != Integer.TYPE)
            return@runCatching null
        type.getDeclaredMethod("apply", Any::class.java).takeIf { it.returnType == Any::class.java }
    }.getOrNull()

    fun <T> withSeed(seed: Int, generate: () -> T): T {
        val previous = current.get()
        current.set(seed)
        return try {
            generate()
        } finally {
            if (previous == null) current.remove() else current.set(previous)
        }
    }

    fun restoreNeutral(result: Any?): Any? {
        val seed = current.get() ?: return result
        if (seed == FALLBACK_BLUE || hct?.isInstance(result) != true) return result
        return runCatching {
            if (argb?.getInt(result) == FALLBACK_BLUE) create?.newInstance(seed) else null
        }.getOrNull() ?: result
    }

    private companion object {
        const val FALLBACK_BLUE = 0xff1b6ef3.toInt()
    }
}
