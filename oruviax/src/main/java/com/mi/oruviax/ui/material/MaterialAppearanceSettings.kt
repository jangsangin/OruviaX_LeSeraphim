package com.mi.oruviax.ui.material

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mi.oruviax.R
import com.mi.oruviax.ui.Appearance
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.UiKit
import com.mi.uifoundation.ThemePalette

private val specYears = listOf(2026, 2025, 2021)
private val specLabels = specYears.map { "SPEC_$it" }

internal val materialSeeds = listOf(
    0xFFF44336L, 0xFFE91E63L, 0xFF9C27B0L, 0xFF673AB7L, 0xFF3F51B5L,
    MaterialDefaultSeed, 0xFF00BCD4L, 0xFF009688L, 0xFF4FAF50L, 0xFFFFEB3BL,
    0xFFFFC107L, 0xFFFF9800L, 0xFF795548L, 0xFF607D8FL, 0xFFFF9CA8L,
)

internal fun materialPaletteRows(
    kit: UiKit, appearance: Appearance, change: (Appearance) -> Unit,
): List<Slot> = listOf(
    {
        kit.Dropdown(
            stringResource(R.string.material_color_spec), specLabels,
            specYears.indexOf(appearance.materialSpec).coerceAtLeast(0),
        ) { change(appearance.copy(materialSpec = specYears[it])) }
    },
    {
        val choices = ThemePalette.choices(appearance.materialSpec)
        kit.Dropdown(
            stringResource(R.string.material_palette_style), choices.map { it.name },
            choices.indexOf(appearance.activeMaterialPalette), showSwatch = true,
        ) {
            val palette = choices[it]
            change(if (appearance.materialSpec == 2026) appearance.copy(materialPalette2026 = palette)
                   else appearance.copy(materialPalette = palette))
        }
    },
)

@Composable
internal fun MaterialAppearanceSettings(appearance: Appearance, change: (Appearance) -> Unit) {
    ExpressiveKit.Group(null, materialPaletteRows(ExpressiveKit, appearance, change) + listOf<Slot>(
        {
            Column {
                val dynamic = appearance.materialDynamic
                ExpressiveKit.SwitchItem(
                    stringResource(R.string.material_dynamic), dynamic,
                    stringResource(if (dynamic) R.string.material_dynamic_on else R.string.material_dynamic_off),
                ) { change(appearance.copy(materialDynamic = it)) }
                AnimatedVisibility(
                    visible = !dynamic,
                    enter = expandVertically(spring(.9f, 800f), expandFrom = Alignment.Top) + fadeIn(spring(.9f, 800f)),
                    exit = shrinkVertically(spring(.9f, 800f), shrinkTowards = Alignment.Top) + fadeOut(spring(.9f, 800f)),
                ) {
                    Box(Modifier.padding(top = 2.dp)) {
                        ExpressiveCard {
                            MaterialColorPicker(appearance.materialSeed, appearance.materialSpec, appearance.activeMaterialPalette) {
                                change(appearance.copy(materialSeed = it))
                            }
                        }
                    }
                }
            }
        },
        {
            ExpressiveKit.SwitchItem(
                stringResource(R.string.material_floating_bar), appearance.materialFloating,
                stringResource(R.string.material_floating_bar_summary),
            ) { change(appearance.copy(materialFloating = it)) }
        },
        {
            ExpressiveKit.SwitchItem(
                stringResource(R.string.material_haptics), appearance.materialHaptics,
                stringResource(R.string.material_haptics_summary),
            ) { change(appearance.copy(materialHaptics = it)) }
        },
        {
            ExpressiveKit.SwitchItem(
                stringResource(R.string.material_switch_icons), appearance.materialSwitchIcons,
                stringResource(R.string.material_switch_icons_summary),
            ) { change(appearance.copy(materialSwitchIcons = it)) }
        },
    ))
}

@Composable
internal fun MaterialColorPicker(
    seed: Long?, spec: Int, palette: ThemePalette,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    select: (Long?) -> Unit,
) {
    val selectedColor = seed ?: MaterialDefaultSeed
    val options = remember(selectedColor) {
        if (selectedColor in materialSeeds) materialSeeds else listOf(selectedColor) + materialSeeds
    }
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val title = stringResource(R.string.material_palette)
    Column(Modifier.padding(vertical = 16.dp)) {
        Text(
            title, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            style = MaterialTheme.typography.labelLarge, color = labelColor,
        )
        LazyRow(
            modifier = Modifier.selectableGroup(),
            state = rememberLazyListState(options.indexOf(selectedColor)),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        ) {
            items(options, key = { it }) { option ->
                val swatch = remember(option, dark, spec, palette) { expressiveColors(Color(option), dark, spec, palette) }
                val chosen = selectedColor == option
                val hex = option.toString(16).takeLast(6).uppercase()
                Surface(
                    onClick = { select(option.takeUnless { it == MaterialDefaultSeed }) },
                    modifier = Modifier.size(72.dp).semantics {
                        role = Role.RadioButton
                        selected = chosen
                        contentDescription = "$title #$hex"
                    },
                    shape = RoundedCornerShape(20.dp), color = swatch.surfaceContainer,
                    border = if (chosen) BorderStroke(2.dp, swatch.primary) else null,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(48.dp)) {
                            drawArc(swatch.primaryContainer, 180f, 180f, true)
                            drawArc(swatch.tertiaryContainer, 0f, 180f, true)
                        }
                        if (chosen) Icon(painterResource(R.drawable.ic_check), null, tint = swatch.onPrimaryContainer)
                        else Canvas(Modifier.size(18.dp)) { drawCircle(swatch.primary) }
                    }
                }
            }
        }
    }
}
