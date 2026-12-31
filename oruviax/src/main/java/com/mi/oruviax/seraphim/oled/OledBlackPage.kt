package com.mi.oruviax.seraphim.oled

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.highcapable.yukihookapi.YukiHook
import com.mi.oruviax.R
import com.mi.oruviax.launcher.recents.RecentSettings
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.seraphim.RootShell
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.rememberSeraphimRows
import com.mi.oruviax.seraphim.seraphimStore
import com.mi.oruviax.ui.HiddenRecentApps
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.UiKit
import com.mi.oruviax.ui.readRecentApps
import kotlinx.coroutines.launch

/** The app list of the recents page with this feature's own switch and actions above it. */
@Composable
internal fun OledBlackPage(kit: UiKit, back: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val worker = rememberCoroutineScope()
    val store = context.seraphimStore
    val rows = rememberSeraphimRows(kit, Hosts.Ui)
    val selected = rows.state[SeraphimKeys.OledPackages]
    val editable = rows.state.editable(Hosts.Ui)
    fun toast(text: Int) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    fun select(packages: Set<String>) {
        store.change(SeraphimKeys.OledPackages, packages.filterNotTo(sortedSetOf(), OledBlackRules::isExcluded))
        requestScope(packages - selected)
    }

    val header = listOf<Slot>(
        { rows.Switch(SeraphimKeys.OledBlack, R.string.oled_black_enable, R.string.oled_black_enable_summary) },
        {
            kit.Item(stringResource(R.string.oled_black_select_all), summary = stringResource(R.string.oled_black_select_all_summary),
                enabled = editable, onClick = {
                    worker.launch {
                        // Only apps already in the scope: an app that detects hooks stays as the user left it.
                        val listed = readRecentApps(context.packageManager, locale).mapTo(hashSetOf()) { it.pkg }
                        select(store.state.value[SeraphimKeys.OledPackages] + listed.intersect(store.state.value.packages))
                    }
                })
        },
        { kit.Item(stringResource(R.string.oled_black_select_none), enabled = editable, onClick = { select(emptySet()) }) },
        {
            kit.Item(stringResource(R.string.oled_black_restart), summary = stringResource(R.string.oled_black_restart_summary),
                enabled = editable, onClick = {
                    if (selected.isEmpty()) toast(R.string.oled_black_none_selected)
                    // Every stored name passed the package name check, so it holds no shell characters.
                    else RootShell.run(selected.joinToString("; ") { "am force-stop $it" }) { toast(R.string.launcher_restart_requested) }
                })
        },
    )
    kit.Frame(stringResource(R.string.oled_black_title), back, action = {}, bottom = {}) { padding ->
        HiddenRecentApps(kit, RecentSettings(packages = selected), editable, { change ->
            select(change(RecentSettings(packages = store.state.value[SeraphimKeys.OledPackages])).packages)
        }, padding, header = header, note = R.string.oled_black_notice, accepts = { !OledBlackRules.isExcluded(it) })
    }
}

/** An app outside the scope never loads the module, so LSPosed asks the user to add it. */
internal fun requestScope(packages: Set<String>) {
    val scope = YukiHook.Module.scope
    runCatching {
        val missing = packages - scope.packages.toSet()
        if (scope.isAvailable && missing.isNotEmpty()) scope.request(missing) { _, _, _ -> }
    }
}
