package com.mi.oruviax.ui

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.mi.oruviax.R
import com.mi.oruviax.scopes.AppSettingsState
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.OperatorConfig
import com.mi.oruviax.scopes.OperatorSlot
import com.mi.oruviax.scopes.unavailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

internal val operatorRegions = listOf("tw", "hk", "cn", "us")
private val regionLabels = operatorRegions.map { it.uppercase(Locale.ROOT) }
internal val popularCarriers = listOf("46692", "46697", "46601", "45400", "45403", "45406", "45412",
    "46000", "46001", "46011", "46015", "310260", "310410", "311480", "313340")
private val carrierNames = mapOf("45400" to "csl", "45403" to "3 Hong Kong", "45406" to "SmarTone",
    "45412" to "China Mobile HK", "310260" to "T-Mobile", "310410" to "AT&T", "311480" to "Verizon",
    "313340" to "Boost Mobile")

internal data class Carrier(val region: String, val numeric: String, val title: String) {
    val display = "$title · $numeric"
    val name = carrierNames[numeric] ?: buildString {
        var bytes = 0
        for (point in title.codePoints().toArray()) {
            val chars = String(Character.toChars(point))
            bytes += chars.toByteArray(Charsets.UTF_8).size
            if (bytes > 40) break
            append(chars)
        }
    }.trimEnd()

    fun applyTo(slot: OperatorSlot) = slot.copy(region = region, numeric = numeric, name = name)
}

internal fun operatorChoices(catalog: List<Carrier>, slot: OperatorSlot, showAll: Boolean) = catalog.filter {
    it.region == slot.region && (showAll || it.numeric in popularCarriers || it.numeric == slot.numeric)
}.sortedWith(compareBy<Carrier> { popularCarriers.indexOf(it.numeric).takeIf { rank -> rank >= 0 } ?: Int.MAX_VALUE }
    .thenBy { it.numeric })

internal fun operatorCatalog(context: Context): List<Carrier> =
    context.assets.open("network_identity_catalog.tsv").bufferedReader().useLines { lines ->
        lines.filter { it.isNotBlank() && !it.startsWith('#') }.map { line ->
            val (region, numeric, title) = line.split('\t', limit = 3)
            Carrier(region, numeric, title)
        }.toList()
    }

@Composable
internal fun OperatorSettings(
    kit: UiKit, settings: AppSettingsState,
    change: ((OperatorConfig) -> OperatorConfig) -> Unit,
) {
    val state = settings.options.operator
    val editable = settings.editable(Option.OperatorIdentity)
    val context = LocalContext.current.applicationContext
    val catalog by produceState(emptyList<Carrier>(), context) {
        value = withContext(Dispatchers.IO) { operatorCatalog(context) }
    }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.network_identity_title)
    kit.ExpandableRowGroup(
        title = stringResource(R.string.network_identity_group),
        expanded = state.enabled,
        header = {
            kit.FeatureSwitch(R.string.network_identity_title, state.enabled, if (!settings.loaded || editable) stringResource(R.string.network_identity_summary)
                else settings.unavailable(context, Option.OperatorIdentity), editable) { checked ->
                if (checked) confirming = true else change { it.copy(enabled = false) }
            }
        },
        body = {
            kit.JoinedRows(listOf<Slot>({
                kit.FeatureSwitch(R.string.network_identity_preserve_call_region, state.preserveCallRegion,
                    stringResource(R.string.network_identity_preserve_call_region_summary), editable) { checked ->
                    change { it.copy(preserveCallRegion = checked) }
                }
            }) + (0..1).map<Int, Slot> { index -> {
                OperatorSlotControls(kit, index, state.slot(index), catalog, editable) { update ->
                    change { current -> current.withSlot(index, update(current.slot(index))) }
                }
            } })
        },
    )
    kit.Dialog(if (!confirming || !editable || state.enabled) null else DialogSpec(
        title = title, accept = stringResource(android.R.string.ok), cancel = stringResource(android.R.string.cancel),
        summary = stringResource(R.string.network_identity_notice), dismiss = { confirming = false },
        confirm = { confirming = false; change { it.copy(enabled = true) } },
    ))
}

@Composable
private fun OperatorSlotControls(
    kit: UiKit, index: Int, slot: OperatorSlot, catalog: List<Carrier>, editable: Boolean,
    change: ((OperatorSlot) -> OperatorSlot) -> Unit,
) {
    var showAll by rememberSaveable(index) { mutableStateOf(false) }
    val choices = remember(catalog, slot.region, slot.numeric, showAll) {
        operatorChoices(catalog, slot, showAll)
    }
    fun select(carrier: Carrier) {
        change(carrier::applyTo)
    }
    kit.ExpandableRow(slot.enabled, header = {
        kit.SwitchItem("SIM ${index + 1}", slot.enabled,
            if (slot.enabled) "${slot.name} · ${slot.numeric}" else stringResource(R.string.network_identity_original),
            editable) { checked -> change { it.copy(enabled = checked) } }
    }, body = {
        kit.JoinedRows(listOf<Slot>({
            kit.Dropdown(stringResource(R.string.network_identity_region), regionLabels,
                operatorRegions.indexOf(slot.region), editable && catalog.isNotEmpty()) { selected ->
                val region = operatorRegions[selected]
                if (slot.region != region) catalog.firstOrNull { it.region == region && it.numeric in popularCarriers }?.let(::select)
            }
        }, {
            kit.Dropdown(stringResource(R.string.network_identity_list), listOf(
                stringResource(R.string.network_identity_popular), stringResource(R.string.network_identity_all),
            ), if (showAll) 1 else 0, editable) { showAll = it == 1 }
        }, {
            val labels = remember(choices) { choices.map { it.display } }
            kit.Dropdown(stringResource(R.string.network_identity_operator), labels,
                choices.indexOfFirst { it.numeric == slot.numeric }, editable && choices.isNotEmpty()) {
                choices.getOrNull(it)?.let(::select)
            }
        }))
    })
}
