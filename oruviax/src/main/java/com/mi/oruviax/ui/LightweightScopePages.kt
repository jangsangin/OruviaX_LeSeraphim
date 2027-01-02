@file:Suppress("DEPRECATION")

package com.mi.oruviax.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mi.oruviax.R
import com.mi.oruviax.scopes.AppSettingsState
import com.mi.oruviax.scopes.AppSettingsStore
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.InstallerRoutingPolicy
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.scopes.unavailable
import com.mi.oruviax.ui.navigation.Page
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

private data class InstallerCandidate(val packageName: String, val label: String)

private data class InstallerDiscovery(
    val candidates: List<InstallerCandidate>,
    val detectedSystemPackage: String,
)

@Composable
internal fun InstallerRedirectPage(kit: UiKit, back: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val store = context.appSettingsStore
    val state by store.state.collectAsStateWithLifecycle()
    val baseline = remember(store) { store.state.value.failures }
    LaunchedEffect(store) { if (!state.loaded) store.refresh() }
    LaunchedEffect(state.failures) {
        if (state.failures > baseline) Toast.makeText(context, R.string.installer_save_error, Toast.LENGTH_SHORT).show()
    }

    val discovery by produceState(InstallerDiscovery(emptyList(), ""), context, locale) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val intent = Intent(Intent.ACTION_VIEW).setDataAndType(
                    Uri.parse("content://oruviax/choice.apk"),
                    InstallerRoutingPolicy.APK_TYPE,
                )
                val resolved = pm.queryIntentActivities(
                    intent,
                    PackageManager.MATCH_ALL or PackageManager.MATCH_DEFAULT_ONLY,
                ).filter {
                    it.activityInfo.enabled && it.activityInfo.exported && it.activityInfo.applicationInfo.enabled
                }
                val systemPkg = resolved.firstOrNull {
                    it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0
                }?.activityInfo?.packageName.orEmpty()
                val collator = Collator.getInstance(locale)
                val list = resolved.map {
                    InstallerCandidate(
                        it.activityInfo.packageName,
                        it.activityInfo.applicationInfo.loadLabel(pm).toString(),
                    )
                }.distinctBy { it.packageName }.sortedWith { a, b ->
                    collator.compare(a.label, b.label).takeIf { it != 0 } ?: a.packageName.compareTo(b.packageName)
                }
                InstallerDiscovery(list, systemPkg)
            }.getOrDefault(InstallerDiscovery(emptyList(), ""))
        }
    }

    val config = state.options.installer
    val editable = state.editable(Option.InstallerRedirect)

    LaunchedEffect(discovery.detectedSystemPackage, editable, state.loaded) {
        val detected = discovery.detectedSystemPackage
        if (state.loaded && editable && detected.isNotEmpty() && config.systemPackage != detected) {
            store.changeInstaller { it.copy(systemPackage = detected) }
        }
    }

    val candidates = remember(discovery.candidates, config.targetPackage) {
        if (config.targetPackage.isNotEmpty() && discovery.candidates.none { it.packageName == config.targetPackage }) {
            listOf(InstallerCandidate(config.targetPackage, config.targetPackage)) + discovery.candidates
        } else {
            discovery.candidates
        }
    }
    val duplicateLabels = remember(candidates) {
        candidates.groupingBy { it.label }.eachCount().filterValues { it > 1 }.keys
    }
    val defaultLabel = stringResource(R.string.installer_system_default)
    val dropdownLabels = remember(candidates, duplicateLabels, defaultLabel) {
        listOf(defaultLabel) + candidates.map { candidate ->
            if (candidate.label in duplicateLabels) "${candidate.label} (${candidate.packageName})" else candidate.label
        }
    }
    val selectedIndex = if (config.targetPackage.isEmpty()) 0 else {
        (candidates.indexOfFirst { it.packageName == config.targetPackage } + 1).coerceAtLeast(0)
    }

    kit.Frame(stringResource(R.string.installer_title), back, action = {}, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            kit.Group(stringResource(R.string.installer_targets), listOf<Slot>({
                kit.Dropdown(
                    title = stringResource(R.string.installer_target),
                    items = dropdownLabels,
                    selected = selectedIndex,
                    enabled = editable,
                    summary = config.targetPackage.takeIf { it.isNotEmpty() } ?: defaultLabel,
                ) { index ->
                    val pkg = if (index <= 0) "" else candidates.getOrNull(index - 1)?.packageName.orEmpty()
                    store.changeInstaller { it.copy(targetPackage = pkg) }
                }
            }))

            val enableSummary = if (state.loaded && !editable) {
                stringResource(R.string.launcher_framework_unavailable)
            } else {
                stringResource(R.string.installer_enable_summary)
            }
            kit.ExpandableRowGroup(
                title = stringResource(R.string.installer_group),
                expanded = config.enabled,
                header = {
                    kit.FeatureSwitch(R.string.installer_enable, config.enabled, enableSummary, editable) { checked ->
                        store.changeInstaller { it.copy(enabled = checked) }
                    }
                },
                body = {
                    kit.JoinedRows(listOf<Slot>(
                        {
                            kit.FeatureSwitch(
                                R.string.installer_uninstall,
                                config.uninstall,
                                stringResource(R.string.installer_shared_uninstall_summary),
                                editable && config.enabled,
                            ) { checked -> store.changeInstaller { it.copy(uninstall = checked) } }
                        },
                        {
                            kit.FeatureSwitch(
                                R.string.installer_session,
                                config.session,
                                stringResource(R.string.installer_session_summary),
                                editable && config.enabled,
                            ) { checked -> store.changeInstaller { it.copy(session = checked) } }
                        },
                        {
                            kit.FeatureSwitch(
                                R.string.installer_intercept_system,
                                config.interceptSystem,
                                stringResource(R.string.installer_intercept_system_summary),
                                editable && config.enabled,
                            ) { checked -> store.changeInstaller { it.copy(interceptSystem = checked) } }
                        },
                        {
                            kit.FeatureSwitch(
                                R.string.installer_remove_default_policy,
                                config.removeDefaultPolicy,
                                stringResource(R.string.installer_remove_default_policy_summary),
                                editable && config.enabled,
                            ) { checked -> store.changeInstaller { it.copy(removeDefaultPolicy = checked) } }
                        },
                    ))
                },
            )

            kit.NotesBody(
                stringResource(R.string.installer_restart_hint),
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
    }
}

internal val corePatchSectionItems = listOf(
    Setting(Option.CorePatchDowngrade, R.string.corepatch_downgrade, R.string.corepatch_downgrade_summary),
    Setting(Option.CorePatchMinSdk, R.string.corepatch_min_sdk, R.string.corepatch_min_sdk_summary),
    Setting(Option.CorePatchVerification, R.string.corepatch_verification, R.string.corepatch_verification_summary),
    Setting(Option.CorePatchResourceArsc, R.string.corepatch_resource_arsc, R.string.corepatch_resource_arsc_summary),
    Setting(Option.CorePatchDigest, R.string.corepatch_digest, R.string.corepatch_digest_summary),
    Setting(Option.CorePatchExactSig, R.string.corepatch_exact_signature, R.string.corepatch_exact_signature_summary),
    Setting(Option.CorePatchPrevSig, R.string.corepatch_previous_signatures, R.string.corepatch_previous_signatures_summary),
    Setting(Option.CorePatchHiddenApi, R.string.corepatch_hidden_apis, R.string.corepatch_hidden_apis_summary),
    Setting(Option.CorePatchSharedUser, R.string.corepatch_shared_user, R.string.corepatch_shared_user_summary),
    Setting(Option.CorePatchDisableVerify, R.string.corepatch_verification_agent, R.string.corepatch_verification_agent_summary),
    Setting(Option.CorePatchBypassBlock, R.string.corepatch_block, R.string.corepatch_block_summary),
)

@Composable
internal fun CorePatchPage(kit: UiKit, back: () -> Unit) {
    val context = LocalContext.current
    val store = context.appSettingsStore
    val state by store.state.collectAsStateWithLifecycle()
    val baseline = remember(store) { store.state.value.failures }
    LaunchedEffect(store) { if (!state.loaded) store.refresh() }
    LaunchedEffect(state.failures) {
        if (state.failures > baseline) Toast.makeText(context, R.string.launcher_sync_failed, Toast.LENGTH_SHORT).show()
    }

    kit.Frame(stringResource(R.string.corepatch_title), back, action = {}, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            kit.Group(stringResource(R.string.corepatch_title), corePatchSectionItems.map<Setting, Slot> { item ->
                {
                    val editable = state.editable(item.key)
                    val parentSatisfied = when (item.key) {
                        Option.CorePatchSharedUser -> state.options[Option.CorePatchDigest] == 1
                        Option.CorePatchPrevSig -> state.options[Option.CorePatchDigest] == 1 &&
                            state.options[Option.CorePatchVerification] == 1
                        else -> true
                    }
                    val message = if (state.loaded && !editable) {
                        stringResource(R.string.launcher_framework_unavailable)
                    } else {
                        item.summary?.let { stringResource(it) }
                    }
                    kit.FeatureSwitch(
                        item.title,
                        state.options[item.key] == 1 && parentSatisfied,
                        message,
                        editable && parentSatisfied,
                    ) { checked -> store.change(item.key, if (checked) 1 else 0) }
                }
            })
            kit.NotesBody(
                stringResource(R.string.corepatch_reboot_notice),
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
    }
}

private fun isPackageEnabled(context: Context, packageName: String): Boolean =
    runCatching { context.packageManager.getApplicationInfo(packageName, 0).enabled }.getOrDefault(false)

@Composable
internal fun PackageInstallerContent(
    kit: UiKit,
    nativeItem: Setting,
    open: (Page) -> Unit,
    control: @Composable (Setting) -> Unit,
) {
    val context = LocalContext.current
    val googleOnly = remember(context) {
        isPackageEnabled(context, Hosts.PackageInstallerAlt) && !isPackageEnabled(context, Hosts.PackageInstaller)
    }
    if (!googleOnly) {
        kit.Group(null, listOf<Slot>({ control(nativeItem) }))
    }
    kit.Group(null, listOf<Slot>(
        {
            SearchAnchor(R.string.installer_title) {
                kit.Item(
                    title = stringResource(R.string.installer_title),
                    summary = stringResource(R.string.installer_redirect_entry_summary),
                    onClick = { open(Page.Installer) },
                    trailing = { kit.Chevron() },
                )
            }
        },
        {
            SearchAnchor(R.string.corepatch_title) {
                kit.Item(
                    title = stringResource(R.string.corepatch_title),
                    summary = stringResource(R.string.corepatch_entry_summary),
                    onClick = { open(Page.CorePatch) },
                    trailing = { kit.Chevron() },
                )
            }
        },
    ))
}

/** The layout is upstream's: one switch for the international assistant. Its parts can still be chosen one by one below it. */
@Composable
internal fun AssistantContent(
    kit: UiKit, state: AppSettingsState, store: AppSettingsStore, rows: List<Setting>, control: @Composable (Setting) -> Unit,
) {
    val context = LocalContext.current
    val parts = rows.filter { it.key != Option.AssistantOkGoogle }
    val native = listOf(Option.AssistantNativePower, Option.AssistantNativeCircle)
    val enabled = native.any(state.options::on)
    val editable = native.all(state::editable)
    kit.Group(null, listOf<Slot>({
        kit.ExpandableRow(enabled, header = {
            kit.FeatureSwitch(R.string.feature_assistant_native_combined_title, enabled,
                if (state.loaded && !editable) state.unavailable(context, native.first { !state.editable(it) }) else null,
                editable) { on -> native.forEach { store.change(it, if (on) 1 else 0) } }
        }, body = {
            kit.JoinedRows(parts.filter { it.key != Option.AssistantPowerChord || state.options.on(Option.AssistantNativePower) }
                .map<Setting, Slot> { row -> { control(row) } })
        })
    }, {
        SearchAnchor(R.string.feature_assistant_default_settings_title) {
            kit.Item(
                title = stringResource(R.string.feature_assistant_default_settings_title),
                summary = stringResource(R.string.feature_assistant_default_settings_summary),
                onClick = { openDefaultAssistantSettings(context) },
                trailing = { kit.Chevron() },
            )
        }
    }, { control(rows.first { it.key == Option.AssistantOkGoogle }) }))
}

internal fun openDefaultAssistantSettings(context: Context) {
    val intents = listOf(
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
    )
    val opened = intents.any { intent ->
        runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }
    if (!opened) {
        Toast.makeText(
            context,
            context.getString(R.string.feature_assistant_default_settings_failed),
            Toast.LENGTH_SHORT,
        ).show()
    }
}
