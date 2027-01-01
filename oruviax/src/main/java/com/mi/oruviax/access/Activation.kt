package com.mi.oruviax.access

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.mi.oruviax.launcher.createRootSettings
import com.mi.oruviax.launcher.launcherSettings
import com.mi.oruviax.scopes.AppSettingsStore
import com.mi.oruviax.seraphim.SeraphimStore
import com.mi.oruviax.diagnostics.CrashReports
import com.mi.oruviax.diagnostics.DiagnosticData

/** Construct lazily: the framework provider can be started before user storage is unlocked. */
open class OruviaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (getProcessName() != packageName) return
        CrashReports.install(this)
        DiagnosticData.appStarted(this)
    }

    internal val rootSettings by lazy { createRootSettings(this) }
    internal val launcherSettings by lazy { launcherSettings(this) }
    internal val scopedSettings by lazy { AppSettingsStore(this) }
    internal val seraphimSettings by lazy { SeraphimStore(this) }
    internal open val activation by lazy {
        Activation(getSharedPreferences("welcome", MODE_PRIVATE), deviceAccess)
    }
}

internal val Context.activation: Activation
    get() = (applicationContext as OruviaApplication).activation

internal class Activation(val preferences: SharedPreferences, val access: AccessController) {
    // The old introduction was skippable. It selects a resume page, never grants entry.
    val introduced get() = preferences.getBoolean("intro_watched", false)
    val completed get() = introduced && preferences.getInt("activation_version", 0) == VERSION

    /** Only the setup gate and its in-progress choices belong to this reset. */
    fun resetForSetup(): Boolean = preferences.edit()
        .remove("intro_watched").remove("activation_version").remove("intro_step")
        .remove(AGREEMENT_DRAFT).remove("language_open").remove("language_draft").commit()

    /** The caller must still be on the settled permissions page when the service read returns. */
    suspend fun complete(): Boolean {
        if (!access.confirmEntry()) return false
        preferences.edit {
            putBoolean("intro_watched", true)
            putInt("activation_version", VERSION)
            remove("intro_step")
            remove(AGREEMENT_DRAFT)
            remove("language_open")
            remove("language_draft")
        }
        return true
    }

    companion object {
        const val AGREEMENT_DRAFT = "intro_agreement_revision"
        const val VERSION = 1
    }
}
