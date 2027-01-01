package com.mi.oruviax.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mi.oruviax.R

data class DialogSpec(
    val title: String,
    val accept: String,
    val dismiss: () -> Unit,
    val summary: String? = null,
    val cancel: String? = null,
    val confirm: () -> Unit = dismiss,
    val decline: () -> Unit = dismiss,
    val content: Slot? = null,
    val acceptEnabled: Boolean = true,
    val destructive: Boolean = false,
)

@Composable
internal fun UiKit.ChoiceDialog(
    title: String, options: List<String>, selected: Int, dismiss: () -> Unit, choose: (Int) -> Unit
): DialogSpec {
    return DialogSpec(title, stringResource(R.string.cancel), dismiss, content = {
        Column(Modifier.selectableGroup()) {
            options.forEachIndexed { index, text ->
                Choice(text, index == selected) { dismiss(); choose(index) }
            }
        }
    })
}
