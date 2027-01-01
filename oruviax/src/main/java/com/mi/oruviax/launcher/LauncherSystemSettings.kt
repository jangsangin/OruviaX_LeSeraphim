package com.mi.oruviax.launcher

import android.content.Context
import android.os.UserManager
import android.widget.Toast
import androidx.annotation.MainThread
import com.mi.oruviax.R
import com.mi.oruviax.access.AccessSnapshot
import com.mi.oruviax.access.OruviaApplication
import com.mi.oruviax.access.RootState
import com.mi.oruviax.access.activation
import com.mi.oruviax.launcher.layout.LayoutUnlock
import com.mi.oruviax.launcher.pages.LeftScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Recheck after waiting for another edit. A work profile must not edit the foreground user. */
internal fun Context.canUseRootSetting(): Boolean {
    if (!activation.completed || activation.access.snapshot.value.root != RootState.Granted) return false
    val users = getSystemService(UserManager::class.java) ?: return false
    return !users.isProfile && users.isUserForeground
}

internal val Context.rootSettings get() = (applicationContext as OruviaApplication).rootSettings

internal fun createRootSettings(context: Context) = RootSettings(
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    context.activation.access.snapshot,
    failed = { Toast.makeText(context, R.string.launcher_sync_failed, Toast.LENGTH_SHORT).show() },
    readLeft = { LeftScreen.access(context, it) },
    readLayout = { LayoutUnlock.access(context, it) },
    readMonitor = { MonitorVisibility.access(context, it) },
)

/** Process-local values shared by all three styles, independent of remote preferences. */
internal class RootSettings(
    private val scope: CoroutineScope,
    private val access: StateFlow<AccessSnapshot>,
    private val failed: () -> Unit,
    readLeft: suspend (LeftScreen?) -> LeftScreen?,
    readLayout: suspend (Boolean?) -> Boolean?,
    readMonitor: suspend (Boolean?) -> Boolean?,
) {
    private var verified = false
    val left = setting(readLeft)
    val layout = setting(readLayout)
    val monitor = setting(readMonitor)

    private fun <T : Any> setting(read: suspend (T?) -> T?) =
        RootSettingValue<T>(scope, ::allowed, failed) { request ->
            // Keep the confirmed value during a foreground recheck. Wait for the
            // new grant before performing any IO on behalf of a tap.
            if (access.first { it.root != RootState.Checking }.root == RootState.Granted) read(request) else null
        }

    private fun allowed() = when (access.value.root) {
        RootState.Granted -> true
        RootState.Checking -> verified
        else -> false
    }

    init {
        scope.launch {
            access.map { it.root }.distinctUntilChanged().collect { root ->
                if (root != RootState.Checking) {
                    verified = root == RootState.Granted
                    refresh()
                }
            }
        }
    }

    @MainThread fun refresh() {
        left.refresh()
        layout.refresh()
        monitor.refresh()
    }
}

internal data class SystemValue<T>(val value: T? = null, val saving: Boolean = false) {
    val editable get() = value != null
}

/** Share one read between page instances. A late reply cannot undo an edit or restore revoked access. */
internal class RootSettingValue<T : Any>(
    private val scope: CoroutineScope,
    private val allowed: () -> Boolean,
    private val failed: () -> Unit,
    private val access: suspend (T?) -> T?,
) {
    private val current = MutableStateFlow(SystemValue<T>())
    val state = current.asStateFlow()
    private var revision = 0
    private var reading = false

    @MainThread fun ensureLoaded() {
        if (current.value.value == null) refresh()
    }

    @MainThread fun refresh() {
        if (!allowed()) {
            revision++
            reading = false
            current.value = SystemValue()
            return
        }
        if (reading || current.value.saving) return
        reading = true
        val started = revision
        scope.launch {
            val latest = request(null)
            if (started != revision) return@launch
            reading = false
            current.value = if (allowed()) SystemValue(latest) else SystemValue()
        }
    }

    @MainThread fun set(value: T) {
        val before = current.value
        if (!allowed() || !before.editable || value == before.value) return
        current.value = SystemValue(value, saving = true)
        if (before.saving) return
        val started = ++revision
        reading = false
        scope.launch {
            // Coalesce further taps while the OS processes a write. Only the newest reply is visible.
            while (started == revision && allowed()) {
                val requested = current.value.value ?: return@launch
                val saved = request(requested)
                if (started != revision) return@launch
                if (current.value.value != requested) continue
                val actual = saved ?: if (allowed()) request(null) else null
                if (started != revision) return@launch
                if (current.value.value != requested) continue
                current.value = if (allowed()) SystemValue(actual) else SystemValue()
                if (saved != requested && allowed()) failed()
                return@launch
            }
            if (started == revision) current.value = SystemValue()
        }
    }

    private suspend fun request(value: T?): T? = try {
        access(value)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    } catch (_: LinkageError) {
        null
    }
}
