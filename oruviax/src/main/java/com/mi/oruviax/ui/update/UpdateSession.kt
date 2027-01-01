package com.mi.oruviax.ui.update

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.mi.oruviax.BuildConfig
import com.mi.oruviax.R
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class UpdateStage {
    Idle, Checking, Unpublished, Current, Available, Downloading, Downloaded, CheckFailed, DownloadFailed
}

// Checks and downloads outlive the current screen and its language.
internal data class UpdateProblem(@StringRes val id: Int, val httpStatus: Int? = null) {
    fun text(resources: Resources): String =
        if (httpStatus == null) resources.getString(id) else resources.getString(id, httpStatus)
}

internal class UpdateFailure(context: Context, val problem: UpdateProblem, cause: Throwable? = null) :
    IOException(problem.text(context.resources), cause)

/** One session for both home cards, settings and the update page, across configuration changes. */
internal class UpdateSession(
    app: Application,
    private val source: UpdateSource,
    private val prefs: SharedPreferences,
) : AndroidViewModel(app) {
    constructor(app: Application) : this(app, GitHubUpdates(app),
        app.getSharedPreferences("software_updates", Context.MODE_PRIVATE))

    private val installer = UpdateInstaller(app)
    private var task: Job? = null
    private var checkedAt = 0L
    private var startupEnabled by mutableStateOf(prefs.getBoolean("startup", false))
    val startup get() = startupEnabled
    var channel by mutableStateOf(
        UpdateChannel.entries.firstOrNull { it.name == prefs.getString("channel", null) }
            ?: UpdateChannel.entries.first { it.label == BuildConfig.VERSION_CHANNEL }
    )
        private set
    var stage by mutableStateOf(UpdateStage.Idle)
        private set
    var offer by mutableStateOf<UpdateRelease?>(null)
        private set
    var currentNotes by mutableStateOf("")
        private set
    var progress by mutableIntStateOf(0)
        private set
    var error by mutableStateOf<UpdateProblem?>(null)
        private set
    val available get() = offer != null

    init {
        if (startup) check()
    }

    fun setStartup(enabled: Boolean) {
        startupEnabled = enabled
        prefs.edit { putBoolean("startup", enabled) }
    }

    // The Activity can be recreated after a restore with this same ViewModel.
    fun reloadPreferences() {
        startupEnabled = prefs.getBoolean("startup", false)
        val selected = UpdateChannel.entries.firstOrNull { it.name == prefs.getString("channel", null) }
            ?: UpdateChannel.entries.first { it.label == BuildConfig.VERSION_CHANNEL }
        if (channel == selected) return
        task?.cancel()
        channel = selected
        offer = null
        stage = UpdateStage.Idle
        checkedAt = 0L
        progress = 0
        error = null
    }

    fun selectChannel(channel: UpdateChannel) {
        if (this.channel == channel || stage == UpdateStage.Downloading) return
        task?.cancel()
        this.channel = channel
        prefs.edit { putString("channel", channel.name) }
        offer = null
        check()
    }

    fun checkIfNeeded() {
        if (task?.isActive == true || stage == UpdateStage.Downloaded || stage == UpdateStage.DownloadFailed) return
        if (stage == UpdateStage.Idle || SystemClock.elapsedRealtime() - checkedAt >= 5 * 60_000L) check()
    }

    fun check() {
        if (stage == UpdateStage.Downloading || (stage == UpdateStage.Checking && task?.isActive == true)) return
        task?.cancel()
        val requested = channel
        stage = UpdateStage.Checking
        checkedAt = SystemClock.elapsedRealtime()
        error = null
        progress = 0
        task = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    installer.pruneInstalled()
                    source.lookup(requested)
                }
                val latest = result.latest
                val next = latest?.takeIf {
                    it.channel == requested && UpdateReleases.isNewer(it, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong())
                }
                val cached = next != null && withContext(Dispatchers.IO) { installer.cached(next) != null }
                currentNotes = result.currentNotes.ifBlank { currentNotes }
                offer = next
                stage = when {
                    latest == null -> UpdateStage.Unpublished
                    next == null -> UpdateStage.Current
                    cached -> UpdateStage.Downloaded
                    else -> UpdateStage.Available
                }
            } catch (e: Exception) {
                ensureActive()
                offer = null
                error = message(e, R.string.update_network_failure)
                stage = UpdateStage.CheckFailed
            }
        }
    }

    fun download() {
        val release = offer ?: return
        if (stage != UpdateStage.Available && stage != UpdateStage.DownloadFailed) return
        error = null
        stage = UpdateStage.Downloading
        progress = 0
        task = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val apk = installer.destination(release)
                    val partial = File.createTempFile("update-", ".part.apk", apk.parentFile)
                    try {
                        source.download(release, partial) { percent ->
                            withContext(Dispatchers.Main.immediate) { progress = percent }
                        }
                        ensureActive()
                        installer.verify(partial, release)
                        ensureActive()
                        Files.move(partial.toPath(), apk.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                    } finally {
                        partial.delete()
                    }
                }
                progress = 100
                stage = UpdateStage.Downloaded
            } catch (e: Exception) {
                ensureActive()
                error = message(e, R.string.update_download_error)
                stage = UpdateStage.DownloadFailed
            }
        }
    }

    fun cancelDownload() {
        if (stage != UpdateStage.Downloading) return
        task?.cancel()
        progress = 0
        stage = UpdateStage.Available
    }

    fun install(context: Context) {
        val release = offer ?: return
        if (stage != UpdateStage.Downloaded || task?.isActive == true) return
        error = null
        task = viewModelScope.launch {
            try {
                val apk = withContext(Dispatchers.IO) {
                    installer.destination(release).also { installer.verify(it, release) }
                }
                if (context is LifecycleOwner && !context.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
                error = installer.launch(context, apk)
            } catch (e: Exception) {
                ensureActive()
                error = message(e, R.string.update_invalid_apk)
                stage = UpdateStage.DownloadFailed
            }
        }
    }

    private fun message(error: Exception, @StringRes fallback: Int): UpdateProblem {
        if (error is CancellationException) throw error
        return (error as? UpdateFailure)?.problem ?: UpdateProblem(fallback)
    }
}
