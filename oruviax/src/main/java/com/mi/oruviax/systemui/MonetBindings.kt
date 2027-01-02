package com.mi.oruviax.systemui

import com.mi.oruviax.systemui.MonetSettings.Palette
import com.mi.oruviax.systemui.MonetSettings.Spec
import java.lang.reflect.Constructor

private fun Class<*>.constant(name: String) = runCatching {
    getDeclaredField(name).apply { isAccessible = true }.get(null)
}.getOrNull()

/** Some hosts omit CMF from ThemeStyle.values() but still accept it by name. */
internal class MonetStyles(loader: ClassLoader?) {
    private val styles: Map<Palette, Int?>

    init {
        fun host(name: String) = runCatching { HostClassLookup.load(name, loader) }.getOrNull()
        val type = host("android.content.theming.ThemeStyle")
        val valueOf = runCatching { type?.getMethod("valueOf", String::class.java) }.getOrNull()
        // Some processes have no public ThemeStyle lookup. Only use the extended
        // numeric table with the corresponding multi-seed, CMF-capable ColorScheme.
        val knownStyles = valueOf == null && host("com.google.ux.material.libmonet.scheme.SchemeCmf") != null &&
            runCatching {
                host("com.android.systemui.monet.ColorScheme")?.getConstructor(
                    List::class.java, Boolean::class.javaPrimitiveType, Integer.TYPE, Double::class.javaPrimitiveType)
            }.getOrNull() != null
        styles = Palette.entries.associateWith { palette ->
            val id = when {
                valueOf != null -> runCatching { valueOf.invoke(null, palette.name) as? Int }.getOrNull()
                knownStyles -> palette.frameworkId
                else -> type?.constant(palette.name) as? Int
            }
            id?.takeIf { it >= 0 } ?: if (palette == Palette.TONAL_SPOT) palette.frameworkId else null
        }
    }

    operator fun get(palette: Palette): Int? = styles[palette]
}

/** ColorScheme has already built the palettes when it calls this constructor. */
internal class MonetSchemeBinding(constructor: Constructor<*>) {
    private val types = constructor.parameterTypes
    private val specs = Spec.entries.associateWith { types[5].constant(it.name) }
    private val cmf = types[1].constant("CMF")
    private val tonal = types[1].constant("TONAL_SPOT")

    fun arguments(spec: Spec, original: List<Any?>): Array<Any?>? {
        val version = specs[spec] ?: return null
        val variant = original[1]
        // The host downgrades non-CMF roles to 2025 or 2021. Its older variants
        // also downgrade a 2025 request to 2021. Change only the role selector
        // and specification, preserving the seed, contrast and all six palettes.
        val role = when (spec) {
            Spec.SPEC_2026 -> cmf ?: return null
            Spec.SPEC_2025 -> when ((variant as? Enum<*>)?.name) {
                "MONOCHROME", "RAINBOW", "FRUIT_SALAD", "FIDELITY", "CONTENT" -> tonal ?: return null
                else -> variant
            }
            Spec.SPEC_2021 -> variant
        }
        if (version === original[5] && role === variant) return null
        return original.toTypedArray().also {
            it[1] = role
            it[5] = version
        }
    }

    companion object {
        private const val DYNAMIC = "com.google.ux.material.libmonet.dynamiccolor."
        const val SCHEME = DYNAMIC + "DynamicScheme"

        fun matches(target: Constructor<*>): Boolean {
            val parameters = target.parameterTypes
            return parameters.size == 12 && parameters[1].name == DYNAMIC + "Variant" &&
                parameters[5].name == DYNAMIC + "ColorSpec\$SpecVersion"
        }
    }
}
