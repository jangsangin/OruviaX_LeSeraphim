package com.mi.couiopen17

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.mi.uifoundation.SettingsResetAction
import com.mi.uifoundation.SettingsSliderLayout

@Composable
fun CouiOpen17ResetButton(
    label: String,
    onClick: () -> Unit,
    isDefault: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = SettingsResetAction(
    defaultText = stringResource(R.string.coui_open_17_default),
    restoreText = stringResource(R.string.coui_open_17_restore),
    primary = CouiOpen17Theme.colorScheme.primary,
    secondary = if (LocalCouiOpen17Dark.current) Color(0x8CFFFFFF) else Color(0x8C000000),
    textStyle = CouiOpen17Theme.textStyles.body2,
    label = label, onClick = onClick, isDefault = isDefault, modifier = modifier, enabled = enabled,
)

/** Keep the live value with its title. Only the factory reset action is end-aligned. */
@Composable
fun CouiOpen17ResetRow(
    title: String,
    resetLabel: String,
    onReset: () -> Unit,
    isDefault: Boolean,
    modifier: Modifier = Modifier,
    value: String? = null,
    enabled: Boolean = true,
    content: CouiOpen17Slot? = null,
) {
    val colors = CouiOpen17Theme.colorScheme
    val metrics = LocalPreferenceTextStyles.current
    SettingsSliderLayout(
        // A slider owns its gestures. Reporting them as a press on the containing
        // preference would fade both of the group's neighbouring dividers.
        modifier = modifier.fillMaxWidth().preferenceContact(enabled && content == null).preferenceEdges(),
        heading = {
            if (title.isNotEmpty()) Text(
                title, style = metrics?.title ?: CouiOpen17Theme.textStyles.headline1,
                fontWeight = FontWeight.Medium,
                color = if (enabled) colors.onBackground else colors.disabledOnSecondaryVariant,
            )
            if (value != null) Text(
                value, style = metrics?.summary ?: CouiOpen17Typography.preferenceBody,
                color = if (enabled) colors.onSurfaceSecondary else colors.disabledOnSecondaryVariant,
            )
        },
        action = { CouiOpen17ResetButton(resetLabel, onReset, isDefault, it, enabled) },
        content = content,
    )
}
