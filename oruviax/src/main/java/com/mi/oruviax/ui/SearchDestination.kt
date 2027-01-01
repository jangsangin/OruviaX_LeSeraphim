package com.mi.oruviax.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mi.oruviax.ui.navigation.Page
import kotlinx.coroutines.delay

/** One navigation stack owns one pending request. Ordinary launches never replay the last search. */
internal class SearchNavigation {
    var pending: SmartTarget? = null
}

internal val LocalSearchNavigation = staticCompositionLocalOf<SearchNavigation?> { null }

private class Anchor {
    val requester = BringIntoViewRequester()
    var size = IntSize.Zero
    val highlight = Animatable(0f)
}

private class SearchFocus(target: SmartTarget) {
    // A disabled expansion may hide the requested control. Reveal the closest visible
    // parent without opening it, changing preferences or requesting keyboard focus.
    val chain = generateSequence(target) { row -> row.parent?.let { smartTargetsByTitle[it] } }
        .map { it.anchor }.toList()
    val rows = mutableMapOf<Int, Anchor>()
}

private val LocalSearchFocus = staticCompositionLocalOf<SearchFocus?> { null }

@Composable
internal fun SearchDestination(page: Page, content: Slot) {
    val navigation = LocalSearchNavigation.current
    val focus = remember(page) {
        navigation?.pending?.takeIf { it.page == page }?.let(::SearchFocus)
    }
    if (focus == null) {
        content()
        return
    }
    val margin = with(LocalDensity.current) { 104.dp.toPx() }
    LaunchedEffect(focus) {
        navigation?.pending = null
        // Wait for the first layout and the incoming page's expandable rows.
        delay(180)
        val anchor = focus.chain.firstNotNullOfOrNull { title ->
            focus.rows[title]?.takeIf { it.size.height > 0 }
        } ?: return@LaunchedEffect
        anchor.requester.bringIntoView(Rect(0f, -margin, anchor.size.width.toFloat(), anchor.size.height + margin))
        anchor.highlight.animateTo(.21f, tween(160))
        delay(550)
        anchor.highlight.animateTo(0f, tween(550))
    }
    CompositionLocalProvider(LocalSearchFocus provides focus, content = content)
}

@Composable
internal fun SearchAnchor(title: Int, content: Slot) {
    val focus = LocalSearchFocus.current
    if (focus == null || title !in focus.chain) {
        content()
        return
    }
    val anchor = remember(focus, title) { Anchor() }
    DisposableEffect(focus, title) {
        // A switch and its percentage slider can share a title. Prefer the header.
        focus.rows.putIfAbsent(title, anchor)
        onDispose { focus.rows.remove(title, anchor) }
    }
    val color = LocalPalette.current.primary
    Box(Modifier.testTag("searchAnchor-$title").onSizeChanged { anchor.size = it }
        .bringIntoViewRequester(anchor.requester).drawWithContent {
            drawContent()
            val alpha = anchor.highlight.value
            if (alpha > 0f) drawRect(color.copy(alpha = alpha))
        }) { content() }
}

@Composable
internal fun UiKit.FeatureSwitch(
    title: Int, checked: Boolean, summary: String? = null, enabled: Boolean = true, change: (Boolean) -> Unit,
) = SearchAnchor(title) { SwitchItem(stringResource(title), checked, summary, enabled, change) }

@Composable
internal fun UiKit.FeatureDropdown(
    title: Int, items: List<String>, selected: Int, enabled: Boolean, summary: String? = null, select: (Int) -> Unit,
) = SearchAnchor(title) { Dropdown(stringResource(title), items, selected, enabled, summary = summary, select = select) }
