package com.mi.oruviax.systemui

/** Only the password screen's presentation belongs to the module. */
internal object EmergencyEntryRules {
    fun hide(enabled: Boolean, passwordPage: Boolean, inCall: Boolean?) =
        enabled && passwordPage && inCall == false

    fun ignoreTap(
        hidden: Boolean,
        keepTouch: Boolean?,
        systemLongPress: Boolean,
        alternateVisible: Boolean,
    ) = hidden && keepTouch == false && !systemLongPress && alternateVisible
}

/** Restore just our alpha change, leaving any later system animation untouched. */
internal class EmergencyEntryAppearance {
    private var original: Float? = null

    fun alpha(current: Float, hide: Boolean): Float {
        val native = if (current == HIDDEN) original ?: current else current
        val suppress = hide && native > HIDDEN && native <= 1f
        original = native.takeIf { suppress }
        return if (suppress) HIDDEN else native
    }

    companion object {
        // Smaller than half of one 8-bit alpha step, but positive so the framework
        // keeps the native accessibility node, text, bounds and click action.
        const val HIDDEN = 1f / 1024f
    }
}
