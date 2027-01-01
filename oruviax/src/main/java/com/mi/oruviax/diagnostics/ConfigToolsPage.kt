package com.mi.oruviax.diagnostics

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.mi.oruviax.R
import com.mi.oruviax.launcher.LAUNCHER_GROUP
import com.mi.oruviax.launcher.launcherController
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.ui.DialogSpec
import com.mi.oruviax.ui.PageColumn
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.UiKit
import com.mi.oruviax.ui.systemui.UiCatalog
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ConfigAction(val title: Int, val summary: Int, val success: Int) {
    Restore(R.string.config_restore, R.string.config_restore_note, R.string.config_restored),
    Delete(R.string.config_delete, R.string.config_delete_note, R.string.config_deleted),
    FromCopy(R.string.config_from_copy, R.string.config_copy_note, R.string.config_restored),
    Sync(R.string.config_resync, R.string.config_sync_note, R.string.config_synced),
}

private fun configDate(time: Long) =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(time))

private data class ConfigPanel(val report: ConfigReport?, val chosen: ConfigSnapshot?, val error: Int) {
    val key = chosen?.id ?: if (report == null) -1L else 0L
}

// A fading page can still receive a tap or be read aloud. Keep only the current layer interactive.
private fun Modifier.currentPanel(active: Boolean) = if (active) this else
    clearAndSetSemantics { }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }

private fun configFailure(error: Throwable) = when (error) {
    is ConfigChanged -> R.string.config_changed
    is ConfigRollbackFailed -> R.string.config_rollback_error
    is ConfigScopeMissing -> R.string.config_scope_error
    is BackupUnreadable -> R.string.config_import_error
    is ConfigCopyFailed -> R.string.config_copy_error
    else -> R.string.config_error
}

@Composable
internal fun ConfigToolsPage(kit: UiKit, snapshots: Boolean, back: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    var report by remember(snapshots) { mutableStateOf<ConfigReport?>(null) }
    var selected by rememberSaveable(snapshots) { mutableStateOf<Long?>(null) }
    var dialog by remember { mutableStateOf<ConfigAction?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }

    fun refresh(success: Int = 0, write: (() -> Unit)? = null) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                if (write != null) {
                    // Leaving the page must not interrupt a paired commit or controller refresh.
                    withContext(NonCancellable) {
                        try {
                            withContext(Dispatchers.IO) { write() }
                        } finally {
                            app.launcherController.refresh()
                            app.appSettingsStore.refresh()
                        }
                    }
                    Toast.makeText(context, success, Toast.LENGTH_SHORT).show()
                }
                val fresh = withContext(Dispatchers.IO) {
                    val current = ConfigTools.report(app)
                    if (snapshots) current else current.copy(receipts = DiagnosticData.receipts(app))
                }
                report = fresh
                if (fresh.snapshots.none { it.id == selected }) selected = null
                error = 0
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                error = configFailure(failure)
                if (write != null) {
                    withContext(Dispatchers.IO) { runCatching { ConfigTools.report(app) }.getOrNull() }
                        ?.let { report = it.copy(receipts = report?.receipts.orEmpty()) }
                }
            } finally {
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) refresh(R.string.config_import_done) {
            val text = checkNotNull(app.contentResolver.openInputStream(uri)).use { it.readNBytes(ONextBoxBackup.MAX_BYTES + 1) }
            check(text.size <= ONextBoxBackup.MAX_BYTES)
            ConfigTools.import(app, text.decodeToString())
        }
    }

    LaunchedEffect(snapshots) { refresh() }
    val data = report
    val chosen = data?.snapshots?.find { it.id == selected }
    val panel = ConfigPanel(data, chosen, error)
    val listScroll = rememberScrollState()
    val title = when {
        chosen != null -> configDate(chosen.id)
        snapshots -> stringResource(R.string.config_snapshots)
        else -> stringResource(R.string.config_sync)
    }
    BackHandler(chosen != null && dialog == null) { selected = null }
    kit.Frame(title, back = { if (chosen != null) selected = null else back() }, action = {
        DiagnosticToolbarRefresh(kit, busy, Modifier.testTag("configRefresh")) { refresh() }
    }, bottom = {}) { padding ->
        AnimatedContent(
            targetState = panel, contentKey = { it.key }, label = "Configuration panel",
            modifier = Modifier.fillMaxSize().clipToBounds(),
            transitionSpec = {
                val direction = when {
                    initialState.report == null -> 0
                    targetState.chosen != null -> 1
                    else -> -1
                }
                val enter = fadeIn(tween(170, delayMillis = 85)) +
                    slideInHorizontally(tween(245)) { direction * it / 16 }
                val exit = fadeOut(tween(85)) + slideOutHorizontally(tween(130)) { -direction * it / 24 }
                (enter togetherWith exit).using(null)
            },
        ) { shown ->
            Box(Modifier.fillMaxSize().currentPanel(shown.key == panel.key)) {
                val scroll = if (shown.report != null && shown.chosen == null) listScroll else rememberScrollState()
                kit.PageColumn(padding, scroll) {
                    if (shown.error != 0) kit.Group(null, listOf<Slot>({
                        kit.Item(stringResource(R.string.config_last_error), summary = stringResource(shown.error))
                    }))
                    val current = shown.report
                    if (current == null) {
                        if (shown.error == 0) kit.Group(null, listOf<Slot>({
                            kit.Item(stringResource(R.string.diagnostics_loading))
                        }))
                        return@PageColumn
                    }
                    if (current.remote == null) kit.Group(null, listOf<Slot>({
                        kit.Item(stringResource(R.string.config_unavailable), summary = stringResource(R.string.config_connect))
                    }))
                    when {
                        !snapshots -> ConfigSync(kit, current, busy) { dialog = it }
                        shown.chosen == null -> ConfigList(kit, current, busy, select = { selected = it }, save = {
                            refresh(R.string.config_saved) { ConfigTools.save(app) }
                        }, import = { picker.launch(arrayOf("application/json", "text/*", "application/octet-stream")) })
                        else -> ConfigDetails(kit, current, shown.chosen, busy) { dialog = it }
                    }
                }
            }
        }
    }
    kit.Dialog(dialog?.let { action ->
        DialogSpec(
            title = stringResource(action.title),
            summary = listOfNotNull(chosen?.let { configDate(it.id) }, stringResource(action.summary)).joinToString("\n"),
            accept = stringResource(R.string.confirm), cancel = stringResource(R.string.cancel),
            dismiss = { dialog = null },
            confirm = {
                dialog = null
                if (data != null) refresh(action.success) {
                    when (action) {
                        ConfigAction.Delete -> ConfigTools.delete(app, checkNotNull(chosen).id)
                        ConfigAction.Restore -> ConfigTools.restore(app, data, checkNotNull(chosen))
                        ConfigAction.FromCopy -> ConfigTools.restore(app, data, null)
                        ConfigAction.Sync -> ConfigTools.resync(app, data)
                    }
                }
            },
        )
    })
}

@Composable
private fun ConfigList(kit: UiKit, data: ConfigReport, busy: Boolean, select: (Long) -> Unit, save: () -> Unit,
    import: () -> Unit) {
    kit.Group(null, listOf<Slot>({
        kit.Item(stringResource(R.string.config_save), summary = stringResource(R.string.config_save_note),
            enabled = data.remote != null, onClick = { if (!busy) save() })
    }, {
        kit.Item(stringResource(R.string.config_import), summary = stringResource(R.string.config_import_note),
            enabled = data.remote != null, onClick = { if (!busy) import() })
    }))
    kit.Group(stringResource(R.string.config_history), buildList<Slot> {
        if (data.snapshots.isEmpty()) add { kit.Item(stringResource(R.string.config_empty)) }
        for (snapshot in data.snapshots) add {
            val note = when {
                snapshot.values == null -> R.string.config_invalid
                snapshot.backup -> R.string.config_backup
                else -> null
            }
            kit.Item(configDate(snapshot.id), summary = note?.let { stringResource(it) },
                onClick = { if (!busy) select(snapshot.id) }, trailing = { kit.Chevron() })
        }
    })
}

@Composable
private fun ConfigDetails(
    kit: UiKit, data: ConfigReport, selected: ConfigSnapshot, busy: Boolean, confirm: (ConfigAction) -> Unit,
) {
    var previous by rememberSaveable(selected.id) { mutableStateOf(false) }
    val earlier = data.snapshots.getOrNull(data.snapshots.indexOf(selected) + 1)
    val values = selected.values
    if (values != null) {
        val useEarlier = previous && earlier?.values != null
        kit.Group(null, listOf<Slot>({
            kit.SwitchItem(stringResource(R.string.config_previous), useEarlier,
                summary = earlier?.let { configDate(it.id) } ?: stringResource(R.string.config_no_previous),
                enabled = earlier?.values != null, change = { previous = it })
        }))
        val before = if (useEarlier) earlier.values else data.remote
        if (before != null) ConfigDiff(kit, before, values,
            if (useEarlier) R.string.config_previous_diff else R.string.config_current_diff)
    } else kit.Group(null, listOf<Slot>({ kit.Item(stringResource(R.string.config_invalid)) }))
    kit.Group(null, listOf<Slot>({
        kit.Item(stringResource(R.string.config_restore), summary = stringResource(R.string.config_restore_note),
            enabled = data.remote != null && values != null && data.remote != values,
            onClick = { if (!busy) confirm(ConfigAction.Restore) })
    }, {
        kit.Item(stringResource(R.string.config_delete), onClick = { if (!busy) confirm(ConfigAction.Delete) })
    }))
}

@Composable
private fun ConfigSync(kit: UiKit, data: ConfigReport, busy: Boolean, confirm: (ConfigAction) -> Unit) {
    val remote = data.remote
    val local = data.local
    val unavailable = stringResource(R.string.config_unavailable)
    val hashes = remember(remote) { remote?.mapValues { (group, values) -> ConfigTools.receipt(group, values) } }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    for (group in configGroups) {
        val copy = local?.get(group)
        val active = remote?.get(group)
        val status = when {
            copy == null || active == null -> R.string.config_unavailable
            copy == active -> R.string.config_match
            else -> R.string.config_mismatch
        }
        val time = data.timestamps[group]?.takeIf { it > 0 }?.let(::configDate)
        val localHash = remember(copy, group) { copy?.let { ConfigTools.receipt(group, it) } }
        val open = expanded == group
        kit.ExpandableRowGroup(expanded = open, header = {
            kit.Item(groupName(group), summary = stringResource(status),
                modifier = Modifier.expansionState(open),
                onClick = { expanded = if (open) null else group }, trailing = { kit.ExpandArrow(open) })
        }, body = {
            kit.JoinedRows(listOf<Slot>({
                SelectionContainer { kit.DataItem(stringResource(R.string.config_copy), localHash ?: unavailable) }
            }, {
                SelectionContainer {
                    kit.DataItem(stringResource(R.string.config_readback), hashes?.get(group) ?: unavailable)
                }
            }, {
                ConfigReadout(kit, stringResource(R.string.config_confirmed, time ?: unavailable))
            }))
        })
    }
    val conflict = local != null && remote != null && local != remote
    kit.Group(null, buildList<Slot> {
        add {
            kit.Item(stringResource(R.string.config_resync), summary = stringResource(R.string.config_sync_note),
                enabled = remote != null, onClick = { if (!busy) confirm(ConfigAction.Sync) })
        }
        if (conflict) add {
            kit.Item(stringResource(R.string.config_from_copy), summary = stringResource(R.string.config_copy_note),
                onClick = { if (!busy) confirm(ConfigAction.FromCopy) })
        }
    })
    if (local != null && remote != null && local != remote) ConfigDiff(kit, remote, local, R.string.config_copy_diff)
    var processKey by rememberSaveable { mutableStateOf<String?>(null) }
    kit.Group(stringResource(R.string.config_receipts), buildList<Slot> {
        for ((process, receipts) in data.receipts.toSortedMap()) for ((group, digest) in receipts) {
            if (group !in configGroups) continue
            add {
                val match = when {
                    hashes == null -> R.string.config_unavailable
                    digest == hashes[group] -> R.string.config_match
                    else -> R.string.config_mismatch
                }
                val id = "$process/$group"
                ConfigDisclosure(kit, process, "${groupName(group)} · ${stringResource(match)}",
                    expanded = processKey == id, toggle = { processKey = id.takeUnless { it == processKey } }) {
                    ConfigReadout(kit, digest)
                }
            }
        }
        if (isEmpty()) add { kit.Item(stringResource(R.string.config_no_receipts)) }
    })
}

@Composable
private fun groupName(group: String) = stringResource(
    when (group) {
        LAUNCHER_GROUP -> R.string.onextbox_section_system_desktop
        com.mi.oruviax.seraphim.SERAPHIM_GROUP -> R.string.seraphim_group
        else -> R.string.config_features
    },
)

@Composable
internal fun Modifier.expansionState(expanded: Boolean): Modifier {
    val description = stringResource(if (expanded) R.string.expanded else R.string.collapsed)
    return semantics { stateDescription = description }
}

@Composable
internal fun ConfigDisclosure(
    kit: UiKit, title: String, summary: String?, expanded: Boolean, toggle: () -> Unit, body: Slot,
) {
    kit.ExpandableRow(expanded = expanded, header = {
        kit.Item(title, modifier = Modifier.expansionState(expanded), summary = summary,
            onClick = toggle, trailing = { kit.ExpandArrow(expanded) })
    }, body = body)
}

@Composable
internal fun ConfigReadout(kit: UiKit, text: String) {
    val style = kit.bodyMedium.copy(color = kit.palette.secondary)
    kit.GroupContent {
        SelectionContainer {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                // Keep a large package selection below the Android text layout height limit.
                for (lines in remember(text) { text.lines().chunked(24) }) {
                    BasicText(lines.joinToString("\n"), style = style)
                }
            }
        }
    }
}

@Composable
private fun configValue(value: Any?): String = when (value) {
    null -> stringResource(R.string.config_default)
    is Boolean -> stringResource(if (value) R.string.config_enabled else R.string.config_disabled)
    is Set<*> -> stringResource(R.string.config_app_count, value.size)
    else -> value.toString()
}

@Composable
private fun ConfigDiff(kit: UiKit, before: ConfigGroups, after: ConfigGroups, heading: Int) {
    val changes = remember(before, after) { configDifferences(before, after) }
    val labels = remember { configFeatureLabels() }
    AnimatedContent(
        targetState = heading to changes, contentKey = { it.first }, label = "Configuration comparison",
        modifier = Modifier.fillMaxWidth().clipToBounds(),
        transitionSpec = {
            (fadeIn(tween(160, delayMillis = 90)) togetherWith fadeOut(tween(90)))
                .using(SizeTransform(clip = true) { _, _ -> tween(260) })
        },
    ) { (label, items) ->
        var expanded by rememberSaveable(label) { mutableStateOf<String?>(null) }
        Column(Modifier.currentPanel(label == heading)) {
            kit.Group(stringResource(label), buildList<Slot> {
                if (items.isEmpty()) add { kit.Item(stringResource(R.string.config_same)) }
                for (change in items) add {
                    val key = change.key
                    val name = labels[key]?.let { stringResource(it) } ?: UiCatalog.fields[key]?.let { item ->
                        if (item.titleArg == null) stringResource(item.title)
                        else stringResource(item.title, item.titleArg)
                    }
                    val detail = "${configValue(change.before)} → ${configValue(change.after)}"
                    ConfigDisclosure(kit, name ?: key, detail, expanded == key,
                        toggle = { expanded = key.takeUnless { expanded == it } }) {
                        val group = groupName(change.group)
                        ConfigReadout(kit, buildString {
                            append(group)
                            if (name != null) append("\n$key")
                            val previous = change.before as? Set<*> ?: emptySet<Any>()
                            val next = change.after as? Set<*> ?: emptySet<Any>()
                            for (item in previous) if (item !in next) append("\n− $item")
                            for (item in next) if (item !in previous) append("\n+ $item")
                        })
                    }
                }
            })
        }
    }
}
