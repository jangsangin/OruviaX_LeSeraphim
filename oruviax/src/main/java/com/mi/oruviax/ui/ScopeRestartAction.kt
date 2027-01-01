@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.mi.oruviax.ui

import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mi.couiopen17.CouiOpen17TopBarButton
import com.mi.couiopen17.CouiOpen17ToolbarMaterial
import com.mi.couiopen17.LocalCouiOpen17ChromeForeground
import com.mi.oruviax.R
import com.mi.oruviax.launcher.launcherController
import com.mi.oruviax.scopes.AppSettingsState
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.scopes.Target
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.scopes.optimizablePackages
import com.mi.oruviax.scopes.reoptimizeSelected
import com.mi.oruviax.scopes.restartSelected
import com.mi.oruviax.scopes.restartableProcesses
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Only explicitly supported module targets belong here. The rest of the feature icons
// are layout previews, not permissions to stop those applications.
internal enum class RestartTarget(val feature: ONextBoxFeature, val host: Target, vararg related: Target) {
    Desktop(ONextBoxFeature.Desktop, Target.Desktop),
    Settings(ONextBoxFeature.Settings, Target.Settings),
    SystemUi(ONextBoxFeature.SystemUi, Target.Ui, Target.Settings, Target.Desktop, Target.Cloud),
    Permission(ONextBoxFeature.SecurityPermission, Target.Permission, Target.SafeCenter, Target.Controller, Target.Settings),
    Clones(ONextBoxFeature.MultiApp, Target.Clones),
    Battery(ONextBoxFeature.Battery, Target.Battery),
    Updater(ONextBoxFeature.SoftwareUpdate, Target.Updater, Target.SystemFiles),
    Traffic(ONextBoxFeature.TrafficManagement, Target.Traffic),
    Weather(ONextBoxFeature.Weather, Target.Weather),
    Phone(ONextBoxFeature.PhoneManager, Target.Phone),
    Pay(ONextBoxFeature.SecurePay, Target.Payment),
    Theme(ONextBoxFeature.ThemeStore, Target.Theme),
    Share(ONextBoxFeature.OShare, Target.Share),
    Picker(ONextBoxFeature.PhotoPicker, Target.Picker),
    Shot(ONextBoxFeature.Screenshot, Target.Shot),
    Recorder(ONextBoxFeature.ScreenRecording, Target.Recorder),
    Sidebar(ONextBoxFeature.SmartSidebar, Target.Sidebar),
    Aod(ONextBoxFeature.Aod, Target.Aod),
    Game(ONextBoxFeature.GameAssistant, Target.Game),
    Wallpapers(ONextBoxFeature.Wallpapers, Target.Wallpapers, Target.ColorEngine),
    Engineer(ONextBoxFeature.EngineerMode, Target.Engineer),
    Pictorial(ONextBoxFeature.Pictorial, Target.Pictorial),
    QuickApp(ONextBoxFeature.QuickAppServices, Target.QuickApp, Target.Desktop, Target.AssistantScreen),
    Translation(ONextBoxFeature.Translation, Target.Translation),
    FileManager(ONextBoxFeature.FileManager, Target.FileManager),
    Gallery(ONextBoxFeature.Gallery, Target.Gallery),
    Esim(ONextBoxFeature.Esim, Target.Esim),
    AppInstaller(ONextBoxFeature.AppInstaller, Target.AppDetail, Target.Stdsp),
    PackageInstaller(ONextBoxFeature.PackageInstaller, Target.PackageInstaller),
    AppMarket(ONextBoxFeature.AppMarket, Target.AppMarket),
    Browser(ONextBoxFeature.Browser, Target.Browser),
    Wallet(ONextBoxFeature.Wallet, Target.Wallet),
    Keyboard(ONextBoxFeature.Keyboard, Target.Keyboard),
    Assistant(ONextBoxFeature.Assistant, Target.GoogleApp, Target.Settings, Target.Desktop);

    // A page can install hooks in apps that aren't prerequisites for toggling its options.
    // Keep this separate from Option.needs and the packages used only to load feature icons.
    private val hosts = listOf(host, *related)

    fun hostsFor(brand: String?): List<Target> =
        if (this == Wallpapers && !brand.equals("OnePlus", ignoreCase = true)) hosts + Target.Desktop else hosts

    fun available(state: AppSettingsState) = state.connected && !state.saving &&
        hostsFor(Build.BRAND).any { it.available(state.packages) }
}

// Resolve only the pressed feature. Icon package candidates are not restart targets.
@Composable
internal fun deskRestartTarget(feature: ONextBoxFeature): RestartTarget? {
    val target = RestartTarget.entries.firstOrNull { it.feature == feature } ?: return null
    if (LocalScopeActions.current.running) return null
    val context = LocalContext.current
    val enabled = if (target == RestartTarget.Desktop) {
        context.launcherController.state.collectAsStateWithLifecycle().value.editable
    } else {
        target.available(context.appSettingsStore.state.collectAsStateWithLifecycle().value)
    }
    return target.takeIf { enabled }
}

internal enum class ScopeAction(val title: Int, val allTitle: Int, val summary: Int, val accept: Int, val failure: Int) {
    Restart(R.string.launcher_restart_title, R.string.feature_restart_all_scope_confirm_title,
        R.string.launcher_restart_summary, R.string.launcher_restart_accept, R.string.launcher_restart_failed),
    Reoptimize(R.string.scope_reoptimize_title, R.string.feature_reoptimize_all_scope_confirm_title,
        R.string.scope_reoptimize_summary, R.string.desk_reoptimize_scope, R.string.scope_reoptimize_failed),
}

internal typealias ScopeRequest = (RestartTarget?, ScopeAction) -> Unit
private data class RequestedApp(val title: String?, val pkg: String)
private data class ScopeConfirmation(val action: ScopeAction, val target: RestartTarget?, val apps: List<RequestedApp>)

// Preserve the page's primary-first order. Shared apps (notably Settings and Launcher)
// appear only once in a batch. The battery UI is the sole supported process alias.
internal fun scopeActionNames(
    target: RestartTarget?, action: ScopeAction, available: Set<String>, brand: String? = Build.BRAND,
): List<String> {
    val pages = if (target == null) RestartTarget.entries else listOf(target)
    val names = linkedSetOf<String>()
    for (page in pages) for (scope in page.hostsFor(brand)) for (pkg in scope.names) {
        if (pkg == Hosts.Ui && action == ScopeAction.Restart && target != RestartTarget.SystemUi) continue
        if (pkg in available) names += pkg
        else if (action == ScopeAction.Restart && pkg == Hosts.Battery && Hosts.BatteryUi in available) {
            names += Hosts.BatteryUi
        }
    }
    return names.toList()
}

private val scopeTitles = buildMap {
    for (page in RestartTarget.entries) {
        if (page.host != Target.GoogleApp) page.host.names.forEach { put(it, page.feature.title) }
    }
    put(Hosts.SystemFiles, R.string.runtime_system_files)
}

private suspend fun requestedApps(context: Context, names: List<String>): List<RequestedApp> {
    val labels = names.filter { it.substringBefore(':') !in scopeTitles }
    val native = if (labels.isEmpty()) emptyMap() else withContext(Dispatchers.IO) {
        val pm = context.packageManager
        labels.associateWith { pkg ->
            runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString().trim() }
                .getOrNull()?.takeIf { it.isNotEmpty() && it != pkg }
        }
    }
    return names.map { name ->
        val title = scopeTitles[name.substringBefore(':')]?.let { context.getString(it) } ?: native[name]
        RequestedApp(title, name)
    }
}

// Confirmed batches belong to the app. Leaving a page must not interrupt ART between the two steps.
internal class ScopeActions(
    val targets: suspend (Context, ScopeAction) -> Set<String> = { app, action ->
        when (action) {
            ScopeAction.Restart -> restartableProcesses(app, includeSystemUi = true)
            ScopeAction.Reoptimize -> optimizablePackages(app)
        }
    },
    private val execute: suspend (Context, ScopeAction, List<String>, RestartTarget?) -> Int = { app, action, names, target ->
        when (action) {
            ScopeAction.Restart -> if (restartSelected(app, names, systemUiConfirmed = target == RestartTarget.SystemUi)) names.size else 0
            ScopeAction.Reoptimize -> reoptimizeSelected(app, names)
        }
    },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var running by mutableStateOf(false)
        private set

    fun confirm(app: Context, action: ScopeAction, names: List<String>, target: RestartTarget?) {
        if (running || names.isEmpty()) return
        if (action == ScopeAction.Restart && Hosts.Ui in names && target != RestartTarget.SystemUi) return
        running = true
        scope.launch {
            try {
                if (action == ScopeAction.Reoptimize) {
                    Toast.makeText(app, R.string.scope_reoptimize_running, Toast.LENGTH_SHORT).show()
                }
                val count = execute(app, action, names, target)
                val message = when {
                    count == 0 -> app.getString(action.failure)
                    action == ScopeAction.Restart -> app.getString(R.string.launcher_restart_requested)
                    count == names.size -> app.getString(R.string.scope_reoptimize_done)
                    else -> app.getString(R.string.scope_reoptimize_partial, count, names.size - count)
                }
                Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
            } finally {
                running = false
            }
        }
    }
}

internal val LocalScopeActions = staticCompositionLocalOf { ScopeActions() }

@Composable
internal fun ScopeRestartAction(kit: UiKit, target: RestartTarget, enabled: Boolean) {
    val request = scopeActionRequest(kit, enabled)
    ScopeRestartButton(kit, target, request)
}

@Composable
internal fun ScopeRestartButton(
    kit: UiKit,
    target: RestartTarget?,
    request: ScopeRequest?,
    hidden: Boolean = false,
    material: CouiOpen17ToolbarMaterial = CouiOpen17ToolbarMaterial.Default,
) {
    val all = target == null
    val label = stringResource(if (all) R.string.feature_restart_all_scope_title else R.string.desk_restart_scope)
    val longLabel = stringResource(if (all) R.string.feature_reoptimize_all_scope_title else R.string.desk_reoptimize_scope)
    val modifier = if (hidden) Modifier.clearAndSetSemantics { }
        else Modifier.testTag(if (all) "launcherRestartAll" else "launcherRestart").semantics { contentDescription = label }
    val available = request != null && !hidden
    val click: () -> Unit = { request?.invoke(target, ScopeAction.Restart) }
    val longClick: () -> Unit = { request?.invoke(target, ScopeAction.Reoptimize) }
    if (LocalAppearance.current.style.isCoui) {
        CouiOpen17TopBarButton(click, modifier, enabled = available, material = material,
            onLongClick = longClick, onLongClickLabel = longLabel) {
            Glyph(R.drawable.ic_restart_scope, kit.palette.foreground,
                Modifier.size(24.dp).then(LocalCouiOpen17ChromeForeground.current))
        }
    } else {
        MaterialLongClickTool(R.drawable.ic_restart_scope, modifier, available, click, longLabel, longClick)
    }
}

@Composable
internal fun MaterialLongClickTool(
    icon: Int, modifier: Modifier, enabled: Boolean, click: () -> Unit, longLabel: String, longClick: () -> Unit,
) {
    // IconButton has its own click detector. Use a single gesture detector for both actions.
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val shapes = IconButtonDefaults.shapes()
    val colors = IconButtonDefaults.iconButtonColors()
    Box(modifier.minimumInteractiveComponentSize().size(IconButtonDefaults.smallContainerSize())
        .clip(if (pressed) shapes.pressedShape else shapes.shape)
        .combinedClickable(
            interactionSource = interactions, indication = ripple(), enabled = enabled, role = Role.Button,
            onClick = click, onLongClick = longClick, onLongClickLabel = longLabel,
        ), contentAlignment = Alignment.Center) {
        Glyph(icon, if (enabled) colors.contentColor else colors.disabledContentColor,
            Modifier.size(24.dp))
    }
}

// The page owns the request and confirmation, so dismissing a shortcut menu can't cancel them.
@Composable
internal fun scopeActionRequest(kit: UiKit, enabled: Boolean): ScopeRequest? {
    val context = LocalContext.current
    val actions = LocalScopeActions.current
    val scope = rememberCoroutineScope()
    var pending by remember(enabled) { mutableStateOf<ScopeConfirmation?>(null) }
    var resolving by remember { mutableStateOf(false) }
    val resources = LocalResources.current
    val dialog = pending
    kit.Dialog(if (dialog == null) null else DialogSpec(
        title = stringResource(if (dialog.target == null) dialog.action.allTitle else dialog.action.title),
        summary = stringResource(dialog.action.summary, dialog.apps.joinToString("\n") {
            if (it.title == null) it.pkg else resources.getString(R.string.restart_scope_entry, it.title, it.pkg)
        }),
        cancel = stringResource(R.string.cancel),
        accept = stringResource(dialog.action.accept),
        dismiss = { pending = null },
        confirm = {
            if (pending === dialog && enabled) {
                pending = null
                actions.confirm(context.applicationContext, dialog.action, dialog.apps.map { it.pkg }, dialog.target)
            }
        },
    ))
    if (!enabled || resolving || actions.running || dialog != null) return null
    return { target, action ->
        if (!resolving && !actions.running && pending == null) {
            resolving = true
            scope.launch {
                try {
                    val names = actions.targets(context.applicationContext, action)
                    val apps = requestedApps(context, scopeActionNames(target, action, names))
                    if (apps.isEmpty()) Toast.makeText(context, action.failure, Toast.LENGTH_SHORT).show()
                    else pending = ScopeConfirmation(action, target, apps)
                } finally { resolving = false }
            }
        }
    }
}
