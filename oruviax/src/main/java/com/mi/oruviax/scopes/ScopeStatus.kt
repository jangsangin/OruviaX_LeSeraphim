package com.mi.oruviax.scopes

import android.content.Context
import com.mi.oruviax.R
import com.mi.oruviax.launcher.LAUNCHER_PACKAGE
import com.mi.oruviax.launcher.LauncherStatus

/** Why a row can't be changed. Each needs a different step from the user. */
internal sealed interface ScopeProblem {
    /** LSPosed did not answer, or the module is off there. */
    data object NotConnected : ScopeProblem
    /** One of these packages has to be ticked. Variants for other regions are alternatives. */
    data class NotTicked(val names: List<String>) : ScopeProblem
}

internal fun scopeProblem(connected: Boolean, packages: Set<String>, needs: List<List<String>>): ScopeProblem? {
    if (!connected) return ScopeProblem.NotConnected
    return needs.firstOrNull { names -> names.none { it in packages } }?.let(ScopeProblem::NotTicked)
}

internal fun AppSettingsState.problem(key: Option) =
    scopeProblem(connected, packages, key.needs.map { it.names.toList() })

internal fun ScopeProblem.describe(context: Context): String = when (this) {
    ScopeProblem.NotConnected -> context.getString(R.string.scope_not_connected)
    is ScopeProblem.NotTicked -> if (Hosts.System in names)
        context.getString(R.string.scope_not_ticked, context.getString(R.string.scope_system_framework))
    else {
        val packages = context.packageManager
        val label = names.firstNotNullOfOrNull { name ->
            runCatching { "${packages.getApplicationInfo(name, 0).loadLabel(packages)} ($name)" }.getOrNull()
        }
        if (label == null) context.getString(R.string.scope_not_installed, names.first())
        else context.getString(R.string.scope_not_ticked, label)
    }
}

/** Null while the row can be changed. */
internal fun AppSettingsState.unavailable(context: Context, key: Option): String? = problem(key)?.describe(context)

internal fun LauncherStatus.unavailable(context: Context): String? = when (this) {
    LauncherStatus.Unavailable -> ScopeProblem.NotConnected.describe(context)
    LauncherStatus.ScopeMissing -> ScopeProblem.NotTicked(listOf(LAUNCHER_PACKAGE)).describe(context)
    LauncherStatus.Unsupported -> context.getString(R.string.launcher_unsupported)
    LauncherStatus.Failed -> context.getString(R.string.launcher_sync_failed)
    else -> null
}
