package com.mi.oruviax.ui.intro

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mi.oruviax.R
import com.mi.oruviax.diagnostics.ConfigTransfer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class ImportPhase { Empty, Preview, Reading, Ready, Invalid, Applying, Failed, Applied }

internal data class IntroTransferState(val phase: ImportPhase = ImportPhase.Empty, val count: Int? = null) {
    val busy get() = phase == ImportPhase.Reading || phase == ImportPhase.Applying
    val selected get() = count != null && (phase == ImportPhase.Ready || phase == ImportPhase.Failed)
    val preview get() = phase == ImportPhase.Preview
    val applied get() = phase == ImportPhase.Applied
    val transferLabel get() = when {
        busy -> R.string.intro_transfer_reading
        selected || applied -> R.string.intro_next
        else -> R.string.intro_transfer_skip
    }
    val finalLabel get() = when (phase) {
        ImportPhase.Applying -> R.string.intro_transfer_applying
        ImportPhase.Failed -> R.string.intro_transfer_retry
        else -> R.string.intro_finish
    }

    companion object {
        fun restore(replay: Boolean, page: IntroStep, confirmed: Int?, staged: () -> Int?): IntroTransferState {
            if (replay) return IntroTransferState(ImportPhase.Preview)
            if (page != IntroStep.Transfer && (page != IntroStep.Permissions || confirmed == null)) return IntroTransferState()
            val available = staged()
            return when {
                page == IntroStep.Permissions && available != confirmed -> IntroTransferState(ImportPhase.Invalid)
                available == null -> IntroTransferState()
                else -> IntroTransferState(ImportPhase.Ready, available)
            }
        }
    }
}

/** Own the file operation across rotations. Neither the picker URI nor its contents enter saved instance state. */
internal class IntroTransferModel(private val app: Application) : AndroidViewModel(app) {
    private var initialized = false
    private val state = MutableStateFlow(IntroTransferState())
    val changes = state.asStateFlow()
    val current get() = state.value

    fun restore(replay: Boolean, step: IntroStep, confirmed: Int?) {
        if (initialized) return
        initialized = true
        state.value = IntroTransferState.restore(replay, step, confirmed) { ConfigTransfer.staged(app) }
    }

    fun discard() {
        if (current.preview || current.busy || current.applied) return
        if (current.selected || current.phase == ImportPhase.Invalid) ConfigTransfer.discard(app)
        state.value = IntroTransferState()
    }

    fun choose(uri: Uri?) {
        if (current.preview || current.busy || current.applied) return
        discard()
        if (uri == null) return
        state.value = IntroTransferState(ImportPhase.Reading)
        viewModelScope.launch {
            state.value = try {
                require(uri.scheme == "content")
                IntroTransferState(ImportPhase.Ready, ConfigTransfer.stage(app, uri))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ConfigTransfer.discard(app)
                IntroTransferState(ImportPhase.Invalid)
            }
        }
    }

    // Only called from a confirmed Finish action after rechecking both permissions.
    // If rotation cancels the Activity's wait, the new instance sees the result, never a second write.
    suspend fun apply(confirmed: Int): Boolean {
        val selected = current
        if (!selected.selected || selected.count != confirmed) return false
        state.value = selected.copy(phase = ImportPhase.Applying)
        return viewModelScope.async {
            val skipped = try {
                check(ConfigTransfer.staged(app) == confirmed)
                ConfigTransfer.applyStaged(app)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state.value = selected.copy(phase = ImportPhase.Failed)
                return@async false
            }
            state.value = IntroTransferState(ImportPhase.Applied)
            if (skipped > 0) Toast.makeText(app, app.getString(R.string.transfer_skipped, skipped), Toast.LENGTH_SHORT).show()
            true
        }.await()
    }
}
