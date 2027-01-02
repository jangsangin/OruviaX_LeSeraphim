package com.mi.oruviax.ui.systemui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mi.oruviax.R
import com.mi.oruviax.systemui.MonetSettings
import com.mi.oruviax.systemui.MonetSettings.Palette
import com.mi.oruviax.systemui.MonetSettings.Spec
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.UiKit
import com.mi.oruviax.ui.material.materialSeeds
import com.mi.uifoundation.color2026.dynamiccolor.ColorSpec.SpecVersion
import com.mi.uifoundation.color2026.dynamiccolor.ColorSpecs
import com.mi.uifoundation.color2026.dynamiccolor.DynamicScheme
import com.mi.uifoundation.color2026.dynamiccolor.Variant
import com.mi.uifoundation.color2026.hct.Hct
import com.mi.uifoundation.color2026.palettes.TonalPalette
import com.mi.uifoundation.color2026.scheme.SchemeCmf
import java.util.Optional
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// Preset seeds are independent of the user's palette and spec overrides.
private val androidSeeds = listOf(
    0xFFFFFF00L, 0xFFFFB2B5L, 0xFFFFB868L, 0xFFE9C44AL, 0xFFBAF293L, 0xFF96CBFFL, 0xFFCBBFFFL, 0xFFF5ACFBL,
)
private val material500 = listOf(
    0xFFF44336L, 0xFFE91E63L, 0xFF9C27B0L, 0xFF673AB7L, 0xFF3F51B5L, 0xFF2196F3L,
    0xFF03A9F4L, 0xFF00BCD4L, 0xFF009688L, 0xFF4CAF50L, 0xFF8BC34AL, 0xFFCDDC39L,
    0xFFFFEB3BL, 0xFFFFC107L, 0xFFFF9800L, 0xFFFF5722L, 0xFF795548L, 0xFF9E9E9EL, 0xFF607D8BL,
)
internal val monetSeeds = (androidSeeds + material500 + materialSeeds).distinct()

internal fun Long.rgbHex() = "%06X".format(this and 0xffffffL)

@Composable
internal fun MonetSeedPicker(
    kit: UiKit, tag: Modifier, title: String, values: Map<String, *>, enabled: Boolean,
    edit: () -> Unit, save: (Long) -> Unit,
) {
    val seed = MonetSettings.opaqueSeed(values[MonetSettings.SEED] as? Long)
    val spec = Spec.entries.firstOrNull { it.id == values[MonetSettings.SPEC] }
    val palette = Palette.entries.firstOrNull { it.id == values[MonetSettings.PALETTE] } ?: Palette.TONAL_SPOT
    // The dark card can be translucent white over a black surface.
    val dark = kit.palette.foreground.luminance() > .5f
    kit.JoinedRows(listOf<Slot>(
        { kit.GroupContent { SeedGrid(kit, seed, dark, spec, palette, enabled, save) } },
        {
            kit.Item(title, tag, summary = "#${seed.rgbHex()}", enabled = enabled, onClick = edit,
                leading = {
                    val swatch = remember(seed, dark, spec, palette) {
                        SeedSwatch(monetPreview(seed.toInt(), dark, spec, palette))
                    }
                    SeedCircle(seed, swatch, Modifier.size(36.dp))
                }, trailing = { kit.Chevron() })
        },
    ))
}

private class SeedSwatch(scheme: DynamicScheme) {
    val surface = Color(scheme.surfaceContainer)
    val primary = Color(scheme.primary)
    val top = Color(scheme.primaryContainer)
    val bottom = Color(scheme.tertiaryContainer)
}

@Composable
private fun SeedCircle(seed: Long, swatch: SeedSwatch?, modifier: Modifier) {
    Canvas(modifier) {
        val raw = Color(seed.toInt())
        drawArc(swatch?.top ?: raw, 180f, 180f, true)
        drawArc(swatch?.bottom ?: raw, 0f, 180f, true)
        drawCircle(raw, radius = size.minDimension * .26f)
    }
}

@Composable
private fun SeedGrid(
    kit: UiKit, seed: Long, dark: Boolean, spec: Spec?, palette: Palette, enabled: Boolean,
    save: (Long) -> Unit,
) {
    val title = stringResource(R.string.su_monet_seed_presets)
    val swatches by produceState(emptyList<SeedSwatch>(), dark, spec, palette) {
        value = withContext(Dispatchers.Default) {
            monetSeeds.map {
                ensureActive()
                SeedSwatch(monetPreview(it.toInt(), dark, spec, palette))
            }
        }
    }
    val shape = RoundedCornerShape(15.dp)
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        BasicText(title, Modifier.padding(bottom = 12.dp), style = kit.bodyMedium.copy(color = kit.palette.secondary))
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            val gap = 6.dp
            val columns = ((maxWidth + gap) / (48.dp + gap)).toInt().coerceIn(1, 6)
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                for (start in monetSeeds.indices step columns) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (index in start until start + columns) {
                            val cell = Modifier.weight(1f).height(52.dp)
                            if (index >= monetSeeds.size) {
                                Spacer(cell)
                                continue
                            }
                            val option = monetSeeds[index]
                            val selected = option == seed
                            val swatch = swatches.getOrNull(index)
                            val outline = swatch?.primary ?: kit.palette.primary
                            Box(cell.clip(shape).background(swatch?.surface ?: kit.palette.card)
                                .then(if (selected) Modifier.border(2.dp, outline, shape) else Modifier)
                                .selectable(selected, enabled, Role.RadioButton) { save(option) }
                                .semantics { contentDescription = "$title #${option.rgbHex()}" },
                                contentAlignment = Alignment.Center) {
                                SeedCircle(option, swatch, Modifier.size(36.dp))
                                if (selected) {
                                    Icon(painterResource(R.drawable.ic_check), null,
                                        Modifier.size(22.dp).background(outline, CircleShape).padding(2.dp),
                                        tint = if (outline.luminance() > .18f) Color.Black else Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private class SystemPreviewScheme(
    source: Hct, role: Variant, dark: Boolean, version: SpecVersion,
    primary: TonalPalette, secondary: TonalPalette, tertiary: TonalPalette,
    neutral: TonalPalette, neutralVariant: TonalPalette, error: Optional<TonalPalette>,
) : DynamicScheme(source, role, dark, 0.0, Platform.PHONE, version,
    primary, secondary, tertiary, neutral, neutralVariant, error) {
    override fun useAndroid17Tones() = true
}

// SystemUI builds the tonal palettes before applying the requested spec to the color roles.
internal fun monetPreview(seed: Int, dark: Boolean, spec: Spec?, palette: Palette): DynamicScheme {
    val source = Hct.fromInt(seed)
    val platform = DynamicScheme.Platform.PHONE
    val version = when (spec) {
        Spec.SPEC_2021 -> SpecVersion.SPEC_2021
        Spec.SPEC_2025 -> SpecVersion.SPEC_2025
        Spec.SPEC_2026, null -> SpecVersion.SPEC_2026
    }
    val family = when (palette) {
        Palette.SPRITZ -> Variant.NEUTRAL
        Palette.TONAL_SPOT -> Variant.TONAL_SPOT
        Palette.VIBRANT -> Variant.VIBRANT
        Palette.EXPRESSIVE -> Variant.EXPRESSIVE
        Palette.RAINBOW -> Variant.RAINBOW
        Palette.FRUIT_SALAD -> Variant.FRUIT_SALAD
        Palette.MONOCHROMATIC, Palette.CLOCK, Palette.CLOCK_VIBRANT -> Variant.MONOCHROME
        Palette.CONTENT -> Variant.CONTENT
        Palette.CMF -> Variant.CMF
    }
    val role = when {
        spec == Spec.SPEC_2026 -> Variant.CMF
        spec == Spec.SPEC_2025 && family in listOf(Variant.MONOCHROME, Variant.RAINBOW,
            Variant.FRUIT_SALAD, Variant.CONTENT) -> Variant.TONAL_SPOT
        else -> family
    }
    if (palette == Palette.CMF) {
        val cmf = SchemeCmf(source, dark, 0.0)
        return SystemPreviewScheme(source, role, dark, version, cmf.primaryPalette, cmf.secondaryPalette,
            cmf.tertiaryPalette, cmf.neutralPalette, cmf.neutralVariantPalette, Optional.of(cmf.errorPalette))
    }
    if (palette == Palette.CLOCK || palette == Palette.CLOCK_VIBRANT) {
        val chroma = source.chroma
        fun tone(offset: Double, saturation: Double) = TonalPalette.fromHueAndChroma(source.hue + offset, saturation)
        val neutral = tone(0.0, 0.0)
        val vibrant = palette == Palette.CLOCK_VIBRANT
        val boosted = maxOf(chroma, 70.0)
        return SystemPreviewScheme(source, role, dark, version,
            tone(0.0, if (vibrant) boosted else maxOf(chroma, 20.0)),
            if (vibrant) tone(20.0, boosted) else tone(10.0, (chroma * .85).coerceIn(17.0, 40.0)),
            if (vibrant) tone(60.0, boosted) else tone(20.0, maxOf(chroma + 20.0, 50.0)),
            neutral, neutral, Optional.empty())
    }
    return with(ColorSpecs.get(SpecVersion.SPEC_2026)) {
        SystemPreviewScheme(source, role, dark, version,
            getPrimaryPalette(family, source, dark, platform, 0.0),
            getSecondaryPalette(family, source, dark, platform, 0.0),
            getTertiaryPalette(family, source, dark, platform, 0.0),
            getNeutralPalette(family, source, dark, platform, 0.0),
            getNeutralVariantPalette(family, source, dark, platform, 0.0),
            getErrorPalette(family, source, dark, platform, 0.0))
    }
}
