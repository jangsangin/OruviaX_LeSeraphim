package com.mi.oruviax.scopes

import android.content.Context
import androidx.annotation.MainThread
import com.highcapable.yukihookapi.YukiHook
import com.highcapable.yukihookapi.hook.factory.preferences
import com.mi.oruviax.access.MODULE_API
import com.mi.oruviax.access.OruviaApplication
import com.mi.oruviax.diagnostics.ConfigTools
import com.mi.oruviax.ui.systemui.UiCatalog
import com.mi.oruviax.ui.systemui.UiItem
import com.mi.oruviax.ui.systemui.UiKind
import com.mi.oruviax.ui.systemui.systemUiEdits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val Context.appSettingsStore get() = (applicationContext as OruviaApplication).scopedSettings

internal data class AppSettingsState(
    val options: Options = Options(),
    val packages: Set<String> = emptySet(),
    val loaded: Boolean = false,
    val connected: Boolean = false,
    val saving: Boolean = false,
    val failures: Int = 0,
    val systemUi: Map<String, Any?> = emptyMap(),
    val cardArt: Map<String, OtaArtwork> = emptyMap(),
    val savingCards: Set<String> = emptySet(),
) {
    fun editable(key: Option) = connected && key.needs.isNotEmpty() && key.needs.all { it.available(packages) }
    fun cardEditable(key: String) = connected && Target.Wallet.available(packages) &&
        WalletArtwork.owns(key) && key !in savingCards
    fun extra(key: String) = if (WalletArtwork.owns(key)) cardArt[key]?.encode() else systemUi[key]
}

private fun granted(): Set<String>? {
    if (!YukiHook.Status.isModuleActive || YukiHook.Status.Executor.apiVersion < MODULE_API) return null
    val scope = YukiHook.Module.scope
    if (!scope.isAvailable) return null
    val names = scope.packages.toSet()
    return if ("android" in names) names + Hosts.System else names
}

/** One writer for all pages, independent of Activity recreation. Never mirror defaults to
 * the system. Re-read the scope and the specific value before every remote commit. */
internal class AppSettingsStore(private val context: Context) {
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val current = MutableStateFlow(AppSettingsState())
    val state = current.asStateFlow()
    private var confirmed = AppSettingsState()
    private data class Change(
        val value: Int,
        val operator: OperatorConfig? = null,
        val sideKey: SideKeyConfig? = null,
        val installer: InstallerConfig? = null,
        val artwork: OtaArtwork? = null,
    ) {
        fun matches(options: Options, key: Option) =
            options[key] == value && (key != Option.OtaArtwork || options.artwork == artwork) &&
                (operator == null || operator == options.operator) &&
                (sideKey == null || sideKey == options.sideKey) &&
                (installer == null || installer == options.installer)
    }
    private val pending = linkedMapOf<Option, Change>()
    // A logical edit can span several keys, e.g. the two mutually exclusive power filters.
    private val pendingUi = linkedMapOf<String, Any?>()
    private val pendingCards = linkedMapOf<String, String?>()
    private var recheck = false
    private var working = false
    private var generation = 0

    @MainThread fun refresh() {
        recheck = true
        drain()
    }

    @MainThread fun disconnected() {
        generation++
        recheck = false
        pending.clear()
        pendingUi.clear()
        pendingCards.clear()
        confirmed = AppSettingsState(loaded = true)
        current.value = confirmed
    }

    @MainThread fun change(key: Option, value: Int) {
        val previous = current.value
        if (!previous.editable(key) || previous.options[key] == key.normalize(value)) return
        if (key == Option.Density && value == 0) {
            pending.remove(Option.DensityValue)
            pending.remove(Option.DensityKeep)
        }
        pending[key] = Change(key.normalize(value))
        publish()
        drain()
    }

    @MainThread fun changeArtwork(value: OtaArtwork?) {
        val previous = current.value
        if (!previous.editable(Option.OtaArtwork) || value == previous.options.artwork) return
        pending[Option.OtaArtwork] = Change(if (value == null) 0 else 1, artwork = value)
        publish()
        drain()
    }

    @MainThread fun changeCardArt(key: String, original: OtaArtwork?, next: OtaArtwork?): Boolean {
        val state = current.value
        if (!state.cardEditable(key) || state.cardArt[key] != original) return false
        if (original == next) return true
        pendingCards[key] = next?.encode()
        publish()
        drain()
        return true
    }

    @MainThread fun changeOperator(update: (OperatorConfig) -> OperatorConfig) {
        // A callback may outlive its composition. Always merge it into the most recent queued edit.
        val state = current.value
        val next = update(state.options.operator)
        val key = Option.OperatorIdentity
        if (!state.editable(key) || next == state.options.operator || !next.sim1.valid || !next.sim2.valid) return
        pending[key] = Change(if (next.enabled) 1 else 0, operator = next)
        publish()
        drain()
    }

    @MainThread fun changeSideKey(next: SideKeyConfig) {
        val state = current.value
        val key = Option.SideKey
        val normalized = next.normalized()
        if (!state.editable(key) || normalized == state.options.sideKey) return
        pending[key] = Change(if (normalized.enabled) 1 else 0, sideKey = normalized)
        publish()
        drain()
    }

    @MainThread fun changeInstaller(update: (InstallerConfig) -> InstallerConfig) {
        val state = current.value
        val next = update(state.options.installer).normalized()
        val key = Option.InstallerRedirect
        if (!state.editable(key) || next == state.options.installer || !next.valid) return
        pending[key] = Change(if (next.enabled) 1 else 0, installer = next)
        publish()
        drain()
    }

    @MainThread fun changeUi(item: UiItem, value: Any?) {
        val state = current.value
        if (!state.connected || !item.granted(state.packages)) return
        val changes = systemUiEdits(item, value) ?: return
        if (changes.all { (key, next) -> state.systemUi[key] == next }) return
        pendingUi.putAll(changes)
        publish()
        drain()
    }

    private fun publish() {
        var options = confirmed.options
        for ((key, change) in pending) options = when {
            key == Option.OtaArtwork -> options.withArtwork(change.artwork)
            change.operator != null -> options.withOperator(change.operator)
            change.sideKey != null -> options.withSideKey(change.sideKey)
            change.installer != null -> options.withInstaller(change.installer)
            else -> options.change(key, change.value)
        }
        val cards = if (pendingCards.isEmpty()) confirmed.cardArt else confirmed.cardArt.toMutableMap().apply {
            for ((name, raw) in pendingCards) {
                val art = OtaArtwork.parse(raw)
                if (art == null) remove(name) else put(name, art)
            }
        }
        current.value = confirmed.copy(options = options, saving = pending.isNotEmpty() || pendingUi.isNotEmpty() || pendingCards.isNotEmpty(),
            cardArt = cards, savingCards = pendingCards.keys.toSet(),
            systemUi = if (pendingUi.isEmpty()) confirmed.systemUi else confirmed.systemUi + pendingUi)
    }

    private fun drain() {
        if (working) return
        working = true
        worker.launch {
            try {
                while (recheck || pending.isNotEmpty() || pendingUi.isNotEmpty() || pendingCards.isNotEmpty()) {
                    val epoch = generation
                    val key = pending.keys.firstOrNull()
                    val desired = key?.let(pending::get)
                    val edits = when {
                        key != null -> emptyMap()
                        pendingUi.isNotEmpty() -> pendingUi.toMap()
                        else -> pendingCards.entries.firstOrNull()?.let { mapOf(it.key to it.value) }.orEmpty()
                    }
                    val previous = confirmed
                    recheck = false
                    val next = try {
                        withContext(Dispatchers.IO) { ConfigTools.locked { readWrite(previous, key, desired, edits) } }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) { null } catch (_: LinkageError) { null }
                    if (epoch != generation) continue
                    val failed = key != null && desired != null && (next == null || !desired.matches(next.options, key))
                    val uiFailure = edits.isNotEmpty() && (next == null || edits.any { (k, v) -> next.extra(k) != v })
                    if (next == null) {
                        pending.clear()
                        pendingUi.clear()
                        pendingCards.clear()
                    } else {
                        if (key != null && pending[key] == desired) pending.remove(key)
                        edits.forEach { (k, v) ->
                            if (WalletArtwork.owns(k)) pendingCards.remove(k)
                            else if (pendingUi[k] == v) pendingUi.remove(k)
                        }
                    }
                    confirmed = (next ?: previous.copy(connected = false, loaded = true, packages = emptySet()))
                        .copy(failures = previous.failures + if (failed || uiFailure) 1 else 0)
                    publish()
                }
            } finally { working = false }
        }
    }

    private fun readWrite(old: AppSettingsState, key: Option?, change: Change?, edits: Map<String, Any?>): AppSettingsState? {
        val packages = granted() ?: return null
        val file = context.preferences(APP_GROUP)
        if (!file.isWritable) return null
        val values = file.all()
        if (!file.isWritable) return null
        ConfigTools.confirmed(context, APP_GROUP, values)
        fun snapshot(raw: Map<String, *>) = AppSettingsState(userOptions(context, raw), packages,
            loaded = true, connected = true, cardArt = WalletArtwork.read(raw), systemUi = raw.filterKeys { it in UiCatalog.fields ||
                it == "systemui_aosp_back_panel" || it == "systemui_network_speed_font_size_sp" })
        val now = snapshot(values)
        if (edits.isNotEmpty()) {
            for ((name, value) in edits) {
                val allowed = if (WalletArtwork.owns(name)) now.cardEditable(name)
                    else UiCatalog.fields[name]?.granted(packages) == true
                if (!allowed || old.extra(name) != now.extra(name) && now.extra(name) != value) return now
            }
            val update = file.edit()
            for ((name, value) in edits) when (value) {
                null -> update.remove(name)
                is Boolean -> update.putBoolean(name, value)
                is Int -> update.putInt(name, value)
                is Long -> update.putLong(name, value)
                is String -> update.putString(name, value)
                is Set<*> -> update.putStringSet(name, value.filterIsInstance<String>().toSet())
                else -> return now
            }
            if (!update.commit() || !file.isWritable) return now
            val after = file.all()
            if (!file.isWritable) return null
            ConfigTools.confirmed(context, APP_GROUP, after, force = true)
            val result = snapshot(after)
            for ((name, value) in edits) {
                val before = now.cardArt[name] ?: continue
                if (result.extra(name) == value && result.cardArt.values.none { it.id == before.id })
                    WalletArtwork.file(context, before.id).delete()
            }
            return result
        }
        if (key == null || change == null || !now.editable(key) || now.options[key] != old.options[key] ||
            change.matches(now.options, key)) return now
        if (key == Option.OtaArtwork && old.options.artwork != now.options.artwork) return now
        val operator = change.operator
        val sideKey = change.sideKey
        val installer = change.installer
        if (operator != null && old.options.operator != now.options.operator) return now
        if (sideKey != null && old.options.sideKey != now.options.sideKey) return now
        if (installer != null && old.options.installer != now.options.installer) return now
        val desired = change.value
        val edit = file.edit()
        if (operator != null) {
            for ((field, value) in operator.values()) {
                when (value) {
                    is Boolean -> edit.putBoolean(field, value)
                    is String -> edit.putString(field, value)
                }
            }
            OperatorConfig.legacyKeys.forEach { edit.remove(it) }
        }
        if (sideKey != null) {
            for ((field, value) in sideKey.values()) {
                when (value) {
                    is Boolean -> edit.putBoolean(field, value)
                    is Int -> edit.putInt(field, value)
                    is String -> edit.putString(field, value)
                }
            }
        }
        if (installer != null) {
            for ((field, value) in installer.values()) {
                when (value) {
                    is Boolean -> edit.putBoolean(field, value)
                    is String -> edit.putString(field, value)
                }
            }
        }
        densityRequest(context, key)?.let { edit.putString(DENSITY_REQUEST, it) }
        if (key == Option.Density) {
            edit.remove(Option.DensityValue.key)
            edit.remove(Option.DensityKeep.key)
        }
        if (key == Option.EsimOverride) {
            if (desired == 1) edit.putBoolean(Option.EsimRegion.key, true) else edit.remove(Option.EsimRegion.key)
        }
        if (key == Option.SettingsPosition) edit.remove(LEGACY_SETTINGS_ENTRY)
        if (key in marketCleanup && values[AppMarketCleanupRules.LEGACY_ALL_KEY] == true) {
            // From here on every place has its own saved value, so one of them can be turned off.
            for (place in marketCleanup) edit.putBoolean(place.key, now.options.on(place))
            edit.remove(AppMarketCleanupRules.LEGACY_ALL_KEY)
        }
        when {
            operator != null || sideKey != null || installer != null -> Unit // Multi-field settings commit atomically.
            key == Option.OtaArtwork -> if (change.artwork == null) edit.remove(key.key)
                else edit.putString(key.key, change.artwork.encode())
            key == Option.Laboratory || key in labChildren -> {
                if (key in labChildren && Option.Laboratory.key !in values)
                    edit.putBoolean(Option.Laboratory.key, now.options.on(Option.Laboratory))
                edit.putBoolean(key.key, desired == 1)
            }
            desired == key.default -> edit.remove(key.key)
            key.isInteger -> edit.putInt(key.key, desired)
            else -> edit.putBoolean(key.key, true)
        }
        val committed = edit.commit()
        if (!file.isWritable) return null
        val latest = file.all()
        val after = userOptions(context, latest)
        if (committed && change.matches(after, key) && file.isWritable) {
            if (key == Option.OtaArtwork) {
                now.options.artwork?.takeIf { it.id != after.artwork?.id }?.let { oldImage ->
                    OtaArtwork.file(context, oldImage.id).delete()
                }
            }
            ConfigTools.confirmed(context, APP_GROUP, latest, force = true)
        }
        if (!committed && change.matches(after, key)) return now
        return now.copy(options = after)
    }
}
