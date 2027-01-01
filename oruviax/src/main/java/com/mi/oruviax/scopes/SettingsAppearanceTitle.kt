package com.mi.oruviax.scopes

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.view.View
import com.mi.oruviax.launcher.icons.method
import java.util.WeakHashMap

private const val FIXED_SMALL = 1
private const val FIXED_LARGE = 2
private const val MODE_KEY = "MODE_STATE_KEY"

internal fun settingsTitleMode(requested: Int, lock: Boolean): Int =
    if (lock && requested != FIXED_LARGE) FIXED_SMALL else requested

/** Ignore native fixed-large pages and preserve the last unforced mode through recreation. */
internal class SettingsTitles(private val host: AppHost) {
    private class Title(var mode: Int, var expanded: Boolean) {
        var forced = false
    }

    private val type = host.require("com.google.android.material.appbar.SettingsCollapsableAppBarLayout")
    private val mode = checkNotNull(type.method("getMode")?.takeIf { it.returnType == INT })
    private val collapsed = checkNotNull(type.method("isCollapsed")?.takeIf { it.returnType == BOOL })
    private val setMode = checkNotNull(type.declares("setMode", UNIT, INT))
    private val setExpanded = checkNotNull(type.method("setExpanded", BOOL, BOOL)?.takeIf { it.returnType == UNIT })
    private val bars = WeakHashMap<View, Title?>()
    private val writing = ThreadLocal<View>()
    private val main = Handler(Looper.getMainLooper())
    private val enabled get() = host.enabled(Option.CollapseTitle)
    private val locked get() = enabled && host.enabled(Option.LockTitle)

    fun install() {
        // Observe native attachments even if the setting is initially off, avoiding a process-wide
        // Activity hook or walking every decor view on resume.
        val attach = checkNotNull(type.declares("onAttachedToWindow", UNIT))
        host.around(attach) { call ->
            val bar = call.thisObject as View
            // Settings replays setMode(mMode) on attachment, including our temporarily forced mode.
            val result = if (bars[bar]?.forced == true) writing.during(bar) { call.proceed() } else call.proceed()
            host.bind("Settings title attachment") {
                if (!enabled) bars[bar] = null else apply(bar, initial = true)
            }
            result
        }
        installPolicy()
        host.onConfigChange { old, next ->
            if (old[Option.CollapseTitle] != next[Option.CollapseTitle] || old[Option.LockTitle] != next[Option.LockTitle]) {
                main.post {
                    synchronized(host) { installPolicy() }
                    bars.keys.toList().forEach { bar ->
                        host.bind("Settings title refresh") { apply(bar, initial = !old.on(Option.CollapseTitle)) }
                    }
                }
            }
        }
    }

    private fun state(bar: View) = bars[bar] ?: Title(mode.invoke(bar) as Int, collapsed.invoke(bar) != true).also { bars[bar] = it }

    private fun installPolicy() {
        host.group("Settings title mode", Option.CollapseTitle) {
            host.around(setMode) { call ->
                val bar = call.thisObject as View
                if (writing.get() === bar || !enabled) return@around call.proceed()
                val record = state(bar)
                val requested = call.getArg(0) as Int
                val desired = settingsTitleMode(requested, locked)
                record.mode = requested
                record.forced = desired != requested
                if (record.forced) writing.during(bar) { call.proceed(arrayOf(desired)) } else call.proceed()
            }
            // Some ROMs call the single-argument overload directly during a scroll reset.
            listOfNotNull(setExpanded, type.method("setExpanded", BOOL)).forEach { target ->
                host.around(target) { call ->
                    val bar = call.thisObject as? View
                    if (!enabled || bar == null || !type.isInstance(bar) || writing.get() === bar) return@around call.proceed()
                    val record = state(bar)
                    val request = call.getArg(0) as Boolean
                    record.expanded = request
                    if (request && locked && record.mode != FIXED_LARGE) {
                        writing.during(bar) {
                            call.proceed(if (target == setExpanded) arrayOf<Any?>(false, false) else arrayOf<Any?>(false))
                        }
                    } else call.proceed()
                }
            }
            type.declares("onSaveInstanceState", Parcelable::class.java)?.let { save ->
                host.after(save) { call, result ->
                    val record = bars[call.thisObject as? View ?: return@after] ?: return@after
                    if (record.forced && result is Bundle && result.containsKey(MODE_KEY)) result.putInt(MODE_KEY, record.mode)
                }
            }
            type.declares("onRestoreInstanceState", UNIT, Parcelable::class.java)?.let { restore ->
                host.after(restore) { call, _ ->
                    if (!enabled) return@after
                    val bar = call.thisObject as View
                    bars.remove(bar)
                    apply(bar, initial = true)
                }
            }
            host.deopt(type.name, "onAttachedToWindow", "reset", "refreshExpand", "refreshAppBar", "setMode")
        }
    }

    private fun apply(bar: View, initial: Boolean) {
        val record = state(bar)
        val desired = settingsTitleMode(record.mode, locked)
        val restore = record.forced
        record.forced = desired != record.mode
        writing.during(bar) {
            if ((restore || record.forced) && mode.invoke(bar) != desired) setMode.invoke(bar, desired)
            if (record.mode != FIXED_LARGE) {
                if (enabled && (initial || restore || record.forced)) setExpanded.invoke(bar, false, false)
                if (!enabled && restore) setExpanded.invoke(bar, record.expanded, false)
            }
        }
        if (!enabled) bars[bar] = null
    }
}
