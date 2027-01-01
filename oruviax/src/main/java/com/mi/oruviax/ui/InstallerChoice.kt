package com.mi.oruviax.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.mi.oruviax.R
import com.mi.oruviax.scopes.APK_TYPE
import com.mi.oruviax.scopes.AppSettingsState
import com.mi.oruviax.scopes.AppSettingsStore
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.TextOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Package to name of every app that opens an APK file. */
internal fun installerApps(context: Context): Map<String, String> = runCatching {
    val open = Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_DEFAULT)
        .setDataAndType("content://${context.packageName}/choice.apk".toUri(), APK_TYPE)
    val manager = context.packageManager
    manager.queryIntentActivities(open, PackageManager.MATCH_ALL).map { it.activityInfo }.distinctBy { it.packageName }
        .map { it.packageName to it.applicationInfo.loadLabel(manager).toString() }.sortedBy { it.second.lowercase() }.toMap()
}.getOrDefault(emptyMap())

/** The system's own comes first. A chosen app that is gone stays visible instead of turning into another choice. */
internal fun installerPackages(apps: Map<String, String>, selected: String) =
    (listOf("") + apps.keys + selected).distinct()

internal fun installerName(context: Context, apps: Map<String, String>, name: String) =
    if (name.isEmpty()) context.getString(R.string.installer_system_default)
    else apps[name]?.let { label -> if (apps.values.count { it == label } > 1) "$label ($name)" else label } ?: name

@Composable
internal fun InstallerChoice(kit: UiKit, state: AppSettingsState, store: AppSettingsStore) {
    val context = LocalContext.current
    val apps by produceState(emptyMap(), context) { value = withContext(Dispatchers.IO) { installerApps(context) } }
    val selected = state.options[TextOption.Installer]
    val packages = installerPackages(apps, selected)
    kit.Dropdown(stringResource(R.string.installer_target), packages.map { installerName(context, apps, it) },
        packages.indexOf(selected), state.editable(Option.Installer)) { store.changeText(TextOption.Installer, packages[it]) }
}
