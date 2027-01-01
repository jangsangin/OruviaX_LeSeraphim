package com.mi.oruviax.scopes

import kotlin.math.abs

internal const val REFRESH_MODE = "oplus_customize_screen_refresh_rate"
internal const val REFRESH_CHOICE = "choice_mode_rate"

/** Only an explicit off-to-on transition may clear an old extreme choice. */
internal data class RefreshDefaults(val choice: Int, val mode: Int?)

internal fun initialRefreshChoice(mode: Int, choice: Int): RefreshDefaults? {
    val hz = when (mode) {
        1 -> 90
        0, 2, 3, 4, 7, 8 -> 120
        else -> return null
    }
    val reset = if (mode == 4 || mode == 7 || mode == 8) 3 else null
    return if (choice == hz && reset == null) null else RefreshDefaults(hz, reset)
}

internal fun selectedRefresh(mode: Int, choice: Int) = when (mode) {
    1 -> 90
    2 -> 60
    3 -> choice.takeIf { it in 60..120 } ?: 120
    4, 7, 8 -> choice.takeIf { it > 120 } ?: 0
    else -> 0
}

internal fun FloatArray.supportsRefresh(hz: Int) =
    hz >= 30 && any { abs(it - hz) < .5f }

/** Rates are the physical modes at the active resolution. Zero means defer to the ROM. */
internal fun limitedRefresh(hz: Int, rates: FloatArray, cap: Float): Float {
    if (!rates.supportsRefresh(hz) || cap.isNaN() || cap <= 0f) return 0f
    var best = 0f
    val max = minOf(hz.toFloat(), cap) + .5f
    for (rate in rates) if (rate >= 30 && rate <= max && rate > best) best = rate
    return best
}

internal fun refreshInsertion(labels: List<*>, values: List<*>): Int? {
    if (labels.size != values.size || labels.any { it !is CharSequence } ||
        values.any { it !is CharSequence || it.toString() == "90" }) return null
    return values.indices.singleOrNull { values[it].toString() == "120" }
}

private val extremeLabel = Regex("""\bOP\s*FPS\s*Max\b""", RegexOption.IGNORE_CASE)
internal fun refreshLabel(label: CharSequence): CharSequence =
    if (extremeLabel.containsMatchIn(label)) extremeLabel.replace(label, "Max") else label
