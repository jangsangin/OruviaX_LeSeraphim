package com.mi.oruviax.seraphim.refresh

import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.seraphim.FeatureHost
import com.mi.oruviax.seraphim.HookLog
import com.mi.oruviax.seraphim.proceedReplacing

/**
 * The OEM labels the unlocked extreme rate "OP FPS Max 165Hz" in the refresh-rate menu. While the 165 Hz
 * switch is on, show it as "Max 165Hz" in both the popup entries and the value shown on the menu row.
 */
internal object SettingsRefreshRateLabel {
    private const val TAG = "SettingsRefreshRate"
    private const val MENU = "com.oplus.settings.feature.display.RefreshRateMenuPreference"
    private val OEM_PREFIX = Regex("""\bOP\s*FPS\s*Max\b""", RegexOption.IGNORE_CASE)

    /** Only the OEM prefix is replaced; every other label is returned unchanged. */
    fun relabel(text: CharSequence?): CharSequence? {
        if (text == null || !OEM_PREFIX.containsMatchIn(text)) return text
        return OEM_PREFIX.replace(text, "Max")
    }

    fun install(host: FeatureHost) {
        val menu = host.require(MENU)
        val setEntries = checkNotNull(menu.method("setEntries", arrayOf<CharSequence>().javaClass)) { "setEntries" }
        val setAssignment = checkNotNull(menu.method("setAssignment", CharSequence::class.java)) { "setAssignment" }
        host.around(setEntries) { call ->
            val labels = call.getArg(0) as? Array<*>
            if (labels == null || !host.app.allows165() || labels.none { it is CharSequence && OEM_PREFIX.containsMatchIn(it) }) {
                return@around call.proceed()
            }
            call.proceedReplacing(0 to Array<CharSequence?>(labels.size) { relabel(labels[it] as? CharSequence) })
        }
        host.around(setAssignment) { call ->
            if (host.app.allows165()) call.proceedReplacing(0 to relabel(call.getArg(0) as? CharSequence)) else call.proceed()
        }
        HookLog.i(TAG, "extreme-rate label hooks installed")
    }
}

internal fun FeatureHost.extremeRateLabel() = SettingsRefreshRateLabel.install(this)
