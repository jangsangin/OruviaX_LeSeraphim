package com.mi.oruviax.ui

import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.mi.oruviax.R
import com.mi.oruviax.scopes.AppSettingsState
import com.mi.oruviax.scopes.AppSettingsStore
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.Target
import com.mi.oruviax.scopes.WalletArtwork
import com.mi.oruviax.scopes.WalletCardCatalog

internal fun cardChoices(raw: Map<String, *>): List<Pair<String, String>> {
    val rows = raw.mapNotNull { (id, label) ->
        if (WalletArtwork.cardId.matches(id) && label is String && label.isNotBlank()) id to label else null
    }.sortedWith(compareBy({ it.second }, { it.first }))
    val counts = rows.groupingBy { it.second }.eachCount()
    return rows.map { (id, label) -> id to if (counts.getValue(label) > 1) "$label · ${id.take(6)}" else label }
}

@Composable
internal fun WalletArtworkSection(kit: UiKit, state: AppSettingsState, store: AppSettingsStore) {
    val context = LocalContext.current
    val prefs = remember(context) { WalletCardCatalog.prefs(context) }
    var cards by remember(prefs) { mutableStateOf(cardChoices(prefs.all)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> cards = cardChoices(prefs.all) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        cards = cardChoices(prefs.all)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    WalletCardContent(kit, state, store, cards)
}

@Composable
internal fun WalletCardContent(
    kit: UiKit, state: AppSettingsState, store: AppSettingsStore, cards: List<Pair<String, String>>,
) {
    val context = LocalContext.current
    val available = state.connected && Target.Wallet.available(state.packages)
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val index = cards.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val id = cards.getOrNull(index)?.first
    // A catalog update can insert a card before the current one while the photo picker is open.
    LaunchedEffect(id) { if (id != null) selected = id }
    kit.Group(stringResource(R.string.wallet_art), listOf<Slot>({
        SearchAnchor(R.string.wallet_art) {
            val unavailable = if (state.loaded && !available) stringResource(R.string.launcher_framework_unavailable) else null
            if (id == null) {
                kit.Item(stringResource(R.string.wallet_open_cards), enabled = available,
                    summary = unavailable ?: stringResource(R.string.wallet_cards_hint),
                    trailing = { kit.Chevron() }, onClick = {
                        runCatching {
                            context.startActivity(checkNotNull(context.packageManager.getLaunchIntentForPackage(Hosts.Wallet)))
                        }.onFailure { Toast.makeText(context, R.string.launcher_framework_unavailable, Toast.LENGTH_SHORT).show() }
                    })
            } else {
                kit.Dropdown(stringResource(R.string.wallet_select_card), cards.map { it.second }, index,
                    enabled = available, summary = unavailable) { selected = cards.getOrNull(it)?.first }
            }
        }
    }))
    if (id != null) key(id) { ArtworkSection(kit, state, store, cardKey = WalletArtwork.key(id)) }
}
