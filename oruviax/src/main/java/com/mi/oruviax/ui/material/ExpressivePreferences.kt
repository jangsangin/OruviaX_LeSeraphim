@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

// Adapted from ONextBox 78f5058, SettingsComponents, SettingsMainPage, SettingsPreferenceRows and FeatureSettingsSliders.
package com.mi.oruviax.ui.material

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.sp
import com.mi.oruviax.R
import com.mi.oruviax.ui.Slot
import com.mi.uifoundation.SettingsDataList
import com.mi.uifoundation.SettingsListGroup
import com.mi.uifoundation.SettingsSliderLayout
import com.mi.uifoundation.SettingsResetAction

private val RowGap = 2.dp
private data class Segment(val first: Boolean, val last: Boolean, val shapes: ListItemShapes)
private val LocalSegment = compositionLocalOf<Segment?> { null }

@Composable
internal fun ExpressiveGroupTitle(title: String) {
    Text(
        title, modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp).heightIn(min = 16.dp),
        style = MaterialTheme.typography.labelMedium, fontSize = 12.sp,
        fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun ExpressiveSection(
    title: String?, bottomPadding: Dp?, content: @Composable ColumnScope.() -> Unit,
) {
    if (title != null) ExpressiveGroupTitle(title)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = bottomPadding ?: 13.dp),
        verticalArrangement = Arrangement.spacedBy(RowGap),
        content = content,
    )
}

@Composable
internal fun ExpressiveGroup(title: String?, items: List<Slot>, bottomPadding: Dp?) {
    ExpressiveSection(title, bottomPadding) {
        items.forEachIndexed { index, item ->
            ExpressiveGroupRow(index, items.size, item)
        }
    }
}

@Composable
private fun ExpressiveGroupRow(index: Int, count: Int, item: Slot) {
    ExpressiveSegment(index == 0, index == count - 1, content = item)
}

// A nested list occupies its parent's slot. Only its outermost rows can inherit
// the large corners. Leave the gaps transparent, including during a collapse.
@Composable
private fun ExpressiveSegment(first: Boolean, last: Boolean, animateBottom: Boolean = false, content: Slot) {
    val index = if (first) 0 else 1
    val defaults = ListItemDefaults.segmentedShapes(index, index + if (last) 1 else 2)
    val shapes = when {
        animateBottom -> {
            val bottom by animateDpAsState(if (last) 16.dp else 4.dp,
                animationSpec = spring(dampingRatio = .9f, stiffness = 800f), label = "segmentCorner")
            val top = if (first) 16.dp else 4.dp
            defaults.copy(shape = RoundedCornerShape(top, top, bottom, bottom))
        }
        first && last -> defaults.copy(shape = MaterialTheme.shapes.large)
        else -> defaults
    }
    CompositionLocalProvider(LocalSegment provides Segment(first, last, shapes), content = content)
}

@Composable
internal fun ExpressiveJoinedRows(items: List<Slot>, modifier: Modifier) {
    val parent = LocalSegment.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RowGap)) {
        items.forEachIndexed { index, item ->
            ExpressiveSegment(
                first = index == 0 && parent?.first != false,
                last = index == items.lastIndex && parent?.last != false,
                content = item,
            )
        }
    }
}

@Composable
internal fun ExpressiveDataList(
    modifier: Modifier, padding: PaddingValues, groups: List<SettingsListGroup>,
    state: LazyListState, row: @Composable (Int, Int) -> Unit,
) {
    SettingsDataList(modifier, padding, state, groups, RowGap, { ExpressiveGroupTitle(it) }) { group, index ->
        val section = groups[group]
        if (section.standalone) row(group, index)
        else ExpressiveGroupRow(index, section.count) { row(group, index) }
    }
}

@Composable
internal fun ExpressiveExpandableRow(expanded: Boolean, header: Slot, body: Slot, modifier: Modifier) {
    val parent = LocalSegment.current
    Column(modifier.fillMaxWidth()) {
        ExpressiveSegment(
            first = parent?.first != false, last = !expanded && parent?.last != false,
            animateBottom = true, content = header,
        )
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(dampingRatio = .9f, stiffness = 800f), expandFrom = Alignment.Top) +
                fadeIn(spring(dampingRatio = .9f, stiffness = 800f)),
            exit = shrinkVertically(spring(dampingRatio = .9f, stiffness = 800f), shrinkTowards = Alignment.Top) +
                fadeOut(spring(dampingRatio = .9f, stiffness = 800f)),
        ) {
            Column(Modifier.fillMaxWidth().padding(top = RowGap)) {
                ExpressiveSegment(first = false, last = parent?.last != false, content = body)
            }
        }
    }
}

@Composable
internal fun ExpressiveCard(content: Slot) {
    Surface(
        modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceBright,
        shape = LocalSegment.current?.shapes?.shape ?: MaterialTheme.shapes.large, content = content,
    )
}

@Composable
internal fun ExpressivePreferenceRow(
    title: String, modifier: Modifier, summary: String?, onClick: (() -> Unit)?,
    enabled: Boolean, trailing: Slot, leading: Slot?, below: Slot?,
) {
    val shapes = LocalSegment.current?.shapes ?: ListItemDefaults.segmentedShapes(0, 1)
    val theme = MaterialTheme.colorScheme
    val colors = ListItemDefaults.segmentedColors(
        containerColor = theme.surfaceBright, disabledContainerColor = theme.surfaceBright,
        supportingContentColor = theme.onSurfaceVariant,
    )
    val supporting: Slot? = summary?.takeIf(String::isNotBlank)?.let { label -> { Text(label) } }
    val actions: Slot = { Row(verticalAlignment = Alignment.CenterVertically) { trailing() } }
    val row: Slot = {
        if (onClick == null) {
            SegmentedListItem(
                modifier = modifier.fillMaxWidth(), enabled = enabled, shapes = shapes, colors = colors,
                leadingContent = leading, supportingContent = supporting, trailingContent = actions,
                verticalAlignment = Alignment.CenterVertically,
            ) { Text(title) }
        } else {
            SegmentedListItem(
                onClick = onClick, modifier = modifier.fillMaxWidth(), enabled = enabled, shapes = shapes, colors = colors,
                leadingContent = leading, supportingContent = supporting, trailingContent = actions,
                verticalAlignment = Alignment.CenterVertically,
            ) { Text(title) }
        }
    }
    if (below == null) row() else ExpressiveCard {
        Column {
            row()
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { below() }
        }
    }
}

@Composable
internal fun ExpressiveSliderRow(
    title: String, displayValue: String, enabled: Boolean, resetLabel: String,
    reset: () -> Unit, isDefault: Boolean, slider: Slot,
) {
    val colors = MaterialTheme.colorScheme
    val tint = colors.onSurface.copy(alpha = if (enabled) 1f else .38f)
    val secondary = if (enabled) colors.onSurfaceVariant else tint
    ExpressiveCard {
        SettingsSliderLayout(
            heading = {
                if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.bodyLarge, color = tint)
                Text(displayValue, style = MaterialTheme.typography.bodyMedium, color = secondary)
            },
            action = { modifier ->
                SettingsResetAction(
                    defaultText = stringResource(R.string.slider_default),
                    restoreText = stringResource(R.string.slider_restore),
                    primary = colors.primary, secondary = secondary,
                    textStyle = MaterialTheme.typography.labelLarge,
                    label = resetLabel, onClick = reset, isDefault = isDefault,
                    modifier = modifier, enabled = enabled,
                )
            },
            content = slider,
        )
    }
}

@Composable
internal fun ExpressiveDropdown(
    title: String, items: List<String>, selected: Int, enabled: Boolean,
    showSwatch: Boolean, summary: String?, disabledItems: Set<Int>, select: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(IntOffset.Zero) }
    val active = enabled && items.isNotEmpty()
    val dismiss = { expanded = false }
    Box(Modifier.fillMaxWidth().pointerInput(Unit) {
        awaitEachGesture {
            // Observe the position only. SegmentedListItem must receive the entire gesture.
            anchor = awaitFirstDown(requireUnconsumed = false).position.round()
        }
    }) {
        ExpressiveKit.Item(
            title = title, summary = summary, enabled = active,
            modifier = Modifier.semantics { role = Role.DropdownList },
            onClick = { expanded = !expanded },
            trailing = {
                val colors = MaterialTheme.colorScheme
                Row(
                    modifier = Modifier.fillMaxWidth(if (showSwatch) .55f else .3f),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showSwatch) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Box(Modifier.size(12.dp).background(colors.primary, CircleShape))
                            Box(Modifier.size(12.dp).background(colors.secondary, CircleShape))
                            Box(Modifier.size(12.dp).background(colors.tertiary, CircleShape))
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(items.getOrNull(selected).orEmpty(),
                        color = if (active) colors.primary else colors.onSurface.copy(alpha = .38f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
        )
        // The zero-height anchor lets the platform place the popup above or below the tap.
        Box(Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(Constraints())
            layout(if (constraints.hasBoundedWidth) constraints.maxWidth else 0, 0) {
                placeable.place(anchor.x, anchor.y)
            }
        }) {
            ExpressiveKit.Menu(expanded && active, dismiss) {
                items.forEachIndexed { index, item ->
                    SelectableDropdownMenuItem(
                        text = { Text(item) }, selected = selected == index,
                        enabled = index !in disabledItems,
                        shapes = MenuDefaults.itemShape(index, items.size),
                        selectedLeadingIcon = {
                            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(MenuDefaults.LeadingIconSize))
                        },
                        onClick = {
                            if (expanded && active && index !in disabledItems) {
                                dismiss()
                                select(index)
                            }
                        },
                    )
                }
            }
        }
    }
}
