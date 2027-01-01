package com.mi.oruviax.ui

import android.app.Application
import android.app.LocaleManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mi.oruviax.R
import com.mi.oruviax.diagnostics.ConfigChanged
import com.mi.oruviax.diagnostics.ConfigRollbackFailed
import com.mi.oruviax.diagnostics.ConfigScopeMissing
import com.mi.oruviax.diagnostics.ConfigTransfer
import com.mi.oruviax.diagnostics.NoMatchingSettings
import com.mi.oruviax.diagnostics.TransferPlan
import com.mi.oruviax.launcher.launcherController
import com.mi.oruviax.launcher.rootSettings
import com.mi.oruviax.scopes.appSettingsStore
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class TransferRefresh(val language: AppLanguage?)

internal class TransferModel(private val app: Application) : AndroidViewModel(app) {
    var busy by mutableStateOf(false)
        private set
    var preview by mutableStateOf<TransferPlan?>(null)
        private set
    var refresh by mutableStateOf<TransferRefresh?>(null)
        private set

    fun resetPreview() { preview = null }
    fun consumed() { refresh = null }
    fun failed() = show(R.string.transfer_failed)
    private fun show(id: Int, vararg args: Any) =
        Toast.makeText(app, app.getString(id, *args), Toast.LENGTH_LONG).show()

    private fun runTask(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                show(when (error) {
                    is ConfigChanged -> R.string.config_changed
                    is ConfigScopeMissing -> R.string.config_scope_error
                    is NoMatchingSettings -> R.string.transfer_no_match
                    is ConfigRollbackFailed -> R.string.transfer_incomplete
                    else -> R.string.transfer_failed
                })
            } finally {
                busy = false
            }
        }
    }

    fun export(uri: Uri) = runTask {
        ConfigTransfer.export(app, uri)
        show(R.string.transfer_exported)
    }

    fun prepare(uri: Uri) = runTask {
        preview = ConfigTransfer.load(app, uri)
    }

    fun confirm(plan: TransferPlan) {
        if (preview !== plan) return
        resetPreview()
        runTask {
            val result = ConfigTransfer.restore(app, plan)
            if (result.skipped == 0) show(R.string.transfer_imported)
            else show(R.string.transfer_skipped, result.skipped)
            refresh = TransferRefresh(plan.language)
        }
    }

    fun clear() = runTask {
        val complete = ConfigTransfer.clear(app)
        show(if (complete) R.string.transfer_cleared else R.string.transfer_partial)
        refresh = TransferRefresh(AppLanguage.System)
    }
}

@Composable
internal fun ConfigTransferGroup(kit: UiKit) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    val model = remember(activity) { ViewModelProvider(activity)[TransferModel::class.java] }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ConfigTransfer.MIME)) {
        if (it != null) model.export(it)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) model.prepare(it)
    }
    val refresh = model.refresh
    LaunchedEffect(refresh) {
        if (refresh == null) return@LaunchedEffect
        model.consumed()
        activity.appSettingsStore.refresh()
        activity.launcherController.refresh()
        activity.rootSettings.refresh()
        val locale = activity.getSystemService(LocaleManager::class.java)
        val language = refresh.language
        if (locale != null && language != null && language != locale.selection()) locale.applyLanguage(language)
        else activity.recreate()
    }
    BackHandler(enabled = model.busy) {}
    TransferRows(kit, model.busy, model.preview, export = {
        val date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT))
        runCatching { export.launch("oruviax_config_" + date + ".json") }.onFailure { model.failed() }
    }, pick = {
        runCatching { import.launch(ConfigTransfer.types) }.onFailure { model.failed() }
    }, cancel = model::resetPreview, accept = model::confirm, clear = model::clear)
}

@Composable
internal fun TransferRows(
    kit: UiKit, busy: Boolean, preview: TransferPlan?, export: () -> Unit, pick: () -> Unit,
    cancel: () -> Unit, accept: (TransferPlan) -> Unit, clear: () -> Unit,
) {
    var clearing by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val available = !busy && preview == null && !clearing
    kit.Group(stringResource(R.string.transfer_group), listOf<Slot>(
        {
            kit.Item(stringResource(R.string.transfer_export), Modifier.testTag("transfer-export"),
                stringResource(R.string.transfer_export_hint), export, enabled = available, trailing = { kit.Chevron() })
        },
        {
            kit.Item(stringResource(R.string.transfer_import), Modifier.testTag("transfer-import"),
                stringResource(R.string.transfer_import_hint), pick, enabled = available, trailing = { kit.Chevron() })
        },
        {
            kit.Item(stringResource(R.string.transfer_clear), Modifier.testTag("transfer-clear"),
                stringResource(R.string.transfer_clear_hint), enabled = available, onClick = { clearing = true })
        },
    ))
    kit.Dialog(when {
        clearing -> DialogSpec(
            title = stringResource(R.string.transfer_clear_question),
            summary = stringResource(R.string.transfer_clear_details),
            cancel = stringResource(R.string.cancel), accept = stringResource(R.string.transfer_clear),
            destructive = true, dismiss = { clearing = false }, confirm = {
                if (clearing && !busy) {
                    clearing = false
                    clear()
                }
            },
        )
        preview != null -> DialogSpec(
            title = stringResource(R.string.transfer_import),
            summary = stringResource(if (preview.legacy) R.string.transfer_merge_details
                else R.string.transfer_replace_details, preview.count),
            cancel = stringResource(R.string.cancel), accept = stringResource(R.string.transfer_import),
            dismiss = cancel, confirm = { accept(preview) },
        )
        else -> null
    })
}
