package com.mi.oruviax.scopes

import android.content.Context
import android.provider.Settings
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.slot
import java.lang.reflect.Modifier
import java.util.WeakHashMap
import kotlin.math.abs

private const val DISPLAY = "com.oplus.settings.feature.display."
private val contextType = Context::class.java
private val labelsType = Array<CharSequence>::class.java

internal fun AppHost.settingsRefresh() {
    if (name == Hosts.System) {
        // Capture the single primary policy during boot even when both options are off.
        bind("display policy owner") { observeRefreshPolicy() }
        return
    }
    if (name != Hosts.Settings) return
    group("native refresh menu", Option.UnlockRefresh) {
        val utils = require(DISPLAY + "ScreenRefreshUtils")
        bind("refresh rate capability") {
            val extreme = checkNotNull(utils.declares("getExtremeRefreshLevelRate", INT))
            val advertised = checkNotNull(utils.declares("getGameExceedRefreshRate", INT))
            guarded(extreme, Option.UnlockRefresh) { call ->
                val configured = call.proceed() as Int
                if (configured > 120) configured else runCatching {
                    when (val rate = advertised.invoke(null)) {
                        144, 165, 185 -> rate
                        else -> configured
                    }
                }.getOrDefault(configured)
            }
        }
        bind("default high refresh selection") {
            val selector = exact(DISPLAY + "ScreenRefreshRateController", "get144hzRateMode", INT, contextType, INT)
            guarded(selector, Option.UnlockRefresh) { if (it.getArg(1) == 3) 3 else it.proceed() }
        }
        bind("persisted refresh choice") {
            guarded(checkNotNull(utils.declares("getChoiceModeRate", INT, contextType)), Option.UnlockRefresh) {
                val context = it.getArg(0) as? Context ?: return@guarded it.proceed()
                val rate = runCatching { Settings.Secure.getInt(context.contentResolver, REFRESH_CHOICE, -1) }
                    .getOrDefault(-1)
                if (rate > 0) rate else it.proceed()
            }
        }
        val menu = require(DISPLAY + "RefreshRateMenuPreference")
        bind("refresh labels") { refreshLabels(menu) }
        bind("90 Hz menu") { NativeRefreshMenu(this, utils, menu).install() }
    }
}

// On 17.0 these are inherited COUI setters. Never alter labels on other menus.
private fun AppHost.refreshLabels(menu: Class<*>) {
    val entries = menu.method("setEntries", labelsType)
    val summary = menu.method("setAssignment", CharSequence::class.java)
    for (method in listOfNotNull(entries, summary)) {
        guarded(method, Option.UnlockRefresh) { call ->
            if (!menu.isInstance(call.thisObject)) return@guarded call.proceed()
            val value = call.getArg(0)
            val replacement = when (value) {
                is CharSequence -> refreshLabel(value).takeUnless { it === value }
                is Array<*> -> {
                    var changed = false
                    val labels = Array<CharSequence?>(value.size) { i ->
                        (value[i] as? CharSequence)?.let { label ->
                            refreshLabel(label).also { if (it !== label) changed = true }
                        }
                    }
                    labels.takeIf { changed }
                }
                else -> null
            }
            if (replacement == null) call.proceed() else call.proceed(arrayOf(replacement))
        }
    }
}

private class NativeRefreshMenu(private val host: AppHost, private val utils: Class<*>, menu: Class<*>) {
    private val fragment = host.require(DISPLAY + "ScreenRefreshRateFragment")
    private val context = fragment.slot("mContext")
    private val preference = fragment.slot("mRefreshRateSettingPreference")
    private val rates = utils.slot("sCurrentDisplayRefreshRateList")
    private val groups = menu.field("mGroupIds")
    private val toIndex = checkNotNull(utils.declares("hzToRateIndex", INT, INT))
    private val toHertz = checkNotNull(utils.declares("rateIndexToHz", INT, INT))
    private val choice = checkNotNull(utils.declares("getChoiceModeRate", INT, contextType))
    private val format = fragment.method("formatRateHz", INT) ?: utils.method("formatRateHz", INT)
    private val bidi = fragment.method("bidiWrap", contextType, TEXT)
    private val getLabels = checkNotNull(menu.method("getEntries"))
    private val getValues = checkNotNull(menu.method("getEntryValues"))
    private val setLabels = checkNotNull(menu.method("setEntries", labelsType))
    private val setValues = checkNotNull(menu.method("setEntryValues", labelsType))
    private val setSummary = checkNotNull(menu.method("setAssignment", CharSequence::class.java))
    private val setValue = checkNotNull(menu.method("setValue", TEXT))
    private val applyRate = checkNotNull(fragment.declares("applyRefreshRateSetting", UNIT, INT))
    private val inserted = WeakHashMap<Any, Boolean>()

    private fun nativeMapping() = toIndex.invoke(null, 90) == 1 && toHertz.invoke(null, 1) == 90

    private fun allowed(ctx: Context): Boolean {
        if (!host.enabled(Option.UnlockRefresh) || !nativeMapping()) return false
        val display = ctx.display
        val current = display.mode
        return display.supportedModes.any { it.physicalWidth == current.physicalWidth &&
            it.physicalHeight == current.physicalHeight && abs(it.refreshRate - 90f) < .5f }
    }

    private fun label(owner: Any, ctx: Context): String {
        val id = ctx.resources.getIdentifier("refresh_rate_hz_format", "string", Hosts.Settings)
        val raw = if (id == 0 || format == null) "90 Hz" else {
            val digits = format.invoke(if (Modifier.isStatic(format.modifiers)) null else owner, 90)
            ctx.getString(id, digits)
        }
        return bidi?.invoke(owner, ctx, raw) as? String ?: raw
    }

    private fun updateEntries(owner: Any) {
        val menu = preference.get(owner) ?: return
        val ctx = context.get(owner) as? Context ?: return
        if (!allowed(ctx) || groups?.get(menu) != null) return
        val labels = (getLabels.invoke(menu) as? Array<*>) ?: return
        val values = (getValues.invoke(menu) as? Array<*>) ?: return
        val position = refreshInsertion(labels.asList(), values.asList()) ?: return
        val text = label(owner, ctx).takeIf { it.isNotBlank() } ?: return
        fun Array<*>.adding(value: String): Array<CharSequence> = Array(size + 1) { index ->
            when {
                index == position -> value
                index < position -> get(index) as CharSequence
                else -> get(index - 1) as CharSequence
            }
        }
        setLabels.invoke(menu, labels.adding(text) as Any)
        try {
            setValues.invoke(menu, values.adding("90") as Any)
        } catch (failure: Throwable) {
            setLabels.invoke(menu, labels as Any)
            throw failure
        }
        inserted[menu] = true
    }

    fun install() = with(host) {
        val setup = checkNotNull(fragment.declares("setupRefreshRateSettingEntries", UNIT, INT))
        val pref = require("androidx.preference.Preference")
        val handler = fragment.declaredMethods.filter { method ->
            method.returnType == BOOL && method.parameterTypes.contentEquals(arrayOf(INT, pref, Any::class.java)) &&
                !Modifier.isStatic(method.modifiers)
        }.let { found ->
            found.singleOrNull { it.name.startsWith("lambda\$setupRefreshRateSettingEntries\$") } ?: found.single()
        }.apply { isAccessible = true }
        val summary = checkNotNull(fragment.declares("refreshRateSettingSummary", UNIT, INT, INT))
        val classify = checkNotNull(utils.declares("isHighRefreshModeIndex", BOOL, INT))
        val normalize = checkNotNull(utils.declares("normalizeHighRefreshGear", INT, contextType, INT))

        // Install the writer before exposing the new value. A stale popup must not default to 120.
        around(handler) { call ->
            if (call.getArg(2) != "90" || inserted[call.getArg(1)] != true) return@around call.proceed()
            runCatching {
                val owner = checkNotNull(call.thisObject)
                if (!allowed(context.get(owner) as Context)) false else {
                    applyRate.invoke(owner, 90)
                    true
                }
            }.getOrDefault(false)
        }
        after(summary) { call, _ ->
            if (call.getArg(1) != 90 || !enabled(Option.UnlockRefresh)) return@after
            val owner = call.thisObject ?: return@after
            val ctx = context.get(owner) as? Context ?: return@after
            val menu = preference.get(owner) ?: return@after
            if (inserted[menu] == true && allowed(ctx)) {
                setSummary.invoke(menu, label(owner, ctx))
                setValue.invoke(menu, "90")
            }
        }
        guarded(classify, Option.UnlockRefresh) { call ->
            val result = call.proceed()
            if (result != false || call.getArg(0) != 1) result else runCatching {
                nativeMapping() && (rates.get(null) as? List<*>)?.contains(1) == true
            }.getOrDefault(false)
        }
        guarded(normalize, Option.UnlockRefresh) { call ->
            val result = call.proceed()
            val ctx = call.getArg(0) as? Context
            if (ctx != null && (call.getArg(1) as Int) >= 3 && runCatching {
                    allowed(ctx) && choice.invoke(null, ctx) == 90
                }.getOrDefault(false)) 1 else result
        }
        check(installed(handler, summary, classify, normalize))
        after(setup) { call, _ -> call.thisObject?.let(::updateEntries) }
    }
}
